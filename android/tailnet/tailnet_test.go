package tailnet

import (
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
