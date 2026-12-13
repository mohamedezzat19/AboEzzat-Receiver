package com.aboezzat.receiver;

import android.content.Context;
import org.json.JSONObject;
import java.io.File;
import java.io.RandomAccessFile;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Locale;

/** Authenticated, bounded chunk storage for AboEzzat Share. */
final class InternalShareStore {
    static final int CHUNK_SIZE = 48 * 1024;
    private static final long MAX_FILE_SIZE = 8L * 1024L * 1024L * 1024L;
    private static final Object LOCK = new Object();
    private InternalShareStore() {}

    private static File root(Context context) throws IOException {
        File dir = new File(context.getFilesDir(), "internal_share/incoming");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create share directory");
        return dir;
    }

    private static boolean validId(String id) {
        return id != null && id.matches("[0-9a-fA-F-]{36}");
    }

    private static String safeName(String name) throws IOException {
        if (name == null || name.trim().isEmpty() || name.length() > 240
                || name.contains("/") || name.contains("\\")
                || name.equals(".") || name.equals("..")) throw new IOException("Invalid file name");
        String clean = name.replaceAll("[\\p{Cntrl}]", "_").trim();
        if (clean.isEmpty()) throw new IOException("Invalid file name");
        return clean;
    }

    private static void saveMeta(File meta, JSONObject saved) throws IOException {
        File temp = new File(meta.getParentFile(), meta.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(saved.toString().getBytes("UTF-8"));
            out.getFD().sync();
        }
        if (meta.exists() && !meta.delete()) throw new IOException("Cannot replace transfer metadata");
        if (!temp.renameTo(meta)) throw new IOException("Cannot persist transfer metadata");
    }

    static void acceptChunk(Context context, String id, String name, int index,
                            int total, long size, String sha256, byte[] data) throws Exception {
        if (!validId(id) || index < 0 || total < 1 || total > 180000 || index >= total
                || size < 1 || size > MAX_FILE_SIZE || sha256 == null
                || !sha256.matches("[0-9a-fA-F]{64}") || data == null
                || data.length < 1 || data.length > CHUNK_SIZE
                || total != (int)((size + CHUNK_SIZE - 1L) / CHUNK_SIZE)
                || data.length != (index == total - 1
                    ? (int)(size - (long)index * CHUNK_SIZE) : CHUNK_SIZE))
            throw new IOException("Invalid transfer metadata or chunk length");
        String cleanName = safeName(name);
        synchronized (LOCK) {
            File dir = root(context);
            File part = new File(dir, id + ".part");
            File meta = new File(dir, id + ".json");
            JSONObject saved = new JSONObject();
            if (meta.exists()) {
                try (FileInputStream in = new FileInputStream(meta)) {
                    byte[] bytes = new byte[(int)Math.min(meta.length(), 256 * 1024L)];
                    int n = in.read(bytes);
                    if (n > 0) saved = new JSONObject(new String(bytes, 0, n, "UTF-8"));
                }
            }
            byte[] receivedBits;
            if (saved.length() > 0) {
                if (!cleanName.equals(saved.optString("name")) || size != saved.optLong("size")
                        || total != saved.optInt("total")
                        || !sha256.equalsIgnoreCase(saved.optString("sha256")))
                    throw new IOException("Transfer metadata changed");
                receivedBits = android.util.Base64.decode(saved.optString("receivedBits", ""),
                        android.util.Base64.NO_WRAP);
                if (receivedBits.length != (total + 7) / 8)
                    throw new IOException("Transfer state is invalid");
            } else {
                receivedBits = new byte[(total + 7) / 8];
                saved.put("name", cleanName).put("size", size).put("total", total)
                        .put("sha256", sha256.toLowerCase(Locale.ROOT))
                        .put("receivedBits", android.util.Base64.encodeToString(receivedBits, android.util.Base64.NO_WRAP));
                saveMeta(meta, saved);
            }
            try (RandomAccessFile file = new RandomAccessFile(part, "rw")) {
                file.seek((long)index * CHUNK_SIZE);
                file.write(data);
                file.getFD().sync();
            }
            receivedBits[index / 8] = (byte)(receivedBits[index / 8] | (1 << (index % 8)));
            saved.put("receivedBits", android.util.Base64.encodeToString(receivedBits, android.util.Base64.NO_WRAP));
            saveMeta(meta, saved);
            int receivedCount = 0;
            for (byte bits : receivedBits) receivedCount += Integer.bitCount(bits & 0xff);
            if (receivedCount == 1 || receivedCount % 8 == 0 || receivedCount == total) {
                long receivedBytes = Math.min(size, (long) receivedCount * CHUNK_SIZE);
                ReceiverServerService.notifyShareProgress(context, cleanName,
                        receivedBytes, size, false);
            }
        }
    }

    static JSONObject finish(Context context, String id) throws Exception {
        if (!validId(id)) throw new IOException("Invalid transfer ID");
        synchronized (LOCK) {
            File dir = root(context);
            File part = new File(dir, id + ".part");
            File meta = new File(dir, id + ".json");
            if (!part.isFile() || !meta.isFile()) throw new IOException("Transfer is incomplete");
            JSONObject saved;
            try (FileInputStream in = new FileInputStream(meta)) {
                byte[] bytes = new byte[(int)Math.min(meta.length(), 256 * 1024L)];
                int n = in.read(bytes);
                saved = new JSONObject(new String(bytes, 0, n, "UTF-8"));
            }
            int total = saved.getInt("total");
            byte[] receivedBits = android.util.Base64.decode(saved.optString("receivedBits", ""),
                    android.util.Base64.NO_WRAP);
            if (receivedBits.length != (total + 7) / 8) throw new IOException("Transfer state missing");
            for (int i = 0; i < total; i++)
                if ((receivedBits[i / 8] & (1 << (i % 8))) == 0) throw new IOException("Missing chunk " + i);
            long expectedSize = saved.getLong("size");
            if (part.length() != expectedSize) throw new IOException("File size mismatch");
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileInputStream in = new FileInputStream(part)) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            }
            StringBuilder actual = new StringBuilder(64);
            for (byte b : digest.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (!actual.toString().equalsIgnoreCase(saved.getString("sha256")))
                throw new IOException("SHA-256 verification failed");
            String name = safeName(saved.getString("name"));
            File destination = new File(dir, System.currentTimeMillis() + "_" + name);
            if (!part.renameTo(destination)) throw new IOException("Could not finalize received file");
            if (meta.exists()) meta.delete();
            ReceiverServerService.notifyShareProgress(context, name, expectedSize, expectedSize, true);
            return new JSONObject().put("ok", true).put("name", name)
                    .put("size", expectedSize).put("sha256", actual.toString())
                    .put("file", destination.getName());
        }
    }
}
