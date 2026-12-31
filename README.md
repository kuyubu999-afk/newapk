# VPN Share Pro

Android 10+ application combining an embedded Xray VPN core with optional HTTP CONNECT and SOCKS5 sharing to devices on the same Wi-Fi network.

## Implemented in version 0.2.0

- Android `VpnService` lifecycle and VPN permission flow.
- Embedded AndroidLibXrayLite `v26.12.2` core, fetched as a pinned release asset during CI.
- Accepts a complete Xray JSON profile containing at least one valid outbound.
- Adds an Xray TUN inbound and local SOCKS5 (10808) and HTTP (10809) inbounds.
- LAN proxy sharing is off by default. When enabled, both listeners bind to all interfaces and require the generated `vpnshare` username/password.
- Foreground notification with a stop action.
- Android 10+ minimum API 29; arm64-v8a and armeabi-v7a core libraries are checked by CI.

## Current limitations

- Runtime behavior has not yet been verified on a physical Android phone and a PC on the same Wi-Fi.
- The current UI accepts full Xray JSON only. VLESS/VMess/Trojan/Shadowsocks share-link parsing and subscription import are not yet implemented.
- The UI does not yet show the phone's Wi-Fi IP address; obtain it from Android Wi-Fi settings to configure the PC proxy.
- IPv4/IPv6 routing, DNS behavior, reconnects, and Android vendor-specific background restrictions still require device testing.
- A successful CI build verifies compilation and APK packaging, not end-to-end VPN connectivity.

## Build

GitHub Actions downloads the pinned `libv2ray.aar`, checks its archive and ARM ABI entries, then runs `gradle assembleDebug`. Open the latest successful run under [Actions](https://github.com/kuyubu999-afk/newapk/actions) and download the `VPN-Share-Pro-debug` artifact.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/ENGINE_INTEGRATION.md](docs/ENGINE_INTEGRATION.md).
