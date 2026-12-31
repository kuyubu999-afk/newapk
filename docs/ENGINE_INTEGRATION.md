# VPN engine integration

Date: 2026-12-31

## Embedded engine

VPN Share Pro uses AndroidLibXrayLite `v26.12.2`, fetched from the official GitHub release during CI as `libv2ray.aar`. The app uses the generated Java API in package `libv2ray` and the gomobile `go.Seq` context.

The AAR is not committed to the repository. CI verifies that it is a valid archive and that ARM64 and ARMv7 native libraries are present before compiling the app.

## Implemented lifecycle

1. MainActivity obtains consent with `VpnService.prepare()`.
2. XrayVpnService enters foreground mode.
3. The service creates a TUN interface with IPv4 and IPv6 routes.
4. The service excludes its own app UID from the VPN route to prevent outbound loops.
5. It initializes the Xray asset environment and creates a `CoreController`.
6. The controller starts with the JSON profile and Android TUN file descriptor.
7. Stop/revoke/destroy paths stop the core before closing the TUN descriptor.

## Proxy sharing

The service injects two additional Xray inbounds into the supplied JSON profile:

- SOCKS5: TCP/UDP port 10808.
- HTTP CONNECT: TCP port 10809.

When LAN sharing is disabled, they bind to loopback. When enabled, they bind to `0.0.0.0` and require the generated `vpnshare` username/password. The user must connect the PC to the phone's Wi-Fi IP address.

## Profile format

Version 0.2.0 accepts a complete Xray JSON configuration with at least one valid `outbounds` entry. It does not yet parse VLESS/VMess/Trojan/Shadowsocks share links or subscriptions.

## CI result

The GitHub Actions run for commit `051e18e5f6f39e3b5d4333971411b94ddeb5a566` completed successfully and uploaded the `VPN-Share-Pro-debug` APK artifact.

## Runtime validation still required

The APK has not yet been tested on a physical Android phone. Before calling the product complete, verify:
- VPN connect/disconnect and permission revoke.
- Valid and invalid Xray profiles.
- HTTP CONNECT and SOCKS5 from a PC on the same Wi-Fi.
- LAN sharing disabled by default and authentication enforced.
- DNS, IPv4/IPv6 routing, Wi-Fi changes, sleep/resume, and service recovery.
