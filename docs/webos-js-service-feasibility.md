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
