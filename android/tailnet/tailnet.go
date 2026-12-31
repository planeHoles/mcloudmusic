// Package tailnet embeds a userspace Tailscale node into the Android process.
//
// It deliberately exposes a tiny, gomobile-friendly API: the Kotlin side
// starts the node with a short-lived auth key and receives a loopback HTTP
// proxy address. The proxy forwards bytes through tsnet.Dial, so the app
// never needs Android's VpnService and never installs a system VPN profile.
package tailnet

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"tailscale.com/tsnet"
	"tailscale.com/version"
)

const (
	defaultControlURL = "https://controlplane.tailscale.com"
	defaultHostname   = "mcloudmusic-android"
	defaultTimeout    = 60 * time.Second
)

var (
	opMu sync.Mutex

	mu            sync.RWMutex
	state         = "stopped"
	lastError     = ""
	lastDialError = ""
	proxyAddress  = ""
	targetAddr    = ""
	nodeIP        = ""
	authURL       = ""
	hostname      = defaultHostname
	activeConns   atomic.Int64

	tsServer    *tsnet.Server
	proxyServer *http.Server
)

// Start launches an embedded tailnet node and a loopback-only TCP proxy.
// stateDir is an app-private directory used for tsnet state; authKey is a
// Tailscale auth key; target is the tailnet host:port to dial (for example
// "mac-mini.tailnet.ts.net:4580" or a 100.x.y.z address).
//
// The returned string is "127.0.0.1:<port>". Only that loopback listener is
// exposed to Android; it is not reachable from other devices.
func Start(stateDir, authKey, hostnameArg, controlURL, target string) (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	stopLocked()

	cleanTarget, err := normalizeTarget(target)
	if err != nil {
		setError(err.Error())
		return "", err
	}
	if strings.TrimSpace(stateDir) == "" {
		err = errors.New("stateDir is required")
		setError(err.Error())
		return "", err
	}
	if strings.TrimSpace(authKey) == "" {
		err = errors.New("Tailscale auth key is required")
		setError(err.Error())
		return "", err
	}
	if err := prepareDirs(stateDir); err != nil {
		msg := fmt.Sprintf("prepare tailnet state dir: %v", err)
		setError(msg)
		return "", errors.New(msg)
	}
	control := strings.TrimSpace(controlURL)
	if control == "" {
		control = defaultControlURL
	}
	host := strings.TrimSpace(hostnameArg)
	if host == "" {
		host = defaultHostname
	}

	mu.Lock()
	state = "starting"
	lastError = ""
	lastDialError = ""
	proxyAddress = ""
	targetAddr = cleanTarget
	hostname = host
	nodeIP = ""
	authURL = ""
	mu.Unlock()

	server := &tsnet.Server{
		Dir:        stateDir,
		Hostname:   host,
		AuthKey:    authKey,
		ControlURL: control,
		Ephemeral:  false,
	}
	if err := server.Start(); err != nil {
		_ = server.Close()
		setError(fmt.Sprintf("tailnet start: %v", err))
		return "", errors.New(lastError)
	}

	ctx, cancel := context.WithTimeout(context.Background(), defaultTimeout)
	status, err := server.Up(ctx)
	cancel()
	// The node key is now persisted in stateDir; do not keep the auth key
	// referenced by the server struct any longer than necessary.
	server.AuthKey = ""
	if err != nil {
		_ = server.Close()
		msg := fmt.Sprintf("tailnet up: %v", err)
		if status != nil && status.AuthURL != "" {
			msg = "Tailscale 需要交互登录，请使用 auth key 后重试"
		}
		setError(msg)
		return "", errors.New(msg)
	}

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		_ = server.Close()
		msg := fmt.Sprintf("loopback proxy listen: %v", err)
		setError(msg)
		return "", errors.New(msg)
	}

	ip4, _ := server.TailscaleIPs()
	proxySrv := &http.Server{Handler: newProxyHandler(cleanTarget, server.Dial)}
	mu.Lock()
	state = "running"
	lastError = ""
	lastDialError = ""
	proxyAddress = ln.Addr().String()
	nodeIP = ip4.String()
	if status != nil {
		authURL = status.AuthURL
	}
	tsServer = server
	proxyServer = proxySrv
	mu.Unlock()

	go func() {
		_ = proxySrv.Serve(ln)
	}()
	return ln.Addr().String(), nil
}

// Stop closes the loopback listener and the embedded tsnet node. It is safe
// to call repeatedly and from app lifecycle callbacks.
func Stop() error {
	opMu.Lock()
	defer opMu.Unlock()
	stopLocked()
	return nil
}

func stopLocked() {
	mu.Lock()
	server := tsServer
	tsServer = nil
	proxySrv := proxyServer
	proxyServer = nil
	proxyAddress = ""
	mu.Unlock()
	if proxySrv != nil {
		_ = proxySrv.Close()
	}
	if server != nil {
		_ = server.Close()
	}
	activeConns.Store(0)
	mu.Lock()
	if state != "stopped" {
		state = "stopped"
		lastError = ""
	}
	lastDialError = ""
	nodeIP = ""
	authURL = ""
	mu.Unlock()
}

// Status returns a JSON snapshot safe to show in the UI. It never includes
// the auth key or any credential.
func Status() string {
	mu.RLock()
	defer mu.RUnlock()
	snapshot := map[string]any{
		"state":             state,
		"proxyAddress":      proxyAddress,
		"target":            targetAddr,
		"nodeIP":            nodeIP,
		"hostname":          hostname,
		"activeConnections": activeConns.Load(),
		"error":             lastError,
		"lastDialError":     lastDialError,
		"authUrl":           authURL,
	}
	data, err := json.Marshal(snapshot)
	if err != nil {
		return `{"state":"error","error":"status marshal failed"}`
	}
	return string(data)
}

// Version returns the embedded Tailscale version for diagnostics.
func Version() string {
	return version.Long()
}

func setError(message string) {
	mu.Lock()
	defer mu.Unlock()
	state = "error"
	lastError = message
	lastDialError = ""
	proxyAddress = ""
}

func normalizeTarget(raw string) (string, error) {
	value := strings.TrimSpace(raw)
	if value == "" {
		return "", errors.New("Navidrome / mcloudmusic target is required")
	}
	value = strings.TrimPrefix(value, "http://")
	value = strings.TrimPrefix(value, "https://")
	if slash := strings.IndexByte(value, '/'); slash >= 0 {
		value = value[:slash]
	}
	host, port, err := net.SplitHostPort(value)
	if err != nil || host == "" || port == "" {
		return "", errors.New("target must be host:port (for example mac-mini.tailnet.ts.net:4580)")
	}
	portNumber, err := strconv.Atoi(port)
	if err != nil || portNumber < 1 || portNumber > 65535 {
		return "", errors.New("target port must be between 1 and 65535")
	}
	return net.JoinHostPort(host, port), nil
}

// prepareDirs makes Tailscale's log/cache/data directories point at the
// app-private state directory. On Android neither $HOME nor /tmp is a
// writable, conventional place; without TS_LOGS_DIR logpolicy panics with
// "no safe place found to store log state" and the whole process dies.
func prepareDirs(stateDir string) error {
	dirs := []string{
		stateDir,
		filepath.Join(stateDir, "logs"),
		filepath.Join(stateDir, "cache"),
		filepath.Join(stateDir, "data"),
	}
	for _, dir := range dirs {
		if err := os.MkdirAll(dir, 0o700); err != nil {
			return err
		}
	}
	_ = os.Setenv("TS_LOGS_DIR", dirs[1])
	_ = os.Setenv("TMPDIR", dirs[2])
	_ = os.Setenv("XDG_CACHE_HOME", dirs[2])
	_ = os.Setenv("XDG_DATA_HOME", dirs[3])
	return nil
}

func setDialError(message string) {
	if len(message) > 400 {
		message = message[:400]
	}
	mu.Lock()
	lastDialError = message
	mu.Unlock()
}
