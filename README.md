# VPN Share Pro

Android 10+ project for a unified VPN client and LAN proxy-sharing application.

## Target features
- Embedded VPN client engine (Xray-compatible profile support).
- HTTP CONNECT proxy service.
- SOCKS5 proxy service.
- Sharing to devices on the same Wi-Fi network.
- Connection status, traffic counters, diagnostics, and logs.

## Current implementation status
The repository currently contains the Android project shell, a network-diagnostics screen, and a GitHub Actions APK workflow. It does **not** yet include a VPN tunnel engine or HTTP/SOCKS5 traffic forwarding. A successful build of this stage is not a functional VPN-sharing release.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the implementation stages, Android VPN constraints, and security requirements.

## Build
- Minimum Android version: Android 10 (API 29).
- Compile SDK: 35.
- JDK: 17.
- Android Gradle Plugin: 8.7.3.
- Gradle: 8.9.

Run the Android APK workflow from GitHub Actions to build the current prototype.
