package com.aboezzat.receiver;

import android.util.Log;
import android.net.wifi.WifiManager;
import android.content.Context;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/**
 * Small UPnP MediaRenderer endpoint for LAN controllers (e.g. Web Video Caster).
 * Kept separate from the existing AboEzzat HTTP receiver on port 8081.
 */
public final class DlnaMediaRenderer {
    private static final String TAG = "AboEzzatDLNA";
    private static final String GROUP = "239.255.255.250";
    private static final int SSDP_PORT = 1900;
    private static final int HTTP_PORT = 8200;
    private static final String DEVICE = "urn:schemas-upnp-org:device:MediaRenderer:1";
    private static final String AVT = "urn:schemas-upnp-org:service:AVTransport:1";
    private static final String RCS = "urn:schemas-upnp-org:service:RenderingControl:1";
    private static final String CM = "urn:schemas-upnp-org:service:ConnectionManager:1";
    private static final String DIAL = "urn:dial-multiscreen-org:service:dial:1";

    public interface Listener {
        void onSetUri(String uri, String metadata);
        void onCommand(String command);
    }

    private final String uuid;
    private final Listener listener;
    private final Context appContext;
    private final File diagnosticsFile;
    private volatile boolean running;
    private volatile String currentUri = "";
    private volatile String state = "STOPPED";
    private volatile ServerSocket httpServer;
    private volatile MulticastSocket ssdpSocket;
    private WifiManager.MulticastLock ssdpMulticastLock;
    private Thread httpThread;
    private Thread ssdpThread;
    private final ExecutorService clients = Executors.newFixedThreadPool(3);
    // SSDP sends are always serialized off the Android main thread. This avoids
    // NetworkOnMainThreadException during start/stop and prevents concurrent
    // multicast/unicast NOTIFY packets from racing on the shared socket.
    private final ExecutorService ssdpAnnouncements = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService maintenance = Executors.newSingleThreadScheduledExecutor();
    private final Map<String, EventSubscription> subscriptions = new ConcurrentHashMap<>();
    private static final class EventSubscription {
        final String sid;
        final String service;
        final URL callback;
        volatile long expiresAt;
        volatile int sequence;
        EventSubscription(String sid, String service, URL callback, long expiresAt) {
            this.sid = sid; this.service = service; this.callback = callback; this.expiresAt = expiresAt;
        }
    }

    public DlnaMediaRenderer(Context context, String stableUuid, Listener listener) {
        this.uuid = stableUuid.startsWith("uuid:") ? stableUuid : "uuid:" + stableUuid;
        this.listener = listener;
        this.appContext = context.getApplicationContext();
        this.diagnosticsFile = new File(context.getCacheDir(), "dlna-diagnostics.txt");
        diagnostic("Renderer initialized; HTTP port=" + HTTP_PORT);
    }

    private synchronized void diagnostic(String message) {
        try {
            if (diagnosticsFile.exists() && diagnosticsFile.length() > 128 * 1024L) {
                try (FileOutputStream clear = new FileOutputStream(diagnosticsFile, false)) {
                    clear.write("--- diagnostics rotated ---\n".getBytes(StandardCharsets.UTF_8));
                }
            }
            long now = System.currentTimeMillis();
            String line = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
                    .format(new Date(now)) + " " + message + "\n";
            try (FileOutputStream out = new FileOutputStream(diagnosticsFile, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
            // Keep a separate, structured Web Video Caster connection timeline.
            // Discovery packets alone are not a successful connection: reading desc.xml
            // proves the controller reached the receiver's HTTP description endpoint.
            String event = null;
            String status = null;
            if (message.startsWith("M-SEARCH from=") && message.contains("st=" + DIAL)) {
                event = "DIAL discovery request received";
                status = "dial_discovery_received";
            } else if (message.startsWith("SSDP response sent to=") && message.contains("st=" + DIAL)) {
                event = "DIAL discovery response sent";
                status = "dial_response_sent";
            } else if (message.startsWith("M-SEARCH from=")) {
                event = "SSDP discovery request received";
                status = "discovery_received";
            } else if (message.startsWith("SSDP response sent to=")) {
                event = "SSDP discovery response sent";
                status = "response_sent";
            } else if (message.startsWith("HTTP GET /desc.xml")
                    || message.startsWith("HTTP HEAD /desc.xml")
                    || message.startsWith("HTTP GET / ")
                    || message.startsWith("HTTP HEAD / ")) {
                event = "Web Video Caster/controller read device description";
                status = "description_read";
            } else if (message.startsWith("HTTP POST /control")
                    || message.startsWith("HTTP POST /avt")
                    || message.startsWith("SOAP action=")) {
                event = "DLNA control request received";
                status = "control_received";
            }
            if (message.startsWith("SSDP hotspot-unicast NOTIFY sent")) {
                event = "Hotspot gateway unicast discovery announcement sent";
                status = "hotspot_unicast_sent";
            }
            if (event != null) {
                android.content.SharedPreferences prefs = appContext.getSharedPreferences(
                        "WvcConnectionDiagnostics", Context.MODE_PRIVATE);
                org.json.JSONArray previous = new org.json.JSONArray(
                        prefs.getString("events", "[]"));
                org.json.JSONArray recent = new org.json.JSONArray();
                org.json.JSONObject item = new org.json.JSONObject();
                item.put("time", now);
                item.put("event", event);
                item.put("status", status);
                item.put("detail", message);
                recent.put(item);
                for (int i = 0; i < previous.length() && recent.length() < 3; i++) {
                    org.json.JSONObject old = previous.optJSONObject(i);
                    if (old != null) recent.put(old);
                }
                prefs.edit().putString("events", recent.toString())
                        .putString("last_status", status)
                        .putLong("last_time", now)
                        .putString("last_detail", message)
                        .apply();
            }
        } catch (Exception e) { Log.w(TAG, "Could not write diagnostics", e); }
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        try {
            ServerSocket server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(HTTP_PORT));
            httpServer = server;
            httpThread = new Thread(() -> acceptHttp(server), "AboEzzat-DLNA-HTTP");
            httpThread.setDaemon(true);
            httpThread.start();
            Log.i(TAG, "DLNA HTTP control listening on " + server.getLocalPort());
        } catch (Exception e) {
            running = false;
            Log.e(TAG, "Unable to bind DLNA HTTP control port", e);
            return;
        }
        startSsdp();
        maintenance.scheduleWithFixedDelay(() -> {
            if (running) {
                announce("ssdp:alive");
                long now = System.currentTimeMillis();
                for (EventSubscription sub : subscriptions.values()) {
                    if (sub.expiresAt <= now) subscriptions.remove(sub.sid);
                }
            }
        }, 15, 15, TimeUnit.MINUTES);
    }

    private void startSsdp() {
        try {
            WifiManager wifi = (WifiManager) appContext.getSystemService(Context.WIFI_SERVICE);
            if (wifi != null) {
                ssdpMulticastLock = wifi.createMulticastLock("AboEzzatReceiver:SSDP");
                ssdpMulticastLock.setReferenceCounted(false);
                if (!ssdpMulticastLock.isHeld()) ssdpMulticastLock.acquire();
                diagnostic("SSDP multicast lock acquired");
            }
            // Record every usable LAN interface before choosing the multicast route.
            // This is especially important when this Fire TV is attached to a phone hotspot:
            // Android may expose the client-facing interface under a SoftAP-specific name.
            List<NetworkInterface> lanInterfaces = findLanInterfaces();
            diagnostic("SSDP interface scan count=" + lanInterfaces.size());
            try {
                Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
                while (all != null && all.hasMoreElements()) {
                    NetworkInterface ni = all.nextElement();
                    StringBuilder addresses = new StringBuilder();
                    for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                        InetAddress ip = ia.getAddress();
                        if (ip instanceof Inet4Address) {
                            if (addresses.length() > 0) addresses.append(",");
                            addresses.append(ip.getHostAddress()).append("/").append(ia.getNetworkPrefixLength());
                        }
                    }
                    diagnostic("NETIF name=" + ni.getName() + " up=" + ni.isUp()
                            + " loopback=" + ni.isLoopback() + " virtual=" + ni.isVirtual()
                            + " multicast=" + ni.supportsMulticast() + " ipv4=" + addresses);
                }
            } catch (Exception scanError) {
                diagnostic("NETIF scan failed: " + scanError);
            }
            MulticastSocket socket = new MulticastSocket(null);
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(SSDP_PORT));
            diagnostic("SSDP socket bound local=" + socket.getLocalSocketAddress()
                    + " selectedInterface=" + (lanInterfaces.isEmpty() ? "system-default" : lanInterfaces.get(0).getName()));
            InetAddress group = InetAddress.getByName(GROUP);
            if (lanInterfaces.isEmpty()) {
                socket.joinGroup(group);
                diagnostic("SSDP joined multicast group using system default interface");
            } else {
                // Join every usable Wi-Fi/SoftAP LAN interface. On hotspot-hosting
                // phones Android may expose the AP as ap0/swlan0 rather than wlan0.
                for (NetworkInterface ni : lanInterfaces) {
                    try {
                        socket.joinGroup(new InetSocketAddress(group, SSDP_PORT), ni);
                        diagnostic("SSDP joined " + ni.getName());
                    } catch (Exception joinError) {
                        diagnostic("SSDP join failed on " + ni.getName() + ": " + joinError);
                    }
                }
                socket.setNetworkInterface(lanInterfaces.get(0));
            }
            ssdpSocket = socket;
            ssdpThread = new Thread(() -> listenSsdp(socket), "AboEzzat-DLNA-SSDP");
            ssdpThread.setDaemon(true);
            ssdpThread.start();
            // Remove legacy service-type cache entries created by older builds,
            // then advertise the single canonical renderer identity.
            announce("ssdp:byebye");
            announce("ssdp:alive");
        } catch (Exception e) {
            diagnostic("SSDP START FAILED: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            Log.e(TAG, "Unable to start SSDP listener", e);
        }
    }

    private void listenSsdp(MulticastSocket socket) {
        byte[] buffer = new byte[4096];
        while (running && !socket.isClosed()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String request = new String(packet.getData(), packet.getOffset(),
                        packet.getLength(), StandardCharsets.US_ASCII);
                if (!request.toUpperCase(Locale.ROOT).startsWith("M-SEARCH")) continue;
                String st = header(request, "ST");
                diagnostic("M-SEARCH from=" + packet.getAddress().getHostAddress() + ":" + packet.getPort() + " st=" + st);
                if (st == null) continue;
                List<String> targets = new ArrayList<>();
                // Advertise one canonical device identity for broad discovery.
                // The device description already exposes AVTransport, RenderingControl
                // and ConnectionManager; emitting one response per service makes some
                // DLNA controllers show the same physical receiver several times.
                if ("ssdp:all".equalsIgnoreCase(st)
                        || "upnp:rootdevice".equalsIgnoreCase(st)) {
                    targets.add("upnp:rootdevice");
                } else if (DEVICE.equalsIgnoreCase(st)) {
                    // Web Video Caster and some DLNA controllers search for the
                    // MediaRenderer device type instead of upnp:rootdevice.
                    targets.add(DEVICE);
                } else if (AVT.equalsIgnoreCase(st)) {
                    // Some controllers discover renderers by searching directly
                    // for the AVTransport service. Ignoring this ST makes a valid
                    // UPnP renderer invisible even though its description is reachable.
                    targets.add(AVT);
                } else if (RCS.equalsIgnoreCase(st)) {
                    targets.add(RCS);
                } else if (CM.equalsIgnoreCase(st)) {
                    targets.add(CM);
                } else if (DIAL.equalsIgnoreCase(st)) {
                    targets.add(DIAL);
                } else if (uuid.equalsIgnoreCase(st)) {
                    targets.add(uuid);
                }
                for (String target : targets) {
                    String usn = uuid + (target.startsWith("uuid:") ? "" : "::" + target);
                    String peerIp = lanIpForPeer(packet.getAddress());
                    String response = "HTTP/1.1 200 OK\r\n"
                            + "CACHE-CONTROL: max-age=1800\r\n"
                            + "EXT:\r\n"
                            + "LOCATION: http://" + peerIp + ":" + HTTP_PORT + "/desc.xml\r\n"
                            + (DIAL.equals(target) ? "Application-URL: http://" + peerIp + ":" + HTTP_PORT + "/apps/\r\n" : "")
                            + "SERVER: Android/1.0 UPnP/1.1 AboEzzatReceiver/1.0\r\n"
                            + "ST: " + target + "\r\nUSN: " + usn + "\r\n\r\n";
                    byte[] bytes = response.getBytes(StandardCharsets.US_ASCII);
                    DatagramPacket reply = new DatagramPacket(bytes, bytes.length,
                            packet.getAddress(), packet.getPort());
                    socket.send(reply);
                    diagnostic("SSDP response sent to=" + packet.getAddress().getHostAddress()
                            + ":" + packet.getPort() + " st=" + target
                            + " location=http://" + lanIpForPeer(packet.getAddress())
                            + ":" + HTTP_PORT + "/desc.xml");
                }
            } catch (Exception e) {
                if (running) Log.w(TAG, "SSDP receive/respond failed", e);
            }
        }
    }

    private void announce(String nts) {
        try {
            ssdpAnnouncements.execute(() -> announceOnWorker(nts));
        } catch (java.util.concurrent.RejectedExecutionException stopped) {
            Log.d(TAG, "Ignoring SSDP announcement after renderer shutdown: " + nts);
        }
    }

    private void announceOnWorker(String nts) {
        MulticastSocket socket = ssdpSocket;
        if (socket == null || socket.isClosed()) return;
        try {
            InetAddress group = InetAddress.getByName(GROUP);
            // Purge identities announced by older builds so controllers do not
            // retain several AboEzzat Receiver rows for the same physical device.
            // Advertise every supported UPnP identity. Some controllers (including
            // TV casting apps) listen for NOTIFY advertisements and do not issue
            // M-SEARCH for every service type.
            String[] targets = new String[] {"upnp:rootdevice", DEVICE, AVT, RCS, CM};
            NetworkInterface outgoing = findLanInterface();
            if (outgoing != null) socket.setNetworkInterface(outgoing);
            String location = "http://" + lanIp(outgoing) + ":" + HTTP_PORT + "/desc.xml";
            for (String target : targets) {
                String usn = uuid + (target.startsWith("uuid:") ? "" : "::" + target);
                String msg = "NOTIFY * HTTP/1.1\r\nHOST: " + GROUP + ":" + SSDP_PORT
                        + "\r\nCACHE-CONTROL: max-age=1800\r\n"
                        + "LOCATION: " + location + "\r\n"
                        + "NT: " + target + "\r\nNTS: " + nts
                        + "\r\nSERVER: Android/1.0 UPnP/1.1 AboEzzatReceiver/1.0\r\n"
                        + "USN: " + usn + "\r\n\r\n";
                byte[] data = msg.getBytes(StandardCharsets.US_ASCII);
                socket.send(new DatagramPacket(data, data.length, group, SSDP_PORT));
                diagnostic("SSDP NOTIFY sent nts=" + nts + " nt=" + target
                        + " interface=" + (outgoing == null ? "system-default" : outgoing.getName())
                        + " location=" + location + " destination=" + GROUP + ":" + SSDP_PORT);
            }
            // A phone hosting the Wi-Fi hotspot may not receive multicast packets
            // from its own SoftAP clients. Send an additional unicast SSDP alive/byebye
            // notice to the Wi-Fi gateway so a controller listening on the hotspot
            // owner can discover this renderer without changing normal multicast DLNA.
            sendHotspotGatewayAnnouncement(socket, nts, targets, location);
        } catch (Exception e) {
            diagnostic("SSDP NOTIFY FAILED nts=" + nts + " error="
                    + e.getClass().getSimpleName() + ": " + e.getMessage());
            Log.w(TAG, "SSDP announce failed", e);
        }
    }

    private void sendHotspotGatewayAnnouncement(MulticastSocket socket, String nts,
            String[] targets, String location) {
        try {
            WifiManager wifi = (WifiManager) appContext.getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) {
                diagnostic("SSDP hotspot-unicast skipped reason=no-wifi-service");
                return;
            }
            android.net.DhcpInfo dhcp = wifi.getDhcpInfo();
            if (dhcp == null || dhcp.gateway == 0) {
                diagnostic("SSDP hotspot-unicast skipped reason=no-dhcp-gateway");
                return;
            }
            int gateway = dhcp.gateway;
            byte[] address = new byte[] {
                    (byte) (gateway & 0xff),
                    (byte) ((gateway >> 8) & 0xff),
                    (byte) ((gateway >> 16) & 0xff),
                    (byte) ((gateway >> 24) & 0xff)
            };
            InetAddress destination = InetAddress.getByAddress(address);
            if (!destination.isSiteLocalAddress() || destination.isAnyLocalAddress()
                    || destination.isLoopbackAddress() || destination.isMulticastAddress()) {
                diagnostic("SSDP hotspot-unicast skipped reason=invalid-gateway value="
                        + destination.getHostAddress());
                return;
            }
            for (String target : targets) {
                String usn = uuid + "::" + target;
                String msg = "NOTIFY * HTTP/1.1\r\nHOST: " + GROUP + ":" + SSDP_PORT
                        + "\r\nCACHE-CONTROL: max-age=1800\r\n"
                        + "LOCATION: " + location + "\r\n"
                        + "NT: " + target + "\r\nNTS: " + nts
                        + "\r\nSERVER: Android/1.0 UPnP/1.1 AboEzzatReceiver/1.0\r\n"
                        + "USN: " + usn + "\r\n\r\n";
                byte[] data = msg.getBytes(StandardCharsets.US_ASCII);
                socket.send(new DatagramPacket(data, data.length, destination, SSDP_PORT));
                diagnostic("SSDP hotspot-unicast NOTIFY sent nts=" + nts + " nt=" + target
                        + " gateway=" + destination.getHostAddress() + ":" + SSDP_PORT
                        + " location=" + location);
            }
        } catch (Exception e) {
            diagnostic("SSDP hotspot-unicast FAILED nts=" + nts + " error="
                    + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private void acceptHttp(ServerSocket server) {
        while (running && !server.isClosed()) {
            try {
                Socket client = server.accept();
                clients.execute(() -> serve(client));
            } catch (Exception e) {
                if (running) Log.w(TAG, "DLNA accept failed", e);
            }
        }
    }

    private void serve(Socket socket) {
        try (Socket client = socket) {
            client.setSoTimeout(7000);
            InputStream in = client.getInputStream();
            String requestLine = readLine(in);
            if (requestLine == null) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0].toUpperCase(Locale.ROOT);
            String path = parts[1].split("\\?", 2)[0];
            Map<String,String> headers = new HashMap<>();
            String line;
            int length = 0;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                    String value = line.substring(colon + 1).trim();
                    headers.put(key, value);
                    if ("content-length".equals(key)) {
                        try { length = Integer.parseInt(value); }
                        catch (Exception ignored) { length = -1; }
                    }
                }
            }
            String transferEncoding = headers.get("transfer-encoding");
            byte[] bodyBytes;
            if (transferEncoding != null && transferEncoding.toLowerCase(Locale.ROOT).contains("chunked")) {
                bodyBytes = readChunkedBody(in, 65536);
            } else {
                if (length < 0) {
                    diagnostic("REJECT method=" + method + " path=" + path + " reason=invalid-content-length");
                    respond(client, 400, "text/plain", "Invalid Content-Length");
                    return;
                }
                if (length > 65536) {
                    diagnostic("REJECT method=" + method + " path=" + path + " reason=body-too-large length=" + length);
                    respond(client, 413, "text/plain", "Request body too large");
                    return;
                }
                bodyBytes = new byte[length];
                int read = 0;
                while (read < length) {
                    int n = in.read(bodyBytes, read, length - read);
                    if (n < 0) throw new EOFException("Incomplete HTTP request body");
                    read += n;
                }
            }
            String body = new String(bodyBytes, StandardCharsets.UTF_8);
            diagnostic("HTTP " + method + " " + path + " SOAPAction=" + safeSoapAction(headers.get("soapaction"))
                    + " contentLength=" + length + " transferEncoding=" + (transferEncoding == null ? "none" : transferEncoding)
                    + " bodyBytes=" + bodyBytes.length);
            if ("GET".equals(method) || "HEAD".equals(method)) {
                if ("/diagnostics.txt".equals(path)) {
                    respond(client, 200, "text/plain; charset=utf-8", "HEAD".equals(method) ? "" : readDiagnostics());
                    return;
                }
                String xml = "/desc.xml".equals(path) || "/".equals(path) ? description()
                        : "/avt.xml".equals(path) ? avtScpd()
                        : "/rcs.xml".equals(path) ? rcsScpd()
                        : "/cm.xml".equals(path) ? cmScpd()
                        : "/dial.xml".equals(path) ? dialScpd() : null;
                if (xml == null) respond(client, 404, "text/plain", "");
                else respond(client, 200, "text/xml; charset=utf-8", "HEAD".equals(method) ? "" : xml);
            } else if ("POST".equals(method) && path.startsWith("/ctl/")) {
                handleSoap(client, headers, body);
            } else if ("SUBSCRIBE".equals(method) || "UNSUBSCRIBE".equals(method)) {
                String sid = headers.get("sid");
                String service = path.contains("AVTransport") ? "AVTransport"
                        : path.contains("RenderingControl") ? "RenderingControl" : "ConnectionManager";
                if ("UNSUBSCRIBE".equals(method)) {
                    if (sid != null) subscriptions.remove(sid);
                    respondExtra(client, 200, "text/plain", "", Collections.emptyMap());
                } else if (sid != null) {
                    EventSubscription existing = subscriptions.get(sid);
                    if (existing == null) { respond(client, 412, "text/plain", ""); return; }
                    existing.expiresAt = System.currentTimeMillis() + 1800000L;
                    Map<String,String> renewal = new HashMap<>();
                    renewal.put("SID", sid); renewal.put("TIMEOUT", "Second-1800");
                    respondExtra(client, 200, "text/plain", "", renewal);
                } else {
                    String callbackHeader = headers.get("callback");
                    String nt = headers.get("nt");
                    if (callbackHeader == null || !"upnp:event".equalsIgnoreCase(nt)
                            || !callbackHeader.startsWith("<") || !callbackHeader.endsWith(">")) {
                        respond(client, 412, "text/plain", ""); return;
                    }
                    URL callback = new URL(callbackHeader.substring(1, callbackHeader.length() - 1));
                    if (!"http".equalsIgnoreCase(callback.getProtocol())) {
                        respond(client, 412, "text/plain", ""); return;
                    }
                    String newSid = "uuid:" + UUID.randomUUID();
                    subscriptions.put(newSid, new EventSubscription(newSid, service, callback,
                            System.currentTimeMillis() + 1800000L));
                    Map<String,String> subscription = new HashMap<>();
                    subscription.put("SID", newSid);
                    subscription.put("TIMEOUT", "Second-1800");
                    respondExtra(client, 200, "text/plain", "", subscription);
                    notifySubscription(subscriptions.get(newSid));
                }
            } else {
                respond(client, 405, "text/plain", "");
            }
        } catch (Exception e) {
            diagnostic("HTTP ERROR " + e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()));
            Log.w(TAG, "DLNA HTTP request failed", e);
        }
    }

    private void handleSoap(Socket client, Map<String,String> headers, String body) throws Exception {
        String actionHeader = headers.get("soapaction");
        String action = actionHeader == null ? "" : actionHeader.substring(actionHeader.lastIndexOf('#') + 1).replace("\"", "").trim();
        Map<String,String> args = parseArgs(body);
        if (action.isEmpty()) {
            action = findSoapAction(body);
        }
        Log.i(TAG, "SOAP request action=" + action + " args=" + args.keySet());
        diagnostic("SOAP action=" + action + " argumentNames=" + args.keySet());
        String response;
        switch (action) {
            case "SetAVTransportURI":
                String uri = args.get("CurrentURI");
                uri = uri == null ? "" : uri.trim();
                boolean validUri = false;
                try {
                    URL parsed = new URL(uri);
                    validUri = ("http".equalsIgnoreCase(parsed.getProtocol())
                            || "https".equalsIgnoreCase(parsed.getProtocol()))
                            && parsed.getHost() != null && !parsed.getHost().trim().isEmpty();
                } catch (Exception ignored) { }
                if (!validUri) {
                    Log.w(TAG, "SetAVTransportURI rejected: CurrentURI missing or not a valid HTTP(S) URL; args=" + args.keySet());
                    soapFault(client, 402, "Invalid CurrentURI");
                    return;
                }
                currentUri = uri;
                state = "STOPPED";
                String metadata = args.get("CurrentURIMetaData");
                // Record safe WVC handoff diagnostics without logging signed query
                // parameters, cookies, or the metadata payload itself.
                String endpointShape = "invalid";
                try {
                    URL parsedEndpoint = new URL(uri);
                    endpointShape = "host=" + parsedEndpoint.getHost()
                            + ", path=" + parsedEndpoint.getPath()
                            + ", queryPresent=" + (parsedEndpoint.getQuery() != null);
                } catch (Exception ignored) { }
                String metadataShape = metadata == null ? "empty"
                        : "chars=" + metadata.length()
                        + ", hasRes=" + metadata.toLowerCase(java.util.Locale.ROOT).contains("<res")
                        + ", hasCdata=" + metadata.contains("<![CDATA[")
                        + ", hasEscapedXml=" + metadata.contains("&lt;")
                        + ", hasHttpHeader=" + metadata.toLowerCase(java.util.Locale.ROOT).contains("http-header");
                diagnostic("SetAVTransportURI received {" + endpointShape
                        + "}; metadata={" + metadataShape + "}");
                Log.i(TAG, "SetAVTransportURI endpoint={" + endpointShape
                        + "}; metadata={" + metadataShape + "}");
                listener.onSetUri(uri, metadata);
                notifyAvTransportChanged();
                response = soapResponse(action, AVT, "");
                break;
            case "Play":
                state = "PLAYING"; listener.onCommand("play");
                notifyAvTransportChanged();
                response = soapResponse(action, AVT, "");
                break;
            case "Pause":
                state = "PAUSED_PLAYBACK"; listener.onCommand("pause");
                notifyAvTransportChanged();
                response = soapResponse(action, AVT, "");
                break;
            case "Stop":
                state = "STOPPED"; listener.onCommand("stop");
                notifyAvTransportChanged();
                response = soapResponse(action, AVT, "");
                break;
            case "Seek":
                String unit = args.get("Unit");
                if (!"REL_TIME".equalsIgnoreCase(unit) && !"ABS_TIME".equalsIgnoreCase(unit)) {
                    soapFault(client, 710, "Seek mode not supported");
                    return;
                }
                String target = args.get("Target");
                long ms = parseTime(target);
                if (ms < 0L) {
                    soapFault(client, 402, "Invalid Seek Target");
                    return;
                }
                listener.onCommand("seek:" + ms);
                response = soapResponse(action, AVT, "");
                break;
            case "GetTransportInfo":
                response = soapResponse(action, AVT, "<CurrentTransportState>" + state
                        + "</CurrentTransportState><CurrentTransportStatus>OK</CurrentTransportStatus><CurrentSpeed>1</CurrentSpeed>");
                break;
            case "GetPositionInfo":
                long positionMs = playbackValue("position_ms", 0L);
                String positionTime = upnpTime(positionMs);
                String durationTime = upnpTime(playbackValue("duration_ms", 0L));
                response = soapResponse(action, AVT, "<Track>1</Track><TrackDuration>" + durationTime + "</TrackDuration>"
                        + "<TrackMetaData></TrackMetaData><TrackURI>" + xml(currentUri) + "</TrackURI>"
                        + "<RelTime>" + positionTime + "</RelTime><AbsTime>" + positionTime + "</AbsTime><RelCount>0</RelCount><AbsCount>0</AbsCount>");
                break;
            case "GetMediaInfo":
                response = soapResponse(action, AVT, "<NrTracks>" + (currentUri.isEmpty() ? "0" : "1")
                        + "</NrTracks><MediaDuration>" + upnpTime(playbackValue("duration_ms", 0L)) + "</MediaDuration><CurrentURI>" + xml(currentUri)
                        + "</CurrentURI><CurrentURIMetaData></CurrentURIMetaData><PlayMedium>NETWORK</PlayMedium>"
                        + "<RecordMedium>NOT_IMPLEMENTED</RecordMedium><WriteStatus>NOT_IMPLEMENTED</WriteStatus>");
                break;
            case "GetVolume":
                response = soapResponse(action, RCS, "<CurrentVolume>" + playbackValue("volume_percent", 100L) + "</CurrentVolume>");
                break;
            case "SetVolume":
                int requestedVolume;
                try { requestedVolume = Integer.parseInt(args.getOrDefault("DesiredVolume", "100")); }
                catch (Exception invalid) { soapFault(client, 402, "Invalid DesiredVolume"); return; }
                requestedVolume = Math.max(0, Math.min(100, requestedVolume));
                android.content.SharedPreferences volumePrefs =
                        appContext.getSharedPreferences("AboEzzatDlnaState", Context.MODE_PRIVATE);
                long previousVolume = playbackValue("volume_percent", 100L);
                android.content.SharedPreferences.Editor volumeEdit = volumePrefs.edit()
                        .putLong("volume_percent", requestedVolume);
                if (requestedVolume > 0) {
                    volumeEdit.putLong("volume_before_mute_percent", requestedVolume);
                } else if (previousVolume > 0) {
                    volumeEdit.putLong("volume_before_mute_percent", previousVolume);
                }
                volumeEdit.apply();
                listener.onCommand("volume:" + requestedVolume);
                response = soapResponse(action, RCS, "");
                break;
            case "GetMute":
                response = soapResponse(action, RCS, "<CurrentMute>" + (playbackValue("volume_percent", 100L) == 0L ? "1" : "0") + "</CurrentMute>");
                break;
            case "SetMute":
                boolean requestedMute = "1".equals(args.get("DesiredMute")) || "true".equalsIgnoreCase(args.get("DesiredMute"));
                android.content.SharedPreferences mutePrefs =
                        appContext.getSharedPreferences("AboEzzatDlnaState", Context.MODE_PRIVATE);
                long currentVolume = playbackValue("volume_percent", 100L);
                long restoredVolume = Math.max(1L, Math.min(100L,
                        playbackValue("volume_before_mute_percent", 100L)));
                if (requestedMute) {
                    android.content.SharedPreferences.Editor muteEdit = mutePrefs.edit().putLong("volume_percent", 0L);
                    if (currentVolume > 0L) muteEdit.putLong("volume_before_mute_percent", currentVolume);
                    muteEdit.apply();
                    listener.onCommand("volume:0");
                } else {
                    mutePrefs.edit().putLong("volume_percent", restoredVolume)
                            .putLong("volume_before_mute_percent", restoredVolume).apply();
                    listener.onCommand("volume:" + restoredVolume);
                }
                response = soapResponse(action, RCS, "");
                break;
            case "GetCurrentConnectionIDs":
                response = soapResponse(action, CM, "<ConnectionIDs>0</ConnectionIDs>");
                break;
            case "GetCurrentConnectionInfo":
                int connectionId;
                try { connectionId = Integer.parseInt(args.getOrDefault("ConnectionID", "-1")); }
                catch (Exception invalid) { soapFault(client, 402, "Invalid ConnectionID"); return; }
                if (connectionId != 0) { soapFault(client, 706, "Invalid connection reference"); return; }
                response = soapResponse(action, CM, "<RcsID>0</RcsID><AVTransportID>0</AVTransportID>"
                        + "<ProtocolInfo>http-get:*:*:*</ProtocolInfo><PeerConnectionManager></PeerConnectionManager>"
                        + "<PeerConnectionID>-1</PeerConnectionID><Direction>Input</Direction><Status>OK</Status>");
                break;
            case "GetProtocolInfo":
                response = soapResponse(action, CM, "<Source></Source><Sink>http-get:*:*:*</Sink>");
                break;
            default:
                soapFault(client, 401, "Invalid Action"); return;
        }
        respond(client, 200, "text/xml; charset=utf-8", response);
    }

    private void notifyAvTransportChanged() {
        for (EventSubscription sub : subscriptions.values()) {
            if ("AVTransport".equals(sub.service)) clients.execute(() -> notifySubscription(sub));
        }
    }

    private void notifySubscription(EventSubscription sub) {
        if (sub == null || !running || sub.expiresAt <= System.currentTimeMillis()) return;
        HttpURLConnection connection = null;
        try {
            String property = "<e:propertyset xmlns:e=\"urn:schemas-upnp-org:event-1-0\">"
                    + "<e:property><LastChange></LastChange></e:property>"
                    + "<e:property><TransportState>" + xml(state) + "</TransportState></e:property>"
                    + "<e:property><AVTransportURI>" + xml(currentUri) + "</AVTransportURI></e:property>"
                    + "</e:propertyset>";
            connection = (HttpURLConnection) sub.callback.openConnection();
            connection.setRequestMethod("NOTIFY");
            connection.setConnectTimeout(2500);
            connection.setReadTimeout(2500);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
            connection.setRequestProperty("NT", "upnp:event");
            connection.setRequestProperty("NTS", "upnp:propchange");
            connection.setRequestProperty("SID", sub.sid);
            connection.setRequestProperty("SEQ", String.valueOf(sub.sequence++));
            byte[] data = property.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(data); }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) Log.w(TAG, "GENA callback returned HTTP " + code);
        } catch (Exception e) {
            Log.w(TAG, "GENA notification failed", e);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String safeSoapAction(String value) {
        if (value == null) return "none";
        int hash = value.lastIndexOf('#');
        String action = hash >= 0 ? value.substring(hash + 1) : value;
        action = action.replace("\"", "").trim();
        return action.length() > 100 ? action.substring(0, 100) : action;
    }

    private String readDiagnostics() {
        try {
            if (!diagnosticsFile.exists()) return "No DLNA diagnostics yet\n";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = new FileInputStream(diagnosticsFile)) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        } catch (Exception e) { return "Unable to read diagnostics: " + e.getClass().getSimpleName(); }
    }

    private byte[] readChunkedBody(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            String sizeLine = readLine(in);
            if (sizeLine == null) throw new EOFException("Missing chunk size");
            int extension = sizeLine.indexOf(';');
            String sizeText = (extension >= 0 ? sizeLine.substring(0, extension) : sizeLine).trim();
            long size;
            try { size = Long.parseLong(sizeText, 16); }
            catch (Exception e) { throw new IOException("Invalid chunk size"); }
            if (size < 0 || size > maxBytes - out.size()) throw new IOException("Chunked body exceeds limit");
            if (size == 0) {
                String trailer;
                while ((trailer = readLine(in)) != null && !trailer.isEmpty()) { }
                break;
            }
            byte[] chunk = new byte[(int) size];
            int offset = 0;
            while (offset < chunk.length) {
                int n = in.read(chunk, offset, chunk.length - offset);
                if (n < 0) throw new EOFException("Incomplete chunk");
                offset += n;
            }
            out.write(chunk);
            String terminator = readLine(in);
            if (terminator == null || !terminator.isEmpty()) throw new IOException("Invalid chunk terminator");
        }
        return out.toByteArray();
    }

    private String findSoapAction(String body) {
        try {
            XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
            parser.setInput(new StringReader(body));
            boolean inBody = false;
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.getEventType() == XmlPullParser.START_TAG) {
                    String name = localXmlName(parser.getName());
                    if ("Body".equals(name)) inBody = true;
                    else if (inBody) return name;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to identify SOAP action from body", e);
        }
        return "";
    }

    // XmlPullParser may return qualified names (for example "s:Body").
    // UPnP SOAP argument matching must use the local name regardless of prefix.
    private String localXmlName(String qualifiedName) {
        if (qualifiedName == null) return "";
        int colon = qualifiedName.indexOf(':');
        return colon >= 0 ? qualifiedName.substring(colon + 1) : qualifiedName;
    }

    private Map<String,String> parseArgs(String body) throws Exception {
        Map<String,String> result = new HashMap<>();
        XmlPullParser p = XmlPullParserFactory.newInstance().newPullParser();
        p.setInput(new StringReader(body));
        int actionDepth = -1;
        int argDepth = -1;
        String key = null;
        StringBuilder value = new StringBuilder();
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.getEventType() == XmlPullParser.START_TAG) {
                String name = localXmlName(p.getName());
                if (actionDepth < 0 && !"Envelope".equals(name) && !"Body".equals(name)) {
                    actionDepth = p.getDepth();
                } else if (actionDepth >= 0 && p.getDepth() == actionDepth + 1) {
                    key = name;
                    argDepth = p.getDepth();
                    value.setLength(0);
                }
            } else if ((p.getEventType() == XmlPullParser.TEXT
                    || p.getEventType() == XmlPullParser.CDSECT
                    || p.getEventType() == XmlPullParser.ENTITY_REF) && key != null) {
                String text = p.getText();
                if (text != null) value.append(text);
            } else if (p.getEventType() == XmlPullParser.END_TAG && key != null && p.getDepth() == argDepth) {
                result.put(key, value.toString());
                key = null;
                argDepth = -1;
            }
        }
        return result;
    }

    private String description() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<root xmlns=\"urn:schemas-upnp-org:device-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion>"
                + "<device><deviceType>" + DEVICE + "</deviceType><friendlyName>AboEzzat Receiver</friendlyName>"
                + "<manufacturer>AboEzzat</manufacturer><modelName>AboEzzat Receiver</modelName><UDN>" + uuid + "</UDN>"
                + "<serviceList>"
                + service(AVT, "AVTransport", "/avt.xml", "/ctl/avt")
                + service(RCS, "RenderingControl", "/rcs.xml", "/ctl/rcs")
                + service(CM, "ConnectionManager", "/cm.xml", "/ctl/cm")
                + dialService()
                + "</serviceList></device></root>";
    }
    private String service(String type, String id, String scpd, String ctl) {
        return "<service><serviceType>" + type + "</serviceType><serviceId>urn:upnp-org:serviceId:" + id
                + "</serviceId><SCPDURL>" + scpd + "</SCPDURL><controlURL>" + ctl
                + "</controlURL><eventSubURL>/evt/" + id + "</eventSubURL></service>";
    }
    private String dialService() {
        return "<service><serviceType>" + DIAL + "</serviceType>"
                + "<serviceId>urn:dial-multiscreen-org:serviceId:dial</serviceId>"
                + "<SCPDURL>/dial.xml</SCPDURL><controlURL>/apps/</controlURL>"
                + "<eventSubURL>/evt/DIAL</eventSubURL></service>";
    }
    private String dialScpd() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<scpd xmlns=\"urn:schemas-upnp-org:service-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion>"
                + "<actionList></actionList><serviceStateTable></serviceStateTable></scpd>";
    }

    private String avtScpd() {
        // Publish a complete AVTransport:1 service description. UPnP control points
        // validate every action argument's relatedStateVariable against this table;
        // omitting it makes otherwise implemented actions appear unsupported.
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<scpd xmlns=\"urn:schemas-upnp-org:service-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><actionList>"
                + action("SetAVTransportURI", "InstanceID:in:A_ARG_TYPE_InstanceID CurrentURI:in:AVTransportURI CurrentURIMetaData:in:AVTransportURIMetaData")
                + action("Play", "InstanceID:in:A_ARG_TYPE_InstanceID Speed:in:TransportPlaySpeed")
                + action("Pause", "InstanceID:in:A_ARG_TYPE_InstanceID")
                + action("Stop", "InstanceID:in:A_ARG_TYPE_InstanceID")
                + action("Seek", "InstanceID:in:A_ARG_TYPE_InstanceID Unit:in:A_ARG_TYPE_SeekMode Target:in:A_ARG_TYPE_SeekTarget")
                + action("GetTransportInfo", "InstanceID:in:A_ARG_TYPE_InstanceID CurrentTransportState:out:TransportState CurrentTransportStatus:out:TransportStatus CurrentSpeed:out:TransportPlaySpeed")
                + action("GetPositionInfo", "InstanceID:in:A_ARG_TYPE_InstanceID Track:out:NumberOfTracks TrackDuration:out:CurrentTrackDuration TrackMetaData:out:CurrentTrackMetaData TrackURI:out:CurrentTrackURI RelTime:out:RelativeTimePosition AbsTime:out:AbsoluteTimePosition RelCount:out:RelativeCounterPosition AbsCount:out:AbsoluteCounterPosition")
                + action("GetMediaInfo", "InstanceID:in:A_ARG_TYPE_InstanceID NrTracks:out:NumberOfTracks MediaDuration:out:CurrentMediaDuration CurrentURI:out:AVTransportURI CurrentURIMetaData:out:AVTransportURIMetaData PlayMedium:out:PlaybackStorageMedium RecordMedium:out:RecordStorageMedium WriteStatus:out:RecordMediumWriteStatus")
                + "</actionList><serviceStateTable>"
                + stateVariable("A_ARG_TYPE_InstanceID", "ui4", null)
                + stateVariable("AVTransportURI", "string", null)
                + stateVariable("AVTransportURIMetaData", "string", null)
                + stateVariable("TransportState", "string", "<allowedValueList><allowedValue>STOPPED</allowedValue><allowedValue>PLAYING</allowedValue><allowedValue>TRANSITIONING</allowedValue><allowedValue>PAUSED_PLAYBACK</allowedValue><allowedValue>NO_MEDIA_PRESENT</allowedValue></allowedValueList>", true)
                + stateVariable("TransportStatus", "string", "<allowedValueList><allowedValue>OK</allowedValue><allowedValue>ERROR_OCCURRED</allowedValue></allowedValueList>")
                + stateVariable("TransportPlaySpeed", "string", "<allowedValueList><allowedValue>1</allowedValue></allowedValueList>")
                + stateVariable("A_ARG_TYPE_SeekMode", "string", "<allowedValueList><allowedValue>ABS_TIME</allowedValue><allowedValue>REL_TIME</allowedValue><allowedValue>TRACK_NR</allowedValue></allowedValueList>")
                + stateVariable("A_ARG_TYPE_SeekTarget", "string", null)
                + stateVariable("NumberOfTracks", "ui4", null)
                + stateVariable("CurrentTrackDuration", "string", null)
                + stateVariable("CurrentTrackMetaData", "string", null)
                + stateVariable("CurrentTrackURI", "string", null)
                + stateVariable("RelativeTimePosition", "string", null)
                + stateVariable("AbsoluteTimePosition", "string", null)
                + stateVariable("RelativeCounterPosition", "i4", null)
                + stateVariable("AbsoluteCounterPosition", "i4", null)
                + stateVariable("CurrentMediaDuration", "string", null)
                + stateVariable("PlaybackStorageMedium", "string", null)
                + stateVariable("RecordStorageMedium", "string", null)
                + stateVariable("RecordMediumWriteStatus", "string", null)
                + "</serviceStateTable></scpd>";
    }

    private String stateVariable(String name, String dataType, String constraints) {
        return stateVariable(name, dataType, constraints, false);
    }

    private String stateVariable(String name, String dataType, String constraints, boolean sendEvents) {
        return "<stateVariable sendEvents=\"" + (sendEvents ? "yes" : "no") + "\"><name>"
                + name + "</name><dataType>" + dataType + "</dataType>"
                + (constraints == null ? "" : constraints) + "</stateVariable>";
    }
    private String action(String name, String args) {
        StringBuilder b = new StringBuilder("<action><name>").append(name).append("</name>");
        if (args != null && !args.trim().isEmpty()) {
            b.append("<argumentList>");
            for (String spec : args.split(" ")) {
                String[] parts = spec.split(":", 3);
                if (parts.length != 3) continue;
                b.append("<argument><name>").append(parts[0])
                        .append("</name><direction>").append(parts[1])
                        .append("</direction><relatedStateVariable>").append(parts[2])
                        .append("</relatedStateVariable></argument>");
            }
            b.append("</argumentList>");
        }
        return b.append("</action>").toString();
    }
    private String rcsScpd() {
        return "<?xml version=\"1.0\"?><scpd xmlns=\"urn:schemas-upnp-org:service-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><actionList>"
                + action("GetVolume", "InstanceID:in:A_ARG_TYPE_InstanceID Channel:in:A_ARG_TYPE_Channel CurrentVolume:out:Volume")
                + action("SetVolume", "InstanceID:in:A_ARG_TYPE_InstanceID Channel:in:A_ARG_TYPE_Channel DesiredVolume:in:Volume")
                + action("GetMute", "InstanceID:in:A_ARG_TYPE_InstanceID Channel:in:A_ARG_TYPE_Channel CurrentMute:out:Mute")
                + action("SetMute", "InstanceID:in:A_ARG_TYPE_InstanceID Channel:in:A_ARG_TYPE_Channel DesiredMute:in:Mute")
                + "</actionList><serviceStateTable>"
                + "<stateVariable sendEvents=\"no\"><name>A_ARG_TYPE_InstanceID</name><dataType>ui4</dataType></stateVariable>"
                + "<stateVariable sendEvents=\"no\"><name>A_ARG_TYPE_Channel</name><dataType>string</dataType><allowedValueList><allowedValue>Master</allowedValue></allowedValueList></stateVariable>"
                + "<stateVariable sendEvents=\"yes\"><name>Volume</name><dataType>ui2</dataType><allowedValueRange><minimum>0</minimum><maximum>100</maximum></allowedValueRange></stateVariable>"
                + "<stateVariable sendEvents=\"yes\"><name>Mute</name><dataType>boolean</dataType></stateVariable>"
                + "</serviceStateTable></scpd>";
    }
    private String cmScpd() {
        return "<?xml version=\"1.0\"?><scpd xmlns=\"urn:schemas-upnp-org:service-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion><actionList>"
                + action("GetProtocolInfo", "Source:out:SourceProtocolInfo Sink:out:SinkProtocolInfo")
                + action("GetCurrentConnectionIDs", "ConnectionIDs:out:CurrentConnectionIDs")
                + action("GetCurrentConnectionInfo", "ConnectionID:in:A_ARG_TYPE_ConnectionID RcsID:out:A_ARG_TYPE_RcsID AVTransportID:out:A_ARG_TYPE_AVTransportID ProtocolInfo:out:A_ARG_TYPE_ProtocolInfo PeerConnectionManager:out:A_ARG_TYPE_ConnectionManager PeerConnectionID:out:A_ARG_TYPE_ConnectionID Direction:out:A_ARG_TYPE_Direction Status:out:A_ARG_TYPE_ConnectionStatus")
                + "</actionList><serviceStateTable>"
                + stateVariable("SourceProtocolInfo", "string", null)
                + stateVariable("SinkProtocolInfo", "string", null)
                + stateVariable("CurrentConnectionIDs", "string", null)
                + stateVariable("A_ARG_TYPE_ConnectionID", "i4", null)
                + stateVariable("A_ARG_TYPE_RcsID", "i4", null)
                + stateVariable("A_ARG_TYPE_AVTransportID", "i4", null)
                + stateVariable("A_ARG_TYPE_ProtocolInfo", "string", null)
                + stateVariable("A_ARG_TYPE_ConnectionManager", "string", null)
                + stateVariable("A_ARG_TYPE_Direction", "string", "<allowedValueList><allowedValue>Input</allowedValue><allowedValue>Output</allowedValue></allowedValueList>")
                + stateVariable("A_ARG_TYPE_ConnectionStatus", "string", "<allowedValueList><allowedValue>OK</allowedValue><allowedValue>ContentFormatMismatch</allowedValue><allowedValue>InsufficientBandwidth</allowedValue><allowedValue>UnreliableChannel</allowedValue><allowedValue>Unknown</allowedValue></allowedValueList>")
                + "</serviceStateTable></scpd>";
    }
    private String soapResponse(String action, String service, String inner) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:"
                + action + "Response xmlns:u=\"" + service + "\">" + inner
                + "</u:" + action + "Response></s:Body></s:Envelope>";
    }
    private void soapFault(Socket c, int code, String desc) throws Exception {
        Log.w(TAG, "Returning UPnP SOAP fault " + code + ": " + desc);
        diagnostic("SOAP FAULT code=" + code + " description=" + desc);
        String b = "<?xml version=\"1.0\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring><detail><UPnPError xmlns=\"urn:schemas-upnp-org:control-1-0\"><errorCode>"
                + code + "</errorCode><errorDescription>" + desc + "</errorDescription></UPnPError></detail></s:Fault></s:Body></s:Envelope>";
        respond(c, 500, "text/xml; charset=utf-8", b);
    }
    private void respond(Socket c, int status, String type, String body) throws Exception {
        respondExtra(c, status, type, body, Collections.emptyMap());
    }
    private void respondExtra(Socket c, int status, String type, String body, Map<String,String> extra) throws Exception {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        OutputStream out = c.getOutputStream();
        String reason = status == 200 ? "OK" : status == 404 ? "Not Found" : status == 405 ? "Method Not Allowed" : "Internal Server Error";
        StringBuilder h = new StringBuilder("HTTP/1.1 ").append(status).append(" ").append(reason)
                .append("\r\nContent-Type: ").append(type).append("\r\nContent-Length: ").append(data.length)
                .append("\r\nConnection: close\r\n");
        for (Map.Entry<String,String> e : extra.entrySet()) h.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        out.write(h.append("\r\n").toString().getBytes(StandardCharsets.US_ASCII));
        out.write(data); out.flush();
    }
    private String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1 && c != '\n') { if (c != '\r') { if (b.size() > 8192) throw new IOException("line too long"); b.write(c); } }
        return c == -1 && b.size() == 0 ? null : b.toString("UTF-8");
    }
    private String header(String request, String name) {
        for (String line : request.split("\r?\n")) {
            int i = line.indexOf(':');
            if (i > 0 && name.equalsIgnoreCase(line.substring(0, i).trim())) return line.substring(i + 1).trim();
        }
        return null;
    }
    private String lanIpForPeer(InetAddress peer) {
        try {
            if (!(peer instanceof Inet4Address)) return lanIp();
            byte[] remote = peer.getAddress();
            for (NetworkInterface ni : findLanInterfaces()) {
                for (InterfaceAddress address : ni.getInterfaceAddresses()) {
                    InetAddress candidate = address.getAddress();
                    if (!(candidate instanceof Inet4Address) || !candidate.isSiteLocalAddress()) continue;
                    byte[] own = candidate.getAddress();
                    if (own.length != remote.length) continue;
                    int prefix = address.getNetworkPrefixLength();
                    if (prefix < 1 || prefix > 32) continue;
                    int wholeBytes = prefix / 8;
                    int remainingBits = prefix % 8;
                    boolean sameSubnet = true;
                    for (int i = 0; i < wholeBytes; i++) {
                        if (own[i] != remote[i]) { sameSubnet = false; break; }
                    }
                    if (sameSubnet && remainingBits > 0) {
                        int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                        sameSubnet = ((own[wholeBytes] & 0xFF) & mask)
                                == ((remote[wholeBytes] & 0xFF) & mask);
                    }
                    if (sameSubnet) {
                        String selected = candidate.getHostAddress();
                        diagnostic("SSDP peer " + peer.getHostAddress() + " mapped to "
                                + ni.getName() + "/" + selected + "/" + prefix);
                        return selected;
                    }
                }
            }
            diagnostic("No local subnet match for SSDP peer " + peer.getHostAddress()
                    + "; using primary LAN address");
        } catch (Exception e) { diagnostic("Peer interface selection failed: " + e); }
        return lanIp();
    }
    private boolean hasLanIpv4(NetworkInterface ni) {
        try {
            if (ni == null || !ni.isUp() || ni.isLoopback() || ni.isVirtual()) return false;
            String n = ni.getName() == null ? "" : ni.getName().toLowerCase(Locale.ROOT);
            if (n.contains("tun") || n.contains("tap") || n.contains("vpn")
                    || n.contains("ppp") || n.contains("wg") || n.contains("rmnet")
                    || n.contains("ccmni") || n.contains("pdp") || n.contains("wwan")
                    || n.contains("dummy") || n.contains("clat")) return false;
            Enumeration<InetAddress> ips = ni.getInetAddresses();
            while (ips.hasMoreElements()) {
                InetAddress ip = ips.nextElement();
                if (ip instanceof Inet4Address && ip.isSiteLocalAddress()
                        && !ip.isLoopbackAddress() && !ip.isLinkLocalAddress()) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }
    private List<NetworkInterface> findLanInterfaces() {
        List<NetworkInterface> result = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!hasLanIpv4(ni)) continue;
                String n = ni.getName().toLowerCase(Locale.ROOT);
                // Include Android hotspot/AP interface names as well as normal Wi-Fi.
                if (n.contains("wlan") || n.contains("wifi") || n.contains("eth")
                        || n.contains("ap") || n.contains("softap") || n.contains("hostap")) {
                    result.add(ni);
                }
            }
        } catch (Exception ignored) {}
        if (result.isEmpty()) {
            try {
                Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
                while (en != null && en.hasMoreElements()) {
                    NetworkInterface ni = en.nextElement();
                    if (hasLanIpv4(ni)) result.add(ni);
                }
            } catch (Exception ignored) {}
        }
        // Prefer SoftAP interfaces when present; otherwise use the first Wi-Fi/Ethernet LAN.
        Collections.sort(result, (a, b) -> Integer.compare(interfacePriority(a), interfacePriority(b)));
        return result;
    }
    private int interfacePriority(NetworkInterface ni) {
        String n = ni.getName().toLowerCase(Locale.ROOT);
        if (n.contains("ap") || n.contains("softap") || n.contains("hostap")) return 0;
        if (n.contains("wlan") || n.contains("wifi")) return 1;
        if (n.contains("eth")) return 2;
        return 3;
    }
    private NetworkInterface findLanInterface() {
        List<NetworkInterface> interfaces = findLanInterfaces();
        return interfaces.isEmpty() ? null : interfaces.get(0);
    }
    private String lanIp() { return lanIp(findLanInterface()); }
    private String lanIp(NetworkInterface preferred) {
        try {
            if (hasLanIpv4(preferred)) {
                Enumeration<InetAddress> ips = preferred.getInetAddresses();
                while (ips.hasMoreElements()) {
                    InetAddress ip = ips.nextElement();
                    if (ip instanceof Inet4Address && ip.isSiteLocalAddress()
                            && !ip.isLoopbackAddress() && !ip.isLinkLocalAddress()) {
                        return ip.getHostAddress();
                    }
                }
            }
            List<NetworkInterface> interfaces = findLanInterfaces();
            for (NetworkInterface ni : interfaces) {
                Enumeration<InetAddress> ips = ni.getInetAddresses();
                while (ips.hasMoreElements()) {
                    InetAddress ip = ips.nextElement();
                    if (ip instanceof Inet4Address && ip.isSiteLocalAddress()
                            && !ip.isLoopbackAddress() && !ip.isLinkLocalAddress()) {
                        return ip.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return "0.0.0.0";
    }
    private long playbackValue(String key, long fallback) {
        try { return appContext.getSharedPreferences("AboEzzatDlnaState", Context.MODE_PRIVATE).getLong(key, fallback); }
        catch (Exception ignored) { return fallback; }
    }
    private String upnpTime(long millis) {
        long seconds = Math.max(0L, millis) / 1000L;
        return String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L);
    }
    private long parseTime(String value) {
        if (value == null) return -1L;
        try {
            // UPnP time is HH:MM:SS[.fraction]. Accept fractional seconds
            // because common controllers send millisecond seek positions.
            String[] parts = value.trim().split(":", -1);
            if (parts.length != 3 || !parts[0].matches("[0-9]{1,6}")
                    || !parts[1].matches("[0-9]{1,2}")
                    || !parts[2].matches("[0-9]{1,2}(\\.[0-9]{1,9})?")) return -1L;
            long hours = Long.parseLong(parts[0]);
            long minutes = Long.parseLong(parts[1]);
            java.math.BigDecimal seconds = new java.math.BigDecimal(parts[2]);
            if (minutes > 59 || seconds.compareTo(java.math.BigDecimal.ZERO) < 0
                    || seconds.compareTo(java.math.BigDecimal.valueOf(60L)) >= 0) return -1L;
            java.math.BigDecimal total = java.math.BigDecimal.valueOf(hours)
                    .multiply(java.math.BigDecimal.valueOf(3600000L))
                    .add(java.math.BigDecimal.valueOf(minutes * 60000L))
                    .add(seconds.multiply(java.math.BigDecimal.valueOf(1000L)));
            return total.setScale(0, java.math.RoundingMode.DOWN).longValueExact();
        } catch (Exception e) { return -1L; }
    }
    private String xml(String value) {
        return value == null ? "" : value.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;");
    }
    public synchronized void stop() {
        if (!running) return;
        running = false;
        // Queue byebye before closing the shared socket. All packet I/O and lock
        // release remain on the SSDP worker, never on the UI/main thread.
        try {
            ssdpAnnouncements.execute(() -> {
                announceOnWorker("ssdp:byebye");
                try { if (ssdpSocket != null) ssdpSocket.close(); } catch (Exception ignored) {}
                try { if (ssdpMulticastLock != null && ssdpMulticastLock.isHeld()) ssdpMulticastLock.release(); } catch (Exception ignored) {}
                ssdpMulticastLock = null;
                if (ssdpThread != null) ssdpThread.interrupt();
                ssdpAnnouncements.shutdown();
            });
        } catch (java.util.concurrent.RejectedExecutionException stopped) {
            try { if (ssdpSocket != null) ssdpSocket.close(); } catch (Exception ignored) {}
            try { if (ssdpMulticastLock != null && ssdpMulticastLock.isHeld()) ssdpMulticastLock.release(); } catch (Exception ignored) {}
            ssdpMulticastLock = null;
        }
        try { if (httpServer != null) httpServer.close(); } catch (Exception ignored) {}
        if (httpThread != null) httpThread.interrupt();
        subscriptions.clear();
        maintenance.shutdownNow();
        clients.shutdownNow();
    }
}
