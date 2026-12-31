package tailnet

import (
	"bytes"
	"context"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestNormalizeTarget(t *testing.T) {
	cases := map[string]string{
		"mac-mini.tailnet.ts.net:4580":          "mac-mini.tailnet.ts.net:4580",
		"http://mac-mini.tailnet.ts.net:4580/":  "mac-mini.tailnet.ts.net:4580",
		"https://100.64.0.1:4533/rest/ping?x=1": "100.64.0.1:4533",
		"  [fd7a:115c:a1e0::1]:4580  ":          "[fd7a:115c:a1e0::1]:4580",
	}
	for input, want := range cases {
		got, err := normalizeTarget(input)
		if err != nil {
			t.Fatalf("normalizeTarget(%q): %v", input, err)
		}
		if got != want {
			t.Fatalf("normalizeTarget(%q) = %q, want %q", input, got, want)
		}
	}
	for _, invalid := range []string{"", "http://", "mac-mini", "mac-mini:not-a-port"} {
		if _, err := normalizeTarget(invalid); err == nil {
			t.Fatalf("normalizeTarget(%q) should fail", invalid)
		}
	}
}

func TestProxyRewritesHostAndForwards(t *testing.T) {
	backend := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = fmt.Fprintf(w, "host=%s path=%s", r.Host, r.URL.Path)
	}))
	defer backend.Close()
	target := strings.TrimPrefix(backend.URL, "http://")

	handler := newProxyHandler(target, func(ctx context.Context, network, address string) (net.Conn, error) {
		if network != "tcp" || address != target {
			return nil, fmt.Errorf("unexpected dial %s %s", network, address)
		}
		return (&net.Dialer{}).DialContext(ctx, network, target)
	})
	front := httptest.NewServer(handler)
	defer front.Close()

	resp, err := http.Get(front.URL + "/api/health")
	if err != nil {
		t.Fatalf("proxy request: %v", err)
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(resp.Body)
	if err != nil {
		t.Fatalf("read proxy response: %v", err)
	}
	want := "host=" + target + " path=/api/health"
	if string(body) != want {
		t.Fatalf("proxy body = %q, want %q", string(body), want)
	}
}

func TestProxyPassesRangeAndBody(t *testing.T) {
	payload := bytes.Repeat([]byte("0123456789"), 10000)
	backend := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Range") == "bytes=100-199" {
			w.Header().Set("Accept-Ranges", "bytes")
			w.Header().Set("Content-Range", "bytes 100-199/100000")
			w.WriteHeader(http.StatusPartialContent)
			_, _ = w.Write(payload[100:200])
			return
		}
		_, _ = w.Write(payload)
	}))
	defer backend.Close()
	target := strings.TrimPrefix(backend.URL, "http://")
	front := httptest.NewServer(newProxyHandler(target, func(ctx context.Context, network, address string) (net.Conn, error) {
		return (&net.Dialer{}).DialContext(ctx, network, target)
	}))
	defer front.Close()

	req, err := http.NewRequest(http.MethodGet, front.URL+"/api/stream/test", nil)
	if err != nil {
		t.Fatalf("new request: %v", err)
	}
	req.Header.Set("Range", "bytes=100-199")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		t.Fatalf("range request: %v", err)
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(resp.Body)
	if err != nil {
		t.Fatalf("read range response: %v", err)
	}
	if resp.StatusCode != http.StatusPartialContent {
		t.Fatalf("status = %d, want 206", resp.StatusCode)
	}
	if got := resp.Header.Get("Content-Range"); got != "bytes 100-199/100000" {
		t.Fatalf("Content-Range = %q", got)
	}
	if !bytes.Equal(body, payload[100:200]) {
		t.Fatalf("range body mismatch: got %d bytes", len(body))
	}
}
