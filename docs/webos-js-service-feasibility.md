# webOS JavaScript Service feasibility gate

This note records the result of checking LG's current official JavaScript Service documentation before implementing the receiver transport.

## Confirmed by LG documentation

- A webOS TV JavaScript Service is a Node.js program running in the background and can access low-level networking, file-system operations, and binary data processing.
- Services are packaged together with the app; they cannot be packaged alone.
- A service project requires a service directory containing `package.json`, `services.json`, and its JavaScript entry point. The service name must begin with the app ID.
- The app can call the service through the Luna bus using `webOS.service.request` (normally supplied by the webOSTV.js library).
- LG explicitly warns that services do not stay running all the time and says they should not run for very long periods (minutes), primarily because of memory cost.
- Supported Node.js versions vary by webOS release:

| webOS TV | Node.js |
|---|---:|
| 5.0 / 6.0 | 8.12.0 |
| 22 | 12.21.0 |
| 23 | 12.22.2 |
| 24 | 16.19.1 |
| 25 | 16.20.2 |
| 26 | 20.12.2 |

Sources:
- https://webostv.developer.lge.com/develop/guides/js-service-basics
- https://webostv.developer.lge.com/develop/guides/js-service-usage

## TLS and protected-key findings

LG's platform TLS specification lists TLS 1.2 and TLS 1.3 support for webOS TV 5.x, 6.x, and webOS 22 through 26. This confirms platform TLS protocol availability, but it does **not** prove that a packaged Node.js service can expose an inbound TLS server with a stable app-owned certificate on every model.

LG's Keymanager3 reference adds an important generation boundary:

- Keymanager3 is available for data protection from webOS TV 24.
- Its cryptographic operations run in a TEE-backed keymaster trusted application.
- It documents AES, RSA, EC and HMAC keys and cryptographic operations.
- This is not documented as available on webOS 5.x/6.x or webOS 22/23, so it cannot be assumed as the common secure-secret store for the full 2020+ target.

Sources:
- https://webostv.developer.lge.com/develop/specifications/tls
- https://webostv.developer.lge.com/develop/references/keymanager3

Consequences:
1. Do not ship one shared TLS private key inside the IPK; that would give every installation the same identity.
2. Do not persist a plaintext private key or pairing secret as a shortcut on older TVs.
3. A per-install key lifecycle must prove stable certificate fingerprinting across app/service restarts and a protected storage strategy on every claimed generation.
4. Test the actual Node.js `tls.createServer` path on physical TVs; the platform TLS compatibility table alone is not evidence that inbound Node TLS works.

## Secure storage compatibility gate (expanded)

The public LG Luna API compatibility matrix lists the Database API across webOS 5.x, 6.x, 22, 23, 24, 25, and 26, while Keymanager3 is unavailable on 5.x, 6.x, 22, and 23 and becomes available from 24. The Database API is a JSON object store; its public contract does not document hardware-backed encryption, non-exportable private-key operations, or a secure-secret vault. Therefore, database availability must not be treated as proof of secure key storage.

Current decision by generation:

| Target generation | Publicly documented app-facing key protection found | Receiver identity decision |
|---|---|---|
| 2020 / webOS 5.x | No general-purpose app key vault documented in the reviewed public references | Block production TLS identity pending device-specific evidence |
| 2021 / webOS 6.x | No general-purpose app key vault documented in the reviewed public references | Block production TLS identity pending device-specific evidence |
| 2022 / webOS 22 | Keymanager3 not listed as supported | Block production TLS identity pending device-specific evidence |
| 2023 / webOS 23 | Keymanager3 not listed as supported | Block production TLS identity pending device-specific evidence |
| 2024–2026 / webOS 24–26 | Keymanager3 documented, TEE-backed operations | Investigate per-install EC key generation/import and signing; do not assume Node TLS can consume a non-exportable key |

This is a documentation finding, not proof that no private LG mechanism exists. Do not call undocumented/private Luna services. Do not use the public Database API as a substitute for a keystore, or encrypt a private key with another key stored beside it in the same app sandbox and describe that as hardware-backed protection.

A production design still needs to demonstrate all of the following on each supported generation: per-install identity creation; persistence across app and service restarts; protection against extraction; stable certificate fingerprint; compatibility with the Node TLS server; and secure pairing-secret storage. For webOS 24+, Keymanager3 may protect key material, but a TLS integration path remains unproven. For webOS 5.x/6.x/22/23, the current public documentation does not establish a suitable app-accessible protected private-key store.

## Consequence for AboEzzat Receiver

A Node.js service makes low-level networking technically plausible, but LG's lifecycle guidance does **not** establish that a third-party TV app can keep a permanent inbound TCP/TLS listener alive for the full receiver session. It also does not, by itself, confirm that UDP multicast discovery is available to the app on all target TV generations.

Therefore:

1. Do not implement or advertise a permanent listener yet.
2. Do not weaken the existing AboEzzat Cast TLS pinning, pairing, HMAC signatures, timestamp validation, nonce replay protection, or media TLS pin checks to work around this uncertainty.
3. First create a small, time-bounded network capability probe service, package it with the LG app, and test it on real devices. The probe should report only whether a temporary TCP socket can bind and accept a LAN connection, and whether multicast send/receive is available. It must close sockets on timeout and expose no media or pairing endpoints.
4. Run the probe while the TV app is foregrounded, then test whether the service survives app navigation, screen-off/standby, app exit, and system cleanup. Do not assume it does.
5. Test at least one webOS 5.x/6.x device and one webOS 22+ device before selecting the production transport.
6. If LG's service lifecycle cannot support the receiver's always-available behavior, stop and evaluate a different supported architecture (for example, an external always-on receiver companion on the LAN). Do not silently move the receiver server to a cloud relay or require a third-party server without an explicit product decision.

## Implemented temporary probe

The isolated service is implemented under `webos-service/com.aboezzat.receiver.webos.service/` and exposes only the public Luna command `runProbe`.

- Opens one TCP listener on `0.0.0.0` using an ephemeral port and accepts a short test connection.
- Returns the TV's non-internal IPv4 addresses and TCP port to the app.
- Runs for at most 12 seconds, then closes the TCP and UDP sockets.
- Attempts UDP bind, multicast membership, send, and local receive on dedicated probe port `37021`, separate from AboEzzat Cast discovery port `37020`.
- The app UI has a temporary network-test button and displays the TCP port during the test.
- The multicast receive result may be the socket's own loopback packet; it is not proof that another LAN device received multicast.
- No pairing, media, TLS listener, Cast protocol, or production receiver endpoint is exposed.
- The Luna command is private to the app package (`public: false`) and explicitly requires a subscribed request because the probe sends progress and completion updates. The service follows LG's documented `message.isSubscription`, `message.respond()`, and cancel-handler model.

The official LG `webOSTV.js` v1.2.13 library and its Apache-2.0 license are included locally, avoiding a runtime network download.

## Packaging requirements for the probe

The official LG guide specifies packaging the web app and service together with:

```bash
ares-package ./webos ./webos-service
```

The IPK workflow now packages both `./webos` and `./webos-service`, validates the service manifest and JavaScript syntax, and uploads the resulting IPK. A successful CI package proves packaging and static checks only; it does not prove that a real TV permits LAN socket access.

## Current status

This remains a capability probe, not an implemented receiver service. No permanent inbound LAN receiver, TLS endpoint, Cast pairing, or media playback has been enabled. Real-device testing is still required on at least webOS 5.x/6.x and webOS 22+.


## Keymanager3 EC integration assessment (webOS 24–26)

The current Keymanager3 reference documents a viable protected-signing primitive, but not a drop-in TLS private-key provider:

- An app can request generation of an EC keypair (for example P-256) with `purpose: ["sign", "verify"]` and SHA-256 authorization. LG states that keys generated through `generateKey` can be used only by their owning app.
- `exportKey` returns the EC/RSA public key in Base64-encoded DER form. The documented response does not return the private key.
- Signing is performed through the Keymanager3 operation sequence (`begin`, optional `update`, then `finish`); the EC operation supports ECDSA digest choices including SHA-256.
- `importKey` accepts an EC private key as PKCS#8 DER. This is not the preferred route for a protected per-install identity if it means generating or handling the private key in app memory before import. Prefer on-device `generateKey` where supported.
- The public reference does not document a Node.js/OpenSSL ENGINE or provider, a Node `tls.createServer` external-private-key callback, or a way to pass a Keymanager3 key handle into the TLS handshake signer.

### Design decision

Treat Keymanager3 as a promising protected application-signing facility for webOS 24–26, **not as proof of TLS server identity support**. A custom TLS terminator would need a documented supported integration path and would still need to meet LG's service lifecycle constraints. Do not export, copy, or reconstruct a private key in JavaScript to make Node TLS accept it. Do not substitute a self-signed shared key embedded in the IPK.

Before reconsidering the production TLS gate, a physical webOS 24/25/26 test must establish: (1) per-install EC generation and persistence after app/service restart; (2) public-key export and stable fingerprint derivation; (3) successful ECDSA signing and verification through Keymanager3; (4) whether a supported TLS stack can invoke that signer during a real inbound TLS handshake without extracting the private key; and (5) service availability for the required receiver lifetime. Until all five pass, production TLS identity remains blocked even on webOS 24–26.

Source: https://webostv.developer.lge.com/develop/references/keymanager3


## Service lifetime nuance: ActivityManager

LG's JavaScript Service FAQ documents a 5-second idle timer in the `webos-service` library. A service is considered active while it has an outstanding subscription or an unanswered message. The FAQ also documents creating an `ActivityManager` activity and completing it when work is finished; a live activity can keep the service active and protect it from the ActivityManager idle-task-killing behavior.

This is a supported lifecycle mechanism worth testing, but it is **not** proof that a permanent receiver listener is acceptable or reliable. LG's JavaScript Service Usage guide still advises against running services for very long periods (minutes), primarily due to memory cost. The current 12-second probe uses a subscribed request and does not create a keep-alive activity.

Updated test plan for any future long-lived receiver experiment:

1. Keep the current bounded probe as the baseline.
2. On a physical TV, separately test a documented ActivityManager activity while a test-only listener is open; complete the activity and verify that the service then exits normally.
3. Record behavior with the app foregrounded, backgrounded, navigated away, exited, and TV entering standby/waking.
4. Measure whether the platform terminates/restarts the service and whether sockets are closed/recreated safely.
5. Do not treat a live ActivityManager activity as permission to run indefinitely; obtain device evidence and stay within LG guidance before selecting this architecture.

Source: https://webostv.developer.lge.com/develop/guides/js-service-faq
