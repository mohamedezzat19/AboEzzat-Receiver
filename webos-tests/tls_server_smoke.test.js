"use strict";

var assert = require("assert");
var fs = require("fs");
var tls = require("tls");

var keyPath = process.argv[2];
var certPath = process.argv[3];
if (!keyPath || !certPath) {
  throw new Error("Usage: node tls_server_smoke.test.js <test-key.pem> <test-cert.pem>");
}

var server = tls.createServer({
  key: fs.readFileSync(keyPath),
  cert: fs.readFileSync(certPath),
  secureProtocol: "TLSv1_2_method"
}, function (socket) {
  socket.end("webos-tls-smoke-ok");
});

var finished = false;
function finish(error) {
  if (finished) return;
  finished = true;
  try { server.close(); } catch (closeError) {}
  if (error) {
    console.error(error.stack || error);
    process.exitCode = 1;
  } else {
    console.log("PASS TLS 1.2 server bind, handshake and data exchange");
  }
}

server.on("error", finish);
server.listen(0, "127.0.0.1", function () {
  var client = tls.connect({
    host: "127.0.0.1",
    port: server.address().port,
    rejectUnauthorized: false,
    secureProtocol: "TLSv1_2_method"
  }, function () {
    if (client.getProtocol() !== "TLSv1.2") {
      client.destroy();
      finish(new Error("Expected TLSv1.2, got " + client.getProtocol()));
    }
  });
  var response = "";
  client.setEncoding("utf8");
  client.on("data", function (chunk) { response += chunk; });
  client.on("end", function () {
    if (response !== "webos-tls-smoke-ok") {
      finish(new Error("Unexpected TLS response: " + response));
    } else {
      finish();
    }
  });
  client.on("error", finish);
});
