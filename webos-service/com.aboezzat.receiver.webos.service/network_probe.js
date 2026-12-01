"use strict";

var Service = require("webos-service");
var net = require("net");
var dgram = require("dgram");
var os = require("os");

var SERVICE_ID = "com.aboezzat.receiver.webos.service";
var MULTICAST_GROUP = "239.255.42.99";
var PROBE_UDP_PORT = 37021;
var PROBE_WINDOW_MS = 12000;
var service = new Service(SERVICE_ID);
var active = null;

function isSiteLocalIPv4(address) {
  var parts = address.split(".");
  if (parts.length !== 4) return false;
  var octets = parts.map(function (part) {
    if (!/^[0-9]{1,3}$/.test(part)) return -1;
    var value = Number(part);
    return value <= 255 ? value : -1;
  });
  if (octets.some(function (value) { return value < 0; })) return false;
  if (octets[0] === 10) return true;
  if (octets[0] === 172 && octets[1] >= 16 && octets[1] <= 31) return true;
  return octets[0] === 192 && octets[1] === 168;
}

function isTunnelInterface(name) {
  var normalized = String(name || "").toLowerCase();
  return normalized.indexOf("tun") !== -1 || normalized.indexOf("tap") !== -1 ||
    normalized.indexOf("vpn") !== -1 || normalized.indexOf("ppp") !== -1 ||
    normalized.indexOf("wg") !== -1;
}

function getIPv4Addresses() {
  var result = [];
  var interfaces = os.networkInterfaces();
  Object.keys(interfaces).forEach(function (name) {
    if (isTunnelInterface(name)) return;
    (interfaces[name] || []).forEach(function (item) {
      if (item && item.family === "IPv4" && !item.internal &&
          isSiteLocalIPv4(item.address)) {
        result.push({ interface: name, address: item.address });
      }
    });
  });
  return result;
}

function safeRespond(message, payload) {
  try {
    message.respond(payload);
  } catch (error) {
    // The requester may have cancelled while sockets were closing.
  }
}

function closeProbe(probe) {
  if (!probe || probe.closed) return;
  probe.closed = true;
  if (probe.timer) clearTimeout(probe.timer);
  if (probe.tcpServer) {
    try { probe.tcpServer.close(); } catch (error) {}
  }
  if (probe.udpSocket) {
    try { probe.udpSocket.close(); } catch (error) {}
  }
  if (active === probe) active = null;
}

function finishProbe(probe, reason) {
  if (!probe || probe.closed) return;
  safeRespond(probe.message, {
    returnValue: true,
    phase: "complete",
    reason: reason,
    tcpBound: probe.tcpBound,
    tcpPort: probe.tcpPort,
    tcpAccepted: probe.tcpAccepted,
    udpBound: probe.udpBound,
    udpMulticastJoined: probe.udpMulticastJoined,
    udpMulticastSent: probe.udpMulticastSent,
    udpMulticastReceived: probe.udpMulticastReceived,
    addresses: probe.addresses
  });
  closeProbe(probe);
}

service.register("runProbe", function (message) {
  if (active) {
    safeRespond(message, { returnValue: false, errorText: "A network probe is already running." });
    return;
  }

  var probe = {
    message: message,
    tcpServer: null,
    udpSocket: null,
    timer: null,
    closed: false,
    tcpBound: false,
    tcpPort: null,
    tcpAccepted: false,
    udpBound: false,
    udpMulticastJoined: false,
    udpMulticastSent: false,
    udpMulticastReceived: false,
    addresses: getIPv4Addresses()
  };
  if (!message.isSubscription) {
    safeRespond(message, { returnValue: false, errorText: "runProbe requires a subscribed request." });
    return;
  }

  active = probe;
  probe.timer = setTimeout(function () {
    finishProbe(probe, "timeout");
  }, PROBE_WINDOW_MS);

  probe.tcpServer = net.createServer(function (connection) {
    probe.tcpAccepted = true;
    connection.destroy();
    safeRespond(message, {
      returnValue: true,
      phase: "progress",
      tcpBound: probe.tcpBound,
      tcpPort: probe.tcpPort,
      tcpAccepted: true,
      udpBound: probe.udpBound,
      udpMulticastJoined: probe.udpMulticastJoined,
      udpMulticastSent: probe.udpMulticastSent,
      udpMulticastReceived: probe.udpMulticastReceived,
      addresses: probe.addresses
    });
  });

  probe.tcpServer.on("error", function () {
    probe.tcpBound = false;
    finishProbe(probe, "tcp-listen-error");
  });

  probe.tcpServer.listen(0, "0.0.0.0", function () {
    if (probe.closed) return;
    probe.tcpBound = true;
    probe.tcpPort = probe.tcpServer.address().port;

    try {
      probe.udpSocket = dgram.createSocket({ type: "udp4", reuseAddr: true });
      probe.udpSocket.on("error", function () {});
      probe.udpSocket.on("message", function (buffer) {
        if (buffer.toString("utf8") === "ABOEZZAT_WEBOS_NETWORK_PROBE") {
          probe.udpMulticastReceived = true;
        }
      });
      probe.udpSocket.bind(PROBE_UDP_PORT, "0.0.0.0", function () {
        if (probe.closed) return;
        probe.udpBound = true;
        try {
          probe.udpSocket.addMembership(MULTICAST_GROUP);
          probe.udpMulticastJoined = true;
          probe.udpSocket.setMulticastTTL(1);
          probe.udpSocket.setMulticastLoopback(true);
          probe.udpSocket.send(
            Buffer.from("ABOEZZAT_WEBOS_NETWORK_PROBE", "utf8"),
            0,
            Buffer.byteLength("ABOEZZAT_WEBOS_NETWORK_PROBE", "utf8"),
            PROBE_UDP_PORT,
            MULTICAST_GROUP,
            function (error) {
              if (!error) probe.udpMulticastSent = true;
            }
          );
        } catch (error) {}
      });
    } catch (error) {}

    safeRespond(message, {
      returnValue: true,
      phase: "listening",
      durationMs: PROBE_WINDOW_MS,
      tcpBound: probe.tcpBound,
      tcpPort: probe.tcpPort,
      tcpAccepted: probe.tcpAccepted,
      udpBound: probe.udpBound,
      udpMulticastJoined: probe.udpMulticastJoined,
      udpMulticastSent: probe.udpMulticastSent,
      udpMulticastReceived: probe.udpMulticastReceived,
      addresses: probe.addresses
    });

  });
}, function (message) {
  if (active && active.message.uniqueToken === message.uniqueToken) {
    closeProbe(active);
  }
});
