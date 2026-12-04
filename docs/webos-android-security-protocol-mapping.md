# Android Receiver security protocol mapping for webOS

## Scope and evidence

This is a read-only compatibility analysis of the Android implementation on `main` and the isolated webOS development branch. It does not change Android source and does not enable a webOS listener.

Android files reviewed:
- `app/src/main/java/com/aboezzat/receiver/ReceiverServerService.java`
- `app/src/main/java/com/aboezzat/receiver/ReceiverTlsIdentity.java`
- `docs/playback-request-contract.md`

webOS files reviewed:
- `webos-service/com.aboezzat.receiver.webos.service/auth_protocol.js`
- `webos-service/com.aboezzat.receiver.webos.service/network_probe.js`
- `docs/webos-js-service-feasibility.md`

The separate AboEzzat Cast repository is the protocol peer. Its README confirms the app relationship, but the sender-side implementation could not be inspected through the available repository file search in this pass. Therefore this document records the Receiver-side contract and marks sender parity as an explicit gate; it does not claim end-to-end Cast compatibility.

## Android Receiver transport contract observed

### TLS server identity

- The control listener is created by `ReceiverTlsIdentity.createServerSocket()` and listens on the configured port (default `8081`).
- It uses an Android Keystore per-install EC P-256 key pair and a self-signed X.509 certificate.
- The private key is retained by Android Keystore. The Receiver exposes a SHA-256 digest of the complete DER certificate as unpadded Base64URL for pin verification.
- The server enables TLS 1.3 and TLS 1.2 when available, or TLS 1.2 alone. It refuses to start if TLS 1.2 is unavailable.
- The TLS server does not request a client certificate (`setNeedClientAuth(false)`). Application-layer pairing and HMAC authentication therefore remain mandatory.
- The service accepts TLS sockets only; overload responses are also sent after a TLS handshake, never as plaintext HTTP.

### One-time pairing and secret storage

- Pairing uses `POST /pair` with a JSON body containing an 8-digit code and optional `client_id`.
- The code is time-limited, compared with a constant-time byte comparison, and limited to fewer than five failed attempts. The code and expiry are consumed after a successful pairing.
- A new 32-byte random secret is encoded as unpadded Base64URL and returned once to the paired sender.
- Per-client secrets are stored separately by installation UUID; the Receiver currently caps the per-client store at 24 entries.
- Android encrypts each stored secret with AES-256-GCM using an Android Keystore AES key. The encrypted record contains IV length, IV, and ciphertext/tag.
- A legacy single-secret path remains for older Cast clients that omit `client_id`. Compatibility must be preserved only if the sender still requires it; do not invent a new fallback.

### Signed request format

The webOS `auth_protocol.js` is intended to be byte-compatible with Android `verifySignedRequest()`. The canonical message is:

```text
UPPERCASE_METHOD
EXACT_REQUEST_TARGET
BASE64URL_NO_PADDING(SHA256(raw_body_bytes))
timestamp
nonce
client_id   (only when non-empty)
```

The signature is:

```text
BASE64URL_NO_PADDING(HMAC-SHA256(UTF8(pairing_secret), UTF8(canonical_message)))
```

Receiver-side validation includes:
- Timestamp within ±90 seconds of the Receiver clock.
- Nonce length 16–80 characters.
- Signature length at most 128 characters.
- Constant-time comparison of the expected and supplied signature.
- Persistent replay tracking: previously used nonces are rejected; entries older than 120 seconds are pruned; the store refuses new entries when it reaches 4096.
- Client IDs are UUID-shaped before selecting a per-client secret; the legacy secret is used only if no per-client secret is found.

The webOS helper currently implements canonicalization, HMAC signing, timestamp-window checks, and timing-safe signature comparison. Its own comment correctly states that it does not persist secrets or implement a nonce replay store. It is a crypto helper only, not a complete authentication service.

### Endpoints and payload behavior observed

- `POST /play` is JSON-only, signed, and accepts a media URL and optional audio URL, source URL, media pin, and bounded media headers.
- `POST /queue` is signed and JSON-only. Queue validation bounds the body to 65,536 bytes and the item count to 1–50, validates URLs, and validates local Cast media pins before accepting the batch.
- Pairing requests have a smaller body limit (1,024 bytes).
- Request-line parsing is bounded to 8,192 bytes.
- Media URLs are restricted to HTTP(S) and reject URL user-info.
- Header forwarding uses an allow-list and bounded values; CR/LF is rejected. Cookie is specially bounded and must be treated as sensitive.
- A local Cast media URL is accepted only as HTTPS to the sending phone's private IPv4 address on port 8088, with an approved media path and a 43-character Base64URL pin.
- The media TLS pin is committed only after the control request has passed HMAC authentication and the media host is confirmed to be the same phone that sent the request.
- The Receiver also has status, ping, and command handling. Exact method/target/signature behavior must be copied from the full request parser and checked against the sender implementation before enabling endpoints.

## webOS compatibility decision

The existing webOS `auth_protocol.js` can be retained as a pure protocol primitive, subject to cross-runtime test vectors. It must not be wired to a public endpoint until the missing stateful security and TLS identity pieces are solved.

| Feature | Android behavior | Current webOS status | Decision |
|---|---|---|---|
| TLS server identity | Per-install EC P-256 Android Keystore certificate | Keymanager3 (24+) can hold EC keys and export the public key, but LG documents no bridge from its non-exportable private key to the Node.js/OpenSSL TLS server used by this service. No equivalent is verified for 5/6/22/23 | BLOCKED |
| TLS versions | TLS 1.2/1.3 | LG documents platform TLS support; Node inbound server behavior still needs physical-device proof | DEVICE TEST REQUIRED |
| Pairing code | 8 digits, expiry, five-attempt limit, one-time consume | No pairing endpoint or secure persistent store | NOT IMPLEMENTED |
| Secret at rest | AES-256-GCM wrapping key in Android Keystore | Keymanager3 on webOS TV 24+ documents TEE-backed HMAC and AES-GCM; older generations 5/6/22/23 have no equivalent verified here. The API is not yet integrated or device-tested | PARTIAL / DEVICE TEST REQUIRED |
| HMAC canonicalization | SHA-256 raw body hash + HMAC-SHA256 | Pure helper exists | CROSS-RUNTIME TEST REQUIRED |
| Timestamp | ±90 seconds | Helper checks ±90 seconds | IMPLEMENTED IN HELPER ONLY |
| Nonce replay defense | Persistent store, 120-second pruning, 4096-entry cap | No persistent replay store | NOT IMPLEMENTED |
| Per-client isolation | UUID-keyed secrets, maximum 24 clients | No pairing/client store | NOT IMPLEMENTED |
| Media TLS pin | Authenticated pin tied to sender private IPv4 and port 8088 | No media endpoint or pin store | NOT IMPLEMENTED |
| Queue validation | 64 KiB body, 1–50 entries, all-or-nothing validation | No queue endpoint | NOT IMPLEMENTED |
| Header policy | Allow-list, bounds, CR/LF rejection, sensitive cookie handling | No request parser or media path | NOT IMPLEMENTED |
| Service lifetime | Android foreground service | webOS service lifetime is bounded/platform-managed | DEVICE TEST REQUIRED |

## Required implementation gates

1. Obtain and inspect the sender-side AboEzzat Cast pairing, certificate-pin, signing, nonce, and local-media-server code. Produce shared test vectors from actual sender requests. Do not guess header names, endpoint casing, exact request-target normalization, or body serialization.
2. Add fixed cross-runtime test vectors covering GET and POST, empty and non-empty bodies, query strings, optional client ID, UTF-8 data, altered body, altered target, expired/future timestamp, malformed signature, and replayed nonce.
3. Implement a persistent, bounded nonce store with atomic check-and-insert semantics. A process-local in-memory map is insufficient because LG may stop and restart the service.
4. Design per-install pairing-secret protection for every claimed webOS generation. Do not place a shared secret in the IPK, store plaintext secrets in the ordinary app database, or call a same-sandbox encryption key hardware-backed.
5. Prove a per-install TLS certificate identity whose private key remains protected and whose fingerprint remains stable across restarts. Keymanager3's documented signing API is not by itself a Node TLS private-key provider.
6. Validate the actual inbound TLS handshake and certificate pin behavior on physical TVs from the oldest and newest claimed generations.
7. Only then port the endpoint parser, request limits, queue validation, header allow-list, and media-pin binding. Keep the existing Android contract unchanged.
8. Keep all experiments and code on `feature/webos-lg-target`; never merge this work into `main` as part of the current task.

## Updated LG secure-key API assessment (official documentation checked 2026-12-04)

Official LG references:
- Keymanager3: https://webostv.developer.lge.com/develop/references/keymanager3
- Luna Service API compatibility: https://webostv.developer.lge.com/develop/references/luna-service-introduction
- TLS versions: https://webostv.developer.lge.com/develop/specifications/tls
- JavaScript service / Node.js versions: https://webostv.developer.lge.com/develop/guides/js-service-basics

### What is now confirmed

LG documents Keymanager3 from webOS TV 24 onward. Its crypto operations run through a keymaster trusted application in the TEE. The published API supports:
- HMAC-SHA256 keys, with a recommended minimum 256-bit key, and sign/verify operations.
- AES-256 including GCM mode, with a 12-byte IV and authenticated additional data support.
- EC P-256 sign/verify keys. `exportKey` exports the public key; the documentation does not provide a private-key export operation.
- `importKey` can import an HMAC key as Base64-encoded raw key bytes, and EC private keys as PKCS#8 DER. Key operations use begin/update/finish handles.

This improves the *key-at-rest/HMAC* feasibility for webOS TV 24, 25, and 26. A possible design for those generations is to create a fresh 32-byte pairing secret in service memory, import it immediately as an app-owned HMAC key, clear the transient byte buffer, and perform request HMAC operations through Keymanager3 without persisting the raw secret. The same secret must still be returned once to AboEzzat Cast during the already certificate-pinned pairing handshake. This is a design candidate only: it has not been implemented or tested on a TV, and the transient secret necessarily exists in service memory during pairing.

### What this does not solve

Keymanager3 is explicitly unavailable on webOS TV 5/6/22/23 in LG's API compatibility matrix. Therefore it cannot provide a common hardware-backed secret store for the full 2020–2026 target range.

More importantly, LG's published Keymanager3 API does not document a way for Node.js `tls.createServer()` / OpenSSL to use a TEE-held EC private key as its TLS signing key. The fact that Keymanager3 can sign arbitrary data is not proof that the Node TLS handshake can delegate certificate signatures to it. Exporting a private key to make a normal PEM key would defeat the protection and is not an acceptable workaround. The TLS server identity therefore remains a hard blocker for every target generation until a supported TLS integration is proven.

LG's TLS table confirms TLS 1.2 support on webOS TV 5.x, 6.x, 22–26, and TLS 1.3 on all those generations. This confirms protocol availability at platform level only; it does not prove that the Node service can host a pinned server with the required certificate identity.

### Decision

- Do not activate pairing, HMAC endpoints, or media delivery yet.
- Do not treat app-local AES encryption or a hard-coded key as equivalent to TEE-backed storage.
- Investigate a Keymanager3-backed HMAC adapter only for a clearly gated webOS 24+ capability path, after obtaining a physical TV for API validation.
- Keep the universal 2020–2026 build blocked on a secure TLS server identity and a secure key strategy for webOS 5/6/22/23.
- Keep all endpoint code disabled until a real Cast-to-TV pinning test passes.

## Current safe boundary

The only webOS service endpoint remains the bounded 12-second network capability probe. No TLS listener, pairing endpoint, HMAC-protected control endpoint, media endpoint, or queue endpoint is enabled. CI helper tests are not evidence of a physical-TV TLS identity or Cast interoperability.


## Sender-side contract confirmed from AboEzzat Cast

The sender implementation was inspected in AboEzzat Cast branch `fix/local-media-tls-ec-stable-protocol`, primarily:
- `app/src/main/java/com/aboezzat/share/MainActivity.java`
- `app/src/main/java/com/aboezzat/share/CastKeepAliveService.java`
- `app/src/main/java/com/aboezzat/share/CastTlsIdentity.java`

This is a read-only inspection; no AboEzzat Cast files were modified.

### Pairing QR and handshake

The sender accepts a QR JSON object with these exact fields:
- `type`: `aboezzat_receiver_pair`
- `version`: integer `1`
- `host`: receiver private IPv4 address
- `port`: receiver TLS control port
- `code`: exactly 8 decimal digits
- `fingerprint`: 32-byte SHA-256 certificate digest encoded as Base64URL without padding (43 characters)

The sender rejects non-private/non-IPv4 hosts, malformed ports/codes/fingerprints, and a QR host that differs from the selected receiver. If a pin is already saved for that host, a different QR fingerprint is rejected rather than silently replacing the pin.

It connects to `https://<host>:<port>/pair` using a custom trust manager and hostname verifier that both compare SHA-256 of the complete DER X.509 certificate against the QR pin. Redirects are disabled. The pairing POST body is JSON containing only `code`; it is intentionally not HMAC-signed because the pairing code is the one-time application credential and TLS is already pinned.

A successful response must contain `paired: true` and a `secret` that is exactly 43 Base64URL characters and decodes to 32 bytes. The sender then encrypts and stores the secret using its Android-side protection routine, stores the receiver certificate pin, and saves the receiver address. AboEzzat Cast expects this one-time response shape; do not invent alternate field names or return the secret again on subsequent requests.

### Exact request-signing behavior actually emitted by the sender

The sender's OkHttp interceptor:
- Requires HTTPS for every Receiver API request.
- Skips HMAC only for `POST /pair`.
- Loads the paired secret for the receiver host.
- Uses current Unix time in **milliseconds**.
- Generates a UUID nonce.
- Hashes the exact serialized request-body bytes with SHA-256 and Base64URL without padding.
- Signs the uppercase HTTP method, exact OkHttp encoded path plus encoded query, body hash, timestamp, and nonce joined with newline characters.
- Does **not** append a `client_id` line in its current request format.
- Sends these exact headers: `X-AboEzzat-Time`, `X-AboEzzat-Nonce`, and `X-AboEzzat-Signature`.

This means the five-line canonical message (without client ID) is the active Cast sender contract. The receiver-side verifier may support an optional client ID for other compatible clients, but the webOS implementation must not require it for AboEzzat Cast.

### Receiver request parser and response parity confirmed

A read-only re-check of `ReceiverServerService.handleRequest()` on Android `main` confirms:
- The listener completes TLS before reading the HTTP request line. The request target is taken from the request line and passed unchanged (after surrounding whitespace trim) into HMAC verification; do not decode, reorder, or rebuild its query before checking the signature.
- The parser accepts `GET` and `POST`. `POST` is restricted to exact targets `/pair`, `/play`, and `/queue`; `GET` requests targeting `/pair` are rejected.
- The sender's `GET /` requests with `url`, `mediaPin`, `open`, or `command` query values are therefore handled by the legacy root-query path and must be authenticated with the exact raw target.
- Authentication header names are matched case-insensitively: `X-AboEzzat-Time`, `X-AboEzzat-Nonce`, `X-AboEzzat-Signature`, and optional `X-AboEzzat-Client`. The current Cast sender emits the first three only.
- Chunked transfer encoding is rejected. Pairing and JSON API POST bodies are length-bounded; `/pair` is capped at 1,024 bytes and `/play`/`/queue` at 65,536 bytes.

Pairing success is HTTP 200 with JSON `{"paired":true,"secret":"<43-char Base64URL secret>"}`; the sender validates both fields and the decoded 32-byte secret. Invalid/expired/consumed pairing codes produce HTTP 401. Signed request failures produce HTTP 401, unsupported method/target combinations HTTP 405, and invalid media/JSON payloads HTTP 400. Successful ordinary GET/command/media requests return HTTP 200; `/?command=status` returns JSON state instead of the ordinary `OK` text body.

### Media delivery contract

AboEzzat Cast hosts selected phone media through a TLS-only NanoHTTPD server on port `8088`:
- The media TLS identity is a per-install EC P-256 key pair generated through Android Keystore.
- The certificate is self-signed and its complete DER SHA-256 fingerprint is exported as Base64URL without padding.
- The private key is not exported to app code; Android's KeyStore-backed `KeyManagerFactory` is used to create the TLS server socket factory.
- Media is served only over HTTPS and only through a fixed allow-list of media paths.
- Each selected media item gets a fresh 32-byte random Base64URL access token. The media server compares the supplied token in constant time.
- The media endpoint supports byte ranges and returns appropriate `206` / `Content-Range` responses for seek support.
- The sender transmits the media URL and `mediaPin` to the Receiver over its already pinned and HMAC-signed control connection. The Receiver must validate the sender media certificate pin before fetching media. The media token is not a replacement for TLS pin validation.

The current local media request is a signed `GET` to the Receiver root path with query parameters `url` and `mediaPin`. Remote URL casting and remote control commands also go through the signed HTTPS Receiver endpoint. The current sender's remote-control command is a GET query parameter named `command`.

### Compatibility test added

A deterministic test vector now covers the exact active Cast sender shape: `GET /?command=status`, an empty body, millisecond timestamp, UUID nonce, and no client ID. It verifies the exact canonical bytes and HMAC-SHA256/Base64URL output against the webOS helper.

Additional deterministic sender-derived vectors now cover:
- The exact local-media GET query produced by Java `URLEncoder.encode(..., "UTF-8")`, including the nested HTTPS phone URL, token query, and `mediaPin`.
- The remote-URL GET query, including percent signs that are escaped again by the outer form encoding and the `open=browser` flag.
- All currently wired remote-command query values (`play_pause`, `rw`, `ff`, `next`, `prev`, `volume_up`, `volume_down`, `mute`, and `stop`).

Inspection of the targeted Cast source found only one POST request in this flow: the one-time `POST /pair` body containing `code`, which is intentionally excluded from HMAC. The current media URL, remote URL, and remote command sends are GET requests with empty bodies. No current sender call to `POST /play` or `POST /queue` was found, so those Android Receiver endpoints are not represented as active Cast sender contracts in these vectors.

This vector confirms the helper's primitive behavior for one actual sender request. It does not yet prove end-to-end interoperability, because webOS still lacks the pairing state machine, persistent replay store, protected per-client secret storage, TLS server identity, request parser, and media-pin-validated client transport.

## Updated next implementation boundary

Before any endpoint implementation:
1. Add more sender-derived vectors for the exact media URL query (including percent-encoding), remote URL request, and any POST JSON/queue request actually emitted by the Cast version being targeted.
2. Confirm the Receiver's accepted methods, request-target normalization, header parser, and response shapes against the sender source; keep exact encoded query bytes intact.
3. Port the pairing QR schema and one-time code state only after a protected webOS per-install secret store and pinned TLS server identity are proven.
4. Port media serving only after webOS can securely fetch the phone's HTTPS endpoint and validate the EC certificate pin without a permissive trust-all path.
5. Preserve range requests, media token checks, and the sender's fixed path allow-list. Never expose the phone media URL or token through logs.
6. Keep the current webOS capability probe as the only network service until all production gates are met.
