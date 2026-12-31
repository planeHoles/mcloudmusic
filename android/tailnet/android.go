//go:build android || linux

package tailnet

// Android denies app UIDs NETLINK_ROUTE and /proc/net access, so Go's
// net.Interfaces fails. androidbin registers a synthetic interface fallback
// plus Android DNS/CA support that tsnet does not link by default. Without
// this import tsnet.Start fails on Android with
// "route ip+net: netlinkrib: permission denied".
import _ "tailscale.com/feature/androidbin"
