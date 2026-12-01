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

## Consequence for AboEzzat Receiver

A Node.js service makes low-level networking technically plausible, but LG's lifecycle guidance does **not** establish that a third-party TV app can keep a permanent inbound TCP/TLS listener alive for the full receiver session. It also does not, by itself, confirm that UDP multicast discovery is available to the app on all target TV generations.

Therefore:

1. Do not implement or advertise a permanent listener yet.
2. Do not weaken the existing AboEzzat Cast TLS pinning, pairing, HMAC signatures, timestamp validation, nonce replay protection, or media TLS pin checks to work around this uncertainty.
3. First create a small, time-bounded network capability probe service, package it with the LG app, and test it on real devices. The probe should report only whether a temporary TCP socket can bind and accept a LAN connection, and whether multicast send/receive is available. It must close sockets on timeout and expose no media or pairing endpoints.
4. Run the probe while the TV app is foregrounded, then test whether the service survives app navigation, screen-off/standby, app exit, and system cleanup. Do not assume it does.
5. Test at least one webOS 5.x/6.x device and one webOS 22+ device before selecting the production transport.
6. If LG's service lifecycle cannot support the receiver's always-available behavior, stop and evaluate a different supported architecture (for example, an external always-on receiver companion on the LAN). Do not silently move the receiver server to a cloud relay or require a third-party server without an explicit product decision.

## Packaging requirements for the probe

The official LG guide specifies packaging the web app and service together with:

```bash
ares-package ./webos ./webos-service
```

The current IPK workflow packages only `./webos`. It must be updated to include the service directory only when the probe implementation and its manifest are added and validated.

## Current status

This is an architecture gate, not an implemented receiver service. The current webOS IPK remains a UI/package proof only. No inbound LAN receiver or Cast pairing has been enabled.
