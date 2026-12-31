# VPN Share Pro — implementation architecture

## Product target

One Android application, Android 10+ (API 29+), with:
1. An embedded Xray VPN engine.
2. HTTP CONNECT and SOCKS5 inbounds.
3. LAN client access over the same Wi-Fi network, explicitly enabled by the user.
4. Connection state, traffic counters, logs, and diagnostics.

## Android VPN constraint

Android normally permits one active VPN service per user/profile. VPN Share Pro therefore owns one `VpnService` and embeds the Xray core; it does not try to launch a second VPN app.

## Implemented in version 0.2.0

- `MainActivity`: accepts a complete Xray JSON profile, requests VPN permission, and lets the user enable/disable LAN proxy sharing.
- `XrayVpnService`: establishes the Android TUN, starts/stops the embedded core, and maintains a foreground notification.
- `CoreController`: supplied by the pinned AndroidLibXrayLite AAR.
- Xray configuration injection: a TUN inbound plus authenticated SOCKS5 port 10808 and HTTP port 10809.
- Sharing is disabled by default; when enabled the inbounds listen on `0.0.0.0` and require a generated username/password.
- CI downloads the pinned AAR, checks its archive and ARM ABI entries, and assembles a debug APK.

## Traffic path

1. User pastes a complete Xray JSON profile with at least one outbound.
2. VPN Share Pro obtains Android VPN permission and creates a TUN interface.
3. The app starts the embedded Xray core with the TUN file descriptor.
4. Android device traffic enters the TUN and is routed by the selected Xray outbound.
5. If LAN sharing is explicitly enabled, other devices connect to the phone's Wi-Fi IP on SOCKS5 port 10808 or HTTP port 10809, using the displayed credentials. These inbound connections are routed by the same Xray core.

## Security requirements

- LAN sharing is disabled by default.
- LAN proxy endpoints require username/password authentication.
- The app process is excluded from its own VPN route to prevent Xray outbound sockets from looping back into the TUN.
- The profile is not persisted by the current UI. Proxy password is generated locally and stored in app-private preferences.
- Do not log passwords, access tokens, or profile secrets.

## Not yet verified

- Physical-device end-to-end operation on Android 10 and newer Android releases.
- HTTP CONNECT and SOCKS5 from a PC on the same Wi-Fi.
- IPv4/IPv6 leak behavior, DNS handling, Wi-Fi changes, reconnects, and service recovery.
- VLESS/VMess/Trojan/Shadowsocks share-link and subscription import.
- Phone Wi-Fi IP display and traffic counters.

A successful CI build verifies compilation and APK packaging only. It does not establish that the VPN or LAN proxy works correctly on a real device.
