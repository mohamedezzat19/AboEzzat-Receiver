# LG webOS port — architecture and current status

## Goal

Keep the Android Receiver as the source of truth for shared product behavior while building a separate webOS application package. Android files, dependencies, signing, and the existing APK release workflow remain unchanged.

## Current branch contents

- `webos/`: an initial Arabic TV-screen UI, app metadata, and remote-control focus starter.
- `.github/workflows/webos.yml`: a separate CI workflow that packages the webOS app as an IPK and uploads it as an artifact.
- This is a packaging/UI foundation only. It is **not yet a working receiver** and must not be advertised as Cast-compatible.

## Important compatibility work still required

The Android implementation is not a simple web player. It includes Media3/ExoPlayer, native FFmpeg libraries, a long-running HTTP server, UDP discovery, authenticated pairing/request signing, media-session state, queues, headers, and device-specific behavior.

The webOS port must implement platform adapters for each required capability and preserve the existing Cast protocol. In particular:

1. Inspect and port the current pairing and signed-request protocol from `ReceiverServerService.java`; do not weaken or bypass authentication.
2. Prove whether a packaged webOS TV app or an app-owned JS service can accept the required inbound LAN requests on the target webOS versions. Browser JavaScript must not be assumed to provide an Android-style listening server.
3. Validate discovery behavior. UDP multicast availability and permissions must be tested on real LG TVs; manual IP/pairing may be needed as a fallback.
4. Implement playback using webOS-supported media APIs and verify each codec/container/stream type on actual TV models. Android FFmpeg/Media3 features cannot be copied into webOS.
5. Port remote-control navigation, queue/state handling, subtitles, headers, and other features individually, recording unsupported cases rather than silently claiming parity.
6. Test with the real AboEzzat Cast sender and multiple webOS versions before calling the port compatible.

## Build

The workflow installs LG's current `@webos-tools/cli` package and runs:

```bash
ares-package ./webos -o ./dist
```

The generated `.ipk` is uploaded as a GitHub Actions artifact. This does not publish to LG Seller Lounge or install the app on a physical TV.

## References

- LG first web app and packaging guide: https://webostv.developer.lge.com/develop/getting-started/build-your-first-web-app
- LG webOS CLI installation: https://webostv.developer.lge.com/develop/tools/cli-installation
- LG webOS app types: https://webostv.developer.lge.com/develop/getting-started/web-app-types
