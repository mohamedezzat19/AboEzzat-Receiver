"use strict";

var assert = require("assert");
var EventEmitter = require("events").EventEmitter;
var fs = require("fs");
var path = require("path");
var vm = require("vm");

var servicePath = path.join(__dirname, "..", "webos-service", "com.aboezzat.receiver.webos.service", "network_probe.js");
var source = fs.readFileSync(servicePath, "utf8");

function createHarness() {
  var registration = null;
  var timers = [];
  var servers = [];
  var sockets = [];
  var serviceInstance = {
    register: function (name, handler, cancel) {
      assert.strictEqual(name, "runProbe");
      assert.strictEqual(registration, null, "only the runProbe command is registered");
      registration = { handler: handler, cancel: cancel };
    }
  };

  function FakeServer() {
    EventEmitter.call(this);
    this.listenArgs = null;
    this.closed = false;
    this.listen = function (port, host, callback) {
      this.listenArgs = { port: port, host: host };
      callback();
    };
    this.address = function () { return { port: 43127 }; };
    this.close = function () { this.closed = true; };
  }
  FakeServer.prototype = Object.create(EventEmitter.prototype);
  FakeServer.prototype.constructor = FakeServer;

  function FakeSocket() {
    EventEmitter.call(this);
    this.closed = false;
    this.bindArgs = null;
    this.membership = null;
    this.sent = false;
  }
  FakeSocket.prototype = Object.create(EventEmitter.prototype);
  FakeSocket.prototype.constructor = FakeSocket;
  FakeSocket.prototype.bind = function (port, host, callback) {
    this.bindArgs = { port: port, host: host };
    callback();
  };
  FakeSocket.prototype.addMembership = function (group) { this.membership = group; };
  FakeSocket.prototype.setMulticastTTL = function (ttl) { this.ttl = ttl; };
  FakeSocket.prototype.setMulticastLoopback = function (enabled) { this.loopback = enabled; };
  FakeSocket.prototype.send = function (buffer, offset, length, port, group, callback) {
    this.sent = buffer.toString("utf8") === "ABOEZZAT_WEBOS_NETWORK_PROBE" &&
      port === 37021 && group === "239.255.42.99";
    callback(null);
  };
  FakeSocket.prototype.close = function () { this.closed = true; };

  var mockedRequire = function (name) {
    if (name === "webos-service") {
      return function () { return serviceInstance; };
    }
    if (name === "net") {
      return { createServer: function (onConnection) {
        var server = new FakeServer();
        server.on("connection", onConnection);
        servers.push(server);
        return server;
      } };
    }
    if (name === "dgram") {
      return { createSocket: function () {
        var socket = new FakeSocket();
        sockets.push(socket);
        return socket;
      } };
    }
    if (name === "os") {
      return { networkInterfaces: function () {
        return {
          wlan0: [
            { family: "IPv4", internal: false, address: "192.168.1.50" },
            { family: "IPv4", internal: true, address: "127.0.0.1" }
          ],
          tun0: [
            { family: "IPv4", internal: false, address: "10.8.0.2" }
          ],
          eth0: [
            { family: "IPv4", internal: false, address: "8.8.8.8" },
            { family: "IPv4", internal: false, address: "169.254.1.20" }
          ]
        };
      } };
    }
    throw new Error("Unexpected module requested: " + name);
  };

  vm.runInNewContext(source, {
    require: mockedRequire,
    Buffer: Buffer,
    Object: Object,
    Array: Array,
    setTimeout: function (callback, delay) {
      var timer = { callback: callback, delay: delay, cleared: false };
      timers.push(timer);
      return timer;
    },
    clearTimeout: function (timer) { timer.cleared = true; }
  }, { filename: servicePath });

  assert.ok(registration, "runProbe handler was registered");

  function makeMessage(subscription, token) {
    return {
      isSubscription: subscription,
      uniqueToken: token,
      responses: [],
      respond: function (payload) { this.responses.push(payload); }
    };
  }

  return {
    registration: registration,
    timers: timers,
    servers: servers,
    sockets: sockets,
    makeMessage: makeMessage
  };
}

function testRejectsNonSubscription() {
  var h = createHarness();
  var message = h.makeMessage(false, "not-subscription");
  h.registration.handler(message);
  assert.strictEqual(message.responses[0].returnValue, false);
  assert.match(message.responses[0].errorText, /subscribed request/);
  assert.strictEqual(h.servers.length, 0);
  console.log("PASS rejects non-subscription requests");
}

function testProbeLifecycleAndNetworkEvents() {
  var h = createHarness();
  var message = h.makeMessage(true, "active-probe");
  h.registration.handler(message);

  assert.strictEqual(h.servers.length, 1);
  assert.deepStrictEqual(h.servers[0].listenArgs, { port: 0, host: "0.0.0.0" });
  assert.strictEqual(h.sockets.length, 1);
  assert.deepStrictEqual(h.sockets[0].bindArgs, { port: 37021, host: "0.0.0.0" });
  assert.strictEqual(h.sockets[0].membership, "239.255.42.99");
  assert.strictEqual(h.sockets[0].sent, true);

  var listening = message.responses[message.responses.length - 1];
  assert.strictEqual(listening.phase, "listening");
  assert.strictEqual(listening.tcpBound, true);
  assert.strictEqual(listening.tcpPort, 43127);
  assert.strictEqual(listening.udpBound, true);
  assert.strictEqual(listening.udpMulticastJoined, true);
  assert.strictEqual(listening.udpMulticastSent, true);
  assert.strictEqual(listening.addresses.length, 1);
  assert.strictEqual(listening.addresses[0].interface, "wlan0");
  assert.strictEqual(listening.addresses[0].address, "192.168.1.50");
  assert.strictEqual(h.timers[0].delay, 12000);

  h.sockets[0].emit("message", Buffer.from("ABOEZZAT_WEBOS_NETWORK_PROBE"));
  h.servers[0].emit("connection", { destroy: function () {} });
  var progress = message.responses[message.responses.length - 1];
  assert.strictEqual(progress.phase, "progress");
  assert.strictEqual(progress.tcpAccepted, true);
  assert.strictEqual(progress.udpMulticastReceived, true);

  h.timers[0].callback();
  var complete = message.responses[message.responses.length - 1];
  assert.strictEqual(complete.phase, "complete");
  assert.strictEqual(complete.reason, "timeout");
  assert.strictEqual(h.servers[0].closed, true);
  assert.strictEqual(h.sockets[0].closed, true);
  assert.strictEqual(h.timers[0].cleared, true);
  console.log("PASS TCP/UDP probe lifecycle, progress, timeout and socket cleanup");
}

function testRejectsConcurrentProbeAndSupportsCancel() {
  var h = createHarness();
  var first = h.makeMessage(true, "first");
  var second = h.makeMessage(true, "second");
  h.registration.handler(first);
  h.registration.handler(second);
  assert.strictEqual(second.responses[0].returnValue, false);
  assert.match(second.responses[0].errorText, /already running/);

  h.registration.cancel(h.makeMessage(true, "first"));
  assert.strictEqual(h.servers[0].closed, true);
  assert.strictEqual(h.sockets[0].closed, true);
  assert.strictEqual(h.timers[0].cleared, true);
  console.log("PASS concurrent request guard and subscription cancellation cleanup");
}

testRejectsNonSubscription();
testProbeLifecycleAndNetworkEvents();
testRejectsConcurrentProbeAndSupportsCancel();
console.log("All webOS network probe tests passed.");
