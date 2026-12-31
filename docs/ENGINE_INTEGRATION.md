# VPN engine integration decision

Date: 2026-12-31

## Selected integration path

Use one Android `VpnService` owned by VPN Share Pro and embed Xray through the AndroidLibXrayLite AAR. Do not start V2RayNG as a second VPN process: Android normally permits only one active VPN service for the user/profile.

The initial integration target is the AndroidLibXrayLite release whose Java binding exposes `CoreController.startLoop(String, int)` and the matching stop operation. The currently inspected Android integration reference pins v26.1.13 because it documents the TUN file-descriptor API and ARMv7/ARM64 support. Do not silently substitute a newer AAR: the library API has changed across releases, including changes to the StartLoop signature. Upgrade only after compiling against the exact AAR and checking its generated Java API.

## Traffic path

1. VPN Share Pro requests Android's VPN permission.
2. Its foreground `VpnService` creates and owns the TUN interface.
3. Xray runs inside the same app process and receives the TUN file descriptor through the pinned AndroidLibXrayLite API.
4. Xray configuration contains the selected outbound plus local HTTP CONNECT and SOCKS5 inbounds. The inbounds must bind to the Wi-Fi LAN interface only when the user explicitly enables sharing; otherwise bind to loopback.
5. The PC connects to the phone's Wi-Fi LAN address and the configured proxy port. Traffic then enters the same Xray routing engine as phone traffic.

The service must protect the Xray core's own outbound sockets from being routed back into its TUN. It must also stop the core before closing the TUN descriptor.

## Build and compatibility gates

- Keep minSdk 29 (Android 10+).
- Build and package at least `arm64-v8a` and `armeabi-v7a`; confirm the AAR actually contains both ABIs before release.
- Pin the AAR by release tag and SHA-256. Do not use a floating `latest` URL.
- Verify that the exact AAR exposes the expected Java classes and methods before wiring service code.
- Validate on a real Android 10 device and a current Android device, with phone and PC on the same Wi-Fi network.
- Verify HTTP CONNECT and SOCKS5 independently, VPN on/off behavior, Wi-Fi changes, service restart, and that LAN sharing is disabled by default.

## License

AndroidLibXrayLite is published under LGPL-3.0. Include the required license text and notices, preserve the ability to replace/modify the LGPL library as required by the license, and publish any modifications made to the library itself under its applicable terms. Do not copy GPL-licensed application code into this project as a shortcut.

## Current status

The repository still contains only the Android shell and network-diagnostics screen. This document records the integration decision; it does not claim that a VPN tunnel, proxy listeners, or end-to-end forwarding have been implemented.
