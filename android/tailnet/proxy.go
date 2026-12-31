package tailnet

import (
	"context"
	"fmt"
	"net"
	"net/http"
	"net/http/httputil"
	"time"
)

type dialFunc func(ctx context.Context, network, address string) (net.Conn, error)

func dialWithRetry(ctx context.Context, dial dialFunc, target string) (net.Conn, error) {
	var lastErr error
	for attempt := 1; attempt <= 3; attempt++ {
		dialCtx, cancel := context.WithTimeout(ctx, 8*time.Second)
		conn, err := dial(dialCtx, "tcp", target)
		cancel()
		if err == nil {
			setDialError("")
			return conn, nil
		}
		lastErr = err
		setDialError(err.Error())
		if ctx.Err() != nil || attempt == 3 {
			break
		}
		select {
		case <-ctx.Done():
			return nil, ctx.Err()
		case <-time.After(time.Duration(attempt) * 700 * time.Millisecond):
		}
	}
	return nil, lastErr
}

// newProxyHandler terminates HTTP on the loopback listener and forwards the
// request through tsnet.Dial. Rewriting Host is essential: Tailscale Serve
// routes by the Mac mini's MagicDNS hostname and returns Go's plain-text
// "404 page not found" when it receives Host: 127.0.0.1:<local port>.
func newProxyHandler(target string, dial dialFunc) http.Handler {
	transport := &http.Transport{
		Proxy: nil,
		DialContext: func(ctx context.Context, network, addr string) (net.Conn, error) {
			return dialWithRetry(ctx, dial, target)
		},
		ForceAttemptHTTP2:     false,
		MaxIdleConns:          32,
		MaxIdleConnsPerHost:   8,
		IdleConnTimeout:       90 * time.Second,
		DisableCompression:    true,
		ResponseHeaderTimeout: 0,
	}
	proxy := &httputil.ReverseProxy{
		Director: func(req *http.Request) {
			req.URL.Scheme = "http"
			req.URL.Host = target
			req.Host = target
		},
		Transport:     transport,
		FlushInterval: -1,
		ErrorHandler: func(w http.ResponseWriter, r *http.Request, err error) {
			setDialError(err.Error())
			w.Header().Set("Content-Type", "text/plain; charset=utf-8")
			w.WriteHeader(http.StatusBadGateway)
			_, _ = fmt.Fprintf(w, "mcloudmusic: embedded tailnet could not reach target: %v\n", err)
		},
	}
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		activeConns.Add(1)
		defer activeConns.Add(-1)
		proxy.ServeHTTP(w, r)
	})
}
