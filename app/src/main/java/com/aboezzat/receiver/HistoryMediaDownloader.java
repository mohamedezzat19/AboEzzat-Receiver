package com.aboezzat.receiver;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.ReturnCode;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;

public final class HistoryMediaDownloader {
    public interface Callback {
        void onFinished(boolean success, String message);
        default void onProgress(String phase, long currentBytes, long totalBytes) {}
    }

    private HistoryMediaDownloader() {}

    public static void download(Context context, String videoUrl, String audioUrl,
                                String title, Map<String, String> headers,
                                boolean asMp3, Callback callback) {
        download(context, videoUrl, audioUrl, title, headers, asMp3, 0L, callback);
    }

    /**
     * maxDurationSeconds is used for live HLS/DASH capture. Zero means download
     * the complete finite media resource/playlist (VOD).
     */
    public static void download(Context context, String videoUrl, String audioUrl,
                                String title, Map<String, String> headers,
                                boolean asMp3, long maxDurationSeconds, Callback callback) {
        final Context app = context.getApplicationContext();
        final String video = videoUrl == null ? "" : videoUrl.trim();
        final String audio = audioUrl == null ? "" : audioUrl.trim();

        // FFmpegKit's bundled build has no HTTPS protocol. Stage direct MP4
        // sources with Android's TLS-capable OkHttp stack before handing the
        // local file to FFmpegKit. This also preserves the source audio for MP3.
        // Signed CDN URLs may not carry a .mp4/.m4a suffix. Stage ordinary
        // HTTP(S) media through Android TLS, then validate the response type.
        // HLS/DASH manifests stay out of this progressive-file path.
        boolean stageVideo = shouldStageHttpMedia(video);
        boolean stageAudio = shouldStageHttpMedia(audio);
        // FFmpegKit in this build cannot read HTTPS manifests directly. Keep
        // HLS/DASH URLs out of progressive staging, but fail clearly rather than
        // passing an unsupported HTTPS manifest into FFmpeg.
        if ((!video.isEmpty() && isHttpsUrl(video) && !stageVideo)
                || (!audio.isEmpty() && isHttpsUrl(audio) && !stageAudio)) {
            callback.onFinished(false,
                    "رابط البث HLS/DASH يستخدم HTTPS ومحرك الدمج الحالي لا يدعم HTTPS للـ manifests؛ جرّب رابط MP4 مباشر أو اختيار جودة progressive.");
            return;
        }
        // Stage each progressive HTTP(S) rendition independently. One stream may
        // already be local/non-HTTP while the other still needs Android TLS.
        if (stageVideo || stageAudio) {
            File stagingDir = new File(app.getCacheDir(), "history_downloads");
            if (!stagingDir.exists() && !stagingDir.mkdirs()) {
                callback.onFinished(false, "تعذر تجهيز مساحة التنزيل");
                return;
            }
            File stagedVideo = stageVideo
                    ? new File(stagingDir, "video_" + System.nanoTime() + ".media") : null;
            File stagedAudio = stageAudio
                    ? new File(stagingDir, "audio_" + System.nanoTime() + ".audio") : null;
            new Thread(() -> {
                try {
                    if (stagedVideo != null) stageHttpMedia(video, headers, stagedVideo,
                            "جاري تنزيل الفيديو", callback);
                    if (stagedAudio != null) stageHttpMedia(audio, headers, stagedAudio,
                            "جاري تنزيل مسار الصوت", callback);
                    callback.onProgress("جاري دمج وتجهيز الملف النهائي", -1L, -1L);
                    String localVideo = stagedVideo == null ? video : stagedVideo.getAbsolutePath();
                    String localAudio = stagedAudio == null ? audio : stagedAudio.getAbsolutePath();
                    download(app, localVideo, localAudio, title, null,
                            asMp3, maxDurationSeconds, (success, message) -> {
                                if (stagedVideo != null) stagedVideo.delete();
                                if (stagedAudio != null) stagedAudio.delete();
                                callback.onFinished(success, message);
                            });
                } catch (Exception error) {
                    if (stagedVideo != null) stagedVideo.delete();
                    if (stagedAudio != null) stagedAudio.delete();
                    callback.onFinished(false, "تعذر جلب مسارات الوسائط قبل التحويل: "
                            + safeMessage(error));
                }
            }, "Receiver-MP4-HTTPS").start();
            return;
        }
        if (video.isEmpty() && audio.isEmpty()) {
            callback.onFinished(false, "الرابط غير متاح للتنزيل");
            return;
        }
        if (asMp3 && video.isEmpty() && audio.isEmpty()) {
            callback.onFinished(false, "لا يوجد مسار صوت");
            return;
        }

        File workDir = new File(app.getCacheDir(), "history_downloads");
        if (!workDir.exists() && !workDir.mkdirs()) {
            callback.onFinished(false, "تعذر تجهيز مساحة التنزيل");
            return;
        }
        String base = safeName(title);
        String extension = asMp3 ? ".mp3" : ".mp4";
        File output = new File(workDir, "history_" + System.nanoTime() + extension);
        String command;
        String headerBlock = makeHeaders(headers);

        if (asMp3) {
            String source = !audio.isEmpty() ? audio : video;
            command = "-y " + inputArgs(source, headerBlock)
                    + durationArgs(maxDurationSeconds)
                    + " -map 0:a:0 -vn -c:a libmp3lame -q:a 2 "
                    + quote(output.getAbsolutePath());
        } else if (!video.isEmpty() && !audio.isEmpty()) {
            command = "-y " + inputArgs(video, headerBlock)
                    + " " + inputArgs(audio, headerBlock)
                    + durationArgs(maxDurationSeconds)
                    + " -map 0:v:0 -map 1:a:0 -c copy -shortest -movflags +faststart "
                    + quote(output.getAbsolutePath());
        } else if (video.isEmpty()) {
            command = "-y " + inputArgs(audio, headerBlock)
                    + durationArgs(maxDurationSeconds)
                    + " -map 0:a:0 -vn -c:a aac -b:a 256k -movflags +faststart "
                    + quote(output.getAbsolutePath());
        } else {
            // A progressive file may already contain both video and audio.
            // Keep both streams when present; don't require a second audio URL.
            command = "-y " + inputArgs(video, headerBlock)
                    + durationArgs(maxDurationSeconds)
                    + " -map 0:v? -map 0:a? -c copy -movflags +faststart "
                    + quote(output.getAbsolutePath());
        }

        final String primaryCommand = command;
        callback.onProgress("جاري تجهيز الملف النهائي", -1L, -1L);
        FFmpegKit.executeAsync(primaryCommand, session -> {
            boolean ok = ReturnCode.isSuccess(session.getReturnCode())
                    && output.isFile() && output.length() > 0;
            if (!ok && !asMp3) {
                logSessionDiagnostics("primary", session);
                // Some source codecs/containers cannot be copied into MP4.
                // Retry by transcoding to widely supported H.264 + AAC.
                output.delete();
                String fallback;
                if (!video.isEmpty() && !audio.isEmpty()) {
                    fallback = "-y " + inputArgs(video, headerBlock)
                            + " " + inputArgs(audio, headerBlock)
                            + durationArgs(maxDurationSeconds)
                            + " -map 0:v:0 -map 1:a:0 -c:v libopenh264 -b:v 4M"
                            + " -c:a aac -b:a 192k -shortest -movflags +faststart "
                            + quote(output.getAbsolutePath());
                } else {
                    String source = !video.isEmpty() ? video : audio;
                    fallback = "-y " + inputArgs(source, headerBlock)
                            + durationArgs(maxDurationSeconds)
                            + " -map 0:v? -map 0:a? -c:v libopenh264 -b:v 4M"
                            + " -c:a aac -b:a 192k -movflags +faststart "
                            + quote(output.getAbsolutePath());
                }
                callback.onProgress("جاري إعادة التحويل بصيغة متوافقة", -1L, -1L);
                FFmpegKit.executeAsync(fallback, retry -> finishDownload(
                        app, output, base + extension, asMp3, retry, session, video, audio, callback));
                return;
            }
            finishDownload(app, output, base + extension, asMp3, session, null, video, audio, callback);
        });
    }

    private static void finishDownload(Context app, File output, String fileName, boolean asMp3,
                                       com.arthenica.ffmpegkit.FFmpegSession session,
                                       com.arthenica.ffmpegkit.FFmpegSession primarySession,
                                       String videoUrl, String audioUrl, Callback callback) {
        boolean ok = ReturnCode.isSuccess(session.getReturnCode()) && output.isFile() && output.length() > 0;
        String message;
        if (ok) {
            try {
                Uri saved = publish(app, output, fileName, asMp3);
                message = saved == null
                        ? "تم التنزيل داخل مجلد التطبيق: " + output.getAbsolutePath()
                        : "تم حفظ الملف في مجلد Download/AboAdam Receiver";
            } catch (Exception e) {
                ok = false;
                message = "فشل حفظ الملف: " + safeMessage(e);
            }
        } else {
            String code = session.getReturnCode() == null
                    ? "غير متاح" : session.getReturnCode().toString();
            String outputText = session.getOutput();
            String diagnostic = sanitizeDiagnostic(outputText);
            message = "فشل التحويل أو الدمج (FFmpeg: " + code + ")";
            if (!diagnostic.isEmpty()) {
                message += "\n" + diagnostic;
            }
            logSessionDiagnostics("final", session);
        }
        if (!ok) {
            output.delete();
            recordDownloadFailure(app, asMp3, videoUrl, audioUrl, message,
                    primarySession, session);
        }
        callback.onFinished(ok, message);
    }



    /**
     * Keep every failed video/audio download in the same Unified Diagnostics log
     * used by playback and extraction failures. Never persist request headers.
     */
    private static void recordDownloadFailure(Context context, boolean asMp3,
            String videoUrl, String audioUrl, String message,
            com.arthenica.ffmpegkit.FFmpegSession primary,
            com.arthenica.ffmpegkit.FFmpegSession last) {
        try {
            android.content.SharedPreferences prefs =
                    context.getSharedPreferences("receiver_settings", Context.MODE_PRIVATE);
            final String key = "failed_media_log_v1";
            org.json.JSONArray old = new org.json.JSONArray(prefs.getString(key, "[]"));
            org.json.JSONArray next = new org.json.JSONArray();
            org.json.JSONObject entry = new org.json.JSONObject();
            String requested = asMp3
                    ? (!audioUrl.isEmpty() ? audioUrl : videoUrl)
                    : (!videoUrl.isEmpty() ? videoUrl : audioUrl);
            entry.put("time", System.currentTimeMillis());
            entry.put("phase", asMp3 ? "تنزيل الصوت / FFmpeg" : "تنزيل الفيديو / FFmpeg");
            entry.put("requested_url", requested == null ? "" : sanitizeDiagnostic(requested));
            entry.put("resolved_url", "");
            StringBuilder reason = new StringBuilder(message == null ? "فشل التنزيل" : message);
            if (primary != null) appendSessionFailure(reason, "المحاولة الأساسية", primary);
            if (last != null) appendSessionFailure(reason, "المحاولة الأخيرة", last);
            entry.put("reason", reason.toString());
            entry.put("incoming_intent", "download=true; engine=FFmpegKit; format="
                    + (asMp3 ? "MP3" : "MP4")
                    + "; video+audio=" + (!empty(videoUrl) && !empty(audioUrl)));
            String version = "unknown";
            try {
                android.content.pm.PackageInfo info = context.getPackageManager()
                        .getPackageInfo(context.getPackageName(), 0);
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    version = info.getLongVersionCode() + " (" + info.versionName + ")";
                } else {
                    version = info.versionCode + " (" + info.versionName + ")";
                }
            } catch (Exception ignored) {}
            entry.put("version", version);
            next.put(entry);
            for (int i = 0; i < old.length() && next.length() < 40; i++) {
                org.json.JSONObject item = old.optJSONObject(i);
                if (item != null) next.put(item);
            }
            prefs.edit().putString(key, next.toString()).apply();
        } catch (Exception e) {
            android.util.Log.w("ReceiverHistoryDownload", "Could not save unified download failure", e);
        }
    }

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static void appendSessionFailure(StringBuilder out, String label,
            com.arthenica.ffmpegkit.FFmpegSession session) {
        if (session == null) return;
        out.append("\\n").append(label).append(": exit=")
                .append(session.getReturnCode() == null ? "unknown" : session.getReturnCode().toString());
        String output = sanitizeDiagnostic(session.getOutput());
        String trace = sanitizeDiagnostic(session.getFailStackTrace());
        if (!output.isEmpty()) out.append("; output=").append(output);
        if (!trace.isEmpty()) out.append("; trace=").append(trace);
    }

    private static void logSessionDiagnostics(String stage,
            com.arthenica.ffmpegkit.FFmpegSession session) {
        if (session == null) return;
        String output = sanitizeDiagnostic(session.getOutput());
        String trace = sanitizeDiagnostic(session.getFailStackTrace());
        android.util.Log.w("ReceiverHistoryDownload",
                stage + " exit=" + (session.getReturnCode() == null
                        ? "unknown" : session.getReturnCode().toString())
                        + " output=" + output + " trace=" + trace);
    }

    private static String sanitizeDiagnostic(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        String safe = value.replaceAll("https?://[^\\s]+", "[media-url]");
        safe = safe.replaceAll("(?i)(cookie|authorization):[^\\r\\n]*", "$1: [redacted]");
        safe = safe.replaceAll("[\\r\\n]+", " | ").trim();
        if (safe.length() > 700) safe = safe.substring(Math.max(0, safe.length() - 700));
        return safe;
    }

    private static boolean isHttpsUrl(String value) {
        return value != null && value.trim().regionMatches(true, 0, "https://", 0, 8);
    }

    private static boolean shouldStageHttpMedia(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        String lower = value.trim().toLowerCase(java.util.Locale.ROOT);
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))) return false;
        if (lower.matches(".*\\.(m3u8|mpd)(?:[?#].*)?$")
                || lower.contains("application/vnd.apple.mpegurl")
                || lower.contains("application/x-mpegurl")
                || lower.contains("dash+xml")) return false;
        return true;
    }

    private static void stageHttpMedia(String url, Map<String, String> headers, File target,
                                       String phase, Callback callback) throws Exception {
        okhttp3.Request.Builder request = new okhttp3.Request.Builder().url(url).get();
        if (headers != null) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                if (header.getKey() == null || header.getValue() == null) continue;
                String key = header.getKey().trim();
                String value = header.getValue();
                if (value.contains("\r") || value.contains("\n")) continue;
                if (key.equalsIgnoreCase("user-agent") || key.equalsIgnoreCase("referer")
                        || key.equalsIgnoreCase("origin") || key.equalsIgnoreCase("cookie")
                        || key.equalsIgnoreCase("authorization") || key.equalsIgnoreCase("accept")
                        || key.equalsIgnoreCase("accept-language")) {
                    request.header(key, value);
                }
            }
        }
        okhttp3.OkHttpClient client = new okhttp3.OkHttpClient.Builder()
                .followRedirects(true).followSslRedirects(true)
                .retryOnConnectionFailure(true).build();
        try (okhttp3.Response response = client.newCall(request.build()).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new java.io.IOException("HTTP " + response.code());
            }
            String contentType = response.header("Content-Type", "");
            String normalizedType = contentType == null ? ""
                    : contentType.toLowerCase(java.util.Locale.ROOT);
            if (normalizedType.contains("mpegurl") || normalizedType.contains("dash+xml")
                    || normalizedType.startsWith("text/")
                    || normalizedType.contains("html")
                    || normalizedType.contains("json")
                    || normalizedType.contains("xml")) {
                throw new java.io.IOException("المصدر ليس ملف وسائط مباشرًا ("
                        + normalizedType + ")");
            }
            long total = response.body().contentLength();
            long copied = 0L;
            try (InputStream in = response.body().byteStream();
                 OutputStream out = new java.io.FileOutputStream(target)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                long lastProgressAt = 0L;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                    copied += count;
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (now - lastProgressAt >= 250L || (total > 0L && copied >= total)) {
                        callback.onProgress(phase, copied, total);
                        lastProgressAt = now;
                    }
                }
                callback.onProgress(phase, copied, total);
                out.flush();
            }
        }
        if (!target.isFile() || target.length() < 1024) {
            throw new java.io.IOException("ملف الوسائط المستلم غير مكتمل");
        }
    }

    private static String inputArgs(String url, String headers) {
        StringBuilder args = new StringBuilder();
        // Keep HTTP options before each -i: FFmpeg applies them per input, which
        // matters when video and audio are hosted on different authenticated CDNs.
        if (!headers.isEmpty()) args.append("-headers ").append(quote(headers)).append(" ");
        args.append("-rw_timeout 20000000 ");
        args.append("-i ").append(quote(url));
        return args.toString();
    }

    private static String durationArgs(long seconds) {
        return seconds > 0L ? "-t " + seconds + " " : "";
    }

    private static String makeHeaders(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            String key = entry.getKey().trim().toLowerCase(java.util.Locale.ROOT);
            if (!(key.equals("user-agent") || key.equals("referer") || key.equals("origin")
                    || key.equals("cookie") || key.equals("authorization")
                    || key.equals("accept") || key.equals("accept-language"))) continue;
            String value = entry.getValue();
            int maxLength = key.equals("cookie") || key.equals("authorization") ? 8192 : 2048;
            if (value.length() > maxLength || value.contains("\r") || value.contains("\n")) continue;
            out.append(entry.getKey()).append(": ").append(value).append("\r\n");
        }
        return out.toString();
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private static String safeName(String value) {
        String name = value == null ? "AboAdam_Media" : value.trim();
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_")
                .replaceAll("\\s+", " ");
        if (name.isEmpty()) name = "AboAdam_Media";
        if (name.length() > 80) name = name.substring(0, 80).trim();
        return name;
    }

    private static Uri publish(Context context, File source, String name, boolean audio)
            throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, audio ? "audio/mpeg" : "video/mp4");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/AboAdam Receiver");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            Uri item = context.getContentResolver().insert(collection, values);
            if (item == null) throw new IllegalStateException("MediaStore insert returned null");
            boolean complete = false;
            try (InputStream in = new java.io.FileInputStream(source);
                 OutputStream out = context.getContentResolver().openOutputStream(item, "w")) {
                if (out == null) throw new IllegalStateException("Cannot open destination");
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                out.flush();
                complete = true;
            } finally {
                if (complete) {
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    context.getContentResolver().update(item, done, null, null);
                } else {
                    context.getContentResolver().delete(item, null, null);
                }
            }
            source.delete();
            return item;
        }
        File downloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (downloads == null) downloads = context.getFilesDir();
        if (!downloads.exists() && !downloads.mkdirs())
            throw new IllegalStateException("Cannot create downloads folder");
        File target = new File(downloads, name);
        if (!source.renameTo(target)) {
            try (InputStream in = new java.io.FileInputStream(source);
                 OutputStream out = new java.io.FileOutputStream(target)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            }
            source.delete();
        }
        return null;
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }
}
