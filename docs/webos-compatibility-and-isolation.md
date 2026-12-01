# LG webOS compatibility and isolation plan

## Non-negotiable platform boundary

The Android application remains untouched and independently releasable. All LG code, assets, metadata, tests, packaging and CI belong under `webos/`, `webos-tests/` (if added), and the dedicated `.github/workflows/webos.yml` workflow. Do not add webOS dependencies, source sets, Gradle tasks, manifest entries, resources, or build steps to the Android target.

Work on the LG port only on `feature/webos-lg-target`. Do not merge this branch into `main` as part of routine LG development. A later integration decision must be explicit and must preserve the Android build byte-for-byte where practical.

The current IPK workflow proves packaging only. It does not prove LAN reception, pairing, playback, discovery, or compatibility with any physical LG model.

## Compatibility target

Target LG webOS TV generations from 2020 onward, beginning with webOS 5.x / 6.x and continuing through webOS 22, 23, 24, 25 and later releases. Do not use the model year as the only runtime selector: identify the actual webOS version and feature support on the device. Maintain a capability-based compatibility table and test old Chromium engines rather than assuming modern browser APIs.

The web application must use conservative JavaScript syntax and feature detection. Keep the remote-control UI usable with directional keys, OK/Enter, Back/Escape and Magic Remote pointer input. Focus must always be visible, deterministic, and restored after dialogs or page changes.

## Existing Android receiver protocol: porting reference

The following behavior was inspected in the current Android `ReceiverServerService.java` and `ReceiverTlsIdentity.java`. It is a compatibility reference, not code to copy blindly into JavaScript.

### Transport and discovery

- Android currently listens on TLS only, on the configured port (default 8081).
- The TLS server enables TLS 1.3 and/or TLS 1.2 when supported.
- Android advertises LAN discovery by UDP multicast to `239.255.42.99:37020`, with payload `ABOEZZAT_RECEIVER|<IPv4>|<port>`, approximately every 1.2 seconds.
- Android deliberately avoids advertising VPN/tunnel interfaces.
- LG inbound listening and UDP multicast support are not assumed. Prove both on representative real TVs. If inbound sockets or multicast are unavailable, design and document a supported alternative before claiming sender compatibility. Manual IP entry can be a diagnostic fallback, not a substitute for the secure protocol.

### Pairing

- Pairing uses `POST /pair` over the TLS listener with `Content-Type: application/json`.
- The JSON body contains an eight-digit `code` and may contain a UUID `client_id`.
- The one-time code expires, is limited to five failed attempts, and is consumed when pairing succeeds.
- A successful response contains `paired: true` and a newly generated 32-byte secret encoded as unpadded Base64URL.
- Android stores pairing secrets encrypted with an Android Keystore AES-GCM key. That storage mechanism is platform-specific and must not be copied to webOS; use an OS-supported protected store where available, or a separately reviewed secure design. Never store pairing secrets in source code, URLs, plain diagnostic logs, or an unprotected shared web directory.

### Signed requests

For authenticated requests, the current Android canonical message is:

```text
UPPERCASE_METHOD
EXACT_REQUEST_TARGET
BASE64URL_NO_PADDING(SHA256(raw_request_body))
TIMESTAMP
NONCE
CLIENT_ID   # only when client_id is present
```

The signature is unpadded Base64URL of HMAC-SHA256 over the UTF-8 canonical message, using the paired secret as the HMAC key. Headers are:

- `X-AboEzzat-Time`
- `X-AboEzzat-Nonce`
- `X-AboEzzat-Signature`
- `X-AboEzzat-Client` (when using a client installation ID)

Android currently accepts timestamps within ±90 seconds, validates the signature with a constant-time comparison, and persists a nonce replay window. A webOS implementation must preserve the exact canonicalization, body bytes, Base64URL rules, timestamp window, client-ID behavior and replay protection. Do not silently change the request target, JSON serialization, newline placement, or encoding.

A separate, dependency-free Node module now exists at `webos-service/com.aboezzat.receiver.webos.service/auth_protocol.js`. It reproduces the Android canonical message, raw-body SHA-256, UTF-8 HMAC-SHA256 key/message handling, unpadded Base64URL, optional legacy client-ID line, ±90-second timestamp check, and constant-time signature comparison. Its fixed test vector is checked by the LG workflow, including tampering with body bytes, target, method, and client ID.

This is a cryptographic conformance primitive only. It is deliberately not wired into `network_probe.js` or exposed as an endpoint. It does not implement persistent nonce replay storage, protected secret storage, pairing-code lifecycle, TLS certificate identity/pinning, or an HTTP parser. Those remain mandatory before a production receiver can be enabled.

### Request surface

- `POST /pair`: one-time pairing as described above; pairing code is never accepted in a URL.
- `POST /play`: signed JSON request; supports a primary media URL, optional audio URL, optional source URL, media TLS pin, and request headers.
- `POST /queue`: signed JSON queue; current Android bounds the body to 64 KiB and queue size to 1–50 entries.
- `GET`: existing signed GET compatibility paths must be inventoried from the sender and Android handler before implementation; do not invent endpoints.
- Only HTTP(S) media URLs are accepted by the current queue validator. Header names/values and URL lengths are bounded. Preserve the existing allow-list and reject CR/LF injection.

### TLS identity and media pins

Android creates a per-install P-256 EC TLS identity in Android Keystore and exposes a SHA-256 certificate fingerprint as unpadded Base64URL. The sender pins the receiver identity. Local Cast media endpoints can also carry a separate media TLS pin, and Android verifies that the pinned local media host matches the authenticated sender address.

This means a webOS port needs a deliberate identity lifecycle and a tested way to present and pin a stable certificate. A browser page's ordinary HTTPS client behavior is not automatically equivalent to the Android TLS listener or its pinning model. Do not downgrade to plaintext HTTP, accept arbitrary certificates, or skip media pin validation to make a demo work.

## LG implementation layers

Keep the port separated into small modules inside `webos/`:

1. `platform.js`: webOS version and capability detection; no Android imports or dependencies.
2. `remote.js`: remote-key normalization and focus navigation.
3. `transport.js`: only the transport proven to work on the target TVs.
4. `discovery.js`: multicast discovery if supported; manual-IP fallback clearly identified.
5. `pairing.js`: one-time pairing UI and secure secret lifecycle.
6. `auth.js`: byte-exact HMAC signing and replay-safe request validation where the LG app is the server.
7. `playback.js`: webOS media API adapter with codec/container/stream feature checks.
8. `queue.js`: bounded queue validation and playback state.
9. `diagnostics.js`: safe diagnostics that redact secrets, tokens, cookies and sensitive URL query parameters.

The exact division may change after proving which networking APIs webOS exposes to a packaged TV app. Do not implement a browser-only mock that pretends to receive inbound LAN requests.

## Release gates

A release must not be labelled receiver-compatible until all applicable gates pass:

- Android APK workflow and source remain unchanged by LG-only commits.
- LG IPK packages successfully in its own workflow.
- Real-device inbound transport is proven on each claimed webOS generation.
- Existing AboEzzat Cast pairing and signed-request vectors pass byte-for-byte.
- Invalid, expired, replayed and unauthenticated requests are rejected.
- Discovery works on supported network topologies or the fallback is explicit.
- MP4, HLS, DASH, redirects, audio tracks, headers, subtitles and queue controls are tested on physical TVs.
- Remote navigation works without a mouse and focus never becomes lost.
- Unsupported codecs and APIs produce clear diagnostics instead of false success.

## Current status

Only the separate webOS UI/package foundation and IPK CI are present. The receiver protocol, secure pairing, LAN listener, discovery, queue, and playback adapters remain unimplemented and require technical validation on LG hardware.