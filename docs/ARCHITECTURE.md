# VPN Share Pro — implementation architecture

## Product target
One Android application, Android 10+ (API 29+), with:
1. An embedded VPN client engine (Xray-compatible configuration support).
2. A local HTTP proxy service.
3. A local SOCKS5 proxy service.
4. LAN client access over the same Wi-Fi network.
5. Connection state, traffic counters, logs, and diagnostics.

## Important Android constraint
Android normally permits one active VPN service per user/profile. Therefore, the app cannot simply start its own VPN tunnel while another VPN app (for example, V2RayNG) owns the active VPN slot. The integrated design must run the VPN engine inside this app and have the proxy service share that app's routing path.

## Components
- MainActivity: configuration and status UI.
- VpnService: Android VPN permission, TUN lifecycle, foreground notification.
- CoreAdapter: isolated adapter around a pinned, license-compliant Xray-compatible Android core.
- ProxyServer: HTTP CONNECT and SOCKS5 listener with authentication and explicit LAN binding.
- NetworkDiagnostics: Wi-Fi interface address, route status, DNS status, and test results.
- TrafficMonitor: per-session byte counters and connection log.

## Delivery stages
### Stage 1 — project foundation
Android project and CI workflow are present. Current app only displays network diagnostics; it is not a functional VPN or proxy server.

### Stage 2 — proxy service
Implement and test HTTP CONNECT and SOCKS5 listeners, LAN access controls, authentication, and lifecycle handling. Validate on a real Android 10+ device.

### Stage 3 — embedded VPN engine
Integrate a pinned native core release, include required ABI binaries and notices, implement VpnService/TUN lifecycle, profile import, and connection testing. Do not rely on a separately installed VPN app.

### Stage 4 — integrated routing and release
Connect proxy outbound sockets to the app's selected VPN routing path, test DNS and IPv4/IPv6 behavior, verify no routing loops, then produce signed release builds and test on multiple Android versions.

## Security requirements
- Proxy listeners must not bind to all interfaces without explicit user consent.
- Require authentication for LAN-accessible proxy endpoints.
- Show the listening address and port clearly.
- Stop listeners when the user stops sharing.
- Never log passwords, access tokens, or full configuration secrets.
- Include third-party license notices and pinned dependency versions.

## Current limitation
No VPN core or proxy forwarding implementation is included yet. A successful APK build at this stage only verifies the Android shell and diagnostics screen.
