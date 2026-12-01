"use strict";

// Byte-compatible implementation of ReceiverServerService.verifySignedRequest().
// This module does not open sockets, persist secrets, or manage the nonce replay store.
var crypto = require("crypto");

function base64UrlNoPadding(bytes) {
  return Buffer.from(bytes).toString("base64")
    .replace(/=/g, "")
    .replace(/\\+/g, "-")
    .replace(/\\//g, "_");
}

function toBodyBuffer(body) {
  if (body === null || body === undefined) return Buffer.alloc(0);
  return Buffer.isBuffer(body) ? body : Buffer.from(body);
}

function buildCanonicalMessage(method, exactRequestTarget, rawBody, timestamp, nonce, clientId) {
  if (typeof method !== "string" || !method.length) throw new TypeError("HTTP method is required");
  if (typeof exactRequestTarget !== "string" || !exactRequestTarget.length) {
    throw new TypeError("Exact request target is required");
  }
  if (timestamp === null || timestamp === undefined || nonce === null || nonce === undefined) {
    throw new TypeError("Timestamp and nonce are required");
  }
  var bodyHash = base64UrlNoPadding(crypto.createHash("sha256").update(toBodyBuffer(rawBody)).digest());
  var canonical = method.toUpperCase() + "\\n" + exactRequestTarget + "\\n" +
    bodyHash + "\\n" + String(timestamp) + "\\n" + String(nonce);
  if (clientId !== null && clientId !== undefined && String(clientId).length) {
    canonical += "\\n" + String(clientId);
  }
  return canonical;
}

function signRequest(secret, method, exactRequestTarget, rawBody, timestamp, nonce, clientId) {
  if (typeof secret !== "string" || !secret.length) throw new TypeError("Pairing secret is required");
  var canonical = buildCanonicalMessage(
    method, exactRequestTarget, rawBody, timestamp, nonce, clientId
  );
  return base64UrlNoPadding(
    crypto.createHmac("sha256", Buffer.from(secret, "utf8"))
      .update(Buffer.from(canonical, "utf8"))
      .digest()
  );
}

function verifyRequest(options) {
  options = options || {};
  var timestamp = options.timestamp;
  var nonce = options.nonce;
  var supplied = options.signature;
  var secret = options.secret;
  if (timestamp === null || timestamp === undefined ||
      nonce === null || nonce === undefined || supplied === null || supplied === undefined) {
    return false;
  }
  timestamp = String(timestamp);
  nonce = String(nonce);
  supplied = String(supplied);
  if (!/^-?[0-9]+$/.test(timestamp) || nonce.length < 16 || nonce.length > 80 ||
      supplied.length > 128 || typeof secret !== "string" || !secret.length) return false;
  var requestTime = Number(timestamp);
  var now = options.now === undefined ? Date.now() : Number(options.now);
  if (!isFinite(requestTime) || !isFinite(now) ||
      requestTime < now - 90000 || requestTime > now + 90000) return false;

  try {
    var expected = Buffer.from(signRequest(
      secret,
      options.method,
      options.target,
      options.body,
      timestamp,
      nonce,
      options.clientId
    ), "ascii");
    var actual = Buffer.from(supplied, "ascii");
    if (actual.length !== expected.length) return false;
    return crypto.timingSafeEqual(expected, actual);
  } catch (error) {
    return false;
  }
}

module.exports = {
  base64UrlNoPadding: base64UrlNoPadding,
  buildCanonicalMessage: buildCanonicalMessage,
  signRequest: signRequest,
  verifyRequest: verifyRequest
};
