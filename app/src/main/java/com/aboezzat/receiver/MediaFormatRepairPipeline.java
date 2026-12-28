package com.aboezzat.receiver;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.FFmpegSession;
import com.arthenica.ffmpegkit.ReturnCode;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Targeted compatibility transcode for finite, direct video files only.
 * Adaptive/live playlists are deliberately excluded by the caller.
 * Embedded text tracks are converted to MP4 timed-text; they remain disabled
 * in the player until the viewer explicitly selects them.
 */
final class MediaFormatRepairPipeline {
    interface Listener {
        void onSuccess(File output);
        void onFailure(String diagnostic);
    }

    private final Context context;
    private final String sourceUrl;
    private final Map<String, String> headers;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile FFmpegSession session;
    private volatile long sessionId = -1L;
    private volatile boolean stopped;
    private volatile boolean callbackSent;
    private volatile String state = "not started";
    private volatile String logTail = "";
    private File outputFile;

    MediaFormatRepairPipeline(Context context, String sourceUrl,
                              Map<String, String> headers, Listener listener) {
        this.context = context.getApplicationContext();
        this.sourceUrl = sourceUrl == null ? "" : sourceUrl;
        this.headers = headers == null ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        this.listener = listener;
    }

    void start() throws Exception {
        if (sourceUrl.isEmpty()) throw new IllegalArgumentException("Empty source URL");
        File directory = new File(context.getCacheDir(), "media-format-repair");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("Cannot create format repair cache");
        }
        removeExpiredFiles(directory);
        outputFile = new File(directory, "repaired_" + System.currentTimeMillis() + ".mp4");

        ArrayList<String> args = new ArrayList<>();
        args.add("-hide_banner");
        args.add("-loglevel");
        args.add("warning");
        args.add("-y");
        args.add("-rw_timeout");
        args.add("30000000");
        String headerBlock = buildHeaders();
        if (!headerBlock.isEmpty()) {
            args.add("-headers");
            args.add(headerBlock);
        }
        args.add("-i");
        args.add(sourceUrl);
        args.add("-map");
        args.add("0:v:0");
        args.add("-map");
        args.add("0:a:0?");
        args.add("-map");
        args.add("0:s?");
        args.add("-sn");
        // Re-encode only when Media3 has reported an unsupported container/decoder.
        args.add("-c:v");
        args.add("libx264");
        args.add("-preset");
        args.add("ultrafast");
        args.add("-crf");
        args.add("23");
        args.add("-c:a");
        args.add("aac");
        args.add("-b:a");
        args.add("128k");
        args.add("-c:s");
        args.add("mov_text");
        args.add("-movflags");
        args.add("+faststart");
        args.add("-max_muxing_queue_size");
        args.add("1024");
        args.add(outputFile.getAbsolutePath());

        state = "transcoding";
        FFmpegSession created = FFmpegKit.executeWithArgumentsAsync(
                args.toArray(new String[0]),
                completed -> mainHandler.post(() -> complete(completed)),
                log -> {
                    if (log == null || log.getMessage() == null) return;
                    String message = log.getMessage().replaceAll("https?://\\S+", "[URL]");
                    if (message.length() > 300) message = message.substring(0, 300);
                    logTail = (logTail + "\\n" + message);
                    if (logTail.length() > 3000) logTail = logTail.substring(logTail.length() - 3000);
                },
                null
        );
        if (created == null) throw new IllegalStateException("FFmpegKit did not create a session");
        session = created;
        sessionId = created.getSessionId();
    }

    private String buildHeaders() {
        StringBuilder result = new StringBuilder();
        boolean hasUserAgent = false;
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String name = entry.getKey();
            String value = entry.getValue();
            if (name == null || value == null || value.isEmpty()
                    || name.indexOf('\\r') >= 0 || name.indexOf('\\n') >= 0
                    || value.indexOf('\\r') >= 0 || value.indexOf('\\n') >= 0
                    || value.length() > 8192) continue;
            if ("host".equalsIgnoreCase(name) || "content-length".equalsIgnoreCase(name)
                    || "connection".equalsIgnoreCase(name) || "range".equalsIgnoreCase(name)) continue;
            hasUserAgent |= "user-agent".equalsIgnoreCase(name);
            result.append(name).append(": ").append(value).append("\\r\\n");
        }
        if (!hasUserAgent) {
            result.append("User-Agent: Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36\\r\\n");
        }
        return result.toString();
    }

    private void complete(FFmpegSession completed) {
        if (stopped || callbackSent) return;
        callbackSent = true;
        boolean success = completed != null && ReturnCode.isSuccess(completed.getReturnCode())
                && outputFile != null && outputFile.isFile() && outputFile.length() > 1024L;
        state = success ? "completed" : "failed";
        if (success) {
            if (listener != null) listener.onSuccess(outputFile);
        } else if (listener != null) {
            String code = completed == null ? "missing session" : String.valueOf(completed.getReturnCode());
            listener.onFailure("FFmpeg conversion failed; returnCode=" + code + "; state=" + state
                    + "; log=" + logTail);
        }
    }

    void stop() {
        if (stopped) return;
        stopped = true;
        state = "stopped";
        long id = sessionId;
        if (id > 0L) {
            try { FFmpegKit.cancel(id); } catch (Exception ignored) { }
        }
    }

    private static void removeExpiredFiles(File directory) {
        File[] files = directory.listFiles((dir, name) -> name.startsWith("repaired_") && name.endsWith(".mp4"));
        if (files == null) return;
        long cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
        for (File file : files) {
            if (file.lastModified() < cutoff) {
                try { file.delete(); } catch (Exception ignored) { }
            }
        }
    }
}
