package tailnet

import (
	"context"
	"io"
	"net"
	"strings"
	"testing"
	"time"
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

func TestBadGatewayResponse(t *testing.T) {
	server, client := net.Pipe()
	defer server.Close()
	defer client.Close()
	go writeBadGateway(server, nil)
	_ = client.SetReadDeadline(time.Now().Add(time.Second))
	buf := make([]byte, 256)
	n, err := client.Read(buf)
	if err != nil {
		t.Fatalf("read bad gateway: %v", err)
	}
	if !strings.HasPrefix(string(buf[:n]), "HTTP/1.1 502 Bad Gateway") {
		t.Fatalf("unexpected response: %q", string(buf[:n]))
	}
}

func TestServeConnForwardsThroughDialer(t *testing.T) {
	localApp, localProxy := net.Pipe()
	remoteProxy, remoteEcho := net.Pipe()
	defer localApp.Close()
	defer remoteEcho.Close()

	go func() {
		buf := make([]byte, 64)
		for {
			n, err := remoteEcho.Read(buf)
			if err != nil {
				return
			}
			if _, err := remoteEcho.Write(buf[:n]); err != nil {
				return
			}
		}
	}()

	go serveConn(context.Background(), func(ctx context.Context, network, address string) (net.Conn, error) {
		if network != "tcp" || address != "mac-mini.example:4580" {
			t.Errorf("unexpected dial target %s %s", network, address)
		}
		return remoteProxy, nil
	}, localProxy, "mac-mini.example:4580")

	_ = localApp.SetDeadline(time.Now().Add(2 * time.Second))
	if _, err := localApp.Write([]byte("ping-through-tailnet")); err != nil {
		t.Fatalf("write local: %v", err)
	}
	reply := make([]byte, len("ping-through-tailnet"))
	if _, err := io.ReadFull(localApp, reply); err != nil {
		t.Fatalf("read echo: %v", err)
	}
	if string(reply) != "ping-through-tailnet" {
		t.Fatalf("unexpected echo %q", string(reply))
	}
}
