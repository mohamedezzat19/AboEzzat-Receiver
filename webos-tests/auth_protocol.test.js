"use strict";

var assert = require("assert");
var auth = require("../webos-service/com.aboezzat.receiver.webos.service/auth_protocol");

var secret = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
var method = "POST";
var target = "/play?x=1";
var body = Buffer.from("{\"url\":\"https://example.com/video.m3u8\"}", "utf8");
var timestamp = "1764600000000";
var nonce = "0123456789abcdef0123456789abcdef";
var clientId = "123e4567-e89b-12d3-a456-426614174000";
var knownSignature = "8FNkx8emJHatyIkEZQ1-Qf7KPnsrWqhDr5n2v83ikx0";

function testAndroidCompatibleKnownVector() {
  var canonical = auth.buildCanonicalMessage(method, target, body, timestamp, nonce, clientId);
  assert.strictEqual(canonical,
    "POST\n/play?x=1\nwfwI05rvxuqnod9shbOVy4DEVbe_3yTfM7ehR9IkU28" +
    "\n1764600000000\n0123456789abcdef0123456789abcdef" +
    "\n123e4567-e89b-12d3-a456-426614174000");
  assert.strictEqual(auth.signRequest(secret, method, target, body, timestamp, nonce, clientId),
    knownSignature);
  assert.strictEqual(auth.verifyRequest({
    secret: secret, method: method, target: target, body: body,
    timestamp: timestamp, nonce: nonce, signature: knownSignature,
    clientId: clientId, now: 1764600000000
  }), true);
  console.log("PASS Android-compatible HMAC-SHA256/Base64URL known vector");
}

function testLegacyWithoutClientId() {
  var canonical = auth.buildCanonicalMessage("get", "/?command=status", Buffer.alloc(0),
    timestamp, nonce, "");
  assert.strictEqual(canonical.split("\n").length, 5);
  assert.strictEqual(canonical.split("\n")[0], "GET");
  var signature = auth.signRequest(secret, "get", "/?command=status", Buffer.alloc(0),
    timestamp, nonce, null);
  assert.strictEqual(auth.verifyRequest({
    secret: secret, method: "GET", target: "/?command=status", body: Buffer.alloc(0),
    timestamp: timestamp, nonce: nonce, signature: signature, now: 1764600000000
  }), true);
  console.log("PASS legacy five-line canonical message without client ID");
}

function testExactBytesAndTamperRejection() {
  var signature = auth.signRequest(secret, method, target, body, timestamp, nonce, clientId);
  var base = {
    secret: secret, method: method, target: target, body: body,
    timestamp: timestamp, nonce: nonce, signature: signature,
    clientId: clientId, now: 1764600000000
  };
  assert.strictEqual(auth.verifyRequest(base), true);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, {
    body: Buffer.from(body.toString("utf8") + " ")
  })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { target: "/play?x=2" })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { method: "GET" })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, {
    clientId: "123e4567-e89b-12d3-a456-426614174001"
  })), false);
  console.log("PASS raw-body bytes, exact target, method and client ID binding");
}

function testTimestampAndFieldBounds() {
  var signature = auth.signRequest(secret, method, target, body, timestamp, nonce, clientId);
  var base = {
    secret: secret, method: method, target: target, body: body,
    timestamp: timestamp, nonce: nonce, signature: signature,
    clientId: clientId, now: 1764600000000
  };
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { now: 1764600090001 })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { now: 1764599909999 })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { nonce: "short" })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { nonce: new Array(82).join("n") })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { signature: "x".repeat(129) })), false);
  assert.strictEqual(auth.verifyRequest(Object.assign({}, base, { timestamp: "not-a-time" })), false);
  console.log("PASS ±90-second timestamp window and input bounds");
}


function testAboEzzatCastSenderContract() {
  // Matches MainActivity's current OkHttp signing interceptor in AboEzzat Cast:
  // GET /?command=status, empty body, millisecond timestamp, UUID nonce,
  // and no client_id field in the canonical message.
  var senderTarget = "/?command=status";
  var senderNonce = "0123456789abcdef0123456789abcdef";
  var senderSignature = "LQpYcbElE_qb-OlbQjbJFmbc8_zLWNFya6PwYomjzbk";
  var senderCanonical = auth.buildCanonicalMessage(
    "GET", senderTarget, Buffer.alloc(0), timestamp, senderNonce, null
  );
  assert.strictEqual(senderCanonical,
    "GET\n/?command=status\n47DEQpj8HBSa-_TImW-5JCeuQeRkm5NMpJWZG3hSuFU" +
    "\n1764600000000\n0123456789abcdef0123456789abcdef");
  assert.strictEqual(auth.signRequest(
    secret, "GET", senderTarget, Buffer.alloc(0), timestamp, senderNonce, null
  ), senderSignature);
  assert.strictEqual(auth.verifyRequest({
    secret: secret, method: "GET", target: senderTarget, body: Buffer.alloc(0),
    timestamp: timestamp, nonce: senderNonce, signature: senderSignature,
    now: 1764600000000
  }), true);
  console.log("PASS exact current AboEzzat Cast sender HMAC contract");
}


function testAboEzzatCastMediaAndRemoteUrlContracts() {
  // Fixtures mirror Java URLEncoder.encode(..., "UTF-8") and OkHttp's exact
  // encoded path/query signing for the current AboEzzat Cast sender.
  var mediaTarget = "/?url=https%3A%2F%2F192.168.1.20%3A8088%2Fmedia.mp4%3Ftoken%3D" +
    "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA&mediaPin=" +
    "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB";
  var mediaNonce = "01234567-89ab-cdef-0123-456789abcdef";
  var mediaSignature = "dLtzM-2whPeWskw8SIKonH-9lW3xU6WmIkVt6SZN5t0";
  var mediaCanonical = auth.buildCanonicalMessage(
    "GET", mediaTarget, Buffer.alloc(0), timestamp, mediaNonce, null
  );
  assert.strictEqual(mediaCanonical,
    "GET\n" + mediaTarget +
    "\n47DEQpj8HBSa-_TImW-5JCeuQeRkm5NMpJWZG3hSuFU" +
    "\n1764600000000\n01234567-89ab-cdef-0123-456789abcdef");
  assert.strictEqual(auth.signRequest(
    secret, "GET", mediaTarget, Buffer.alloc(0), timestamp, mediaNonce, null
  ), mediaSignature);
  assert.strictEqual(auth.verifyRequest({
    secret: secret, method: "GET", target: mediaTarget, body: Buffer.alloc(0),
    timestamp: timestamp, nonce: mediaNonce, signature: mediaSignature,
    now: 1764600000000
  }), true);

  var remoteTarget = "/?url=https%3A%2F%2Fexample.com%2Fwatch%3Fv%3Dabc%252Fdef%26title%3Dhello%2520world&open=browser";
  var remoteNonce = "fedcba98-7654-3210-fedc-ba9876543210";
  var remoteSignature = "lqfTTvyLc9tdSquo0WHMwlr5QdiwnWw7IZ_fH1-x8NU";
  var remoteCanonical = auth.buildCanonicalMessage(
    "GET", remoteTarget, Buffer.alloc(0), timestamp, remoteNonce, null
  );
  assert.strictEqual(remoteCanonical,
    "GET\n" + remoteTarget +
    "\n47DEQpj8HBSa-_TImW-5JCeuQeRkm5NMpJWZG3hSuFU" +
    "\n1764600000000\nfedcba98-7654-3210-fedc-ba9876543210");
  assert.strictEqual(auth.signRequest(
    secret, "GET", remoteTarget, Buffer.alloc(0), timestamp, remoteNonce, null
  ), remoteSignature);
  assert.strictEqual(auth.verifyRequest({
    secret: secret, method: "GET", target: remoteTarget, body: Buffer.alloc(0),
    timestamp: timestamp, nonce: remoteNonce, signature: remoteSignature,
    now: 1764600000000
  }), true);

  ["play_pause", "rw", "ff", "next", "prev", "volume_up", "volume_down", "mute", "stop"]
    .forEach(function (command) {
      var target = "/?command=" + command;
      var signature = auth.signRequest(
        secret, "GET", target, Buffer.alloc(0), timestamp, nonce, null
      );
      assert.strictEqual(auth.verifyRequest({
        secret: secret, method: "GET", target: target, body: Buffer.alloc(0),
        timestamp: timestamp, nonce: nonce, signature: signature,
        now: 1764600000000
      }), true);
    });
  console.log("PASS exact Cast local-media URL, remote URL encoding and command query contracts");
}

testAndroidCompatibleKnownVector();
testAboEzzatCastSenderContract();
testAboEzzatCastMediaAndRemoteUrlContracts();
testLegacyWithoutClientId();
testExactBytesAndTamperRejection();
testTimestampAndFieldBounds();
console.log("All webOS auth protocol tests passed.");
