package com.aboezzat.receiver;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.IBinder;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;

import org.json.JSONObject;

import java.io.OutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.util.Enumeration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;

public class ReceiverServerService extends Service {
    private static final String TAG = "AboEzzatReceiverService";
    public static final String ACTION_SERVER_REQUEST = "com.aboezzat.receiver.SERVER_REQUEST";
    public static final String EXTRA_URL = "server_url";
    public static final String EXTRA_METADATA = "server_metadata";
    public static final String EXTRA_AUDIO = "server_audio";
    public static final String EXTRA_SOURCE_URL = "server_source_url";
    public static final String EXTRA_COMMAND = "server_command";
    public static final String EXTRA_OPEN_BROWSER = "server_open_browser";
    public static final String EXTRA_QUEUE_JSON = "server_queue_json";
    public static final String EXTRA_MAX_VIDEO_HEIGHT = "server_max_video_height";

    private static final int DEFAULT_PORT = 8081;
    private volatile int activePort = DEFAULT_PORT;

    private int getConfiguredPort() {
        return getSharedPreferences("receiver_settings", MODE_PRIVATE)
                .getInt("receiver_port", DEFAULT_PORT);
    }
    private static final int DISCOVERY_PORT = 37020;
    private static final String DISCOVERY_GROUP = "239.255.42.99";
    private static final String CHANNEL_ID = "aboezzat_receiver_service";
    private static final int NOTIFICATION_ID = 8082;
    private static final int SHARE_PROGRESS_NOTIFICATION_ID = 8083;

    private volatile boolean running;
    private volatile ServerSocket serverSocket;
    private Thread serverThread;
    private Thread heartbeatThread;
    private DlnaMediaRenderer dlnaRenderer;
    private GuestShareServer guestShareServer;
    private Thread guestShareThread;
    private android.net.wifi.WifiManager.MulticastLock dlnaMulticastLock;
    // Bound concurrent clients so a burst of LAN requests cannot create unbounded threads.
    private final ThreadPoolExecutor requestExecutor = new ThreadPoolExecutor(
            2, 4, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16));

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        activePort = getConfiguredPort();
        startForeground(NOTIFICATION_ID, buildNotification());
        startServer();
        startGuestShareServer();
        startDiscoveryHeartbeat();
        startDlnaRenderer();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // START_STICKY lets Android recreate the listener after reclaiming the process.
        // It cannot override force-stop or device/OEM background restrictions.
        if (!running) {
            activePort = getConfiguredPort();
            startForeground(NOTIFICATION_ID, buildNotification());
            startServer();
            startGuestShareServer();
            startDiscoveryHeartbeat();
            startDlnaRenderer();
        }
        return START_STICKY;
    }

    private void startDlnaRenderer() {
        if (dlnaRenderer != null) return;
        try {
            android.net.wifi.WifiManager wifi =
                    (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wifi != null) {
                dlnaMulticastLock = wifi.createMulticastLock("AboEzzatReceiver:DLNA");
                dlnaMulticastLock.setReferenceCounted(false);
                dlnaMulticastLock.acquire();
            }
            SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
            String id = prefs.getString("dlna_uuid", null);
            if (id == null || id.trim().isEmpty()) {
                id = java.util.UUID.randomUUID().toString();
                prefs.edit().putString("dlna_uuid", id).apply();
            }
            dlnaRenderer = new DlnaMediaRenderer(getApplicationContext(), id, new DlnaMediaRenderer.Listener() {
                @Override public void onSetUri(String uri, String metadata) {
                    dispatchDlnaRequest(uri, metadata, null);
                }
                @Override public void onCommand(String command) {
                    dispatchDlnaRequest(null, null, command);
                }
            });
            dlnaRenderer.start();
        } catch (Exception e) {
            Log.e(TAG, "Could not initialize DLNA renderer", e);
            if (dlnaMulticastLock != null && dlnaMulticastLock.isHeld()) dlnaMulticastLock.release();
            dlnaMulticastLock = null;
        }
    }

    private void dispatchDlnaRequest(String uri, String metadata, String command) {
        Intent request = new Intent(this, MainActivity.class);
        request.setAction(ACTION_SERVER_REQUEST);
        if (uri != null) request.putExtra(EXTRA_URL, uri);
        if (metadata != null) request.putExtra(EXTRA_METADATA, metadata);
        if (command != null) request.putExtra(EXTRA_COMMAND, "dlna_" + command);
        request.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            startActivity(request);
        } catch (Exception e) {
            Log.e(TAG, "OS blocked DLNA playback/control activity launch", e);
        }
    }


    public static String getPairedClientSecret(android.content.Context context, String clientId) {
        if (context == null || clientId == null || !clientId.matches(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"))
            return "";
        try {
            SharedPreferences pairing = context.getSharedPreferences("AboEzzatPairing", MODE_PRIVATE);
            String encrypted = new JSONObject(pairing.getString("receiver_clients_json", "{}"))
                    .optString(clientId, "");
            if (encrypted.isEmpty()) return "";
            byte[] packedBytes = android.util.Base64.decode(encrypted, android.util.Base64.NO_WRAP);
            ByteBuffer packed = ByteBuffer.wrap(packedBytes);
            int ivLength = packed.getInt();
            if (ivLength < 12 || ivLength > 16 || packed.remaining() <= ivLength) return "";
            byte[] iv = new byte[ivLength];
            packed.get(iv);
            byte[] ciphertext = new byte[packed.remaining()];
            packed.get(ciphertext);
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            SecretKey key = ((KeyStore.SecretKeyEntry)store.getEntry("AboEzzatReceiver.AuthKey", null)).getSecretKey();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception error) {
            Log.w(TAG, "Could not decrypt paired Cast key for reverse transfer");
            return "";
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "AboEzzat Receiver", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps local-network media reception available");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    static void notifyShareProgress(android.content.Context context, String fileName,
            long receivedBytes, long totalBytes, boolean complete) {
        try {
            android.content.SharedPreferences transferState = context.getSharedPreferences("ReceiverShareProgress", Context.MODE_PRIVATE);
            transferState.edit().putString("file_name", fileName == null ? "ملف" : fileName)
                    .putLong("received", receivedBytes).putLong("total", totalBytes)
                    .putBoolean("complete", complete)
                    .putBoolean("action_dismissed", complete
                            ? transferState.getBoolean("action_dismissed", false) : false)
                    .putLong("updated_at", System.currentTimeMillis()).apply();
            NotificationManager manager = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
            if (manager == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    && manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "AboEzzat Receiver", NotificationManager.IMPORTANCE_LOW);
                channel.setShowBadge(false);
                manager.createNotificationChannel(channel);
            }
            Intent openApp = new Intent(context, MainActivity.class);
            openApp.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pending = PendingIntent.getActivity(context, 8081, openApp, flags);
            Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(context, CHANNEL_ID) : new Notification.Builder(context);
            String safeName = fileName == null || fileName.trim().isEmpty() ? "ملف" : fileName;
            String message = complete ? "اكتمل استقبال: " + safeName
                    : "جارٍ استقبال " + safeName + " — "
                    + android.text.format.Formatter.formatFileSize(context, receivedBytes)
                    + " من " + android.text.format.Formatter.formatFileSize(context, totalBytes);
            builder.setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                    .setContentTitle("AboEzzat Receiver")
                    .setContentText(message)
                    .setContentIntent(pending)
                    .setOngoing(!complete)
                    .setAutoCancel(complete)
                    .setOnlyAlertOnce(true)
                    .setPriority(Notification.PRIORITY_LOW);
            if (!complete && totalBytes > 0L) {
                int progress = (int)Math.max(0L, Math.min(1000L, receivedBytes * 1000L / totalBytes));
                builder.setProgress(1000, progress, false);
            } else {
                builder.setProgress(0, 0, false);
            }
            // Keep transfer progress separate from the foreground service's persistent notification.
            manager.notify(SHARE_PROGRESS_NOTIFICATION_ID, builder.build());
        } catch (Exception error) {
            Log.w(TAG, "Could not update incoming share notification", error);
        }
    }

    private Notification buildNotification() {
        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 8081, openApp, pendingFlags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                .setContentTitle("AboEzzat Receiver")
                .setContentText("استقبال الروابط يعمل على المنفذ " + activePort + "")
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(Notification.PRIORITY_LOW)
                .build();
    }

    private synchronized void startServer() {
        if (running) return;
        running = true;
        serverThread = new Thread(() -> {
            try {
                ServerSocket listener = ReceiverTlsIdentity.createServerSocket(activePort);
                serverSocket = listener;
                Log.i(TAG, "Background receiver TLS listener ready on port " + activePort);
                while (running) {
                    try {
                        Socket client = listener.accept();
                        try {
                            requestExecutor.execute(() -> handleRequest(client));
                        } catch (RejectedExecutionException overloaded) {
                            // Fail fast instead of accumulating sockets/threads without a bound.
                            try (Socket rejected = client) {
                                // Even overload responses must use the TLS record layer.
                                // Writing plaintext HTTP bytes to an SSLSocket before its
                                // handshake makes clients report EOF/connection-closed TLS errors.
                                if (!(rejected instanceof SSLSocket)) {
                                    throw new SSLException("Rejected connection is not an SSLSocket");
                                }
                                SSLSocket rejectedTls = (SSLSocket) rejected;
                                rejectedTls.setUseClientMode(false);
                                rejectedTls.setSoTimeout(5000);
                                rejectedTls.startHandshake();
                                byte[] body = "Receiver busy".getBytes(StandardCharsets.UTF_8);
                                OutputStream output = rejectedTls.getOutputStream();
                                output.write(("HTTP/1.1 503 Service Unavailable\r\n"
                                        + "Content-Type: text/plain; charset=utf-8\r\n"
                                        + "Cache-Control: no-store, max-age=0\r\n"
                                        + "Pragma: no-cache\r\n"
                                        + "X-Content-Type-Options: nosniff\r\n"
                                        + "Connection: close\r\n"
                                        + "Content-Length: " + body.length + "\r\n\r\n")
                                        .getBytes(StandardCharsets.UTF_8));
                                output.write(body);
                                output.flush();
                            } catch (Exception ignored) { }
                        }
                    } catch (Exception e) {
                        if (running) Log.w(TAG, "Accept failed; listener will retry", e);
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Could not start background receiver on port " + activePort, e);
                running = false;
                stopSelf();
            }
        }, "ReceiverServerService");
        serverThread.setDaemon(true);
        serverThread.start();
    }

    private synchronized void startGuestShareServer() {
        if (guestShareThread != null && guestShareThread.isAlive()) return;
        guestShareServer = new GuestShareServer(this);
        guestShareThread = new Thread(guestShareServer, "ReceiverGuestShare");
        guestShareThread.setDaemon(true);
        guestShareThread.start();
    }

    private NetworkInterface getLanInterface() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            NetworkInterface fallback = null;
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                String name = ni.getName() == null ? "" : ni.getName().toLowerCase(java.util.Locale.ROOT);
                if (name.contains("tun") || name.contains("tap") || name.contains("vpn")
                        || name.contains("ppp") || name.contains("wg")) continue;
                boolean hasLanIpv4 = false;
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && address.isSiteLocalAddress()
                            && !address.isLoopbackAddress() && !address.isLinkLocalAddress()) {
                        hasLanIpv4 = true;
                        break;
                    }
                }
                if (!hasLanIpv4) continue;
                if (name.contains("wlan") || name.contains("wifi") || name.contains("eth")) return ni;
                if (fallback == null) fallback = ni;
            }
            return fallback;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void startDiscoveryHeartbeat() {
        if (heartbeatThread != null && heartbeatThread.isAlive()) return;
        heartbeatThread = new Thread(() -> {
            while (running) {
                try {
                    String lanIp = getCurrentIpAddress();
                    NetworkInterface lanInterface = getLanInterface();
                    try (MulticastSocket discoverySocket = new MulticastSocket()) {
                        if (lanInterface != null) discoverySocket.setNetworkInterface(lanInterface);
                        discoverySocket.setTimeToLive(1);
                        byte[] data = ("ABOEZZAT_RECEIVER|" + lanIp + "|" + activePort)
                                .getBytes(StandardCharsets.UTF_8);
                        DatagramPacket packet = new DatagramPacket(
                                data, data.length, InetAddress.getByName(DISCOVERY_GROUP), DISCOVERY_PORT);
                        discoverySocket.send(packet);
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Discovery heartbeat failed", e);
                }
                try {
                    Thread.sleep(1200L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "ReceiverDiscoveryHeartbeat");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    private String getCurrentIpAddress() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            String fallback = null;
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface networkInterface = interfaces.nextElement();
                if (!networkInterface.isUp() || networkInterface.isLoopback() || networkInterface.isVirtual()) continue;
                String name = networkInterface.getName() == null ? "" : networkInterface.getName().toLowerCase(java.util.Locale.ROOT);
                // Do not advertise VPN/tunnel addresses: the phone cannot connect to them as a TV receiver.
                if (name.contains("tun") || name.contains("tap") || name.contains("vpn")
                        || name.contains("ppp") || name.contains("wg")) continue;
                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()
                            || address.isLinkLocalAddress() || !address.isSiteLocalAddress()) continue;
                    String ip = address.getHostAddress();
                    if (name.contains("wlan") || name.contains("wifi") || name.contains("eth")) return ip;
                    if (fallback == null) fallback = ip;
                }
            }
            return fallback == null ? "0.0.0.0" : fallback;
        } catch (Exception e) {
            Log.w(TAG, "Unable to resolve local LAN IPv4 address", e);
            return "0.0.0.0";
        }
    }

    private String encryptPairingSecret(String plainText) throws Exception {
        SecretKey key = getOrCreatePairingKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        ByteBuffer packed = ByteBuffer.allocate(4 + iv.length + encrypted.length);
        packed.putInt(iv.length).put(iv).put(encrypted);
        return android.util.Base64.encodeToString(packed.array(), android.util.Base64.NO_WRAP);
    }

    private String decryptPairingSecret(String encoded) {
        if (encoded == null || encoded.isEmpty()) return "";
        try {
            byte[] packedBytes = android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP);
            ByteBuffer packed = ByteBuffer.wrap(packedBytes);
            int ivLength = packed.getInt();
            if (ivLength < 12 || ivLength > 16 || packed.remaining() <= ivLength) return "";
            byte[] iv = new byte[ivLength];
            packed.get(iv);
            byte[] encrypted = new byte[packed.remaining()];
            packed.get(encrypted);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getOrCreatePairingKey(), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.w(TAG, "Stored receiver key could not be decrypted");
            return "";
        }
    }

    private SecretKey getOrCreatePairingKey() throws Exception {
        final String alias = "AboEzzatReceiver.AuthKey";
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (!keyStore.containsAlias(alias)) {
            KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            generator.generateKey();
        }
        return ((KeyStore.SecretKeyEntry) keyStore.getEntry(alias, null)).getSecretKey();
    }

    // Serialize pairing attempts so concurrent requests cannot consume the same one-time code.
    private synchronized String createPairingResponse(String suppliedCode, String clientId) {
        if (clientId != null && !clientId.isEmpty()
                && !clientId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}")) return null;
        SharedPreferences pairing = getSharedPreferences("AboEzzatPairing", MODE_PRIVATE);
        String expectedCode = pairing.getString("pairing_code", "");
        long expiresAt = pairing.getLong("code_expires_at", 0L);
        int failedAttempts = pairing.getInt("failed_attempts", 0);
        boolean valid = !expectedCode.isEmpty()
                && System.currentTimeMillis() < expiresAt
                && failedAttempts < 5
                && suppliedCode != null
                && MessageDigest.isEqual(expectedCode.getBytes(StandardCharsets.US_ASCII),
                        suppliedCode.getBytes(StandardCharsets.US_ASCII));
        if (!valid) {
            int nextAttempts = failedAttempts + 1;
            SharedPreferences.Editor edit = pairing.edit().putInt("failed_attempts", nextAttempts);
            if (nextAttempts >= 5 || System.currentTimeMillis() >= expiresAt) {
                edit.remove("pairing_code").remove("code_expires_at");
            }
            if (!edit.commit()) {
                Log.e(TAG, "Could not persist failed pairing attempt");
            }
            return null;
        }
        // Older Cast builds do not send an installation ID. Reuse the existing
        // legacy key for them instead of replacing it and invalidating another phone.
        if (clientId == null || clientId.isEmpty()) {
            String existingLegacySecret = decryptPairingSecret(pairing.getString("receiver_secret_enc", ""));
            if (!existingLegacySecret.isEmpty()) {
                boolean consumed = pairing.edit().remove("pairing_code")
                        .remove("code_expires_at").remove("failed_attempts").commit();
                if (!consumed) return null;
                JSONObject legacyResult = new JSONObject();
                try {
                    legacyResult.put("paired", true);
                    legacyResult.put("secret", existingLegacySecret);
                    return legacyResult.toString();
                } catch (Exception ignored) { return null; }
            }
        }
        byte[] secretBytes = new byte[32];
        new java.security.SecureRandom().nextBytes(secretBytes);
        String secret = android.util.Base64.encodeToString(secretBytes,
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        final String protectedSecret;
        try {
            protectedSecret = encryptPairingSecret(secret);
        } catch (Exception encryptionError) {
            Log.e(TAG, "Could not protect new receiver pairing key", encryptionError);
            return null;
        }
        // Keep a separate encrypted key for every paired Cast installation. The legacy
        // single key remains intact so already-paired older Cast versions keep working.
        SharedPreferences.Editor pairingEdit = pairing.edit();
        if (clientId != null && !clientId.isEmpty()) {
            try {
                JSONObject clients = new JSONObject(pairing.getString("receiver_clients_json", "{}"));
                if (!clients.has(clientId) && clients.length() >= 24) {
                    Log.w(TAG, "Receiver pairing limit reached; refusing an additional client");
                    return null;
                }
                clients.put(clientId, protectedSecret);
                pairingEdit.putString("receiver_clients_json", clients.toString());
            } catch (Exception invalidClientStore) {
                Log.e(TAG, "Could not update paired client keys", invalidClientStore);
                return null;
            }
        } else {
            pairingEdit.putString("receiver_secret_enc", protectedSecret);
        }
        // Persist key and one-time code consumption atomically before returning the secret.
        boolean committed = pairingEdit.remove("receiver_secret").remove("pairing_code")
                .remove("code_expires_at").remove("failed_attempts").commit();
        if (!committed) {
            Log.e(TAG, "Could not persist receiver pairing state");
            return null;
        }
        JSONObject result = new JSONObject();
        try {
            result.put("paired", true);
            result.put("secret", secret);
            return result.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private String queryValue(String target, String wantedKey) {
        int question = target.indexOf('?');
        if (question < 0 || question + 1 >= target.length()) return "";
        for (String pair : target.substring(question + 1).split("&")) {
            String[] item = pair.split("=", 2);
            if (item.length == 2) {
                try {
                    if (wantedKey.equals(URLDecoder.decode(item[0], "UTF-8"))) {
                        return URLDecoder.decode(item[1], "UTF-8");
                    }
                } catch (Exception ignored) { return ""; }
            }
        }
        return "";
    }

    private synchronized boolean verifySignedRequest(String method, String target, byte[] requestBody,
                                                      String timestamp, String nonce, String suppliedSignature,
                                                      String clientId) {
        if (timestamp == null || nonce == null || suppliedSignature == null
                || nonce.length() < 16 || nonce.length() > 80 || suppliedSignature.length() > 128) return false;
        long requestTime;
        try { requestTime = Long.parseLong(timestamp); } catch (Exception e) { return false; }
        long now = System.currentTimeMillis();
        if (requestTime < now - 90000L || requestTime > now + 90000L) return false;
        SharedPreferences pairing = getSharedPreferences("AboEzzatPairing", MODE_PRIVATE);
        String encryptedSecret = "";
        if (clientId != null && clientId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}")) {
            try {
                encryptedSecret = new JSONObject(pairing.getString("receiver_clients_json", "{}"))
                        .optString(clientId, "");
            } catch (Exception ignored) { }
        }
        // Existing paired phones can continue using the legacy key while upgrading.
        if (encryptedSecret.isEmpty()) encryptedSecret = pairing.getString("receiver_secret_enc", "");
        String secret = decryptPairingSecret(encryptedSecret);
        if (secret.isEmpty()) return false;
        try {
            byte[] safeBody = requestBody == null ? new byte[0] : requestBody;
            String bodyHash = android.util.Base64.encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(safeBody),
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
            String canonical = method.toUpperCase(java.util.Locale.ROOT) + "\n"
                    + target + "\n" + bodyHash + "\n" + timestamp + "\n" + nonce
                    + (clientId == null || clientId.isEmpty() ? "" : "\n" + clientId);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = android.util.Base64.encodeToString(
                    mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)),
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    suppliedSignature.getBytes(StandardCharsets.US_ASCII))) return false;

            // Persist the replay window so a service/process restart cannot reopen
            // the same signed request during its timestamp validity window.
            SharedPreferences replayPrefs = getSharedPreferences("AboEzzatAuthReplay", MODE_PRIVATE);
            JSONObject recentNonces = new JSONObject(replayPrefs.getString("recent_nonces", "{}"));
            java.util.Iterator<String> keys = recentNonces.keys();
            while (keys.hasNext()) {
                String oldNonce = keys.next();
                long seenAt = recentNonces.optLong(oldNonce, 0L);
                if (seenAt <= 0L || now - seenAt > 120000L) keys.remove();
            }
            if (recentNonces.has(nonce) || recentNonces.length() >= 4096) return false;
            recentNonces.put(nonce, now);
            return replayPrefs.edit().putString("recent_nonces", recentNonces.toString()).commit();
        } catch (Exception e) {
            Log.w(TAG, "Request authentication failed", e);
            return false;
        }
    }

    // Validate every playlist entry before accepting any part of the batch.
    // Local Cast media entries carry their own TLS pin; pins are committed only
    // after the complete bounded payload has passed validation.
    private JSONObject validateQueuePayload(byte[] requestBody, InetAddress sender) throws Exception {
        if (requestBody == null || requestBody.length == 0 || requestBody.length > 524288) {
            throw new IOException("Invalid queue body size");
        }
        JSONObject supplied = new JSONObject(new String(requestBody, StandardCharsets.UTF_8));
        String mode = supplied.optString("mode", "replace");
        if (!"replace".equals(mode) && !"append".equals(mode)) throw new IOException("Invalid queue mode");
        org.json.JSONArray entries = supplied.optJSONArray("items");
        if (entries == null || entries.length() < 1 || entries.length() > 50) {
            throw new IOException("Queue must contain 1 to 50 items");
        }
        org.json.JSONArray safeEntries = new org.json.JSONArray();
        SharedPreferences.Editor pinEdit = getSharedPreferences(
                "AboEzzatReceiverMediaTlsPins", MODE_PRIVATE).edit();
        java.util.HashMap<String, String> stagedPins = new java.util.HashMap<>();
        String[] allowed = {"user-agent", "referer", "origin", "accept", "accept-language", "cookie",
                "sec-fetch-site", "sec-fetch-mode", "sec-fetch-dest", "sec-ch-ua",
                "sec-ch-ua-mobile", "sec-ch-ua-platform", "priority"};
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item == null) throw new IOException("Invalid queue item");
            int maxVideoHeight = item.has("maxVideoHeight") ? item.optInt("maxVideoHeight", -1) : 0;
            if (item.has("maxVideoHeight") && (maxVideoHeight < 144 || maxVideoHeight > 4320)) {
                throw new IOException("Invalid video quality height");
            }
            String url = item.optString("url", "").trim();
            String audio = item.optString("audio", "").trim();
            String source = item.optString("sourceUrl", "").trim();
            String mediaPin = item.optString("mediaPin", "");
            String audioPin = item.optString("audioPin", "");
            if ((url.isEmpty() && audio.isEmpty()) || url.length() > 8192 || audio.length() > 8192
                    || source.length() > 8192
                    || (!url.isEmpty() && !isHttpUrl(url))
                    || (!audio.isEmpty() && !isHttpUrl(audio))
                    || (!source.isEmpty() && !isHttpUrl(source))) {
                throw new IOException("Queue item contains an invalid URL");
            }
            JSONObject safe = new JSONObject();
            if (!url.isEmpty()) safe.put("url", url);
            if (maxVideoHeight > 0) safe.put("maxVideoHeight", maxVideoHeight);
            if (!audio.isEmpty()) safe.put("audio", audio);
            if (!source.isEmpty()) safe.put("sourceUrl", source);
            validateQueueMediaPin(url, mediaPin, sender, pinEdit, stagedPins);
            validateQueueMediaPin(audio, audioPin, sender, pinEdit, stagedPins);
            if (!mediaPin.isEmpty()) safe.put("mediaPin", mediaPin);
            if (!audioPin.isEmpty()) safe.put("audioPin", audioPin);
            JSONObject suppliedHeaders = item.optJSONObject("headers");
            JSONObject safeHeaders = new JSONObject();
            if (suppliedHeaders != null) {
                for (String key : allowed) {
                    String value = suppliedHeaders.optString(key, "");
                    int max = "cookie".equals(key) ? 8192 : 2048;
                    if (!value.isEmpty() && value.length() <= max
                            && !value.contains("\r") && !value.contains("\n")) {
                        safeHeaders.put(key, value);
                    }
                }
            }
            safe.put("headers", safeHeaders);
            safeEntries.put(safe);
        }
        if (!pinEdit.commit()) throw new IOException("Could not persist media TLS pins");
        JSONObject result = new JSONObject();
        result.put("mode", mode);
        result.put("items", safeEntries);
        result.put("receivedAt", System.currentTimeMillis());
        return result;
    }

    private void validateQueueMediaPin(String value, String suppliedPin, InetAddress sender,
                                        SharedPreferences.Editor pinEdit,
                                        java.util.Map<String, String> stagedPins) throws Exception {
        if (value == null || value.isEmpty()) {
            if (suppliedPin != null && !suppliedPin.isEmpty()) throw new IOException("Unexpected media pin");
            return;
        }
        boolean castPort = isCastMediaPortUrl(value);
        boolean validCast = isValidCastTlsMediaUrl(value);
        if (!castPort) {
            if (suppliedPin != null && !suppliedPin.isEmpty()) throw new IOException("Unexpected media pin");
            return;
        }
        if (!validCast || suppliedPin == null || !suppliedPin.matches("[A-Za-z0-9_-]{43}")) {
            throw new IOException("Invalid local media TLS pin");
        }
        String host = new java.net.URL(value).getHost().toLowerCase(java.util.Locale.ROOT);
        InetAddress address = InetAddress.getByName(host);
        if (!(address instanceof java.net.Inet4Address) || !address.equals(sender)) {
            throw new IOException("Local media host does not match authenticated sender");
        }
        String previousBatchPin = stagedPins.get(host);
        if (previousBatchPin != null && !previousBatchPin.equals(suppliedPin)) {
            throw new IOException("Conflicting TLS pins for one local media host");
        }
        stagedPins.put(host, suppliedPin);
        pinEdit.putString("pin_" + host, suppliedPin);
    }

    private void handleRequest(Socket client) {
        String mediaUrl = null;
        String audioUrl = null;
        String sourceUrl = null;
        String command = null;
        String mediaTlsPin = null;
        int maxVideoHeight = 0;
        boolean invalidMediaUrl = false;
        boolean invalidRequestMethod = false;
        boolean unauthorized = false;
        boolean pairingRequest = false;
        boolean queueRequest = false;
        String queueJson = null;
        boolean openBrowser = false;
        String pairingResponse = null;
        JSONObject incomingHeaders = new JSONObject();
        String body = "OK";
        String responseStatus = "200 OK";
        String contentType = "text/plain; charset=utf-8";
        try (Socket socket = client) {
            // The listener is TLS-only. Complete the handshake explicitly before
            // parsing HTTP so TLS failures are reported at their true boundary.
            if (!(socket instanceof SSLSocket)) {
                throw new SSLException("Accepted connection is not an SSLSocket");
            }
            SSLSocket tlsSocket = (SSLSocket) socket;
            tlsSocket.setUseClientMode(false);
            tlsSocket.setSoTimeout(15000);
            try {
                tlsSocket.startHandshake();
                SSLSession tlsSession = tlsSocket.getSession();
                String tlsSuccess = "نجحت مصافحة TLS"
                        + "\nالبروتوكول: " + tlsSession.getProtocol()
                        + "\nالتشفير: " + tlsSession.getCipherSuite();
                getSharedPreferences("ReceiverTlsDiagnostics", MODE_PRIVATE).edit()
                        .putString("last_tls_result", tlsSuccess)
                        .putLong("last_tls_time", System.currentTimeMillis())
                        .apply();
                Log.i(TAG, "TLS handshake completed: protocol=" + tlsSession.getProtocol()
                        + ", cipher=" + tlsSession.getCipherSuite()
                        + ", peer=" + client.getInetAddress().getHostAddress());
            } catch (Exception handshakeError) {
                String tlsFailure = handshakeError.getClass().getSimpleName()
                        + (handshakeError.getMessage() == null ? "" : ": " + handshakeError.getMessage());
                getSharedPreferences("ReceiverTlsDiagnostics", MODE_PRIVATE).edit()
                        .putString("last_tls_result", "فشلت مصافحة TLS\n" + tlsFailure)
                        .putLong("last_tls_time", System.currentTimeMillis())
                        .apply();
                Log.e(TAG, "TLS handshake failed from "
                        + client.getInetAddress().getHostAddress()
                        + ": " + handshakeError.getClass().getSimpleName(), handshakeError);
                throw handshakeError;
            }
            InputStream input = tlsSocket.getInputStream();
            String requestLine = readBoundedRequestLine(input);
            String method = "";
            String target = "";
            if (requestLine != null) {
                String[] parts = requestLine.split(" ", 3);
                if (parts.length >= 2) {
                    method = parts[0].trim();
                    target = parts[1].trim();
                }
            }

            invalidRequestMethod = !("GET".equalsIgnoreCase(method)
                    || "POST".equalsIgnoreCase(method));
            String requestPath = target.split("\\?", 2)[0];
            // Accept origin-form and absolute-form request targets, optional trailing
            // slash, and case variations from mobile browsers/proxies.
            if (requestPath.startsWith("https://") || requestPath.startsWith("http://")) {
                try {
                    requestPath = new java.net.URI(requestPath).getRawPath();
                } catch (Exception ignored) { }
            }
            if (requestPath == null) requestPath = "";
            requestPath = requestPath.trim();
            while (requestPath.length() > 1 && requestPath.endsWith("/")) {
                requestPath = requestPath.substring(0, requestPath.length() - 1);
            }
            String normalizedRequestPath = requestPath.toLowerCase(Locale.ROOT);
            boolean diagnosticsRequest = "GET".equalsIgnoreCase(method)
                    && ("/diagnostics/latest".equals(normalizedRequestPath)
                    || "/diagnostics/recent".equals(normalizedRequestPath));
            if ("POST".equalsIgnoreCase(method)
                    && !"/play".equals(requestPath) && !"/queue".equals(requestPath)
                    && !"/pair".equals(requestPath) && !"/share/chunk".equals(requestPath)
                    && !"/share/finish".equals(requestPath)) {
                invalidRequestMethod = true;
            }
            if ("GET".equalsIgnoreCase(method) && target.startsWith("/pair")) {
                // Pairing codes must never be accepted in URLs or query strings.
                invalidRequestMethod = true;
            }
            int contentLength = 0;
            int totalHeaderBytes = 0;
            int headerCount = 0;
            boolean contentLengthSeen = false;
            String authTime = null;
            String authNonce = null;
            String authSignature = null;
            String authClientId = null;
            String castTlsFingerprint = "";
            String requestContentType = null;
            String headerLine;
            while ((headerLine = readBoundedRequestLine(input)) != null && !headerLine.isEmpty()) {
                totalHeaderBytes += headerLine.length();
                if (totalHeaderBytes > 16384) throw new IOException("HTTP headers exceed limit");
                if (++headerCount > 64) throw new IOException("Too many HTTP headers");
                int colon = headerLine.indexOf(':');
                if (colon > 0) {
                    String headerName = headerLine.substring(0, colon).trim();
                    String headerValue = headerLine.substring(colon + 1).trim();
                    if ("content-length".equalsIgnoreCase(headerName)) {
                        // Conflicting or repeated lengths can make HTTP parsers disagree.
                        if (contentLengthSeen) {
                            contentLength = -1;
                        } else {
                            contentLengthSeen = true;
                            try {
                                if (!headerValue.matches("[0-9]{1,6}")) contentLength = -1;
                                else contentLength = Integer.parseInt(headerValue);
                            } catch (Exception ignored) { contentLength = -1; }
                        }
                    } else if ("transfer-encoding".equalsIgnoreCase(headerName)) {
                        // Chunked bodies are unsupported; reject instead of ambiguously parsing them.
                        contentLength = -1;
                    } else if ("content-type".equalsIgnoreCase(headerName)) requestContentType = headerValue;
                    else if ("x-aboezzat-time".equalsIgnoreCase(headerName)) authTime = headerValue;
                    else if ("x-aboezzat-nonce".equalsIgnoreCase(headerName)) authNonce = headerValue;
                    else if ("x-aboezzat-signature".equalsIgnoreCase(headerName)) authSignature = headerValue;
                    else if ("x-aboezzat-client".equalsIgnoreCase(headerName)) authClientId = headerValue;
                }
            }

            pairingRequest = "POST".equalsIgnoreCase(method) && "/pair".equals(requestPath);
            queueRequest = "POST".equalsIgnoreCase(method) && "/queue".equals(requestPath);
            boolean shareChunkRequest = "POST".equalsIgnoreCase(method) && "/share/chunk".equals(requestPath);
            boolean shareFinishRequest = "POST".equalsIgnoreCase(method) && "/share/finish".equals(requestPath);
            byte[] requestBody = new byte[0];
            if ("POST".equalsIgnoreCase(method)
                    && ("/play".equals(requestPath) || queueRequest || pairingRequest
                    || shareChunkRequest || shareFinishRequest)
                    && !invalidRequestMethod) {
                int maxBodyLength = pairingRequest ? 1024 : (queueRequest ? 524288 : 65536);
                if (contentLength < 0 || contentLength > maxBodyLength) {
                    invalidMediaUrl = true;
                } else {
                    requestBody = new byte[contentLength];
                    int offset = 0;
                    while (offset < contentLength) {
                        int count = input.read(requestBody, offset, contentLength - offset);
                        if (count < 0) throw new IOException("Incomplete HTTP request body");
                        offset += count;
                    }
                }
            }
            if (pairingRequest && !invalidRequestMethod && !invalidMediaUrl) {
                // Require a bounded JSON payload and a syntactically valid 8-digit code.
                // Malformed requests must not consume one of the user's five pairing attempts.
                if (requestContentType == null
                        || !"application/json".equalsIgnoreCase(
                                requestContentType.split(";", 2)[0].trim())
                        || requestBody.length == 0 || requestBody.length > 1024) {
                    invalidMediaUrl = true;
                } else {
                    String suppliedCode = "";
                    try {
                        JSONObject pairingPayload = new JSONObject(new String(requestBody, StandardCharsets.UTF_8));
                        suppliedCode = pairingPayload.optString("code", "");
                        authClientId = pairingPayload.optString("client_id", "");
                        castTlsFingerprint = pairingPayload.optString("cast_fingerprint", "");
                    } catch (Exception malformedPairingBody) {
                        suppliedCode = "";
                    }
                    if (!suppliedCode.matches("[0-9]{8}")) {
                        invalidMediaUrl = true;
                    } else {
                        pairingResponse = createPairingResponse(suppliedCode, authClientId);
                        unauthorized = pairingResponse == null;
                        if (pairingResponse != null && authClientId != null
                                && authClientId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-5][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}")
                                && castTlsFingerprint.matches("[A-Za-z0-9_-]{43}")) {
                            try {
                                byte[] pinBytes = android.util.Base64.decode(castTlsFingerprint,
                                        android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
                                if (pinBytes.length == 32) {
                                    SharedPreferences peers = getSharedPreferences("AboEzzatPairing", MODE_PRIVATE);
                                    JSONObject devices = new JSONObject(peers.getString("receiver_client_devices_json", "{}"));
                                    JSONObject device = new JSONObject();
                                    device.put("ip", client.getInetAddress().getHostAddress());
                                    device.put("fingerprint", castTlsFingerprint);
                                    device.put("updatedAt", System.currentTimeMillis());
                                    devices.put(authClientId, device);
                                    peers.edit().putString("receiver_client_devices_json", devices.toString()).commit();
                                }
                            } catch (Exception invalidCastPin) {
                                Log.w(TAG, "Could not save paired Cast TLS identity");
                            }
                        }
                    }
                }
            } else if (!invalidRequestMethod && !invalidMediaUrl && !diagnosticsRequest) {
                unauthorized = !verifySignedRequest(method, target, requestBody,
                        authTime, authNonce, authSignature, authClientId);
            }

            if (diagnosticsRequest && !invalidRequestMethod && !invalidMediaUrl) {
                String html = buildDiagnosticsHtml("/diagnostics/recent".equals(normalizedRequestPath));
                writeHttpResponse(socket, "200 OK", "text/html; charset=utf-8", html);
                return;
            }

            if (!unauthorized && shareChunkRequest && !invalidMediaUrl && !invalidRequestMethod) {
                try {
                    String transfer = queryValue(target, "transfer");
                    String name = queryValue(target, "name");
                    String sha256 = queryValue(target, "sha256");
                    int index = Integer.parseInt(queryValue(target, "index"));
                    int total = Integer.parseInt(queryValue(target, "total"));
                    long size = Long.parseLong(queryValue(target, "size"));
                    if (requestContentType == null
                            || !"application/octet-stream".equalsIgnoreCase(requestContentType.split(";", 2)[0].trim())
                            || requestBody.length == 0) throw new IOException("Invalid chunk body");
                    InternalShareStore.acceptChunk(this, transfer, name, index, total, size, sha256, requestBody);
                    body = new JSONObject().put("ok", true).put("index", index).toString();
                    contentType = "application/json; charset=utf-8";
                } catch (Exception shareError) {
                    Log.w(TAG, "Rejected internal share chunk", shareError);
                    invalidMediaUrl = true;
                }
            }
            if (!unauthorized && shareFinishRequest && !invalidMediaUrl && !invalidRequestMethod) {
                try {
                    JSONObject finished = InternalShareStore.finish(this, queryValue(target, "transfer"));
                    body = finished.toString();
                    contentType = "application/json; charset=utf-8";
                } catch (Exception shareError) {
                    Log.w(TAG, "Could not finalize internal share transfer", shareError);
                    invalidMediaUrl = true;
                }
            }
            if (!unauthorized && queueRequest && !invalidMediaUrl && !invalidRequestMethod) {
                if (requestContentType == null
                        || !"application/json".equalsIgnoreCase(
                                requestContentType.split(";", 2)[0].trim())
                        || requestBody.length == 0) {
                    invalidMediaUrl = true;
                } else {
                    try {
                        JSONObject validatedQueue = validateQueuePayload(requestBody, client.getInetAddress());
                        queueJson = validatedQueue.toString();
                    } catch (Exception invalidQueue) {
                        Log.w(TAG, "Rejected invalid authenticated queue payload", invalidQueue);
                        invalidMediaUrl = true;
                    }
                }
            }

            if (!unauthorized && !pairingRequest && !invalidMediaUrl
                    && "POST".equalsIgnoreCase(method) && "/play".equals(target)
                    && !invalidRequestMethod) {
                    // /play is a JSON-only signed API. Reject empty bodies and ambiguous
                    // content types before parsing so clients and the server agree on framing.
                    if (requestContentType == null
                            || !"application/json".equalsIgnoreCase(
                                    requestContentType.split(";", 2)[0].trim())
                            || requestBody.length == 0) {
                        invalidMediaUrl = true;
                    }
                    JSONObject payload;
                    try {
                        payload = invalidMediaUrl ? new JSONObject()
                                : new JSONObject(new String(requestBody, StandardCharsets.UTF_8));
                    } catch (Exception malformedJson) {
                        payload = new JSONObject();
                        invalidMediaUrl = true;
                    }
                    mediaUrl = payload.optString("url", "");
                    if (payload.has("maxVideoHeight")) {
                        maxVideoHeight = payload.optInt("maxVideoHeight", -1);
                        if (maxVideoHeight < 144 || maxVideoHeight > 4320) invalidMediaUrl = true;
                    }
                    // /play POST requests may carry a separate DASH audio-only track.
                    // Preserve it exactly like the legacy GET ?audio=... path.
                    audioUrl = payload.optString("audio", "");
                    sourceUrl = payload.optString("sourceUrl", "");
                    // Local Cast media URLs require their authenticated TLS pin too.
                    mediaTlsPin = payload.optString("mediaPin", "");
                    if ((mediaUrl == null || mediaUrl.trim().isEmpty())
                            && (audioUrl == null || audioUrl.trim().isEmpty())) {
                        invalidMediaUrl = true;
                    }
                    JSONObject suppliedHeaders = payload.optJSONObject("headers");
                    JSONObject safeHeaders = new JSONObject();
                    if (suppliedHeaders != null) {
                        String[] allowed = {"user-agent", "referer", "origin", "accept", "accept-language", "cookie",
                                "sec-fetch-site", "sec-fetch-mode", "sec-fetch-dest",
                                "sec-ch-ua", "sec-ch-ua-mobile", "sec-ch-ua-platform", "priority"};
                        for (String key : allowed) {
                            String value = suppliedHeaders.optString(key, "");
                            int max = "cookie".equals(key) ? 8192 : 2048;
                            if (!value.isEmpty() && value.length() <= max
                                    && !value.contains("\r") && !value.contains("\n")) {
                                safeHeaders.put(key, value);
                            }
                        }
                    }
                    // Keep the sanitized headers until the URL/audio pair is persisted below.
                    incomingHeaders = safeHeaders;
            } else if (!unauthorized && !pairingRequest && target.contains("?")) {
                int questionIndex = target.indexOf('?');
                for (String pair : target.substring(questionIndex + 1).split("&")) {
                    String[] item = pair.split("=", 2);
                    if (item.length != 2) continue;
                    String key = URLDecoder.decode(item[0], "UTF-8");
                    String value = URLDecoder.decode(item[1], "UTF-8");
                    if ("url".equals(key) || "video".equals(key)) mediaUrl = value;
                    else if ("audio".equals(key)) audioUrl = value;
                    else if ("sourceUrl".equals(key)) sourceUrl = value;
                    else if ("mediaPin".equals(key)) mediaTlsPin = value;
                    else if ("command".equals(key)) command = value;
                    else if ("open".equals(key) || "browser".equals(key))
                        openBrowser = "1".equals(value) || "true".equalsIgnoreCase(value) || "browser".equalsIgnoreCase(value);
                }
            }

            if (sourceUrl != null && !sourceUrl.trim().isEmpty() && !isHttpUrl(sourceUrl)) sourceUrl = null;
            boolean castMediaPortUrl = isCastMediaPortUrl(mediaUrl);
            boolean validCastTlsMediaUrl = isValidCastTlsMediaUrl(mediaUrl);
            invalidMediaUrl = invalidMediaUrl || (mediaUrl != null && !mediaUrl.trim().isEmpty()
                    && !isHttpUrl(mediaUrl))
                    || (audioUrl != null && !audioUrl.trim().isEmpty() && !isHttpUrl(audioUrl))
                    || (castMediaPortUrl && (!validCastTlsMediaUrl
                            || mediaTlsPin == null || !mediaTlsPin.matches("[A-Za-z0-9_-]{43}")))
                    || (mediaTlsPin != null && !mediaTlsPin.isEmpty() && !validCastTlsMediaUrl);
            if (!invalidMediaUrl && validCastTlsMediaUrl) {
                try {
                    String mediaHost = new java.net.URL(mediaUrl).getHost().toLowerCase(java.util.Locale.ROOT);
                    java.net.InetAddress mediaAddress = java.net.InetAddress.getByName(mediaHost);
                    // The media endpoint must be the same phone that sent this
                    // authenticated command; do not accept a pin for an arbitrary host.
                    if (!(mediaAddress instanceof java.net.Inet4Address)
                            || !mediaAddress.equals(client.getInetAddress())) {
                        invalidMediaUrl = true;
                    } else {
                        SharedPreferences mediaPins = getSharedPreferences(
                                "AboEzzatReceiverMediaTlsPins", MODE_PRIVATE);
                        String pinKey = "pin_" + mediaHost;
                        String existingPin = mediaPins.getString(pinKey, "");
                        // A first pin may be stored only once. Never silently replace an
                        // established certificate pin based on a later network request.
                        // This block is reached only after verifySignedRequest() succeeds.
                        // The request HMAC covers the complete target (including mediaPin),
                        // and the media host is constrained to the authenticated sender's IP.
                        // Therefore a paired Cast installation may rotate its own media TLS
                        // certificate pin without permitting an unauthenticated LAN client to do so.
                        if (existingPin == null || !existingPin.equals(mediaTlsPin)) {
                            if (!mediaPins.edit().putString(pinKey, mediaTlsPin).commit()) {
                                invalidMediaUrl = true;
                            } else if (existingPin != null && !existingPin.isEmpty()) {
                                Log.i(TAG, "Updated authenticated Cast media TLS pin for " + mediaHost);
                            }
                        }
                    }
                } catch (Exception invalidPinTarget) {
                    invalidMediaUrl = true;
                }
            }
            body = unauthorized ? "Unauthorized"
                    : pairingRequest ? (pairingResponse == null ? "Pairing code invalid or expired" : pairingResponse)
                    : invalidRequestMethod ? "Method not allowed"
                    : invalidMediaUrl ? "Invalid media URL" : "OK";
            responseStatus = unauthorized ? "401 Unauthorized"
                    : invalidRequestMethod ? "405 Method Not Allowed"
                    : invalidMediaUrl ? "400 Bad Request" : "200 OK";
            contentType = pairingRequest && !unauthorized
                    ? "application/json; charset=utf-8" : "text/plain; charset=utf-8";
            if ("status".equals(command)) {
                SharedPreferences state = getSharedPreferences("AboEzzatReceiverState", MODE_PRIVATE);
                JSONObject json = new JSONObject();
                json.put("extracting", state.getBoolean("extracting", false));
                json.put("attempt", state.getInt("attempt", 0));
                json.put("status", state.getString("status", "idle"));
                // This is the confirmed player session, distinct from URL reception
                // or background extraction state. Cast uses it before offering Play/Add/Cancel.
                json.put("mediaActive", state.getBoolean("media_active", false));
                json.put("mediaType", state.getString("media_type", "none"));
                json.put("mediaStateUpdatedAt", state.getLong("media_state_updated_at", 0L));
                body = json.toString();
                contentType = "application/json; charset=utf-8";
            }
            // Response is written only after dispatch/persistence below.

        if (unauthorized) {
            Log.w(TAG, "Rejected unauthenticated receiver request");
            writeHttpResponse(socket, responseStatus, contentType, body);
            return;
        }
        if (pairingRequest || shareChunkRequest || shareFinishRequest) {
            if ((shareChunkRequest || shareFinishRequest) && invalidMediaUrl) {
                writeHttpResponse(socket, "400 Bad Request", "application/json; charset=utf-8",
                        new JSONObject().put("ok", false).put("error", "Invalid or incomplete transfer request").toString());
            } else {
                writeHttpResponse(socket, responseStatus, contentType, body);
            }
            return;
        }
        if (invalidRequestMethod) {
            Log.w(TAG, "Rejected unsupported HTTP method or endpoint");
            writeHttpResponse(socket, responseStatus, contentType, body);
            return;
        }
        if (invalidMediaUrl) {
            Log.w(TAG, "Rejected non-HTTP or malformed media URL");
            writeHttpResponse(socket, responseStatus, contentType, body);
            return;
        }
        if ("ping".equals(command) || "status".equals(command)) {
            writeHttpResponse(socket, responseStatus, contentType, body);
            return;
        }
        if (queueJson == null
                && (mediaUrl == null || mediaUrl.trim().isEmpty())
                && (audioUrl == null || audioUrl.trim().isEmpty())
                && (command == null || command.trim().isEmpty())) {
            writeHttpResponse(socket, responseStatus, contentType, body);
            return;
        }

        boolean pendingStateSaved = true;
        if (queueJson != null) {
            pendingStateSaved = getSharedPreferences("AboEzzatReceiverPending", MODE_PRIVATE).edit()
                    .putString("queue_json", queueJson)
                    .putLong("queue_received_at", System.currentTimeMillis())
                    .commit();
        }
        if ((mediaUrl != null && !mediaUrl.trim().isEmpty())
                || (audioUrl != null && !audioUrl.trim().isEmpty())) {
            // Persist the URL, audio track, and their matching headers atomically.
            // An empty header object intentionally clears credentials from any older request.
            pendingStateSaved = getSharedPreferences("AboEzzatReceiverPending", MODE_PRIVATE).edit()
                    .putString("url", mediaUrl == null ? "" : mediaUrl)
                    .putString("audio", audioUrl == null ? "" : audioUrl)
                    .putString("source_url", sourceUrl == null ? "" : sourceUrl)
                    .putString("headers", incomingHeaders.toString())
                    .putInt("max_video_height", maxVideoHeight)
                    .putBoolean("open_browser", openBrowser)
                    .putLong("received_at", System.currentTimeMillis())
                    .commit() && pendingStateSaved;
        }
        if (!pendingStateSaved) {
            writeHttpResponse(socket, "507 Insufficient Storage", contentType,
                    "Receiver could not save the incoming request");
            return;
        }

        Intent request = new Intent(this, MainActivity.class);
        request.setAction(ACTION_SERVER_REQUEST);
        request.putExtra(EXTRA_URL, mediaUrl);
        request.putExtra(EXTRA_AUDIO, audioUrl);
        request.putExtra(EXTRA_SOURCE_URL, sourceUrl);
        request.putExtra(EXTRA_COMMAND, command);
        request.putExtra(EXTRA_OPEN_BROWSER, openBrowser);
        request.putExtra(EXTRA_MAX_VIDEO_HEIGHT, maxVideoHeight);
        if (queueJson != null) request.putExtra(EXTRA_QUEUE_JSON, queueJson);
        request.putExtra("server_headers", incomingHeaders.toString());
        request.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            startActivity(request);
        } catch (Exception e) {
            Log.e(TAG, "OS blocked opening Receiver for incoming request", e);
            responseStatus = "503 Service Unavailable";
            body = "Receiver could not open the incoming request";
        }
        writeHttpResponse(socket, responseStatus, contentType, body);
        } catch (Exception e) {
            Log.w(TAG, "Request handling failed", e);
        }
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String wvcDateFormatForCopy(long time) {
        return new java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss", java.util.Locale.getDefault())
                .format(new java.util.Date(time));
    }

    private String buildDiagnosticsHtml(boolean includeRecent) {
        StringBuilder html = new StringBuilder(12000);
        StringBuilder wvcCopyReport = new StringBuilder(1200);
        html.append("<!doctype html><html lang='ar' dir='rtl'><head><meta charset='utf-8'>")
                .append("<meta name='viewport' content='width=device-width,initial-scale=1,viewport-fit=cover'>")
                .append("<meta name='theme-color' content='#101827'><title>تشخيص أبو آدم</title><style>")
                .append("*{box-sizing:border-box}body{margin:0;background:radial-gradient(1000px 500px at 90% -10%,#263b5b 0%,transparent 60%),#0b1220;color:#edf3ff;font-family:system-ui,-apple-system,Segoe UI,Arial,sans-serif;line-height:1.6;padding:20px 14px 36px}")
                .append(".wrap{width:100%;max-width:820px;margin:auto}.hero{padding:22px;border:1px solid #34445d;border-radius:22px;background:linear-gradient(135deg,#1c2b42,#121d30);box-shadow:0 16px 40px #0005}")
                .append(".brand{display:flex;align-items:center;gap:12px}.logo{width:46px;height:46px;display:grid;place-items:center;border-radius:15px;background:linear-gradient(145deg,#e7bd67,#9b6b27);color:#172033;font-size:24px;font-weight:900}.eyebrow{color:#d8b66e;font-size:12px;font-weight:700;letter-spacing:.5px}h1{font-size:22px;margin:2px 0 0}.sub{color:#aebbd0;font-size:13px;margin:12px 0 0}.count{display:inline-block;margin-top:14px;padding:5px 11px;border-radius:30px;background:#263a55;color:#dce9ff;font-size:12px}")
                .append(".report{margin-top:16px;padding:18px;border:1px solid #2b3b53;border-radius:20px;background:#131f31;box-shadow:0 10px 28px #0003}.report-head{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:14px}.report h2{font-size:16px;margin:0}.tag{font-size:11px;color:#e7c477;background:#3a3020;border:1px solid #66512e;padding:4px 9px;border-radius:30px;white-space:nowrap}.field{padding:12px 13px;margin:9px 0;border-radius:13px;background:#0d1726;border:1px solid #24344a}.field small{display:block;color:#9fb0c8;font-size:11px;margin-bottom:4px}.field p{margin:0;white-space:pre-wrap;overflow-wrap:anywhere;font-size:14px;color:#f1f5fc}.technical{font-family:ui-monospace,monospace;font-size:12px!important;direction:ltr;text-align:left;max-height:260px;overflow:auto}.copy{width:100%;border:0;border-radius:13px;padding:13px 16px;margin-top:12px;background:linear-gradient(135deg,#f0cc7b,#c3913f);color:#172033;font-size:14px;font-weight:800;cursor:pointer}.copy:active{transform:scale(.99)}.empty,.error{padding:22px;text-align:center;color:#bdc9da}.foot{text-align:center;color:#71839e;font-size:11px;margin:22px 0 0}@media(min-width:600px){body{padding:30px 20px}.hero{padding:28px}.report{padding:22px}}")
                .append("</style></head><body><main class='wrap'><header class='hero'><div class='brand'><div class='logo'>A</div><div><div class='eyebrow'>ABOADAM RECEIVER</div><h1>مركز تقارير التشخيص</h1></div></div>")
                .append("<p class='sub'>تقارير الأعطال المحفوظة على جهاز Receiver. يمكنك نسخ أي تقرير وإرساله للدعم الفني.</p>")
                .append("<span class='count'>").append(includeRecent ? "آخر 3 تقارير" : "أحدث تقرير").append("</span></header>");
        try {
            android.content.SharedPreferences wvc = getSharedPreferences("WvcConnectionDiagnostics", MODE_PRIVATE);
            org.json.JSONArray wvcEvents = new org.json.JSONArray(wvc.getString("events", "[]"));
            long wvcTime = wvc.getLong("last_time", 0L);
            String wvcStatus = wvc.getString("last_status", "");
            String wvcDetail = wvc.getString("last_detail", "");
            wvcCopyReport.append("ABOADAM RECEIVER\\n")
                    .append("حالة اتصال Web Video Caster\\n")
                    .append("آخر حالة مرصودة: ").append(wvcStatus.isEmpty()
                            ? "لم تُرصد محاولة اكتشاف أو اتصال بعد" : wvcStatus).append("\\n")
                    .append("وقت آخر حدث: ").append(wvcTime > 0L
                            ? wvcDateFormatForCopy(wvcTime) : "غير متاح").append("\\n")
                    .append("تفاصيل آخر حدث: ").append(wvcDetail.isEmpty()
                            ? "لا توجد تفاصيل بعد" : wvcDetail).append("\\n")
                    .append("آخر 3 أحداث اكتشاف/اتصال:\\n");
            for (int wi = 0; wi < wvcEvents.length(); wi++) {
                JSONObject we = wvcEvents.optJSONObject(wi);
                if (we == null) continue;
                wvcCopyReport.append(wvcDateFormatForCopy(we.optLong("time")))
                        .append(" | ").append(we.optString("status", "unknown"))
                        .append(" | ").append(we.optString("event", ""))
                        .append(" | ").append(we.optString("detail", "")).append("\\n");
            }
            wvcCopyReport.append("ملاحظة: استلام طلب الاكتشاف أو إرسال رد SSDP لا يعني اكتمال الاتصال. قراءة desc.xml تثبت وصول تطبيق التحكم إلى وصف الجهاز، وطلب DLNA يثبت وصول أمر تحكم.\\n\\n");
            java.text.SimpleDateFormat wvcDate = new java.text.SimpleDateFormat(
                    "yyyy/MM/dd HH:mm:ss", java.util.Locale.getDefault());
            html.append("<section class='report'><div class='report-head'><h2>حالة اتصال Web Video Caster</h2><span class='tag'>مباشر من سجل الجهاز</span></div>")
                    .append("<div class='field'><small>آخر حالة مرصودة</small><p>")
                    .append(escapeHtml(wvcStatus.isEmpty()
                            ? "لم تُرصد محاولة اكتشاف أو اتصال بعد" : wvcStatus))
                    .append("</p></div><div class='field'><small>وقت آخر حدث</small><p>")
                    .append(wvcTime > 0L ? escapeHtml(wvcDate.format(new java.util.Date(wvcTime))) : "غير متاح")
                    .append("</p></div><div class='field'><small>تفاصيل آخر حدث</small><p class='technical'>")
                    .append(escapeHtml(wvcDetail.isEmpty() ? "لا توجد تفاصيل بعد" : wvcDetail))
                    .append("</p></div><div class='field'><small>آخر 3 أحداث اكتشاف/اتصال</small><p class='technical'>");
            for (int wi = 0; wi < wvcEvents.length(); wi++) {
                JSONObject we = wvcEvents.optJSONObject(wi);
                if (we == null) continue;
                html.append(escapeHtml(wvcDate.format(new java.util.Date(we.optLong("time")))))
                        .append(" | ").append(escapeHtml(we.optString("status", "unknown")))
                        .append(" | ").append(escapeHtml(we.optString("event", "")))
                        .append(" | ").append(escapeHtml(we.optString("detail", ""))).append("\\n");
            }
            html.append("</p></div><p class='sub'>استلام طلب الاكتشاف أو إرسال رد SSDP لا يعني اكتمال الاتصال. قراءة desc.xml تثبت وصول تطبيق التحكم إلى وصف الجهاز، وطلب DLNA يثبت وصول أمر تحكم.</p></section>");
        } catch (Exception wvcError) {
            wvcCopyReport.append("حالة اتصال Web Video Caster: تعذر قراءة السجل.\\n\\n");
            html.append("<section class='report error'>تعذر قراءة سجل Web Video Caster.</section>");
        }
        try {
            org.json.JSONArray entries = new org.json.JSONArray(getSharedPreferences("receiver_settings", MODE_PRIVATE)
                    .getString("failed_media_log_v1", "[]"));
            int count = includeRecent ? Math.min(3, entries.length()) : Math.min(1, entries.length());
            if (count == 0) {
                html.append("<section class='report empty'><div style='font-size:34px'>✓</div><h2>لا توجد تقارير محفوظة</h2><p>عند حدوث مشكلة تشغيل أو استخراج، سيظهر التقرير هنا تلقائياً.</p></section>");
            }
            java.text.SimpleDateFormat dateFormat = new java.text.SimpleDateFormat("yyyy/MM/dd  HH:mm:ss", java.util.Locale.getDefault());
            if (count > 0) {
                html.append("<section class='report'><div class='report-head'><h2>إرسال التقارير</h2><span class='tag'>محدد تلقائيًا</span></div>")
                        .append("<p class='sub'>تم تحديد التقارير الثلاثة تلقائيًا. أزل العلامة من أي تقرير لا تريد إرساله.</p>")
                        .append("<button class='copy' type='button' onclick='copySelectedReports(this)'>نسخ التقارير المحددة كلها</button></section>");
            }
            for (int i = 0; i < count; i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (entry == null) continue;
                String requested = entry.optString("requested_url", "");
                String resolved = entry.optString("resolved_url", "");
                StringBuilder technical = new StringBuilder();
                String extra = entry.optString("technical_diagnostic", "");
                if (!extra.isEmpty()) technical.append(extra).append("\n");
                String intent = entry.optString("incoming_intent", "");
                if (!intent.isEmpty()) technical.append("Incoming intent: ").append(intent);
                StringBuilder report = new StringBuilder();
                report.append("AboAdam Receiver - Failed Media Diagnostic\n")
                        .append("Time: ").append(dateFormat.format(new java.util.Date(entry.optLong("time")))).append("\n")
                        .append("Phase: ").append(entry.optString("phase", "unknown")).append("\n")
                        .append("Reason: ").append(entry.optString("reason", "not available")).append("\n")
                        .append("App version: ").append(entry.optString("version", "unknown")).append("\n")
                        .append("Requested URL: ").append(requested).append("\n");
                if (!resolved.isEmpty()) report.append("Resolved URL: ").append(resolved).append("\n");
                if (technical.length() > 0) report.append("Technical diagnostic:\n").append(technical).append("\n");
                report.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                        .append(" / Android ").append(Build.VERSION.RELEASE);
                String safeReport = wvcCopyReport.toString() + report.toString();
                String safeRequested = requested.replaceAll("(?i)(token|key|auth|signature|sig|session|password)=([^&\\s]+)", "$1=[REDACTED]");
                String safeResolved = resolved.replaceAll("(?i)(token|key|auth|signature|sig|session|password)=([^&\\s]+)", "$1=[REDACTED]");
                html.append("<section class='report'><div class='report-head'><label style='display:flex;align-items:center;gap:10px;font-weight:700'><input class='pick-report' type='checkbox' checked data-report='").append(i).append("' style='width:20px;height:20px;accent-color:#e7bd67'>تقرير رقم ").append(i + 1).append("</label><span class='tag'>")
                        .append(i == 0 ? "الأحدث" : "سابق").append("</span></div>")
                        .append("<div class='field'><small>وقت تسجيل المشكلة</small><p>")
                        .append(escapeHtml(dateFormat.format(new java.util.Date(entry.optLong("time"))))).append("</p></div>")
                        .append("<div class='field'><small>مرحلة حدوث الخطأ</small><p>")
                        .append(escapeHtml(entry.optString("phase", "غير محدد"))).append("</p></div>")
                        .append("<div class='field'><small>سبب الفشل</small><p>")
                        .append(escapeHtml(entry.optString("reason", "غير متوفر"))).append("</p></div>")
                        .append("<div class='field'><small>إصدار التطبيق والجهاز</small><p>")
                        .append(escapeHtml(entry.optString("version", "غير معروف"))).append(" · ")
                        .append(escapeHtml(Build.MANUFACTURER + " " + Build.MODEL + " / Android " + Build.VERSION.RELEASE)).append("</p></div>")
                        .append("<div class='field'><small>الرابط المطلوب (مع إخفاء بيانات الدخول الحساسة)</small><p>")
                        .append(escapeHtml(safeRequested)).append("</p></div>");
                if (!safeResolved.isEmpty()) {
                    html.append("<div class='field'><small>الرابط الذي تم حله</small><p>")
                            .append(escapeHtml(safeResolved)).append("</p></div>");
                }
                if (technical.length() > 0) {
                    html.append("<div class='field'><small>التفاصيل التقنية</small><p class='technical'>")
                            .append(escapeHtml(technical.toString())).append("</p></div>");
                }
                html.append("<button class='copy' type='button' data-report='").append(i)
                        .append("' onclick='copyReport(this)'>نسخ التقرير الكامل</button>")
                        .append("<textarea id='report-").append(i).append("' hidden>")
                        .append(escapeHtml(safeReport)).append("</textarea></section>");
            }
        } catch (Exception error) {
            html.append("<section class='report error'>تعذر قراءة سجل التقارير على الجهاز.</section>");
        }
        html.append("<p class='foot'>AboAdam Receiver · صفحة محلية داخل الشبكة</p>")
                .append("<script>async function copyText(value,b,done){try{if(navigator.clipboard&&window.isSecureContext){await navigator.clipboard.writeText(value);}else{const x=document.createElement('textarea');x.value=value;x.style.position='fixed';x.style.opacity='0';document.body.appendChild(x);x.select();document.execCommand('copy');x.remove();}b.textContent='✓ تم النسخ';}catch(e){b.textContent='تعذر النسخ';}setTimeout(()=>b.textContent=done,2200);}async function copyReport(b){const t=document.getElementById('report-'+b.dataset.report);await copyText(t.value,b,'نسخ التقرير الكامل');}async function copySelectedReports(b){const selected=[...document.querySelectorAll('.pick-report:checked')];if(!selected.length){b.textContent='حدد تقريرًا واحدًا على الأقل';setTimeout(()=>b.textContent='نسخ التقارير المحددة كلها',2200);return;}const value=selected.map(x=>document.getElementById('report-'+x.dataset.report).value).join('\\n\\n==============================\\n\\n');await copyText(value,b,'نسخ التقارير المحددة كلها');}</script>")
                .append("</main></body></html>");
        return html.toString();
    }

    private void writeHttpResponse(Socket socket, String status, String contentType, String body)
            throws IOException {
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
        byte[] responseHeaders = ("HTTP/1.1 " + status + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Cache-Control: no-store, max-age=0\r\n"
                + "Pragma: no-cache\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "Connection: close\r\n"
                + "Content-Length: " + bodyBytes.length + "\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8);
        OutputStream output = socket.getOutputStream();
        output.write(responseHeaders);
        output.write(bodyBytes);
        output.flush();
    }

    // Never let an untrusted LAN client force an unbounded request-line allocation.
    // The endpoint only needs the request line; headers are intentionally not parsed.
    private String readBoundedRequestLine(InputStream input) throws IOException {
        final int maxBytes = 8192;
        java.io.ByteArrayOutputStream line = new java.io.ByteArrayOutputStream(256);
        int value;
        while ((value = input.read()) != -1) {
            if (value == '\n') break;
            if (value != '\r') {
                if (line.size() >= maxBytes) {
                    throw new IOException("HTTP request line exceeds " + maxBytes + " bytes");
                }
                line.write(value);
            }
        }
        if (value == -1 && line.size() == 0) return null;
        return new String(line.toByteArray(), StandardCharsets.UTF_8);
    }

    private boolean isHttpUrl(String value) {
        try {
            java.net.URL url = new java.net.URL(value.trim());
            String protocol = url.getProtocol();
            return ("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol))
                    && url.getHost() != null && !url.getHost().trim().isEmpty()
                    && url.getUserInfo() == null;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isCastMediaPortUrl(String value) {
        try {
            java.net.URL url = new java.net.URL(value.trim());
            return url.getPort() == 8088;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean isSupportedCastMediaPath(String path) {
        if (path == null) return false;
        return path.toLowerCase(java.util.Locale.ROOT).matches(
                "/media\\.(jpg|mp4|m4v|mkv|webm|mov|avi|flv|mpg|mpeg|3gp|ogv|wmv|vob|ts|m2ts|mp3|m4a|aac|ogg|oga|opus|wav|flac|mid|midi)");
    }

    private boolean isValidCastTlsMediaUrl(String value) {
        try {
            java.net.URL url = new java.net.URL(value.trim());
            String path = url.getPath();
            String token = url.getQuery();
            String host = url.getHost();
            if (host == null || !host.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) return false;
            InetAddress address = InetAddress.getByName(host);
            return "https".equalsIgnoreCase(url.getProtocol())
                    && url.getPort() == 8088
                    && isSupportedCastMediaPath(path)
                    && url.getUserInfo() == null
                    && address instanceof java.net.Inet4Address
                    && address.isSiteLocalAddress() && !address.isLoopbackAddress()
                    && !address.isLinkLocalAddress() && !address.isMulticastAddress()
                    && token != null && token.matches("token=[A-Za-z0-9_-]{43}");
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        if (guestShareServer != null) { guestShareServer.stop(); guestShareServer = null; }
        if (guestShareThread != null) guestShareThread.interrupt();
        ServerSocket listener = serverSocket;
        if (listener != null) {
            try { listener.close(); } catch (Exception e) { Log.w(TAG, "Server close failed", e); }
        }
        if (serverThread != null) serverThread.interrupt();
        if (heartbeatThread != null) heartbeatThread.interrupt();
        if (dlnaRenderer != null) { dlnaRenderer.stop(); dlnaRenderer = null; }
        if (dlnaMulticastLock != null && dlnaMulticastLock.isHeld()) {
            try { dlnaMulticastLock.release(); } catch (Exception ignored) { }
        }
        dlnaMulticastLock = null;
        requestExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
