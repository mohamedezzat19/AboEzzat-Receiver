
package com.aboezzat.receiver;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.media.MediaMetadataRetriever;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.wifi.WifiManager;
import android.net.Network;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.CookieManager;
import android.view.Window;
import android.view.WindowManager;
import android.util.TypedValue;
import android.util.Log;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.Button;
import org.json.JSONObject;
import org.json.JSONArray;
import okhttp3.OkHttpClient;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.C;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.ui.PlayerView;


import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.net.URL;
import java.net.HttpURLConnection;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.X509TrustManager;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@UnstableApi
/** Receiver playback and browser capture activity. */
public class MainActivity extends Activity {

    private static final String TAG = "AboEzzatReceiver";
    private static final int REQUEST_INTERNAL_SHARE_TO_CAST = 8820;
    private static final int REQUEST_BROWSER_FILE_CHOOSER = 8821;
    private android.webkit.ValueCallback<Uri[]> pendingBrowserFileChooser;
    private String pendingCastShareClientId = "";
    private String pendingCastShareIp = "";
    private String pendingCastShareFingerprint = "";
    private Uri pendingCastShareUri = null;
    private volatile boolean extractionInProgress = false;
    private volatile int extractionAttemptCount = 0;
    private volatile String extractionStatus = "idle";
    private volatile String lastJsonIndexDiagnostic = "";
    // URLs whose response body was positively identified as an HLS playlist,
    // even when the server gives them a misleading .json suffix or MIME type.
    private final java.util.Set<String> detectedHlsManifestUrls =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());
    // MIME type advertised by a DLNA controller's DIDL-Lite <res protocolInfo="...">.
    private volatile String currentDlnaMimeType = "";
    private volatile String arabicSubtitleAutoAttemptedUrl = "";
    private volatile String lastIncomingIntentDiagnostic = "";
    private volatile String playbackStatusMessage = "";
    private volatile String originalIncomingMediaUrl = "";
    private volatile java.util.Map<String, String> pendingPlaybackHeaders = java.util.Collections.emptyMap();
    private final Object tikTokCdnDiagnosticLock = new Object();
    private String lastTikTokCdnResponseDiagnostic = "";
    private long lastTikTokCdnBytesReceived = 0L;
    private String lastTikTokCdnInitialBytes = "not captured";
    private boolean lastTikTokCdnTransferEnded = false;
    private boolean lastTikTokCdnReachedEof = false;
    private long lastTikTokCdnTransferStartMs = 0L;
    private long lastTikTokCdnTransferDurationMs = -1L;
    private String lastTikTokCdnHttpStatus = "unknown";
    private String lastTikTokCdnReadError = "none";
    private String lastTikTokCdnFlvProbe = "not captured";
    // Safe, query-free diagnostics for MP4/HLS/DASH network failures.
    private volatile String lastMediaHttpResponseDiagnostic = "no media response captured";
    private volatile long lastMediaHttpBytesReceived = 0L;
    // Latest Media3 renderer/track state for unified playback diagnostics.
    private volatile String lastPlayerRendererDiagnostic = "لم تُسجل حالة مسارات المشغّل بعد";
    private volatile String lastDecoderDiagnostic = "لم يبدأ تسجيل أحداث Decoder بعد";

    private FrameLayout root;
    private LinearLayout welcomeScreen;

    private ImageView welcomeBackground;
    private OverlayHudRenderer overlayHudHomeRenderer;
    // Avoid re-decoding/replacing the Home artwork on every pause/resume cycle.
    private String appliedWelcomeBackgroundUri = null;
    private String appliedWelcomePortraitUri = null;
    private String appliedBrandPortraitUri = null;
    private FrameLayout welcomePortraitFrame;
    private ImageView welcomePortraitImage;
    private TextView welcomeGreetingOverlay;
    private TextView welcomeBrandOverlay;
    private TextView welcomeBrandTvIconOverlay;
    private TextView welcomeBrandSubtitleOverlay;
    private TextView welcomeStatusHeadingOverlay;
    private TextView welcomeStatusHintOverlay;
    private TextView welcomeRemembranceOverlay;
    private boolean editableWelcomeArtwork = false;
    private final java.util.ArrayList<View> customWelcomeElements = new java.util.ArrayList<>();
    // Persistent circular brand portrait: uses the standalone app icon artwork.
    private FrameLayout persistentBrandBadge;
    private ImageView persistentBrandPortrait;
    private static final int REQUEST_WELCOME_PORTRAIT = 8810;
    private static final int REQUEST_BRAND_PORTRAIT = 8811;
    private LinearLayout connectionCard;
    private TextView ipText;
    private TextView receiverStatusText;
    private TextView connectionHeadingText;
    private TextView connectionBrandText;
    private TextView connectionPortText;
    private TextView connectionInstructionsText;

    private PlayerView playerView;
    private View audioNowPlayingPanel;
    private ImageView audioArtworkView;
    private TextView audioTitleView;
    private TextView audioArtistView;
    private android.widget.ImageButton managedQueueNextButton;
    private FrameLayout playerBufferingOverlay;
    private TextView playerBufferingText;
    private android.widget.ProgressBar playerBufferingProgress;
    private TextView playerSubtitleButton;
    private boolean currentPlaybackHasVideo = false;
    private String currentPlaybackAudioUrl = "";
    private boolean currentPlaybackAudioFallbackAttempted = false;
    private boolean behindLiveWindowRecoveryAttempted = false;
    private java.util.Map<String, String> currentPlaybackHeaders = java.util.Collections.emptyMap();
    private final java.util.ArrayList<String> playbackQueue = new java.util.ArrayList<>();
    private int playbackQueueIndex = -1;
    private static final class PlaybackHistoryItem {
        String videoUrl;
        String audioUrl;
        String title;
        java.util.Map<String, String> headers;
        PlaybackHistoryItem(String videoUrl, String audioUrl, String title) {
            this(videoUrl, audioUrl, title, java.util.Collections.emptyMap());
        }
        PlaybackHistoryItem(String videoUrl, String audioUrl, String title,
                            java.util.Map<String, String> headers) {
            this.videoUrl = videoUrl;
            this.audioUrl = audioUrl;
            this.title = title;
            this.headers = headers == null ? new java.util.LinkedHashMap<>()
                    : new java.util.LinkedHashMap<>(headers);
        }
    }
    private final java.util.ArrayList<PlaybackHistoryItem> playbackHistoryItems = new java.util.ArrayList<>();
    private AlertDialog historyDialog;
    private int historyScrollPosition = 0;
    private boolean reopenHistoryAfterPlayback = false;
    private WebView fallbackWebView;
    // Full TV browser chrome, separate from media-fallback playback.
    private FrameLayout browserOverlay;
    private FrameLayout browserBody;
    private LinearLayout browserToolbar;
    private LinearLayout browserTabStrip;
    private TextView browserBackButton;
    private TextView browserForwardButton;
    private TextView browserReloadButton;
    private TextView browserStopButton;
    private TextView browserSecurityIndicator;
    private TextView browserClearAddressButton;
    private android.widget.HorizontalScrollView browserTabScroll;
    private int browserTabProgress = 100;
    private static final int MAX_BROWSER_TABS = 20;
    private ViewGroup browserToolbarOriginalParent;
    private boolean browserToolbarInFullscreen = false;
    private final Handler browserChromeHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideFullscreenBrowserToolbar = () -> {
        if (browserToolbarInFullscreen && browserToolbar != null) {
            browserToolbar.setVisibility(View.GONE);
        }
    };
    private TextView tvVirtualCursor;
    private float tvCursorX = 0f;
    private float tvCursorY = 0f;
    private boolean tvCursorInitialized = false;
    private EditText browserAddress;
    private ProgressBar browserProgress;
    private FrameLayout browserHomePanel;
    private LinearLayout browserBookmarksContainer;
    private static final int REQUEST_BROWSER_VOICE = 7421;
    private boolean tvBrowserMode = false;
    private WebView pendingPopupWebView;
    private WebView activePopupWebView;
    private AlertDialog popupRequestDialog;
    private final Handler popupHandler = new Handler(Looper.getMainLooper());
    private final Handler playerControlsHandler = new Handler(Looper.getMainLooper());
    private final Runnable hidePlayerControlsRunnable = () -> {
        if (playerView != null && playerView.getVisibility() == View.VISIBLE) {
            playerView.hideController();
        }
    };
    private TextView browserShortcut;
    private TextView settingsHomeButton;
    private TextView browserHomeButton;
    private TextView shareHomeButton;
    private TextView playerSettingsButton;
    private TextView playerDownloadButton;
    private TextView playerSubtitleControlButton;
    private androidx.appcompat.widget.AppCompatImageButton playerDownloadControlButton;
    private TextView playerSettingsControlButton;
    private TextView playerQualityControlButton;
    private TextView playerRepeatControlButton;
    private final Handler imageControlsHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideImageControlsRunnable = () -> setImageControlsVisible(false);
    private boolean imageControlsVisible = false;
    private String currentImageUrl = "";
    private ImageView imageView;
    // Invalidates late bitmap callbacks when another image/video session takes over.
    private volatile long imageLoadGeneration = 0L;
    // Bound the in-memory image-session history so a long slideshow cannot grow without limit.
    private static final int MAX_RECEIVED_IMAGE_HISTORY = 200;
    private final java.util.ArrayList<String> receivedImageQueue = new java.util.ArrayList<>();
    private int receivedImageIndex = -1;
    private boolean navigatingImageQueue = false;
    private boolean imageSlideshowRunning = false;
    private final Handler imageSlideshowHandler = new Handler(Looper.getMainLooper());
    // General Cast playlist state is deliberately separate from playback history and image history.
    private final java.util.ArrayList<JSONObject> managedPlaybackQueue = new java.util.ArrayList<>();
    private final Handler managedQueueHandler = new Handler(Looper.getMainLooper());
    private int managedPlaybackQueueIndex = -1;
    private long managedQueueSessionId = 0L;
    private boolean managedQueueActive = false;
    private androidx.media3.exoplayer.source.preload.DefaultPreloadManager managedQueuePreloadManager;
    private androidx.media3.exoplayer.source.preload.DefaultPreloadManager.Builder managedQueuePreloadManagerBuilder;
    private DefaultLoadControl managedQueuePreloadLoadControl;
    private final java.util.Map<Integer, MediaItem> managedQueuePreloadItems = new java.util.HashMap<>();
    private final java.util.Map<Integer, Bitmap> managedQueuePreloadedImages = new java.util.HashMap<>();
    private final java.util.Set<String> managedQueueImagePreloadInFlight = java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private final java.util.concurrent.ExecutorService managedQueueImagePreloadExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private final java.util.Set<Integer> managedQueuePreloadIndexes = new java.util.HashSet<>();
    private final java.util.List<androidx.media3.exoplayer.trackselection.DefaultTrackSelector> managedQueueTrackSelectors = new java.util.ArrayList<>();
    private volatile int managedQueuePreloadTargetIndex = -1;
    private boolean managedQueueItemAdvanced = false;
    private boolean managedQueueCurrentItemStarted = false;
    private String managedQueueExpectedPlayerUrl = "";
    private final Runnable imageSlideshowRunnable = new Runnable() {
        @Override public void run() {
            if (imageSlideshowRunning && imageView != null && imageView.getVisibility() == View.VISIBLE) {
                // When Add is waiting behind a pre-existing image session, finish one
                // complete pass through that group before starting the appended queue.
                if (managedQueueActive && managedPlaybackQueueIndex < 0
                        && receivedImageIndex >= receivedImageQueue.size() - 1) {
                    imageSlideshowRunning = false;
                    if (imagePlayPauseControl != null) imagePlayPauseControl.setText("▶");
                    advanceManagedQueue();
                    return;
                }
                navigateReceivedImage(1);
                if (imageSlideshowRunning) imageSlideshowHandler.postDelayed(this, getImageSlideshowIntervalMs());
            }
        }
    };
    private LinearLayout imagePlaybackControls;
    private TextView imagePreviousControl, imagePlayPauseControl, imageNextControl, imageSettingsControl;
    private String pendingBrowserUrl = "";
    private volatile boolean fallbackStreamCaptured = false;
    private volatile String fallbackPageUrl = "";
    private volatile String lastSharedBrowserActiveFrameUrl = "";
    // When page extraction fails, let the internal browser hand its first
    // public media request back to the shared-download flow.
    private volatile boolean sharedBrowserCaptureMode = false;
    // TikTok LIVE pages get a bounded, page-scoped capture session like the Cast browser.
    private volatile boolean receiverTikTokLiveAutoCaptureMode = false;
    // Keep early Instagram preload requests until the requested post actually starts playing.
    private volatile int instagramCaptureWaitAttempts = 0;
    private final Object sharedBrowserCaptureLock = new Object();
    private final java.util.LinkedHashMap<String, java.util.Map<String, String>> sharedBrowserCaptureCandidates =
            new java.util.LinkedHashMap<>();
    private final java.util.Set<String> receiverXSyndicationInFlight =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private final java.util.Set<String> receiverXSyndicationCompleted =
            java.util.Collections.synchronizedSet(new java.util.HashSet<>());
    private volatile java.util.List<YoutubeDirectExtractor.QualityOption> lastSharedBrowserVideoOptions =
            new java.util.ArrayList<>();
    private volatile String lastSharedBrowserAudioUrl = null;
    private volatile String lastSharedBrowserTitle = "";
    private volatile String lastSharedBrowserPageUrl = "";
    private volatile java.util.Map<String, String> lastSharedBrowserHeaders = new java.util.LinkedHashMap<>();
    private TextView browserMediaButton;
    private TextView browserMenuButton;
    private final Handler sharedBrowserCaptureHandler = new Handler(Looper.getMainLooper());
    private final Runnable flushSharedBrowserCapture = this::finishSharedBrowserCapture;
    private final Handler backPressHandler = new Handler(Looper.getMainLooper());
    private boolean backPressedOnceInBrowser = false;
    private final Runnable resetBrowserBackPress = () -> backPressedOnceInBrowser = false;
    private boolean backPressedOnceAtHome = false;
    private final Runnable resetHomeBackPress = () -> backPressedOnceAtHome = false;
    private View webFullscreenView;
    private WebChromeClient.CustomViewCallback webFullscreenCallback;
    private float imageZoomScale = 1.0f;
    private float imagePanX = 0f;
    private float imagePanY = 0f;
    private float imageDownX = 0f;
    private float imageDownY = 0f;
    private float imageGestureStartX = 0f;
    private float imageGestureStartY = 0f;
    private boolean imageDragging = false;
    private ProgressBar imageLoading;
    private ExoPlayer player;
    private volatile int pendingRemoteMaxVideoHeight = 0;
    private volatile TikTokFfmpegHlsPipeline tikTokFfmpegHlsPipeline;
    private volatile MediaFormatRepairPipeline mediaFormatRepairPipeline;
    private volatile String mediaFormatRepairAttemptedUrl = "";
    private volatile long tikTokFfmpegPlaybackAttemptToken = 0L;
    private volatile boolean tikTokFfmpegPlaybackStarted = false;
    private volatile boolean tikTokFfmpegFailureRecorded = false;
    private volatile boolean externalVlcFallbackLaunched = false;
    // Keep the selected level separately from mute state.
    private float lastNonZeroVolume = 1.0f;
    private boolean muted = false;
    private boolean playerControllerVisible = false;
    private boolean isDashManifestUrl(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.contains(".mpd") || lower.contains("application/dash+xml") || lower.contains("format=mpd");
    }

    private String buildDashTrackDiagnostic() {
        if (player == null) return "المشغّل غير مهيأ.";
        StringBuilder out = new StringBuilder();
        int state = player.getPlaybackState();
        out.append("حالة المشغّل: ").append(state == Player.STATE_READY ? "READY" : state == Player.STATE_BUFFERING ? "BUFFERING" : state == Player.STATE_IDLE ? "IDLE" : state == Player.STATE_ENDED ? "ENDED" : "UNKNOWN");
        out.append("\nالتحميل مستمر: ").append(player.isLoading() ? "نعم" : "لا");
        out.append("\nالوقت الحالي: ").append(player.getCurrentPosition() / 1000).append(" ثانية");
        androidx.media3.common.VideoSize size = player.getVideoSize();
        out.append("\nمقاس الفيديو: ").append(size.width).append("x").append(size.height);
        boolean videoSelected = false, audioSelected = false, drmDetected = false;
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            int type = group.getType();
            String kind = type == C.TRACK_TYPE_VIDEO ? "فيديو" : type == C.TRACK_TYPE_AUDIO ? "صوت" : type == C.TRACK_TYPE_TEXT ? "ترجمة" : "مسار آخر";
            out.append("\n").append(kind).append(": ");
            for (int i = 0; i < group.length; i++) {
                androidx.media3.common.Format f = group.getTrackFormat(i);
                boolean selected = group.isTrackSelected(i);
                boolean supported = group.isTrackSupported(i);
                if (type == C.TRACK_TYPE_VIDEO && selected) videoSelected = true;
                if (type == C.TRACK_TYPE_AUDIO && selected) audioSelected = true;
                if (f.drmInitData != null) drmDetected = true;
                if (i > 0) out.append(" | ");
                out.append(f.sampleMimeType == null ? "نوع غير معروف" : f.sampleMimeType);
                if (f.codecs != null) out.append(" (").append(f.codecs).append(")");
                if (f.width > 0 && f.height > 0) out.append(" ").append(f.width).append("x").append(f.height);
                out.append(selected ? " [محدد]" : "").append(supported ? "" : " [غير مدعوم]");
            }
            if (group.length == 0) out.append("لا توجد صيغ");
        }
        out.append("\nمسار فيديو محدد: ").append(videoSelected ? "نعم" : "لا");
        out.append("\nمسار صوت محدد: ").append(audioSelected ? "نعم" : "لا");
        out.append("\nمساحة التحميل المؤقت: ").append(Math.max(0L, player.getBufferedPosition() - player.getCurrentPosition()) / 1000).append(" ثانية");
        out.append("\nالمدة: ").append(player.getDuration() == C.TIME_UNSET ? "غير معروفة" : (player.getDuration() / 1000) + " ثانية");
        out.append("\nبيانات DRM ظاهرة: ").append(drmDetected ? "نعم" : "لا");
        androidx.media3.common.PlaybackException playerError = player.getPlayerError();
        out.append("\nآخر خطأ للمشغّل: ").append(playerError == null ? "لا يوجد خطأ مسجل" : getPlaybackFailureDiagnostic(playerError));
        return out.toString();
    }

    private void showDashPlaybackDiagnostic(String requestedUrl) {
        if (isFinishing() || isDestroyed() || player == null || !requestedUrl.equals(currentPlaybackUrl)) return;
        // Do not interrupt healthy DASH playback. Show the diagnostic only when
        // Media3 has failed or the stream is still idle/buffering after startup.
        int playbackState = player.getPlaybackState();
        if (player.getPlayerError() == null
                && playbackState != Player.STATE_IDLE
                && playbackState != Player.STATE_BUFFERING) return;
        String details = buildDashTrackDiagnostic();
        Log.i(TAG, "DASH playback diagnostic: " + details.replace('\n', ' '));
        newReceiverDialogBuilder().setTitle("تشخيص بث DASH")
                .setMessage(details + "\n\nانسخ التشخيص وأرسله لتحديد سبب الشاشة السوداء.")
                .setPositiveButton("نسخ التشخيص", (dialog, which) -> {
                    android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DASH diagnostic", details));
                        Toast.makeText(this, "تم نسخ التشخيص", Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("إغلاق", null).show();
    }



    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkCallbackRegistered = false;

    private final Object playerLock = new Object();
    private SharedPreferences playbackPrefs;
    private String currentPlaybackUrl = "";
    private String currentPlaybackFallbackUrl = "";
    // A failed temporary CDN URL may be refreshed once from its original page.
    private boolean sourcePageRetryAttempted = false;
    private boolean smartTubeFallbackAttempted = false;
    private final Handler sleepTimerHandler = new Handler(Looper.getMainLooper());
    private Runnable sleepTimerRunnable;
    private final Handler playbackProgressHandler = new Handler(Looper.getMainLooper());
    private final Handler startupBufferHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingStartupPlayback;
    // DLNA controllers may send Play/Pause/Stop before Media3 has finished
    // creating the player for the URI just received through SetAVTransportURI.
    private String pendingDlnaTransportCommand = "";
    // Keep the latest DLNA seek request until the newly requested item is ready.
    private long pendingDlnaSeekPositionMs = -1L;
    // Persist the position against the URI actually loaded in ExoPlayer. The
    // mutable currentPlaybackUrl can already point at the next request.
    private void savePlaybackPositionLocked() {
        if (player == null || playbackPrefs == null
                || player.getPlaybackState() == Player.STATE_ENDED
                || player.getCurrentMediaItem() == null
                || player.getCurrentMediaItem().localConfiguration == null) {
            // Do not recreate a resume point after STATE_ENDED cleared it.
            return;
        }
        String itemUrl = player.getCurrentMediaItem().localConfiguration.uri.toString();
        if (itemUrl == null || itemUrl.isEmpty()) return;
        long position = Math.max(0L, player.getCurrentPosition());
        playbackPrefs.edit().putLong("position_" + itemUrl.hashCode(), position).apply();
    }

    private final Runnable playbackProgressRunnable = new Runnable() {
        @Override public void run() {
            synchronized (playerLock) {
                if (player != null && player.isPlaying()) {
                    savePlaybackPositionLocked();
                }
                long pos = player == null ? 0L : Math.max(0L, player.getCurrentPosition());
                long dur = player == null || player.getDuration() == C.TIME_UNSET ? 0L : Math.max(0L, player.getDuration());
                int vol = player == null ? 100 : Math.round(player.getVolume() * 100f);
                getSharedPreferences("AboEzzatDlnaState", MODE_PRIVATE).edit()
                        .putLong("position_ms", pos).putLong("duration_ms", dur)
                        .putLong("volume_percent", Math.max(0, Math.min(100, vol))).apply();
            }
            // Keep the authenticated status endpoint's active-session timestamp fresh
            // while a video, audio track, or still image is genuinely on screen.
            persistExtractionState();
            playbackProgressHandler.postDelayed(this, 3000L);
        }
    };

    // تجميع روابط الفيديو/الصورة والصوت التي تصل كطلبين منفصلين بفاصل قصير.
    private final Handler mediaHandler = new Handler(Looper.getMainLooper());
    private String pendingVisualUrl;
    private String pendingAudioUrl;
    private String pendingPlaybackSourceUrl;
    private Runnable pendingPlayback;

    private int dp(float value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                getResources().getDisplayMetrics()
        );
    }


    private static final String FAILED_MEDIA_LOG_PREF = "failed_media_log_v1";
    private static final int MAX_FAILED_MEDIA_LOG_ENTRIES = 3;

    private String redactSensitiveUrl(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        try {
            Uri uri = Uri.parse(value.trim());
            Uri.Builder builder = uri.buildUpon().clearQuery();
            java.util.Set<String> sensitive = new java.util.HashSet<>(java.util.Arrays.asList(
                    "token", "access_token", "auth", "authorization", "key", "api_key",
                    "apikey", "signature", "sig", "sign", "expire", "expires", "_session_id", "session_id", "abr_pts", "session", "sessionid", "password",
                    "passwd", "secret", "jwt", "expiresig"));
            for (String name : uri.getQueryParameterNames()) {
                String lower = name.toLowerCase(Locale.ROOT);
                if (sensitive.contains(lower) || lower.endsWith("_token")
                        || lower.endsWith("_secret") || lower.endsWith("_signature")) {
                    builder.appendQueryParameter(name, "[REDACTED]");
                } else {
                    for (String parameterValue : uri.getQueryParameters(name)) {
                        builder.appendQueryParameter(name, parameterValue);
                    }
                }
            }
            return builder.build().toString();
        } catch (Exception ignored) {
            return value.replaceAll("(?i)(token|key|auth|signature|sig|session|password)=([^&\\s]+)",
                    "$1=[REDACTED]");
        }
    }

    private void recordReceiverFailure(String phase, String requestedUrl,
                                       String resolvedUrl, String reason) {
        if (requestedUrl == null || requestedUrl.trim().isEmpty()) return;
        try {
            SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
            org.json.JSONArray old = new org.json.JSONArray(prefs.getString(FAILED_MEDIA_LOG_PREF, "[]"));
            org.json.JSONArray next = new org.json.JSONArray();
            org.json.JSONObject entry = new org.json.JSONObject();
            entry.put("time", System.currentTimeMillis());
            entry.put("phase", phase == null ? "غير معروف" : phase);
            entry.put("requested_url", requestedUrl);
            entry.put("resolved_url", resolvedUrl == null ? "" : resolvedUrl);
            entry.put("reason", reason == null ? "" : reason);
            entry.put("incoming_intent", lastIncomingIntentDiagnostic == null ? "" : lastIncomingIntentDiagnostic);
            if (phase != null && phase.toLowerCase(Locale.ROOT).contains("tiktok")) {
                entry.put("technical_diagnostic", buildTikTokFailureDiagnostic());
            }
            entry.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            next.put(entry);
            for (int i = 0; i < old.length() && next.length() < MAX_FAILED_MEDIA_LOG_ENTRIES; i++) {
                Object item = old.opt(i);
                if (item instanceof org.json.JSONObject) next.put(item);
            }
            prefs.edit().putString(FAILED_MEDIA_LOG_PREF, next.toString()).apply();
        } catch (Exception e) {
            Log.w(TAG, "Could not save failed-media diagnostic entry");
        }
    }

    private void recordSharedOperationFailure(MediaOperationContext operation, String phase,
            String resolvedUrl, String reason) {
        if (operation == null || operation.getSourceUrl().trim().isEmpty()) return;
        try {
            SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
            org.json.JSONArray old = new org.json.JSONArray(prefs.getString(FAILED_MEDIA_LOG_PREF, "[]"));
            org.json.JSONArray next = new org.json.JSONArray();
            org.json.JSONObject entry = new org.json.JSONObject();
            entry.put("time", System.currentTimeMillis());
            entry.put("operation_id", operation.getOperationId());
            entry.put("operation_stage", operation.getStage());
            entry.put("operation_action", operation.getAction());
            entry.put("phase", phase == null ? "استخراج الوسائط" : phase);
            entry.put("requested_url", operation.getSourceUrl());
            entry.put("resolved_url", resolvedUrl == null ? "" : resolvedUrl);
            entry.put("source_platform", operation.getPlatform());
            entry.put("media_title", operation.getTitle());
            entry.put("download_video_url", operation.getVideoUrl());
            entry.put("download_audio_url", operation.getAudioUrl());
            entry.put("selected_quality", operation.getSelectedQuality());
            entry.put("reason", reason == null ? "فشل دون رسالة تفصيلية" : reason);
            entry.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            next.put(entry);
            for (int i = 0; i < old.length() && next.length() < MAX_FAILED_MEDIA_LOG_ENTRIES; i++) {
                Object item = old.opt(i);
                if (item instanceof org.json.JSONObject) next.put(item);
            }
            prefs.edit().putString(FAILED_MEDIA_LOG_PREF, next.toString()).apply();
        } catch (Exception error) {
            Log.w(TAG, "Could not save operation-scoped media failure", error);
        }
    }

    private org.json.JSONArray readFailedMediaLog() {
        try {
            SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
            org.json.JSONArray stored = new org.json.JSONArray(prefs.getString(FAILED_MEDIA_LOG_PREF, "[]"));
            org.json.JSONArray latest = new org.json.JSONArray();
            for (int i = 0; i < stored.length() && latest.length() < MAX_FAILED_MEDIA_LOG_ENTRIES; i++) {
                org.json.JSONObject item = stored.optJSONObject(i);
                if (item != null) latest.put(item);
            }
            if (latest.length() != stored.length()) {
                prefs.edit().putString(FAILED_MEDIA_LOG_PREF, latest.toString()).apply();
            }
            return latest;
        } catch (Exception ignored) {
            return new org.json.JSONArray();
        }
    }

    private String buildFailedMediaReport(org.json.JSONObject entry, boolean includeFullUrls) {
        String requested = entry.optString("requested_url", "");
        String resolved = entry.optString("resolved_url", "");
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        StringBuilder report = new StringBuilder();
        report.append("AboEzzat Receiver - Failed Media Diagnostic\n")
                .append("Time: ").append(format.format(new java.util.Date(entry.optLong("time")))).append("\n")
                .append("Phase: ").append(entry.optString("phase", "unknown")).append("\n")
                .append("Reason: ").append(entry.optString("reason", "not available")).append("\n")
                .append("App version: ").append(entry.optString("version", "unknown")).append("\n")
                .append("Requested URL: ").append(includeFullUrls ? requested : redactSensitiveUrl(requested)).append("\n");
        String operationId = entry.optString("operation_id", "");
        if (!operationId.isEmpty()) report.append("Operation ID: ").append(operationId).append("\\n");
        String platform = entry.optString("source_platform", "");
        if (!platform.isEmpty()) report.append("Source platform: ").append(platform).append("\\n");
        String quality = entry.optString("selected_quality", "");
        if (!quality.isEmpty()) report.append("Selected quality: ").append(quality).append("\\n");
        String downloadType = entry.optString("download_type", "");
        if (!downloadType.isEmpty()) report.append("Download type: ").append(downloadType).append("\\n");
        String mediaTitle = entry.optString("media_title", "");
        if (!mediaTitle.isEmpty()) report.append("Media title: ").append(mediaTitle).append("\\n");
        String downloadVideo = entry.optString("download_video_url", "");
        if (!downloadVideo.isEmpty()) report.append("Download video URL: ")
                .append(includeFullUrls ? downloadVideo : redactSensitiveUrl(downloadVideo)).append("\\n");
        String downloadAudio = entry.optString("download_audio_url", "");
        if (!downloadAudio.isEmpty()) report.append("Download audio URL: ")
                .append(includeFullUrls ? downloadAudio : redactSensitiveUrl(downloadAudio)).append("\\n");
        String intentShape = entry.optString("incoming_intent", "");
        if (!intentShape.isEmpty()) report.append("Incoming intent: ").append(intentShape).append("\n");
        String technical = entry.optString("technical_diagnostic", "");
        if (!technical.isEmpty()) report.append("Technical diagnostic:\n").append(technical).append("\n");
        if (!resolved.isEmpty()) {
            report.append("Resolved URL: ").append(includeFullUrls ? resolved : redactSensitiveUrl(resolved)).append("\n");
        }
        report.append("Device: ").append(android.os.Build.MANUFACTURER).append(" ")
                .append(android.os.Build.MODEL).append(" / Android ")
                .append(android.os.Build.VERSION.RELEASE);
        return report.toString();
    }

    private void copyFailedMediaReport(String report) {
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, "تعذر فتح الحافظة", Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText(
                "AboAdam Receiver failure diagnostic", report));
        Toast.makeText(this, "تم نسخ تقرير المشكلة — ابعته هنا مباشرة", Toast.LENGTH_LONG).show();
    }

    /**
     * Show safe, ready-to-send diagnostics directly in the failure recovery UI.
     * Signed URL tokens are redacted by buildFailedMediaReport(..., false).
     */
    private void showFailureReportActions(String pageUrl, String reason,
            boolean browserAlreadyOpened) {
        org.json.JSONObject entry = null;
        org.json.JSONArray failures = readFailedMediaLog();
        for (int i = 0; i < failures.length(); i++) {
            org.json.JSONObject candidate = failures.optJSONObject(i);
            if (candidate != null && pageUrl != null
                    && pageUrl.equals(candidate.optString("requested_url", ""))) {
                entry = candidate;
                break;
            }
        }
        if (entry == null) {
            entry = new org.json.JSONObject();
            try {
                entry.put("time", System.currentTimeMillis());
                entry.put("phase", "استخراج رابط الوسائط");
                entry.put("requested_url", pageUrl == null ? "" : pageUrl);
                entry.put("reason", reason == null ? "تعذر استخراج رابط الوسائط" : reason);
                entry.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            } catch (Exception ignored) { }
        }
        final String report = buildFailedMediaReport(entry, false);
        AlertDialog.Builder builder = newReceiverDialogBuilder()
                .setTitle("تعذر استخراج رابط الوسائط")
                .setMessage((reason == null || reason.trim().isEmpty()
                        ? "لم يتم استخراج رابط قابل للاستخدام." : reason)
                        + "\n\nتقدر تنسخ التقرير أو تعرضه كرمز QR.");
        if (!browserAlreadyOpened) {
            builder.setPositiveButton("فتح في المتصفح", (dialog, which) -> {
                sharedBrowserCaptureMode = true;
                fallbackStreamCaptured = false;
                synchronized (sharedBrowserCaptureLock) {
                    sharedBrowserCaptureCandidates.clear();
                }
                sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
                pendingBrowserUrl = pageUrl;
                openTvBrowser();
                Toast.makeText(this,
                        "شغّل الفيديو داخل الصفحة؛ Receiver هيلتقط طلبات الوسائط المتاحة",
                        Toast.LENGTH_LONG).show();
            });
            builder.setNeutralButton("عرض QR للتقرير", (dialog, which) -> showDiagnosticReportQr(report));
            builder.setNegativeButton("نسخ التقرير", (dialog, which) -> copyFailedMediaReport(report));
        } else {
            builder.setPositiveButton("نسخ التقرير", (dialog, which) -> copyFailedMediaReport(report));
            builder.setNeutralButton("عرض QR للتقرير", (dialog, which) -> showDiagnosticReportQr(report));
            builder.setNegativeButton("إلغاء", null);
        }
        builder.show();
    }

    private void showLatestDownloadFailureReportActions(String reason) {
        org.json.JSONArray failures = readFailedMediaLog();
        org.json.JSONObject entry = failures.optJSONObject(0);
        if (entry == null) {
            entry = new org.json.JSONObject();
            try {
                entry.put("time", System.currentTimeMillis());
                entry.put("phase", "تنزيل الوسائط");
                entry.put("reason", reason == null ? "فشل التنزيل" : reason);
                entry.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            } catch (Exception ignored) { }
        }
        final String report = buildFailedMediaReport(entry, false);
        newReceiverDialogBuilder()
                .setTitle("فشل تنزيل الوسائط")
                .setMessage((reason == null || reason.trim().isEmpty()
                        ? "تعذر إكمال تنزيل الملف." : reason)
                        + "\\n\\nيمكنك نسخ التقرير أو عرضه كرمز QR.")
                .setPositiveButton("نسخ التقرير", (dialog, which) -> copyFailedMediaReport(report))
                .setNeutralButton("عرض QR للتقرير", (dialog, which) -> showDiagnosticReportQr(report))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    /**
     * One diagnostics hub for extraction, downloads/FFmpeg, network/TLS,
     * Receiver state and Web Video Caster discovery. Keep diagnostic entry
     * points consolidated here instead of adding one menu item per subsystem.
     */
    private void showUnifiedDiagnostics() {
        org.json.JSONArray failures = readFailedMediaLog();
        File dlnaLog = new File(getCacheDir(), "dlna-diagnostics.txt");
        String dlnaText = "لا يوجد سجل Web Video Caster حتى الآن.";
        if (dlnaLog.isFile() && dlnaLog.length() > 0L) {
            try (InputStream in = new java.io.FileInputStream(dlnaLog);
                 java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                dlnaText = new String(out.toByteArray(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                dlnaText = "تعذر قراءة سجل Web Video Caster: " + e.getMessage();
            }
        }
        String ip = getCurrentIpAddress();
        if (ip == null || ip.trim().isEmpty()) ip = "غير معروف";
        int port = getSharedPreferences("receiver_settings", MODE_PRIVATE).getInt("receiver_port", 8081);
        SharedPreferences tls = getSharedPreferences("ReceiverTlsDiagnostics", MODE_PRIVATE);
        long lastTlsTime = tls.getLong("last_tls_time", 0L);
        String tlsTime = lastTlsTime > 0L
                ? new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                        .format(new java.util.Date(lastTlsTime)) : "غير متاح";
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean networkConnected = false;
        if (cm != null) for (Network network : cm.getAllNetworks()) {
            android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps != null && !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)
                    && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))) {
                networkConnected = true; break;
            }
        }
        String appVersion = "غير معروف";
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            appVersion = info.versionName + " (" + info.versionCode + ")";
        } catch (Exception ignored) { }
        StringBuilder report = new StringBuilder();
        report.append("AboAdam Receiver - Unified Diagnostics\n")
                .append("Generated: ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                        .format(new java.util.Date())).append("\n")
                .append("App version: ").append(appVersion).append("\n")
                .append("Device: ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL)
                .append(" / Android ").append(android.os.Build.VERSION.RELEASE).append("\n")
                .append("IP: ").append(ip).append("\nPort: ").append(port)
                .append("\nNetwork connected: ").append(networkConnected)
                .append("\n\n=== TLS / Connection ===\n")
                .append(tls.getString("last_tls_result", "لم تُسجل محاولة TLS بعد"))
                .append("\nTLS time: ").append(tlsTime)
                .append("\n\n=== Failed media / download / FFmpeg (").append(failures.length()).append(") ===\n");
        for (int i = 0; i < failures.length(); i++) {
            org.json.JSONObject item = failures.optJSONObject(i);
            if (item != null) report.append("\n--- Entry ").append(i + 1).append(" ---\n")
                    .append(buildFailedMediaReport(item, false)).append("\n");
        }
        report.append("\n=== Media3 / renderer ===\n").append(lastPlayerRendererDiagnostic)
                .append("\nDecoder: ").append(lastDecoderDiagnostic)
                .append("\nHTTP: ").append(lastMediaHttpResponseDiagnostic)
                .append("\nBytes: ").append(lastMediaHttpBytesReceived)
                .append("\nPlayback URL: ").append(redactSensitiveUrl(currentPlaybackUrl))
                .append("\nAudio URL: ").append(currentPlaybackAudioUrl == null || currentPlaybackAudioUrl.isEmpty()
                        ? "لا يوجد" : redactSensitiveUrl(currentPlaybackAudioUrl))
                .append("\nPlayer: ").append(player == null ? "غير مهيأ" :
                        ("state=" + player.getPlaybackState() + ", isPlaying=" + player.isPlaying()
                        + ", positionMs=" + player.getCurrentPosition()))
                .append("\n\n=== Web Video Caster ===\n")
                .append(dlnaText.length() > 12000 ? dlnaText.substring(dlnaText.length() - 12000) : dlnaText);
        SharedPreferences wvcPrefs = getSharedPreferences("WvcConnectionDiagnostics", MODE_PRIVATE);
        org.json.JSONArray wvcEvents;
        try {
            wvcEvents = new org.json.JSONArray(wvcPrefs.getString("events", "[]"));
        } catch (org.json.JSONException ignored) {
            wvcEvents = new org.json.JSONArray();
        }
        String wvcStatus = wvcPrefs.getString("last_status", "");
        long wvcTime = wvcPrefs.getLong("last_time", 0L);
        String wvcDetail = wvcPrefs.getString("last_detail", "");
        java.text.SimpleDateFormat wvcFormat = new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        report.append("\n\n=== Web Video Caster connection status ===\n")
                .append("Last observed status: ")
                .append(wvcStatus.isEmpty() ? "لم تُرصد محاولة اتصال/اكتشاف بعد" : wvcStatus)
                .append("\nLast event time: ")
                .append(wvcTime > 0L ? wvcFormat.format(new java.util.Date(wvcTime)) : "غير متاح")
                .append("\nLast event detail: ")
                .append(wvcDetail.isEmpty() ? "لا توجد تفاصيل بعد" : wvcDetail)
                .append("\nRecent WVC events (max 3):\n");
        for (int i = 0; i < wvcEvents.length(); i++) {
            org.json.JSONObject event = wvcEvents.optJSONObject(i);
            if (event == null) continue;
            report.append("- ").append(wvcFormat.format(new java.util.Date(
                    event.optLong("time")))).append(" | ")
                    .append(event.optString("status", "unknown")).append(" | ")
                    .append(event.optString("event", "")).append(" | ")
                    .append(event.optString("detail", "")).append("\n");
        }
        final String allReport = report.toString();
        // The latest diagnostic QR must contain the live WVC state too, not only
        // the last media failure (which may be hours or days old).
        String latestFullReport = allReport;
        String baseUrl = "https://" + ip + ":" + port;
        String latestQrPayload = baseUrl + "/diagnostics/latest";
        String allReportsQrPayload = baseUrl + "/diagnostics/recent";
        showUnifiedDiagnosticQrCards(latestQrPayload, latestFullReport,
                allReportsQrPayload, allReport);
    }

    private void showFailedMediaLog() {
        org.json.JSONArray entries = readFailedMediaLog();
        if (entries.length() == 0) {
            newReceiverDialogBuilder().setTitle("سجل الروابط الفاشلة")
                    .setMessage("لسه مفيش محاولات فاشلة مسجلة. أي رابط يفشل استخراجه أو تشغيله هيتسجل هنا تلقائيًا.")
                    .setPositiveButton("حسنًا", null).show();
            return;
        }
        String[] labels = new String[entries.length()];
        for (int i = 0; i < entries.length(); i++) {
            org.json.JSONObject item = entries.optJSONObject(i);
            if (item == null) item = new org.json.JSONObject();
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm", Locale.getDefault());
            labels[i] = format.format(new java.util.Date(item.optLong("time"))) + " — "
                    + item.optString("phase", "فشل") + " — "
                    + redactSensitiveUrl(item.optString("requested_url", ""));
        }
        newReceiverDialogBuilder().setTitle("سجل الروابط الفاشلة (" + entries.length() + ")")
                .setItems(labels, (dialog, which) -> showFailedMediaEntry(entries.optJSONObject(which)))
                .setNeutralButton("مسح السجل", (dialog, which) ->
                        newReceiverDialogBuilder().setTitle("مسح سجل الفشل؟")
                                .setMessage("سيتم حذف السجلات المحفوظة على هذا الجهاز.")
                                .setPositiveButton("مسح", (d, w) -> {
                                    getSharedPreferences("receiver_settings", MODE_PRIVATE).edit()
                                            .remove(FAILED_MEDIA_LOG_PREF).apply();
                                    Toast.makeText(this, "تم مسح سجل الفشل", Toast.LENGTH_SHORT).show();
                                }).setNegativeButton("إلغاء", null).show())
                .setNegativeButton("إغلاق", null).show();
    }

    private void showFailedMediaEntry(org.json.JSONObject entry) {
        if (entry == null) return;
        String safeReport = buildFailedMediaReport(entry, false);
        newReceiverDialogBuilder().setTitle("تفاصيل محاولة الفشل")
                .setMessage(safeReport)
                .setPositiveButton("نسخ التقرير", (dialog, which) -> copyFailedMediaReport(safeReport))
                .setNegativeButton("إلغاء", null).show();
    }

    private String buildCompactQrDiagnostic(org.json.JSONObject entry) {
        StringBuilder out = new StringBuilder();
        out.append("AboEzzat Receiver Diagnostic\n")
                .append("Time: ").append(entry.optLong("time")).append("\n")
                .append("Phase: ").append(entry.optString("phase", "unknown")).append("\n")
                .append("Reason: ").append(entry.optString("reason", "not available")).append("\n")
                .append("Version: ").append(entry.optString("version", "unknown")).append("\n");
        String requested = redactSensitiveUrl(entry.optString("requested_url", ""));
        if (requested.length() > 140) requested = requested.substring(0, 140) + "...";
        if (!requested.isEmpty()) out.append("URL: ").append(requested).append("\n");
        String technical = entry.optString("technical_diagnostic", "");
        if (technical.length() > 420) technical = technical.substring(0, 420) + "...";
        if (!technical.isEmpty()) out.append("HTTP/Player: ").append(technical).append("\n");
        String intent = entry.optString("incoming_intent", "");
        if (intent.length() > 100) intent = intent.substring(0, 100) + "...";
        if (!intent.isEmpty()) out.append("Input: ").append(intent).append("\n");
        out.append("Device: ").append(android.os.Build.MANUFACTURER).append(" ")
                .append(android.os.Build.MODEL).append(" / Android ")
                .append(android.os.Build.VERSION.RELEASE);
        return out.toString();
    }
    private java.util.List<String> splitDiagnosticQrPayload(String report, int maxUtf8Bytes) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (report == null) report = "";
        StringBuilder part = new StringBuilder();
        int bytes = 0;
        for (int offset = 0; offset < report.length();) {
            int cp = report.codePointAt(offset);
            String unit = new String(Character.toChars(cp));
            int unitBytes = unit.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + unitBytes > maxUtf8Bytes && part.length() > 0) {
                parts.add(part.toString()); part.setLength(0); bytes = 0;
            }
            part.append(unit); bytes += unitBytes; offset += Character.charCount(cp);
        }
        if (part.length() > 0 || parts.isEmpty()) parts.add(part.toString());
        return parts;
    }

    private Bitmap createDiagnosticQrBitmap(String payload, int size)
            throws com.google.zxing.WriterException {
        java.util.Map<com.google.zxing.EncodeHintType, Object> hints =
                new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
        hints.put(com.google.zxing.EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION,
                com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L);
        hints.put(com.google.zxing.EncodeHintType.MARGIN, 2);
        com.google.zxing.common.BitMatrix matrix = new com.google.zxing.MultiFormatWriter()
                .encode(payload, com.google.zxing.BarcodeFormat.QR_CODE, size, size, hints);
        int[] bounds = matrix.getEnclosingRectangle();
        if (bounds == null) throw new com.google.zxing.WriterException("Empty QR matrix");
        int quiet = Math.max(8, size / 32);
        int usable = size - quiet * 2;
        int sourceWidth = bounds[2];
        int sourceHeight = bounds[3];
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        for (int y = 0; y < usable; y++) {
            int sourceY = bounds[1] + Math.min(sourceHeight - 1,
                    (int) ((long) y * sourceHeight / usable));
            for (int x = 0; x < usable; x++) {
                int sourceX = bounds[0] + Math.min(sourceWidth - 1,
                        (int) ((long) x * sourceWidth / usable));
                if (matrix.get(sourceX, sourceY))
                    bitmap.setPixel(quiet + x, quiet + y, Color.BLACK);
            }
        }
        return bitmap;
    }

    private void showUnifiedDiagnosticQrCards(String latestQrPayload, String latestFullReport,
                                                String allReportsQrPayload, String allReportsFullText) {
        Bitmap latestBitmap = null;
        Bitmap allBitmap = null;
        try {
            latestBitmap = createDiagnosticQrBitmap(latestQrPayload, 320);
            allBitmap = createDiagnosticQrBitmap(allReportsQrPayload, 320);
            final Bitmap rightBitmap = latestBitmap;
            final Bitmap leftBitmap = allBitmap;
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER);
            root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            root.setPadding(dp(8), dp(10), dp(8), dp(8));
            root.setBackgroundColor(Color.rgb(13, 29, 53));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setGravity(Gravity.CENTER_HORIZONTAL);
            left.setPadding(dp(4), dp(4), dp(4), dp(4));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.setGravity(Gravity.CENTER_HORIZONTAL);
            right.setPadding(dp(4), dp(4), dp(4), dp(4));

            TextView leftTitle = new TextView(this);
            leftTitle.setText("كل التقارير (آخر 3)");
            leftTitle.setTextColor(Color.WHITE);
            leftTitle.setTextSize(14);
            leftTitle.setGravity(Gravity.CENTER);
            left.addView(leftTitle, new LinearLayout.LayoutParams(-1, dp(34)));

            TextView rightTitle = new TextView(this);
            rightTitle.setText("آخر فشل / تشخيص");
            rightTitle.setTextColor(Color.WHITE);
            rightTitle.setTextSize(14);
            rightTitle.setGravity(Gravity.CENTER);
            right.addView(rightTitle, new LinearLayout.LayoutParams(-1, dp(34)));

            ImageView leftImage = new ImageView(this);
            leftImage.setImageBitmap(leftBitmap);
            leftImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            left.addView(leftImage, new LinearLayout.LayoutParams(dp(158), dp(158)));

            ImageView rightImage = new ImageView(this);
            rightImage.setImageBitmap(rightBitmap);
            rightImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            right.addView(rightImage, new LinearLayout.LayoutParams(dp(142), dp(142)));

            android.widget.Button copyAll = new android.widget.Button(this);
            copyAll.setText("نسخ");
            copyAll.setOnClickListener(v -> copyFailedMediaReport(allReportsFullText));
            left.addView(copyAll, new LinearLayout.LayoutParams(-1, dp(44)));

            android.widget.Button copyLatest = new android.widget.Button(this);
            copyLatest.setText("نسخ");
            copyLatest.setOnClickListener(v -> copyFailedMediaReport(latestFullReport));
            right.addView(copyLatest, new LinearLayout.LayoutParams(-1, dp(44)));

            root.addView(left, new LinearLayout.LayoutParams(0, -2, 1f));
            View separator = new View(this);
            separator.setBackgroundColor(Color.rgb(90, 110, 135));
            root.addView(separator, new LinearLayout.LayoutParams(dp(1), dp(238)));
            root.addView(right, new LinearLayout.LayoutParams(0, -2, 1f));

            AlertDialog dialog = newReceiverDialogBuilder().setTitle("QR سجل الروابط الفاشلة والتشخيص")
                    .setView(root).create();
            dialog.setOnDismissListener(ignored -> {
                if (!rightBitmap.isRecycled()) rightBitmap.recycle();
                if (!leftBitmap.isRecycled()) leftBitmap.recycle();
            });
            dialog.show();
            dialog.getWindow().setLayout(
                    Math.min(getResources().getDisplayMetrics().widthPixels - dp(20), dp(430)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        } catch (com.google.zxing.WriterException e) {
            if (latestBitmap != null && !latestBitmap.isRecycled()) latestBitmap.recycle();
            if (allBitmap != null && !allBitmap.isRecycled()) allBitmap.recycle();
            Toast.makeText(this,
                    "التقرير المجمع أكبر من سعة QR واحدة؛ استخدم زر نسخ التقارير.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            if (latestBitmap != null && !latestBitmap.isRecycled()) latestBitmap.recycle();
            if (allBitmap != null && !allBitmap.isRecycled()) allBitmap.recycle();
            Log.e(TAG, "Could not render side-by-side diagnostic QR", e);
            Toast.makeText(this, "تعذّر إنشاء رموز QR", Toast.LENGTH_LONG).show();
        }
    }

    private void showDiagnosticReportQr(String report) {
        try {
            Bitmap bitmap = createDiagnosticQrBitmap(report, 300);
            ImageView image = new ImageView(this);
            image.setImageBitmap(bitmap);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setGravity(Gravity.CENTER);
            content.setPadding(dp(12), dp(8), dp(12), dp(8));
            content.addView(image, new LinearLayout.LayoutParams(dp(220), dp(220)));
            android.widget.Button copy = new android.widget.Button(this);
            copy.setText("نسخ التقرير");
            copy.setOnClickListener(v -> copyFailedMediaReport(report));
            content.addView(copy, new LinearLayout.LayoutParams(-1, dp(46)));
            AlertDialog dialog = newReceiverDialogBuilder().setTitle("QR التقرير")
                    .setView(content).setPositiveButton("إغلاق", null).create();
            dialog.setOnDismissListener(ignored -> { if (!bitmap.isRecycled()) bitmap.recycle(); });
            dialog.show();
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(300)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        } catch (Exception e) {
            Log.e(TAG, "Could not render diagnostic QR", e);
            Toast.makeText(this, "تعذّر إنشاء رمز QR؛ انسخ التقرير بدلًا من ذلك.", Toast.LENGTH_LONG).show();
        }
    }

    private void persistExtractionState() {
        boolean videoActive = false;
        try { videoActive = player != null && player.isPlaying(); } catch (Exception ignored) { }
        boolean imageActive = !videoActive && currentImageUrl != null && !currentImageUrl.trim().isEmpty()
                && imageView != null && imageView.getVisibility() == View.VISIBLE
                && imageView.getDrawable() != null;
        getSharedPreferences("AboEzzatReceiverState", MODE_PRIVATE).edit()
                .putBoolean("extracting", extractionInProgress)
                .putInt("attempt", extractionAttemptCount)
                .putString("status", extractionStatus)
                .putBoolean("media_active", videoActive || imageActive)
                .putString("media_type", videoActive ? (currentPlaybackHasVideo ? "video" : "audio") : imageActive ? "image" : "none")
                .putLong("media_state_updated_at", System.currentTimeMillis())
                .apply();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // App cache is disposable by contract. Remove leftovers from older sessions
        // before creating WebView/player components; keep exported diagnostic reports.
        cleanupTemporaryStorage();

        Window window = getWindow();
        window.setStatusBarColor(Color.rgb(3, 12, 32));
        window.setNavigationBarColor(Color.rgb(3, 12, 32));
        window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

        playbackPrefs = getSharedPreferences("AboEzzatReceiverPlayback", MODE_PRIVATE);
        loadPlaybackHistory();
        buildScreen();
        startReceiverService();
        handleExternalIntent(getIntent());
        String initialAction = getIntent() == null ? null : getIntent().getAction();
        if (initialAction == null || android.content.Intent.ACTION_MAIN.equals(initialAction)) {
            new Handler(Looper.getMainLooper()).postDelayed(this::showDeviceModeSetupIfNeeded, 350L);
        }
        playbackProgressHandler.postDelayed(playbackProgressRunnable, 3000L);

        // Check for a newer Receiver release automatically when launched from its icon.
        // Do not interrupt media arriving through Android's share/view intents.
        String launchAction = getIntent() == null ? null : getIntent().getAction();
        if (launchAction == null || android.content.Intent.ACTION_MAIN.equals(launchAction)) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    new AppUpdater(this).checkForUpdate(false);
                }
            }, 700L);
        }
    }

    /**
     * Removes disposable app cache at a safe session boundary.
     * Persistent preferences, browser cookies/site storage, playback history,
     * received files and saved tabs are deliberately outside this cleanup.
     */
    private void cleanupTemporaryStorage() {
        // Clear the complete disposable cache, not just two known subfolders.
        // Preserve any staged share file that may belong to an in-flight transfer.
        try {
            clearCacheContentsPreservingActiveTransfers(getCacheDir());
        } catch (Exception error) {
            Log.w(TAG, "Temporary cache cleanup failed", error);
        }

        // External cache is also disposable; received media and user files are
        // stored elsewhere and are never touched here.
        try {
            java.io.File externalCache = getExternalCacheDir();
            if (externalCache != null && !externalCache.equals(getCacheDir())) {
                deleteTemporaryTree(externalCache);
                if (!externalCache.exists()) externalCache.mkdirs();
            }
        } catch (Exception error) {
            Log.w(TAG, "External temporary cache cleanup failed", error);
        }

        // Remove thumbnail data left by older builds in persistent filesDir.
        try {
            deleteTemporaryTree(new java.io.File(getFilesDir(), "playback_history_thumbnails"));
        } catch (Exception error) {
            Log.w(TAG, "Legacy thumbnail cleanup failed", error);
        }
    }

    private void clearCacheContentsPreservingActiveTransfers(java.io.File directory) {
        if (directory == null || !directory.isDirectory()) return;
        java.io.File[] children = directory.listFiles();
        if (children == null) return;
        for (java.io.File child : children) {
            String name = child.getName();
            // Staged uploads are created in cacheDir and must survive a manual
            // cleanup while the transfer is still running.
            if (child.isFile() && name.startsWith("aboezzat-share-")
                    && name.endsWith(".tmp")) {
                continue;
            }
            if (child.isDirectory()) {
                clearCacheContentsPreservingActiveTransfers(child);
                java.io.File[] remaining = child.listFiles();
                if (remaining == null || remaining.length == 0) {
                    if (!child.delete() && child.exists()) {
                        Log.w(TAG, "Could not remove cache directory: " + child.getName());
                    }
                }
            } else if (!child.delete() && child.exists()) {
                Log.w(TAG, "Could not remove cache file: " + child.getName());
            }
        }
    }

    private void trimTemporaryDirectory(java.io.File directory, long maxBytes) {
        if (directory == null || !directory.isDirectory()) return;
        java.io.File[] files = directory.listFiles();
        if (files == null) return;
        java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        long total = 0L;
        for (java.io.File file : files) if (file.isFile()) total += Math.max(0L, file.length());
        for (java.io.File file : files) {
            if (total <= maxBytes) break;
            if (file.isFile()) {
                long fileBytes = Math.max(0L, file.length());
                if (file.delete()) total -= fileBytes;
            }
        }
    }

    private void deleteTemporaryTree(java.io.File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            java.io.File[] children = file.listFiles();
            if (children != null) {
                for (java.io.File child : children) deleteTemporaryTree(child);
            }
        }
        if (!file.delete() && file.exists()) {
            Log.w(TAG, "Could not delete temporary item: " + file.getName());
        }
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleExternalIntent(intent);
    }


    // User-controlled opt-in: Fire OS/Android may block a background Activity launch.
    // SYSTEM_ALERT_WINDOW is an Android BAL exemption on many versions; OEM behavior can vary.
    private void configureAutoForegroundPlayback() {
        if (android.os.Build.VERSION.SDK_INT < 23) {
            Toast.makeText(this, "الإذن غير مطلوب على هذا الإصدار", Toast.LENGTH_LONG).show();
            return;
        }

        if (android.provider.Settings.canDrawOverlays(this)) {
            newReceiverDialogBuilder()
                    .setTitle("التشغيل التلقائي")
                    .setMessage("الإذن مفعّل. سيحاول Receiver فتح الفيديو تلقائيًا عند وصول رابط وهو في الخلفية. قد يظل Fire OS يمنع ذلك في بعض الحالات.")
                    .setPositiveButton("حسنًا", null)
                    .show();
            return;
        }

        newReceiverDialogBuilder()
                .setTitle("السماح بالتشغيل التلقائي")
                .setMessage("Fire OS قد يمنع Receiver من فتح الفيديو فوق التطبيق الحالي. افتح إعدادات النظام واسمح لـ AboEzzat Receiver بخيار «الظهور فوق التطبيقات الأخرى». هذا إذن اختياري، ولا يضمنه كل إصدار من Fire OS.")
                .setPositiveButton("فتح إعدادات الإذن", (dialog, which) -> {
                    try {
                        android.content.Intent intent = new android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    } catch (Exception e) {
                        try {
                            android.content.Intent fallback = new android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:" + getPackageName()));
                            startActivity(fallback);
                        } catch (Exception ignored) {
                            Toast.makeText(this, "افتح إعدادات التطبيق يدويًا من إعدادات Fire TV", Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("لاحقًا", null)
                .show();
    }

    private void showReceiverSettings() {
        final String[] options = {
                "🔄  البحث عن التحديثات",
                "📶  إدارة الإنترنت وتوفير البيانات",
                "🕘  سجل المشاهدة",
                "ℹ  معلومات الإصدار",
                "🚀  فتح الفيديو تلقائيًا: " + ((android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)) ? "مسموح" : "يحتاج إذن"),
                "🔐  إظهار كود الربط مع كاست",
                "📱  وضع العرض: " + (isTelevisionDevice() ? "التلفزيون" : "الهاتف"),
                "📂  مركز مشاركة الملفات",
                "💾  إدارة التخزين وتنظيف الملفات المؤقتة",
                "🛠  خيارات التطوير"
        };
        final Runnable[] actions = new Runnable[] {
                () -> checkReceiverUpdate(),
                () -> showDataUsageSettings(),
                () -> showPlaybackHistory(),
                () -> {
                    try {
                        android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                        String version = info.versionName == null ? "غير معروف" : info.versionName;
                        long code = android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
                        newReceiverDialogBuilder().setTitle("معلومات الريسيفر")
                                .setMessage("AboEzzat Receiver\nالإصدار: " + version + "\nرقم البناء: " + code)
                                .setPositiveButton("حسنًا", null).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "تعذّر قراءة معلومات الإصدار", Toast.LENGTH_SHORT).show();
                    }
                },
                () -> configureAutoForegroundPlayback(),
                () -> showSharePairingCode(),
                () -> showDeviceModePicker(false),
                () -> showInternalShareHub(),
                () -> showStorageManagementDialog(),
                () -> showReceiverDeveloperOptions()
        };
        showReceiverSettingsMenu("⚙ إعدادات الريسيفر", options, actions);
    }

    private void showReceiverDeveloperOptions() {
        final String[] options = {
                "🌐  إعدادات استخراج الفيديو",
                "🔌  إعدادات الاستقبال والبورت",
                "♻  إعادة تشغيل خدمة الاستقبال",
                "🧾  سجل الروابط الفاشلة والتشخيص",
                "🎨  محرر شاشة الترحيب",
                "🧩  محرر واجهة Gemini (HUD)"
        };
        final Runnable[] actions = new Runnable[] {
                () -> showExtractorSettings(),
                () -> showReceiverPortSettings(),
                () -> {
                    stopService(new android.content.Intent(this, ReceiverServerService.class));
                    new Handler(Looper.getMainLooper()).postDelayed(this::startReceiverService, 500L);
                    Toast.makeText(this, "جارٍ إعادة تشغيل خدمة الاستقبال…", Toast.LENGTH_LONG).show();
                },
                () -> showUnifiedDiagnostics(),
                () -> startActivity(new android.content.Intent(this, WelcomeDesignerActivity.class)),
                () -> startActivity(new android.content.Intent(this, OverlayHudEditorActivity.class))
        };
        showReceiverSettingsMenu("🛠 خيارات التطوير", options, actions);
    }

    private void showReceiverSettingsMenu(String title, String[] options, Runnable[] actions) {
        final int navy = Color.rgb(13, 29, 53);
        final int card = Color.rgb(25, 49, 79);
        final int cyan = Color.rgb(242, 190, 76);
        final int white = Color.rgb(248, 252, 255);
        final int pad = dp(16);

        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(pad, dp(8), pad, dp(4));
        content.setBackgroundColor(navy);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(false);
        android.widget.LinearLayout list = new android.widget.LinearLayout(this);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);

        for (int i = 0; i < options.length; i++) {
            final int index = i;
            android.widget.TextView item = new android.widget.TextView(this);
            item.setText(options[i]);
            item.setTextColor(white);
            item.setTextSize(18);
            item.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.RIGHT);
            item.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
            item.setPadding(dp(18), dp(14), dp(18), dp(14));
            item.setMinHeight(dp(62));
            item.setFocusable(true);
            item.setClickable(true);
            item.setBackground(makeReceiverSettingsItemBackground(card, cyan));
            item.setOnClickListener(v -> {
                android.app.Dialog parent = (android.app.Dialog) v.getTag();
                if (parent != null) parent.dismiss();
                actions[index].run();
            });
            android.widget.LinearLayout.LayoutParams rowParams =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(7);
            list.addView(item, rowParams);

            android.view.View divider = new android.view.View(this);
            divider.setBackgroundColor(Color.rgb(54, 78, 105));
            android.widget.LinearLayout.LayoutParams dividerParams =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            dividerParams.leftMargin = dp(8);
            dividerParams.rightMargin = dp(8);
            list.addView(divider, dividerParams);
        }
        scroll.addView(list);
        content.addView(scroll, new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(getResources().getDisplayMetrics().heightPixels * 3 / 4, dp(570))));

        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle(title)
                .setView(content)
                .setNegativeButton("إغلاق", null)
                .create();
        for (int i = 0; i < list.getChildCount(); i++) {
            android.view.View child = list.getChildAt(i);
            if (child instanceof android.widget.TextView) child.setTag(dialog);
        }
        dialog.setOnShowListener(d -> {
            android.widget.Button close = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (close != null) {
                close.setTextColor(white);
                close.setTextSize(16);
                close.setBackground(makeReceiverSettingsItemBackground(card, cyan));
                close.setPadding(dp(24), dp(8), dp(24), dp(8));
            }
            if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
        });
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(navy));
    }


    private long getDirectorySizeBytes(java.io.File directory) {
        if (directory == null || !directory.exists()) return 0L;
        if (directory.isFile()) return Math.max(0L, directory.length());
        long total = 0L;
        java.io.File[] children = directory.listFiles();
        if (children != null) {
            for (java.io.File child : children) total += getDirectorySizeBytes(child);
        }
        return total;
    }

    private String formatStorageSize(long bytes) {
        if (bytes < 1024L) return bytes + " بايت";
        double value = bytes;
        String[] units = {"KB", "MB", "GB", "TB"};
        int unit = -1;
        do {
            value /= 1024.0;
            unit++;
        } while (value >= 1024.0 && unit < units.length - 1);
        return String.format(java.util.Locale.US, "%.1f %s", value, units[unit]);
    }

    private void showStorageManagementDialog() {
        java.io.File cacheRoot = getCacheDir();
        java.io.File externalCache = getExternalCacheDir();
        long temporaryBytes = getDirectorySizeBytes(cacheRoot)
                + (externalCache != null && !externalCache.equals(cacheRoot)
                ? getDirectorySizeBytes(externalCache) : 0L);
        long storedBytes = getDirectorySizeBytes(getFilesDir());

        android.widget.LinearLayout panel = new android.widget.LinearLayout(this);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(14), dp(20), dp(8));
        panel.setBackgroundColor(Color.rgb(13, 29, 53));

        android.widget.TextView temporary = new android.widget.TextView(this);
        temporary.setText("البيانات المؤقتة\n" + formatStorageSize(temporaryBytes)
                + "\n\nتشمل ذاكرة التطبيق المؤقتة والملفات القابلة لإعادة الإنشاء.");
        temporary.setTextColor(Color.rgb(91, 218, 238));
        temporary.setTextSize(17);
        temporary.setGravity(android.view.Gravity.RIGHT);
        temporary.setPadding(0, dp(8), 0, dp(18));
        panel.addView(temporary);

        android.widget.TextView stored = new android.widget.TextView(this);
        stored.setText("البيانات المحفوظة داخل التطبيق\n" + formatStorageSize(storedBytes)
                + "\n\nلا يشمل هذا الرقم ملفات الوسائط المحفوظة في مجلدات التنزيلات أو التخزين المشترك.");
        stored.setTextColor(Color.rgb(248, 252, 255));
        stored.setTextSize(16);
        stored.setGravity(android.view.Gravity.RIGHT);
        stored.setPadding(0, dp(8), 0, dp(18));
        panel.addView(stored);

        android.widget.TextView safety = new android.widget.TextView(this);
        safety.setText("التنظيف يحذف الصور المصغّرة والترجمات المؤقتة والملفات المرحّلة القديمة فقط. لن يحذف الإعدادات أو سجل المشاهدة أو الملفات المستلمة أو بيانات تسجيل دخول المتصفح، ولن يلمس ملفات الإرسال النشطة.");
        safety.setTextColor(Color.rgb(151, 183, 207));
        safety.setTextSize(13);
        safety.setGravity(android.view.Gravity.RIGHT);
        panel.addView(safety);

        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("💾 إدارة مساحة التخزين")
                .setView(panel)
                .setNegativeButton("إغلاق", null)
                .setPositiveButton("تنظيف الملفات المؤقتة", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            android.widget.Button clean = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (clean != null) {
                clean.setTextColor(Color.rgb(13, 29, 53));
                clean.setBackground(makeReceiverSettingsItemBackground(
                        Color.rgb(91, 218, 238), Color.rgb(242, 190, 76)));
                clean.setOnClickListener(v -> {
                    long before = getDirectorySizeBytes(getCacheDir());
                    java.io.File ext = getExternalCacheDir();
                    if (ext != null && !ext.equals(getCacheDir())) before += getDirectorySizeBytes(ext);
                    cleanupTemporaryStorage();
                    if (fallbackWebView != null) {
                        try { fallbackWebView.clearCache(true); }
                        catch (Exception error) { Log.w(TAG, "Web cache cleanup failed", error); }
                    }
                    long after = getDirectorySizeBytes(getCacheDir());
                    if (ext != null && !ext.equals(getCacheDir())) after += getDirectorySizeBytes(ext);
                    long reclaimed = Math.max(0L, before - after);
                    temporary.setText("البيانات المؤقتة بعد التنظيف\n" + formatStorageSize(after)
                            + "\n\nالمساحة التي تم توفيرها: " + formatStorageSize(reclaimed));
                    Toast.makeText(MainActivity.this,
                            "تم تنظيف الملفات المؤقتة — تم توفير " + formatStorageSize(reclaimed),
                            Toast.LENGTH_LONG).show();
                    clean.setEnabled(false);
                    clean.setText("تم التنظيف");
                });
            }
            android.widget.Button close = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (close != null) close.setTextColor(Color.WHITE);
        });
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(Color.rgb(13, 29, 53)));
    }

    private void showPairedCastDevicesForShare() {
        if (pendingCastShareUri == null) {
            openInternalShareFilePicker();
            return;
        }
        final Uri selectedUri = pendingCastShareUri;
        SharedPreferences pairing = getSharedPreferences("AboEzzatPairing", MODE_PRIVATE);
        try {
            JSONObject devices = new JSONObject(pairing.getString("receiver_client_devices_json", "{}"));
            java.util.ArrayList<String> ids = new java.util.ArrayList<>();
            java.util.ArrayList<JSONObject> records = new java.util.ArrayList<>();
            java.util.Iterator<String> iterator = devices.keys();
            while (iterator.hasNext()) {
                String id = iterator.next();
                JSONObject device = devices.optJSONObject(id);
                if (device == null) continue;
                String ip = device.optString("ip", "");
                String pin = device.optString("fingerprint", "");
                if (ip.isEmpty() || pin.isEmpty()) continue;
                ids.add(id);
                records.add(device);
            }
            if (ids.isEmpty()) {
                pendingCastShareUri = null;
                newReceiverDialogBuilder().setTitle("إرسال ملف إلى Cast")
                        .setMessage("لا توجد أجهزة Cast مربوطة. اربط جهازًا أولًا باستخدام QR.")
                        .setPositiveButton("حسنًا", null).show();
                return;
            }

            Toast.makeText(this, "جارٍ البحث عن أجهزة Cast المتصلة حاليًا…", Toast.LENGTH_SHORT).show();
            AsyncTask.execute(() -> {
                java.util.ArrayList<Integer> online = new java.util.ArrayList<>();
                for (int i = 0; i < records.size(); i++) {
                    JSONObject device = records.get(i);
                    String ip = device.optString("ip", "");
                    String pin = device.optString("fingerprint", "");
                    try {
                        OkHttpClient probeClient = createPinnedCastShareClient(ip, pin);
                        okhttp3.Request probe = new okhttp3.Request.Builder()
                                .url("https://" + ip + ":8088/").get().build();
                        try (okhttp3.Response response = probeClient.newCall(probe).execute()) {
                            // Any HTTP response from the pinned Cast endpoint proves the device is reachable.
                            online.add(i);
                        }
                    } catch (Exception ignored) { }
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (pendingCastShareUri == null || !pendingCastShareUri.equals(selectedUri)) return;
                    if (online.isEmpty()) {
                        pendingCastShareUri = null;
                        newReceiverDialogBuilder().setTitle("الأجهزة المتصلة")
                                .setMessage("لم يتم العثور على جهاز AboEzzat Cast متصل الآن. تأكد أنه مفتوح وعلى نفس الشبكة، ثم أعد المحاولة.")
                                .setPositiveButton("حسنًا", null).show();
                        return;
                    }
                    java.util.ArrayList<String> onlineIds = new java.util.ArrayList<>();
                    java.util.ArrayList<JSONObject> onlineRecords = new java.util.ArrayList<>();
                    String[] labels = new String[online.size()];
                    for (int j = 0; j < online.size(); j++) {
                        int index = online.get(j);
                        JSONObject device = records.get(index);
                        onlineIds.add(ids.get(index));
                        onlineRecords.add(device);
                        labels[j] = "● متصل الآن — AboEzzat Cast — " + device.optString("ip", "");
                    }
                    newReceiverDialogBuilder().setTitle("الأجهزة المتصلة الآن")
                            .setItems(labels, (dialog, which) -> {
                                JSONObject device = onlineRecords.get(which);
                                pendingCastShareClientId = onlineIds.get(which);
                                pendingCastShareIp = device.optString("ip", "");
                                pendingCastShareFingerprint = device.optString("fingerprint", "");
                                newReceiverDialogBuilder().setTitle("إرسال إلى AboEzzat Cast")
                                        .setItems(new String[]{"إرسال الملف المحدد", "تصدير تقرير التشخيص الداخلي"},
                                                (choiceDialog, action) -> {
                                                    if (action == 0) {
                                                        Uri uri = pendingCastShareUri;
                                                        pendingCastShareUri = null;
                                                        uploadInternalShareFileToCast(uri);
                                                    } else {
                                                        pendingCastShareUri = null;
                                                        exportReceiverDiagnosticsToCast();
                                                    }
                                                }).setNegativeButton("إلغاء", null).show();
                            }).setNegativeButton("إلغاء", (d, w) -> pendingCastShareUri = null).show();
                });
            });
        } catch (Exception error) {
            pendingCastShareUri = null;
            Toast.makeText(this, "تعذر قراءة أجهزة Cast المربوطة.", Toast.LENGTH_LONG).show();
        }
    }

    private void openInternalShareFilePicker() {
        int navy = Color.rgb(9, 20, 39);
        int muted = Color.rgb(177, 198, 222);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(12), dp(18), dp(12));

        TextView intro = makeText("اختار ملف من جهازك أو ابعت ملف استلمته قبل كده إلى AboEzzat Cast.", 14,
                muted, false);
        intro.setPadding(dp(2), 0, dp(2), dp(12));
        content.addView(intro);

        TextView browse = createShareHubTile("تصفح ملفات الجهاز",
                "صور • فيديو • صوت • مستندات • أي نوع ملف",
                new int[]{Color.rgb(30, 107, 153), Color.rgb(25, 65, 111)}, Color.rgb(90, 220, 238));
        LinearLayout.LayoutParams browseParams = new LinearLayout.LayoutParams(-1, dp(104));
        browseParams.bottomMargin = dp(14);
        content.addView(browse, browseParams);
        browse.setOnClickListener(v -> launchInternalShareDocumentPicker("*/*"));

        TextView recentTitle = makeText("الملفات المستلمة مؤخرًا", 16, Color.WHITE, true);
        recentTitle.setPadding(dp(2), 0, dp(2), dp(8));
        content.addView(recentTitle);

        java.io.File directory = new java.io.File(getFilesDir(), "internal_share/incoming");
        java.io.File[] recent = directory.listFiles(file -> file.isFile()
                && !file.getName().endsWith(".part") && !file.getName().endsWith(".tmp"));
        if (recent != null) java.util.Arrays.sort(recent, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        if (recent == null || recent.length == 0) {
            TextView empty = makeText("لسه مفيش ملفات مستلمة. استخدم تصفح ملفات الجهاز لاختيار ملف.", 12,
                    muted, false);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            content.addView(empty);
        } else {
            int count = Math.min(5, recent.length);
            for (int i = 0; i < count; i++) {
                java.io.File file = recent[i];
                String mime = getInternalShareMimeType(file);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setColor(Color.rgb(25, 39, 62));
                bg.setCornerRadius(dp(13));
                bg.setStroke(dp(1), Color.rgb(58, 82, 117));
                row.setBackground(bg);
                ImageView thumb = new ImageView(this);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Bitmap bitmap = createInternalShareThumbnail(file, mime);
                if (bitmap != null) thumb.setImageBitmap(bitmap);
                else thumb.setImageResource(android.R.drawable.ic_menu_agenda);
                LinearLayout.LayoutParams thumbParams = new LinearLayout.LayoutParams(dp(48), dp(48));
                thumbParams.setMargins(0, 0, dp(10), 0);
                row.addView(thumb, thumbParams);
                LinearLayout labels = new LinearLayout(this);
                labels.setOrientation(LinearLayout.VERTICAL);
                TextView fileName = makeText(getInternalShareDisplayName(file), 13, Color.WHITE, true);
                fileName.setMaxLines(1);
                fileName.setEllipsize(android.text.TextUtils.TruncateAt.END);
                labels.addView(fileName);
                TextView fileMeta = makeText(android.text.format.Formatter.formatFileSize(this, file.length()),
                        11, muted, false);
                labels.addView(fileMeta);
                row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView sendAction = makeText("إرسال", 12, Color.rgb(103, 224, 235), true);
                row.addView(sendAction);
                row.setFocusable(true);
                row.setClickable(true);
                row.setOnClickListener(v -> {
                    pendingCastShareUri = null;
                    try {
                        pendingCastShareUri = getInternalShareUri(file);
                        showPairedCastDevicesForShare();
                    } catch (Exception error) {
                        Toast.makeText(this, "تعذر تجهيز الملف للإرسال.", Toast.LENGTH_LONG).show();
                    }
                });
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                rowParams.bottomMargin = dp(7);
                content.addView(row, rowParams);
            }
        }

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content, new android.widget.ScrollView.LayoutParams(-1, -2));
        AlertDialog dialog = newReceiverDialogBuilder().setTitle("إرسال الملفات")
                .setView(scroll).setNegativeButton("إغلاق", null).create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(navy));
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(28), dp(620)),
                    Math.min(getResources().getDisplayMetrics().heightPixels - dp(70), dp(720)));
        }
    }

    private void launchInternalShareDocumentPicker(String mimeType) {
        try {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType(mimeType == null || mimeType.isEmpty() ? "*/*" : mimeType);
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(picker, REQUEST_INTERNAL_SHARE_TO_CAST);
        } catch (Exception error) {
            Toast.makeText(this, "تعذر فتح ملفات الجهاز.", Toast.LENGTH_LONG).show();
        }
    }

    private void exportReceiverDiagnosticsToCast() {
        try {
            JSONObject report = new JSONObject();
            report.put("title", "AboEzzat Receiver - Internal Diagnostics");
            report.put("generatedAt", System.currentTimeMillis());
            report.put("device", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
            report.put("android", android.os.Build.VERSION.RELEASE);
            try {
                android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                report.put("appVersion", info.versionName == null ? "unknown" : info.versionName);
                report.put("versionCode", android.os.Build.VERSION.SDK_INT >= 28
                        ? info.getLongVersionCode() : info.versionCode);
            } catch (Exception ignored) { }

            JSONArray safeFailures = new JSONArray();
            JSONArray failures = readFailedMediaLog();
            for (int i = 0; i < failures.length(); i++) {
                JSONObject original = failures.optJSONObject(i);
                if (original == null) continue;
                JSONObject safe = new JSONObject(original.toString());
                safe.put("requested_url", redactSensitiveUrl(original.optString("requested_url", "")));
                safe.put("resolved_url", redactSensitiveUrl(original.optString("resolved_url", "")));
                safeFailures.put(safe);
            }
            report.put("failedMediaEntries", safeFailures);

            SharedPreferences tls = getSharedPreferences("ReceiverTlsDiagnostics", MODE_PRIVATE);
            JSONObject tlsInfo = new JSONObject();
            tlsInfo.put("lastResult", tls.getString("last_tls_result", "not recorded"));
            tlsInfo.put("lastTime", tls.getLong("last_tls_time", 0L));
            report.put("tls", tlsInfo);

            SharedPreferences state = getSharedPreferences("AboEzzatReceiverState", MODE_PRIVATE);
            JSONObject stateInfo = new JSONObject();
            stateInfo.put("extracting", state.getBoolean("extracting", false));
            stateInfo.put("attempt", state.getInt("attempt", 0));
            stateInfo.put("status", state.getString("status", "idle"));
            stateInfo.put("mediaActive", state.getBoolean("media_active", false));
            stateInfo.put("mediaType", state.getString("media_type", "none"));
            stateInfo.put("mediaStateUpdatedAt", state.getLong("media_state_updated_at", 0L));
            report.put("receiverState", stateInfo);

            File diagnostic = new File(getCacheDir(),
                    "AboEzzat-Receiver-Diagnostics-" + System.currentTimeMillis() + ".json");
            try (FileOutputStream out = new FileOutputStream(diagnostic)) {
                out.write(report.toString(2).getBytes(StandardCharsets.UTF_8));
                out.flush();
                out.getFD().sync();
            }
            Uri uri = androidx.core.content.FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", diagnostic);
            uploadInternalShareFileToCast(uri);
        } catch (Exception error) {
            Log.e(TAG, "Could not export Receiver diagnostics to Cast", error);
            Toast.makeText(this, "تعذر تجهيز تقرير التشخيص: " + error.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private OkHttpClient createPinnedCastShareClient(String host, String fingerprint) throws Exception {
        if (host == null || host.trim().isEmpty() || fingerprint == null
                || !fingerprint.matches("[A-Za-z0-9_-]{43}"))
            throw new IllegalArgumentException("Invalid Cast TLS pin");
        final byte[] expectedPin = android.util.Base64.decode(fingerprint,
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        if (expectedPin.length != 32) throw new IllegalArgumentException("Invalid Cast fingerprint");
        X509TrustManager trust = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                throw new CertificateException("Client certificates are not accepted");
            }
            @Override public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                if (chain == null || chain.length == 0) throw new CertificateException("Missing Cast certificate");
                chain[0].checkValidity();
                try {
                    byte[] actual = java.security.MessageDigest.getInstance("SHA-256")
                            .digest(chain[0].getEncoded());
                    if (!java.security.MessageDigest.isEqual(actual, expectedPin))
                        throw new CertificateException("Cast TLS fingerprint mismatch");
                } catch (CertificateException error) {
                    throw error;
                } catch (Exception error) {
                    throw new CertificateException("Cannot verify Cast certificate", error);
                }
            }
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new javax.net.ssl.TrustManager[]{trust}, new java.security.SecureRandom());
        HostnameVerifier verifier = (hostname, session) -> {
            if (hostname == null || !host.equalsIgnoreCase(hostname)) return false;
            try {
                java.security.cert.Certificate[] chain = session.getPeerCertificates();
                if (chain.length == 0 || !(chain[0] instanceof X509Certificate)) return false;
                byte[] actual = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(chain[0].getEncoded());
                return java.security.MessageDigest.isEqual(actual, expectedPin);
            } catch (Exception error) { return false; }
        };
        return new OkHttpClient.Builder().sslSocketFactory(context.getSocketFactory(), trust)
                .hostnameVerifier(verifier)
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
                .followRedirects(false).followSslRedirects(false).build();
    }

    private okhttp3.Request buildSignedCastShareRequest(OkHttpClient client, String url,
                                                         byte[] bodyBytes, String clientId,
                                                         String secret) throws Exception {
        long timestamp = System.currentTimeMillis();
        String nonce = java.util.UUID.randomUUID().toString();
        String bodyHash = android.util.Base64.encodeToString(
                java.security.MessageDigest.getInstance("SHA-256").digest(bodyBytes),
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        String path = android.net.Uri.parse(url).getEncodedPath();
        String canonical = "POST\n" + path + "\n" + bodyHash + "\n" + timestamp
                + "\n" + nonce + "\n" + clientId;
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = android.util.Base64.encodeToString(
                mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)),
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        okhttp3.RequestBody requestBody = okhttp3.RequestBody.create(
                okhttp3.MediaType.parse("application/json; charset=utf-8"), bodyBytes);
        return new okhttp3.Request.Builder().url(url).post(requestBody)
                .header("X-AboEzzat-Time", String.valueOf(timestamp))
                .header("X-AboEzzat-Nonce", nonce)
                .header("X-AboEzzat-Signature", signature)
                .header("X-AboEzzat-Client", clientId).build();
    }

    private void uploadInternalShareFileToCast(Uri uri) {
        final String clientId = pendingCastShareClientId;
        final String host = pendingCastShareIp;
        final String fingerprint = pendingCastShareFingerprint;
        pendingCastShareClientId = "";
        pendingCastShareIp = "";
        pendingCastShareFingerprint = "";
        if (uri == null || clientId.isEmpty() || host.isEmpty() || fingerprint.isEmpty()) return;
        AsyncTask.execute(() -> {
            File staged = null;
            try {
                String secret = ReceiverServerService.getPairedClientSecret(this, clientId);
                if (secret == null || secret.length() < 40) throw new IOException("مفتاح الربط غير متاح");
                String name = "shared_file";
                long size = -1L;
                android.database.Cursor cursor = null;
                try {
                    cursor = getContentResolver().query(uri,
                            new String[]{android.provider.OpenableColumns.DISPLAY_NAME,
                                    android.provider.OpenableColumns.SIZE}, null, null, null);
                    if (cursor != null && cursor.moveToFirst()) {
                        int n = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        int z = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE);
                        if (n >= 0) name = cursor.getString(n);
                        if (z >= 0 && !cursor.isNull(z)) size = cursor.getLong(z);
                    }
                } finally { if (cursor != null) cursor.close(); }
                if (name == null || name.trim().isEmpty()) name = "shared_file";
                name = name.replace("/", "_").replace("\\", "_").trim();
                if (size < 0L) {
                    staged = File.createTempFile("aboezzat-share-", ".tmp", getCacheDir());
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         FileOutputStream out = new FileOutputStream(staged)) {
                        if (in == null) throw new IOException("Cannot read selected file");
                        byte[] buffer = new byte[64 * 1024]; int n;
                        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                        out.getFD().sync();
                    }
                    size = staged.length();
                }
                if (size < 1L || size > 8L * 1024L * 1024L * 1024L)
                    throw new IOException("File size is outside supported range");
                java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
                try (InputStream in = staged != null ? new java.io.FileInputStream(staged)
                        : getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("Cannot open selected file");
                    byte[] buffer = new byte[64 * 1024]; int n; long counted = 0L;
                    while ((n = in.read(buffer)) != -1) { digest.update(buffer, 0, n); counted += n; }
                    if (counted != size) throw new IOException("File changed during transfer");
                }
                StringBuilder hash = new StringBuilder(64);
                for (byte b : digest.digest()) hash.append(String.format(Locale.ROOT, "%02x", b & 255));
                final int chunkSize = 32 * 1024;
                int total = (int)((size + chunkSize - 1L) / chunkSize);
                String transfer = java.util.UUID.randomUUID().toString();
                OkHttpClient client = createPinnedCastShareClient(host, fingerprint);
                try (InputStream in = staged != null ? new java.io.FileInputStream(staged)
                        : getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("Cannot reopen file");
                    byte[] buffer = new byte[chunkSize]; long sent = 0L;
                    for (int index = 0; index < total; index++) {
                        int wanted = (int)Math.min(chunkSize, size - sent), offset = 0;
                        while (offset < wanted) {
                            int n = in.read(buffer, offset, wanted - offset);
                            if (n < 0) throw new IOException("Unexpected end of file");
                            offset += n;
                        }
                        byte[] chunk = java.util.Arrays.copyOf(buffer, wanted);
                        JSONObject payload = new JSONObject().put("transfer", transfer)
                                .put("name", name).put("index", index).put("total", total)
                                .put("size", size).put("sha256", hash.toString())
                                .put("data", android.util.Base64.encodeToString(chunk,
                                        android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP
                                                | android.util.Base64.NO_PADDING));
                        byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
                        okhttp3.Request request = buildSignedCastShareRequest(client,
                                "https://" + host + ":8088/share/chunk", body, clientId, secret);
                        try (okhttp3.Response response = client.newCall(request).execute()) {
                            if (!response.isSuccessful()) throw new IOException("Cast rejected chunk " + index
                                    + " (HTTP " + response.code() + ")");
                        }
                        sent += wanted;
                        final int percent = (int)(sent * 100L / size);
                        if (index == 0 || percent == 100 || index % 20 == 0)
                            runOnUiThread(() -> Toast.makeText(this,
                                    "إرسال الملف إلى Cast: " + percent + "%", Toast.LENGTH_SHORT).show());
                    }
                }
                byte[] finishBody = new JSONObject().put("transfer", transfer)
                        .toString().getBytes(StandardCharsets.UTF_8);
                okhttp3.Request finish = buildSignedCastShareRequest(client,
                        "https://" + host + ":8088/share/finish", finishBody, clientId, secret);
                try (okhttp3.Response response = client.newCall(finish).execute()) {
                    String responseText = response.body() == null ? "" : response.body().string();
                    if (!response.isSuccessful()) throw new IOException("Cast finalize failed: " + responseText);
                }
                runOnUiThread(() -> Toast.makeText(this,
                        "تم إرسال الملف إلى AboEzzat Cast والتحقق من سلامته.", Toast.LENGTH_LONG).show());
            } catch (Exception error) {
                Log.e(TAG, "Reverse internal share transfer failed", error);
                String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                runOnUiThread(() -> Toast.makeText(this, "فشل الإرسال إلى Cast: " + message,
                        Toast.LENGTH_LONG).show());
            } finally { if (staged != null && staged.exists()) staged.delete(); }
        });
    }

    private void showInternalShareHub() {
        final int navy = Color.rgb(8, 17, 38);
        final int cyan = Color.rgb(75, 218, 235);
        final int muted = Color.rgb(165, 190, 220);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(30), dp(22), dp(30), dp(22));
        root.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(24, 57, 112), Color.rgb(9, 20, 47), Color.rgb(18, 30, 61)}));
        root.setFocusableInTouchMode(true);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView mark = new TextView(this);
        mark.setText("⇄");
        mark.setTextSize(28);
        mark.setTextColor(Color.WHITE);
        mark.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable markBg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(61, 151, 255), Color.rgb(91, 84, 225)});
        markBg.setCornerRadius(dp(16));
        mark.setBackground(markBg);
        mark.setPadding(dp(13), dp(7), dp(13), dp(7));
        header.addView(mark);

        TextView title = new TextView(this);
        title.setText("AboEzzat Share");
        title.setTextColor(Color.WHITE);
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(dp(14), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));

        TextView ready = new TextView(this);
        ready.setText("جاهز");
        ready.setTextColor(Color.rgb(125, 245, 194));
        ready.setTextSize(14);
        ready.setPadding(dp(14), dp(7), dp(14), dp(7));
        android.graphics.drawable.GradientDrawable readyBg = new android.graphics.drawable.GradientDrawable();
        readyBg.setColor(Color.rgb(18, 73, 65));
        readyBg.setCornerRadius(dp(30));
        ready.setBackground(readyBg);
        header.addView(ready);
        root.addView(header);

        TextView heading = new TextView(this);
        heading.setText("مشاركة الملفات");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(25);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        heading.setPadding(0, dp(18), 0, dp(3));
        root.addView(heading);

        TextView hint = new TextView(this);
        hint.setText("اختر الخدمة");
        hint.setTextColor(muted);
        hint.setTextSize(14);
        hint.setGravity(Gravity.RIGHT);
        hint.setPadding(0, 0, 0, dp(12));
        root.addView(hint);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.HORIZONTAL);
        grid.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        root.addView(grid, gridParams);

        TextView send = createShareHubTile("إرسال", "إرسال ملفات إلى جهاز Cast",
                new int[]{Color.rgb(40, 105, 220), Color.rgb(35, 66, 145)}, cyan);
        TextView receive = createGuestShareQrTile(cyan);
        TextView receivedFiles = createShareHubTile("الملفات المستلمة", "عرض الملفات وحفظها",
                new int[]{Color.rgb(46, 79, 139), Color.rgb(31, 51, 99)}, cyan);

        // A single tall QR panel replaces both old left-hand tiles.
        LinearLayout rightColumn = new LinearLayout(this);
        rightColumn.setOrientation(LinearLayout.VERTICAL);
        rightColumn.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams rightColumnParams = new LinearLayout.LayoutParams(0, -1, 1f);
        rightColumnParams.leftMargin = dp(10);
        grid.addView(rightColumn, rightColumnParams);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        actionParams.bottomMargin = dp(8);
        rightColumn.addView(send, actionParams);
        rightColumn.addView(receivedFiles, new LinearLayout.LayoutParams(-1, 0, 1f));
        grid.addView(receive, new LinearLayout.LayoutParams(0, -1, 1f));

        send.setNextFocusLeftId(receive.getId());
        send.setNextFocusDownId(receivedFiles.getId());
        receivedFiles.setNextFocusUpId(send.getId());
        receivedFiles.setNextFocusLeftId(receive.getId());
        receive.setNextFocusRightId(send.getId());
        receive.setNextFocusUpId(send.getId());

        // Live in-app receive status, synchronized with the same transfer state as the notification.
        LinearLayout transferCard = new LinearLayout(this);
        transferCard.setOrientation(LinearLayout.VERTICAL);
        transferCard.setPadding(dp(16), dp(11), dp(16), dp(11));
        android.graphics.drawable.GradientDrawable transferBg = new android.graphics.drawable.GradientDrawable();
        transferBg.setColor(Color.rgb(12, 31, 58));
        transferBg.setCornerRadius(dp(16));
        transferBg.setStroke(dp(1), Color.rgb(54, 103, 139));
        transferCard.setBackground(transferBg);
        TextView transferTitle = makeText("حالة استقبال الملفات", 13, Color.rgb(151, 218, 236), true);
        transferCard.addView(transferTitle);
        TextView transferName = makeText("لا توجد عمليات استقبال حالية", 13, Color.WHITE, false);
        LinearLayout.LayoutParams transferNameParams = new LinearLayout.LayoutParams(-1, -2);
        transferNameParams.topMargin = dp(4);
        transferCard.addView(transferName, transferNameParams);
        android.widget.ProgressBar transferProgress = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        transferProgress.setMax(1000);
        transferProgress.setProgress(0);
        transferProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(cyan));
        transferProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(39, 59, 83)));
        LinearLayout.LayoutParams transferBarParams = new LinearLayout.LayoutParams(-1, dp(7));
        transferBarParams.topMargin = dp(9);
        transferCard.addView(transferProgress, transferBarParams);
        TextView transferPercent = makeText(" ", 12, muted, false);
        transferPercent.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams transferPercentParams = new LinearLayout.LayoutParams(-1, -2);
        transferPercentParams.topMargin = dp(4);
        transferCard.addView(transferPercent, transferPercentParams);

        LinearLayout transferActions = new LinearLayout(this);
        transferActions.setOrientation(LinearLayout.HORIZONTAL);
        transferActions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams transferActionsParams = new LinearLayout.LayoutParams(-1, -2);
        transferActionsParams.topMargin = dp(8);
        transferCard.addView(transferActions, transferActionsParams);
        transferActions.setVisibility(View.GONE);

        LinearLayout.LayoutParams transferCardParams = new LinearLayout.LayoutParams(-1, -2);
        transferCardParams.topMargin = dp(10);
        root.addView(transferCard, transferCardParams);
        transferCard.setVisibility(View.GONE);

        TextView[] allTiles = {send, receive, receivedFiles};
        for (TextView tile : allTiles) {
            tile.setOnFocusChangeListener((view, focused) -> {
                view.setScaleX(focused ? 1.035f : 1f);
                view.setScaleY(focused ? 1.035f : 1f);
                view.setElevation(focused ? dp(12) : dp(2));
            });
        }

        send.setOnClickListener(v -> openInternalShareFilePicker());

        receivedFiles.setOnClickListener(v -> showInternalShareInbox());

        AlertDialog dialog = newReceiverDialogBuilder().setView(root).create();
        final android.os.Handler transferUiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable[] transferUiUpdate = new Runnable[1];
        transferUiUpdate[0] = () -> {
            if (!dialog.isShowing()) return;
            android.content.SharedPreferences transfer = getSharedPreferences("ReceiverShareProgress", MODE_PRIVATE);
            long updatedAt = transfer.getLong("updated_at", 0L);
            boolean complete = transfer.getBoolean("complete", false);
            boolean dismissed = transfer.getBoolean("action_dismissed", false);
            long age = System.currentTimeMillis() - updatedAt;
            boolean visible = updatedAt > 0L && (complete ? !dismissed : age < 30000L);
            transferCard.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible) {
                String fileName = transfer.getString("file_name", "ملف");
                long received = transfer.getLong("received", 0L);
                long total = transfer.getLong("total", 0L);
                int percent = total > 0L ? (int)Math.max(0L, Math.min(100L, received * 100L / total)) : 0;
                transferName.setText((complete ? "اكتمل الاستقبال: " : "جارٍ استقبال: ") + fileName
                        + "  •  " + android.text.format.Formatter.formatFileSize(this, received)
                        + (total > 0L ? " / " + android.text.format.Formatter.formatFileSize(this, total) : ""));
                transferProgress.setProgress(complete ? 1000 : percent * 10);
                transferPercent.setText(complete ? "100%  •  اكتمل بنجاح" : percent + "%");
                transferActions.setVisibility(complete ? View.VISIBLE : View.GONE);
                if (!complete) transferActions.removeAllViews();
                if (complete && transferActions.getChildCount() == 0) {
                    java.io.File latest = getLatestInternalShareFile();
                    if (latest != null) {
                        android.widget.Button openFile = new android.widget.Button(this);
                        openFile.setText("فتح");
                        android.widget.Button sendFile = new android.widget.Button(this);
                        sendFile.setText("إرسال");
                        android.widget.Button deleteFile = new android.widget.Button(this);
                        deleteFile.setText("حذف");
                        android.widget.Button cancelActions = new android.widget.Button(this);
                        cancelActions.setText("إلغاء");
                        android.widget.Button[] actions = {openFile, sendFile, deleteFile, cancelActions};
                        for (android.widget.Button action : actions) {
                            action.setTextSize(12);
                            action.setAllCaps(false);
                            action.setTextColor(Color.WHITE);
                            action.setPadding(dp(2), dp(2), dp(2), dp(2));
                            transferActions.addView(action, new LinearLayout.LayoutParams(0, dp(42), 1f));
                        }
                        openFile.setOnClickListener(v -> openReceivedShareFile(latest));
                        sendFile.setOnClickListener(v -> shareReceivedShareFile(latest));
                        deleteFile.setOnClickListener(v -> {
                            if (latest.delete()) {
                                transfer.edit().putBoolean("action_dismissed", true).apply();
                                Toast.makeText(this, "تم حذف الملف.", Toast.LENGTH_SHORT).show();
                            } else Toast.makeText(this, "تعذر حذف الملف.", Toast.LENGTH_SHORT).show();
                        });
                        cancelActions.setOnClickListener(v -> {
                            transfer.edit().putBoolean("action_dismissed", true).apply();
                            transferActions.setVisibility(View.GONE);
                            Toast.makeText(this, "تم الإلغاء", Toast.LENGTH_SHORT).show();
                        });
                    }
                }
            }
            transferUiHandler.postDelayed(transferUiUpdate[0], 500L);
        };
        dialog.setOnDismissListener(ignored -> {
            transferUiHandler.removeCallbacks(transferUiUpdate[0]);
            GuestShareServer.revoke(this);
        });

        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(navy));
                dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            send.requestFocus();
        });
        dialog.show();
        transferUiHandler.post(transferUiUpdate[0]);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(navy));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    private java.io.File getLatestInternalShareFile() {
        java.io.File directory = new java.io.File(getFilesDir(), "internal_share/incoming");
        java.io.File[] files = directory.listFiles(file -> file.isFile()
                && !file.getName().endsWith(".part") && !file.getName().endsWith(".tmp"));
        if (files == null || files.length == 0) return null;
        java.util.Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files[0];
    }

    private void openReceivedShareFile(java.io.File file) {
        try {
            String mime = getInternalShareMimeType(file);
            if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                clearPendingServerMedia();
                cancelManagedPlaybackQueue();
                playContent(Uri.fromFile(file).toString(), null);
                return;
            }
            if (mime.startsWith("image/")) {
                showReceivedLocalImage(file);
                return;
            }
            Uri uri = getInternalShareUri(file);
            Intent open = new Intent(Intent.ACTION_VIEW);
            open.setDataAndType(uri, mime);
            open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(open, "فتح الملف"));
        } catch (Exception error) {
            Toast.makeText(this, "تعذر فتح الملف: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showReceivedLocalImage(java.io.File file) {
        final long generation = ++imageLoadGeneration;
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        imageSlideshowRunning = false;
        imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
        stopCurrentPlayer();
        setPlayerBufferingVisible(false);
        playerView.setVisibility(View.GONE);
        if (fallbackWebView != null) fallbackWebView.setVisibility(View.GONE);
        welcomeScreen.setVisibility(View.GONE);
        welcomeBackground.setVisibility(View.GONE);
        if (welcomePortraitFrame != null) welcomePortraitFrame.setVisibility(View.GONE);
        if (welcomeGreetingOverlay != null) welcomeGreetingOverlay.setVisibility(View.GONE);
        connectionCard.setVisibility(View.GONE);
        if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);
        hideHomeConnectionCardForPlayback();
        currentImageUrl = Uri.fromFile(file).toString();
        imageView.setVisibility(View.VISIBLE);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setImageDrawable(null);
        imageLoading.setVisibility(View.VISIBLE);
        setImageControlsVisible(false);

        new Thread(() -> {
            Bitmap bitmap = null;
            try {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
                int targetWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
                int targetHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);
                int sample = 1;
                while (bounds.outWidth > 0 && bounds.outHeight > 0
                        && bounds.outWidth / (sample * 2) >= targetWidth
                        && bounds.outHeight / (sample * 2) >= targetHeight) sample *= 2;
                BitmapFactory.Options decode = new BitmapFactory.Options();
                decode.inSampleSize = sample;
                decode.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), decode);
            } catch (Exception error) {
                Log.w(TAG, "Could not decode received local image", error);
            }
            final Bitmap result = bitmap;
            runOnUiThread(() -> {
                if (generation != imageLoadGeneration || isFinishing() || isDestroyed()) {
                    if (result != null && !result.isRecycled()) result.recycle();
                    return;
                }
                imageLoading.setVisibility(View.GONE);
                if (result != null) {
                    imageView.setImageBitmap(result);
                    showImageControls();
                } else {
                    imageView.setVisibility(View.GONE);
                    Toast.makeText(this, "تعذر عرض الصورة المستلمة.", Toast.LENGTH_LONG).show();
                    showWelcome();
                }
                persistExtractionState();
            });
        }, "ReceiverLocalImage").start();
    }

    private void shareReceivedShareFile(java.io.File file) {
        try {
            Uri uri = getInternalShareUri(file);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType(getInternalShareMimeType(file));
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.setClipData(android.content.ClipData.newUri(getContentResolver(),
                    getInternalShareDisplayName(file), uri));
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "إرسال الملف"));
        } catch (Exception error) {
            Toast.makeText(this, "تعذر إرسال الملف: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private TextView createGuestShareQrTile(int focusColor) {
        TextView tile = createShareHubTile("استقبال الملفات", "امسح الرمز لإرسال الملفات إلى Receiver",
                new int[]{Color.rgb(27, 113, 128), Color.rgb(24, 72, 100)}, focusColor);
        try {
            String ip = getCurrentIpAddress();
            if (ip == null || ip.trim().isEmpty()) throw new IllegalStateException("لا يوجد اتصال Wi-Fi");
            String token = GuestShareServer.issueToken(this);
            String url = "http://" + ip + ":" + GuestShareServer.PORT + "/?t=" + token;
            com.google.zxing.common.BitMatrix matrix = new com.google.zxing.qrcode.QRCodeWriter().encode(
                    url, com.google.zxing.BarcodeFormat.QR_CODE, 300, 300,
                    java.util.Collections.singletonMap(com.google.zxing.EncodeHintType.MARGIN, 2));
            Bitmap bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 300; y++) for (int x = 0; x < 300; x++)
                bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
            android.graphics.drawable.BitmapDrawable qr = new android.graphics.drawable.BitmapDrawable(getResources(), bitmap);
            // Keep the QR compact so the title and hint remain fully visible
            // inside the TV tile at common 720p/1080p display densities.
            qr.setBounds(0, 0, dp(176), dp(176));
            tile.setText("استقبال الملفات" + String.valueOf((char)10)
                    + "امسح الرمز من موبايلك لرفع الملفات إلى Receiver");
            tile.setTextSize(18);
            tile.setPadding(dp(14), dp(14), dp(14), dp(14));
            tile.setCompoundDrawables(null, qr, null, null);
            tile.setCompoundDrawablePadding(dp(4));
            tile.setTag(url);
            // Open the full receiving portal instead of silently copying the URL.
            tile.setOnClickListener(v -> showGuestSharePortal());
        } catch (Exception error) {
            tile.setText("استقبال الملفات" + String.valueOf((char)10) + "اتصل بشبكة Wi-Fi لعرض QR");
            tile.setEnabled(false);
        }
        return tile;
    }
    private TextView createShareHubTile(String label, String description, int[] colors, int focusColor) {
        TextView tile = new TextView(this);
        tile.setId(View.generateViewId());
        tile.setText(label + "\n" + description);
        tile.setTextColor(Color.WHITE);
        tile.setTextSize(19);
        tile.setTypeface(null, Typeface.BOLD);
        tile.setGravity(Gravity.CENTER);
        tile.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        tile.setLineSpacing(dp(5), 1f);
        tile.setPadding(dp(12), dp(12), dp(12), dp(12));
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(true);
        tile.setClickable(true);
        android.graphics.drawable.GradientDrawable normal = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colors);
        normal.setCornerRadius(dp(22));
        normal.setStroke(dp(1), Color.rgb(92, 145, 205));
        android.graphics.drawable.GradientDrawable focused = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(65, 130, 225), Color.rgb(32, 91, 164)});
        focused.setCornerRadius(dp(22));
        focused.setStroke(dp(4), focusColor);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, focused);
        states.addState(new int[]{android.R.attr.state_pressed}, focused);
        states.addState(new int[]{}, normal);
        tile.setBackground(states);
        return tile;
    }

    private void showGuestSharePortal() {
        String ip = getCurrentIpAddress();
        if (ip == null || !ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) {
            newReceiverDialogBuilder().setTitle("استلام الملفات")
                    .setMessage("اتصل بشبكة Wi-Fi أولًا لعرض رابط الاستلام.")
                    .setPositiveButton("حسنًا", null).show();
            return;
        }
        String token = GuestShareServer.issueToken(this);
        String url = "http://" + ip + ":" + GuestShareServer.PORT + "/?t=" + token;
        try {
            com.google.zxing.common.BitMatrix matrix = new com.google.zxing.qrcode.QRCodeWriter().encode(
                    url, com.google.zxing.BarcodeFormat.QR_CODE, 600, 600,
                    java.util.Collections.singletonMap(com.google.zxing.EncodeHintType.MARGIN, 2));
            Bitmap bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < 600; y++) for (int x = 0; x < 600; x++)
                bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setGravity(Gravity.CENTER);
            panel.setPadding(dp(18), dp(12), dp(18), dp(12));
            ImageView qr = new ImageView(this);
            qr.setImageBitmap(bitmap);
            qr.setBackgroundColor(Color.WHITE);
            qr.setPadding(dp(8), dp(8), dp(8), dp(8));
            panel.addView(qr, new LinearLayout.LayoutParams(dp(230), dp(230)));
            TextView instructions = new TextView(this);
            instructions.setText("امسح الكود بكاميرا أي موبايل، أو افتح الرابط التالي. اختر الملفات واضغط إرسال.");
            instructions.setTextColor(Color.WHITE);
            instructions.setTextSize(16);
            instructions.setGravity(Gravity.CENTER);
            instructions.setPadding(0, dp(12), 0, dp(8));
            panel.addView(instructions);
            TextView address = new TextView(this);
            address.setText(url);
            address.setTextColor(Color.rgb(104, 221, 239));
            address.setTextSize(14);
            address.setGravity(Gravity.CENTER);
            address.setTextIsSelectable(true);
            panel.addView(address);
            final boolean[] keepSessionInBackground = {false};
            AlertDialog dialog = newReceiverDialogBuilder().setTitle("استلام من أي موبايل")
                    .setView(panel)
                    .setPositiveButton("إغلاق المشاركة", null)
                    .setNeutralButton("نسخ الرابط", null).create();
            dialog.setCancelable(false);
            dialog.setOnDismissListener(d -> {
                if (!keepSessionInBackground[0]) GuestShareServer.revoke(this);
                if (!bitmap.isRecycled()) bitmap.recycle();
            });
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
                    newReceiverDialogBuilder().setTitle("إنهاء جلسة الاستقبال؟")
                            .setMessage("لو فيه ملف بيتبعت حاليًا، تقدر تسيب الاستقبال شغال في الخلفية أو توقف الرابط الآن.")
                            .setNegativeButton("استمرار في الخلفية", (confirm, which) -> {
                                keepSessionInBackground[0] = true;
                                dialog.dismiss();
                                Toast.makeText(this, "الاستقبال مستمر في الخلفية حتى إيقاف الجلسة أو إنشاء رابط جديد.",
                                        Toast.LENGTH_LONG).show();
                            })
                            .setPositiveButton("إيقاف المشاركة", (confirm, which) -> {
                                keepSessionInBackground[0] = false;
                                dialog.dismiss();
                            }).show());
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                android.content.ClipboardManager clipboard = (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Receiver upload link", url));
                Toast.makeText(this, "تم نسخ الرابط", Toast.LENGTH_SHORT).show();
            });
        } catch (Exception e) {
            GuestShareServer.revoke(this);
            Log.e(TAG, "Could not create guest share QR", e);
            Toast.makeText(this, "تعذر إنشاء رمز الاستلام", Toast.LENGTH_LONG).show();
        }
    }

    private String getInternalShareDisplayName(java.io.File file) {
        String name = file == null ? "" : file.getName();
        int separator = name.indexOf('_');
        if (separator > 0 && name.substring(0, separator).matches("[0-9]{10,}")) {
            return name.substring(separator + 1);
        }
        return name;
    }

    private Bitmap createInternalShareThumbnail(java.io.File file, String mime) {
        try {
            if (mime.startsWith("image/")) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = Math.max(1, Math.min(16,
                        Math.max(bounds.outWidth, bounds.outHeight) / Math.max(1, dp(96))));
                options.inPreferredConfig = Bitmap.Config.RGB_565;
                return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            }
            if (mime.startsWith("video/")) {
                return android.media.ThumbnailUtils.createVideoThumbnail(
                        file.getAbsolutePath(), android.provider.MediaStore.Images.Thumbnails.MINI_KIND);
            }
            if (mime.startsWith("audio/")) {
                android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
                try {
                    retriever.setDataSource(file.getAbsolutePath());
                    byte[] art = retriever.getEmbeddedPicture();
                    if (art != null && art.length > 0)
                        return BitmapFactory.decodeByteArray(art, 0, art.length);
                } finally { retriever.release(); }
            }
        } catch (Exception ignored) { }
        return null;
    }

    private void showInternalShareInbox() {
        java.io.File directory = new java.io.File(getFilesDir(), "internal_share/incoming");
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(8), dp(12), dp(8));
        populateInternalShareInbox(list);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(list, new android.widget.ScrollView.LayoutParams(-1, -2));
        AlertDialog dialog = newReceiverDialogBuilder().setTitle("📁 الملفات المستلمة")
                .setView(scroll).setNegativeButton("إغلاق", null).create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(28), dp(620)),
                    Math.min(getResources().getDisplayMetrics().heightPixels - dp(100), dp(680)));
        }

        // Keep the inbox open and refresh its rows only when the incoming folder changes.
        final android.os.Handler refreshHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        final String[] lastSnapshot = {getInternalShareInboxSnapshot(directory)};
        final Runnable[] refreshTask = new Runnable[1];
        refreshTask[0] = () -> {
            if (!dialog.isShowing()) return;
            String snapshot = getInternalShareInboxSnapshot(directory);
            if (!snapshot.equals(lastSnapshot[0])) {
                lastSnapshot[0] = snapshot;
                populateInternalShareInbox(list);
            }
            refreshHandler.postDelayed(refreshTask[0], 1200L);
        };
        refreshHandler.postDelayed(refreshTask[0], 1200L);
        dialog.setOnDismissListener(d -> refreshHandler.removeCallbacks(refreshTask[0]));
    }

    private String getInternalShareInboxSnapshot(java.io.File directory) {
        java.io.File[] files = directory.listFiles(file -> file.isFile()
                && !file.getName().endsWith(".part")
                && !file.getName().endsWith(".tmp"));
        if (files == null || files.length == 0) return "";
        java.util.Arrays.sort(files, (a, b) -> a.getName().compareTo(b.getName()));
        StringBuilder snapshot = new StringBuilder();
        for (java.io.File file : files) {
            snapshot.append(file.getName()).append('|')
                    .append(file.length()).append('|')
                    .append(file.lastModified()).append(';');
        }
        return snapshot.toString();
    }

    private void populateInternalShareInbox(LinearLayout list) {
        list.removeAllViews();
        java.io.File directory = new java.io.File(getFilesDir(), "internal_share/incoming");
        java.io.File[] received = directory.listFiles(file -> file.isFile()
                && !file.getName().endsWith(".part")
                && !file.getName().endsWith(".tmp"));
        if (received == null || received.length == 0) {
            TextView empty = makeText("مفيش ملفات مستلمة لحد دلوقتي. أول ما ملف يوصل ويكتمل التحقق هيظهر هنا تلقائيًا.", 14,
                    Color.rgb(190, 207, 228), false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(28), dp(20), dp(28));
            list.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        java.util.Arrays.sort(received, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        long totalBytes = 0L;
        for (java.io.File file : received) totalBytes += Math.max(0L, file.length());

        LinearLayout summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        summary.setPadding(dp(15), dp(13), dp(15), dp(13));
        android.graphics.drawable.GradientDrawable summaryBg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(29, 73, 105), Color.rgb(24, 43, 72)});
        summaryBg.setCornerRadius(dp(17));
        summaryBg.setStroke(dp(1), Color.rgb(63, 133, 165));
        summary.setBackground(summaryBg);
        TextView summaryTitle = makeText("مكتبة الملفات المستلمة", 16, Color.WHITE, true);
        summary.addView(summaryTitle);
        TextView summaryInfo = makeText(received.length + " ملف  •  "
                + android.text.format.Formatter.formatFileSize(this, totalBytes)
                + "  •  الأحدث أولًا", 12, Color.rgb(190, 220, 237), false);
        LinearLayout.LayoutParams summaryInfoParams = new LinearLayout.LayoutParams(-1, -2);
        summaryInfoParams.topMargin = dp(5);
        summary.addView(summaryInfo, summaryInfoParams);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
        summaryParams.bottomMargin = dp(12);
        list.addView(summary, summaryParams);

        for (java.io.File file : received) {
            String mime = getInternalShareMimeType(file);
            String kind = mime.startsWith("image/") ? "صورة" : mime.startsWith("video/") ? "فيديو"
                    : mime.startsWith("audio/") ? "صوت" : mime.equals("application/pdf") ? "PDF" : "ملف";
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(9), dp(10), dp(9));
            android.graphics.drawable.GradientDrawable card = new android.graphics.drawable.GradientDrawable();
            card.setColor(Color.rgb(25, 39, 62));
            card.setCornerRadius(dp(14));
            card.setStroke(dp(1), Color.rgb(58, 82, 117));
            row.setBackground(card);
            ImageView preview = new ImageView(this);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap thumbnail = createInternalShareThumbnail(file, mime);
            if (thumbnail != null) preview.setImageBitmap(thumbnail);
            else preview.setImageResource(mime.equals("application/pdf")
                    ? android.R.drawable.ic_menu_save : android.R.drawable.ic_menu_agenda);
            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(dp(66), dp(66));
            imageParams.setMargins(0, 0, dp(12), 0);
            row.addView(preview, imageParams);
            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            TextView name = makeText(getInternalShareDisplayName(file), 14, Color.WHITE, true);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            details.addView(name, new LinearLayout.LayoutParams(-1, -2));
            TextView metadata = makeText(kind + "  •  "
                    + android.text.format.Formatter.formatFileSize(this, file.length()), 12,
                    Color.rgb(174, 194, 220), false);
            LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(-1, -2);
            metaParams.topMargin = dp(5);
            details.addView(metadata, metaParams);
            TextView receivedAt = makeText(android.text.format.DateFormat.format(
                    "dd/MM/yyyy  •  HH:mm", file.lastModified()).toString(), 11,
                    Color.rgb(133, 160, 190), false);
            LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(-1, -2);
            dateParams.topMargin = dp(3);
            details.addView(receivedAt, dateParams);
            row.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> showInternalShareFileActions(file));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(8);
            list.addView(row, rowParams);
        }
    }

    private String getInternalShareMimeType(java.io.File file) {
        String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(file.getName());
        String mime = extension == null ? null
                : android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                        extension.toLowerCase(java.util.Locale.ROOT));
        return mime == null ? "application/octet-stream" : mime;
    }

    private android.net.Uri getInternalShareUri(java.io.File file) throws Exception {
        return androidx.core.content.FileProvider.getUriForFile(this,
                getPackageName() + ".fileprovider", file);
    }

    private void showInternalShareFileActions(java.io.File file) {
        newReceiverDialogBuilder().setTitle(getInternalShareDisplayName(file))
                .setItems(new String[]{"فتح الملف", "مشاركة / تصدير الملف", "حذف الملف"}, (dialog, which) -> {
                    try {
                        android.net.Uri uri = getInternalShareUri(file);
                        if (which == 0) {
                            openReceivedShareFile(file);
                        } else if (which == 1) {
                            android.content.Intent share = new android.content.Intent(android.content.Intent.ACTION_SEND);
                            share.setType(getInternalShareMimeType(file));
                            share.putExtra(android.content.Intent.EXTRA_STREAM, uri);
                            share.setClipData(android.content.ClipData.newUri(getContentResolver(), getInternalShareDisplayName(file), uri));
                            share.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(android.content.Intent.createChooser(share, "تصدير الملف"));
                        } else if (which == 2) {
                            if (file.delete()) {
                                Toast.makeText(this, "تم حذف الملف المستلم.", Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(this, "تعذر حذف الملف.", Toast.LENGTH_SHORT).show();
                            }
                            showInternalShareInbox();
                        }
                    } catch (Exception error) {
                        Toast.makeText(this, "تعذر فتح أو مشاركة الملف: " + error.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                }).setNegativeButton("رجوع", (d, w) -> showInternalShareInbox()).show();
    }

    private void showDataUsageSettings() {
        SharedPreferences settings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(10));

        android.widget.CheckBox gapless = new android.widget.CheckBox(this);
        gapless.setText("تحميل مسبق محدود للعنصر التالي (Gapless)");
        gapless.setTextSize(16);
        gapless.setTextColor(Color.WHITE);
        gapless.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(242, 190, 76)));
        gapless.setChecked(settings.getBoolean("gapless_preload_enabled", true));
        content.addView(gapless);

        android.widget.TextView gaplessInfo = new android.widget.TextView(this);
        gaplessInfo.setText("يجهّز جزءًا صغيرًا من أقرب فيديو أو صوت تالٍ، أو صورة صغيرة فقط (حتى 256KB، و128KB مع توفير البيانات). لا ينزّل الفيديو كاملًا.");
        gaplessInfo.setTextColor(Color.rgb(151, 183, 207));
        gaplessInfo.setTextSize(13);
        gaplessInfo.setPadding(0, dp(2), 0, dp(8));
        content.addView(gaplessInfo);

        android.widget.TextView preloadTitle = new android.widget.TextView(this);
        preloadTitle.setText("مدة الجزء المسبق");
        preloadTitle.setTextColor(Color.WHITE);
        preloadTitle.setTextSize(15);
        content.addView(preloadTitle);

        android.widget.RadioGroup preloadGroup = new android.widget.RadioGroup(this);
        preloadGroup.setOrientation(android.widget.RadioGroup.VERTICAL);
        long savedDuration = settings.getLong("gapless_preload_duration_ms", 1500L);
        long[] durations = {750L, 1500L, 2500L};
        String[] durationLabels = {"اقتصادي — أقل من ثانية", "متوازن — ثانية ونصف", "أكبر — ثانيتان ونصف"};
        int preloadCheckedId = View.NO_ID;
        for (int i = 0; i < durations.length; i++) {
            android.widget.RadioButton option = new android.widget.RadioButton(this);
            option.setId(View.generateViewId());
            option.setText(durationLabels[i]);
            option.setTextColor(Color.WHITE);
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(242, 190, 76)));
            option.setTag(durations[i]);
            preloadGroup.addView(option);
            if (durations[i] == savedDuration) preloadCheckedId = option.getId();
        }
        if (preloadCheckedId == View.NO_ID) preloadCheckedId = preloadGroup.getChildAt(1).getId();
        preloadGroup.check(preloadCheckedId);
        content.addView(preloadGroup);

        android.widget.CheckBox saver = new android.widget.CheckBox(this);
        saver.setText("تفعيل وضع توفير البيانات");
        saver.setTextSize(17);
        saver.setTextColor(Color.WHITE);
        saver.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(242, 190, 76)));
        saver.setChecked(settings.getBoolean("data_saver_enabled", false));
        content.addView(saver);

        android.widget.TextView explanation = new android.widget.TextView(this);
        explanation.setText("عند التفعيل، يقيّد الريسيفر دقة الفيديو القصوى حتى لو طلب تطبيق كاست جودة أعلى. لا يغيّر الروابط أو بيانات تسجيل الدخول.");
        explanation.setTextColor(Color.rgb(151, 183, 207));
        explanation.setTextSize(13);
        explanation.setPadding(0, dp(4), 0, dp(12));
        content.addView(explanation);

        android.widget.TextView capTitle = new android.widget.TextView(this);
        capTitle.setText("أقصى دقة أثناء توفير البيانات");
        capTitle.setTextColor(Color.WHITE);
        capTitle.setTextSize(15);
        content.addView(capTitle);

        android.widget.RadioGroup qualityGroup = new android.widget.RadioGroup(this);
        qualityGroup.setOrientation(android.widget.RadioGroup.VERTICAL);
        int savedCap = settings.getInt("data_saver_max_video_height", 480);
        int[] heights = {360, 480, 720, 1080};
        String[] labels = {"360p — اقتصادي جدًا", "480p — متوازن", "720p — جودة أعلى", "1080p — جودة كاملة نسبيًا"};
        int checkedId = View.NO_ID;
        for (int i = 0; i < heights.length; i++) {
            android.widget.RadioButton option = new android.widget.RadioButton(this);
            option.setId(View.generateViewId());
            option.setText(labels[i]);
            option.setTextColor(Color.WHITE);
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(242, 190, 76)));
            option.setTag(heights[i]);
            qualityGroup.addView(option);
            if (heights[i] == savedCap) checkedId = option.getId();
        }
        if (checkedId == View.NO_ID) checkedId = qualityGroup.getChildAt(1).getId();
        qualityGroup.check(checkedId);
        content.addView(qualityGroup);

        newReceiverDialogBuilder()
                .setTitle("إدارة الإنترنت والبيانات")
                .setView(content)
                .setPositiveButton("حفظ", (dialog, which) -> {
                    int selectedHeight = 480;
                    int selectedId = qualityGroup.getCheckedRadioButtonId();
                    android.widget.RadioButton selected = qualityGroup.findViewById(selectedId);
                    if (selected != null && selected.getTag() instanceof Integer) {
                        selectedHeight = (Integer) selected.getTag();
                    }
                    long selectedPreloadDuration = 1500L;
                    int selectedPreloadId = preloadGroup.getCheckedRadioButtonId();
                    android.widget.RadioButton selectedPreload = preloadGroup.findViewById(selectedPreloadId);
                    if (selectedPreload != null && selectedPreload.getTag() instanceof Long) {
                        selectedPreloadDuration = (Long) selectedPreload.getTag();
                    }
                    settings.edit()
                            .putBoolean("gapless_preload_enabled", gapless.isChecked())
                            .putLong("gapless_preload_duration_ms", selectedPreloadDuration)
                            .putBoolean("data_saver_enabled", saver.isChecked())
                            .putInt("data_saver_max_video_height", selectedHeight)
                            .apply();
                    applyDataSaverTrackLimit();
                    refreshManagedQueuePreloadSources();
                    String message = (gapless.isChecked() ? "التحميل المسبق مفعّل" : "التحميل المسبق متوقف")
                            + " • " + (saver.isChecked()
                            ? "توفير البيانات حتى " + selectedHeight + "p"
                            : "توفير البيانات متوقف");
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void applyDataSaverTrackLimit() {
        SharedPreferences settings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        int requested = 0;
        if (managedQueueActive && managedPlaybackQueueIndex >= 0
                && managedPlaybackQueueIndex < managedPlaybackQueue.size()) {
            requested = managedPlaybackQueue.get(managedPlaybackQueueIndex).optInt("maxVideoHeight", 0);
        }
        int saved = getPlayerSettingsPrefs().getInt("max_video_height", 0);
        int cap = requested >= 144 && requested <= 4320 ? requested : saved;
        if (settings.getBoolean("data_saver_enabled", false)) {
            int saverCap = settings.getInt("data_saver_max_video_height", 480);
            if (saverCap < 144 || saverCap > 4320) saverCap = 480;
            cap = cap > 0 ? Math.min(cap, saverCap) : saverCap;
        }
        boolean dataSaverEnabled = settings.getBoolean("data_saver_enabled", false);
        int preloadCap = Integer.MAX_VALUE;
        if (dataSaverEnabled) {
            preloadCap = settings.getInt("data_saver_max_video_height", 480);
            if (preloadCap < 144 || preloadCap > 4320) preloadCap = 480;
        }
        for (androidx.media3.exoplayer.trackselection.DefaultTrackSelector selector
                : managedQueueTrackSelectors) {
            try {
                selector.setParameters(selector.buildUponParameters()
                        .setMaxVideoSize(Integer.MAX_VALUE, preloadCap).build());
            } catch (Exception ignored) { }
        }
        if (player == null) return;
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setMaxVideoSize(Integer.MAX_VALUE, cap <= 0 ? Integer.MAX_VALUE : cap)
                .build());
    }

    private android.graphics.drawable.Drawable makeReceiverSettingsItemBackground(int normalColor, int focusColor) {
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        android.graphics.drawable.GradientDrawable focused = new android.graphics.drawable.GradientDrawable();
        focused.setColor(focusColor);
        focused.setCornerRadius(dp(12));
        focused.setStroke(dp(2), Color.rgb(244, 198, 91));
        android.graphics.drawable.GradientDrawable normal = new android.graphics.drawable.GradientDrawable();
        normal.setColor(normalColor);
        normal.setCornerRadius(dp(12));
        normal.setStroke(dp(1), Color.rgb(57, 91, 122));
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[] { android.R.attr.state_pressed }, focused);
        states.addState(new int[] {}, normal);
        return states;
    }

    // رمز مؤقت لاقتران أبو عزت كاست مع أبو عزت ريسيفر.
    private void showSharePairingCode() {
        SharedPreferences pairing = getSharedPreferences("AboEzzatPairing", MODE_PRIVATE);
        long expiresAt = pairing.getLong("code_expires_at", 0L);
        String code = pairing.getString("pairing_code", "");
        if (code.isEmpty() || System.currentTimeMillis() >= expiresAt) {
            java.security.SecureRandom random = new java.security.SecureRandom();
            code = String.format(java.util.Locale.US, "%08d", random.nextInt(100000000));
            expiresAt = System.currentTimeMillis() + 5L * 60L * 1000L;
            pairing.edit().putString("pairing_code", code)
                    .putLong("code_expires_at", expiresAt).putInt("failed_attempts", 0).apply();
        }

        final String displayedCode = code;
        final String certificateFingerprint;
        try {
            certificateFingerprint = ReceiverTlsIdentity.getCertificateFingerprint();
        } catch (Exception identityError) {
            Log.e("AboEzzatReceiver", "Receiver TLS identity is unavailable", identityError);
            Toast.makeText(this, "تعذر تجهيز هوية الاتصال المشفر. أعد تشغيل التطبيق وحاول مرة أخرى.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        long remaining = Math.max(0L, (expiresAt - System.currentTimeMillis() + 59999L) / 60000L);
        int pad = (int) (getResources().getDisplayMetrics().density * 18);

        android.widget.LinearLayout panel = new android.widget.LinearLayout(this);
        panel.setOrientation(android.widget.LinearLayout.VERTICAL);
        panel.setPadding(pad, pad, pad, pad);

        String receiverIp = getCurrentIpAddress();
        int receiverPort = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                .getInt("receiver_port", 8081);
        if (receiverIp != null && receiverIp.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")
                && receiverPort >= 1 && receiverPort <= 65535) {
            try {
                org.json.JSONObject qrPayload = new org.json.JSONObject();
                qrPayload.put("type", "aboezzat_receiver_pair");
                qrPayload.put("version", 1);
                qrPayload.put("host", receiverIp);
                qrPayload.put("port", receiverPort);
                qrPayload.put("code", displayedCode);
                qrPayload.put("fingerprint", certificateFingerprint);
                qrPayload.put("name", android.os.Build.MODEL == null
                        || android.os.Build.MODEL.trim().isEmpty()
                        ? "أبو عزت ريسيفر" : android.os.Build.MODEL.trim());
                com.google.zxing.common.BitMatrix matrix =
                        new com.google.zxing.qrcode.QRCodeWriter().encode(
                                qrPayload.toString(), com.google.zxing.BarcodeFormat.QR_CODE,
                                720, 720, java.util.Collections.singletonMap(
                                        com.google.zxing.EncodeHintType.MARGIN, 2));
                android.graphics.Bitmap qrBitmap = android.graphics.Bitmap.createBitmap(
                        720, 720, android.graphics.Bitmap.Config.ARGB_8888);
                for (int y = 0; y < 720; y++) {
                    for (int x = 0; x < 720; x++) {
                        qrBitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                    }
                }
                android.widget.TextView qrTitle = new android.widget.TextView(this);
                qrTitle.setText("امسح الكود من تطبيق أبو عزت كاست للربط التلقائي");
                qrTitle.setTextSize(15);
                qrTitle.setTextColor(Color.WHITE);
                qrTitle.setGravity(android.view.Gravity.CENTER);
                android.widget.LinearLayout.LayoutParams qrTitleParams =
                        new android.widget.LinearLayout.LayoutParams(-1, -2);
                qrTitleParams.bottomMargin = pad / 2;
                panel.addView(qrTitle, 0, qrTitleParams);

                android.widget.ImageView qrImage = new android.widget.ImageView(this);
                qrImage.setImageBitmap(qrBitmap);
                qrImage.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                qrImage.setBackgroundColor(Color.WHITE);
                qrImage.setPadding(pad / 3, pad / 3, pad / 3, pad / 3);
                android.widget.LinearLayout.LayoutParams qrParams =
                        new android.widget.LinearLayout.LayoutParams(
                                (int) (220 * getResources().getDisplayMetrics().density),
                                (int) (220 * getResources().getDisplayMetrics().density));
                qrParams.gravity = android.view.Gravity.CENTER_HORIZONTAL;
                qrParams.bottomMargin = pad;
                panel.addView(qrImage, 1, qrParams);
            } catch (Exception qrError) {
                Log.e("AboEzzatReceiver", "Could not generate pairing QR", qrError);
                Toast.makeText(this, "تعذر إنشاء QR. حاول مرة أخرى بعد التأكد من اتصال الريسيفر بالشبكة.", Toast.LENGTH_LONG).show();
            }
        } else {
            Toast.makeText(this, "عنوان الشبكة غير متاح لإنشاء QR. تأكد من اتصال الريسيفر بشبكة Wi-Fi.", Toast.LENGTH_LONG).show();
        }

        android.widget.TextView instructions = new android.widget.TextView(this);
        instructions.setText("افتح أبو عزت كاست وامسح QR لربط آمن وتلقائي. كود الثمانية أرقام احتياطي للربط اليدوي بعد حفظ هوية الريسيفر.");
        instructions.setTextSize(15);
        instructions.setTextColor(Color.WHITE);
        panel.addView(instructions);

        android.widget.TextView codeLabel = new android.widget.TextView(this);
        codeLabel.setText("كود الربط");
        codeLabel.setTextSize(16);
        codeLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        codeLabel.setTextColor(Color.WHITE);
        android.widget.LinearLayout.LayoutParams labelParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        labelParams.topMargin = pad;
        panel.addView(codeLabel, labelParams);

        android.widget.TextView codeValue = new android.widget.TextView(this);
        codeValue.setText(displayedCode);
        codeValue.setTextSize(25);
        codeValue.setGravity(android.view.Gravity.CENTER);
        codeValue.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        codeValue.setTextColor(Color.WHITE);
        codeValue.setPadding(pad, pad / 2, pad, pad / 2);
        codeValue.setBackgroundColor(Color.rgb(35, 48, 68));
        panel.addView(codeValue, new android.widget.LinearLayout.LayoutParams(-1, -2));

        android.widget.Button copyCode = new android.widget.Button(this);
        copyCode.setText("نسخ كود الربط");
        copyCode.setAllCaps(false);
        panel.addView(copyCode, new android.widget.LinearLayout.LayoutParams(-1, -2));
        copyCode.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(
                        "AboEzzat Receiver pairing code", displayedCode));
                Toast.makeText(this, "تم نسخ كود الربط", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "تعذر الوصول إلى الحافظة", Toast.LENGTH_SHORT).show();
            }
        });

        android.widget.TextView expiry = new android.widget.TextView(this);
        expiry.setText("صالح لمدة تصل إلى " + remaining
                + " دقائق، ويسمح بخمس محاولات فقط. لا تشارك كود الربط مع أي شخص.");
        expiry.setTextSize(13);
        expiry.setTextColor(Color.LTGRAY);
        android.widget.LinearLayout.LayoutParams expiryParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        expiryParams.topMargin = pad;
        panel.addView(expiry, expiryParams);

        android.widget.ScrollView pairingScroll = new android.widget.ScrollView(this);
        pairingScroll.addView(panel);
        newReceiverDialogBuilder().setTitle("ربط أبو عزت كاست بالريسيفر")
                .setView(pairingScroll)
                .setPositiveButton("إغلاق", null)
                .setNeutralButton("توليد كود جديد", (d, w) -> {
                    pairing.edit().remove("pairing_code").remove("code_expires_at")
                            .remove("failed_attempts").apply();
                    showSharePairingCode();
                }).show();
    }

    private void shareDlnaDiscoveryDiagnostics() {
        File diagnostics = new File(getCacheDir(), "dlna-diagnostics.txt");
        if (!diagnostics.exists() || diagnostics.length() == 0L) {
            newReceiverDialogBuilder().setTitle("تشخيص اكتشاف Web Video Caster")
                    .setMessage("لا يوجد سجل بعد. تأكد أن خدمة الاستقبال تعمل، ثم افتح Web Video Caster وحاول البحث عن الريسيفر من الموبايل الأول، وبعدها ارجع هنا.")
                    .setPositiveButton("حسنًا", null).show();
            return;
        }
        try {
            byte[] fileBytes;
            try (InputStream in = new java.io.FileInputStream(diagnostics);
                 java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = in.read(buffer)) != -1) raw.write(buffer, 0, count);
                java.io.ByteArrayOutputStream compressed = new java.io.ByteArrayOutputStream();
                try (java.util.zip.GZIPOutputStream gzip =
                             new java.util.zip.GZIPOutputStream(compressed)) {
                    raw.writeTo(gzip);
                }
                fileBytes = compressed.toByteArray();
            }
            String encoded = android.util.Base64.encodeToString(fileBytes, android.util.Base64.NO_WRAP);
            final int chunkSize = 650;
            final java.util.ArrayList<String> pages = new java.util.ArrayList<>();
            int total = Math.max(1, (encoded.length() + chunkSize - 1) / chunkSize);
            for (int i = 0; i < total; i++) {
                int start = i * chunkSize;
                int end = Math.min(encoded.length(), start + chunkSize);
                pages.add("ABOEZZAT_DLNA_GZIP|" + (i + 1) + "/" + total + "|"
                        + encoded.substring(start, end));
            }
            showDlnaDiagnosticsQrPages(pages);
        } catch (Exception e) {
            Log.e(TAG, "Could not create DLNA diagnostics QR", e);
            Toast.makeText(this, "تعذر إنشاء QR للتشخيص", Toast.LENGTH_LONG).show();
        }
    }

    private void showDlnaDiagnosticsQrPages(java.util.ArrayList<String> pages) {
        final int[] group = {0};
        final int perScreen = 4;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(6), dp(4), dp(6), dp(4));
        panel.setBackgroundColor(Color.WHITE);

        TextView instructions = new TextView(this);
        instructions.setTextColor(Color.rgb(25, 40, 55));
        instructions.setTextSize(14);
        instructions.setGravity(Gravity.CENTER);
        instructions.setText("صوّر الرموز الأربعة معًا في صورة واحدة، ثم اضغط التالي");
        panel.addView(instructions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout[] rows = new LinearLayout[2];
        ImageView[] qrImages = new ImageView[4];
        TextView[] labels = new TextView[4];
        for (int r = 0; r < 2; r++) {
            rows[r] = new LinearLayout(this);
            rows[r].setOrientation(LinearLayout.HORIZONTAL);
            rows[r].setGravity(Gravity.CENTER);
            panel.addView(rows[r], new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        for (int i = 0; i < 4; i++) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(3), dp(2), dp(3), dp(2));
            qrImages[i] = new ImageView(this);
            qrImages[i].setScaleType(ImageView.ScaleType.FIT_CENTER);
            qrImages[i].setBackgroundColor(Color.WHITE);
            cell.addView(qrImages[i], new LinearLayout.LayoutParams(dp(148), dp(148)));
            labels[i] = new TextView(this);
            labels[i].setTextColor(Color.DKGRAY);
            labels[i].setTextSize(11);
            labels[i].setGravity(Gravity.CENTER);
            cell.addView(labels[i]);
            rows[i / 2].addView(cell, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        TextView groupLabel = new TextView(this);
        groupLabel.setTextColor(Color.DKGRAY);
        groupLabel.setTextSize(13);
        groupLabel.setGravity(Gravity.CENTER);
        panel.addView(groupLabel);

        LinearLayout navigation = new LinearLayout(this);
        navigation.setGravity(Gravity.CENTER);
        Button previous = new Button(this);
        previous.setText("السابق");
        Button next = new Button(this);
        next.setText("التالي");
        navigation.addView(previous);
        navigation.addView(next);
        panel.addView(navigation);

        final AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("QR تشخيص Web Video Caster")
                .setView(panel)
                .setNegativeButton("إغلاق", null)
                .create();

        Runnable renderGroup = () -> {
            int first = group[0] * perScreen;
            int last = Math.min(pages.size(), first + perScreen);
            for (int i = 0; i < 4; i++) {
                int index = first + i;
                if (index < last) {
                    try {
                        String payload = pages.get(index);
                        java.util.Map<com.google.zxing.EncodeHintType, Object> hints =
                                new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
                        hints.put(com.google.zxing.EncodeHintType.MARGIN, 2);
                        hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION,
                                com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M);
                        com.google.zxing.common.BitMatrix matrix =
                                new com.google.zxing.qrcode.QRCodeWriter().encode(
                                        payload, com.google.zxing.BarcodeFormat.QR_CODE, 420, 420, hints);
                        Bitmap bitmap = Bitmap.createBitmap(420, 420, Bitmap.Config.RGB_565);
                        for (int y = 0; y < 420; y++) {
                            for (int x = 0; x < 420; x++) {
                                bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                            }
                        }
                        qrImages[i].setImageBitmap(bitmap);
                        qrImages[i].setVisibility(View.VISIBLE);
                        labels[i].setText("QR " + (index + 1));
                        labels[i].setVisibility(View.VISIBLE);
                    } catch (Exception e) {
                        Log.e(TAG, "QR tile render failed", e);
                        qrImages[i].setImageDrawable(null);
                        labels[i].setText("خطأ في QR " + (index + 1));
                    }
                } else {
                    qrImages[i].setImageDrawable(null);
                    qrImages[i].setVisibility(View.INVISIBLE);
                    labels[i].setVisibility(View.INVISIBLE);
                }
            }
            groupLabel.setText("المجموعة " + (group[0] + 1) + " من "
                    + ((pages.size() + perScreen - 1) / perScreen)
                    + " — الرموز " + (first + 1) + " إلى " + last
                    + " من " + pages.size());
            previous.setEnabled(group[0] > 0);
            next.setEnabled(last < pages.size());
        };
        previous.setOnClickListener(v -> {
            if (group[0] > 0) { group[0]--; renderGroup.run(); }
        });
        next.setOnClickListener(v -> {
            if ((group[0] + 1) * perScreen < pages.size()) {
                group[0]++;
                renderGroup.run();
            }
        });
        dialog.setOnShowListener(d -> renderGroup.run());
        dialog.show();
    }

    private void showConnectionDiagnostics() {
        // استخدم نفس دالة IP الخاصة بالشاشة والإعلان حتى لا تختلف العناوين.
        String ip = getCurrentIpAddress();
        if (ip == null || ip.trim().isEmpty()) ip = "غير معروف";

        int port = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                .getInt("receiver_port", 8081);

        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean networkConnected = false;
        if (cm != null) {
            Network[] networks = cm.getAllNetworks();
            for (Network network : networks) {
                android.net.NetworkCapabilities caps =
                        cm.getNetworkCapabilities(network);
                if (caps != null
                        && !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)
                        && (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                        || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET))) {
                    networkConnected = true;
                    break;
                }
            }
        }

        android.content.SharedPreferences tlsDiagnostics =
                getSharedPreferences("ReceiverTlsDiagnostics", MODE_PRIVATE);
        String lastTlsResult = tlsDiagnostics.getString("last_tls_result", "لم تُسجل محاولة TLS بعد");
        long lastTlsTime = tlsDiagnostics.getLong("last_tls_time", 0L);
        String tlsTime = lastTlsTime > 0
                ? new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                        .format(new java.util.Date(lastTlsTime))
                : "غير متاح";
        String details = "عنوان IP: " + ip + "\nبورت الاستقبال: " + port
                + "\nالشبكة: " + (networkConnected ? "متصل" : "غير متصل أو لم تُكتشف")
                + "\nإصدار أندرويد: " + android.os.Build.VERSION.RELEASE
                + "\nالجهاز: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + "\n\nآخر نتيجة لاتصال TLS (" + tlsTime + "):\n" + lastTlsResult
                + "\n\nلو أبو عزت كاست مش بيتصل، انسخ التشخيص بعد محاولة الربط وأرسله للمطور.";
        newReceiverDialogBuilder().setTitle("تشخيص الاتصال")
                .setMessage(details)
                .setPositiveButton("نسخ المعلومات", (d,w) -> {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Receiver diagnostics", details));
                        Toast.makeText(this, "تم نسخ معلومات التشخيص", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إغلاق", null).show();
    }

    private void showExtractorSettings() {
        android.content.SharedPreferences settings =
                getSharedPreferences("receiver_settings", MODE_PRIVATE);
        final int dialogNavy = Color.rgb(8, 15, 29);
        final int dialogSurface = Color.rgb(17, 29, 48);
        final int dialogWhite = Color.rgb(244, 248, 255);
        final int dialogMuted = Color.rgb(169, 185, 204);
        final int dialogGold = Color.rgb(242, 190, 76);

        EditText field = new EditText(this);
        field.setSingleLine(false);
        field.setMinLines(2);
        field.setTextColor(dialogWhite);
        field.setHintTextColor(dialogMuted);
        field.setHighlightColor(Color.rgb(70, 105, 150));
        field.setBackgroundTintList(android.content.res.ColorStateList.valueOf(dialogGold));
        field.setPadding(dp(10), dp(8), dp(10), dp(8));
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        field.setHint("https://cobalt-one.example/\nhttps://cobalt-two.example/");
        field.setText(settings.getString("cobalt_endpoint", ""));

        android.widget.CheckBox cobalt = new android.widget.CheckBox(this);
        cobalt.setText("تشغيل محركات Cobalt (كل الخوادم بالتوازي)");
        android.widget.CheckBox page = new android.widget.CheckBox(this);
        page.setText("تشغيل تحليل الصفحة ونوع المحتوى");
        android.widget.CheckBox social = new android.widget.CheckBox(this);
        social.setText("تشغيل المحرك المتخصص للمنصات الاجتماعية");
        android.widget.CheckBox[] engineOptions = {cobalt, page, social};
        String[] engineKeys = {"receiver_engine_cobalt", "receiver_engine_page", "receiver_engine_social"};
        for (int i = 0; i < engineOptions.length; i++) {
            android.widget.CheckBox option = engineOptions[i];
            option.setTextColor(dialogWhite);
            option.setTextSize(15);
            option.setMinHeight(dp(48));
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(dialogGold));
            option.setChecked(settings.getBoolean(engineKeys[i], true));
        }

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        panel.setPadding(pad, pad / 2, pad, 0);
        panel.setBackgroundColor(dialogSurface);
        TextView help = new TextView(this);
        help.setText("فعّل أو أوقف كل محرك بشكل مستقل. المحركات المفعّلة تعمل بالتوازي، وتُختار أفضل نتيجة متاحة. أضف خوادم Cobalt تملكها أو لديك إذن باستخدامها، كل عنوان في سطر منفصل.");
        help.setTextColor(dialogMuted);
        help.setTextSize(13);
        help.setLineSpacing(dp(2), 1f);
        panel.addView(help);
        panel.addView(cobalt);
        panel.addView(page);
        panel.addView(social);
        panel.addView(field);

        AlertDialog dialog = newReceiverDialogBuilder().setTitle("إعدادات محركات استخراج الفيديو")
                .setView(panel)
                .setNeutralButton("مسح خوادم Cobalt", (d,w) ->
                        settings.edit().remove("cobalt_endpoint").apply())
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", (d,w) -> {
                    String endpoint = field.getText().toString().trim();
                    String[] endpoints = endpoint.isEmpty() ? new String[0] : endpoint.split("[,;\\s]+");
                    for (String candidate : endpoints) {
                        Uri u = Uri.parse(candidate);
                        String scheme = u.getScheme();
                        if (u.getHost() == null || !("https".equalsIgnoreCase(scheme)
                                || "http".equalsIgnoreCase(scheme))) {
                            Toast.makeText(this, "عنوان غير صحيح: " + candidate, Toast.LENGTH_LONG).show();
                            return;
                        }
                    }
                    settings.edit()
                            .putString("cobalt_endpoint", String.join("\n", endpoints))
                            .putBoolean("receiver_engine_cobalt", cobalt.isChecked())
                            .putBoolean("receiver_engine_page", page.isChecked())
                            .putBoolean("receiver_engine_social", social.isChecked())
                            .apply();
                    Toast.makeText(this, "تم حفظ إعدادات المحركات", Toast.LENGTH_SHORT).show();
                }).create();
        dialog.setOnShowListener(ignored -> {
            int titleId = getResources().getIdentifier("alertTitle", "id", "android");
            TextView title = titleId != 0 ? dialog.findViewById(titleId) : null;
            if (title != null) title.setTextColor(dialogGold);
            int[] buttonIds = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL};
            for (int buttonId : buttonIds) {
                Button button = dialog.getButton(buttonId);
                if (button != null) button.setTextColor(dialogGold);
            }
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(dialogNavy));
            }
        });
        dialog.show();
    }

    private void showReceiverPortSettings() {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        field.setText(String.valueOf(getSharedPreferences("receiver_settings", MODE_PRIVATE).getInt("receiver_port", 8081)));
        newReceiverDialogBuilder().setTitle("إعدادات الاستقبال")
                .setMessage("غيّر البورت عند الحاجة فقط. يجب أن يكون نفس الرقم مضبوطًا في تطبيق أبو عزت كاست.")
                .setView(field).setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ وإعادة التشغيل", (d,w) -> {
                    int port;
                    try { port = Integer.parseInt(field.getText().toString().trim()); } catch (Exception e) { port = -1; }
                    if (port < 1024 || port > 65535) {
                        Toast.makeText(this, "اختَر بورتًا بين 1024 و65535", Toast.LENGTH_LONG).show();
                        return;
                    }
                    getSharedPreferences("receiver_settings", MODE_PRIVATE).edit().putInt("receiver_port", port).apply();
                    stopService(new android.content.Intent(this, ReceiverServerService.class));
                    new Handler(Looper.getMainLooper()).postDelayed(this::startReceiverService, 500L);
                    Toast.makeText(this, "تم حفظ البورت وإعادة تشغيل الخدمة. اضبط نفس الرقم في أبو عزت كاست.", Toast.LENGTH_LONG).show();
                }).show();
    }

    private void checkReceiverUpdate() {
        new AppUpdater(this).checkForUpdate(true);
    }



    private void startReceiverService() {
        android.content.Intent serviceIntent = new android.content.Intent(this, ReceiverServerService.class);
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Unable to start background receiver service", e);
            Toast.makeText(this, "تعذّر تشغيل الاستقبال بالخلفية. افتح التطبيق مرة أخرى.", Toast.LENGTH_LONG).show();
        }
    }

    // Read the media resource MIME type advertised by Web Video Caster in DIDL-Lite.
    // This lets extension-less HLS/DASH endpoints select the right Media3 parser.
    private String extractDlnaMimeType(String metadata) {
        if (metadata == null || metadata.trim().isEmpty()) return "";
        try {
            org.xmlpull.v1.XmlPullParser parser =
                    org.xmlpull.v1.XmlPullParserFactory.newInstance().newPullParser();
            parser.setInput(new java.io.StringReader(metadata));
            while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (parser.getEventType() != org.xmlpull.v1.XmlPullParser.START_TAG
                        || !"res".equalsIgnoreCase(parser.getName())) continue;
                String protocolInfo = parser.getAttributeValue(null, "protocolInfo");
                if (protocolInfo == null) continue;
                String[] fields = protocolInfo.split(":", 4);
                if (fields.length < 3) continue;
                String mime = fields[2].trim().toLowerCase(Locale.ROOT);
                if (mime.matches("[a-z0-9.+-]+/[a-z0-9.+-]+")) return mime;
            }
        } catch (Exception malformedMetadata) {
            Log.w(TAG, "Could not read MIME type from DLNA resource metadata");
        }
        return "";
    }

    // Extract the actual media resource advertised by a DLNA controller.
    // Never use an arbitrary HTML/page URL as media; caller validates its type.
    private String extractDlnaResourceUrl(String metadata) {
        if (metadata == null || metadata.trim().isEmpty()) return "";
        try {
            org.xmlpull.v1.XmlPullParser parser =
                    org.xmlpull.v1.XmlPullParserFactory.newInstance().newPullParser();
            parser.setInput(new java.io.StringReader(metadata));
            while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (parser.getEventType() != org.xmlpull.v1.XmlPullParser.START_TAG
                        || !"res".equalsIgnoreCase(parser.getName())) continue;
                String value = parser.nextText();
                if (value == null) continue;
                String candidate = value.trim();
                if (isHttpUrl(candidate)) return candidate;
            }
        } catch (Exception malformedMetadata) {
            Log.w(TAG, "Could not read media resource URL from DLNA metadata");
        }
        return "";
    }

    // Log only DLNA metadata structure; never log values that may contain credentials.
    private String summarizeDlnaMetadataShape(String metadata) {
        if (metadata == null || metadata.trim().isEmpty()) return "empty";
        java.util.LinkedHashSet<String> tags = new java.util.LinkedHashSet<>();
        java.util.LinkedHashSet<String> attributes = new java.util.LinkedHashSet<>();
        java.util.regex.Matcher tagMatcher = java.util.regex.Pattern
                .compile("<\\s*/?\\s*([A-Za-z_][A-Za-z0-9_.:-]*)").matcher(metadata);
        while (tagMatcher.find() && tags.size() < 24) {
            tags.add(tagMatcher.group(1).toLowerCase(Locale.ROOT));
        }
        java.util.regex.Matcher attributeMatcher = java.util.regex.Pattern
                .compile("\\s([A-Za-z_][A-Za-z0-9_.:-]*)\\s*=").matcher(metadata);
        while (attributeMatcher.find() && attributes.size() < 24) {
            attributes.add(attributeMatcher.group(1).toLowerCase(Locale.ROOT));
        }
        String trimmed = metadata.trim();
        boolean jsonLike = trimmed.startsWith("{") || trimmed.startsWith("[");
        return "tags=" + tags + ", attributes=" + attributes
                + ", cdata=" + metadata.contains("<![CDATA[")
                + ", escapedXml=" + metadata.contains("&lt;")
                + ", jsonLike=" + jsonLike;
    }

    // Report URL structure only; never persist query strings, credentials, or signed tokens.
    private String summarizeSafeIncomingUrl(String value) {
        if (value == null || value.trim().isEmpty()) return "empty";
        try {
            Uri uri = Uri.parse(value.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme();
            String host = uri.getHost() == null ? "" : uri.getHost();
            String path = uri.getPath() == null ? "" : uri.getPath();
            int port = uri.getPort();
            return "scheme=" + scheme + ", host=" + host + ", port=" + port
                    + ", path=" + path + ", queryPresent=" + (uri.getQuery() != null)
                    + ", chars=" + value.length();
        } catch (Exception ignored) {
            return "unparseable, chars=" + value.length();
        }
    }

    // Support web links shared directly to Receiver in addition to links sent over port 8081.
    private String summarizeIncomingIntentShape(android.content.Intent intent) {
        if (intent == null) return "intent=none";
        StringBuilder out = new StringBuilder();
        String action = intent.getAction();
        out.append("action=").append(action == null ? "unknown" : action);
        android.os.Bundle extras = intent.getExtras();
        if (extras != null) {
            java.util.ArrayList<String> shapes = new java.util.ArrayList<>();
            for (String key : extras.keySet()) {
                if (shapes.size() >= 24) break;
                Object value = extras.get(key);
                String safeKey = key == null ? "unknown" : key.replaceAll("[^A-Za-z0-9_.-]", "");
                String type = value == null ? "null"
                        : value instanceof android.os.Bundle ? "bundle"
                        : value instanceof android.net.Uri ? "uri"
                        : value instanceof CharSequence ? "text"
                        : value instanceof java.util.Map ? "map"
                        : value.getClass().getSimpleName();
                shapes.add(safeKey + ":" + type);
                if (value instanceof android.os.Bundle
                        && (safeKey.toLowerCase(Locale.ROOT).contains("header")
                        || safeKey.toLowerCase(Locale.ROOT).contains("request"))) {
                    android.os.Bundle nested = (android.os.Bundle) value;
                    java.util.Iterator<String> it = nested.keySet().iterator();
                    int nestedCount = 0;
                    while (it.hasNext() && nestedCount++ < 12 && shapes.size() < 32) {
                        String nestedKey = it.next();
                        shapes.add("header-key:" + (nestedKey == null ? "unknown"
                                : nestedKey.replaceAll("[^A-Za-z0-9_.-]", "")));
                    }
                }
            }
            out.append("; extras={").append(android.text.TextUtils.join(",", shapes)).append("}");
        } else {
            out.append("; extras=none");
        }
        android.content.ClipData clip = intent.getClipData();
        if (clip != null) {
            out.append("; clip-items=").append(clip.getItemCount());
            android.content.ClipDescription description = clip.getDescription();
            if (description != null) {
                java.util.ArrayList<String> mimeTypes = new java.util.ArrayList<>();
                for (int i = 0; i < description.getMimeTypeCount() && i < 6; i++) {
                    mimeTypes.add(description.getMimeType(i));
                }
                out.append("; clip-mime={").append(android.text.TextUtils.join(",", mimeTypes)).append("}");
            }
        } else {
            out.append("; clip=none");
        }
        if (out.length() > 1800) return out.substring(0, 1800);
        return out.toString();
    }

    /**
     * Web Video Caster and other UPnP controllers may carry origin credentials
     * inside CurrentURIMetaData instead of HTTP headers on the SOAP request.
     * Extract only an explicit allow-list; never forward arbitrary metadata fields.
     */
    private java.util.Map<String, String> extractDlnaRequestHeaders(String metadata) {
        java.util.Map<String, String> result = new java.util.LinkedHashMap<>();
        if (metadata == null || metadata.trim().isEmpty()) return result;
        java.util.Set<String> allowed = new java.util.HashSet<>(java.util.Arrays.asList(
                "user-agent", "referer", "origin", "accept", "accept-language", "cookie"));
        try {
            org.xmlpull.v1.XmlPullParserFactory factory =
                    org.xmlpull.v1.XmlPullParserFactory.newInstance();
            org.xmlpull.v1.XmlPullParser parser = factory.newPullParser();
            parser.setInput(new java.io.StringReader(metadata));
            String activeHeader = null;
            StringBuilder value = new StringBuilder();
            int event;
            while ((event = parser.next()) != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (event == org.xmlpull.v1.XmlPullParser.START_TAG) {
                    String tag = parser.getName() == null ? ""
                            : parser.getName().toLowerCase(Locale.ROOT);
                    if (allowed.contains(tag)) {
                        activeHeader = tag;
                        value.setLength(0);
                    } else if ("header".equals(tag) || "http-header".equals(tag)
                            || "httpheader".equals(tag)) {
                        String name = parser.getAttributeValue(null, "name");
                        if (name == null) name = parser.getAttributeValue(null, "key");
                        if (name == null) name = parser.getAttributeValue(null, "header");
                        String normalized = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
                        String inline = parser.getAttributeValue(null, "value");
                        if (allowed.contains(normalized) && inline != null && !inline.trim().isEmpty()) {
                            putSafeDlnaHeader(result, normalized, inline);
                            activeHeader = null;
                        } else if (allowed.contains(normalized)) {
                            activeHeader = normalized;
                            value.setLength(0);
                        }
                    }
                } else if ((event == org.xmlpull.v1.XmlPullParser.TEXT
                        || event == org.xmlpull.v1.XmlPullParser.CDSECT) && activeHeader != null) {
                    value.append(parser.getText() == null ? "" : parser.getText());
                } else if (event == org.xmlpull.v1.XmlPullParser.END_TAG && activeHeader != null) {
                    String closing = parser.getName() == null ? ""
                            : parser.getName().toLowerCase(Locale.ROOT);
                    if (closing.equals(activeHeader) || "header".equals(closing)
                            || "http-header".equals(closing) || "httpheader".equals(closing)) {
                        putSafeDlnaHeader(result, activeHeader, value.toString());
                        activeHeader = null;
                        value.setLength(0);
                    }
                }
            }
        } catch (Exception malformedMetadata) {
            Log.w(TAG, "Could not parse optional DLNA request headers from metadata");
        }
        return result;
    }

    private void putSafeDlnaHeader(java.util.Map<String, String> target,
                                   String name, String rawValue) {
        if (target == null || name == null || rawValue == null) return;
        String key = name.trim().toLowerCase(Locale.ROOT);
        String value = rawValue.trim();
        int maxLength = "cookie".equals(key) ? 8192 : 2048;
        if (value.isEmpty() || value.length() > maxLength
                || value.contains("\r") || value.contains("\n")) return;
        target.put(key, value);
    }

    private boolean isFreshConfirmedPlaybackActive() {
        SharedPreferences state = getSharedPreferences("AboEzzatReceiverState", MODE_PRIVATE);
        long updated = state.getLong("media_state_updated_at", 0L);
        long age = System.currentTimeMillis() - updated;
        String type = state.getString("media_type", "none");
        return state.getBoolean("media_active", false) && updated > 0L
                && age >= -5000L && age <= 60000L
                && ("video".equals(type) || "audio".equals(type) || "image".equals(type));
    }

    private void updateManagedQueueNextButton() {
        if (managedQueueNextButton == null) return;
        boolean hasNext = managedQueueActive && managedPlaybackQueueIndex >= 0
                && managedPlaybackQueueIndex < managedPlaybackQueue.size() - 1;
        managedQueueNextButton.setVisibility(hasNext ? View.VISIBLE : View.GONE);
        managedQueueNextButton.setEnabled(hasNext);
        managedQueueNextButton.setAlpha(hasNext ? 1.0f : 0.45f);
    }

    private void cancelManagedPlaybackQueue() {
        managedQueueHandler.removeCallbacksAndMessages(null);
        managedQueueSessionId++;
        int keepCurrentPreload = managedPlaybackQueueIndex;
        if (managedQueuePreloadManager != null) clearFutureManagedQueuePreloads(keepCurrentPreload);
        managedQueueActive = false;
        managedQueueItemAdvanced = false;
        managedQueueCurrentItemStarted = false;
        managedQueueExpectedPlayerUrl = "";
        managedPlaybackQueue.clear();
        managedPlaybackQueueIndex = -1;
        managedQueuePreloadTargetIndex = -1;
        updateManagedQueueNextButton();
    }

    private void ensureManagedQueuePreloadManager(boolean audioMode) {
        if (managedQueuePreloadManager != null && managedQueuePreloadManagerBuilder != null) return;
        DefaultLoadControl.Builder loadControlBuilder = new DefaultLoadControl.Builder();
        if (audioMode) {
            loadControlBuilder.setBufferDurationsMs(25000, 60000, 5000, 8000);
        } else {
            // Keep the existing playback thresholds; the preload player has its own strict memory cap.
            loadControlBuilder.setBufferDurationsMs(30000, 120000, 5000, 15000);
        }
        loadControlBuilder.setPlayerTargetBufferBytes("preload", 512 * 1024);
        managedQueuePreloadLoadControl = loadControlBuilder.build();

        androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl<Integer,
                androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus> targetControl =
                index -> {
                    SharedPreferences settings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
                    if (!settings.getBoolean("gapless_preload_enabled", true)
                            || index == null || index != managedQueuePreloadTargetIndex) return null;
                    long durationMs = settings.getLong("gapless_preload_duration_ms", 1500L);
                    if (settings.getBoolean("data_saver_enabled", false)) {
                        durationMs = Math.min(durationMs, 750L);
                    }
                    durationMs = Math.max(500L, Math.min(durationMs, 3000L));
                    return androidx.media3.exoplayer.source.preload.DefaultPreloadManager.PreloadStatus
                            .specifiedRangeLoaded(durationMs);
                };

        managedQueueTrackSelectors.clear();
        managedQueuePreloadManagerBuilder =
                new androidx.media3.exoplayer.source.preload.DefaultPreloadManager.Builder(this, targetControl);
        managedQueuePreloadManagerBuilder.setLoadControl(managedQueuePreloadLoadControl);
        managedQueuePreloadManagerBuilder.setTrackSelectorFactory(context -> {
            androidx.media3.exoplayer.trackselection.DefaultTrackSelector selector =
                    new androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context);
            managedQueueTrackSelectors.add(selector);
            SharedPreferences settings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
            if (settings.getBoolean("data_saver_enabled", false)) {
                int cap = settings.getInt("data_saver_max_video_height", 480);
                if (cap < 144 || cap > 4320) cap = 480;
                selector.setParameters(selector.buildUponParameters()
                        .setMaxVideoSize(Integer.MAX_VALUE, cap).build());
            }
            return selector;
        });
        managedQueuePreloadManager = managedQueuePreloadManagerBuilder.build();
    }

    private ExoPlayer createReceiverPlayer(boolean audioMode) {
        ensureManagedQueuePreloadManager(audioMode);
        // Fire TV devices can take longer to advance the first decoded frame than
        // newer phones. Enable decoder fallback and avoid the overly aggressive
        // default 10-second "ready but no playback progress" timeout.
        ExoPlayer.Builder playerBuilder = new ExoPlayer.Builder(this)
                .setLoadControl(managedQueuePreloadLoadControl)
                .setRenderersFactory(new androidx.media3.exoplayer.DefaultRenderersFactory(this)
                        .setEnableDecoderFallback(true))
                .setStuckPlayingDetectionTimeoutMs(30000);
        ExoPlayer created = managedQueuePreloadManagerBuilder.buildExoPlayer(playerBuilder);
        created.addAnalyticsListener(new androidx.media3.exoplayer.analytics.AnalyticsListener() {
            @Override
            public void onVideoDecoderInitialized(EventTime eventTime, String decoderName,
                    long initializedTimestampMs, long initializationDurationMs) {
                lastDecoderDiagnostic = "Video decoder initialized: " + decoderName
                        + ", initMs=" + initializationDurationMs;
                Log.i(TAG, lastDecoderDiagnostic);
            }

            @Override
            public void onAudioDecoderInitialized(EventTime eventTime, String decoderName,
                    long initializedTimestampMs, long initializationDurationMs) {
                lastDecoderDiagnostic = "Audio decoder initialized: " + decoderName
                        + ", initMs=" + initializationDurationMs;
                Log.i(TAG, lastDecoderDiagnostic);
            }

            @Override
            public void onVideoCodecError(EventTime eventTime, Exception error) {
                lastDecoderDiagnostic = "Video decoder error: " + error.getClass().getName()
                        + ": " + String.valueOf(error.getMessage());
                Log.e(TAG, lastDecoderDiagnostic, error);
            }

            @Override
            public void onAudioCodecError(EventTime eventTime, Exception error) {
                lastDecoderDiagnostic = "Audio decoder error: " + error.getClass().getName()
                        + ": " + String.valueOf(error.getMessage());
                Log.e(TAG, lastDecoderDiagnostic, error);
            }

            @Override
            public void onRenderedFirstFrame(EventTime eventTime, Object output,
                    long renderTimeMs) {
                lastDecoderDiagnostic = "First frame rendered: renderTimeMs=" + renderTimeMs
                        + ", output=" + (output == null ? "null" : output.getClass().getSimpleName());
                Log.i(TAG, lastDecoderDiagnostic);
            }

            @Override
            public void onDroppedVideoFrames(EventTime eventTime, int droppedFrames,
                    long elapsedMs) {
                lastDecoderDiagnostic = "Dropped video frames=" + droppedFrames
                        + ", elapsedMs=" + elapsedMs;
                Log.w(TAG, lastDecoderDiagnostic);
            }
        });
        refreshManagedQueuePreloadSources();
        return created;
    }

    private java.util.Map<String, String> getManagedQueueItemHeaders(JSONObject item) {
        java.util.Map<String, String> headers = new java.util.LinkedHashMap<>();
        if (item == null) return headers;
        JSONObject headerJson = item.optJSONObject("headers");
        if (headerJson == null) return headers;
        java.util.Iterator<String> keys = headerJson.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            String value = headerJson.optString(key, "");
            if (!value.isEmpty() && value.length() <= ("cookie".equalsIgnoreCase(key) ? 8192 : 2048)
                    && !value.contains("\r") && !value.contains("\n")) {
                headers.put(key, value);
            }
        }
        return headers;
    }

    // Keep Media3's request identity aligned with the extractor for signed YouTube CDN URLs.
    private void applyYouTubePlaybackDefaults(java.util.Map<String, String> headers, String mediaUrl) {
        if (headers == null || mediaUrl == null) return;
        try {
            String host = Uri.parse(mediaUrl).getHost();
            if (host == null || !(host.equalsIgnoreCase("googlevideo.com")
                    || host.toLowerCase(Locale.ROOT).endsWith(".googlevideo.com"))) return;
            boolean hasUserAgent = false, hasReferer = false;
            for (String key : headers.keySet()) {
                hasUserAgent |= "user-agent".equalsIgnoreCase(key);
                hasReferer |= "referer".equalsIgnoreCase(key);
            }
            if (!hasUserAgent) {
                String agent = YoutubeDirectExtractor.getStreamUserAgent();
                if (agent == null || agent.trim().isEmpty()) {
                    agent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";
                }
                headers.put("User-Agent", agent);
            }
            if (!hasReferer) headers.put("Referer", "https://www.youtube.com/");
        } catch (Exception ignored) { }
    }

    private MediaItem createManagedQueuePreloadMediaItem(String mediaUrl, JSONObject queueItem) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(mediaUrl);
        String mime = queueItem == null ? "" : queueItem.optString("mime", "").trim();
        if (mime.startsWith("video/") || mime.startsWith("audio/")) {
            builder.setMimeType(mime);
        } else {
            applyKnownPlaylistMimeType(builder, mediaUrl);
        }
        builder.setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(8000L).build());
        return builder.build();
    }

    private DefaultMediaSourceFactory createManagedQueuePreloadFactory(
            java.util.Map<String, String> requestHeaders, String mediaUrl) {
        if (isPhoneLocalMediaUrl(mediaUrl)) {
            try {
                String mediaHost = Uri.parse(mediaUrl).getHost();
                OkHttpClient pinnedMediaClient = createPinnedCastMediaClient(mediaHost);
                androidx.media3.datasource.DataSource.Factory pinnedFactory =
                        new DefaultDataSource.Factory(this, new OkHttpDataSource.Factory(pinnedMediaClient));
                return new DefaultMediaSourceFactory(pinnedFactory);
            } catch (Exception pinError) {
                Log.w(TAG, "Skipping local media preload because TLS pin setup failed", pinError);
                throw new IllegalStateException("Local media preload certificate verification failed", pinError);
            }
        }
        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(20000)
                .setReadTimeoutMs(60000);
        java.util.Map<String, String> safe = new java.util.LinkedHashMap<>();
        if (requestHeaders != null) {
            for (java.util.Map.Entry<String, String> entry : requestHeaders.entrySet()) {
                String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
                if (("user-agent".equals(key) || "referer".equals(key) || "origin".equals(key)
                        || "accept".equals(key) || "accept-language".equals(key) || "cookie".equals(key)
                        || "sec-fetch-site".equals(key) || "sec-fetch-mode".equals(key)
                        || "sec-fetch-dest".equals(key) || "sec-ch-ua".equals(key)
                        || "sec-ch-ua-mobile".equals(key) || "sec-ch-ua-platform".equals(key)
                        || "priority".equals(key))
                        && entry.getValue() != null
                        && entry.getValue().length() <= ("cookie".equals(key) ? 8192 : 2048)
                        && !entry.getValue().contains("\r") && !entry.getValue().contains("\n")) {
                    safe.put(entry.getKey(), entry.getValue());
                }
            }
        }
        if (isHlsMediaUrl(mediaUrl)) {
            boolean hasUserAgent = false, hasAccept = false;
            for (String key : safe.keySet()) {
                hasUserAgent |= "user-agent".equalsIgnoreCase(key);
                hasAccept |= "accept".equalsIgnoreCase(key);
            }
            if (!hasUserAgent) safe.put("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36");
            if (!hasAccept) safe.put("Accept", "*/*");
        }
        applyYouTubePlaybackDefaults(safe, mediaUrl);
        httpFactory.setDefaultRequestProperties(safe);
        androidx.media3.datasource.DataSource.Factory dataSourceFactory =
                new DefaultDataSource.Factory(this, httpFactory);
        return new DefaultMediaSourceFactory(dataSourceFactory);
    }

    private void clearFutureManagedQueuePreloads(int keepIndex) {
        if (managedQueuePreloadManager == null) return;
        java.util.ArrayList<Integer> removeIndexes = new java.util.ArrayList<>();
        for (Integer index : managedQueuePreloadIndexes) {
            if (index != null && index != keepIndex) removeIndexes.add(index);
        }
        for (Integer index : removeIndexes) {
            MediaItem mediaItem = managedQueuePreloadItems.remove(index);
            if (mediaItem != null) managedQueuePreloadManager.remove(mediaItem);
            managedQueuePreloadIndexes.remove(index);
        }
        java.util.ArrayList<Integer> removeImageIndexes = new java.util.ArrayList<>();
        for (Integer index : managedQueuePreloadedImages.keySet()) {
            if (index != null && index != keepIndex) removeImageIndexes.add(index);
        }
        for (Integer index : removeImageIndexes) {
            Bitmap bitmap = managedQueuePreloadedImages.remove(index);
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
        managedQueuePreloadTargetIndex = -1;
        if (managedQueuePreloadManager.getSourceCount() > 0) {
            managedQueuePreloadManager.setCurrentPlayingIndex(Math.max(0, keepIndex));
        }
    }

    private void refreshManagedQueuePreloadSources() {
        if (!managedQueueActive) return;
        SharedPreferences settings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        if (!settings.getBoolean("gapless_preload_enabled", true)) {
            if (managedQueuePreloadManager != null) {
                clearFutureManagedQueuePreloads(managedQueueActive ? managedPlaybackQueueIndex : -1);
            }
            return;
        }
        if (managedQueuePreloadManager == null) {
            boolean audioOverlay = managedPlaybackQueueIndex >= 0
                    && managedPlaybackQueueIndex < managedPlaybackQueue.size()
                    && isImageUrl(managedPlaybackQueue.get(managedPlaybackQueueIndex).optString("url", ""))
                    && !managedPlaybackQueue.get(managedPlaybackQueueIndex).optString("audio", "").isEmpty();
            ensureManagedQueuePreloadManager(audioOverlay);
        }
        for (int index = 0; index < managedPlaybackQueue.size(); index++) {
            if (managedQueuePreloadIndexes.contains(index)) continue;
            JSONObject item = managedPlaybackQueue.get(index);
            String videoUrl = item.optString("url", "").trim();
            String audioUrl = item.optString("audio", "").trim();
            String targetUrl = videoUrl;
            if (targetUrl.isEmpty() || isImageUrl(targetUrl)) targetUrl = audioUrl;
            boolean phoneLocalMedia = isPhoneLocalMediaUrl(targetUrl);
            if (!isHttpUrl(targetUrl) || isImageUrl(targetUrl)
                    || (isCastMediaPortUrl(targetUrl) && !phoneLocalMedia)
                    || (!phoneLocalMedia && !isDirectStreamUrl(targetUrl))
                    || isTikTokLiveCdnVideoUrl(targetUrl)) continue;
            try {
                MediaItem mediaItem = createManagedQueuePreloadMediaItem(targetUrl, item);
                if (isTikTokCdnVideoUrl(targetUrl)) continue;
                DefaultMediaSourceFactory sourceFactory =
                        createManagedQueuePreloadFactory(getManagedQueueItemHeaders(item), targetUrl);
                MediaSource source = sourceFactory.createMediaSource(mediaItem);
                // When Cast supplies separate DASH video and audio renditions, preload
                // both as one queue source so the next item does not wait for its audio
                // manifest/segments after the video preload has already completed.
                if (!videoUrl.isEmpty() && !isImageUrl(videoUrl)
                        && !audioUrl.isEmpty() && isHttpUrl(audioUrl)) {
                    MediaSource audioSource = sourceFactory.createMediaSource(
                            MediaItem.fromUri(audioUrl));
                    source = new MergingMediaSource(true, source, audioSource);
                }
                managedQueuePreloadManager.add(source, index);
                managedQueuePreloadItems.put(index, mediaItem);
                managedQueuePreloadIndexes.add(index);
            } catch (Exception preloadSetupError) {
                Log.w(TAG, "Skipping managed queue preload item " + (index + 1), preloadSetupError);
            }
        }
        updateManagedQueuePreloadTarget();
        managedQueuePreloadManager.invalidate();
    }

    private void preloadManagedQueueImage(int index, JSONObject item) {
        final long preloadSession = managedQueueSessionId;
        final String preloadKey = preloadSession + ":" + index;
        if (item == null || managedQueuePreloadedImages.containsKey(index)
                || !managedQueueImagePreloadInFlight.add(preloadKey)) return;
        String imageUrl = item.optString("url", "").trim();
        if (!isImageUrl(imageUrl) || !isHttpUrl(imageUrl)
                || (isCastMediaPortUrl(imageUrl) && !isPhoneLocalMediaUrl(imageUrl))) {
            managedQueueImagePreloadInFlight.remove(preloadKey);
            return;
        }
        java.util.Map<String, String> headers = getManagedQueueItemHeaders(item);
        managedQueueImagePreloadExecutor.execute(() -> {
            HttpURLConnection connection = null;
            Bitmap bitmap = null;
            try {
                connection = (HttpURLConnection) new URL(imageUrl).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(10000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
                configurePinnedCastMediaConnection(connection, imageUrl);
                for (java.util.Map.Entry<String, String> header : headers.entrySet()) {
                    String key = header.getKey();
                    String value = header.getValue();
                    if (key != null && value != null && !value.isEmpty()
                            && ("user-agent".equalsIgnoreCase(key) || "referer".equalsIgnoreCase(key)
                            || "origin".equalsIgnoreCase(key) || "cookie".equalsIgnoreCase(key)
                            || "accept-language".equalsIgnoreCase(key))) {
                        connection.setRequestProperty(key, value);
                    }
                }
                connection.connect();
                int response = connection.getResponseCode();
                if (response < 200 || response >= 300) throw new java.io.IOException("HTTP " + response);
                int contentLength = connection.getContentLength();
                SharedPreferences dataSettings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
                int byteLimit = dataSettings.getBoolean("data_saver_enabled", false)
                        ? 128 * 1024 : 256 * 1024;
                if (contentLength > byteLimit) return;
                java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream(
                        Math.max(4096, contentLength > 0 ? contentLength : 8192));
                byte[] buffer = new byte[8192];
                int total = 0, read;
                try (java.io.InputStream input = connection.getInputStream()) {
                    while ((read = input.read(buffer)) != -1) {
                        total += read;
                        if (total > byteLimit) return;
                        output.write(buffer, 0, read);
                    }
                }
                byte[] bytes = output.toByteArray();
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return;
                int maxWidth = Math.min(1280, Math.max(1, getResources().getDisplayMetrics().widthPixels));
                int maxHeight = Math.min(720, Math.max(1, getResources().getDisplayMetrics().heightPixels));
                int sample = 1;
                while (bounds.outWidth > 0 && bounds.outHeight > 0
                        && (bounds.outWidth / (sample * 2) >= maxWidth
                        || bounds.outHeight / (sample * 2) >= maxHeight)) {
                    sample *= 2;
                }
                BitmapFactory.Options decode = new BitmapFactory.Options();
                decode.inSampleSize = sample;
                decode.inPreferredConfig = Bitmap.Config.ARGB_8888;
                bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, decode);
            } catch (Exception preloadError) {
                Log.d(TAG, "Skipping small image preload for queue item " + (index + 1));
            } finally {
                if (connection != null) connection.disconnect();
                managedQueueImagePreloadInFlight.remove(preloadKey);
            }
            final Bitmap result = bitmap;
            if (result == null) return;
            runOnUiThread(() -> {
                SharedPreferences settings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
                if (isFinishing() || isDestroyed() || preloadSession != managedQueueSessionId
                        || !managedQueueActive || !settings.getBoolean("gapless_preload_enabled", true)
                        || managedPlaybackQueueIndex + 1 != index) {
                    if (!result.isRecycled()) result.recycle();
                    return;
                }
                Bitmap previous = managedQueuePreloadedImages.put(index, result);
                if (previous != null && previous != result && !previous.isRecycled()) previous.recycle();
            });
        });
    }

    private void updateManagedQueuePreloadTarget() {
        if (managedQueuePreloadManager == null) return;
        int currentIndex = managedQueueActive ? managedPlaybackQueueIndex : -1;
        java.util.ArrayList<Integer> expired = new java.util.ArrayList<>();
        for (Integer index : managedQueuePreloadIndexes) {
            if (index != null && index < currentIndex) expired.add(index);
        }
        for (Integer index : expired) {
            MediaItem expiredItem = managedQueuePreloadItems.remove(index);
            if (expiredItem != null) managedQueuePreloadManager.remove(expiredItem);
            managedQueuePreloadIndexes.remove(index);
        }
        int nextIndex = currentIndex + 1;
        int nextTarget = nextIndex >= 0 && nextIndex < managedPlaybackQueue.size()
                && managedQueuePreloadIndexes.contains(nextIndex) ? nextIndex : -1;
        managedQueuePreloadTargetIndex = nextTarget;
        if (nextIndex >= 0 && nextIndex < managedPlaybackQueue.size()) {
            JSONObject nextItem = managedPlaybackQueue.get(nextIndex);
            if (isImageUrl(nextItem.optString("url", ""))) preloadManagedQueueImage(nextIndex, nextItem);
        }
        if (managedQueuePreloadManager.getSourceCount() > 0) {
            managedQueuePreloadManager.setCurrentPlayingIndex(Math.max(0, currentIndex));
        }
    }

    private MediaSource getManagedQueuePreloadedSource(String mediaUrl) {
        if (!managedQueueActive || managedQueuePreloadManager == null
                || managedPlaybackQueueIndex < 0) return null;
        MediaItem mediaItem = managedQueuePreloadItems.get(managedPlaybackQueueIndex);
        if (mediaItem == null || mediaItem.localConfiguration == null
                || !mediaItem.localConfiguration.uri.equals(Uri.parse(mediaUrl))) return null;
        try {
            return managedQueuePreloadManager.getMediaSource(mediaItem);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void startManagedPlaybackQueue(String queueJson) {
        try {
            JSONObject payload = new JSONObject(queueJson);
            org.json.JSONArray items = payload.optJSONArray("items");
            String mode = payload.optString("mode", "replace");
            if (items == null || items.length() < 1 || items.length() > 50
                    || (!"replace".equals(mode) && !"append".equals(mode))) {
                Toast.makeText(this, "قائمة التشغيل المستلمة غير صالحة", Toast.LENGTH_LONG).show();
                return;
            }
            if (items.length() > 100) {
                Toast.makeText(this, "القائمة أكبر من الحد المسموح (100 عنصر)", Toast.LENGTH_LONG).show();
                return;
            }
            boolean appendAfterCurrentPlayback = "append".equals(mode) && !managedQueueActive;
            if ("replace".equals(mode) || appendAfterCurrentPlayback) {
                managedQueueHandler.removeCallbacksAndMessages(null);
                if ("replace".equals(mode)) {
                    imageSlideshowRunning = false;
                    imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
                    receivedImageQueue.clear();
                    receivedImageIndex = -1;
                }
                managedPlaybackQueue.clear();
                managedPlaybackQueueIndex = -1;
                clearFutureManagedQueuePreloads(-1);
                managedQueuePreloadItems.clear();
                managedQueuePreloadIndexes.clear();
                managedQueuePreloadedImages.clear();
                managedQueuePreloadTargetIndex = -1;
                if (managedQueuePreloadManager != null) managedQueuePreloadManager.reset();
                managedQueueActive = true;
                managedQueueSessionId++;
                managedQueueItemAdvanced = false;
                managedQueueCurrentItemStarted = false;
                managedQueueExpectedPlayerUrl = "";
            }
            if (managedPlaybackQueue.size() + items.length() > 100) {
                Toast.makeText(this, "القائمة أكبر من الحد المسموح (100 عنصر)", Toast.LENGTH_LONG).show();
                return;
            }
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item == null) throw new IllegalArgumentException("Invalid queue item");
                String url = item.optString("url", "");
                String audio = item.optString("audio", "");
                if ((url.isEmpty() && audio.isEmpty()) || (!url.isEmpty() && !isHttpUrl(url))
                        || (!audio.isEmpty() && !isHttpUrl(audio))) {
                    throw new IllegalArgumentException("Invalid queue media URL");
                }
                managedPlaybackQueue.add(new JSONObject(item.toString()));
            }
            updateManagedQueueNextButton();
            if (managedPlaybackQueueIndex < 0) {
                boolean alreadyWaitingForCurrent = managedQueueActive
                        && managedQueueCurrentItemStarted && !appendAfterCurrentPlayback;
                boolean waitForCurrent = alreadyWaitingForCurrent
                        || (appendAfterCurrentPlayback && isFreshConfirmedPlaybackActive());
                if (waitForCurrent) {
                    refreshManagedQueuePreloadSources();
                    if (!alreadyWaitingForCurrent) {
                        managedQueueCurrentItemStarted = true;
                        managedQueueExpectedPlayerUrl = "";
                        try {
                            if (player != null && player.getCurrentMediaItem() != null
                                    && player.getCurrentMediaItem().localConfiguration != null) {
                                managedQueueExpectedPlayerUrl = player.getCurrentMediaItem()
                                        .localConfiguration.uri.toString();
                            }
                        } catch (Exception ignored) { }
                        String currentType = getSharedPreferences("AboEzzatReceiverState", MODE_PRIVATE)
                                .getString("media_type", "none");
                        if ("image".equals(currentType) && !imageSlideshowRunning) {
                            final long session = managedQueueSessionId;
                            managedQueueHandler.postDelayed(() -> {
                                if (managedQueueActive && managedQueueSessionId == session) advanceManagedQueue();
                            }, getImageSlideshowIntervalMs());
                        }
                    }
                    Toast.makeText(this, "تمت إضافة القائمة بعد المحتوى الجاري",
                            Toast.LENGTH_SHORT).show();
                } else {
                    managedPlaybackQueueIndex = 0;
                    refreshManagedQueuePreloadSources();
                    playManagedQueueItem();
                }
            } else {
                refreshManagedQueuePreloadSources();
                Toast.makeText(this, "تمت إضافة " + items.length() + " عنصر إلى قائمة التشغيل",
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Exception invalidQueue) {
            Log.w(TAG, "Could not start authenticated playback queue", invalidQueue);
            Toast.makeText(this, "تعذر قراءة قائمة التشغيل المستلمة", Toast.LENGTH_LONG).show();
        }
    }

    private void playManagedQueueItem() {
        if (!managedQueueActive || managedPlaybackQueueIndex < 0
                || managedPlaybackQueueIndex >= managedPlaybackQueue.size()) {
            managedQueueActive = false;
            managedPlaybackQueue.clear();
            managedPlaybackQueueIndex = -1;
            clearFutureManagedQueuePreloads(-1);
            managedQueuePreloadItems.clear();
            managedQueuePreloadIndexes.clear();
            managedQueuePreloadedImages.clear();
            managedQueuePreloadTargetIndex = -1;
            if (managedQueuePreloadManager != null) managedQueuePreloadManager.reset();
            updateManagedQueueNextButton();
            managedQueueHandler.removeCallbacksAndMessages(null);
            Toast.makeText(this, "انتهت قائمة التشغيل", Toast.LENGTH_SHORT).show();
            return;
        }
        managedQueueHandler.removeCallbacksAndMessages(null);
        managedQueueItemAdvanced = false;
        managedQueueCurrentItemStarted = false;
        managedQueueExpectedPlayerUrl = "";
        JSONObject item = managedPlaybackQueue.get(managedPlaybackQueueIndex);
        updateManagedQueuePreloadTarget();
        updateManagedQueueNextButton();
        java.util.Map<String, String> headers = getManagedQueueItemHeaders(item);
        pendingRemoteMaxVideoHeight = item.optInt("maxVideoHeight", 0);
        String url = item.optString("url", "");
        String audio = item.optString("audio", "");
        String source = item.optString("sourceUrl", "");
        if (!url.isEmpty() && isImageUrl(url)) {
            imageSlideshowRunning = false;
            imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
            receivedImageQueue.clear();
            receivedImageIndex = -1;
            queueIncomingMedia(url, audio.isEmpty() ? null : audio, headers, source);
        } else {
            queueIncomingMedia(url.isEmpty() ? null : url, audio.isEmpty() ? null : audio, headers, source);
        }
        Toast.makeText(this, "تشغيل العنصر " + (managedPlaybackQueueIndex + 1)
                + " من " + managedPlaybackQueue.size(), Toast.LENGTH_SHORT).show();
    }

    private void advanceManagedQueue() {
        if (!managedQueueActive || managedQueueItemAdvanced) return;
        managedQueueItemAdvanced = true;
        managedPlaybackQueueIndex++;
        updateManagedQueueNextButton();
        if (managedPlaybackQueueIndex >= managedPlaybackQueue.size()) {
            managedQueueActive = false;
            managedPlaybackQueue.clear();
            managedPlaybackQueueIndex = -1;
            managedQueueHandler.removeCallbacksAndMessages(null);
            clearFutureManagedQueuePreloads(-1);
            managedQueuePreloadItems.clear();
            managedQueuePreloadIndexes.clear();
            managedQueuePreloadedImages.clear();
            managedQueuePreloadTargetIndex = -1;
            if (managedQueuePreloadManager != null) managedQueuePreloadManager.reset();
            updateManagedQueueNextButton();
            Toast.makeText(this, "انتهت قائمة التشغيل", Toast.LENGTH_SHORT).show();
            return;
        }
        playManagedQueueItem();
    }

    // Import files shared from other Android/Fire OS apps into Receiver's private inbox.
    // Copy the content URI while its temporary read grant is valid; never persist the
    // sender's URI as a playback path.
    private boolean importSharedFiles(android.content.Intent intent) {
        if (intent == null) return false;
        String action = intent.getAction();
        if (!android.content.Intent.ACTION_SEND.equals(action)
                && !android.content.Intent.ACTION_SEND_MULTIPLE.equals(action)) return false;

        java.util.ArrayList<Uri> incoming = new java.util.ArrayList<>();
        android.content.ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri itemUri = clip.getItemAt(i).getUri();
                if (itemUri != null && !incoming.contains(itemUri)) incoming.add(itemUri);
            }
        }
        try {
            if (incoming.isEmpty()) {
                if (android.content.Intent.ACTION_SEND_MULTIPLE.equals(action)) {
                    java.util.ArrayList<Uri> streams = intent.getParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM);
                    if (streams != null) for (Uri item : streams) if (item != null && !incoming.contains(item)) incoming.add(item);
                } else {
                    Uri stream = intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM);
                    if (stream != null) incoming.add(stream);
                }
            }
        } catch (Exception error) {
            Log.w(TAG, "Could not read shared file URI", error);
        }
        if (incoming.isEmpty()) return false;

        final java.util.ArrayList<Uri> filesToCopy = new java.util.ArrayList<>(incoming);
        final String sharedMime = intent.getType();
        new Thread(() -> {
            int copied = 0;
            java.io.File directory = new java.io.File(getFilesDir(), "internal_share/incoming");
            if (!directory.exists() && !directory.mkdirs()) {
                runOnUiThread(() -> Toast.makeText(this, "تعذر إنشاء مجلد الملفات المستلمة.", Toast.LENGTH_LONG).show());
                return;
            }
            for (Uri source : filesToCopy) {
                try (InputStream input = getContentResolver().openInputStream(source)) {
                    if (input == null) continue;
                    String name = source.getLastPathSegment();
                    try (android.database.Cursor cursor = getContentResolver().query(
                            source, new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                            null, null, null)) {
                        if (cursor != null && cursor.moveToFirst()) {
                            int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                            if (index >= 0) name = cursor.getString(index);
                        }
                    } catch (Exception ignored) { }
                    if (name == null || name.trim().isEmpty()) name = "shared_file";
                    name = name.replaceAll("[\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
                    if (name.isEmpty() || ".".equals(name) || "..".equals(name)) name = "shared_file";
                    java.io.File destination = new java.io.File(directory,
                            System.currentTimeMillis() + "_" + name);
                    try (java.io.FileOutputStream output = new java.io.FileOutputStream(destination)) {
                        byte[] buffer = new byte[64 * 1024];
                        int read;
                        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                        output.flush();
                    }
                    if (destination.length() > 0) copied++;
                    else destination.delete();
                } catch (Exception error) {
                    Log.w(TAG, "Failed to import shared file: " + source.getScheme(), error);
                }
            }
            final int importedCount = copied;
            runOnUiThread(() -> {
                if (importedCount > 0) {
                    Toast.makeText(this, importedCount == 1 ? "تم استلام الملف بنجاح." :
                            "تم استلام " + importedCount + " ملفات بنجاح.", Toast.LENGTH_LONG).show();
                    showInternalShareInbox();
                } else {
                    Toast.makeText(this, "تعذر استلام الملف من التطبيق المرسل.", Toast.LENGTH_LONG).show();
                }
            });
        }, "ReceiverSharedFileImport").start();
        return true;
    }

    private String extractSharedHttpUrl(android.content.Intent intent) {
        if (intent == null) return null;
        java.util.ArrayList<CharSequence> candidates = new java.util.ArrayList<>();
        java.util.ArrayList<Uri> fallbackUris = new java.util.ArrayList<>();
        try {
            CharSequence text = intent.getCharSequenceExtra(android.content.Intent.EXTRA_TEXT);
            if (text != null) candidates.add(text);
            CharSequence html = intent.getCharSequenceExtra(android.content.Intent.EXTRA_HTML_TEXT);
            if (html != null) candidates.add(html);
        } catch (Exception ignored) { }

        // YouTube's native share sheet may attach a preview URI to ClipData.
        // Prefer the actual shared text URL before considering that preview.
        android.content.ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                android.content.ClipData.Item item = clip.getItemAt(i);
                if (item == null) continue;
                Uri itemUri = item.getUri();
                if (itemUri != null) fallbackUris.add(itemUri);
                CharSequence itemText = item.getText();
                if (itemText != null) candidates.add(itemText);
                String itemHtml = item.getHtmlText();
                if (itemHtml != null) candidates.add(itemHtml);
            }
        }

        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "(?i)(?:https?://[^\\s<>\\\"']+|(?:www\\.)?(?:youtube\\.com|youtu\\.be)/[^\\s<>\\\"']+)");
        String firstHttpUrl = null;
        for (CharSequence candidate : candidates) {
            java.util.regex.Matcher matcher = pattern.matcher(candidate);
            while (matcher.find()) {
                String value = matcher.group().replace("&amp;", "&")
                        .replace("&#38;", "&")
                        .replaceAll("[),.?!;،؛؟\\]}]+$", "");
                if (!value.matches("(?i)^https?://.*")) value = "https://" + value;
                if (!isHttpUrl(value)) continue;
                if (isYouTubeUrl(value)) return value;
                if (firstHttpUrl == null) firstHttpUrl = value;
            }
        }
        if (firstHttpUrl != null) return firstHttpUrl;

        // Only fall back to preview/data URIs when the shared text had no URL.
        for (Uri candidate : fallbackUris) {
            if (candidate == null) continue;
            String value = candidate.toString();
            if (isHttpUrl(value) && isYouTubeUrl(value)) return value;
            if (firstHttpUrl == null && isHttpUrl(value)) firstHttpUrl = value;
        }
        if (firstHttpUrl != null) return firstHttpUrl;
        Uri data = intent.getData();
        return data != null && isHttpUrl(data.toString()) ? data.toString() : null;
    }

    private void handleExternalIntent(android.content.Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (ReceiverServerService.ACTION_SERVER_REQUEST.equals(action)) {
            String incomingQueueJson = intent.getStringExtra(ReceiverServerService.EXTRA_QUEUE_JSON);
            if (incomingQueueJson != null && !incomingQueueJson.trim().isEmpty()) {
                clearPendingServerMedia();
                startManagedPlaybackQueue(incomingQueueJson);
                return;
            }
            pendingRemoteMaxVideoHeight = intent.getIntExtra(ReceiverServerService.EXTRA_MAX_VIDEO_HEIGHT, 0);
            String command = intent.getStringExtra(ReceiverServerService.EXTRA_COMMAND);
            String incomingUrl = intent.getStringExtra(ReceiverServerService.EXTRA_URL);
            String incomingAudio = intent.getStringExtra(ReceiverServerService.EXTRA_AUDIO);
            String incomingSourceUrl = intent.getStringExtra(ReceiverServerService.EXTRA_SOURCE_URL);
            boolean openIncomingInBrowser = intent.getBooleanExtra(ReceiverServerService.EXTRA_OPEN_BROWSER, false);
            String dlnaMetadata = intent.getStringExtra(ReceiverServerService.EXTRA_METADATA);
            currentDlnaMimeType = extractDlnaMimeType(dlnaMetadata);
            // Internal remote-control/status commands arrive through the same Activity
            // action as media requests. Do not let them overwrite the last real share
            // diagnostic before a failed-media report is generated.
            if ((incomingUrl != null && !incomingUrl.trim().isEmpty())
                    || (incomingAudio != null && !incomingAudio.trim().isEmpty())
                    || (dlnaMetadata != null && !dlnaMetadata.trim().isEmpty())) {
                lastIncomingIntentDiagnostic = summarizeIncomingIntentShape(intent)
                        + "; mediaUrl={" + summarizeSafeIncomingUrl(incomingUrl) + "}"
                        + "; audioUrl={" + summarizeSafeIncomingUrl(incomingAudio) + "}"
                        + "; sourceUrl={" + summarizeSafeIncomingUrl(incomingSourceUrl) + "}"
                        + "; resUrl={" + summarizeSafeIncomingUrl(extractDlnaResourceUrl(dlnaMetadata)) + "}"
                        + "; metadata={" + summarizeDlnaMetadataShape(dlnaMetadata) + "}";
                Log.i(TAG, "Incoming SERVER_REQUEST media handoff: " + lastIncomingIntentDiagnostic);
            }

            if (dlnaMetadata != null && !dlnaMetadata.isEmpty()) {
                String lowerMetadata = dlnaMetadata.toLowerCase(Locale.ROOT);
                Log.i(TAG, "DLNA metadata received: chars=" + dlnaMetadata.length()
                        + ", headerTag=" + lowerMetadata.contains("<header")
                        + ", httpHeaderTag=" + lowerMetadata.contains("http-header")
                        + ", cookieMarker=" + lowerMetadata.contains("cookie")
                        + ", refererMarker=" + lowerMetadata.contains("referer")
                        + ", originMarker=" + lowerMetadata.contains("origin")
                        + ", shape={" + summarizeDlnaMetadataShape(dlnaMetadata) + "}");
            } else {
                Log.i(TAG, "DLNA metadata received: empty");
            }
            java.util.Map<String, String> incomingHeaders = extractDlnaRequestHeaders(dlnaMetadata);
            try {
                JSONObject headerJson = new JSONObject(intent.getStringExtra("server_headers") == null
                        ? "{}" : intent.getStringExtra("server_headers"));
                java.util.Iterator<String> keys = headerJson.keys();
                String[] allowedHeaders = {"user-agent", "referer", "origin", "accept",
                        "accept-language", "cookie", "sec-fetch-site", "sec-fetch-mode",
                        "sec-fetch-dest", "sec-ch-ua", "sec-ch-ua-mobile",
                        "sec-ch-ua-platform", "priority"};
                java.util.Set<String> allowedHeaderSet = new java.util.HashSet<>(
                        java.util.Arrays.asList(allowedHeaders));
                while (keys.hasNext()) {
                    String key = keys.next();
                    String normalizedKey = key == null ? "" : key.toLowerCase(Locale.ROOT);
                    String value = headerJson.optString(key, "");
                    int maxLength = "cookie".equals(normalizedKey) ? 8192 : 2048;
                    if (allowedHeaderSet.contains(normalizedKey) && !value.isEmpty()
                            && value.length() <= maxLength
                            && !value.contains("\r") && !value.contains("\n")) {
                        incomingHeaders.put(normalizedKey, value);
                    }
                }
            } catch (Exception ignored) { }
            String dlnaResourceUrl = extractDlnaResourceUrl(dlnaMetadata);
            String playbackUrl = incomingUrl;
            String dlnaMime = currentDlnaMimeType == null ? "" : currentDlnaMimeType.toLowerCase(Locale.ROOT);
            boolean dlnaResourceLooksPlayable = isDirectStreamUrl(dlnaResourceUrl)
                    || dlnaMime.contains("mpegurl") || dlnaMime.contains("dash+xml");
            if (!isDirectStreamUrl(playbackUrl) && dlnaResourceLooksPlayable
                    && !dlnaResourceUrl.equalsIgnoreCase(playbackUrl)) {
                Log.i(TAG, "Using validated DLNA res media resource: "
                        + summarizeSafeIncomingUrl(dlnaResourceUrl));
                playbackUrl = dlnaResourceUrl;
            }
            if (command != null && !command.trim().isEmpty()) {
                handleRemoteCommand(command.trim());
            } else if (openIncomingInBrowser && isHttpUrl(playbackUrl)
                    && !isDirectStreamUrl(playbackUrl) && !isTikTokLiveCdnVideoUrl(playbackUrl)) {
                clearPendingServerMedia();
                pendingBrowserUrl = playbackUrl;
                openTvBrowser();
            } else {
                clearPendingServerMedia();
                if ((playbackUrl != null && !playbackUrl.trim().isEmpty())
                        || (incomingAudio != null && !incomingAudio.trim().isEmpty())) {
                    cancelManagedPlaybackQueue();
                }
                queueIncomingMedia(playbackUrl, incomingAudio, incomingHeaders, incomingSourceUrl);
            }
            return;
        }

        // Resolve shared text/links before importing EXTRA_STREAM or ClipData.
        // Several Android share sheets attach a preview URI to ClipData even when
        // the actual payload is a URL; importing that URI first swallowed the link.
        String url = extractSharedHttpUrl(intent);
        if (url != null) {
            clearPendingServerMedia();
            cancelManagedPlaybackQueue();
            startSharedLinkMediaExtraction(url, new MediaOperationContext(url));
            return;
        }

        if (importSharedFiles(intent)) return;

        if (url != null && !url.trim().isEmpty()) {
            clearPendingServerMedia();
            cancelManagedPlaybackQueue();
            startSharedLinkMediaExtraction(url, new MediaOperationContext(url));
            return;
        }

        // If the OS prevented a background launch, process the last received link
        // when the user next opens Receiver. Ignore stale pending requests after 10 minutes.
        SharedPreferences pending = getSharedPreferences("AboEzzatReceiverPending", MODE_PRIVATE);
        String pendingQueue = pending.getString("queue_json", "");
        long pendingQueueAt = pending.getLong("queue_received_at", 0L);
        if (!pendingQueue.isEmpty() && System.currentTimeMillis() - pendingQueueAt <= 10 * 60 * 1000L) {
            clearPendingServerMedia();
            startManagedPlaybackQueue(pendingQueue);
            return;
        }
        String pendingUrl = pending.getString("url", "");
        String pendingAudio = pending.getString("audio", "");
        String pendingSourceUrl = pending.getString("source_url", "");
        pendingRemoteMaxVideoHeight = pending.getInt("max_video_height", 0);
        boolean pendingOpenBrowser = pending.getBoolean("open_browser", false);
        long receivedAt = pending.getLong("received_at", 0L);
        if (System.currentTimeMillis() - receivedAt <= 10 * 60 * 1000L
                && (!pendingUrl.trim().isEmpty() || !pendingAudio.trim().isEmpty())) {
            java.util.Map<String, String> pendingHeaders = new java.util.LinkedHashMap<>();
            try {
                JSONObject savedHeaders = new JSONObject(pending.getString("headers", "{}"));
                java.util.Iterator<String> keys = savedHeaders.keys();
                String[] allowedHeaders = {"user-agent", "referer", "origin", "accept",
                        "accept-language", "cookie", "sec-fetch-site", "sec-fetch-mode",
                        "sec-fetch-dest", "sec-ch-ua", "sec-ch-ua-mobile",
                        "sec-ch-ua-platform", "priority"};
                java.util.Set<String> allowedHeaderSet = new java.util.HashSet<>(
                        java.util.Arrays.asList(allowedHeaders));
                while (keys.hasNext()) {
                    String key = keys.next();
                    String normalizedKey = key == null ? "" : key.toLowerCase(Locale.ROOT);
                    String value = savedHeaders.optString(key, "");
                    int maxLength = "cookie".equals(normalizedKey) ? 8192 : 2048;
                    if (allowedHeaderSet.contains(normalizedKey) && !value.isEmpty()
                            && value.length() <= maxLength
                            && !value.contains("\r") && !value.contains("\n")) {
                        pendingHeaders.put(normalizedKey, value);
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not restore saved playback headers");
            }
            clearPendingServerMedia();
            if (pendingOpenBrowser && isHttpUrl(pendingUrl)
                    && !isDirectStreamUrl(pendingUrl) && !isTikTokLiveCdnVideoUrl(pendingUrl)) {
                pendingBrowserUrl = pendingUrl;
                openTvBrowser();
            } else {
                queueIncomingMedia(pendingUrl, pendingAudio, pendingHeaders, pendingSourceUrl);
            }
        } else if (receivedAt != 0L) {
            clearPendingServerMedia();
        }
    }

    private void clearPendingServerMedia() {
        getSharedPreferences("AboEzzatReceiverPending", MODE_PRIVATE).edit()
                .remove("url")
                .remove("audio")
                .remove("source_url")
                .remove("headers")
                .remove("max_video_height")
                .remove("open_browser")
                .remove("received_at")
                .remove("queue_json")
                .remove("queue_received_at")
                .apply();
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerNetworkCallback();
        updateConnectionInfo();
        applyConnectionCardTextStyle();
        // Apply the greeting edited in the welcome designer immediately on return.
        if (connectionHeadingText != null) {
            connectionHeadingText.setText(getSharedPreferences("receiver_settings", MODE_PRIVATE)
                    .getString("welcome_greeting_override", ""));
        }
        android.content.SharedPreferences visibilityPrefs = getSharedPreferences("welcome_designer", MODE_PRIVATE);
        if (connectionBrandText != null) connectionBrandText.setVisibility(visibilityPrefs.getBoolean("hide_card_brand", false) ? View.GONE : View.VISIBLE);
        if (connectionHeadingText != null) connectionHeadingText.setVisibility(visibilityPrefs.getBoolean("hide_card_greeting", false) ? View.GONE : View.VISIBLE);
        if (receiverStatusText != null) receiverStatusText.setVisibility(visibilityPrefs.getBoolean("hide_card_status", false) ? View.GONE : View.VISIBLE);
        if (ipText != null) ipText.setVisibility(visibilityPrefs.getBoolean("hide_card_ip", false) ? View.GONE : View.VISIBLE);
        if (connectionPortText != null) connectionPortText.setVisibility(visibilityPrefs.getBoolean("hide_card_port", false) ? View.GONE : View.VISIBLE);
        if (connectionInstructionsText != null) connectionInstructionsText.setVisibility(visibilityPrefs.getBoolean("hide_card_hint", false) ? View.GONE : View.VISIBLE);
        android.content.SharedPreferences cardPrefs = getSharedPreferences("welcome_designer", MODE_PRIVATE);
        if (connectionBrandText != null) connectionBrandText.setText(cardPrefs.getString("card_brand", "ABO EZZAT • RECEIVER"));
        if (receiverStatusText != null) receiverStatusText.setText(cardPrefs.getString("card_status", "● الاستقبال يعمل..."));
        if (connectionInstructionsText != null) connectionInstructionsText.setText(cardPrefs.getString("card_hint", "اتصل بنفس الشبكة"));
        if (ipText != null) ipText.setText(cardPrefs.getString("card_ip_label", "IP الحالي:"));
        if (connectionPortText != null) connectionPortText.setText(cardPrefs.getString("card_port_label", "PORT:"));
        updateConnectionInfo();
        // The welcome designer saves directly to SharedPreferences. Re-read its state
        // whenever it returns to the foreground so edits appear without force-closing.
        if (welcomeBackground != null && root != null) {
            String customBackground = getSharedPreferences("welcome_designer", MODE_PRIVATE)
                    .getString("background", "");
            editableWelcomeArtwork = customBackground != null && !customBackground.isEmpty();
            if (welcomeBrandOverlay != null) welcomeBrandOverlay.setText(cardPrefs.getString("brand_text", "Abo Ezzat"));
            if (welcomeBrandSubtitleOverlay != null) welcomeBrandSubtitleOverlay.setText(cardPrefs.getString("brand_subtitle", "R E C E I V E R"));
            if (welcomeStatusHeadingOverlay != null) welcomeStatusHeadingOverlay.setText(cardPrefs.getString("status_heading", "جهاز الاستقبال جاهز"));
            if (welcomeStatusHintOverlay != null) welcomeStatusHintOverlay.setText(cardPrefs.getString("status_hint", "في انتظار الرابط من جهازك"));
            if (welcomeRemembranceOverlay != null) welcomeRemembranceOverlay.setText(cardPrefs.getString("remembrance_text", "سبحان الله وبحمده سبحان الله العظيم"));
            if (welcomeGreetingOverlay != null) welcomeGreetingOverlay.setText(getSharedPreferences("receiver_settings", MODE_PRIVATE).getString("welcome_greeting_override", ""));
            // Home is a persistent underlay. Media surfaces are added above it;
            // never toggle or reconstruct the Home artwork during playback/resume.
            boolean mediaSurfaceVisible = isMediaSurfaceVisible();
            if (connectionCard != null) connectionCard.setVisibility(mediaSurfaceVisible ? View.GONE : View.VISIBLE);
            String bundledBackground = getSharedPreferences("welcome_designer", MODE_PRIVATE).getString("background_asset", "");
            String normalizedBackgroundUri = !bundledBackground.isEmpty() ? "@asset:" + bundledBackground
                    : ((customBackground == null || customBackground.isEmpty()) ? "@default" : customBackground);
            if (!normalizedBackgroundUri.equals(appliedWelcomeBackgroundUri)) {
                if (normalizedBackgroundUri.startsWith("@asset:")) {
                    if (!loadBundledWelcomeBackground(bundledBackground)) welcomeBackground.setImageDrawable(null);
                } else if ("@default".equals(normalizedBackgroundUri)) welcomeBackground.setImageDrawable(null);
                else {
                    try { welcomeBackground.setImageURI(Uri.parse(customBackground));
                        if (welcomeBackground.getDrawable() == null) welcomeBackground.setImageDrawable(null);
                    } catch (Exception ignored) { welcomeBackground.setImageDrawable(null); }
                }
                appliedWelcomeBackgroundUri = normalizedBackgroundUri;
            }
            // Refresh the chosen large photo from the designer while keeping the
            // original gold floral frame embedded in the welcome artwork unchanged.
            applySavedPortrait(welcomePortraitImage, true);
            String currentWelcomePortrait = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                    .getString("welcome_portrait_uri", "");
            if (welcomePortraitFrame != null && !mediaSurfaceVisible) {
                welcomePortraitFrame.setVisibility(currentWelcomePortrait != null && !currentWelcomePortrait.isEmpty()
                        ? View.VISIBLE : View.GONE);
            }
            // Do not rebuild custom elements here: they are created once with the
            // Home screen and remain attached while player/image/browser overlays them.
            if (!mediaSurfaceVisible && welcomeBackground.getWidth() > 0) {
                updateWelcomePortraitBounds();
            }
        }
        applySavedPortrait(persistentBrandPortrait, false);
        keepPersistentBrandBadgeOnTop();
        applyOverlayHudHomeState();
        new AppUpdater(this).verifyPendingInstallAfterResume();
    }

    @Override
    protected void onPause() {
        unregisterNetworkCallback();
        super.onPause();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        // Android calls this when the app is hidden/backgrounded under memory
        // pressure. Run disk cleanup off the UI thread and throttle it to avoid
        // repeated work; startup cleanup remains the normal safety net.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            SharedPreferences maintenance = getSharedPreferences(
                    "AboEzzatStorageMaintenance", MODE_PRIVATE);
            long now = System.currentTimeMillis();
            long last = maintenance.getLong("last_background_cleanup", 0L);
            if (now - last >= 6L * 60L * 60L * 1000L) {
                maintenance.edit().putLong("last_background_cleanup", now).apply();
                AsyncTask.execute(() -> cleanupTemporaryStorage());
            }
        }
    }

    // تحديث عنوان IP فور تغيّر الشبكة، وليس عند فتح الشاشة فقط.
    private void registerNetworkCallback() {
        if (networkCallbackRegistered) return;

        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        if (cm == null) return;

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                runOnUiThread(() -> updateConnectionInfo());
            }

            @Override
            public void onLinkPropertiesChanged(
                    Network network,
                    LinkProperties linkProperties) {
                runOnUiThread(() -> updateConnectionInfo());
            }

            @Override
            public void onLost(Network network) {
                runOnUiThread(() -> updateConnectionInfo());
            }
        };

        try {
            cm.registerDefaultNetworkCallback(networkCallback);
            networkCallbackRegistered = true;
        } catch (Exception e) {
            Log.w(TAG, "Could not register network callback", e);
        }
    }

    private void unregisterNetworkCallback() {
        if (!networkCallbackRegistered || networkCallback == null) return;

        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        if (cm != null) {
            try {
                cm.unregisterNetworkCallback(networkCallback);
            } catch (Exception e) {
                Log.w(TAG, "Could not unregister network callback", e);
            }
        }

        networkCallbackRegistered = false;
        networkCallback = null;
    }

    private GradientDrawable gradientBackground() {
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{
                        Color.rgb(4, 17, 43),
                        Color.rgb(2, 8, 24),
                        Color.rgb(7, 27, 54)
                }
        );

        bg.setCornerRadius(dp(24));
        return bg;
    }

    private GradientDrawable roundedBackground(
            int color,
            int strokeColor,
            int radius) {

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        bg.setStroke(dp(1), strokeColor);

        return bg;
    }

    private GradientDrawable browserFocusBackground(int fillColor, int strokeColor,
            int radius, boolean focused) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fillColor);
        background.setCornerRadius(dp(radius));
        background.setStroke(dp(focused ? 2 : 1), strokeColor);
        return background;
    }

    private TextView makeText(
            String text,
            int size,
            int color,
            boolean bold) {

        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(
                TypedValue.COMPLEX_UNIT_SP,
                Math.round(size * (isTelevisionDevice() ? 1.12f : 1.04f))
        );
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(
                Typeface.create(
                        "sans-serif",
                        bold ? Typeface.BOLD : Typeface.NORMAL
                )
        );
        view.setIncludeFontPadding(true);

        return view;
    }

    // Apply consistent sizing and interaction affordances across the complete native UI tree.
    // Phone mode prioritizes direct touch; TV mode retains remote focus navigation.
    private void applyPresentationModeToViewTree(View view) {
        if (view == null) return;
        boolean phoneMode = !isTelevisionDevice();
        if (view.isClickable()) {
            int target = dp(phoneMode ? 44 : 48);
            view.setMinimumHeight(Math.max(view.getMinimumHeight(), target));
            view.setMinimumWidth(Math.max(view.getMinimumWidth(), target));
        }
        if (android.os.Build.VERSION.SDK_INT >= 26) view.setDefaultFocusHighlightEnabled(false);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyPresentationModeToViewTree(group.getChildAt(i));
            }
        }
    }

    private void addPersistentBrandBadge() {
        if (root == null || persistentBrandBadge != null) return;

        FrameLayout badge = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable frame =
                new android.graphics.drawable.GradientDrawable();
        frame.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        frame.setColor(Color.rgb(7, 16, 34));
        frame.setStroke(dp(3), Color.rgb(242, 190, 76));
        badge.setBackground(frame);
        badge.setPadding(dp(4), dp(4), dp(4), dp(4));
        badge.setElevation(dp(14));
        if (android.os.Build.VERSION.SDK_INT >= 21) badge.setClipToOutline(true);
        badge.setContentDescription("صورة AboEzzat Receiver");
        badge.setFocusable(false);
        badge.setClickable(false);

        ImageView portrait = new ImageView(this);
        // Use the standalone app icon artwork, not the welcome image containing text.
        portrait.setImageResource(R.drawable.app_icon);
        portrait.setScaleType(ImageView.ScaleType.CENTER_CROP);
        persistentBrandPortrait = portrait;
        applySavedPortrait(portrait, false);
        android.graphics.drawable.GradientDrawable circularClip =
                new android.graphics.drawable.GradientDrawable();
        circularClip.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circularClip.setColor(Color.TRANSPARENT);
        portrait.setBackground(circularClip);
        if (android.os.Build.VERSION.SDK_INT >= 21) portrait.setClipToOutline(true);
        badge.addView(portrait, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        boolean compactPhone = !isTelevisionDevice()
                ;
        int badgeSize = dp(compactPhone ? 44 : 64);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(badgeSize, badgeSize,
                Gravity.TOP | Gravity.LEFT);
        params.setMargins(dp(compactPhone ? 8 : 14), dp(compactPhone ? 8 : 12), 0, 0);
        root.addView(badge, params);
        persistentBrandBadge = badge;
        keepPersistentBrandBadgeOnTop();
    }

    private void keepPersistentBrandBadgeOnTop() {
        if (persistentBrandBadge != null && root != null) {
            // The small portrait follows the active media controls for video and still images.
            // It is hidden during media playback whenever the controls are hidden, and also
            // stays off browser surfaces where there is no matching media controller.
            boolean videoActive = playerView != null && playerView.getVisibility() == View.VISIBLE;
            boolean imageActive = imageView != null && imageView.getVisibility() == View.VISIBLE;
            boolean browserActive = (fallbackWebView != null && fallbackWebView.getVisibility() == View.VISIBLE)
                    || (browserOverlay != null && browserOverlay.getVisibility() == View.VISIBLE);
            boolean mediaSurfaceActive = videoActive || imageActive || browserActive;
            boolean matchingControlsVisible = videoActive ? playerControllerVisible
                    : imageActive && imageControlsVisible;
            boolean smallPortraitHidden = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                    .getBoolean("brand_portrait_hidden", false);
            // The brand badge belongs to Home. It must never float over a media surface.
            persistentBrandBadge.setVisibility(!smallPortraitHidden && !mediaSurfaceActive
                    ? View.VISIBLE : View.GONE);
            if (persistentBrandBadge.getVisibility() == View.VISIBLE) {
                persistentBrandBadge.bringToFront();
            }
        }
    }

    // Phone home actions stay at the upper-right, opposite the brand portrait.
    // Android TV / Fire TV keeps its original home-button geometry.
    private void applyMobileHomeLayout() {
        if (root == null || isTelevisionDevice()
                
                || settingsHomeButton == null || browserHomeButton == null || shareHomeButton == null) {
            return;
        }

        int side = dp(44);
        FrameLayout.LayoutParams settingsParams = new FrameLayout.LayoutParams(
                side, side, Gravity.TOP | Gravity.RIGHT);
        settingsParams.setMargins(dp(8), dp(10), dp(10), dp(8));
        settingsHomeButton.setLayoutParams(settingsParams);

        FrameLayout.LayoutParams browserParams = new FrameLayout.LayoutParams(
                side, side, Gravity.TOP | Gravity.RIGHT);
        browserParams.setMargins(dp(8), dp(10), dp(62), dp(8));
        browserHomeButton.setLayoutParams(browserParams);

        FrameLayout.LayoutParams shareParams = new FrameLayout.LayoutParams(
                side, side, Gravity.TOP | Gravity.RIGHT);
        shareParams.setMargins(dp(8), dp(10), dp(114), dp(8));
        shareHomeButton.setLayoutParams(shareParams);

        settingsHomeButton.setNextFocusLeftId(browserHomeButton.getId());
        browserHomeButton.setNextFocusRightId(settingsHomeButton.getId());
        browserHomeButton.setNextFocusLeftId(shareHomeButton.getId());
        shareHomeButton.setNextFocusRightId(browserHomeButton.getId());
    }

    private boolean isTelevisionHardware() {
        int uiMode = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_TYPE_MASK;
        return uiMode == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
                || getPackageManager().hasSystemFeature("android.software.leanback");
    }

    // The user-selected presentation mode is stored locally and overrides hardware detection.
    private boolean isTelevisionDevice() {
        // A real phone must always use the phone presentation, even if a TV
        // mode was selected previously on another device or during testing.
        if (!isTelevisionHardware()) return false;
        SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        if (prefs.contains("device_presentation_mode")) {
            return "tv".equals(prefs.getString("device_presentation_mode", "tv"));
        }
        return true;
    }

    private void showDeviceModeSetupIfNeeded() {
        if (isFinishing() || isDestroyed()) return;
        SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        if (prefs.getBoolean("device_presentation_mode_selected", false)) return;
        showDeviceModePicker(true);
    }

    private void showDeviceModePicker(boolean firstRun) {
        if (isFinishing() || isDestroyed()) return;

        final int navy = Color.rgb(13, 29, 53);
        final int card = Color.rgb(25, 49, 79);
        final int cyan = Color.rgb(242, 190, 76);
        final int white = Color.rgb(248, 252, 255);
        final int muted = Color.rgb(174, 198, 218);

        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(8), dp(18), dp(12));
        content.setBackgroundColor(navy);

        android.widget.TextView intro = new android.widget.TextView(this);
        intro.setText(firstRun
                ? "اختار الجهاز اللي هتشغّل عليه أبو عزت ريسيفر. الاختيار بيتحفظ وتقدر تغيّره بعد كده من الإعدادات."
                : "اختار الواجهة وطريقة التحكم المناسبة لجهازك.");
        intro.setTextColor(white);
        intro.setTextSize(16);
        intro.setGravity(Gravity.CENTER);
        intro.setPadding(dp(4), dp(4), dp(4), dp(16));
        content.addView(intro, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle(firstRun ? "اختار طريقة استخدام الريسيفر" : "تغيير وضع العرض")
                .setView(content)
                .setCancelable(!firstRun)
                .create();

        String currentMode = prefsForDeviceMode().getString(
                "device_presentation_mode", isTelevisionHardware() ? "tv" : "phone");

        android.widget.TextView phoneOption = new android.widget.TextView(this);
        phoneOption.setText("📱  وضع الهاتف واللمس\n\nاستخدام باللمس المباشر، بدون مؤشر ريموت أو مربعات تركيز");
        phoneOption.setTextColor(white);
        phoneOption.setTextSize(16);
        phoneOption.setGravity(Gravity.CENTER_VERTICAL);
        phoneOption.setPadding(dp(18), dp(14), dp(18), dp(14));
        phoneOption.setMinHeight(dp(88));
        phoneOption.setFocusable(true);
        phoneOption.setClickable(true);
        android.graphics.drawable.GradientDrawable phoneBg = new android.graphics.drawable.GradientDrawable();
        phoneBg.setColor(card);
        phoneBg.setCornerRadius(dp(14));
        phoneBg.setStroke(dp("phone".equals(currentMode) ? 2 : 1),
                "phone".equals(currentMode) ? cyan : Color.rgb(75, 105, 135));
        phoneOption.setBackground(phoneBg);
        content.addView(phoneOption, new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        android.widget.TextView tvOption = new android.widget.TextView(this);
        tvOption.setText("📺  وضع التلفزيون والريموت\n\nتنقّل بالأسهم وزر OK والرجوع، مناسب للشاشات الكبيرة");
        tvOption.setTextColor(white);
        tvOption.setTextSize(16);
        tvOption.setGravity(Gravity.CENTER_VERTICAL);
        tvOption.setPadding(dp(18), dp(14), dp(18), dp(14));
        tvOption.setMinHeight(dp(88));
        tvOption.setFocusable(true);
        tvOption.setClickable(true);
        android.graphics.drawable.GradientDrawable tvBg = new android.graphics.drawable.GradientDrawable();
        tvBg.setColor(card);
        tvBg.setCornerRadius(dp(14));
        tvBg.setStroke(dp("tv".equals(currentMode) ? 2 : 1),
                "tv".equals(currentMode) ? cyan : Color.rgb(75, 105, 135));
        tvOption.setBackground(tvBg);
        android.widget.LinearLayout.LayoutParams tvParams = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tvParams.topMargin = dp(12);
        content.addView(tvOption, tvParams);

        android.view.View.OnClickListener chooseMode = view -> {
            String mode = view == tvOption ? "tv" : "phone";
            prefsForDeviceMode().edit()
                    .putString("device_presentation_mode", mode)
                    .putBoolean("device_presentation_mode_selected", true)
                    .apply();
            dialog.dismiss();
            recreate();
        };
        phoneOption.setOnClickListener(chooseMode);
        tvOption.setOnClickListener(chooseMode);

        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(navy));
                int width = Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(440));
                dialog.getWindow().setLayout(Math.max(dp(280), width),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            phoneOption.requestFocus();
        });
        if (!firstRun) {
            dialog.setButton(AlertDialog.BUTTON_NEGATIVE, "إغلاق",
                    (d, which) -> dialog.dismiss());
        }
        dialog.show();
        if (!firstRun) {
            android.widget.Button close = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
            if (close != null) close.setTextColor(muted);
        }
    }

    // Keep every native dialog aligned with the user's selected phone or TV presentation mode.
    private AlertDialog.Builder newReceiverDialogBuilder() {
        int dialogTheme = isTelevisionDevice()
                ? R.style.ReceiverDialogTheme_Tv
                : R.style.ReceiverDialogTheme_Phone;
        return new AlertDialog.Builder(this, dialogTheme);
    }

    private SharedPreferences prefsForDeviceMode() {
        return getSharedPreferences("receiver_settings", MODE_PRIVATE);
    }

    private boolean loadBundledWelcomeBackground(String fileName) {
        if (fileName == null || fileName.isEmpty() || welcomeBackground == null) return false;
        try (java.io.InputStream input = getAssets().open("welcome_backgrounds/" + fileName)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input);
            if (bitmap == null) return false;
            welcomeBackground.setImageDrawable(new android.graphics.drawable.BitmapDrawable(getResources(), bitmap));
            return true;
        } catch (Exception ignored) { return false; }
    }

    private void buildScreen() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(3, 12, 32));

        // صورة الترحيب في أعلى الشاشة، كاملة بلا قص أو تمديد.
        welcomeBackground = new ImageView(this);
        android.content.SharedPreferences welcomePrefs = getSharedPreferences("welcome_designer", MODE_PRIVATE);
        String customWelcomeBackground = welcomePrefs.getString("background", "");
        String bundledWelcomeBackground = welcomePrefs.getString("background_asset", "");
        editableWelcomeArtwork = !customWelcomeBackground.isEmpty() || !bundledWelcomeBackground.isEmpty();
        if (!bundledWelcomeBackground.isEmpty() && loadBundledWelcomeBackground(bundledWelcomeBackground)) {
        } else if (customWelcomeBackground.isEmpty()) {
            welcomeBackground.setImageDrawable(null);
        } else {
            try { welcomeBackground.setImageURI(Uri.parse(customWelcomeBackground));
                if (welcomeBackground.getDrawable() == null) welcomeBackground.setImageDrawable(null);
            } catch (Exception ignored) { welcomeBackground.setImageDrawable(null); }
        }
        welcomeBackground.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );
        welcomeBackground.setAdjustViewBounds(true);
        welcomeBackground.setBackgroundColor(
                Color.rgb(3, 12, 32)
        );
        welcomeBackground.setVisibility(View.VISIBLE);

        FrameLayout.LayoutParams welcomeImageParams =
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL
                );

        welcomeImageParams.topMargin = dp(8);
        root.addView(welcomeBackground, welcomeImageParams);

        // Optional user-selected portrait layer. No personal photo or welcome artwork is bundled by default.
        welcomePortraitFrame = new FrameLayout(this);
        // The outer frame must NOT clip its own ornament. Clip only the photo inside it.
        welcomePortraitFrame.setBackgroundColor(Color.TRANSPARENT);
        welcomePortraitFrame.setClipToOutline(false);
        welcomePortraitFrame.setForeground(new WelcomeFloralFrameDrawable(
                getResources().getDisplayMetrics().density, 0));
        FrameLayout portraitPhotoClip = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable portraitClip = new android.graphics.drawable.GradientDrawable();
        portraitClip.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        portraitClip.setColor(Color.TRANSPARENT);
        portraitPhotoClip.setBackground(portraitClip);
        portraitPhotoClip.setClipToOutline(true);
        FrameLayout.LayoutParams portraitImageParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        portraitImageParams.setMargins(dp(22), dp(22), dp(22), dp(22));
        welcomePortraitImage = new ImageView(this);
        welcomePortraitImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        portraitPhotoClip.addView(welcomePortraitImage, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        welcomePortraitFrame.addView(portraitPhotoClip, portraitImageParams);
        welcomePortraitFrame.setVisibility(View.GONE);
        root.addView(welcomePortraitFrame, new FrameLayout.LayoutParams(1, 1));
        welcomeBackground.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                updateWelcomePortraitBounds());

        // Greeting text is optional and remains blank until the user chooses to enter it.
        welcomeGreetingOverlay = new TextView(this);
        String welcomeGreetingOverride = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                .getString("welcome_greeting_override", "");
        welcomeGreetingOverlay.setText(welcomeGreetingOverride);
        welcomeGreetingOverlay.setVisibility(editableWelcomeArtwork && !welcomeGreetingOverlay.getText().toString().isEmpty() ? View.VISIBLE : View.GONE);
        welcomeGreetingOverlay.setTextColor(Color.rgb(244, 198, 91));
        welcomeGreetingOverlay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25);
        welcomeGreetingOverlay.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        welcomeGreetingOverlay.setGravity(Gravity.CENTER);
        welcomeGreetingOverlay.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        welcomeGreetingOverlay.setShadowLayer(dp(3), 0, dp(2), Color.BLACK);
        welcomeGreetingOverlay.setPadding(dp(18), dp(4), dp(18), dp(4));
        welcomeGreetingOverlay.setBackground(createWelcomeLuxuryPanel());
        // Greeting is a real editable layer above the clean background artwork.
        root.addView(welcomeGreetingOverlay, new FrameLayout.LayoutParams(1, 1));

        // Editable text layers positioned from the original complete welcome artwork.
        welcomeBrandOverlay = createWelcomeTextLayer(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                .getString("brand_text", "Abo Ezzat"), Color.rgb(247, 196, 82), true);
        welcomeBrandTvIconOverlay = createWelcomeTextLayer("", Color.rgb(247, 196, 82), true);
        welcomeBrandTvIconOverlay.setBackground(new WelcomeTelevisionDrawable(
                getResources().getDisplayMetrics().density));
        welcomeBrandSubtitleOverlay = createWelcomeTextLayer(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                .getString("brand_subtitle", "R E C E I V E R"), Color.rgb(232, 236, 245), false);
        welcomeStatusHeadingOverlay = createWelcomeTextLayer(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                .getString("status_heading", "جهاز الاستقبال جاهز"), Color.WHITE, true);
        WelcomeWifiDrawable wifiGlyph = new WelcomeWifiDrawable(getResources().getDisplayMetrics().density);
        wifiGlyph.setBounds(0, 0, dp(30), dp(30));
        welcomeStatusHeadingOverlay.setCompoundDrawablesRelative(wifiGlyph, null, null, null);
        welcomeStatusHeadingOverlay.setCompoundDrawablePadding(dp(4));
        welcomeStatusHintOverlay = createWelcomeTextLayer(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                .getString("status_hint", "في انتظار الرابط من جهازك الصغير..."), Color.rgb(230, 235, 245), false);
        welcomeRemembranceOverlay = createWelcomeTextLayer(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                .getString("remembrance_text", "سبحان الله وبحمده سبحان الله العظيم"), Color.rgb(255, 218, 133), true);
        welcomeRemembranceOverlay.setShadowLayer(dp(3), 0, dp(2), Color.BLACK);
        welcomeRemembranceOverlay.setPadding(dp(10), 0, dp(10), 0);
        welcomeRemembranceOverlay.setBackground(createWelcomeLuxuryPanel());
        root.addView(welcomeBrandOverlay, new FrameLayout.LayoutParams(1, 1));
        root.addView(welcomeBrandTvIconOverlay, new FrameLayout.LayoutParams(1, 1));
        root.addView(welcomeBrandSubtitleOverlay, new FrameLayout.LayoutParams(1, 1));
        root.addView(welcomeStatusHeadingOverlay, new FrameLayout.LayoutParams(1, 1));
        root.addView(welcomeStatusHintOverlay, new FrameLayout.LayoutParams(1, 1));
        root.addView(welcomeRemembranceOverlay, new FrameLayout.LayoutParams(1, 1));
        setEditableWelcomeLayersVisible(editableWelcomeArtwork);
        applySavedPortrait(welcomePortraitImage, true);
        String savedWelcomePortrait = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                .getString("welcome_portrait_uri", "");
        welcomePortraitFrame.setVisibility(savedWelcomePortrait == null || savedWelcomePortrait.isEmpty()
                ? View.GONE : View.VISIBLE);
        welcomeBackground.post(() -> { updateWelcomePortraitBounds(); applySavedWelcomeElements(); });

        welcomeScreen = new LinearLayout(this);
        welcomeScreen.setVisibility(View.GONE);

        root.addView(welcomeScreen, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // معلومات السيرفر.
        connectionCard = new LinearLayout(this);
        connectionCard.setOrientation(LinearLayout.VERTICAL);
        connectionCard.setGravity(Gravity.CENTER);
        connectionCard.setPadding(
                dp(8), dp(5), dp(8), dp(5)
        );

        connectionCard.setBackground(roundedBackground(
                Color.argb(232, 5, 12, 32),
                Color.rgb(242, 190, 76),
                18
        ));

        connectionCard.setElevation(dp(8));

        connectionBrandText = makeText(
                getSharedPreferences("welcome_designer", MODE_PRIVATE).getString("card_brand", "ABO EZZAT • RECEIVER"),
                10, Color.rgb(244, 198, 91), true
        );

        connectionBrandText.setLetterSpacing(0.12f);
        connectionCard.addView(connectionBrandText,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                ));

        connectionHeadingText = makeText(
                getSharedPreferences("receiver_settings", MODE_PRIVATE)
                        .getString("welcome_greeting_override", ""),
                15,
                Color.WHITE,
                true
        );

        LinearLayout.LayoutParams headingParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        headingParams.topMargin = dp(2);
        connectionCard.addView(connectionHeadingText, headingParams);

        receiverStatusText = makeText(
                getSharedPreferences("welcome_designer", MODE_PRIVATE).getString("card_status", "● الاستقبال يعمل..."),
                11, Color.rgb(225, 200, 145), true
        );

        LinearLayout.LayoutParams statusParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        statusParams.topMargin = dp(6);
        connectionCard.addView(receiverStatusText, statusParams);

        ipText = makeText(
                "IP: جارٍ التحديد...",
                11,
                Color.WHITE,
                true
        );

        ipText.setTextIsSelectable(false);
        ipText.setFocusable(false);
        ipText.setClickable(false);
        ipText.setLongClickable(false);
        ipText.setContentDescription("عنوان IP الخاص بالريسيفر للعرض فقط");

        LinearLayout.LayoutParams ipParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        ipParams.topMargin = dp(4);
        connectionCard.addView(ipText, ipParams);

        connectionPortText = makeText(
                getSharedPreferences("welcome_designer", MODE_PRIVATE).getString("card_port_label", "PORT:")
                        + " " + getSharedPreferences("receiver_settings", MODE_PRIVATE).getInt("receiver_port", 8081),
                10, Color.rgb(244, 198, 91), true
        );

        connectionPortText.setTextIsSelectable(false);
        LinearLayout.LayoutParams portParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        portParams.topMargin = dp(2);
        connectionCard.addView(connectionPortText, portParams);

        connectionInstructionsText = makeText(
                getSharedPreferences("welcome_designer", MODE_PRIVATE).getString("card_hint", "اتصل بنفس الشبكة"),
                9, Color.rgb(211, 195, 160), false
        );

        LinearLayout.LayoutParams instructionParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        instructionParams.topMargin = dp(3);
        connectionCard.addView(connectionInstructionsText, instructionParams);
        applyConnectionCardTextStyle();

        // بطاقة صغيرة في أقصى أسفل اليمين، دون تغيير صورة الخلفية.
        boolean compactPhoneLayout = !isTelevisionDevice()
                && getResources().getConfiguration().smallestScreenWidthDp < 600;
        FrameLayout.LayoutParams cardParams =
                new FrameLayout.LayoutParams(
                        dp(compactPhoneLayout ? 190 : 230),
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        // Use physical RIGHT: END resolves to the left in RTL Arabic layouts.
                        Gravity.BOTTOM | Gravity.RIGHT
                );

        cardParams.setMargins(
                dp(8),
                dp(8),
                dp(compactPhoneLayout ? 12 : 8),
                dp(compactPhoneLayout ? 16 : 12)
        );

        // بطاقة معلومات الاتصال ظاهرة أسفل اليمين للقراءة فقط دون أي تفاعل.
        connectionCard.setFocusable(false);
        connectionCard.setClickable(false);
        connectionCard.setLongClickable(false);
        ipText.setFocusable(false);
        ipText.setClickable(false);
        ipText.setLongClickable(false);
        ipText.setTextIsSelectable(false);
        ipText.setContentDescription("عنوان IP الخاص بالريسيفر للعرض فقط");
        connectionPortText.setFocusable(false);
        connectionPortText.setClickable(false);
        connectionPortText.setLongClickable(false);
        connectionPortText.setTextIsSelectable(false);
        root.addView(connectionCard, cardParams);
        connectionCard.setVisibility(View.VISIBLE);

        // أزرار رئيسية متجاورة لتسهيل الوصول بالريموت: الإعدادات ثم المتصفح.
        settingsHomeButton = makeText("⚙", 25, Color.rgb(244, 198, 91), true);
        browserHomeButton = makeText("🌐", 23, Color.WHITE, true);
        shareHomeButton = makeText("📂", 23, Color.rgb(110, 220, 190), true);
        TextView settingsButton = settingsHomeButton;
        settingsButton.setId(View.generateViewId());
        browserHomeButton.setId(View.generateViewId());
        boolean compactPlayerChrome = !isTelevisionDevice()
                && getResources().getConfiguration().smallestScreenWidthDp < 600;
        int homeActionSize = dp(compactPlayerChrome ? 44 : 52);
        TextView[] homeButtons = {settingsButton, browserHomeButton, shareHomeButton};
        for (TextView homeButton : homeButtons) {
            homeButton.setGravity(Gravity.CENTER);
            homeButton.setFocusable(true);
            homeButton.setFocusableInTouchMode(true);
            homeButton.setClickable(true);
            homeButton.setPadding(dp(4), dp(3), dp(4), dp(3));
            if (android.os.Build.VERSION.SDK_INT >= 26) homeButton.setDefaultFocusHighlightEnabled(false);
            homeButton.setBackground(browserFocusBackground(Color.rgb(20, 34, 61), Color.rgb(184, 135, 44), 12, false));
            homeButton.setOnFocusChangeListener((v, focused) -> {
                v.setScaleX(focused ? 1.05f : 1f);
                v.setScaleY(focused ? 1.05f : 1f);
                v.setElevation(focused ? dp(5) : 0);
                v.setBackground(browserFocusBackground(
                        focused ? Color.argb(48, 105, 185, 255) : Color.rgb(20, 34, 61),
                        focused ? Color.rgb(244, 198, 91) : Color.rgb(184, 135, 44), 12, focused));
            });
        }
        settingsButton.setContentDescription("الإعدادات");
        browserHomeButton.setContentDescription("المتصفح");
        shareHomeButton.setContentDescription("مشاركة الملفات");
        settingsButton.setNextFocusLeftId(browserHomeButton.getId());
        browserHomeButton.setNextFocusRightId(settingsButton.getId());
        shareHomeButton.setNextFocusRightId(browserHomeButton.getId());
        browserHomeButton.setNextFocusLeftId(shareHomeButton.getId());
        settingsButton.setOnClickListener(v -> showReceiverSettings());
        browserHomeButton.setOnClickListener(v -> browserShortcut.performClick());
        shareHomeButton.setOnClickListener(v -> showInternalShareHub());
        FrameLayout.LayoutParams settingsButtonParams = new FrameLayout.LayoutParams(
                homeActionSize, homeActionSize, Gravity.TOP | Gravity.END);
        settingsButtonParams.setMargins(dp(8), dp(10), dp(10), dp(8));
        root.addView(settingsButton, settingsButtonParams);
        FrameLayout.LayoutParams browserHomeParams = new FrameLayout.LayoutParams(
                homeActionSize, homeActionSize, Gravity.TOP | Gravity.END);
        browserHomeParams.setMargins(dp(8), dp(10), dp(compactPlayerChrome ? 62 : 70), dp(8));
        root.addView(browserHomeButton, browserHomeParams);
        FrameLayout.LayoutParams shareHomeParams = new FrameLayout.LayoutParams(
                homeActionSize, homeActionSize, Gravity.TOP | Gravity.END);
        shareHomeParams.setMargins(dp(8), dp(10), dp(compactPlayerChrome ? 114 : 130), dp(8));
        root.addView(shareHomeButton, shareHomeParams);

        // Amazon Fire TV keeps its proven SurfaceView path. Several generic Android TV
        // boxes have vendor compositor/SurfaceView quirks that can leave the first frame
        // frozen; use TextureView on those boxes while keeping phones unchanged.
        boolean useTvSurfaceView = isTelevisionHardware() && isAmazonFireTvOrFireDevice();
        int playerLayout = useTvSurfaceView
                ? R.layout.player_view_surface
                : R.layout.player_view_texture;
        Log.i(TAG, "Player output surface=" + (useTvSurfaceView ? "SurfaceView" : "TextureView")
                + ", manufacturer=" + android.os.Build.MANUFACTURER
                + ", model=" + android.os.Build.MODEL
                + ", device=" + android.os.Build.DEVICE);
        playerView = (PlayerView) getLayoutInflater().inflate(playerLayout, root, false);
        playerView.setUseController(true);
        // Hide the native controls exactly two seconds after playback or the last interaction.
        playerView.setControllerShowTimeoutMs(2000);
        playerView.setControllerHideOnTouch(true);
        // A tap on the video surface reveals the complete controller again.
        // Media3's 2-second timeout then hides both native controls and mirrored overlays.
        playerView.setOnClickListener(v -> showPlayerController());
        playerView.setResizeMode(getPlayerSettingsPrefs().getInt("resize_mode",
                                        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT));
        playerView.setVisibility(View.GONE);
        playerView.setBackgroundColor(Color.BLACK);

        root.addView(playerView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Audio-only playback gets a proper now-playing surface instead of a blank video canvas.
        LinearLayout audioPanel = new LinearLayout(this);
        audioPanel.setOrientation(LinearLayout.VERTICAL);
        audioPanel.setGravity(Gravity.CENTER);
        audioPanel.setPadding(dp(24), dp(24), dp(24), dp(24));
        audioPanel.setBackgroundColor(Color.TRANSPARENT);
        audioPanel.setClickable(false);
        audioArtworkView = new ImageView(this);
        audioArtworkView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        audioArtworkView.setImageResource(android.R.drawable.ic_media_play);
        audioArtworkView.setColorFilter(Color.WHITE);
        GradientDrawable artworkBackground = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(19, 105, 132), Color.rgb(43, 48, 83)});
        artworkBackground.setCornerRadius(dp(22));
        audioArtworkView.setBackground(artworkBackground);
        audioArtworkView.setClipToOutline(true);
        LinearLayout.LayoutParams artworkParams = new LinearLayout.LayoutParams(dp(180), dp(180));
        artworkParams.bottomMargin = dp(24);
        audioPanel.addView(audioArtworkView, artworkParams);
        audioTitleView = makeText("يتم الآن تشغيل مقطع صوتي", 22, Color.WHITE, true);
        audioTitleView.setGravity(Gravity.CENTER);
        audioTitleView.setMaxLines(2);
        audioPanel.addView(audioTitleView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        audioArtistView = makeText("أبو عزت ريسيفر", 15, 0xFF9FB2CC, false);
        audioArtistView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams artistParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        artistParams.topMargin = dp(8);
        audioPanel.addView(audioArtistView, artistParams);
        audioNowPlayingPanel = audioPanel;
        audioNowPlayingPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams audioPanelParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(audioNowPlayingPanel, audioPanelParams);

        // Clear on-screen feedback while Media3 fills the startup/rebuffer safety buffer.
        playerBufferingOverlay = new FrameLayout(this);
        playerBufferingOverlay.setVisibility(View.GONE);
        playerBufferingOverlay.setClickable(false);
        playerBufferingOverlay.setFocusable(false);
        LinearLayout bufferingCard = new LinearLayout(this);
        bufferingCard.setOrientation(LinearLayout.VERTICAL);
        bufferingCard.setGravity(Gravity.CENTER);
        bufferingCard.setPadding(dp(24), dp(18), dp(24), dp(18));
        GradientDrawable bufferingBackground = new GradientDrawable();
        bufferingBackground.setColor(Color.argb(220, 18, 22, 30));
        bufferingBackground.setCornerRadius(dp(16));
        bufferingCard.setBackground(bufferingBackground);
        playerBufferingProgress = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        playerBufferingProgress.setMax(100);
        playerBufferingProgress.setProgress(0);
        playerBufferingProgress.setIndeterminate(false);
        LinearLayout.LayoutParams bufferingProgressParams = new LinearLayout.LayoutParams(
                dp(240), dp(9));
        bufferingProgressParams.gravity = Gravity.CENTER_HORIZONTAL;
        bufferingCard.addView(playerBufferingProgress, bufferingProgressParams);
        playerBufferingText = makeText("جاري تجهيز الفيديو...", 17, Color.WHITE, true);
        playerBufferingText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bufferingTextParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bufferingTextParams.topMargin = dp(12);
        bufferingCard.addView(playerBufferingText, bufferingTextParams);
        FrameLayout.LayoutParams bufferingCardParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        playerBufferingOverlay.addView(bufferingCard, bufferingCardParams);
        root.addView(playerBufferingOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // أدوات المشغل مستقلة عن أزرار التطبيق الرئيسية، وتظهر مع شريط التحكم فقط.
        playerSubtitleButton = makeText("CC", 15, Color.WHITE, true);
        playerSubtitleButton.setGravity(Gravity.CENTER);
        playerSubtitleButton.setFocusable(true);
        playerSubtitleButton.setFocusableInTouchMode(true);
        playerSubtitleButton.setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) playerSubtitleButton.setDefaultFocusHighlightEnabled(false);
        playerSubtitleButton.setBackground(browserFocusBackground(
                Color.TRANSPARENT, Color.TRANSPARENT, 12, false));
        playerSubtitleButton.setOnFocusChangeListener((view, focused) -> {
            view.setBackground(browserFocusBackground(
                    focused ? Color.argb(48, 105, 185, 255) : Color.TRANSPARENT,
                    focused ? Color.rgb(244, 198, 91) : Color.TRANSPARENT, 12, focused));
            view.setElevation(focused ? dp(4) : 0);
            view.setScaleX(focused ? 1.04f : 1f);
            view.setScaleY(focused ? 1.04f : 1f);
        });
        playerSubtitleButton.setVisibility(View.GONE);
        playerSubtitleButton.setMinWidth(dp(46));
        playerSubtitleButton.setMinHeight(dp(44));
        playerSubtitleButton.setId(View.generateViewId());
        playerSubtitleButton.setContentDescription("البحث عن ترجمة عربية");
        playerSubtitleButton.setOnClickListener(v -> searchAndApplyArabicSubtitle());
        playerSubtitleButton.setNextFocusRightId(playerDownloadButton == null ? View.NO_ID : playerDownloadButton.getId());
        playerSubtitleButton.setOnLongClickListener(v -> {
            promptSubtitleTitleAndSearch();
            return true;
        });
        int subtitleEndMargin = compactPlayerChrome ? dp(114) : dp(130);
        FrameLayout.LayoutParams playerSubtitleParams = new FrameLayout.LayoutParams(
                dp(46), dp(44), Gravity.TOP | Gravity.END);
        playerSubtitleParams.setMargins(dp(8), dp(10), subtitleEndMargin, dp(8));
        root.addView(playerSubtitleButton, playerSubtitleParams);

        playerSettingsButton = makeText("⚙", 24, Color.WHITE, true);
        playerSettingsButton.setGravity(Gravity.CENTER);
        playerSettingsButton.setFocusable(true);
        playerSettingsButton.setFocusableInTouchMode(true);
        playerSettingsButton.setClickable(true);
        playerSettingsButton.setMinWidth(dp(46));
        playerSettingsButton.setMinHeight(dp(44));
        playerSettingsButton.setId(View.generateViewId());
        playerSettingsButton.setContentDescription("إعدادات المشغل");
        playerSettingsButton.setBackground(browserFocusBackground(Color.TRANSPARENT, Color.TRANSPARENT, 12, false));
        playerSettingsButton.setOnFocusChangeListener((v, focused) -> v.setBackground(browserFocusBackground(
                focused ? Color.argb(48, 105, 185, 255) : Color.TRANSPARENT,
                focused ? Color.rgb(244, 198, 91) : Color.TRANSPARENT, 12, focused)));
        playerSettingsButton.setOnClickListener(v -> showPlaybackSettingsDialog());
        playerSettingsButton.setNextFocusLeftId(playerDownloadButton == null ? View.NO_ID : playerDownloadButton.getId());
        FrameLayout.LayoutParams playerSettingsParams = new FrameLayout.LayoutParams(
                dp(46), dp(44), Gravity.TOP | Gravity.END);
        playerSettingsParams.setMargins(dp(8), dp(10), dp(62), dp(8));
        root.addView(playerSettingsButton, playerSettingsParams);
        // Player settings are hidden on the home screen; playback/image flows reveal them.
        playerSettingsButton.setVisibility(View.GONE);

        playerDownloadButton = makeText("⬇", 24, Color.WHITE, true);
        playerDownloadButton.setGravity(Gravity.CENTER);
        playerDownloadButton.setFocusable(true);
        playerDownloadButton.setFocusableInTouchMode(true);
        playerDownloadButton.setClickable(true);
        playerDownloadButton.setMinWidth(dp(46));
        playerDownloadButton.setMinHeight(dp(44));
        playerDownloadButton.setId(View.generateViewId());
        playerDownloadButton.setContentDescription("تنزيل الوسائط");
        playerDownloadButton.setBackground(browserFocusBackground(Color.TRANSPARENT, Color.TRANSPARENT, 12, false));
        playerDownloadButton.setOnFocusChangeListener((v, focused) -> v.setBackground(browserFocusBackground(
                focused ? Color.argb(48, 105, 185, 255) : Color.TRANSPARENT,
                focused ? Color.rgb(244, 198, 91) : Color.TRANSPARENT, 12, focused)));
        playerDownloadButton.setOnClickListener(v -> showCurrentPlaybackDownloadOptions());
        playerDownloadButton.setNextFocusRightId(playerSettingsButton == null ? View.NO_ID : playerSettingsButton.getId());
        playerDownloadButton.setNextFocusLeftId(playerSubtitleButton == null ? View.NO_ID : playerSubtitleButton.getId());
        FrameLayout.LayoutParams playerDownloadParams = new FrameLayout.LayoutParams(
                dp(46), dp(44), Gravity.TOP | Gravity.END);
        playerDownloadParams.setMargins(dp(8), dp(10), dp(compactPlayerChrome ? 166 : 182), dp(8));
        root.addView(playerDownloadButton, playerDownloadParams);
        // Download is a player action, never a home-screen shortcut.
        playerDownloadButton.setVisibility(View.GONE);
        playerSubtitleButton.setNextFocusRightId(playerDownloadButton.getId());
        playerDownloadButton.setNextFocusRightId(playerSettingsButton.getId());
        playerDownloadButton.setNextFocusLeftId(playerSubtitleButton.getId());
        playerSettingsButton.setNextFocusLeftId(playerDownloadButton.getId());

        // These overlays must sit above the full-screen PlayerView on phones and TVs.
        settingsHomeButton.bringToFront();
        browserHomeButton.bringToFront();
        playerSubtitleButton.bringToFront();
        playerSettingsButton.bringToFront();
        playerDownloadButton.bringToFront();

        playerView.post(() -> {
            View nativeSettings = playerView.findViewById(androidx.media3.ui.R.id.exo_settings);
            if (nativeSettings != null) {
                nativeSettings.setVisibility(View.GONE);
                nativeSettings.setFocusable(false);
                nativeSettings.setClickable(false);
            }
            playerSubtitleControlButton = playerView.findViewById(R.id.abo_player_subtitle);
            playerDownloadControlButton = playerView.findViewById(R.id.abo_player_download);
            playerSettingsControlButton = playerView.findViewById(R.id.abo_player_settings);
            playerQualityControlButton = playerView.findViewById(R.id.abo_player_quality);
            playerRepeatControlButton = playerView.findViewById(R.id.abo_player_repeat);
            managedQueueNextButton = playerView.findViewById(R.id.abo_queue_next);
            if (managedQueueNextButton != null) {
                managedQueueNextButton.setOnClickListener(v -> {
                    if (managedQueueActive) advanceManagedQueue();
                });
            }
            updateManagedQueueNextButton();
            if (playerSubtitleControlButton != null) {
                playerSubtitleControlButton.setOnClickListener(v -> showSubtitleOptionsDialog());
            }
            if (playerDownloadControlButton != null) {
                playerDownloadControlButton.setOnClickListener(v -> showCurrentPlaybackDownloadOptions());
            }
            if (playerSettingsControlButton != null) {
                playerSettingsControlButton.setOnClickListener(v -> showPlaybackSettingsDialog());
            }
            if (playerQualityControlButton != null) {
                playerQualityControlButton.setOnClickListener(v -> cyclePlaybackQuality());
                updatePlaybackQualityControl();
            }
            if (playerRepeatControlButton != null) {
                playerRepeatControlButton.setOnClickListener(v -> cyclePlaybackRepeatMode());
                updatePlaybackRepeatControl();
            }
        });
        playerView.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener) visibility -> {
            boolean controlsVisible = visibility == View.VISIBLE
                    && playerView != null && playerView.getVisibility() == View.VISIBLE;
            playerControllerVisible = controlsVisible;
            keepPersistentBrandBadgeOnTop();
            if (controlsVisible) {
                schedulePlayerControllerAutoHide();
            } else {
                playerControlsHandler.removeCallbacks(hidePlayerControlsRunnable);
            }
            // أزرار التطبيق الرئيسية لا تظهر مطلقًا فوق المشغل، ولا نخفيها بعد العودة للرئيسية.
            boolean mediaSurfaceActive = playerView != null && playerView.getVisibility() == View.VISIBLE;
            if (mediaSurfaceActive) {
                if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
                if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
                if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
            }
            // Video controls live together below the seek bar inside the controller.
            // The old floating overlays stay hidden during video playback.
            if (playerSubtitleButton != null) playerSubtitleButton.setVisibility(View.GONE);
            if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
            if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
            if (playerSubtitleControlButton != null) {
                playerSubtitleControlButton.setVisibility(controlsVisible && currentPlaybackHasVideo
                        ? View.VISIBLE : View.GONE);
            }
            if (playerQualityControlButton != null) {
                playerQualityControlButton.setVisibility(controlsVisible && currentPlaybackHasVideo
                        ? View.VISIBLE : View.GONE);
            }
            updateManagedQueueNextButton();
        });
        // Give every native controller button the same remote-focus treatment.
        playerView.post(this::stylePlayerControllerFocus);

        // عرض الصور المستقبلة مع الحفاظ على أبعادها.
        imageView = new ImageView(this);
        imageView.setVisibility(View.GONE);
        imageView.setBackgroundColor(Color.BLACK);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setFocusable(true);
        imageView.setFocusableInTouchMode(true);
        imageView.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    showImageControls();
                    imageDownX = event.getX();
                    imageDownY = event.getY();
                    imageGestureStartX = imagePanX;
                    imageGestureStartY = imagePanY;
                    imageDragging = false;
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (imageZoomScale > 1.0f) {
                        float dx = event.getX() - imageDownX;
                        float dy = event.getY() - imageDownY;
                        if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) imageDragging = true;
                        imagePanX = imageGestureStartX + dx;
                        imagePanY = imageGestureStartY + dy;
                        applyImageTransform();
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    if (!imageDragging && imageZoomScale <= 1.0f) {
                        imageZoomScale = 2.0f;
                        applyImageTransform();
                    } else if (!imageDragging && imageZoomScale > 1.0f) {
                        resetImageTransform();
                    }
                    return true;
                default:
                    return true;
            }
        });

        root.addView(imageView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Image transport controls mirror the video control row: previous, play/pause, next, settings.
        imagePlaybackControls = new LinearLayout(this);
        imagePlaybackControls.setOrientation(LinearLayout.HORIZONTAL);
        imagePlaybackControls.setGravity(Gravity.CENTER);
        imagePlaybackControls.setPadding(dp(10), dp(8), dp(10), dp(8));
        imagePlaybackControls.setBackground(roundedBackground(
                Color.argb(242, 8, 15, 29), Color.argb(210, 38, 215, 232), 22));
        imagePreviousControl = makeImageControl("⏮");
        imagePlayPauseControl = makeImageControl("▶");
        imageNextControl = makeImageControl("⏭");
        imageSettingsControl = makeImageControl("⚙");
        imagePlayPauseControl.setBackground(roundedBackground(
                Color.argb(255, 20, 73, 87), Color.rgb(242, 190, 76), 14));
        LinearLayout.LayoutParams imageControlParams = new LinearLayout.LayoutParams(dp(50), dp(46));
        imageControlParams.setMargins(dp(3), 0, dp(3), 0);
        imagePlaybackControls.addView(imagePreviousControl, new LinearLayout.LayoutParams(imageControlParams));
        imagePlaybackControls.addView(imagePlayPauseControl, new LinearLayout.LayoutParams(imageControlParams));
        imagePlaybackControls.addView(imageNextControl, new LinearLayout.LayoutParams(imageControlParams));
        imagePlaybackControls.addView(imageSettingsControl, new LinearLayout.LayoutParams(imageControlParams));
        FrameLayout.LayoutParams imageControlsParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        imageControlsParams.bottomMargin = dp(28);
        root.addView(imagePlaybackControls, imageControlsParams);
        imagePlaybackControls.setVisibility(View.GONE);
        imagePreviousControl.setOnClickListener(v -> navigateReceivedImage(-1));
        imageNextControl.setOnClickListener(v -> navigateReceivedImage(1));
        imagePlayPauseControl.setOnClickListener(v -> toggleImageSlideshow());
        imageSettingsControl.setOnClickListener(v -> showImageSettingsDialog());

        imageLoading = new ProgressBar(this);
        imageLoading.setVisibility(View.GONE);

        FrameLayout.LayoutParams loadingParams =
                new FrameLayout.LayoutParams(
                        dp(56),
                        dp(56),
                        Gravity.CENTER
                );

        root.addView(imageLoading, loadingParams);

        // Optional TV browser shortcut, pinned to the lower-left corner.
        // It only appears after direct media resolution fails; it never opens automatically.
        browserShortcut = makeText("🌐  المتصفح", 14, Color.WHITE, true);
        browserShortcut.setPadding(dp(18), dp(10), dp(18), dp(10));
        browserShortcut.setBackground(roundedBackground(
                Color.argb(235, 17, 27, 49), Color.rgb(184, 135, 44), 24));
        browserShortcut.setFocusable(true);
        browserShortcut.setClickable(true);
        browserShortcut.setVisibility(View.VISIBLE);
        browserShortcut.setOnClickListener(v -> openTvBrowser());

        // Keep the original shortcut available internally, but the visible home entry
        // is the compact top-row browser icon beside Settings.
        browserShortcut.setVisibility(View.GONE);
        // The old lower-left browser shortcut is deliberately not attached to the screen.

        addPersistentBrandBadge();
        setContentView(root);
        applyPresentationModeToViewTree(root);
        if (compactPlayerChrome) {
            root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                applyMobileHomeLayout();
            });
            root.post(this::applyMobileHomeLayout);
        }
        settingsButton.requestFocus();
    }

    // يختار عنوان شبكة Wi-Fi/Ethernet الفعلية، ويتجاهل VPN وواجهات البروكسي.
    // لا نستخدم getActiveNetwork() وحدها لأنها قد تشير إلى VPN.
    private String getCurrentIpAddress() {
        // Read the IP assigned to the device's actual Wi-Fi connection first.
        // This avoids accidentally displaying a proxy/VPN/tunnel interface address.
        try {
            WifiManager wifiManager =
                    (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wifiManager != null) {
                int wifiIp = wifiManager.getConnectionInfo().getIpAddress();
                if (wifiIp != 0) {
                    String primaryWifiIp = String.format(Locale.US, "%d.%d.%d.%d",
                            wifiIp & 0xff,
                            (wifiIp >> 8) & 0xff,
                            (wifiIp >> 16) & 0xff,
                            (wifiIp >> 24) & 0xff);
                    if (!"0.0.0.0".equals(primaryWifiIp)) return primaryWifiIp;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not read primary Wi-Fi IP directly", e);
        }

        ConnectivityManager cm =
                (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        if (cm != null) {
            try {
                Network[] networks = cm.getAllNetworks();

                // الأولوية لشبكة Wi-Fi الحقيقية، ثم Ethernet.
                for (int wantedTransport : new int[] {
                        android.net.NetworkCapabilities.TRANSPORT_WIFI,
                        android.net.NetworkCapabilities.TRANSPORT_ETHERNET
                }) {
                    for (Network network : networks) {
                        android.net.NetworkCapabilities caps =
                                cm.getNetworkCapabilities(network);
                        if (caps == null
                                || !caps.hasTransport(wantedTransport)
                                || caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) {
                            continue;
                        }

                        LinkProperties properties = cm.getLinkProperties(network);
                        String ip = getPrivateIpv4FromLinkProperties(properties);
                        if (ip != null) return ip;
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not inspect Wi-Fi/Ethernet network IP", e);
            }
        }

        // Fallback لأجهزة TV التي لا تعرض LinkProperties بشكل صحيح.
        // استبعاد أسماء واجهات VPN/tunnel/proxy قبل فحص عناوينها.
        try {
            Enumeration<NetworkInterface> interfaces =
                    NetworkInterface.getNetworkInterfaces();

            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || isVirtualTunnelInterface(ni.getName())) {
                    continue;
                }

                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (isUsablePrivateIpv4(address)) return address.getHostAddress();
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not enumerate network interfaces", e);
        }

        return null;
    }

    private String getPrivateIpv4FromLinkProperties(LinkProperties properties) {
        if (properties == null) return null;
        for (android.net.LinkAddress linkAddress : properties.getLinkAddresses()) {
            InetAddress address = linkAddress.getAddress();
            if (isUsablePrivateIpv4(address)) return address.getHostAddress();
        }
        return null;
    }

    private boolean isUsablePrivateIpv4(InetAddress address) {
        return address instanceof Inet4Address
                && !address.isLoopbackAddress()
                && !address.isLinkLocalAddress()
                && address.isSiteLocalAddress();
    }

    private boolean isVirtualTunnelInterface(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith("tun")
                || n.startsWith("tap")
                || n.startsWith("ppp")
                || n.startsWith("wg")
                || n.startsWith("ipsec")
                || n.startsWith("vpn")
                || n.startsWith("v4-")
                || n.startsWith("clat");
    }

    private void applyConnectionCardTextStyle() {
        if (connectionCard == null) return;
        android.content.SharedPreferences p = getSharedPreferences("welcome_designer", MODE_PRIVATE);
        float scale = Math.max(0.7f, Math.min(2.2f, p.getFloat("card_text_scale", 1f)));
        int palette = p.getInt("card_text_palette", 0);
        int gold = Color.rgb(244, 198, 91), white = Color.WHITE;
        TextView[] views = {connectionBrandText, connectionHeadingText, receiverStatusText, ipText, connectionPortText, connectionInstructionsText};
        float[] base = {10f, 15f, 11f, 11f, 10f, 9f};
        for (int i=0;i<views.length;i++) if (views[i]!=null) {
            views[i].setTextSize(base[i]*scale);
            if (palette==1) views[i].setTextColor(white);
            else if (palette==2) views[i].setTextColor(gold);
            else if (palette==3) views[i].setTextColor(Color.rgb(135,210,255));
            else views[i].setTextColor((i==0||i==4)?gold:(i==1||i==3)?white:(i==2?Color.rgb(225,200,145):Color.rgb(211,195,160)));
        }
    }

    // Keep the complete Home screen (including its information/IP card) mounted
    // as a stable underlay. Opaque media surfaces and their controls are the foreground.
    private void hideHomeConnectionCardForPlayback() {
        // Intentionally do not hide or rebuild Home views during playback.
    }

    private void updateConnectionInfo() {
        if (ipText == null) return;

        String ip = getCurrentIpAddress();

        String ipLabel = getSharedPreferences("welcome_designer", MODE_PRIVATE).getString("card_ip_label", "IP الحالي:");
        if (ip == null || ip.trim().isEmpty()) {
            ipText.setText(ipLabel + " غير متاح — اتصل بالشبكة");
        } else {
            ipText.setText(ipLabel + " " + ip + ":" + getSharedPreferences("receiver_settings", MODE_PRIVATE).getInt("receiver_port", 8081));
        }
        if (connectionPortText != null) {
            connectionPortText.setText(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                    .getString("card_port_label", "PORT:") + " "
                    + getSharedPreferences("receiver_settings", MODE_PRIVATE).getInt("receiver_port", 8081));
        }
    }

    private boolean isXBrowserPage(String value) {
        if (value == null || value.trim().isEmpty() || value.length() > 8192) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!("http".equals(scheme) || "https".equals(scheme))) return false;
            return host.equals("x.com") || host.endsWith(".x.com")
                    || host.equals("twitter.com") || host.endsWith(".twitter.com");
        } catch (Exception ignored) {
            return false;
        }
    }

    // X is a single-page app: pushState and replaceState do not trigger WebView page callbacks.
    private void injectReceiverXRouteTracker(WebView view) {
        if (view == null) return;
        String js = "(function(){try{"
                + "var h=(location.hostname||'').toLowerCase();"
                + "if(!(h==='x.com'||h.endsWith('.x.com')||h==='twitter.com'||h.endsWith('.twitter.com')))return;"
                + "if(window.__aboReceiverXRouteV1)return;window.__aboReceiverXRouteV1=true;"
                + "var last='';"
                + "function report(){try{var u=String(location.href||'');"
                + "if(!/^https?:\\/\\//i.test(u)||u.length>8192||u===last)return;"
                + "last=u;var t=String(document.title||'').slice(0,160);"
                + "if(window.AboEzzatBridge&&window.AboEzzatBridge.onXPageChanged)"
                + "window.AboEzzatBridge.onXPageChanged(u,t);"
                + "}catch(e){}}"
                + "function wrap(k){try{var original=history[k];if(typeof original!=='function'||original.__aboXWrapped)return;"
                + "var wrapped=function(){var result=original.apply(this,arguments);setTimeout(report,0);return result;};"
                + "wrapped.__aboXWrapped=true;history[k]=wrapped;}catch(e){}}"
                + "wrap('pushState');wrap('replaceState');"
                + "window.addEventListener('popstate',report,true);"
                + "window.addEventListener('hashchange',report,true);"
                + "window.addEventListener('pageshow',report,true);"
                + "report();"
                + "if(!window.__aboReceiverXRouteTimer)window.__aboReceiverXRouteTimer=setInterval(report,900);"
                + "if(window.MutationObserver&&document.documentElement&&!window.__aboReceiverXTitleObserver){"
                + "window.__aboReceiverXTitleObserver=new MutationObserver(function(){if(String(document.title||'').length)report();});"
                + "try{window.__aboReceiverXTitleObserver.observe(document.querySelector('title')||document.documentElement,{childList:true,subtree:true,characterData:true});}catch(e){}}"
                + "}catch(e){}})();";
        view.evaluateJavascript(js, null);
    }

    private boolean isYouTubeUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String host = uri.getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("youtu.be")
                    || host.equals("youtube.com")
                    || host.endsWith(".youtube.com")
                    || host.equals("youtube-nocookie.com")
                    || host.endsWith(".youtube-nocookie.com");
        } catch (Exception ignored) {
            return false;
        }
    }

    // X/Twitter uses a shared video CDN for MP4, HLS and separate audio renditions.
    // Keep the checks host- and scheme-scoped so ordinary twimg images are never captured.
    private boolean isXVideoCdnRequest(String value) {
        if (value == null || value.length() > 8192) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            boolean xCdn = host.equals("video.twimg.com")
                    || (host.endsWith(".twimg.com") && host.startsWith("video."));
            return "https".equalsIgnoreCase(uri.getScheme()) && xCdn
                    && (path.endsWith(".mp4") || path.endsWith(".m3u8")
                    || path.contains("/ext_tw_video/") || path.contains("/amplify_video/")
                    || path.contains("/tweet_video/") || path.contains("/audio/")
                    || path.contains("/aud/"));
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isXAudioCdnRequest(String value) {
        if (!isXVideoCdnRequest(value)) return false;
        try {
            String path = Uri.parse(value.trim()).getPath();
            if (path == null) return false;
            path = path.toLowerCase(Locale.ROOT);
            return path.contains("/audio/") || path.contains("/aud/");
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isSocialVideoUrl(String value) {
        if (value == null || value.trim().isEmpty() || isYouTubeUrl(value)) return false;
        try {
            String host = Uri.parse(value.trim()).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("tiktok.com") || host.endsWith(".tiktok.com")
                    || host.equals("instagram.com") || host.endsWith(".instagram.com")
                    || host.equals("threads.net") || host.endsWith(".threads.net")
                    || host.equals("threads.com") || host.endsWith(".threads.com")
                    || host.equals("facebook.com") || host.endsWith(".facebook.com")
                    || host.equals("fb.watch") || host.endsWith(".fb.watch")
                    || host.equals("fb.me") || host.endsWith(".fb.me")
                    || host.equals("x.com") || host.endsWith(".x.com")
                    || host.equals("twitter.com") || host.endsWith(".twitter.com");
        } catch (Exception ignored) {
            return false;
        }
    }

    // Local media endpoints used by the AboEzzat sender apps.
    // AboEzzat Cast serves picked phone files on 8088 as /media.jpg or /media.mp4.
    // Share New serves them on 8082 as /media?id=... .
    // Keep both routes out of social-page extraction so local videos play as-is.
    private boolean isSupportedCastMediaPath(String path) {
        if (path == null) return false;
        return path.toLowerCase(Locale.ROOT).matches(
                "/media\\.(jpg|mp4|m4v|mkv|webm|mov|avi|flv|mpg|mpeg|3gp|ogv|wmv|vob|ts|m2ts|mp3|m4a|aac|ogg|oga|opus|wav|flac|mid|midi)");
    }

    private boolean isPhoneLocalMediaUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String path = uri.getPath();
            if (path == null) return false;

            int port = uri.getPort();
            if (port == 8088) {
                String token = uri.getQueryParameter("token");
                return "https".equalsIgnoreCase(uri.getScheme())
                        && isSupportedCastMediaPath(path)
                        && token != null && token.matches("[A-Za-z0-9_-]{43}");
            }
            return port == 8082 && "http".equalsIgnoreCase(uri.getScheme())
                    && "/media".equals(path);
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isTikTokCdnVideoUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);

            // Standard TikTok video CDN URLs use /video/tos/. LIVE streams
            // may use either /stage/stream-* or /game/stream-* paths.
            boolean standardTikTokVideo = (host.equals("tiktok.com") || host.endsWith(".tiktok.com"))
                    && path.contains("/video/tos/");
            boolean liveStreamPath = path.contains("/stage/stream-") || path.contains("/game/stream-");
            boolean tiktokLiveCdn = (host.equals("tiktokcdn.com") || host.endsWith(".tiktokcdn.com"))
                    && host.startsWith("pull-")
                    && liveStreamPath
                    && (path.endsWith(".flv") || path.endsWith(".m3u8"));
            return standardTikTokVideo || tiktokLiveCdn;
        } catch (Exception ignored) {
            return false;
        }
    }

    // A signed TikTok webapp-prime MP4 is already the final media resource.
    // Never replace it with a second extraction of the source post page.
    private boolean isTikTokSignedMp4CdnUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            String query = uri.getEncodedQuery() == null ? "" : uri.getEncodedQuery().toLowerCase(Locale.ROOT);
            boolean tiktokHost = host.equals("tiktok.com") || host.endsWith(".tiktok.com")
                    || host.equals("tiktokcdn.com") || host.endsWith(".tiktokcdn.com");
            return "https".equalsIgnoreCase(uri.getScheme()) && tiktokHost
                    && path.contains("/video/tos/")
                    && query.contains("mime_type=video_mp4");
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isTikTokLiveCdnVideoUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            boolean liveStreamPath = path.contains("/stage/stream-") || path.contains("/game/stream-");
            return (host.equals("tiktokcdn.com") || host.endsWith(".tiktokcdn.com"))
                    && host.startsWith("pull-")
                    && liveStreamPath
                    && (path.endsWith(".flv") || path.endsWith(".m3u8"));
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isTikTokSourcePageUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            return (host.equals("tiktok.com") || host.endsWith(".tiktok.com"))
                    && !isTikTokCdnVideoUrl(value);
        } catch (Exception ignored) {
            return false;
        }
    }

    // Known live-provider index.html endpoints are HLS manifests, not ordinary web pages.
    // Route them straight to Media3 so the HLS MIME override below can take effect;
    // sending them through generic page extraction can incorrectly report extraction failure.
    private boolean isKnownHtmlHlsPlaylistUrl(String value) {
        if (!isHttpUrl(value)) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String path = uri.getPath();
            return path != null && path.toLowerCase(Locale.ROOT)
                    .matches("^/[^/]+/[^/]+/index\\.html$");
        } catch (Exception ignored) {
            return false;
        }
    }

    private String getUrlDeclaredFilename(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        try {
            Uri uri = Uri.parse(value.trim());
            String disposition = uri.getQueryParameter("response-content-disposition");
            if (disposition == null || disposition.isEmpty()) {
                disposition = uri.getQueryParameter("content-disposition");
            }
            if (disposition == null) return "";
            java.util.regex.Matcher encoded = java.util.regex.Pattern
                    .compile("(?i)filename\\*\\s*=\\s*UTF-8''([^;]+)")
                    .matcher(disposition);
            String filename;
            if (encoded.find()) {
                filename = URLDecoder.decode(encoded.group(1).replace("\\+", "%20"), "UTF-8");
            } else {
                java.util.regex.Matcher ordinary = java.util.regex.Pattern
                        .compile("(?i)filename\\s*=\\s*([^;]+)")
                        .matcher(disposition);
                if (!ordinary.find()) return "";
                filename = ordinary.group(1).trim().replaceAll("^\\\"|\\\"$", "");
                try { filename = URLDecoder.decode(filename, "UTF-8"); } catch (Exception ignored) { }
            }
            return filename.replace("\\", "/").substring(filename.replace("\\", "/").lastIndexOf('/') + 1).trim();
        } catch (Exception ignored) {
            return "";
        }
    }


    private boolean isAudioOnlyBrowserRequest(String value, android.webkit.WebResourceRequest request) {
        if (value == null) return true;
        String lower = value.toLowerCase(Locale.ROOT);
        try {
            Uri uri = Uri.parse(value);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            if (path.contains("/audio/") || path.contains("/aud/") || path.contains("/audioplayback")
                    || lower.contains("mime=audio") || lower.contains("mime%3daudio")
                    || lower.contains("content_type=audio") || lower.contains("type=audio")
                    || lower.contains("audio_playback")) return true;
        } catch (Exception ignored) { }
        try {
            java.util.Map<String, String> headers = request == null ? null : request.getRequestHeaders();
            if (headers != null) {
                for (java.util.Map.Entry<String, String> entry : headers.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) continue;
                    if ("accept".equalsIgnoreCase(entry.getKey())) {
                        String accept = entry.getValue().toLowerCase(Locale.ROOT).trim();
                        if ((accept.startsWith("audio/") || accept.contains("audio/mpeg"))
                                && !accept.contains("video/") && !accept.contains("*/*")) return true;
                    }
                }
            }
        } catch (Exception ignored) { }
        return false;
    }

    private boolean isBrowserCaptureAudioCandidate(String value) {
        if (!isHttpUrl(value) || !isDirectStreamUrl(value)) return false;
        try {
            Uri uri = Uri.parse(value);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            String filename = getUrlDeclaredFilename(value).toLowerCase(Locale.ROOT);
            String mediaPath = filename.isEmpty() ? path : filename;
            String lower = value.toLowerCase(Locale.ROOT);
            if (mediaPath.endsWith(".ts") || mediaPath.endsWith(".m2ts")) return false;
            return mediaPath.matches(".*\\.(mp3|m4a|m4b|aac|ogg|oga|opus|wav|flac)$")
                    || lower.contains("mime=audio") || lower.contains("mime%3daudio")
                    || lower.contains("type=audio") || lower.contains("content_type=audio")
                    || lower.contains("audio_playback") || lower.contains("/audioplayback")
                    || path.contains("/audio/") || path.contains("/aud/")
                    || isXAudioCdnRequest(value);
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isCapturedBrowserAudioCandidate(String value,
            java.util.Map<String, String> headers) {
        if (isBrowserCaptureAudioCandidate(value)) return true;
        if (headers == null) return false;
        for (java.util.Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                    || !"accept".equalsIgnoreCase(entry.getKey())) continue;
            String accept = entry.getValue().toLowerCase(Locale.ROOT).trim();
            if ((accept.startsWith("audio/") || accept.contains("audio/mpeg"))
                    && !accept.contains("video/") && !accept.contains("*/*")) return true;
        }
        return false;
    }

    // Avoid handing audio tracks or individual HLS segments to the video player.
    // The shared download flow can resolve qualities from the original page URL.
    private boolean isBrowserCaptureVideoCandidate(String value) {
        if (!isHttpUrl(value) || !isDirectStreamUrl(value)) return false;
        try {
            Uri uri = Uri.parse(value);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            String lower = value.toLowerCase(Locale.ROOT);
            String filename = getUrlDeclaredFilename(value).toLowerCase(Locale.ROOT);
            String mediaPath = filename.isEmpty() ? path : filename;
            if (mediaPath.matches(".*\\.(mp3|m4a|m4b|aac|ogg|oga|opus|wav|flac|mid|midi)$")
                    || lower.contains("mime=audio") || lower.contains("type=audio")
                    || lower.contains("audio_playback") || lower.contains("/audioplayback")) return false;
            if (mediaPath.endsWith(".ts") || mediaPath.endsWith(".m2ts")) return false;
            if (isXAudioCdnRequest(value)) return false;
            return mediaPath.matches(".*\\.(mp4|m4v|mkv|webm|mov|flv|avi|mpg|mpeg|3gp|ogv|wmv|vob|m3u8|mpd|ism|ismc)$")
                    || lower.contains("mime=video") || lower.contains("type=video")
                    || lower.contains("mime_type=video_mp4") || lower.contains("video_playback")
                    || lower.contains("/videoplayback") || lower.contains("contenttype=video")
                    || isTikTokCdnVideoUrl(value)
                    || isXVideoCdnRequest(value)
                    || (uri.getHost() != null && (uri.getHost().toLowerCase(Locale.ROOT).endsWith("fbcdn.net")
                        || uri.getHost().toLowerCase(Locale.ROOT).endsWith("fbsbx.com")
                        || uri.getHost().toLowerCase(Locale.ROOT).endsWith("cdninstagram.com")));
        } catch (Exception ignored) {
            return false;
        }
    }

    private void queueSharedBrowserMediaCandidate(String url,
            java.util.Map<String, String> headers) {
        synchronized (sharedBrowserCaptureLock) {
            if (!sharedBrowserCaptureMode || sharedBrowserCaptureCandidates.size() >= 20) return;
            if (!sharedBrowserCaptureCandidates.containsKey(url)) {
                sharedBrowserCaptureCandidates.put(url,
                        new java.util.LinkedHashMap<>(headers == null
                                ? java.util.Collections.emptyMap() : headers));
            }
        }
        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        sharedBrowserCaptureHandler.postDelayed(flushSharedBrowserCapture, 1400L);
    }

    // Confirm the server returns media bytes/playlist, not a login or checkpoint HTML page.
    private boolean isVerifiedBrowserVideoResponse(String mediaUrl,
            java.util.Map<String, String> headers) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(mediaUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(9000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("Range", "bytes=0-2047");
            connection.setRequestProperty("Accept", "video/*,application/vnd.apple.mpegurl,application/dash+xml,*/*;q=0.5");
            if (headers != null) for (java.util.Map.Entry<String, String> h : headers.entrySet()) {
                String k = h.getKey(), v = h.getValue();
                if (k == null || v == null || v.isEmpty() || v.length() > 8192
                        || v.contains("\r") || v.contains("\n")) continue;
                if ("user-agent".equalsIgnoreCase(k) || "referer".equalsIgnoreCase(k)
                        || "origin".equalsIgnoreCase(k) || "cookie".equalsIgnoreCase(k)
                        || "accept-language".equalsIgnoreCase(k)) connection.setRequestProperty(k, v);
            }
            int code = connection.getResponseCode();
            if (code != 200 && code != 206) return false;
            String contentType = connection.getContentType();
            String mime = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
            if (mime.contains("text/html") || mime.contains("application/json")
                    || mime.contains("text/plain")) return false;
            byte[] data = new byte[2048];
            int count = 0;
            try (java.io.InputStream in = connection.getInputStream()) {
                while (count < data.length) {
                    int n = in.read(data, count, data.length - count);
                    if (n < 0) break;
                    count += n;
                }
            }
            String prefix = new String(data, 0, count, StandardCharsets.UTF_8)
                    .trim().toLowerCase(Locale.ROOT);
            boolean hls = prefix.startsWith("#extm3u");
            boolean dash = prefix.startsWith("<?xml") || prefix.startsWith("<mpd") || prefix.contains("<mpd ");
            boolean mp4 = count >= 8 && data[4] == 'f' && data[5] == 't' && data[6] == 'y' && data[7] == 'p';
            boolean webm = count >= 4 && (data[0] & 255) == 0x1a
                    && (data[1] & 255) == 0x45 && (data[2] & 255) == 0xdf && (data[3] & 255) == 0xa3;
            return mime.startsWith("video/") || mime.contains("mpegurl")
                    || mime.contains("dash+xml") || hls || dash || mp4 || webm;
        } catch (Exception e) {
            Log.w(TAG, "Browser media validation failed: " + e.getClass().getSimpleName());
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void finishSharedBrowserCapture() {
        if (isFinishing() || isDestroyed() || !sharedBrowserCaptureMode) return;
        final String requestedPageUrl = fallbackPageUrl;
        boolean instagramPage = false;
        try {
            Uri page = Uri.parse(requestedPageUrl == null ? "" : requestedPageUrl);
            String host = page.getHost() == null ? "" : page.getHost().toLowerCase(Locale.ROOT);
            instagramPage = host.equals("instagram.com") || host.endsWith(".instagram.com");
        } catch (Exception ignored) { }
        if (instagramPage && fallbackWebView != null) {
            // Instagram pages can request several videos (the opened post plus
            // autoplay/recommended clips). Only accept the source of the video
            // that is actually playing in the visible post, never the first CDN
            // request observed on the page.
            String activeVideoScript = "(function(){try{"
                    + "var a=Array.prototype.slice.call(document.querySelectorAll('main article video,article video,main video,video'));"
                    + "a=a.filter(function(v){var r=v.getBoundingClientRect(),s=getComputedStyle(v);"
                    + "return r.width>80&&r.height>60&&s.display!=='none'&&s.visibility!=='hidden'&&!v.paused&&v.readyState>=2"
                    + "&&(v.currentSrc||v.src);});"
                    + "a.sort(function(x,y){var xr=x.getBoundingClientRect(),yr=y.getBoundingClientRect();"
                    + "var xp=(x.closest('main article')?100000000:0)+xr.width*xr.height;"
                    + "var yp=(y.closest('main article')?100000000:0)+yr.width*yr.height;return yp-xp;});"
                    + "return a.length?(a[0].currentSrc||a[0].src||''):'';"
                    + "}catch(e){return '';}})();";
            fallbackWebView.evaluateJavascript(activeVideoScript, value -> {
                String activeUrl = "";
                try {
                    Object parsed = new org.json.JSONTokener(value == null ? "null" : value).nextValue();
                    if (parsed instanceof String) activeUrl = (String) parsed;
                } catch (Exception ignored) { }
                if (activeUrl.isEmpty()) {
                    boolean hasCandidates;
                    synchronized (sharedBrowserCaptureLock) {
                        hasCandidates = !sharedBrowserCaptureCandidates.isEmpty();
                    }
                    // Instagram often preloads the selected clip before its player
                    // becomes active. Do not drain those requests during that gap:
                    // retry briefly so the visible post can start and be matched.
                    if (hasCandidates && instagramCaptureWaitAttempts < 18) {
                        instagramCaptureWaitAttempts++;
                        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
                        sharedBrowserCaptureHandler.postDelayed(flushSharedBrowserCapture, 1000L);
                        return;
                    }
                } else {
                    instagramCaptureWaitAttempts = 0;
                }
                finishSharedBrowserCaptureForTarget(activeUrl);
            });
            return;
        }
        finishSharedBrowserCaptureForTarget("");
    }

    private void finishSharedBrowserCaptureForTarget(String activeInstagramVideoUrl) {
        if (isFinishing() || isDestroyed() || !sharedBrowserCaptureMode) return;
        final String pageUrl = fallbackPageUrl;
        boolean instagramTarget = false;
        try {
            Uri page = Uri.parse(pageUrl == null ? "" : pageUrl);
            String host = page.getHost() == null ? "" : page.getHost().toLowerCase(Locale.ROOT);
            instagramTarget = host.equals("instagram.com") || host.endsWith(".instagram.com");
        } catch (Exception ignored) { }
        final boolean strictInstagramTarget = instagramTarget;
        final String selectedInstagramUrl = activeInstagramVideoUrl == null ? "" : activeInstagramVideoUrl.trim();
        // Do not clear preloaded Instagram media requests until the intended
        // visible video is active; later playback can reuse the captured URL.
        if (strictInstagramTarget && selectedInstagramUrl.isEmpty()) {
            Toast.makeText(this, "شغّل الفيديو المطلوب داخل منشور إنستجرام وانتظر حتى يبدأ، ثم أعد الالتقاط. لن نرسل فيديوًا آخر بالخطأ.", Toast.LENGTH_LONG).show();
            return;
        }
        final java.util.LinkedHashMap<String, java.util.Map<String, String>> captured;
        synchronized (sharedBrowserCaptureLock) {
            captured = new java.util.LinkedHashMap<>(sharedBrowserCaptureCandidates);
            sharedBrowserCaptureCandidates.clear();
        }
        if (captured.isEmpty()) return;
        Toast.makeText(this, "جاري التحقق من مسارات الوسائط…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            java.util.List<YoutubeDirectExtractor.QualityOption> videos = new java.util.ArrayList<>();
            String audioUrl = null;
            java.util.Map<String, String> selectedHeaders = new java.util.LinkedHashMap<>();
            int index = 0;
            for (java.util.Map.Entry<String, java.util.Map<String, String>> entry : captured.entrySet()) {
                String url = entry.getKey();
                java.util.Map<String, String> candidateHeaders = entry.getValue();
                // Strictly bind Instagram video capture to the active visible video URL.
                // Keep the existing audio-candidate path available; most Instagram MP4
                // sources are muxed, while any separate audio track is handled below.
                if (strictInstagramTarget && !isCapturedBrowserAudioCandidate(url, candidateHeaders)
                        && !url.equals(selectedInstagramUrl)) continue;
                if (isCapturedBrowserAudioCandidate(url, candidateHeaders)) {
                    if (audioUrl == null) audioUrl = url;
                    if (selectedHeaders.isEmpty()) selectedHeaders.putAll(candidateHeaders);
                } else if (isBrowserCaptureVideoCandidate(url)
                        && isVerifiedBrowserVideoResponse(url, candidateHeaders)) {
                    index++;
                    if (selectedHeaders.isEmpty()) selectedHeaders.putAll(candidateHeaders);
                    videos.add(new YoutubeDirectExtractor.QualityOption(url, null,
                            historyTitleForUrl(pageUrl), "مسار فيديو " + index + " · تم التحقق منه"));
                }
            }
            final java.util.List<YoutubeDirectExtractor.QualityOption> verified = videos;
            final String verifiedAudio = audioUrl;
            final java.util.Map<String, String> verifiedHeaders = selectedHeaders;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (verified.isEmpty()) {
                    fallbackStreamCaptured = false;
                    sharedBrowserCaptureMode = true;
                    updateBrowserMediaButton();
                    Toast.makeText(this,
                            "لم يتم العثور على ملف فيديو صالح؛ قد تكون الصفحة أعادت تسجيل الدخول أو لم يبدأ الفيديو.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                java.util.List<YoutubeDirectExtractor.QualityOption> ready = verified;
                if (verifiedAudio != null) {
                    ready = new java.util.ArrayList<>();
                    for (YoutubeDirectExtractor.QualityOption option : verified) {
                        ready.add(new YoutubeDirectExtractor.QualityOption(option.videoUrl,
                                verifiedAudio, option.title, option.quality));
                    }
                }
                fallbackStreamCaptured = true;
                lastSharedBrowserVideoOptions = new java.util.ArrayList<>(ready);
                lastSharedBrowserAudioUrl = verifiedAudio;
                lastSharedBrowserTitle = historyTitleForUrl(pageUrl);
                lastSharedBrowserPageUrl = pageUrl;
                lastSharedBrowserHeaders = new java.util.LinkedHashMap<>(verifiedHeaders);
                sharedBrowserCaptureMode = false;
        lastSharedBrowserActiveFrameUrl = "";
                updateBrowserMediaButton();
                Log.i(TAG, "Verified " + ready.size() + " browser video rendition(s)");
                showSharedBrowserCaptureOptionsDialog(ready, verifiedAudio,
                        lastSharedBrowserTitle, verifiedHeaders, pageUrl);
            });
        }, "Receiver-Media-Validation").start();
    }


    private void updateBrowserMediaButton() {
        if (browserMediaButton == null) return;
        int count = lastSharedBrowserVideoOptions == null ? 0 : lastSharedBrowserVideoOptions.size();
        browserMediaButton.setText(isTelevisionDevice()
                ? (count > 0 ? "♫ " + count : "♫ وسائط")
                : (count > 0 ? "🎯 " + count : "🎯"));
        String description = sharedBrowserCaptureMode
                ? "التقاط الوسائط نشط؛ شغّل الفيديو داخل الصفحة"
                : (count > 0 ? "تم التقاط " + count + " مسار فيديو؛ افتح لوحة الالتقاط"
                        : "فتح لوحة التقاط الوسائط وبدء التقاط فيديو من الصفحة");
        browserMediaButton.setContentDescription(description);
        browserMediaButton.setAlpha(sharedBrowserCaptureMode ? 1f : (count > 0 ? 1f : 0.9f));
        applyBrowserCaptureButtonBackground(browserMediaButton.isFocused());
    }

    private void applyBrowserCaptureButtonBackground(boolean focused) {
        if (browserMediaButton == null) return;
        int fill = sharedBrowserCaptureMode ? Color.rgb(230, 81, 0)
                : (lastSharedBrowserVideoOptions != null && !lastSharedBrowserVideoOptions.isEmpty()
                    ? Color.rgb(183, 28, 28) : Color.rgb(211, 47, 47));
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(8));
        background.setStroke(dp(1), focused ? Color.rgb(0, 176, 255) : fill);
        browserMediaButton.setBackground(background);
        browserMediaButton.setTextColor(Color.WHITE);
        browserMediaButton.setElevation(focused ? dp(3) : 0);
    }

    private void showBrowserCapturePanel() {
        if (isFinishing() || isDestroyed()) return;
        final java.util.List<YoutubeDirectExtractor.QualityOption> captured =
                lastSharedBrowserVideoOptions == null
                        ? new java.util.ArrayList<>()
                        : new java.util.ArrayList<>(lastSharedBrowserVideoOptions);
        final boolean hasMedia = !captured.isEmpty();
        final String capturePageUrl = getBrowserCapturePageUrl();
        final String capturedMediaUrl = hasMedia ? captured.get(0).videoUrl : "";
        final String captureTitle = lastSharedBrowserTitle == null
                || lastSharedBrowserTitle.trim().isEmpty() ? "صفحة المتصفح الحالية"
                : lastSharedBrowserTitle.trim();

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(10), dp(16), dp(8));

        TextView status = new TextView(this);
        status.setText(hasMedia
                ? "✓ تم التقاط " + captured.size() + " مسار فيديو صالح"
                    + (lastSharedBrowserAudioUrl == null ? " • الصوت قد يكون مضمّناً" : " • تم العثور على مسار صوت منفصل")
                : (sharedBrowserCaptureMode
                    ? "◌ الالتقاط نشط — شغّل الفيديو داخل الصفحة"
                    : "لم يتم التقاط مسار فيديو بعد"));
        status.setTextColor(hasMedia ? Color.rgb(120, 220, 170) : Color.WHITE);
        status.setTextSize(15);
        status.setGravity(Gravity.RIGHT);
        status.setPadding(dp(6), dp(4), dp(6), dp(10));
        content.addView(status);

        TextView page = new TextView(this);
        page.setText("الصفحة: " + captureTitle + "\n" + compactBrowserCaptureUrl(capturePageUrl));
        page.setTextColor(Color.rgb(170, 195, 225));
        page.setTextSize(12);
        page.setMaxLines(3);
        page.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        page.setTextDirection(View.TEXT_DIRECTION_LTR);
        page.setPadding(dp(6), dp(4), dp(6), dp(12));
        content.addView(page);

        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("🎯 لوحة التقاط الوسائط")
                .setView(content)
                .setNegativeButton("إغلاق", null)
                .create();

        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        java.util.ArrayList<Runnable> actions = new java.util.ArrayList<>();
        if (hasMedia) {
            labels.add("▶  عرض خيارات التشغيل والتحميل");
            actions.add(() -> showSharedBrowserCaptureOptionsDialog(captured,
                    lastSharedBrowserAudioUrl, captureTitle,
                    lastSharedBrowserHeaders, capturePageUrl));
            labels.add("نسخ رابط الفيديو الملتقط");
            actions.add(() -> copyBrowserCaptureText("رابط الفيديو", capturedMediaUrl));
            labels.add("مشاركة رابط الفيديو الملتقط");
            actions.add(() -> shareBrowserCaptureText("رابط الفيديو", capturedMediaUrl));
        }
        labels.add("نسخ رابط الصفحة الحالية");
        actions.add(() -> copyBrowserCaptureText("رابط الصفحة", capturePageUrl));
        labels.add("مشاركة رابط الصفحة الحالية");
        actions.add(() -> shareBrowserCaptureText("رابط الصفحة", capturePageUrl));
        labels.add(sharedBrowserCaptureMode ? "إعادة بدء الالتقاط من الصفر" : "بدء التقاط مسارات الفيديو");
        actions.add(() -> startBrowserCaptureFromCurrentPage());
        if (sharedBrowserCaptureMode) {
            labels.add("إيقاف الالتقاط مؤقتاً");
            actions.add(() -> stopBrowserCapture());
        }
        if (fallbackWebView != null && isHttpUrl(fallbackWebView.getUrl())) {
            labels.add("إعادة تحميل الصفحة لبدء مشغل الفيديو");
            actions.add(() -> {
                String current = fallbackWebView.getUrl();
                applyBrowserUserAgentForUrl(fallbackWebView, current);
                fallbackWebView.reload();
                Toast.makeText(this, "تم تحديث الصفحة؛ شغّل الفيديو لالتقاطه", Toast.LENGTH_LONG).show();
            });
        }
        if (hasMedia || sharedBrowserCaptureMode) {
            labels.add("مسح نتائج الالتقاط");
            actions.add(() -> clearBrowserCaptureResults());
        }

        for (int i = 0; i < labels.size(); i++) {
            final int index = i;
            TextView action = new TextView(this);
            action.setText(labels.get(i));
            action.setTextColor(Color.WHITE);
            action.setTextSize(14);
            action.setGravity(Gravity.CENTER);
            action.setMinHeight(dp(48));
            action.setPadding(dp(12), dp(10), dp(12), dp(10));
            action.setFocusable(true);
            action.setClickable(true);
            android.graphics.drawable.GradientDrawable background =
                    new android.graphics.drawable.GradientDrawable();
            background.setColor(Color.rgb(20, 43, 69));
            background.setCornerRadius(dp(12));
            background.setStroke(dp(1), Color.rgb(65, 91, 118));
            action.setBackground(background);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(7);
            content.addView(action, params);
            action.setOnClickListener(v -> {
                if (!dialog.isShowing()) return;
                dialog.dismiss();
                actions.get(index).run();
            });
        }
        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(Color.rgb(10, 24, 44)));
                dialog.getWindow().setLayout(
                        Math.min(getResources().getDisplayMetrics().widthPixels - dp(28), dp(560)),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            if (content.getChildCount() > 2) content.getChildAt(2).requestFocus();
        });
        dialog.show();
    }

    private String getBrowserCapturePageUrl() {
        String value = fallbackWebView == null ? "" : fallbackWebView.getUrl();
        if (value == null || !isHttpUrl(value)) value = lastSharedBrowserPageUrl;
        return value != null && isHttpUrl(value) ? value : "";
    }

    private String compactBrowserCaptureUrl(String value) {
        if (value == null || value.trim().isEmpty()) return "لا يوجد رابط صفحة متاح";
        String clean = value.trim();
        if (!isHttpUrl(clean)) return "رابط الصفحة غير متاح";
        return clean.length() > 180 ? clean.substring(0, 90) + "…" + clean.substring(clean.length() - 70) : clean;
    }

    private void copyBrowserCaptureText(String label, String value) {
        if (value == null || value.trim().isEmpty()) {
            Toast.makeText(this, "لا يوجد رابط صالح لنسخه", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard == null) throw new IllegalStateException("Clipboard unavailable");
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, value));
            Toast.makeText(this, "تم نسخ " + label, Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Log.w(TAG, "Unable to copy browser capture text", error);
            Toast.makeText(this, "تعذر نسخ الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareBrowserCaptureText(String label, String value) {
        if (value == null || value.trim().isEmpty()) {
            Toast.makeText(this, "لا يوجد رابط صالح لمشاركته", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, value);
            startActivity(Intent.createChooser(send, "مشاركة " + label));
        } catch (Exception error) {
            Log.w(TAG, "Unable to share browser capture text", error);
            Toast.makeText(this, "تعذرت مشاركة الرابط", Toast.LENGTH_SHORT).show();
        }
    }


    private boolean isReceiverBrowserCaptureOwner(WebView owner) {
        return owner != null && (owner == fallbackWebView
                || owner == pendingPopupWebView || owner == activePopupWebView);
    }

    private final class ReceiverBrowserCaptureBridge {
        private final WebView owner;
        ReceiverBrowserCaptureBridge(WebView owner) { this.owner = owner; }

        @android.webkit.JavascriptInterface
        public void onMetaFound(String title, String posterUrl) {
            if (!isReceiverBrowserCaptureOwner(owner) || !sharedBrowserCaptureMode) return;
            if (title != null && !title.trim().isEmpty()) {
                String clean = title.trim();
                lastSharedBrowserTitle = clean.length() > 160 ? clean.substring(0, 160) : clean;
            }
        }

        @android.webkit.JavascriptInterface
        public void onActiveVideoChanged(String key, String title, String posterUrl) {
            if (!isReceiverBrowserCaptureOwner(owner) || !sharedBrowserCaptureMode
                    || key == null || key.isEmpty() || key.length() > 512) return;
            if (title != null && !title.trim().isEmpty()) {
                String clean = title.trim();
                lastSharedBrowserTitle = clean.length() > 160 ? clean.substring(0, 160) : clean;
            }
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            lastSharedBrowserAudioUrl = null;
            lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        }

        @android.webkit.JavascriptInterface
        public void onTikTokPageChanged(String pageUrl, String title, String posterUrl) {
            if (owner != fallbackWebView || !isTikTokBrowserPage(pageUrl)) return;
            handleBrowserSpaRouteChange(pageUrl, title);
        }

        @android.webkit.JavascriptInterface
        public void onYouTubePageChanged(String pageUrl) {
            if (owner != fallbackWebView || !isYouTubeUrl(pageUrl)) return;
            handleBrowserSpaRouteChange(pageUrl, "");
        }

        @android.webkit.JavascriptInterface
        public void onXPageChanged(String pageUrl, String title) {
            if (owner != fallbackWebView || !isXBrowserPage(pageUrl)) return;
            handleBrowserSpaRouteChange(pageUrl, title);
        }

        @android.webkit.JavascriptInterface
        public void onActivePlayerFrameChanged(String frameUrl, String title, String posterUrl) {
            String ownerPageUrl = owner == null ? "" : owner.getUrl();
            if (!isReceiverBrowserCaptureOwner(owner) || !sharedBrowserCaptureMode
                    || !(isDramaLiveBrowserPage(ownerPageUrl)
                        || isDramaLiveBrowserPage(fallbackPageUrl))
                    || !isHttpUrl(frameUrl) || frameUrl.trim().length() > 4096) return;
            String cleanFrame = frameUrl.trim();
            try {
                Uri parsed = Uri.parse(cleanFrame);
                if (parsed.getHost() == null || parsed.getHost().trim().isEmpty()) return;
                cleanFrame = parsed.buildUpon().fragment(null).build().toString();
            } catch (Exception ignored) { return; }
            if (cleanFrame.equals(lastSharedBrowserActiveFrameUrl)) return;
            lastSharedBrowserActiveFrameUrl = cleanFrame;
            if (title != null && !title.trim().isEmpty()) {
                String clean = title.trim();
                lastSharedBrowserTitle = clean.length() > 160 ? clean.substring(0, 160) : clean;
            }
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            lastSharedBrowserAudioUrl = null;
            lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        }

        @android.webkit.JavascriptInterface
        public void onCapturedVideoTrack(String url, String title, String posterUrl) {
            acceptCapturedBrowserTrack(url, title, false);
        }

        @android.webkit.JavascriptInterface
        public void onCapturedCandidateTrack(String url, String title, String posterUrl) {
            acceptCapturedBrowserTrack(url, title, false);
        }

        @android.webkit.JavascriptInterface
        public void onCapturedAudioTrack(String url, String title, String posterUrl) {
            acceptCapturedBrowserTrack(url, title, true);
        }

        private void acceptCapturedBrowserTrack(String url, String title, boolean audio) {
            if (!isReceiverBrowserCaptureOwner(owner) || !sharedBrowserCaptureMode
                    || (!isHttpUrl(url) || url.trim().length() > 4096)) return;
            if (title != null && !title.trim().isEmpty()) {
                String clean = title.trim();
                lastSharedBrowserTitle = clean.length() > 160 ? clean.substring(0, 160) : clean;
            }
            java.util.LinkedHashMap<String, String> headers = new java.util.LinkedHashMap<>();
            try {
                String ua = owner.getSettings().getUserAgentString();
                if (ua != null && !ua.trim().isEmpty()) headers.put("User-Agent", ua);
            } catch (Exception ignored) { }
            String ownerPageUrl = owner == null ? "" : owner.getUrl();
            String page = (isDramaLiveBrowserPage(ownerPageUrl)
                    || isDramaLiveBrowserPage(fallbackPageUrl))
                    && isHttpUrl(lastSharedBrowserActiveFrameUrl)
                    ? lastSharedBrowserActiveFrameUrl
                    : (isHttpUrl(ownerPageUrl) ? ownerPageUrl : fallbackPageUrl);
            if (page != null && isHttpUrl(page)) headers.put("Referer", page);
            if (audio) lastSharedBrowserAudioUrl = url.trim();
            else queueSharedBrowserMediaCandidate(url.trim(), headers);
        }
    }

    // Match Cast browser behavior: skip only a visible, enabled native YouTube ad-skip control.
    // This deliberately does not seek, mute, or change playback speed of the actual video.
    private void injectReceiverYouTubeAdSkip(WebView view) {
        if (view == null) return;
        String js = "(function(){try{"
                + "var h=(location.hostname||'').toLowerCase();"
                + "if(!/(^|\\.)youtube\\.com$/.test(h)&&h!=='youtu.be'&&!/(^|\\.)youtube-nocookie\\.com$/.test(h))return;"
                + "if(window.__aboReceiverYtSkipV1)return;window.__aboReceiverYtSkipV1=true;"
                + "function visible(e){try{var s=getComputedStyle(e);return !!e.getClientRects().length&&s.display!=='none'&&s.visibility!=='hidden'&&Number(s.opacity||1)>.05;}catch(x){return false;}}"
                + "function scan(){try{var q='.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-skip-button-container button,.videoAdUiSkipButton,.ytm-skip-ad-button,.ytm-ad-skip-button';"
                + "var a=document.querySelectorAll(q+',button[aria-label],[role=button][aria-label]');"
                + "for(var i=0;i<a.length;i++){var b=a[i];if(!b||b.disabled||b.getAttribute('aria-disabled')==='true'||!visible(b))continue;"
                + "var c=String(b.className||''),t=(b.getAttribute('aria-label')||'')+' '+(b.innerText||b.textContent||'');"
                + "if(!/ytp-ad-skip-button|ytp-skip-ad-button|videoAdUiSkipButton|ytm-skip-ad-button|ytm-ad-skip-button/i.test(c)"
                + "&&!/skip\\s*(?:ad|ads)|تخطي\\s*(?:الإعلان|الإعلانات)/i.test(t))continue;"
                + "var target=b.matches('button')?b:(b.querySelector('button')||b);if(target&&!target.disabled)target.click();break;}"
                + "}catch(x){}}"
                + "scan();window.__aboReceiverYtSkipTimer=setInterval(scan,450);"
                + "if(document.documentElement&&window.MutationObserver){window.__aboReceiverYtSkipObserver=new MutationObserver(scan);"
                + "window.__aboReceiverYtSkipObserver.observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['class','aria-label','disabled']});}"
                + "}catch(e){}})();";
        view.evaluateJavascript(js, null);
    }

    // TikTok LIVE often creates its player after the initial page load. Retry safely
    // for a bounded period, matching the dedicated Cast browser's autoplay behavior.
    private void injectReceiverTikTokLiveAutoplay(WebView view) {
        if (view == null) return;
        String js = "(function(){try{"
                + "var h=(location.hostname||'').toLowerCase(),p=(location.pathname||'').toLowerCase();"
                + "if(!(h==='tiktok.com'||h.endsWith('.tiktok.com'))||!/\\/live(?:\\/|$)/.test(p))return;"
                + "if(window.__aboReceiverTikTokLiveAutoV1)return;window.__aboReceiverTikTokLiveAutoV1=true;"
                + "var attempts=0;function start(){try{var vs=document.querySelectorAll('video');"
                + "for(var i=0;i<vs.length;i++){var v=vs[i];try{v.autoplay=true;v.muted=true;v.playsInline=true;"
                + "v.setAttribute('playsinline','');v.setAttribute('webkit-playsinline','');"
                + "if(v.paused&&!v.ended&&v.readyState>=1){var r=v.play();if(r&&r.catch)r.catch(function(){});}}catch(e){}}"
                + "var bs=document.querySelectorAll('[data-e2e*=\\\"play\\\"],button[aria-label],[role=button][aria-label]');"
                + "for(var j=0;j<bs.length;j++){var b=bs[j],t=((b.getAttribute('aria-label')||'')+' '+(b.innerText||b.textContent||'')).trim();"
                + "if(/^(play|play video|تشغيل|استئناف)(\\s|$)/i.test(t)&&!b.disabled){try{b.click();}catch(e){}break;}}"
                + "}catch(e){}}start();window.__aboReceiverTikTokLiveTimer=setInterval(function(){start();if(++attempts>=120){clearInterval(window.__aboReceiverTikTokLiveTimer);}},500);"
                + "}catch(e){}})();";
        view.evaluateJavascript(js, null);
    }

    // Conservative ad-host list mirrored from the Cast browser. Player CDNs and analytics
    // used for player initialization are intentionally not included.
    private final java.util.List<String> receiverBrowserAdDomains = java.util.Arrays.asList(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "pagead2.googlesyndication.com",
            "adcolony.com", "criteo.com", "adnxs.com", "outbrain.com",
            "taboola.com", "popads.net", "popcash.net", "propellerads.com",
            "adsterra.com", "exoclick.com", "smartadserver.com",
            "zedo.com", "adroll.com", "pubmatic.com", "rubiconproject.com",
            "trafficjunky.net", "juicyads.com", "hilltopads.net",
            "onclickads.net", "ero-advertising.com"
    );

    private boolean isReceiverYouTubePage(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            android.net.Uri uri = android.net.Uri.parse(value);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (host == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) return false;
            host = host.toLowerCase(java.util.Locale.ROOT);
            return host.equals("youtube.com") || host.endsWith(".youtube.com")
                    || host.equals("youtu.be") || host.equals("youtube-nocookie.com")
                    || host.endsWith(".youtube-nocookie.com");
        } catch (Exception ignored) { return false; }
    }

    private boolean isReceiverBrowserAdUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("/ddm/trackimp/") || lower.contains("/ddm/trackclk/")
                || lower.contains("/pagead/") || lower.contains("/gampad/ads")) return true;
        try {
            String host = android.net.Uri.parse(value).getHost();
            if (host == null) return false;
            host = host.toLowerCase(java.util.Locale.ROOT);
            if (host.startsWith("www.")) host = host.substring(4);
            for (String domain : receiverBrowserAdDomains) {
                if (host.equals(domain) || host.endsWith("." + domain)) return true;
            }
        } catch (Exception ignored) { }
        return false;
    }

    // Port of Cast's conservative popup/overlay guard. YouTube is deliberately
    // excluded because its own player DOM contains similarly named ad controls.
    private void injectReceiverPopupAndOverlayBlocker(WebView view) {
        if (view == null) return;
        String pageUrl = view.getUrl();
        if (isYouTubeUrl(pageUrl)) return;
        String js = "(function(){try{"
                + "if(window.__aboReceiverPopupGuardV1)return;window.__aboReceiverPopupGuardV1=true;"
                + "var adHosts=" + new org.json.JSONArray(receiverBrowserAdDomains).toString() + ";"
                + "function isAd(u){try{var h=new URL(u,location.href).hostname.toLowerCase().replace(/^www\\./,'');"
                + "for(var i=0;i<adHosts.length;i++)if(h===adHosts[i]||h.endsWith('.'+adHosts[i]))return true;"
                + "return /(^|[.-])(popunder|popads|popcash|onclickads|trafficjunky)([.-]|$)/i.test(h);"
                + "}catch(e){return false;}}"
                + "var nativeOpen=window.open;window.open=function(u,n,f){if(!u||isAd(String(u)))return null;"
                + "try{var d=new URL(String(u),location.href);if(d.protocol==='http:'||d.protocol==='https:'){location.href=d.href;return window;}}catch(e){}return null;};"
                + "document.addEventListener('click',function(e){if(e.defaultPrevented||e.button!==0||e.metaKey||e.ctrlKey||e.shiftKey||e.altKey)return;"
                + "var a=e.target&&e.target.closest?e.target.closest('a[target],a[download]'):null;if(!a)return;"
                + "if(a.hasAttribute('download'))return;var target=(a.getAttribute('target')||'').toLowerCase();if(target&&target!=='_blank')return;"
                + "var h=a.href||a.getAttribute('href')||'';if(!/^https?:/i.test(h))return;if(isAd(h)){e.preventDefault();e.stopImmediatePropagation();return;}"
                + "if(target==='_blank'){e.preventDefault();e.stopImmediatePropagation();location.href=h;}},true);"
                + "document.addEventListener('submit',function(e){var f=e.target;if(!f||!f.getAttribute||e.defaultPrevented)return;"
                + "if((f.getAttribute('target')||'').toLowerCase()!=='_blank'||(f.method||'get').toLowerCase()!=='get')return;"
                + "var d;try{d=new URL(f.getAttribute('action')||location.href,location.href);}catch(x){return;}"
                + "if(d.protocol!=='http:'&&d.protocol!=='https:')return;try{new FormData(f).forEach(function(v,k){if(typeof v==='string')d.searchParams.append(k,v);});}catch(x){}"
                + "e.preventDefault();e.stopImmediatePropagation();if(!isAd(d.href))location.href=d.href;},true);"
                + "function clean(){try{var ns=document.querySelectorAll('iframe[src],ins.adsbygoogle,[id],[class]');for(var i=0;i<ns.length;i++){var n=ns[i];"
                + "if(n.dataset&&n.dataset.aboAdHidden==='1')continue;var z=((n.id||'')+' '+(typeof n.className==='string'?n.className:'')).toLowerCase();"
                + "var marked=/(^|[-_ ])(ad|ads|advert|advertisement|banner-ad|popup-ad|popunder)([-_ ]|$)/.test(z);"
                + "var frame=n.tagName==='IFRAME'&&isAd(n.src||n.getAttribute('src')||'');var ins=n.tagName==='INS'&&/(adsbygoogle|adslot)/i.test(z);"
                + "if((frame||ins||marked&&(n.tagName==='DIV'||n.tagName==='ASIDE'))&&n.style.display!=='none'){"
                + "if(n.dataset)n.dataset.aboAdHidden='1';n.style.setProperty('display','none','important');}}}catch(e){}}"
                + "var cleanQueued=false;function scheduleClean(){if(cleanQueued)return;cleanQueued=true;setTimeout(function(){cleanQueued=false;clean();},250);}"
                + "clean();if(window.MutationObserver&&!window.__aboReceiverAdObserver){window.__aboReceiverAdObserver=new MutationObserver(scheduleClean);"
                + "try{window.__aboReceiverAdObserver.observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src','class','id']});}catch(e){}}"
                + "if(!window.__aboReceiverAdCleanTimer)window.__aboReceiverAdCleanTimer=setInterval(clean,5000);"
                + "}catch(e){}})();";
        view.evaluateJavascript(js, null);
    }

    private void injectReceiverBrowserCapture(WebView view) {
        if (!isReceiverBrowserCaptureOwner(view) || !sharedBrowserCaptureMode) return;
        String js = "(function(){try{if(window.__aboReceiverCaptureV1)return;"
                + "window.__aboReceiverCaptureV1=true;"
                + "function area(v){try{var r=v.getBoundingClientRect();return Math.max(0,Math.min(innerWidth,r.right)-Math.max(0,r.left))*Math.max(0,Math.min(innerHeight,r.bottom)-Math.max(0,r.top));}catch(e){return 0;}}"
                + "function visible(v){return area(v)>Math.max(12000,innerWidth*innerHeight*.025);}"
                + "function audio(u){return /(?:^|[?&])(?:mime(?:_|-)?type|type)=audio|audio\\//i.test(u)||/\\/audio\\/|\\.(aac|m4a|mp3|opus|ogg|oga|wav|flac|amr|weba|aiff?)(?:[?#]|$)/i.test(u);}"
                + "function video(u){return /(?:^|[?&])(?:mime(?:_|-)?type|type)=video|video\\//i.test(u)||/application\\/(?:vnd\\.apple\\.mpegurl|x-mpegurl|dash\\+xml)/i.test(u)||/format=(?:m3u8|mpd)/i.test(u)||\\.(m3u8|mpd|mp4|m4v|webm|flv|mov|mpeg|mpg|avi|ogv|3gp|mkv)(?:[?#]|$)/i.test(u);}"
                + "var sent={};function send(u,t,b,k){try{if(!u||!window.AboEzzatBridge)return;u=new URL(String(u).trim(),b||location.href).href;if(!/^https?:/i.test(u)||u.length>8192||sent[u])return;"
                + "if(/\\.(jpg|jpeg|png|webp|gif|bmp|svg|ts|m4s|js|css|woff2?)(?:[?#]|$)/i.test(u))return;"
                + "if(k==='audio'||audio(u)){sent[u]=1;window.AboEzzatBridge.onCapturedAudioTrack(u,t||'','');}"
                + "else if(k==='video'||video(u)){sent[u]=1;if(/\\.mp4(?:[?#]|$)/i.test(u))window.AboEzzatBridge.onCapturedCandidateTrack(u,t||'','');else window.AboEzzatBridge.onCapturedVideoTrack(u,t||'','');}}catch(e){}}"
                + "function scan(w,seen){try{if(!w||seen.indexOf(w)!==-1)return false;seen.push(w);var d=w.document;if(!d)return false;"
                + "var vs=[].slice.call(d.querySelectorAll('video'));var a=vs.filter(function(v){return !v.paused&&!v.ended&&v.readyState>=2&&visible(v)&&!!(v.currentSrc||v.src||v.getAttribute('src'));});"
                + "a.sort(function(x,y){return area(y)-area(x);});var found=false;if(a.length){var v=a[0],u=v.currentSrc||v.src||v.getAttribute('src')||'',t=d.title||document.title||'Video';"
                + "if(window.AboEzzatBridge)window.AboEzzatBridge.onMetaFound(t,v.poster||'');"
                + "var key=(w.location.href||'')+'|'+u+'|'+vs.indexOf(v),st=w.__aboReceiverState;"
                + "if(!st||st.key!==key){st={key:key,since:(w.performance&&w.performance.now?w.performance.now():0)-1800,seen:{}};w.__aboReceiverState=st;"
                + "if(window.AboEzzatBridge)window.AboEzzatBridge.onActiveVideoChanged(key,t,v.poster||'');}"
                + "send(u,t,w.location.href);found=true;"
                + "var es=w.performance&&w.performance.getEntriesByType?w.performance.getEntriesByType('resource'):[],now=w.performance&&w.performance.now?w.performance.now():0;"
                + "for(var i=0;i<es.length;i++){var e=es[i],n=e.name||'',l=n.toLowerCase();if(st.seen[n]||e.startTime<st.since||now-e.startTime>30000||(!audio(l)&&!video(l)))continue;st.seen[n]=1;send(n,t,w.location.href);found=true;}}"
                + "var media=d.querySelectorAll('video,audio,source');for(var mi=0;mi<media.length;mi++){try{var el=media[mi],tag=(el.tagName||'').toLowerCase(),mu=el.currentSrc||el.src||el.getAttribute('src')||'';"
                + "if(mu){send(mu,d.title||document.title||'Media',w.location.href);found=true;}var parent=el.parentElement;if(tag==='source'&&parent){var pu=parent.currentSrc||parent.src||'';if(pu){send(pu,d.title||document.title||'Media',w.location.href);found=true;}}"
                + "var mt=(el.getAttribute('type')||'').toLowerCase();if(mt.indexOf('audio/')===0&&mu){send(mu,d.title||document.title||'Audio',w.location.href,'audio');found=true;}"
                + "if(mt.indexOf('video/')===0&&mu){send(mu,d.title||document.title||'Video',w.location.href,'video');found=true;}"
                + "if(tag==='video'&&el.poster&&window.AboEzzatBridge&&el.readyState>=1)window.AboEzzatBridge.onMetaFound(d.title||document.title||'Video',el.poster);"
                + "var attrs=['data-src','data-url','data-hls','data-video','data-stream','data-m3u8','data-file','data-source','data-manifest','data-playlist'];for(var ai=0;ai<attrs.length;ai++){var av=el.getAttribute&&el.getAttribute(attrs[ai]);if(av){send(av,d.title||document.title||'Media',w.location.href);found=true;}}"
                + "}catch(x){}}"
                + "var hints=d.querySelectorAll('link[rel=preload][as=video],link[rel=preload][as=audio],meta[property=og:video],meta[property=og:video:url],meta[name=twitter:player:stream],meta[property=og:video:secure_url]');"
                + "for(var hi=0;hi<hints.length;hi++){try{var hv=hints[hi].href||hints[hi].content||'';if(hv){send(hv,d.title||document.title||'Media',w.location.href);found=true;}}catch(x){}}"
                + "var embeds=d.querySelectorAll('video[src],audio[src],source[src]');for(var ei=0;ei<embeds.length;ei++){try{var eu=embeds[ei].src||embeds[ei].getAttribute('src')||'';if(eu&&/^https?:/i.test(eu)&&eu.length<=4096&&embeds[ei].tagName!=='IFRAME'){send(eu,d.title||document.title||'Media',w.location.href);found=true;}}catch(x){}}"
                + "var wk=(w.location&&w.location.href)||'',rst=w.__aboReceiverResourceState;if(!rst||rst.page!==wk){rst={page:wk,seen:{},count:0};w.__aboReceiverResourceState=rst;}"
                + "var perf=w.performance,entries=perf&&perf.getEntriesByType?perf.getEntriesByType('resource'):[],now=perf&&perf.now?perf.now():0;"
                + "for(var ri=Math.max(0,entries.length-500);ri<entries.length;ri++){try{var re=entries[ri],ru=re.name||'',rl=ru.toLowerCase();"
                + "if(!ru||rst.seen[ru]||!/^https?:/i.test(ru)||now-re.startTime>30000||re.startTime<0)continue;"
                + "if(!audio(rl)&&!video(rl))continue;"
                + "if(/\\.(?:m4s|ts|cmfv|cmfa)(?:[?#]|$)/i.test(ru))continue;"
                + "if(/(?:analytics|telemetry|pixel|beacon|doubleclick|googlesyndication)/i.test(ru))continue;"
                + "rst.seen[ru]=1;rst.count++;if(rst.count>350){var keys=Object.keys(rst.seen);for(var ki=0;ki<Math.min(100,keys.length);ki++)delete rst.seen[keys[ki]];rst.count=Math.max(0,rst.count-100);}"
                + "send(ru,d.title||document.title||'Media',w.location.href);found=true;}catch(x){}}"
                + "if(found&&window.AboEzzatBridge&&d.title)window.AboEzzatBridge.onMetaFound(d.title,'');"
                + "var fs=d.querySelectorAll('iframe,frame');for(var k=0;k<fs.length;k++){try{if(scan(fs[k].contentWindow,seen))found=true;}catch(e){}}return found;}catch(e){return false;}}"
                + "var dramaFrameKey='';function reportDramaLiveFrame(){try{var h=(location.hostname||'').toLowerCase();"
                + "if(h!=='dramalive.cc'&&!h.endsWith('.dramalive.cc'))return;var f=document.activeElement;"
                + "if(!f||!f.tagName||String(f.tagName).toLowerCase()!=='iframe'){var fs=document.querySelectorAll('iframe,frame'),best=0;for(var z=0;z<fs.length;z++){var c=fs[z],st;try{st=getComputedStyle(c);}catch(x){continue;}if(st.display==='none'||st.visibility==='hidden'||Number(st.opacity||1)<.05)continue;var cr=c.getBoundingClientRect(),cw=Math.max(0,Math.min(innerWidth,cr.right)-Math.max(0,cr.left)),ch=Math.max(0,Math.min(innerHeight,cr.bottom)-Math.max(0,cr.top)),ca=cw*ch;if(ca>best){best=ca;f=c;}}}if(!f||!f.tagName||String(f.tagName).toLowerCase()!=='iframe')return;"
                + "var st=getComputedStyle(f);if(st.display==='none'||st.visibility==='hidden'||Number(st.opacity||1)<.05)return;var r=f.getBoundingClientRect(),w=Math.max(0,Math.min(innerWidth,r.right)-Math.max(0,r.left)),hh=Math.max(0,Math.min(innerHeight,r.bottom)-Math.max(0,r.top));"
                + "if(w*hh<12000)return;var u=f.src||f.getAttribute('src')||'';if(!/^https?:/i.test(u)||u==='about:blank'||u.length>4096)return;"
                + "var k=u.split('#')[0];if(k!==dramaFrameKey){dramaFrameKey=k;var t=document.title||'Drama Live',p='';"
                + "var m=document.querySelector(\"meta[property='og:image'],meta[name='twitter:image']\");if(m)p=m.content||'';"
                + "if(window.AboEzzatBridge&&window.AboEzzatBridge.onActivePlayerFrameChanged)window.AboEzzatBridge.onActivePlayerFrameChanged(u,t,p);}}catch(e){}}"
                + "if((location.hostname||'').toLowerCase()==='dramalive.cc'||(location.hostname||'').toLowerCase().endsWith('.dramalive.cc')){"
                + "document.addEventListener('focusin',function(e){if(e.target&&String(e.target.tagName||'').toLowerCase()==='iframe')setTimeout(reportDramaLiveFrame,120);},true);"
                + "document.addEventListener('pointerdown',function(e){if(e.target&&String(e.target.tagName||'').toLowerCase()==='iframe')setTimeout(reportDramaLiveFrame,120);},true);"
                + "window.addEventListener('blur',function(){setTimeout(reportDramaLiveFrame,80);},true);document.addEventListener('focusout',function(){setTimeout(reportDramaLiveFrame,150);},true);document.addEventListener('visibilitychange',reportDramaLiveFrame,true);setInterval(reportDramaLiveFrame,500);}"
                + "function tick(){scan(window,[]);}['playing','play','loadedmetadata','canplay','durationchange','emptied','stalled','suspend'].forEach(function(n){document.addEventListener(n,tick,true);});"
                + "document.addEventListener('click',function(){setTimeout(tick,350);setTimeout(tick,900);setTimeout(tick,1800);},true);window.addEventListener('load',tick,true);window.addEventListener('pageshow',tick,true);window.addEventListener('focus',tick,true);"
                + "try{new MutationObserver(function(){tick();reportDramaLiveFrame();}).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});}catch(e){}"
                + "tick();setInterval(tick,900);"
                + "var lastRoute=location.href;function routeChanged(){try{var u=location.href;if(!u||u===lastRoute)return;lastRoute=u;"
                + "if(!window.AboEzzatBridge)return;var h=(location.hostname||'').toLowerCase();"
                + "if(h==='tiktok.com'||h.endsWith('.tiktok.com'))window.AboEzzatBridge.onTikTokPageChanged(u,document.title||'','');"
                + "else if(h==='youtube.com'||h.endsWith('.youtube.com')||h==='youtu.be')window.AboEzzatBridge.onYouTubePageChanged(u);"
                + "}catch(e){}}"
                + "['pushState','replaceState'].forEach(function(k){try{var original=history[k];history[k]=function(){var result=original.apply(this,arguments);setTimeout(routeChanged,0);return result;};}catch(e){}});"
                + "window.addEventListener('popstate',routeChanged,true);window.addEventListener('hashchange',routeChanged,true);"
                + "window.addEventListener('pageshow',routeChanged,true);window.addEventListener('focus',routeChanged,true);"
                + "document.addEventListener('visibilitychange',function(){if(!document.hidden)routeChanged();},true);"
                + "document.addEventListener('DOMContentLoaded',routeChanged,true);setTimeout(routeChanged,120);setInterval(routeChanged,700);"
                + "}catch(e){}})();";
        view.evaluateJavascript(js, null);
    }

    // X's public syndication endpoint can expose the original muxed MP4 (video + audio).
    // Prefer this source over separate silent HLS renditions when the user has enabled capture.
    private void extractReceiverXViaSyndication(String postUrl) {
        if (!sharedBrowserCaptureMode || !isXBrowserPage(postUrl)
                || postUrl == null || postUrl.trim().isEmpty()) return;
        final String cleanPostUrl = postUrl.trim();
        final String postId;
        try {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("/status/(\\d+)")
                    .matcher(Uri.parse(cleanPostUrl).getPath() == null ? "" : Uri.parse(cleanPostUrl).getPath());
            if (!matcher.find()) return;
            postId = matcher.group(1);
        } catch (Exception ignored) {
            return;
        }
        if (receiverXSyndicationCompleted.contains(postId)
                || !receiverXSyndicationInFlight.add(postId)) return;
        final String token;
        try {
            double value = (Double.parseDouble(postId) / 1.0e15d) * Math.PI;
            java.math.BigDecimal number = java.math.BigDecimal.valueOf(value).stripTrailingZeros();
            java.math.BigDecimal integerPart = number.setScale(0, java.math.RoundingMode.DOWN);
            StringBuilder encoded = new StringBuilder(integerPart.toBigInteger().toString(36));
            java.math.BigDecimal fraction = number.subtract(integerPart).abs();
            if (fraction.signum() != 0) {
                encoded.append('.');
                for (int i = 0; i < 24 && fraction.signum() != 0; i++) {
                    fraction = fraction.multiply(java.math.BigDecimal.valueOf(36));
                    int digit = fraction.intValue();
                    encoded.append(Character.forDigit(digit, 36));
                    fraction = fraction.subtract(java.math.BigDecimal.valueOf(digit));
                }
            }
            token = encoded.toString().replace("0", "").replace(".", "");
        } catch (Exception error) {
            receiverXSyndicationInFlight.remove(postId);
            return;
        }
        final String endpoint = "https://cdn.syndication.twimg.com/tweet-result?id="
                + postId + "&token=" + Uri.encode(token);
        new Thread(() -> {
            HttpURLConnection connection = null;
            String selectedUrl = "";
            try {
                connection = (HttpURLConnection) new URL(endpoint).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(7000);
                connection.setReadTimeout(9000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", "Googlebot");
                connection.setRequestProperty("Accept", "application/json,text/plain,*/*");
                connection.setRequestProperty("Referer", "https://platform.twitter.com/");
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) throw new java.io.IOException("X syndication HTTP " + status);
                int declaredLength = connection.getContentLength();
                if (declaredLength > 2 * 1024 * 1024) throw new java.io.IOException("X syndication response too large");
                java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream input = connection.getInputStream()) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        if (output.size() + read > 2 * 1024 * 1024) {
                            throw new java.io.IOException("X syndication response exceeded limit");
                        }
                        output.write(buffer, 0, read);
                    }
                }
                org.json.JSONObject root = new org.json.JSONObject(
                        new String(output.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
                org.json.JSONArray lists = new org.json.JSONArray();
                org.json.JSONArray direct = root.optJSONArray("mediaDetails");
                if (direct != null) lists.put(direct);
                org.json.JSONObject quoted = root.optJSONObject("quoted_tweet");
                if (quoted != null && quoted.optJSONArray("mediaDetails") != null) {
                    lists.put(quoted.optJSONArray("mediaDetails"));
                }
                long bestBitrate = Long.MIN_VALUE;
                for (int li = 0; li < lists.length(); li++) {
                    org.json.JSONArray media = lists.optJSONArray(li);
                    if (media == null) continue;
                    for (int i = 0; i < media.length(); i++) {
                        org.json.JSONObject item = media.optJSONObject(i);
                        org.json.JSONObject info = item == null ? null : item.optJSONObject("video_info");
                        org.json.JSONArray variants = info == null ? null : info.optJSONArray("variants");
                        if (variants == null) continue;
                        for (int j = 0; j < variants.length(); j++) {
                            org.json.JSONObject variant = variants.optJSONObject(j);
                            if (variant == null || !"video/mp4".equalsIgnoreCase(
                                    variant.optString("content_type", ""))) continue;
                            String candidate = variant.optString("url", "").trim()
                                    .replace("\\/", "/").replace("&amp;", "&");
                            Uri mediaUri = Uri.parse(candidate);
                            String host = mediaUri.getHost() == null ? ""
                                    : mediaUri.getHost().toLowerCase(Locale.ROOT);
                            if (!"https".equalsIgnoreCase(mediaUri.getScheme())
                                    || !(host.equals("video.twimg.com") || host.endsWith(".video.twimg.com"))
                                    || !isXVideoCdnRequest(candidate)) continue;
                            long bitrate = variant.optLong("bitrate", 0L);
                            if (bitrate > bestBitrate) {
                                bestBitrate = bitrate;
                                selectedUrl = candidate;
                            }
                        }
                    }
                }
                if (selectedUrl.isEmpty()) throw new java.io.IOException("No muxed X MP4 variant");
                final String muxedUrl = selectedUrl;
                runOnUiThread(() -> {
                    receiverXSyndicationInFlight.remove(postId);
                    if (isFinishing() || isDestroyed() || !sharedBrowserCaptureMode
                            || fallbackWebView == null || !isXBrowserPage(fallbackWebView.getUrl())
                            || !postId.equals(extractXPostId(fallbackWebView.getUrl()))) return;
                    java.util.LinkedHashMap<String, String> headers = new java.util.LinkedHashMap<>();
                    headers.put("User-Agent", "Googlebot");
                    headers.put("Referer", "https://platform.twitter.com/");
                    headers.put("Accept", "*/*");
                    receiverXSyndicationCompleted.add(postId);
                    queueSharedBrowserMediaCandidate(muxedUrl, headers);
                });
            } catch (Exception error) {
                Log.w(TAG, "X syndication extraction failed", error);
                receiverXSyndicationInFlight.remove(postId);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "AboAdam-X-Syndication").start();
    }

    private String extractXPostId(String pageUrl) {
        if (!isXBrowserPage(pageUrl)) return "";
        try {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("/status/(\\d+)")
                    .matcher(Uri.parse(pageUrl).getPath() == null ? "" : Uri.parse(pageUrl).getPath());
            return matcher.find() ? matcher.group(1) : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private void handleBrowserSpaRouteChange(String pageUrl, String title) {
        if (!isHttpUrl(pageUrl) || fallbackWebView == null) return;
        final String cleanUrl = pageUrl.trim();
        runOnUiThread(() -> {
            // SPA navigation is shared by phone and TV browser modes.
            if (isFinishing() || isDestroyed() || fallbackWebView == null) return;
            String actualUrl = fallbackWebView.getUrl();
            if (actualUrl == null || !cleanUrl.equals(actualUrl)) return;
            if (cleanUrl.equals(fallbackPageUrl)) return;

            boolean wasAutomaticLiveCapture = receiverTikTokLiveAutoCaptureMode;
            boolean isTikTokLivePage = isTikTokLiveBrowserPage(cleanUrl);
            // Arm automatic capture when an SPA route enters TikTok LIVE. Do not
            // override a capture session that the user explicitly started.
            if (!sharedBrowserCaptureMode && isTikTokLivePage) {
                receiverTikTokLiveAutoCaptureMode = true;
                sharedBrowserCaptureMode = true;
            } else if (wasAutomaticLiveCapture && !isTikTokLivePage) {
                receiverTikTokLiveAutoCaptureMode = false;
                sharedBrowserCaptureMode = false;
            }

            fallbackPageUrl = cleanUrl;
            // Drop every piece of route-scoped media state so an old player
            // cannot leak its URL, headers, title, or frame into the new page.
            lastSharedBrowserActiveFrameUrl = "";
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
            lastSharedBrowserAudioUrl = null;
            lastSharedBrowserHeaders = new java.util.LinkedHashMap<>();
            lastSharedBrowserTitle = "";
            if (title != null && !title.trim().isEmpty()) {
                String cleanTitle = title.trim();
                lastSharedBrowserTitle = cleanTitle.length() > 160
                        ? cleanTitle.substring(0, 160) : cleanTitle;
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            fallbackStreamCaptured = false;

            // Re-apply site-specific identity and synchronize phone/TV chrome.
            applyBrowserUserAgentForUrl(fallbackWebView, cleanUrl);
            if (browserAddress != null) {
                browserAddress.setText(cleanUrl);
                updateBrowserAddressChrome();
            }
            if (browserTabIndex >= 0 && browserTabIndex < browserTabUrls.size()) {
                String previousTabUrl = browserTabUrls.get(browserTabIndex);
                if (!cleanUrl.equals(previousTabUrl)) {
                    browserTabUrls.set(browserTabIndex, cleanUrl);
                    persistBrowserTabs();
                    refreshBrowserTabStrip();
                }
            }
            updateBrowserNavigationControls();

            // Re-arm page-aware browser protections and media hooks after a
            // same-document route transition, just as on a full page load.
            injectReceiverYouTubeAdSkip(fallbackWebView);
            injectReceiverPopupAndOverlayBlocker(fallbackWebView);
            injectReceiverXRouteTracker(fallbackWebView);
            if (sharedBrowserCaptureMode && isXBrowserPage(cleanUrl)) {
                extractReceiverXViaSyndication(cleanUrl);
            }
            if (isTikTokLivePage) injectReceiverTikTokLiveAutoplay(fallbackWebView);
            if (sharedBrowserCaptureMode) injectReceiverBrowserCapture(fallbackWebView);
            updateBrowserMediaButton();
        });
    }

    private void startBrowserCaptureFromCurrentPage() {
        String current = getBrowserCapturePageUrl();
        if (current.isEmpty()) {
            Toast.makeText(this, "افتح صفحة فيديو أولاً ثم ابدأ الالتقاط", Toast.LENGTH_LONG).show();
            return;
        }
        sharedBrowserCaptureMode = true;
        // A user-started session is manual and must survive leaving TikTok LIVE.
        receiverTikTokLiveAutoCaptureMode = false;
        fallbackStreamCaptured = false;
        lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
        lastSharedBrowserAudioUrl = null;
        lastSharedBrowserTitle = "";
        lastSharedBrowserHeaders = new java.util.LinkedHashMap<>();
        fallbackPageUrl = current;
        lastSharedBrowserActiveFrameUrl = "";
        synchronized (sharedBrowserCaptureLock) {
            sharedBrowserCaptureCandidates.clear();
        }
        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        updateBrowserMediaButton();
        if (fallbackWebView != null) {
            injectReceiverBrowserCapture(fallbackWebView);
            if (isXBrowserPage(current)) extractReceiverXViaSyndication(current);
        }
        Toast.makeText(this, "الالتقاط نشط؛ شغّل الفيديو داخل الصفحة الآن", Toast.LENGTH_LONG).show();
    }

    private void stopBrowserCapture() {
        sharedBrowserCaptureMode = false;
        receiverTikTokLiveAutoCaptureMode = false;
        lastSharedBrowserActiveFrameUrl = "";
        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        synchronized (sharedBrowserCaptureLock) {
            sharedBrowserCaptureCandidates.clear();
        }
        updateBrowserMediaButton();
        Toast.makeText(this, "تم إيقاف التقاط الوسائط", Toast.LENGTH_SHORT).show();
    }

    private void clearBrowserCaptureResults() {
        lastSharedBrowserActiveFrameUrl = "";
        fallbackStreamCaptured = false;
        lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
        lastSharedBrowserAudioUrl = null;
        lastSharedBrowserTitle = "";
        lastSharedBrowserHeaders = new java.util.LinkedHashMap<>();
        synchronized (sharedBrowserCaptureLock) {
            sharedBrowserCaptureCandidates.clear();
        }
        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        updateBrowserMediaButton();
        Toast.makeText(this, "تم مسح نتائج الالتقاط فقط", Toast.LENGTH_SHORT).show();
    }

    private void showSharedBrowserCaptureOptionsDialog(
            java.util.List<YoutubeDirectExtractor.QualityOption> videoOptions,
            String audioUrl, String title, java.util.Map<String, String> headers, String pageUrl) {
        if (videoOptions == null || videoOptions.isEmpty() || isFinishing() || isDestroyed()) return;

        final int navy = Color.rgb(10, 24, 44);
        final int card = Color.rgb(20, 43, 69);
        final int gold = Color.rgb(242, 190, 76);
        final String firstVideo = videoOptions.get(0).videoUrl;
        final String sourcePlatform = pageUrl == null ? "browser-capture" :
                (android.net.Uri.parse(pageUrl).getHost() == null ? "browser-capture"
                        : android.net.Uri.parse(pageUrl).getHost());
        final MediaOperationContext operation = new MediaOperationContext(pageUrl);
        operation.setExtractedMedia(firstVideo, audioUrl, sourcePlatform, title);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String sourceSummary = "تم التقاط " + videoOptions.size() + " مسار فيديو صالح";
        sourceSummary += audioUrl == null
                ? " (الصوت مضمّن في الفيديو إذا كان المصدر يحتوي عليه)."
                : " ومسار صوت منفصل؛ يمكن دمجه تلقائيًا عند التنزيل.";
        TextView summary = new TextView(this);
        summary.setText(sourceSummary + "\nالمصدر: " + sourcePlatform
                + "\nاختار الجودة أو الإجراء المطلوب:");
        summary.setTextColor(Color.WHITE);
        summary.setTextSize(14);
        summary.setGravity(Gravity.RIGHT);
        summary.setPadding(dp(8), dp(8), dp(8), dp(12));
        summary.setLineSpacing(dp(2), 1f);
        content.addView(summary);

        TextView tracksHeader = new TextView(this);
        tracksHeader.setText("المسارات المكتشفة (" + videoOptions.size() + ")");
        tracksHeader.setTextColor(gold);
        tracksHeader.setTextSize(14);
        tracksHeader.setTypeface(null, android.graphics.Typeface.BOLD);
        tracksHeader.setGravity(Gravity.RIGHT);
        tracksHeader.setPadding(dp(8), dp(8), dp(8), dp(8));
        content.addView(tracksHeader);

        for (int i = 0; i < videoOptions.size(); i++) {
            final YoutubeDirectExtractor.QualityOption option = videoOptions.get(i);
            if (option == null || !isHttpUrl(option.videoUrl)) continue;
            LinearLayout track = new LinearLayout(this);
            track.setOrientation(LinearLayout.VERTICAL);
            track.setPadding(dp(12), dp(10), dp(12), dp(10));
            track.setBackground(roundedBackground(card, Color.rgb(65, 91, 118), 12));
            track.setFocusable(true);
            track.setContentDescription("مسار فيديو " + (i + 1) + "، " + option.quality);

            TextView trackTitle = new TextView(this);
            String displayTitle = option.quality == null || option.quality.trim().isEmpty()
                    ? "مسار فيديو " + (i + 1) : option.quality.trim();
            trackTitle.setText("🎬  " + displayTitle);
            trackTitle.setTextColor(Color.WHITE);
            trackTitle.setTextSize(14);
            trackTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            track.addView(trackTitle);

            TextView trackInfo = new TextView(this);
            trackInfo.setText((option.title == null || option.title.trim().isEmpty()
                    ? title : option.title) + "\n" + compactBrowserCaptureUrl(option.videoUrl));
            trackInfo.setTextColor(Color.rgb(170, 195, 225));
            trackInfo.setTextSize(11);
            trackInfo.setTextDirection(View.TEXT_DIRECTION_LTR);
            trackInfo.setGravity(Gravity.LEFT);
            trackInfo.setMaxLines(3);
            trackInfo.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            trackInfo.setPadding(0, dp(5), 0, dp(8));
            trackInfo.setOnClickListener(v -> copyBrowserCaptureText("رابط مسار الفيديو", option.videoUrl));
            track.addView(trackInfo);

            LinearLayout trackActions = new LinearLayout(this);
            trackActions.setOrientation(LinearLayout.HORIZONTAL);
            trackActions.setGravity(Gravity.CENTER_VERTICAL);
            TextView playTrack = new TextView(this);
            playTrack.setText("▶ تشغيل هذه الجودة");
            playTrack.setTextColor(Color.WHITE);
            playTrack.setGravity(Gravity.CENTER);
            playTrack.setTextSize(12);
            playTrack.setPadding(dp(8), dp(9), dp(8), dp(9));
            playTrack.setBackground(roundedBackground(Color.rgb(28, 104, 83), Color.rgb(28, 104, 83), 8));
            playTrack.setFocusable(true);
            playTrack.setClickable(true);
            LinearLayout.LayoutParams playParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            playParams.setMargins(0, 0, dp(5), 0);
            trackActions.addView(playTrack, playParams);
            playTrack.setOnClickListener(v -> queueIncomingMedia(
                    option.videoUrl, option.audioUrl != null ? option.audioUrl : audioUrl,
                    headers, pageUrl));

            TextView copyTrack = new TextView(this);
            copyTrack.setText("نسخ الرابط");
            copyTrack.setTextColor(Color.WHITE);
            copyTrack.setGravity(Gravity.CENTER);
            copyTrack.setTextSize(12);
            copyTrack.setPadding(dp(8), dp(9), dp(8), dp(9));
            copyTrack.setBackground(roundedBackground(Color.rgb(38, 64, 96), Color.rgb(65, 91, 118), 8));
            copyTrack.setFocusable(true);
            copyTrack.setClickable(true);
            trackActions.addView(copyTrack, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
            copyTrack.setOnClickListener(v -> copyBrowserCaptureText("رابط مسار الفيديو", option.videoUrl));
            track.addView(trackActions);

            LinearLayout.LayoutParams trackParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            trackParams.bottomMargin = dp(8);
            content.addView(track, trackParams);
        }

        if (audioUrl != null && isHttpUrl(audioUrl)) {
            TextView audioTrack = new TextView(this);
            audioTrack.setText("♫  مسار صوت منفصل — اضغط لنسخ الرابط");
            audioTrack.setTextColor(Color.rgb(255, 190, 105));
            audioTrack.setTextSize(13);
            audioTrack.setGravity(Gravity.CENTER);
            audioTrack.setPadding(dp(12), dp(12), dp(12), dp(12));
            audioTrack.setBackground(roundedBackground(Color.rgb(65, 43, 29),
                    Color.rgb(160, 96, 45), 10));
            audioTrack.setFocusable(true);
            audioTrack.setClickable(true);
            audioTrack.setOnClickListener(v -> copyBrowserCaptureText("رابط مسار الصوت", audioUrl));
            LinearLayout.LayoutParams audioParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            audioParams.bottomMargin = dp(8);
            content.addView(audioTrack, audioParams);
        }

        Runnable[] actions = new Runnable[] {
                () -> displaySharedDownloadQualityPicker(videoOptions, firstVideo,
                        audioUrl, title, headers, false, pageUrl, sourcePlatform, operation),
                () -> {
                    java.util.List<YoutubeDirectExtractor.QualityOption> audioOptions =
                            new java.util.ArrayList<>();
                    String audioSource = audioUrl == null ? firstVideo : audioUrl;
                    audioOptions.add(new YoutubeDirectExtractor.QualityOption(
                            audioSource, null, title,
                            audioUrl == null ? "استخراج الصوت من الفيديو" : "المسار الصوتي الملتقط"));
                    displaySharedDownloadQualityPicker(audioOptions, firstVideo,
                            audioUrl, title, headers, true, pageUrl, sourcePlatform, operation);
                },
                () -> queueIncomingMedia(firstVideo, audioUrl, headers, pageUrl),
                () -> copyBrowserCaptureText("كل روابط الفيديو",
                        buildBrowserCaptureUrlsText(videoOptions, audioUrl)),
                () -> shareBrowserCaptureText("روابط الوسائط",
                        buildBrowserCaptureUrlsText(videoOptions, audioUrl))
        };
        String[] labels = {
                "⬇   تحميل الفيديو — اختيار الجودة",
                "♫   تحميل الصوت فقط — MP3",
                "▶   تشغيل أفضل مسار على الريسيفر",
                "نسخ كل روابط المسارات",
                "مشاركة روابط المسارات"
        };
        for (int i = 0; i < labels.length; i++) {
            final int actionIndex = i;
            TextView button = new TextView(this);
            button.setText(labels[i]);
            button.setTextColor(Color.WHITE);
            button.setTextSize(14);
            button.setGravity(Gravity.CENTER);
            button.setPadding(dp(14), dp(12), dp(14), dp(12));
            button.setMinHeight(dp(50));
            button.setFocusable(true);
            button.setClickable(true);
            button.setBackground(roundedBackground(card,
                    i == 0 ? gold : Color.rgb(65, 91, 118), 11));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(8);
            content.addView(button, params);
            button.setOnClickListener(v -> actions[actionIndex].run());
        }

        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("تم التقاط مسارات الوسائط")
                .setView(scroll)
                .setNegativeButton("إغلاق", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(navy));
                dialog.getWindow().setLayout(
                        Math.min(getResources().getDisplayMetrics().widthPixels - dp(28), dp(600)),
                        Math.min(getResources().getDisplayMetrics().heightPixels - dp(100), dp(720)));
            }
            if (content.getChildCount() > 2) content.getChildAt(2).requestFocus();
        });
        dialog.show();
    }

    private String buildBrowserCaptureUrlsText(
            java.util.List<YoutubeDirectExtractor.QualityOption> options, String audioUrl) {
        StringBuilder result = new StringBuilder();
        if (options != null) {
            for (int i = 0; i < options.size(); i++) {
                YoutubeDirectExtractor.QualityOption option = options.get(i);
                if (option == null || !isHttpUrl(option.videoUrl)) continue;
                if (result.length() > 0) result.append("\n");
                result.append("Video ").append(i + 1).append(" — ")
                        .append(option.quality == null ? "source" : option.quality)
                        .append("\n").append(option.videoUrl);
            }
        }
        if (isHttpUrl(audioUrl)) result.append("\nAudio\n").append(audioUrl);
        return result.toString();
    }

    // Web Video Caster can hand the receiver its local HTML proxy shell as if it
    // were a video/mp4 URL. It is not a media file: the observed endpoint returns
    // only a few hundred bytes and Media3 correctly rejects it as an unknown container.
    private boolean isWvcProxyIndexUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        String candidate = value.trim();
        // Match the complete URL text first. Android Uri parsing can normalize
        // authority/path differently for controller-provided DLNA URLs; this
        // endpoint must never reach Media3 just because that parser disagrees.
        java.util.regex.Pattern endpoint = java.util.regex.Pattern.compile(
                "(?i)^https?://(?:10(?:\\.\\d{1,3}){3}"
                + "|192\\.168(?:\\.\\d{1,3}){2}"
                + "|172\\.(?:1[6-9]|2[0-9]|3[0-1])(?:\\.\\d{1,3}){2}"
                + "|169\\.254(?:\\.\\d{1,3}){2})"
                + "(?::[0-9]{1,5})?/proxy/[A-Za-z0-9_-]{4,80}/index\\.html(?:[?#].*)?$");
        if (endpoint.matcher(candidate).matches()) return true;
        try {
            Uri uri = Uri.parse(candidate);
            String path = uri.getPath() == null ? "" : uri.getPath();
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            boolean privateIpv4 = host.matches(
                    "^(?:10(?:\\.\\d{1,3}){3}|192\\.168(?:\\.\\d{1,3}){2}"
                    + "|172\\.(?:1[6-9]|2[0-9]|3[0-1])(?:\\.\\d{1,3}){2}"
                    + "|169\\.254(?:\\.\\d{1,3}){2})$");
            return isHttpUrl(candidate) && privateIpv4
                    && path.matches("(?i)^/proxy/[A-Za-z0-9_-]{4,80}/index\\.html$");
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isDirectStreamUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        if (isPhoneLocalMediaUrl(value)) return true;
        if (isTikTokCdnVideoUrl(value) || isTikTokLiveCdnVideoUrl(value)
                || isXVideoCdnRequest(value)) return true;
        try {
            Uri uri = Uri.parse(value.trim());
            String path = uri.getPath();
            String lowerPath = path == null ? "" : path.toLowerCase(Locale.ROOT);
            String lower = value.toLowerCase(Locale.ROOT);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ("rtsp".equals(scheme) && uri.getHost() != null) return true;
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            // Object stores (for example Cloudflare R2/S3) often expose signed media
            // URLs without a file extension in the path. Their signed
            // response-content-disposition query parameter carries the real filename.
            String declaredFilename = getUrlDeclaredFilename(value).toLowerCase(Locale.ROOT);
            boolean declaredVideoFile = declaredFilename.matches(
                    ".*\\.(mp4|m4v|mkv|webm|mov|flv|avi|mpg|mpeg|3gp|ogv|wmv|vob|ts|m2ts|m3u8|mpd|mp3|m4a|aac|ogg|oga|opus|wav|flac)$");
            if (declaredVideoFile) return true;
            // Social CDNs frequently return signed, extensionless video URLs. Treat
            // only recognizable video endpoints as direct streams; do not re-run
            // page extraction for a valid Facebook/Instagram/Threads/TikTok/X stream.
            boolean knownSocialCdnVideo = isXVideoCdnRequest(value)
                    || lowerPath.contains("/ext_tw_video/")
                    || lowerPath.contains("/amplify_video/")
                    || lowerPath.contains("/tweet_video/")
                    || ((host.contains("tiktokcdn") || host.contains("tiktokv")
                    || host.contains("byteoversea") || host.contains("ibytedtos"))
                    && (lowerPath.contains("/video/") || lowerPath.contains("/obj/")
                    || lowerPath.contains("/tos/")))
                    // Facebook frequently serves signed extensionless MP4 streams from
                    // scontent*.fbcdn.net with /v/t... or /o1/v/t... paths.
                    || ((host.endsWith("fbcdn.net") || host.endsWith("fbsbx.com"))
                    && (host.startsWith("video.") || lowerPath.contains("/v/t")
                    || lowerPath.contains("/t39.") || lowerPath.contains("/t42.")
                    || lowerPath.contains("/video/") || lowerPath.contains("/reel/")))
                    || (host.endsWith("cdninstagram.com")
                    && (lowerPath.contains("/t50.") || lowerPath.contains("/v/t")));
            return knownSocialCdnVideo
                    || lowerPath.endsWith(".mp4") || lowerPath.endsWith(".m4v")
                    || lowerPath.endsWith(".mkv") || lowerPath.endsWith(".webm") || lowerPath.endsWith(".mov")
                    || lowerPath.endsWith(".flv") || lowerPath.endsWith(".avi")
                    || lowerPath.endsWith(".mpg") || lowerPath.endsWith(".mpeg")
                    || lowerPath.endsWith(".3gp") || lowerPath.endsWith(".ogv")
                    || lowerPath.endsWith(".wmv") || lowerPath.endsWith(".vob")
                    || lowerPath.endsWith(".ts") || lowerPath.endsWith(".m2ts")
                    || lowerPath.endsWith(".m3u8") || lowerPath.endsWith(".mpd")
                    || lowerPath.endsWith(".ism") || lowerPath.endsWith(".ismc")
                    || lowerPath.endsWith(".mp3") || lowerPath.endsWith(".m4a")
                    || lowerPath.endsWith(".aac") || lowerPath.endsWith(".ogg")
                    || lowerPath.endsWith(".oga") || lowerPath.endsWith(".opus")
                    || lowerPath.endsWith(".wav") || lowerPath.endsWith(".flac")
                    || lowerPath.endsWith(".mid") || lowerPath.endsWith(".midi")
                    || lower.contains("mime=video") || lower.contains("type=video")
                    || lower.contains("mime_type=video_mp4")
                    || lower.contains("video_playback") || lower.contains("/videoplayback")
                    || lower.contains("contenttype=video")
                    || lower.contains("mime=audio") || lower.contains("type=audio")
                    || lower.contains("audio_playback") || lower.contains("/audioplayback")
                    || lower.contains("contenttype=audio");
        } catch (Exception ignored) {
            return false;
        }
    }

    private String resolveExtractedUrl(String value, String pageUrl) {
        String candidate = cleanExtractedUrl(value);
        if (candidate != null) return candidate;
        if (value == null || pageUrl == null) return null;
        try {
            return cleanExtractedUrl(new URL(new URL(pageUrl), value.trim()).toString());
        } catch (Exception ignored) {
            return null;
        }
    }

    private String cleanExtractedUrl(String value) {
        if (value == null) return null;
        String candidate = value.trim()
                .replace("\\/", "/")
                .replace("\\u0026", "&")
                .replace("\\u003d", "=")
                .replace("\\u002F", "/")
                .replace("&amp;", "&")
                .replace("&#38;", "&")
                .replace("\\u0026", "&");
        while (candidate.endsWith("\\") || candidate.endsWith(",")
                || candidate.endsWith(";") || candidate.endsWith(")")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        if (candidate.startsWith("//")) candidate = "https:" + candidate;
        return candidate.startsWith("http://") || candidate.startsWith("https://")
                || candidate.startsWith("rtsp://") ? candidate : null;
    }

    /**
     * Resolve same-origin JSON indexes referenced by a player HTML page.
     * This intentionally does not crawl arbitrary hosts or execute page scripts.
     */
    private String extractLinkedJsonMedia(String html, String pageUrl) {
        if (html == null || html.isEmpty() || pageUrl == null) return null;
        java.util.LinkedHashSet<String> jsonUrls = new java.util.LinkedHashSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "(?is)(?:src|href|data-src|data-config|configUrl|indexUrl|jsonUrl)\\s*[=:]\\s*['\\\"]([^'\\\"]{1,2048}?\\.json(?:[?#][^'\\\"]*)?)['\\\"]")
                .matcher(html);
        while (matcher.find() && jsonUrls.size() < 5) {
            String resolved = resolveExtractedUrl(matcher.group(1), pageUrl);
            if (resolved != null && isHttpUrl(resolved) && isSameOrigin(pageUrl, resolved)) {
                jsonUrls.add(resolved);
            }
        }

        int checked = 0;
        for (String jsonUrl : jsonUrls) {
            if (checked++ >= 3) break;
            HttpURLConnection jsonConnection = null;
            try {
                jsonConnection = (HttpURLConnection) new URL(jsonUrl).openConnection();
                jsonConnection.setInstanceFollowRedirects(false);
                jsonConnection.setConnectTimeout(5000);
                jsonConnection.setReadTimeout(7000);
                jsonConnection.setRequestProperty("User-Agent",
                        "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36");
                jsonConnection.setRequestProperty("Accept", "application/json,text/plain,*/*;q=0.8");
                jsonConnection.setRequestProperty("Referer", pageUrl);
                String cookie = CookieManager.getInstance().getCookie(jsonUrl);
                if (cookie != null && !cookie.isEmpty() && cookie.length() <= 8192
                        && !cookie.contains("\r") && !cookie.contains("\n")) {
                    jsonConnection.setRequestProperty("Cookie", cookie);
                }
                int status = jsonConnection.getResponseCode();
                String type = jsonConnection.getContentType();
                if (status < 200 || status >= 300
                        || (type != null && !type.toLowerCase(Locale.ROOT).contains("json")
                        && !jsonUrl.toLowerCase(Locale.ROOT).contains(".json"))) {
                    continue;
                }
                StringBuilder body = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        jsonConnection.getInputStream(), StandardCharsets.UTF_8))) {
                    char[] buffer = new char[4096];
                    int count;
                    while ((count = reader.read(buffer)) != -1 && body.length() < 2 * 1024 * 1024) {
                        body.append(buffer, 0, count);
                    }
                }
                String jsonBody = body.toString();
                String media = extractDirectMediaFromHtml(jsonBody, jsonUrl);
                if (media != null && (isDirectStreamUrl(media)
                        || isJsonMediaFieldCandidate(jsonBody, jsonUrl, media))) return media;
            } catch (Exception e) {
                Log.w(TAG, "Same-origin JSON index lookup failed");
            } finally {
                if (jsonConnection != null) jsonConnection.disconnect();
            }
        }
        return null;
    }

    private String buildJsonIndexDiagnostic(int status, String contentType, String body) {
        StringBuilder out = new StringBuilder();
        out.append("HTTP ").append(status)
                .append("; type=").append(contentType == null ? "unknown" : contentType)
                .append("; chars=").append(body == null ? 0 : body.length());
        if (body == null || body.trim().isEmpty()) {
            out.append("; body=empty");
            return out.toString();
        }
        // Some providers return a tiny PNG placeholder/error image from a URL
        // ending in .json. Never mislabel binary image bytes as a JSON scalar.
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            out.append("; body=non-json-image");
            return out.toString();
        }
        try {
            Object root = new org.json.JSONTokener(body).nextValue();
            if (root instanceof JSONObject) {
                JSONObject object = (JSONObject) root;
                out.append("; JSON=object; keys=");
                java.util.Iterator<String> keys = object.keys();
                int count = 0;
                while (keys.hasNext() && count < 12) {
                    if (count > 0) out.append(",");
                    String key = keys.next();
                    String safeKey = key == null ? "" : key.replaceAll("[^A-Za-z0-9_-]", "");
                    out.append(safeKey.substring(0, Math.min(48, safeKey.length())));
                    count++;
                }
                if (keys.hasNext()) out.append(",more");
            } else if (root instanceof org.json.JSONArray) {
                out.append("; JSON=array");
            } else {
                out.append("; JSON=scalar");
            }
            StringBuilder shape = new StringBuilder();
            appendJsonShape(root, "", shape, 0, new int[] {0});
            if (shape.length() > 0) out.append("; shape=").append(shape);
        } catch (Exception ignored) {
            out.append("; JSON=invalid-or-non-json");
        }
        return out.toString();
    }

    // Report only JSON field paths and value types, never values. This reveals
    // unfamiliar track/index schemas without exposing signed URLs, tokens or IPs.
    private void appendJsonShape(Object node, String path, StringBuilder out,
            int depth, int[] count) {
        if (node == null || depth > 4 || count[0] >= 24) return;
        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext() && count[0] < 24) {
                String key = keys.next();
                String safeKey = key == null ? "field"
                        : key.replaceAll("[^A-Za-z0-9_-]", "");
                if (safeKey.isEmpty()) safeKey = "field";
                Object value = object.opt(key);
                String childPath = path.isEmpty() ? safeKey : path + "." + safeKey;
                String type = value instanceof JSONObject ? "object"
                        : value instanceof org.json.JSONArray ? "array"
                        : value instanceof String ? "string"
                        : value instanceof Number ? "number"
                        : value instanceof Boolean ? "boolean" : "null";
                if (out.length() > 0) out.append(",");
                out.append(childPath).append(":").append(type);
                count[0]++;
                if (value instanceof JSONObject || value instanceof org.json.JSONArray) {
                    appendJsonShape(value, childPath, out, depth + 1, count);
                }
            }
        } else if (node instanceof org.json.JSONArray) {
            org.json.JSONArray array = (org.json.JSONArray) node;
            int limit = Math.min(array.length(), 3);
            for (int i = 0; i < limit && count[0] < 24; i++) {
                Object value = array.opt(i);
                String childPath = path + "[]";
                String type = value instanceof JSONObject ? "object"
                        : value instanceof org.json.JSONArray ? "array"
                        : value instanceof String ? "string"
                        : value instanceof Number ? "number"
                        : value instanceof Boolean ? "boolean" : "null";
                if (out.length() > 0) out.append(",");
                out.append(childPath).append(":").append(type);
                count[0]++;
                if (value instanceof JSONObject || value instanceof org.json.JSONArray) {
                    appendJsonShape(value, childPath, out, depth + 1, count);
                }
            }
        }
    }

    private boolean isSameOrigin(String firstUrl, String secondUrl) {
        try {
            URL first = new URL(firstUrl);
            URL second = new URL(secondUrl);
            int firstPort = first.getPort() >= 0 ? first.getPort()
                    : ("https".equalsIgnoreCase(first.getProtocol()) ? 443 : 80);
            int secondPort = second.getPort() >= 0 ? second.getPort()
                    : ("https".equalsIgnoreCase(second.getProtocol()) ? 443 : 80);
            return first.getProtocol().equalsIgnoreCase(second.getProtocol())
                    && first.getHost().equalsIgnoreCase(second.getHost())
                    && firstPort == secondPort;
        } catch (Exception ignored) {
            return false;
        }
    }

    // Extract only publicly exposed media URLs from page metadata or player JSON.
    // No login, DRM, signature bypass, or protected-stream circumvention is attempted.
    private String extractDirectMediaFromHtml(String html, String pageUrl) {
        if (html == null || html.isEmpty()) return null;
        java.util.LinkedHashSet<String> candidates = new java.util.LinkedHashSet<>();

        java.util.regex.Matcher metaTags = java.util.regex.Pattern
                .compile("(?is)<meta\\b[^>]*>")
                .matcher(html);
        while (metaTags.find()) {
            String tag = metaTags.group();
            java.util.regex.Matcher property = java.util.regex.Pattern
                    .compile("(?i)(?:property|name)\\s*=\\s*['\\\"]([^'\\\"]+)['\\\"]")
                    .matcher(tag);
            java.util.regex.Matcher content = java.util.regex.Pattern
                    .compile("(?i)content\\s*=\\s*['\\\"]([^'\\\"]+)['\\\"]")
                    .matcher(tag);
            if (!property.find() || !content.find()) continue;
            String key = property.group(1).toLowerCase(Locale.ROOT);
            if (key.equals("og:video") || key.equals("og:video:url")
                    || key.equals("og:video:secure_url")
                    || key.equals("twitter:player:stream")
                    || key.equals("twitter:player:stream:content_type")) {
                String candidate = cleanExtractedUrl(content.group(1));
                if (candidate != null) candidates.add(candidate);
            }
        }

        String[] fieldNames = new String[] {
                "playAddr", "play_addr", "downloadAddr", "download_addr",
                "contentUrl", "content_url", "video_url", "videoUrl",
                "playbackUrl", "playback_url", "hls_url", "hlsUrl",
                "playUrl", "play_url", "stream_url", "streamUrl",
                "hls_pull_url", "hlsPullUrl", "flv_pull_url", "flvPullUrl",
                "pull_url", "pullUrl", "liveUrl", "live_url",
                "flvUrl", "flv_url", "flvPullUrl", "flv_pull_url",
                "hlsPullUrl", "hls_pull_url", "live_play_url", "livePlayUrl",
                "src", "source", "file", "fileUrl", "file_url", "media", "mediaUrl",
                "media_url", "manifest", "manifestUrl", "manifest_url", "dashUrl",
                "dash_url", "mpdUrl", "mpd_url", "playlist", "playlistUrl",
                "playlist_url", "stream", "streamUrl", "stream_url", "url"
        };
        for (String field : fieldNames) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                    .compile("(?is)['\\\"]?" + java.util.regex.Pattern.quote(field)
                            + "['\\\"]?\\s*[:=]\\s*['\\\"]([^'\\\"]{8,})['\\\"]")
                    .matcher(html);
            while (matcher.find()) {
                String candidate = cleanExtractedUrl(matcher.group(1));
                if (candidate != null) candidates.add(candidate);
            }
        }

        // Capture common direct media extensions, including extensionless RTSP URLs
        // exposed by HTML media elements and public player configuration.
        java.util.regex.Matcher mediaElements = java.util.regex.Pattern
                .compile("(?is)<(?:video|audio|source)\\b[^>]*?\\b(?:src|data-src)\\s*=\\s*['\\\"]([^'\\\"]+)['\\\"]")
                .matcher(html);
        while (mediaElements.find()) {
            String candidate = resolveExtractedUrl(mediaElements.group(1), pageUrl);
            if (candidate != null && isDirectStreamUrl(candidate)) candidates.add(candidate);
        }

        java.util.regex.Matcher rawMedia = java.util.regex.Pattern
                .compile("(?is)(?:https?:\\?/\\?/|rtsp://)[^\\s'\\\"><]+?\\.(?:mp4|m4v|mkv|webm|mov|flv|avi|mpg|mpeg|3gp|ogv|wmv|vob|ts|m2ts|m3u8|mpd|ism|ismc|mp3|m4a|aac|ogg|oga|opus|wav|flac|wma)(?:[?#][^\\s'\\\"><]*)?")
                .matcher(html);
        while (rawMedia.find()) {
            String candidate = cleanExtractedUrl(rawMedia.group(0));
            if (candidate != null) candidates.add(candidate);
        }

        // Some live-TV providers expose the actual stream only inside an index.json
        // response. Parse JSON structurally instead of relying only on HTML regexes.
        // Keep media-key URLs separate so signed extension-less CDN URLs are not
        // discarded by the extension-based direct-URL classifier below.
        java.util.LinkedHashSet<String> jsonMediaCandidates = new java.util.LinkedHashSet<>();
        try {
            Object jsonRoot = new org.json.JSONTokener(html).nextValue();
            collectJsonMediaCandidates(jsonRoot, jsonMediaCandidates, pageUrl, 0, new int[] {0});
        } catch (Exception ignored) { }

        for (String candidate : candidates) {
            if (isDirectStreamUrl(candidate) && !candidate.equals(pageUrl)) return candidate;
        }
        for (String candidate : jsonMediaCandidates) {
            if (candidate != null && isHttpUrl(candidate) && !candidate.equals(pageUrl)) return candidate;
        }
        return null;
    }

    // Bound recursive parsing so unusually deep or oversized JSON cannot exhaust
    // the receiver's stack or keep the extraction worker busy indefinitely.
    private static final int MAX_JSON_DEPTH = 16;
    private static final int MAX_JSON_NODES = 5000;

    private boolean isExcludedJsonMediaKey(String normalizedKey) {
        if (normalizedKey == null || normalizedKey.isEmpty()) return false;
        String[] excluded = {
                "thumbnail", "thumbnailurl", "thumb", "poster", "cover",
                "preview", "previewurl", "avatar", "image", "imageurl",
                "logo", "icon", "subtitle", "subtitles", "caption",
                "description", "watermark", "ads", "advertisement", "adurl", "adtag",
                "banner", "sprite", "storyboard"
        };
        for (String token : excluded) {
            if (normalizedKey.equals(token) || normalizedKey.startsWith(token)
                    || normalizedKey.endsWith(token)) return true;
        }
        return false;
    }

    private boolean isLikelyMediaJsonKey(String normalizedKey) {
        if (normalizedKey == null || normalizedKey.isEmpty()
                || isExcludedJsonMediaKey(normalizedKey)) return false;
        // These keys commonly hold signed, extension-less CDN URLs in IPTV and
        // social-media player JSON. Avoid accepting arbitrary generic "url" fields.
        String[] mediaKeys = {
                "playaddr", "downloadaddr", "contenturl", "videourl",
                "playbackurl", "hlsurl", "playurl", "streamurl",
                "hlspullurl", "flvpullurl", "pullurl", "liveurl",
                "liveplayurl", "mediaurl", "manifesturl", "dashurl",
                "mpdurl", "playlisturl", "sourceurl", "fileurl",
                "flvurl", "srcurl"
        };
        for (String key : mediaKeys) {
            if (normalizedKey.equals(key)) return true;
        }
        return false;
    }

    private boolean isJsonMediaFieldCandidate(String html, String pageUrl, String mediaUrl) {
        if (html == null || html.isEmpty() || mediaUrl == null) return false;
        java.util.LinkedHashSet<String> jsonMediaCandidates = new java.util.LinkedHashSet<>();
        try {
            Object jsonRoot = new org.json.JSONTokener(html).nextValue();
            collectJsonMediaCandidates(jsonRoot, jsonMediaCandidates, pageUrl, 0, new int[] {0});
        } catch (Exception ignored) { }
        return jsonMediaCandidates.contains(mediaUrl);
    }

    private void collectJsonMediaCandidates(Object node,
            java.util.Set<String> candidates, String pageUrl,
            int depth, int[] visitedNodes) {
        if (node == null || depth > MAX_JSON_DEPTH
                || visitedNodes[0] >= MAX_JSON_NODES) return;
        visitedNodes[0]++;

        if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext() && visitedNodes[0] < MAX_JSON_NODES) {
                String key = keys.next();
                String normalizedKey = key == null ? "" : key.toLowerCase(Locale.ROOT)
                        .replace("-", "").replace("_", "");
                if (isExcludedJsonMediaKey(normalizedKey)) continue;
                Object value = object.opt(key);
                if (value instanceof String) {
                    String raw = ((String) value).trim();
                    String candidate = resolveExtractedUrl(raw, pageUrl);
                    if (candidate != null && !isImageUrl(candidate) && (isDirectStreamUrl(candidate)
                            || (isLikelyMediaJsonKey(normalizedKey) && isHttpUrl(candidate)))) {
                        candidates.add(candidate);
                    } else if (raw.length() > 1 && raw.length() <= 1024 * 1024
                            && (raw.startsWith("{") || raw.startsWith("["))) {
                        // Some APIs double-encode the player object as a JSON string.
                        try {
                            Object nested = new org.json.JSONTokener(raw).nextValue();
                            collectJsonMediaCandidates(nested, candidates, pageUrl,
                                    depth + 1, visitedNodes);
                        } catch (Exception ignored) { }
                    }
                } else if (value instanceof JSONObject || value instanceof org.json.JSONArray) {
                    collectJsonMediaCandidates(value, candidates, pageUrl,
                            depth + 1, visitedNodes);
                }
            }
        } else if (node instanceof org.json.JSONArray) {
            org.json.JSONArray array = (org.json.JSONArray) node;
            int length = Math.min(array.length(), MAX_JSON_NODES - visitedNodes[0]);
            for (int i = 0; i < length && visitedNodes[0] < MAX_JSON_NODES; i++) {
                Object value = array.opt(i);
                if (value instanceof String) {
                    String raw = ((String) value).trim();
                    String candidate = resolveExtractedUrl(raw, pageUrl);
                    if (candidate != null && !isImageUrl(candidate) && isDirectStreamUrl(candidate)) {
                        candidates.add(candidate);
                    } else if (raw.length() > 1 && raw.length() <= 1024 * 1024
                            && (raw.startsWith("{") || raw.startsWith("["))) {
                        try {
                            Object nested = new org.json.JSONTokener(raw).nextValue();
                            collectJsonMediaCandidates(nested, candidates, pageUrl,
                                    depth + 1, visitedNodes);
                        } catch (Exception ignored) { }
                    }
                } else if (value instanceof JSONObject || value instanceof org.json.JSONArray) {
                    collectJsonMediaCandidates(value, candidates, pageUrl,
                            depth + 1, visitedNodes);
                }
            }
        }
    }

    private volatile int extractionGeneration = 0;

    /**
     * YouTube pages received from Cast are resolved on the Receiver itself using
     * the exact NewPipe extractor and stream-selection policy used by Cast's
     * working native YouTube share route. The original page URL is retained only
     * for the SmartTube fallback if direct extraction fails.
     */
    /** Read only the current app WebView's YouTube cookies for authenticated extraction. */
    private String getYouTubeBrowserCookies(String pageUrl) {
        try {
            CookieManager manager = CookieManager.getInstance();
            java.util.LinkedHashSet<String> parts = new java.util.LinkedHashSet<>();
            String youtubeCookies = manager.getCookie("https://www.youtube.com/");
            if (youtubeCookies != null && !youtubeCookies.trim().isEmpty()) {
                for (String part : youtubeCookies.split(";")) {
                    if (part != null && !part.trim().isEmpty()) parts.add(part.trim());
                }
            }
            if (pageUrl != null && isYouTubeUrl(pageUrl)) {
                String pageCookies = manager.getCookie(pageUrl);
                if (pageCookies != null && !pageCookies.trim().isEmpty()) {
                    for (String part : pageCookies.split(";")) {
                        if (part != null && !part.trim().isEmpty()) parts.add(part.trim());
                    }
                }
            }
            String joined = android.text.TextUtils.join("; ", parts);
            if (joined.length() > 8192 || joined.contains("\r") || joined.contains("\n")) return null;
            return joined.isEmpty() ? null : joined;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void extractYouTubeOnReceiver(String pageUrl, java.util.Map<String, String> incomingHeaders) {
        final int generation = ++extractionGeneration;
        currentPlaybackFallbackUrl = pageUrl;
        smartTubeFallbackAttempted = false;
        extractionInProgress = true;
        extractionAttemptCount = 0;
        extractionStatus = "youtube_receiver_extracting";
        playbackStatusMessage = "الريسيفر يستخرج رابط الفيديو والصوت مباشرة من YouTube…";
        persistExtractionState();
        runOnUiThread(() -> {
            if (receiverStatusText != null) {
                receiverStatusText.setText("جاري استخراج فيديو YouTube على الريسيفر…");
            }
        });

        // Prefer the authenticated browser session explicitly supplied by Cast.
        // Fall back to this app's own WebView cookies only when Cast supplied none.
        String browserCookies = null;
        if (incomingHeaders != null) {
            for (java.util.Map.Entry<String, String> entry : incomingHeaders.entrySet()) {
                if (entry.getKey() != null && "cookie".equalsIgnoreCase(entry.getKey())) {
                    String candidate = entry.getValue();
                    if (candidate != null && !candidate.trim().isEmpty()
                            && candidate.length() <= 8192
                            && !candidate.contains("\r") && !candidate.contains("\n")) {
                        browserCookies = candidate;
                    }
                    break;
                }
            }
        }
        if (browserCookies == null) browserCookies = getYouTubeBrowserCookies(pageUrl);
        String browserUserAgent = null;
        if (incomingHeaders != null) {
            for (java.util.Map.Entry<String, String> entry : incomingHeaders.entrySet()) {
                if (entry.getKey() != null && "user-agent".equalsIgnoreCase(entry.getKey())) {
                    String candidate = entry.getValue();
                    if (candidate != null && !candidate.trim().isEmpty()
                            && candidate.length() <= 512
                            && !candidate.contains("\r") && !candidate.contains("\n")) {
                        browserUserAgent = candidate.trim();
                    }
                    break;
                }
            }
        }
        YoutubeDirectExtractor.extract(pageUrl,
                getPlayerSettingsPrefs().getInt("max_video_height", 0),
                browserCookies,
                browserUserAgent,
                new YoutubeDirectExtractor.Callback() {
            @Override
            public void onSuccess(String videoUrl, String audioUrl, String title, String quality) {
                if (generation != extractionGeneration || isFinishing()) return;
                if (videoUrl == null || videoUrl.trim().isEmpty() || !isHttpUrl(videoUrl)) {
                    onError("المستخرج لم يرجع رابط فيديو HTTP صالحًا");
                    return;
                }
                if (audioUrl != null && !audioUrl.trim().isEmpty() && !isHttpUrl(audioUrl)) {
                    audioUrl = null;
                }

                java.util.Map<String, String> streamHeaders = new java.util.LinkedHashMap<>();
                String userAgent = YoutubeDirectExtractor.getStreamUserAgent();
                if (userAgent != null && !userAgent.trim().isEmpty()) {
                    streamHeaders.put("User-Agent", userAgent);
                }
                streamHeaders.put("Referer", "https://www.youtube.com/");
                streamHeaders.put("Origin", "https://www.youtube.com");
                streamHeaders.put("Accept-Language", "ar-EG,ar;q=0.9,en-US;q=0.8");

                extractionInProgress = false;
                extractionStatus = "youtube_receiver_extracted";
                playbackStatusMessage = "تم استخراج فيديو YouTube على الريسيفر: "
                        + (title == null ? "" : title) + " — " + quality;
                persistExtractionState();
                Log.i(TAG, "Receiver extracted YouTube stream: quality=" + quality
                        + ", separateAudio=" + (audioUrl != null && !audioUrl.isEmpty()));
                playContent(videoUrl, audioUrl, streamHeaders);
            }

            @Override
            public void onError(String reason) {
                if (generation != extractionGeneration || isFinishing()) return;
                extractionInProgress = false;
                extractionStatus = "youtube_receiver_extract_failed";
                playbackStatusMessage = "فشل استخراج YouTube على الريسيفر: " + reason;
                persistExtractionState();
                Log.e(TAG, "Receiver-side YouTube extraction failed: " + reason);
                showExtractionFailureFallback(pageUrl);
            }
        });
    }

    private void resolveSharedVideoToStream(String pageUrl) {
        // Receiver accepts direct media URLs from Cast. A YouTube watch page means
        // sender-side extraction did not complete; do not run extractors on the TV.
        if (isYouTubeUrl(pageUrl)) {
            extractionInProgress = false;
            extractionStatus = "youtube_page_rejected";
            playbackStatusMessage = "لم يصل رابط فيديو مباشر من Cast.";
            persistExtractionState();
            showExtractionFailureFallback(pageUrl);
            return;
        }
        // Restore the pre-Dec-21 fast path for known live-provider playlist
        // endpoints. WVC local proxy index pages are explicitly excluded: they
        // are HTML bridge shells and must go through the dedicated proxy parser.
        if (isKnownHtmlHlsPlaylistUrl(pageUrl) && !isWvcProxyIndexUrl(pageUrl)) {
            extractionInProgress = false;
            extractionStatus = "known_html_hls_direct";
            playbackStatusMessage = "تم التعرف على رابط HLS مباشر";
            persistExtractionState();
            playContent(pageUrl, null);
            return;
        }
        // Other index.html pages are not proof of HLS. Probe their response body
        // and parse HTML/linked JSON before handing them to Media3.
        final int generation = ++extractionGeneration;
        lastJsonIndexDiagnostic = "";
        android.content.SharedPreferences settings =
                getSharedPreferences("receiver_settings", MODE_PRIVATE);
        // WVC /proxy/.../index.html is a local HTML bridge, not a public
        // media URL. Resolve it with the bounded HTML/linked-JSON parser only;
        // remote Cobalt and social extractors cannot understand this local shell
        // and may incorrectly report it as an unsupported source page.
        final boolean wvcLocalProxyInput = isWvcProxyIndexUrl(pageUrl);
        boolean useCobalt = !wvcLocalProxyInput
                && settings.getBoolean("receiver_engine_cobalt", true);
        boolean jsonIndexInput = false;
        try {
            String inputPath = new URL(pageUrl).getPath();
            jsonIndexInput = inputPath != null
                    && inputPath.toLowerCase(Locale.ROOT).endsWith(".json");
        } catch (Exception ignored) { }
        // A direct JSON index and a WVC local proxy shell must use the
        // structural page parser even if generic page extraction is disabled.
        boolean usePage = settings.getBoolean("receiver_engine_page", true)
                || jsonIndexInput || wvcLocalProxyInput;
        boolean useSocial = !wvcLocalProxyInput
                && settings.getBoolean("receiver_engine_social", true);
        final boolean directJsonIndexInput = jsonIndexInput;
        if (directJsonIndexInput) {
            lastJsonIndexDiagnostic = "JSON index resolver: enabled for direct .json URL";
        }
        String configured = settings.getString("cobalt_endpoint", "").trim();
        java.util.ArrayList<String> endpoints = new java.util.ArrayList<>();
        if (useCobalt && !configured.isEmpty()) {
            for (String endpoint : configured.split("[,;\\s]+")) {
                if (isHttpUrl(endpoint)) endpoints.add(endpoint);
            }
        }

        int tasks = (useCobalt ? Math.max(1, endpoints.size()) : 0)
                + (usePage ? 1 : 0) + (useSocial ? 1 : 0);
        extractionInProgress = true;
        extractionAttemptCount = 0;
        extractionStatus = "starting_parallel";
        persistExtractionState();
        runOnUiThread(() -> {
            if (receiverStatusText != null) {
                receiverStatusText.setText("تشغيل محركات الاستخراج المفعّلة بالتوازي…");
            }
        });
        if (tasks == 0) {
            extractionInProgress = false;
            extractionStatus = "web_fallback";
            persistExtractionState();
            runOnUiThread(() -> showExtractionFailureFallback(pageUrl));
            return;
        }

        final ReceiverParallelExtractionRun run =
                new ReceiverParallelExtractionRun(pageUrl, generation, tasks);

        // Each configured/self-hosted Cobalt endpoint gets its own worker.
        if (useCobalt) {
            if (endpoints.isEmpty()) {
                run.failed();
            } else {
                for (String endpoint : endpoints) {
                    Thread worker = new Thread(() -> {
                        try {
                            String result = resolveWithCobaltEndpoint(pageUrl, endpoint);
                            if (result != null && isHttpUrl(result)) {
                                run.candidate(result, "Cobalt", true, false);
                            } else {
                                run.failed();
                            }
                        } catch (Exception e) {
                            Log.w(TAG, "Parallel Cobalt resolver failed", e);
                            run.failed();
                        }
                    }, "CobaltResolver");
                    worker.setDaemon(true);
                    worker.start();
                }
            }
        }

        // Generic page metadata/content-type parsing runs independently.
        if (usePage) {
            Thread worker = new Thread(() -> {
                HttpURLConnection connection = null;
                try {
                    URL url = new URL(pageUrl);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setInstanceFollowRedirects(true);
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(12000);
                    connection.setRequestProperty("User-Agent",
                            "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36");
                    boolean jsonIndexRequest = false;
                    try {
                        String requestPath = new URL(pageUrl).getPath();
                        jsonIndexRequest = requestPath != null
                                && requestPath.toLowerCase(Locale.ROOT).endsWith(".json");
                    } catch (Exception ignored) { }
                    connection.setRequestProperty("Accept", jsonIndexRequest
                            ? "application/json,text/plain,application/*;q=0.9,*/*;q=0.8"
                            : "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                    connection.setRequestProperty("Accept-Language", "en-US,en;q=0.8");
                    // Reuse the TikTok WebView request context when resolving the original
                    // watch page; otherwise the Receiver fetches it as an unrelated client.
                    if (isTikTokSourcePageUrl(pageUrl) && pendingPlaybackHeaders != null) {
                        for (java.util.Map.Entry<String, String> entry : pendingPlaybackHeaders.entrySet()) {
                            String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
                            String value = entry.getValue();
                            if (value == null || value.isEmpty() || value.length() > ("cookie".equals(key) ? 8192 : 2048)
                                    || value.contains("\r") || value.contains("\n")) continue;
                            if ("user-agent".equals(key) || "cookie".equals(key) || "referer".equals(key)
                                    || "origin".equals(key) || "accept".equals(key) || "accept-language".equals(key)
                                    || "sec-fetch-site".equals(key) || "sec-fetch-mode".equals(key)
                                    || "sec-fetch-dest".equals(key) || "sec-ch-ua".equals(key)
                                    || "sec-ch-ua-mobile".equals(key) || "sec-ch-ua-platform".equals(key)
                                    || "priority".equals(key)) {
                                connection.setRequestProperty(key, value);
                            }
                        }
                    }
                    // A directly shared JSON index may rely on cookies already stored
                    // for that exact URL by the Receiver browser. Reuse only the
                    // matching CookieManager cookie; never forward cookies cross-origin.
                    if (directJsonIndexInput && connection.getRequestProperty("Cookie") == null) {
                        String storedCookie = CookieManager.getInstance().getCookie(pageUrl);
                        if (storedCookie != null && !storedCookie.isEmpty()
                                && storedCookie.length() <= 8192
                                && !storedCookie.contains("\r") && !storedCookie.contains("\n")) {
                            connection.setRequestProperty("Cookie", storedCookie);
                        }
                    }
                    // Record only whether request context was available; never log cookie or header values.
                    final boolean sentCookie = connection.getRequestProperty("Cookie") != null
                            && !connection.getRequestProperty("Cookie").isEmpty();
                    final boolean sentReferer = connection.getRequestProperty("Referer") != null
                            && !connection.getRequestProperty("Referer").isEmpty();
                    final boolean sentOrigin = connection.getRequestProperty("Origin") != null
                            && !connection.getRequestProperty("Origin").isEmpty();
                    int status = connection.getResponseCode();
                    String responseType = connection.getContentType();
                    if (jsonIndexRequest) {
                        lastJsonIndexDiagnostic = "HTTP " + status + "; type="
                                + (responseType == null ? "unknown" : responseType);
                    }
                    if (status >= 200 && status < 400) {
                        String type = responseType == null ? "" : responseType.toLowerCase(Locale.ROOT);
                        boolean mediaContentType = type.startsWith("video/")
                                || type.startsWith("audio/")
                                || type.contains("application/vnd.apple.mpegurl")
                                || type.contains("application/x-mpegurl")
                                || type.contains("application/dash+xml")
                                || type.contains("application/x-flv");
                        java.io.InputStream responseBody = null;
                        if (mediaContentType) {
                            // A few DLNA phone proxies label their HTML/JSON index endpoint
                            // as video/mp4. Never trust Content-Type alone: inspect a bounded
                            // prefix and only hand recognizable media containers to Media3.
                            java.io.BufferedInputStream probeStream =
                                    new java.io.BufferedInputStream(connection.getInputStream(), 8192);
                            probeStream.mark(8192);
                            byte[] prefix = new byte[4096];
                            int prefixLength = probeStream.read(prefix);
                            probeStream.reset();
                            responseBody = probeStream;
                            boolean confirmedMedia = false;
                            if (prefixLength >= 4) {
                                confirmedMedia = (prefixLength >= 8
                                        && prefix[4] == 'f' && prefix[5] == 't'
                                        && prefix[6] == 'y' && prefix[7] == 'p')
                                        || (prefix[0] == 0x1A && (prefix[1] & 0xFF) == 0x45
                                        && (prefix[2] & 0xFF) == 0xDF && (prefix[3] & 0xFF) == 0xA3)
                                        || (prefix[0] == 'I' && prefix[1] == 'D'
                                        && prefix[2] == '3')
                                        || (prefix[0] == 'O' && prefix[1] == 'g'
                                        && prefix[2] == 'g' && prefix[3] == 'S')
                                        || (prefix[0] == 'F' && prefix[1] == 'L'
                                        && prefix[2] == 'V')
                                        || (prefix[0] == 'R' && prefix[1] == 'I'
                                        && prefix[2] == 'F' && prefix[3] == 'F')
                                        || (prefix[0] == '#' && prefixLength >= 7
                                        && new String(prefix, 0, Math.min(prefixLength, 7),
                                        StandardCharsets.US_ASCII).startsWith("#EXTM3U"))
                                        || ((prefix[0] & 0xFF) == 0x47 && prefixLength >= 377
                                        && (prefix[188] & 0xFF) == 0x47
                                        && (prefix[376] & 0xFF) == 0x47)
                                        || ((prefix[0] & 0xFF) == 0xFF
                                        && (prefix[1] & 0xF6) == 0xF0);
                            }
                            if (confirmedMedia) {
                                run.candidate(connection.getURL().toString(), "Verified media signature", false, true);
                                return;
                            }
                            Log.w(TAG, "Media Content-Type rejected by body probe; parsing as page"
                                    + ", type=" + type + ", prefixBytes=" + Math.max(0, prefixLength));
                        }
                        StringBuilder html = new StringBuilder();
                        java.io.InputStream pageStream = responseBody == null
                                ? connection.getInputStream() : responseBody;
                        try (BufferedReader reader = new BufferedReader(
                                new InputStreamReader(pageStream, StandardCharsets.UTF_8))) {
                            char[] buffer = new char[8192];
                            int count;
                            while ((count = reader.read(buffer)) != -1 && html.length() < 4 * 1024 * 1024) {
                                html.append(buffer, 0, count);
                            }
                        }
                        String pageContent = html.toString();
                        if (jsonIndexRequest) {
                            String responseHost = "";
                            try {
                                String host = connection.getURL().getHost();
                                responseHost = host == null ? "" : host.toLowerCase(Locale.ROOT);
                            } catch (Exception ignored) { }
                            String disposition = connection.getHeaderField("Content-Disposition");
                            String safeDisposition = "none";
                            if (disposition != null) {
                                String lowerDisposition = disposition.toLowerCase(Locale.ROOT);
                                safeDisposition = lowerDisposition.startsWith("attachment")
                                        ? "attachment" : lowerDisposition.startsWith("inline")
                                        ? "inline" : "present";
                            }
                            String finalPath = "";
                            try {
                                String pathOnly = connection.getURL().getPath();
                                finalPath = pathOnly == null ? "" : pathOnly;
                                if (finalPath.length() > 160) finalPath = finalPath.substring(0, 160);
                            } catch (Exception ignored) { }
                            boolean redirected = !pageUrl.equals(connection.getURL().toString());
                            String declaredLength = connection.getHeaderField("Content-Length");
                            lastJsonIndexDiagnostic = buildJsonIndexDiagnostic(status, responseType, pageContent)
                                    + "; final-host=" + responseHost
                                    + "; final-path=" + (finalPath.isEmpty() ? "/" : finalPath)
                                    + "; redirected=" + (redirected ? "yes" : "no")
                                    + "; cookie=" + (sentCookie ? "present" : "absent")
                                    + "; referer=" + (sentReferer ? "present" : "absent")
                                    + "; origin=" + (sentOrigin ? "present" : "absent")
                                    + "; length=" + (declaredLength == null ? "unknown" : declaredLength)
                                    + "; disposition=" + safeDisposition;
                        }
                        // Some IPTV endpoints return the HLS manifest body from index.html
                        // (often text/plain or text/html) instead of exposing a .m3u8 URL.
                        // Confirm the manifest signature before handing the original URL to
                        // Media3; otherwise continue parsing the page for its real stream URL.
                        String manifestProbe = pageContent;
                        if (!manifestProbe.isEmpty() && manifestProbe.charAt(0) == 0xFEFF) manifestProbe = manifestProbe.substring(1);
                        manifestProbe = manifestProbe.trim();
                        // A few proxy endpoints wrap the actual playlist in a JSON string
                        // scalar. JSONTokener reports that wrapper as JSON=scalar, although
                        // the decoded string itself is a valid HLS manifest.
                        boolean decodedJsonString = false;
                        if (directJsonIndexInput && !manifestProbe.startsWith("#EXTM3U")) {
                            try {
                                Object scalar = new org.json.JSONTokener(manifestProbe).nextValue();
                                if (scalar instanceof String) {
                                    String decoded = ((String) scalar).trim();
                                    if (!decoded.isEmpty() && decoded.charAt(0) == 0xFEFF) {
                                        decoded = decoded.substring(1).trim();
                                    }
                                    if (decoded.startsWith("#EXTM3U")) {
                                        manifestProbe = decoded;
                                        decodedJsonString = true;
                                    }
                                }
                            } catch (Exception ignored) { }
                        }
                        if (manifestProbe.startsWith("#EXTM3U")) {
                            // The body, not the .json suffix or Content-Type, is authoritative.
                            // Remember the exact final URL so Media3 uses its HLS parser.
                            detectedHlsManifestUrls.add(connection.getURL().toString());
                            if (decodedJsonString) {
                                lastJsonIndexDiagnostic += "; decoded-body=JSON-string-wrapped-HLS";
                            }
                            run.candidate(connection.getURL().toString(), "HLS manifest body", false, true);
                            return;
                        }
                        String result = extractDirectMediaFromHtml(pageContent, pageUrl);
                        // A number of IPTV/player pages expose only a small index.html
                        // shell and keep the actual stream URLs in a same-origin index.json.
                        // Follow a few explicitly referenced JSON config files, bounded by
                        // size/time and without forwarding cookies to another host.
                        if (result == null) {
                            result = extractLinkedJsonMedia(pageContent, pageUrl);
                        }
                        if (result != null && (isDirectStreamUrl(result)
                                || isJsonMediaFieldCandidate(pageContent, pageUrl, result))) {
                            run.candidate(result, "Page/JSON Metadata", false, false);
                            return;
                        }
                    }
                } catch (Exception e) {
                    if (directJsonIndexInput) {
                        // Keep diagnostics useful without recording exception messages,
                        // which can contain signed URLs or other request details.
                        lastJsonIndexDiagnostic = (lastJsonIndexDiagnostic == null
                                ? "" : lastJsonIndexDiagnostic)
                                + "; request-error=" + e.getClass().getSimpleName();
                    }
                    Log.w(TAG, "Parallel page extraction failed", e);
                } finally {
                    if (connection != null) connection.disconnect();
                }
                run.failed();
            }, "PageMetadataExtractor");
            worker.setDaemon(true);
            worker.start();
        }

        // Social-platform parsing is independent of the generic HTML request.
        if (useSocial) {
            String socialCookie = null;
            if (isTikTokSourcePageUrl(pageUrl) && pendingPlaybackHeaders != null) {
                socialCookie = pendingPlaybackHeaders.get("cookie");
            }
            if (socialCookie == null || socialCookie.isEmpty()) {
                socialCookie = android.webkit.CookieManager.getInstance().getCookie(pageUrl);
            }
            FastMediaExtractor.extractDirectMedia(pageUrl, socialCookie, new FastMediaExtractor.ExtractorCallback() {
                @Override public void onSuccess(String mediaUrl, String audioUrl, String platform) {
                    run.candidate(mediaUrl, "Social " + platform, false, false);
                }
                @Override public void onError(String reason) { run.failed(); }
            });
        }
    }

    private final class ReceiverParallelExtractionRun {
        private final String pageUrl;
        private final int generation;
        private int pending;
        private String bestUrl;
        private String bestEngine;
        private int bestScore = -1;
        private boolean finishScheduled;
        private boolean finished;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable finishRunnable = this::finish;

        ReceiverParallelExtractionRun(String pageUrl, int generation, int pending) {
            this.pageUrl = pageUrl;
            this.generation = generation;
            this.pending = pending;
        }

        void candidate(String url, String engine, boolean cobaltResult, boolean contentTypeResult) {
            runOnUiThread(() -> {
                if (finished || generation != extractionGeneration || isFinishing()) return;
                // A directly shared .json URL can itself return an HLS playlist.
                // In that case the confirmed manifest URL is intentionally the same
                // as the incoming URL; do not reject it as a non-extracted page.
                if (!isHttpUrl(url) || isImageUrl(url)
                        || (pageUrl.equals(url) && !contentTypeResult)) {
                    failedOnMain();
                    return;
                }
                int score = receiverMediaQualityHintScore(url);
                if (cobaltResult) score = Math.max(score, 1080);
                if (bestUrl == null || score > bestScore) {
                    bestUrl = url;
                    bestEngine = engine;
                    bestScore = score;
                }
                if (!finishScheduled) {
                    finishScheduled = true;
                    handler.postDelayed(finishRunnable, 1100L);
                }
                if (pending <= 0) finish();
            });
        }

        void failed() { runOnUiThread(this::failedOnMain); }

        private void failedOnMain() {
            if (finished || generation != extractionGeneration || isFinishing()) return;
            if (pending > 0) pending--;
            if (pending == 0) finish();
        }

        private void finish() {
            if (finished || generation != extractionGeneration || isFinishing()) return;
            finished = true;
            handler.removeCallbacks(finishRunnable);
            extractionInProgress = false;
            extractionAttemptCount = Math.max(1, extractionAttemptCount);
            if (bestUrl != null) {
                extractionStatus = "resolved";
                persistExtractionState();
                runOnUiThread(() -> {
                    if (generation != extractionGeneration || isFinishing()) return;
                    if (receiverStatusText != null) {
                        receiverStatusText.setText("نجح " + bestEngine + "؛ جارٍ تشغيل أفضل رابط متاح");
                    }
                    if (isTikTokSourcePageUrl(pageUrl)) {
                        playContent(bestUrl, null, pendingPlaybackHeaders);
                    } else {
                        playContent(bestUrl, null);
                    }
                });
            } else {
                extractionStatus = "web_fallback";
                extractionAttemptCount = pending;
                persistExtractionState();
                showExtractionFailureFallback(pageUrl);
            }
        }
    }

    private int receiverMediaQualityHintScore(String mediaUrl) {
        String value = mediaUrl == null ? "" : mediaUrl.toLowerCase(Locale.ROOT);
        int[] heights = {2160, 1440, 1080, 720, 540, 480, 360, 240};
        for (int height : heights) {
            String number = String.valueOf(height);
            if (value.contains(number + "p") || value.contains("height=" + number)
                    || value.contains("quality=" + number) || value.contains("res=" + number)) {
                return height;
            }
        }
        if (value.contains("quality=hd") || value.contains("high")) return 700;
        if (value.contains("quality=sd") || value.contains("medium")) return 400;
        return 0;
    }

    private static final String VLC_PACKAGE = "org.videolan.vlc";

    private boolean isAmazonFireTvOrFireDevice() {
        String manufacturer = android.os.Build.MANUFACTURER == null ? "" : android.os.Build.MANUFACTURER;
        String brand = android.os.Build.BRAND == null ? "" : android.os.Build.BRAND;
        String model = android.os.Build.MODEL == null ? "" : android.os.Build.MODEL;
        String product = android.os.Build.PRODUCT == null ? "" : android.os.Build.PRODUCT;
        String device = android.os.Build.DEVICE == null ? "" : android.os.Build.DEVICE;
        String identity = (manufacturer + " " + brand + " " + model + " " + product + " " + device)
                .toLowerCase(Locale.ROOT);
        return identity.contains("amazon") || identity.contains("aft")
                || identity.contains("firetv") || identity.contains("fire tv");
    }

    private boolean isVlcInstalled() {
        try {
            getPackageManager().getPackageInfo(VLC_PACKAGE, 0);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void openVlcStoreListing() {
        boolean amazonDevice = isAmazonFireTvOrFireDevice();
        String storeUri = amazonDevice
                ? "amzn://apps/android?p=" + VLC_PACKAGE
                : "market://details?id=" + VLC_PACKAGE;
        String webUri = amazonDevice
                ? "https://www.amazon.com/gp/mas/dl/android?p=" + VLC_PACKAGE
                : "https://play.google.com/store/apps/details?id=" + VLC_PACKAGE;
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(storeUri)));
            playbackStatusMessage = amazonDevice
                    ? "VLC غير مثبت؛ تم فتح متجر Amazon Appstore لتنزيله."
                    : "VLC غير مثبت؛ تم فتح Google Play لتنزيله.";
            extractionStatus = "vlc_install_requested";
            persistExtractionState();
            return;
        } catch (Exception storeError) {
            Log.w(TAG, "Could not open the device app store for VLC; opening the official store page.");
        }
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(webUri)));
            playbackStatusMessage = "VLC غير مثبت؛ تم فتح صفحة التنزيل الرسمية.";
            extractionStatus = "vlc_install_requested";
            persistExtractionState();
        } catch (Exception webError) {
            playbackStatusMessage = "VLC غير مثبت، وتعذر فتح متجر التطبيقات أو صفحة التنزيل.";
            extractionStatus = "vlc_unavailable";
            persistExtractionState();
            Toast.makeText(this, playbackStatusMessage, Toast.LENGTH_LONG).show();
        }
    }

    /** Automatically hands failed media to the separately installed VLC app. */
    private void launchExternalVlcFallback(String mediaUrl) {
        if (externalVlcFallbackLaunched || isFinishing() || isDestroyed()) return;
        externalVlcFallbackLaunched = true;
        String targetUrl = mediaUrl;
        if (!isHttpUrl(targetUrl)) targetUrl = originalIncomingMediaUrl;
        if (!isHttpUrl(targetUrl)) targetUrl = currentPlaybackFallbackUrl;

        // VLC does not know Receiver's per-install Cast certificate pin. For
        // local Cast media, relay through a loopback-only HTTP endpoint whose
        // upstream HTTPS connection is still verified with that exact pin.
        try {
            Uri targetUri = Uri.parse(targetUrl);
            if ("https".equalsIgnoreCase(targetUri.getScheme()) && targetUri.getPort() == 8088
                    && isPhoneLocalMediaUrl(targetUrl)) {
                String mediaHost = targetUri.getHost();
                targetUrl = PinnedVlcMediaProxy.start(targetUrl,
                        createPinnedCastMediaClient(mediaHost));
            }
        } catch (Exception relayError) {
            Log.e(TAG, "Could not create pinned local VLC relay", relayError);
            playbackStatusMessage = "تعذر تجهيز رابط VLC المحلي الآمن؛ سيظل التشغيل داخل الريسيفر.";
            persistExtractionState();
            return;
        }

        if (!isVlcInstalled()) {
            Log.i(TAG, "VLC app is not installed; routing to the device's app store.");
            openVlcStoreListing();
            return;
        }
        if (isHttpUrl(targetUrl)) {
            try {
                android.content.Intent intent = new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, Uri.parse(targetUrl));
                intent.setClassName(VLC_PACKAGE, VLC_PACKAGE + ".StartActivity");
                intent.putExtra("title", "AboEzzat Receiver");
                startActivity(intent);
                extractionStatus = "external_vlc_fallback";
                playbackStatusMessage = "تعذر تشغيل الفيديو داخل الريسيفر؛ تم تحويله تلقائيًا إلى تطبيق VLC.";
                persistExtractionState();
                Log.i(TAG, "Automatically handed failed media to the installed VLC app.");
                return;
            } catch (Exception explicitError) {
                Log.w(TAG, "VLC explicit playback activity failed; trying package-scoped VIEW.", explicitError);
            }
            try {
                android.content.Intent intent = new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, Uri.parse(targetUrl));
                intent.setPackage(VLC_PACKAGE);
                intent.putExtra("title", "AboEzzat Receiver");
                startActivity(intent);
                extractionStatus = "external_vlc_fallback";
                playbackStatusMessage = "تعذر تشغيل الفيديو داخل الريسيفر؛ تم تحويله تلقائيًا إلى تطبيق VLC.";
                persistExtractionState();
                return;
            } catch (Exception packageError) {
                Log.w(TAG, "Installed VLC could not accept the media URL; opening its store listing.");
            }
        }
        openVlcStoreListing();
    }

    private void showExtractionFailureFallback(String pageUrl) {
        String extractionFailure = playbackStatusMessage == null
                ? "تعذر استخراج رابط مباشر" : playbackStatusMessage;

        // Generic IPTV/player pages (including Drama Live share links) often
        // expose the actual HLS/DASH URL only after their JavaScript player starts.
        // Do not hand the HTML page to Media3 or immediately abandon it to VLC:
        // load it in the embedded browser and capture its real media requests.
        if (pageUrl != null && isHttpUrl(pageUrl)) {
            sharedBrowserCaptureMode = true;
            fallbackStreamCaptured = false;
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            pendingBrowserUrl = pageUrl;
            playbackStatusMessage = "تعذر استخراج رابط مباشر؛ جاري فتح مشغل المصدر داخل الريسيفر والتقاط رابط الفيديو تلقائيًا.";
            extractionStatus = "webview_media_capture_fallback";
            persistExtractionState();
            recordReceiverFailure("استخراج الرابط - تحويل لمتصفح الالتقاط",
                    pageUrl, "", extractionFailure);
            openTvBrowser();
            Toast.makeText(this,
                    "جاري فتح صفحة المصدر والتقاط رابط الفيديو لتشغيله داخليًا…",
                    Toast.LENGTH_LONG).show();
            return;
        }

        playbackStatusMessage = "تعذر استخراج رابط مباشر من المصدر.";
        persistExtractionState();
        recordReceiverFailure("استخراج الرابط", pageUrl, "", extractionFailure);
        if (isHttpUrl(pageUrl)) {
            launchExternalVlcFallback(pageUrl);
        }
    }

    /**
     * Inject TV-friendly focus navigation into the active website.
     * A thick cyan outline follows the currently selected link, button, input,
     * video or other interactive element. Directional keys move spatially between
     * visible controls; OK activates the focused control.
     */
    private String getTvRemoteNavigationScript() {
        return "(function(){"
                + "try{"
                + "var isYouTube=/(^|\\.)youtube\\.com$|youtu\\.be$/i.test(location.hostname);"
                + "var isWatchPage=location.pathname==='/watch';"
                + "var styleId='abo-ezzat-tv-focus-style';"
                + "var style=document.getElementById(styleId);"
                + "if(!style){style=document.createElement('style');style.id=styleId;"
                + "style.textContent=':focus,.abo-ezzat-remote-focus{outline:6px solid #FFD400!important;"
                + "outline-offset:4px!important;box-shadow:0 0 0 3px #111!important;}';"
                + "document.documentElement.appendChild(style);}"
                + "var selector='a[href],button,input:not([type=hidden]),select,textarea,video,[role=button],[tabindex],summary,iframe,#movie_player';"
                + "function visible(el){if(!el||!el.getBoundingClientRect)return false;"
                + "var r=el.getBoundingClientRect(),s=getComputedStyle(el);"
                + "return r.width>3&&r.height>3&&el.getAttribute('tabindex')!=='-1'&&s.display!=='none'&&s.visibility!=='hidden'"
                + "&&Number(s.opacity||1)>0&&r.bottom>0&&r.right>0&&r.top<innerHeight&&r.left<innerWidth;}"
                + "function anchorOf(el){try{return el&&el.closest?el.closest('a[href]'):null;}catch(e){return null;}}"
                + "function playerSurface(el){var p=document.querySelector('#movie_player');return !!(p&&el&&(el===p||p.contains(el)));}"
                + "function playerControls(){var p=document.querySelector('#movie_player');if(!p)return[];"
                + "var q=['.ytp-play-button','.ytp-mute-button','.ytp-subtitles-button','.ytp-settings-button','.ytp-size-button','.ytp-fullscreen-button'];"
                + "var out=[];q.forEach(function(sel){var e=p.querySelector(sel);if(e&&visible(e))out.push(e);});return out;}"
                + "function isChannelLink(el){var a=anchorOf(el)||el;if(!a||!a.getAttribute)return false;"
                + "var h=a.getAttribute('href')||'';return /^\\/(?:@|channel\\/|c\\/|user\\/)/i.test(h)||/youtube\\.com\\/(?:@|channel\\/|c\\/|user\\/)/i.test(h);}"
                + "function isVideoLink(el){var a=anchorOf(el)||el;if(!a||!a.getAttribute)return false;"
                + "var h=a.getAttribute('href')||'';return /(?:^|\\/)watch(?:\\?|$)/i.test(h)||h.indexOf('/watch?')>=0;}"
                + "function rawItems(){return Array.prototype.slice.call(document.querySelectorAll(selector)).filter(visible);}"
                + "function videoThumbs(){if(!isYouTube||isWatchPage)return[];"
                + "var q='a#thumbnail[href*=\\\"watch\\\"],ytd-thumbnail a[href*=\\\"watch\\\"],a.yt-lockup-view-model__content-image[href*=\\\"watch\\\"],a[href*=\\\"/watch?\\\"]';"
                + "var a=Array.prototype.slice.call(document.querySelectorAll(q)).filter(function(e){return visible(e)&&isVideoLink(e);});"
                + "a.sort(function(x,y){var rx=x.getBoundingClientRect(),ry=y.getBoundingClientRect();return (ry.width*ry.height)-(rx.width*rx.height);});return a;}"
                + "function normalizeTarget(el){if(!el)return el;if(isYouTube&&isWatchPage&&playerSurface(el)){"
                + "if(el.closest&&el.closest('.ytp-chrome-controls'))return el;"
                + "var p=document.querySelector('#movie_player');if(p){p.setAttribute('tabindex','0');return p;}}var a=anchorOf(el)||el;if(isYouTube&&!isWatchPage&&isVideoLink(a)){"
                + "var thumb=a.matches&&a.matches('a#thumbnail,a.yt-lockup-view-model__content-image')?a:"
                + "(a.querySelector&&a.querySelector('ytd-thumbnail')?a:(a.closest&&a.closest('ytd-rich-item-renderer,ytd-video-renderer,yt-lockup-view-model')?a:null));"
                + "if(thumb)return thumb;}return a;}"
                + "function items(){var raw=rawItems(),list=[],seen=[];raw.forEach(function(el){var t=normalizeTarget(el);"
                + "if(!t||seen.indexOf(t)>=0)return;seen.push(t);"
                + "if(isYouTube&&!isWatchPage&&(isChannelLink(t)||t.closest&&t.closest('ytd-menu-renderer,#menu,ytd-video-meta-block')))return;"
                + "if(isYouTube&&isWatchPage&&playerSurface(t)){if(list.indexOf(t)<0)list.unshift(t);return;}"
                + "if(isYouTube&&isWatchPage&&playerSurface(t))return;list.push(t);});"
                + "if(isYouTube&&isWatchPage){var ps=document.querySelector('#movie_player');if(ps){ps.setAttribute('tabindex','0');if(visible(ps)&&list.indexOf(ps)<0)list.unshift(ps);}}"
                + "if(isYouTube&&!isWatchPage){var thumbs=videoThumbs();thumbs.forEach(function(v){if(list.indexOf(v)<0)list.unshift(v);});"
                + "if(thumbs.length)list=list.filter(function(el){return !isVideoLink(el)||thumbs.indexOf(el)>=0;});}"
                + "return list;}"
                + "function firstTarget(){var thumbs=videoThumbs();if(thumbs.length)return thumbs[0];var list=items();"
                + "if(isYouTube&&!isWatchPage){for(var i=0;i<list.length;i++)if(isVideoLink(list[i]))return list[i];}"
                + "return list.length?list[0]:null;}"
                + "var active=null;"
                + "var focusRing=document.getElementById('abo-ezzat-tv-focus-ring');"
                + "if(!focusRing){focusRing=document.createElement('div');focusRing.id='abo-ezzat-tv-focus-ring';"
                + "focusRing.setAttribute('aria-hidden','true');"
                + "focusRing.style.cssText='position:fixed;display:none;pointer-events:none;z-index:2147483647;"
                + "box-sizing:border-box;border:5px solid #FFD400;border-radius:8px;"
                + "box-shadow:0 0 0 3px rgba(0,0,0,.95),0 0 18px rgba(38,215,232,.85);"
                + "background:transparent;transition:top .06s linear,left .06s linear,width .06s linear,height .06s linear';"
                + "document.documentElement.appendChild(focusRing);}"
                + "function drawFocus(el){if(!focusRing)return;if(!el||!document.contains(el)){focusRing.style.display='none';return;}"
                + "var r;try{r=el.getBoundingClientRect();}catch(e){focusRing.style.display='none';return;}"
                + "if(!r||r.width<2||r.height<2){focusRing.style.display='none';return;}"
                + "focusRing.style.display='block';focusRing.style.left=Math.max(0,r.left-4)+'px';"
                + "focusRing.style.top=Math.max(0,r.top-4)+'px';"
                + "focusRing.style.width=Math.max(8,r.width+8)+'px';"
                + "focusRing.style.height=Math.max(8,r.height+8)+'px';}"
                + "window.addEventListener('scroll',function(){drawFocus(active);},true);"
                + "window.addEventListener('resize',function(){drawFocus(active);},true);"
                + "function focus(el){if(!el)return false;el=normalizeTarget(el);"
                + "if(isYouTube&&!isWatchPage&&isChannelLink(el)){var preferred=firstTarget();if(preferred&&preferred!==el)el=preferred;}"
                + "if(active&&active!==el)active.classList.remove('abo-ezzat-remote-focus');"
                + "active=el;active.classList.add('abo-ezzat-remote-focus');"
                + "try{active.focus({preventScroll:true});}catch(e){try{active.focus();}catch(x){}}"
                + "try{active.scrollIntoView({block:'nearest',inline:'nearest',behavior:'smooth'});}catch(e){}"
                + "drawFocus(active);setTimeout(function(){drawFocus(active);},100);"
                + "return true;}"
                + "function move(dir){"
                + "if(isYouTube&&isWatchPage&&active&&playerSurface(active)){"
                + "if(dir==='left'||dir==='right'){window.__aboRemotePlayerCommand(dir==='left'?'rewind':'forward');return;}"
                + "var controls=playerControls();if(controls.length){var at=controls.indexOf(active),next=dir==='down'?Math.min(controls.length-1,at+1):Math.max(0,at-1);focus(controls[next<0?0:next]);return;}"
                + "var surface=document.querySelector('#movie_player');if(surface)focus(surface);return;}"
                + "var list=items();if(!list.length)return;"
                + "if(!active||!document.contains(active)||!visible(active)){focus(firstTarget());return;}"
                + "var a=active.getBoundingClientRect(),ax=a.left+a.width/2,ay=a.top+a.height/2;"
                + "var best=null,bestScore=1e20;"
                + "list.forEach(function(el){if(el===active)return;var r=el.getBoundingClientRect(),x=r.left+r.width/2,y=r.top+r.height/2;"
                + "var dx=x-ax,dy=y-ay,primary=0,cross=0;"
                + "if(dir==='right'){if(dx<=5)return;primary=dx;cross=Math.abs(dy);}"
                + "else if(dir==='left'){if(dx>=-5)return;primary=-dx;cross=Math.abs(dy);}"
                + "else if(dir==='down'){if(dy<=5)return;primary=dy;cross=Math.abs(dx);}"
                + "else{if(dy>=-5)return;primary=-dy;cross=Math.abs(dx);}"
                + "var score=primary+cross*1.65;if(score<bestScore){bestScore=score;best=el;}});"
                + "if(best){focus(best);}else{var amount=Math.max(180,Math.floor(innerHeight*.65));"
                + "window.scrollBy(0,(dir==='down'?amount:dir==='up'?-amount:0));"
                + "if(dir==='left')window.scrollBy(-Math.max(180,Math.floor(innerWidth*.55)),0);"
                + "if(dir==='right')window.scrollBy(Math.max(180,Math.floor(innerWidth*.55)),0);"
                + "setTimeout(function(){var next=items();if(next.length)focus(firstTarget());},180);}}"
                + "window.__aboRemoteMove=move;"
                + "window.__aboRemoteActivate=function(){if(!active||!document.contains(active)){focus(firstTarget());return;}"
                + "if(isYouTube&&isWatchPage&&playerSurface(active)){if(active.closest&&active.closest('.ytp-chrome-controls')){try{active.click();}catch(e){}}else window.__aboRemotePlayerCommand('toggle');return;}"
                + "if(active.tagName==='VIDEO'){try{if(active.paused)active.play();else active.pause();}catch(e){}}"
                + "else{try{active.click();}catch(e){}}};"
                + "window.__aboRemoteTogglePlayback=function(){var p=document.querySelector('#movie_player'),b=p&&p.querySelector('.ytp-play-button');"
                + "if(b){b.click();return;}var v=active&&active.tagName==='VIDEO'?active:document.querySelector('video');"
                + "if(v){try{if(v.paused)v.play();else v.pause();}catch(e){}}};"
                + "window.__aboRemotePlayerCommand=function(cmd){var p=document.querySelector('#movie_player'),v=p&&p.querySelector('video')||document.querySelector('video');"
                + "if(cmd==='toggle'){window.__aboRemoteTogglePlayback();return;}"
                + "if(cmd==='forward'||cmd==='rewind'){if(v){try{v.currentTime=Math.max(0,v.currentTime+(cmd==='forward'?10:-10));}catch(e){}}return;}"
                + "if(cmd==='fullscreen'){var f=p&&p.querySelector('.ytp-fullscreen-button');if(f)f.click();return;}"
                + "if(cmd==='settings'){var q=p&&p.querySelector('.ytp-settings-button');if(q)q.click();return;}"
                + "if(cmd==='mute'){var m=p&&p.querySelector('.ytp-mute-button');if(m)m.click();return;}"
                + "if(cmd==='captions'){var c=p&&p.querySelector('.ytp-subtitles-button');if(c)c.click();return;}};"
                + "document.addEventListener('focusin',function(e){if(e.target&&e.target.matches&&e.target.matches(selector)){"
                + "if(isYouTube&&!isWatchPage&&isChannelLink(e.target)){var v=firstTarget();if(v){e.stopPropagation();focus(v);return;}}"
                + "focus(e.target);}},true);"
                + "var observer=new MutationObserver(function(){if(!active||!document.contains(active)){focus(firstTarget());}else drawFocus(active);});"
                // Large TV sites (especially YouTube) mutate classes/styles continuously.
                // Watching every attribute caused repeated full focus scans and UI jank.
                + "observer.observe(document.documentElement,{childList:true,subtree:true});"
                + "if(!window.__aboRemoteInstalled){window.__aboRemoteInstalled=true;"
                + "document.addEventListener('keydown',function(e){var k=e.key;"
                + "if(k==='ArrowUp'||k==='ArrowDown'||k==='ArrowLeft'||k==='ArrowRight'){e.preventDefault();move(k.substring(5).toLowerCase());}"
                + "else if(k==='Enter'){e.preventDefault();window.__aboRemoteActivate();}},true);}"
                + "var current=document.activeElement;"
                + "if(!current||current===document.body||current===document.documentElement||"
                + "(isYouTube&&!isWatchPage&&isChannelLink(current))){focus(firstTarget());}"
                + "}catch(e){}})();";
    }

    // Native virtual pointer for TV remotes. D-pad moves the pointer and OK
    // dispatches a real Android touch sequence into the WebView at that position.
    // The pointer is a non-clickable overlay, so it never steals page touch events.
    private void ensureTvVirtualCursor() {
        if (browserOverlay == null || tvVirtualCursor != null) return;
        TextView cursor = new TextView(this);
        cursor.setText("⊙");
        cursor.setTextColor(Color.rgb(244, 198, 91));
        cursor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 42);
        cursor.setGravity(Gravity.CENTER);
        cursor.setShadowLayer(dp(5), 0f, 0f, Color.BLACK);
        cursor.setIncludeFontPadding(false);
        cursor.setClickable(false);
        cursor.setFocusable(false);
        cursor.setElevation(dp(24));
        tvVirtualCursor = cursor;
        int size = dp(48);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size,
                Gravity.TOP | Gravity.LEFT);
        browserOverlay.addView(cursor, params);
        cursor.setVisibility(View.VISIBLE);
        if (browserOverlay.getWidth() > 0 && browserOverlay.getHeight() > 0) {
            tvCursorX = Math.max(0, (browserOverlay.getWidth() - size) / 2f);
            tvCursorY = Math.max(0, (browserOverlay.getHeight() - size) / 2f);
            tvCursorInitialized = true;
            updateTvVirtualCursor();
        } else {
            browserOverlay.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View view, int left, int top, int right,
                        int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (right <= left || bottom <= top || tvVirtualCursor == null) return;
                    tvCursorX = Math.max(0, (right - left - size) / 2f);
                    tvCursorY = Math.max(0, (bottom - top - size) / 2f);
                    tvCursorInitialized = true;
                    updateTvVirtualCursor();
                    browserOverlay.removeOnLayoutChangeListener(this);
                }
            });
        }
    }

    private void updateTvVirtualCursor() {
        if (tvVirtualCursor == null || browserOverlay == null) return;
        float maxX = Math.max(0, browserOverlay.getWidth() - tvVirtualCursor.getWidth());
        float maxY = Math.max(0, browserOverlay.getHeight() - tvVirtualCursor.getHeight());
        tvCursorX = Math.max(0, Math.min(maxX, tvCursorX));
        tvCursorY = Math.max(0, Math.min(maxY, tvCursorY));
        tvVirtualCursor.setX(tvCursorX);
        tvVirtualCursor.setY(tvCursorY);
        tvVirtualCursor.bringToFront();
    }

    private void moveTvVirtualCursor(int keyCode) {
        if (browserOverlay == null || tvVirtualCursor == null) return;
        if (!tvCursorInitialized) {
            tvCursorX = Math.max(0, (browserOverlay.getWidth() - tvVirtualCursor.getWidth()) / 2f);
            tvCursorY = Math.max(0, (browserOverlay.getHeight() - tvVirtualCursor.getHeight()) / 2f);
            tvCursorInitialized = true;
        }
        float step = dp(34);
        revealBrowserToolbar();
        if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) tvCursorX -= step;
        else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) tvCursorX += step;
        else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) tvCursorY -= step;
        else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) tvCursorY += step;
        updateTvVirtualCursor();
    }

    private void clickTvVirtualCursor() {
        if (browserOverlay == null || tvVirtualCursor == null) return;
        float x = tvCursorX + tvVirtualCursor.getWidth() / 2f;
        float y = tvCursorY + tvVirtualCursor.getHeight() / 2f;
        x = Math.max(1f, Math.min(browserOverlay.getWidth() - 1f, x));
        y = Math.max(1f, Math.min(browserOverlay.getHeight() - 1f, y));
        long downTime = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent down = android.view.MotionEvent.obtain(
                downTime, downTime, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        android.view.MotionEvent up = android.view.MotionEvent.obtain(
                downTime, android.os.SystemClock.uptimeMillis(),
                android.view.MotionEvent.ACTION_UP, x, y, 0);
        try {
            browserOverlay.dispatchTouchEvent(down);
            browserOverlay.dispatchTouchEvent(up);
        } finally {
            down.recycle();
            up.recycle();
        }
    }

    private boolean isTvBrowserPageVisible() {
        return tvBrowserMode && browserOverlay != null
                && browserOverlay.getVisibility() == View.VISIBLE
                && fallbackWebView != null
                && fallbackWebView.getVisibility() == View.VISIBLE
                && (browserHomePanel == null || browserHomePanel.getVisibility() != View.VISIBLE);
    }

    // Last-resort browser playback: show the page without browser chrome and honor
    // HTML5 video fullscreen requests. Existing ExoPlayer remains the first choice.
    private void openTvBrowser() {
        tvBrowserMode = true;
        String requestedUrl = isHttpUrl(pendingBrowserUrl) ? pendingBrowserUrl : "";
        pendingBrowserUrl = "";

        // Restore the last browser session whenever the browser is opened.
        // An incoming shared URL replaces the selected tab, rather than silently
        // discarding the user's saved tabs or opening an unrelated temporary page.
        restoreBrowserTabs();
        if (browserTabUrls.isEmpty()) {
            browserTabUrls.add(getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                    .getString("homepage", "https://www.google.com"));
            browserTabIndex = 0;
        }
        browserTabIndex = Math.max(0, Math.min(browserTabIndex, browserTabUrls.size() - 1));
        if (isHttpUrl(requestedUrl)) {
            browserTabUrls.set(browserTabIndex, requestedUrl);
            persistBrowserTabs();
        }
        String initialUrl = browserTabUrls.get(browserTabIndex);

        if (browserOverlay == null) createTvBrowserChrome();
        showWebFallback(isHttpUrl(initialUrl) ? initialUrl : "https://www.google.com");
        if (fallbackWebView != null) {
            ViewGroup parent = (ViewGroup) fallbackWebView.getParent();
            if (parent != null) parent.removeView(fallbackWebView);
            FrameLayout body = browserOverlay.findViewWithTag("tv_browser_body");
            if (body != null) {
                browserBody = body;
                body.addView(fallbackWebView, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                // Use one navigation model on TV: native D-pad events drive the
                // page's focus navigator. WebView retains native mouse/touch input.
            }
            browserOverlay.setVisibility(View.VISIBLE);
            browserOverlay.bringToFront();
            keepPersistentBrandBadgeOnTop();
            browserAddress.setText(initialUrl);
            refreshBrowserTabStrip();
            browserHomePanel.setVisibility(View.GONE);
            fallbackWebView.setVisibility(View.VISIBLE);
            browserAddress.setSelection(browserAddress.getText().length());
            if (isTelevisionDevice()) browserAddress.requestFocus();
            else {
                browserAddress.clearFocus();
                fallbackWebView.requestFocus(View.FOCUS_DOWN);
            }
        }
    }

    private void applyCastPhoneNavigationStyle(TextView button, String icon,
            String description, float textSize) {
        button.setText(icon);
        button.setTextColor("⋮".equals(icon) ? Color.rgb(255, 213, 74) : Color.WHITE);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize);
        button.setGravity(Gravity.CENTER);
        button.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        button.setIncludeFontPadding(false);
        button.setContentDescription(description);

        android.graphics.drawable.GradientDrawable normal =
                new android.graphics.drawable.GradientDrawable();
        normal.setColor(Color.rgb(27, 28, 35));
        normal.setCornerRadius(dp(13));
        normal.setStroke(dp(1), Color.rgb(38, 40, 51));
        button.setBackground(normal);
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setClickable(true);
        button.setOnFocusChangeListener((view, focused) -> {
            android.graphics.drawable.GradientDrawable state =
                    new android.graphics.drawable.GradientDrawable();
            state.setColor(focused ? Color.rgb(38, 40, 51) : Color.rgb(27, 28, 35));
            state.setCornerRadius(dp(13));
            state.setStroke(dp(1), focused ? Color.rgb(0, 176, 255) : Color.rgb(38, 40, 51));
            button.setBackground(state);
            button.setTextColor(focused ? Color.rgb(255, 215, 0)
                    : ("⋮".equals(icon) ? Color.rgb(255, 215, 0) : Color.WHITE));
            button.setElevation(focused ? dp(3) : 0);
        });
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, dp(40), 1f);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        button.setLayoutParams(params);
    }

    private void createTvBrowserChrome() {
        browserOverlay = new FrameLayout(this);
        browserOverlay.setBackgroundColor(Color.rgb(8, 12, 39));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.rgb(3, 12, 32));
        page.setPadding(dp(14), dp(10), dp(14), dp(10));
        browserOverlay.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout toolbar = new LinearLayout(this);
        browserToolbar = toolbar;
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        // Reserve the top-left corner for the always-visible circular brand portrait.
        toolbar.setPadding(dp(64), dp(5), 0, dp(5));
        TextView back = makeBrowserButton("‹", "رجوع");
        TextView forward = makeBrowserButton("›", "تقدم");
        TextView refresh = makeBrowserButton("⟳", "تحديث");
        browserBackButton = back;
        browserForwardButton = forward;
        browserReloadButton = refresh;
        browserStopButton = makeBrowserButton("■", "إيقاف التحميل");
        browserSecurityIndicator = makeText("🌐", 14, Color.rgb(169, 184, 213), true);
        browserSecurityIndicator.setGravity(Gravity.CENTER);
        browserSecurityIndicator.setContentDescription("حالة أمان الاتصال");
        TextView home = makeBrowserButton("⌂", "الرئيسية");
        TextView tabs = makeBrowserButton("▢", "علامات التبويب");
        browserMediaButton = makeBrowserButton("🎯 التقاط", "التقاط الوسائط المتاحة");
        browserMediaButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, isTelevisionDevice() ? 12 : 17);
        browserMediaButton.setTextColor(Color.WHITE);
        browserMediaButton.setGravity(Gravity.CENTER);
        browserMediaButton.setIncludeFontPadding(false);
        browserMediaButton.setFocusable(true);
        browserMediaButton.setFocusableInTouchMode(true);
        browserMediaButton.setClickable(true);
        browserMediaButton.setMinWidth(0);
        browserMediaButton.setMinimumWidth(0);
        browserMediaButton.setMinimumHeight(dp(44));
        browserMediaButton.setPadding(dp(4), 0, dp(4), 0);
        browserMediaButton.setOnFocusChangeListener((view, focused) ->
                applyBrowserCaptureButtonBackground(focused));
        browserMediaButton.setOnClickListener(v -> showBrowserCapturePanel());
        TextView menu = makeBrowserButton("⋮", "قائمة المتصفح");
        browserMenuButton = menu;
        tabs.setOnClickListener(v -> showBrowserTabs());
        tabs.setContentDescription("عرض علامات التبويب المفتوحة وإضافة تبويب جديد");
        tabs.setOnLongClickListener(v -> { createBrowserTabFromStrip(); return true; });
        menu.setOnClickListener(v -> showBrowserMenu());
        menu.setOnLongClickListener(v -> {
            showBrowserDownloads();
            return true;
        });
        browserMediaButton.setOnLongClickListener(v -> {
            startBrowserCaptureFromCurrentPage();
            return true;
        });

        browserAddress = new EditText(this);
        browserAddress.setSingleLine(true);
        browserAddress.setTextSize(TypedValue.COMPLEX_UNIT_SP, isTelevisionDevice() ? 17 : 13);
        browserAddress.setTextColor(Color.WHITE);
        browserAddress.setHintTextColor(Color.rgb(169, 184, 213));
        browserAddress.setHint(isTelevisionDevice() ? "ابحث أو اكتب عنوان الموقع" : "اكتب الرابط أو ابحث...");
        browserAddress.setContentDescription("اكتب عنوان الموقع أو عبارة البحث ثم اضغط انتقال");
        browserAddress.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        browserAddress.setTextDirection(View.TEXT_DIRECTION_LTR);
        browserAddress.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            browserAddress.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        browserAddress.setPadding(dp(isTelevisionDevice() ? 14 : 11), dp(8),
                dp(isTelevisionDevice() ? 14 : 11), dp(8));
        browserAddress.setBackground(roundedBackground(Color.rgb(13, 23, 51),
                Color.rgb(90, 139, 255), isTelevisionDevice() ? 16 : 10));
        browserAddress.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        browserAddress.setSelectAllOnFocus(true);
        browserAddress.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        browserAddress.setLongClickable(true);
        browserAddress.setOnFocusChangeListener((v, focused) -> {
            updateBrowserAddressChrome();
            if (focused && !isTelevisionDevice()) browserAddress.setSelectAllOnFocus(true);
            if (focused) browserAddress.setError(null);
        });
        browserAddress.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (browserAddress != null && browserAddress.getError() != null) browserAddress.setError(null);
                updateBrowserAddressChrome();
            }
            @Override public void afterTextChanged(android.text.Editable text) { }
        });
        browserAddress.setOnEditorActionListener((v, actionId, event) -> {
            boolean enterPressed = event != null
                    && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO || enterPressed) {
                navigateBrowserAddress();
                return true;
            }
            return false;
        });
        TextView mic = makeBrowserButton("🎙", "البحث بالصوت");
        TextView clear = makeBrowserButton("×", "مسح البحث");
        browserClearAddressButton = clear;
        clear.setVisibility(View.GONE);
        browserSecurityIndicator.setOnClickListener(v -> showBrowserSecurityInfo());
        browserSecurityIndicator.setFocusable(true);
        browserStopButton.setOnClickListener(v -> {
            if (fallbackWebView != null) fallbackWebView.stopLoading();
            browserTabProgress = 100;
            if (browserProgress != null) {
                browserProgress.setProgress(100);
                browserProgress.setContentDescription("تم إيقاف تحميل الصفحة");
                browserProgress.setVisibility(View.GONE);
            }
            updateBrowserNavigationControls();
            refreshBrowserTabStrip();
        });
        TextView go = makeBrowserButton("OK", "بحث أو فتح");
        back.setOnClickListener(v -> {
            if (fallbackWebView != null && fallbackWebView.canGoBack()) fallbackWebView.goBack();
            else Toast.makeText(this, "مفيش صفحة سابقة", Toast.LENGTH_SHORT).show();
        });
        forward.setOnClickListener(v -> {
            if (fallbackWebView != null && fallbackWebView.canGoForward()) fallbackWebView.goForward();
            else Toast.makeText(this, "مفيش صفحة تالية", Toast.LENGTH_SHORT).show();
        });
        refresh.setOnClickListener(v -> {
            if (fallbackWebView != null) fallbackWebView.reload();
            else showBrowserStartPage();
        });
        refresh.setOnLongClickListener(v -> { reloadBrowserWithoutCache(); return true; });
        back.setOnLongClickListener(v -> { showBrowserHistory(); return true; });
        forward.setOnLongClickListener(v -> { showBrowserHistory(); return true; });
        home.setOnClickListener(v -> showBrowserStartPage());
        home.setContentDescription("العودة إلى الصفحة الرئيسية للمتصفح");
        mic.setOnClickListener(v -> startBrowserVoiceSearch());
        clear.setOnClickListener(v -> {
            browserAddress.setText("");
            browserAddress.requestFocus();
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .showSoftInput(browserAddress, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        go.setOnClickListener(v -> navigateBrowserAddress());

        LinearLayout phoneBottomBar = null;
        if (isTelevisionDevice()) {
            toolbar.addView(back, new LinearLayout.LayoutParams(dp(46), dp(46)));
            toolbar.addView(forward, new LinearLayout.LayoutParams(dp(48), dp(46)));
            toolbar.addView(refresh, new LinearLayout.LayoutParams(dp(48), dp(46)));
            toolbar.addView(home, new LinearLayout.LayoutParams(dp(48), dp(46)));
            toolbar.addView(tabs, new LinearLayout.LayoutParams(dp(48), dp(46)));
            toolbar.addView(browserMediaButton, new LinearLayout.LayoutParams(dp(92), dp(46)));
            toolbar.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(46)));
            LinearLayout.LayoutParams addressParams = new LinearLayout.LayoutParams(0, dp(46), 1f);
            addressParams.setMargins(dp(8), 0, dp(8), 0);
            toolbar.addView(browserAddress, addressParams);
            toolbar.addView(mic, new LinearLayout.LayoutParams(dp(48), dp(46)));
            toolbar.addView(clear, new LinearLayout.LayoutParams(dp(40), dp(46)));
            toolbar.addView(go, new LinearLayout.LayoutParams(dp(54), dp(46)));
            TextView compactBrandIcon = makeText("📺", 19, Color.rgb(120, 166, 255), true);
            compactBrandIcon.setGravity(Gravity.CENTER);
            toolbar.addView(compactBrandIcon, new LinearLayout.LayoutParams(dp(32), dp(46)));
            TextView compactBrand = makeText("ABO EZZAT RECEIVER", 11,
                    Color.rgb(120, 166, 255), true);
            compactBrand.setSingleLine(true);
            compactBrand.setLetterSpacing(0.015f);
            toolbar.addView(compactBrand, new LinearLayout.LayoutParams(dp(132), dp(46)));
            page.addView(toolbar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
            browserToolbarOriginalParent = page;
        } else {
            // Phone mode mirrors Cast's browser chrome: top row = menu, address, capture;
            // bottom row = refresh, back, home, forward, tabs. TV keeps its own order above.
            // Match Cast's native phone browser chrome: navy top/bottom bars,
            // gold menu affordance, red capture key, and compact focused controls.
            page.setPadding(0, 0, 0, 0);
            page.setBackgroundColor(Color.rgb(8, 12, 39));
            page.setClipToPadding(false);
            page.setClipChildren(false);
            toolbar.setPadding(dp(8), dp(8), dp(8), dp(8));
            toolbar.setElevation(dp(2));
            toolbar.setGravity(Gravity.CENTER_VERTICAL);
            toolbar.setBackgroundColor(Color.rgb(13, 23, 51));
            toolbar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            menu.setText("⋮");
            menu.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
            menu.setTextColor(Color.rgb(255, 213, 74));
            menu.setGravity(Gravity.CENTER);
            menu.setContentDescription("المزيد من أدوات المتصفح");
            menu.setBackgroundColor(Color.TRANSPARENT);
            menu.setMinWidth(0);
            menu.setMinimumWidth(0);
            menu.setPadding(0, 0, 0, 0);
            browserAddress.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            browserAddress.setSingleLine(true);
            browserAddress.setHint("اكتب الرابط أو ابحث...");
            browserAddress.setPadding(dp(15), dp(10), dp(15), dp(10));
            browserAddress.setBackground(roundedBackground(Color.rgb(24, 36, 66),
                    Color.rgb(24, 36, 66), 6));
            browserMediaButton.setText("🎯");
            browserMediaButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            browserMediaButton.setTextColor(Color.WHITE);
            browserMediaButton.setGravity(Gravity.CENTER);
            browserMediaButton.setBackground(roundedBackground(Color.rgb(211, 47, 47),
                    Color.rgb(211, 47, 47), 6));
            browserMediaButton.setContentDescription("التقاط الوسائط من الصفحة الحالية");
            toolbar.addView(menu, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout.LayoutParams phoneAddressParams = new LinearLayout.LayoutParams(0, dp(44), 1f);
            phoneAddressParams.setMargins(dp(5), 0, dp(5), 0);
            toolbar.addView(browserAddress, phoneAddressParams);
            toolbar.addView(browserMediaButton, new LinearLayout.LayoutParams(dp(46), dp(44)));
            page.addView(toolbar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(60)));
            browserToolbarOriginalParent = page;

            // Cast's five-button navigation row, in the exact refresh/back/home/forward/tabs order.
            phoneBottomBar = new LinearLayout(this);
            phoneBottomBar.setOrientation(LinearLayout.HORIZONTAL);
            phoneBottomBar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            phoneBottomBar.setGravity(Gravity.CENTER);
            phoneBottomBar.setPadding(dp(5), dp(5), dp(5), dp(5));
            phoneBottomBar.setBackgroundColor(Color.rgb(13, 23, 51));
            phoneBottomBar.setClipToPadding(false);
            phoneBottomBar.setClipChildren(false);
            phoneBottomBar.setElevation(dp(2));
            phoneBottomBar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            TextView[] castOrder = {refresh, back, home, forward, tabs};
            String[] castLabels = {"إعادة تحميل الصفحة", "رجوع للصفحة السابقة",
                    "العودة للرئيسية", "تقدم للصفحة التالية", "عرض علامات التبويب"};
            String[] castIcons = {"↻", "‹", "⌂", "›", "▢"};
            for (int i = 0; i < castOrder.length; i++) {
                TextView control = castOrder[i];
                applyCastPhoneNavigationStyle(control, castIcons[i], castLabels[i], i == 4 ? 21 : 18);
                control.setMinimumWidth(0);
                control.setMinWidth(0);
                control.setMinimumHeight(dp(40));
                control.setSoundEffectsEnabled(true);
                phoneBottomBar.addView(control);
            }
            browserTabScroll = null;
            browserTabStrip = null;
        }

        browserProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        browserProgress.setMax(100);
        browserProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(
                isTelevisionDevice() ? Color.rgb(184, 135, 44) : Color.rgb(0, 176, 255)));
        browserProgress.setVisibility(View.GONE);
        browserProgress.setIndeterminate(false);
        browserProgress.setContentDescription("تقدم تحميل صفحة المتصفح");
        page.addView(browserProgress, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(isTelevisionDevice() ? 3 : 6)));

        FrameLayout body = new FrameLayout(this);
        browserBody = body;
        body.setTag("tv_browser_body");
        body.setBackgroundColor(Color.BLACK);
        body.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_DOWN
                    || event.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                revealBrowserToolbar();
            }
            return false;
        });
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        bodyParams.topMargin = isTelevisionDevice() ? dp(8) : 0;
        page.addView(body, bodyParams);
        if (phoneBottomBar != null) {
            page.addView(phoneBottomBar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));
        }
        browserHomePanel = new FrameLayout(this);
        browserHomePanel.setBackgroundColor(Color.rgb(13, 23, 51));
        body.addView(browserHomePanel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        buildBrowserHomePanel();
        root.addView(browserOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        browserOverlay.setVisibility(View.GONE);
        keepPersistentBrandBadgeOnTop();
        updateBrowserMediaButton();
        updateBrowserAddressChrome();
        updateBrowserNavigationControls();
        refreshBrowserTabStrip();
    }

    private void updateBrowserNavigationControls() {
        boolean hasPage = fallbackWebView != null && fallbackWebView.getUrl() != null;
        boolean canBack = hasPage && fallbackWebView.canGoBack();
        boolean canForward = hasPage && fallbackWebView.canGoForward();
        if (browserBackButton != null) {
            browserBackButton.setEnabled(canBack);
            browserBackButton.setAlpha(canBack ? 1f : 0.38f);
        }
        if (browserForwardButton != null) {
            browserForwardButton.setEnabled(canForward);
            browserForwardButton.setAlpha(canForward ? 1f : 0.38f);
        }
        boolean loading = browserTabProgress >= 0 && browserTabProgress < 100;
        if (browserStopButton != null) {
            browserStopButton.setEnabled(loading);
            browserStopButton.setAlpha(loading ? 1f : 0.38f);
        }
        if (browserReloadButton != null) {
            browserReloadButton.setEnabled(hasPage);
            browserReloadButton.setAlpha(hasPage ? 1f : 0.38f);
            browserReloadButton.setContentDescription(hasPage ? "تحديث الصفحة الحالية" : "لا توجد صفحة لتحديثها");
        }
        if (browserBackButton != null) {
            browserBackButton.setContentDescription(canBack ? "الرجوع إلى الصفحة السابقة" : "لا توجد صفحة سابقة");
        }
        if (browserForwardButton != null) {
            browserForwardButton.setContentDescription(canForward ? "التقدم إلى الصفحة التالية" : "لا توجد صفحة تالية");
        }
    }

    private void updateBrowserAddressChrome() {
        if (browserAddress == null) return;
        String text = browserAddress.getText() == null ? "" : browserAddress.getText().toString();
        if (browserClearAddressButton != null) {
            browserClearAddressButton.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
            browserClearAddressButton.setEnabled(!text.isEmpty());
        }
        if (browserSecurityIndicator != null) {
            String url = fallbackWebView == null ? "" : fallbackWebView.getUrl();
            boolean secure = url != null && url.regionMatches(true, 0, "https://", 0, 8);
            browserSecurityIndicator.setText(secure ? "🔒" : "🌐");
            browserSecurityIndicator.setTextColor(secure ? Color.rgb(105, 220, 170) : Color.rgb(169, 184, 213));
            browserSecurityIndicator.setContentDescription(secure
                    ? "الاتصال يستخدم HTTPS" : "الاتصال غير مشفر أو لا توجد صفحة مفتوحة");
        }
    }

    private void showBrowserSecurityInfo() {
        String url = fallbackWebView == null ? "" : fallbackWebView.getUrl();
        boolean secure = url != null && url.regionMatches(true, 0, "https://", 0, 8);
        newReceiverDialogBuilder().setTitle("أمان الاتصال")
                .setMessage(secure
                        ? "الاتصال يستخدم HTTPS لتشفير البيانات أثناء النقل، لكنه لا يضمن أن الموقع موثوق."
                        : "الموقع لا يستخدم HTTPS أو لا توجد صفحة مفتوحة. تجنب إدخال بيانات حساسة.")
                .setPositiveButton("حسناً", null).show();
    }

    private String getBrowserTabChipLabel(int index) {
        if (index < 0 || index >= browserTabUrls.size()) return "تبويب";
        String url = browserTabUrls.get(index);
        if (index == browserTabIndex && fallbackWebView != null) {
            String title = fallbackWebView.getTitle();
            if (title != null && !title.trim().isEmpty()) return title.trim();
        }
        try {
            String host = Uri.parse(url).getHost();
            if (host != null && !host.trim().isEmpty()) return host.replaceFirst("^www\\.", "");
        } catch (Exception ignored) { }
        return "تبويب " + (index + 1);
    }

    private void refreshBrowserTabStrip() {
        if (browserTabStrip == null || isTelevisionDevice()) return;
        browserTabStrip.removeAllViews();
        for (int i = 0; i < browserTabUrls.size(); i++) {
            final int tabIndex = i;
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(10), 0, dp(5), 0);
            chip.setBackground(roundedBackground(
                    i == browserTabIndex ? Color.rgb(35, 76, 132) : Color.rgb(13, 23, 51),
                    i == browserTabIndex ? Color.rgb(111, 166, 255) : Color.rgb(48, 68, 105), 18));
            chip.setContentDescription("التبويب " + (i + 1) + (i == browserTabIndex ? " الحالي" : "")
                    + (browserTabUrls.get(i).startsWith("https://") ? " اتصال آمن" : ""));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setActivated(i == browserTabIndex);
            chip.setSelected(i == browserTabIndex);
            chip.setElevation(i == browserTabIndex ? dp(3) : 0);
            TextView title = makeText((i == browserTabIndex && browserTabProgress < 100 ? "◌ " :
                    (browserTabUrls.get(i).startsWith("https://") ? "🔒 " : "🌐 "))
                    + getBrowserTabChipLabel(i), 12, Color.WHITE, i == browserTabIndex);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setMaxWidth(dp(142));
            chip.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
            if (browserTabUrls.size() > 1) {
                TextView close = makeText("×", 17, Color.rgb(205, 218, 242), true);
                close.setGravity(Gravity.CENTER);
                close.setContentDescription("إغلاق التبويب " + (i + 1));
                close.setFocusable(true);
                close.setMinWidth(dp(32));
                close.setBackground(roundedBackground(Color.rgb(22, 39, 67),
                        Color.rgb(65, 88, 128), 16));
                chip.addView(close, new LinearLayout.LayoutParams(dp(28), dp(36)));
                close.setOnClickListener(v -> closeBrowserTabAt(tabIndex));
            }
            chip.setOnClickListener(v -> openBrowserTab(tabIndex));
            chip.setOnFocusChangeListener((v, focused) -> {
                if (focused) v.setElevation(dp(7));
                else v.setElevation(v.isSelected() ? dp(3) : 0);
            });
            chip.setOnLongClickListener(v -> {
                if (browserTabUrls.size() > 1) closeBrowserTabAt(tabIndex);
                else Toast.makeText(this, "لا يمكن إغلاق آخر تبويب", Toast.LENGTH_SHORT).show();
                return true;
            });
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
            chipParams.setMargins(dp(3), 0, dp(3), 0);
            browserTabStrip.addView(chip, chipParams);
        }

        TextView add = makeBrowserButton("＋", "فتح تبويب جديد");
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        add.setBackground(roundedBackground(Color.rgb(18, 37, 72), Color.rgb(75, 119, 190), 18));
        add.setEnabled(browserTabUrls.size() < MAX_BROWSER_TABS);
        add.setAlpha(add.isEnabled() ? 1f : 0.42f);
        add.setOnClickListener(v -> createBrowserTabFromStrip());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(dp(42), dp(38));
        addParams.setMargins(dp(4), 0, dp(4), 0);
        browserTabStrip.addView(add, addParams);

        TextView count = makeText(browserTabUrls.size() + "/" + MAX_BROWSER_TABS, 10,
                Color.rgb(190, 207, 235), true);
        count.setBackground(roundedBackground(Color.rgb(12, 25, 48),
                Color.rgb(47, 68, 105), 16));
        count.setGravity(Gravity.CENTER);
        count.setContentDescription("عدد علامات التبويب " + browserTabUrls.size() + " من 20");
        browserTabStrip.addView(count, new LinearLayout.LayoutParams(dp(42), dp(38)));
        if (browserTabIndex >= 0 && browserTabIndex < browserTabUrls.size()) {
            browserTabStrip.post(() -> {
                View selected = browserTabStrip.getChildAt(browserTabIndex);
                if (selected != null) {
                    if (browserTabScroll != null) {
                        int viewportWidth = browserTabScroll.getWidth();
                        int left = selected.getLeft();
                        int right = selected.getRight();
                        int target = left < browserTabScroll.getScrollX()
                                ? left : Math.max(0, right - viewportWidth + dp(24));
                        browserTabScroll.smoothScrollTo(Math.max(0, target), 0);
                    }
                }
            });
        }
    }

    private void createBrowserTabFromStrip() {
        if (browserTabUrls.size() >= MAX_BROWSER_TABS) {
            Toast.makeText(this, "وصلت للحد الأقصى: " + MAX_BROWSER_TABS + " تبويب", Toast.LENGTH_SHORT).show();
            return;
        }
        saveCurrentBrowserTabUrl();
        String home = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                .getString("homepage", "https://www.google.com");
        if (!isHttpUrl(home)) home = "https://www.google.com";
        browserTabUrls.add(home);
        browserTabIndex = browserTabUrls.size() - 1;
        persistBrowserTabs();
        refreshBrowserTabStrip();
        if (browserAddress != null) browserAddress.setText(home);
        if (fallbackWebView != null) { applyBrowserUserAgentForUrl(fallbackWebView, home); fallbackWebView.loadUrl(home); }
        Toast.makeText(this, "تم فتح تبويب جديد", Toast.LENGTH_SHORT).show();
    }

    private void loadSelectedBrowserTab() {
        if (browserTabIndex < 0 || browserTabIndex >= browserTabUrls.size()) return;
        String selectedUrl = browserTabUrls.get(browserTabIndex);
        browserTabProgress = 0;
        if (browserAddress != null) browserAddress.setText(selectedUrl);
        refreshBrowserTabStrip();
        if (fallbackWebView != null && isHttpUrl(selectedUrl)) { applyBrowserUserAgentForUrl(fallbackWebView, selectedUrl); fallbackWebView.loadUrl(selectedUrl); }
    }

    private void closeBrowserTabAt(int index) {
        if (browserTabUrls.size() <= 1 || index < 0 || index >= browserTabUrls.size()) {
            Toast.makeText(this, "لا يمكن إغلاق آخر تبويب", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean closingCurrentTab = index == browserTabIndex;
        saveCurrentBrowserTabUrl();
        browserTabUrls.remove(index);
        if (index < browserTabIndex) browserTabIndex--;
        else if (closingCurrentTab) browserTabIndex = Math.min(index, browserTabUrls.size() - 1);
        browserTabIndex = Math.max(0, browserTabIndex);
        browserTabProgress = 100;
        persistBrowserTabs();
        refreshBrowserTabStrip();
        if (closingCurrentTab) loadSelectedBrowserTab();
    }

    private void revealBrowserToolbar() {
        if (browserToolbar == null) return;
        browserToolbar.setVisibility(View.VISIBLE);
        if (browserToolbarInFullscreen) {
            browserToolbar.bringToFront();
            browserChromeHandler.removeCallbacks(hideFullscreenBrowserToolbar);
            browserChromeHandler.postDelayed(hideFullscreenBrowserToolbar, 3200L);
        }
    }

    private void restoreBrowserToolbarAfterFullscreen() {
        browserChromeHandler.removeCallbacks(hideFullscreenBrowserToolbar);
        if (browserToolbar == null || !browserToolbarInFullscreen) return;
        ViewGroup parent = (ViewGroup) browserToolbar.getParent();
        if (parent != null) parent.removeView(browserToolbar);
        if (browserToolbarOriginalParent != null) {
            browserToolbarOriginalParent.addView(browserToolbar, 0,
                    new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                            isTelevisionDevice() ? dp(56) : dp(104)));
        }
        browserToolbarInFullscreen = false;
        browserToolbar.setVisibility(View.VISIBLE);
    }

    private TextView makeBrowserButton(String label, String description) {
        TextView button = makeText(label, 20, Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setClickable(true);
        button.setContentDescription(description);
        button.setBackground(browserFocusBackground(Color.rgb(20, 34, 61), Color.rgb(184, 135, 44), 12, false));
        button.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(browserFocusBackground(
                    focused ? Color.rgb(43, 66, 108) : Color.rgb(20, 34, 61),
                    focused ? Color.rgb(244, 198, 91) : Color.rgb(184, 135, 44), 12, focused));
            v.setScaleX(focused ? 1.06f : 1f);
            v.setScaleY(focused ? 1.06f : 1f);
            v.setElevation(focused ? dp(12) : dp(3));
        });
        return button;
    }


    private void showBrowserStartPage() {
        if (browserHomePanel == null || fallbackWebView == null) return;
        fallbackWebView.stopLoading();
        fallbackWebView.setVisibility(View.GONE);
        browserHomePanel.setVisibility(View.VISIBLE);
        browserHomePanel.bringToFront();
        browserAddress.setText("");
        updateBrowserAddressChrome();
        updateBrowserNavigationControls();
        browserAddress.clearFocus();
        if (browserProgress != null) browserProgress.setVisibility(View.GONE);
        browserTabProgress = 100;
        if (browserReloadButton != null) browserReloadButton.setEnabled(true);
        refreshBrowserTabStrip();
        // D-pad starts on the search field, then moves down to the social shortcuts.
        browserAddress.requestFocus();
    }

    private void startBrowserVoiceSearch() {
        try {
            android.content.Intent voice = new android.content.Intent(
                    android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            voice.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH);
            voice.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
            voice.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "ابحث بالصوت أو قل اسم الموقع");
            startActivityForResult(voice, REQUEST_BROWSER_VOICE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "ميزة البحث بالصوت غير متاحة على هذا الجهاز", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر تشغيل البحث بالصوت", Toast.LENGTH_SHORT).show();
        }
    }

    private void completeBrowserFileChooser(int resultCode, Intent data) {
        android.webkit.ValueCallback<Uri[]> callback = pendingBrowserFileChooser;
        pendingBrowserFileChooser = null;
        if (callback == null) return;

        Uri[] results = null;
        if (resultCode == RESULT_OK && data != null) {
            java.util.LinkedHashMap<String, Uri> unique = new java.util.LinkedHashMap<>();
            android.content.ClipData clip = data.getClipData();
            if (clip != null) {
                int count = Math.min(clip.getItemCount(), 50);
                for (int i = 0; i < count; i++) {
                    try {
                        Uri item = clip.getItemAt(i) == null ? null : clip.getItemAt(i).getUri();
                        addBrowserChooserUri(unique, item);
                    } catch (Exception ignored) { }
                }
            }
            // Some document providers populate both ClipData and the primary data URI.
            addBrowserChooserUri(unique, data.getData());
            if (!unique.isEmpty()) results = unique.values().toArray(new Uri[0]);
        }

        try {
            callback.onReceiveValue(results);
        } catch (Exception error) {
            Log.w(TAG, "Browser file chooser callback failed", error);
        }
    }

    private void addBrowserChooserUri(java.util.Map<String, Uri> unique, Uri uri) {
        if (unique == null || uri == null || unique.size() >= 50) return;
        String scheme = uri.getScheme();
        if (scheme == null || (!"content".equalsIgnoreCase(scheme)
                && !"file".equalsIgnoreCase(scheme))) return;
        String key = uri.toString();
        if (key.length() > 8192) return;
        unique.put(key, uri);
    }

    private boolean launchBrowserFileChooser(WebChromeClient.FileChooserParams params,
            android.webkit.ValueCallback<Uri[]> callback) {
        if (callback == null) return false;
        if (pendingBrowserFileChooser != null) {
            try { pendingBrowserFileChooser.onReceiveValue(null); } catch (Exception ignored) { }
            pendingBrowserFileChooser = null;
        }
        try {
            if (params == null) throw new IllegalArgumentException("Missing chooser parameters");
            Intent chooser = params.createIntent();
            if (chooser == null) throw new IllegalStateException("No chooser intent");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            chooser.putExtra(Intent.EXTRA_TITLE, "اختيار ملف");
            if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                chooser.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            pendingBrowserFileChooser = callback;
            startActivityForResult(chooser, REQUEST_BROWSER_FILE_CHOOSER);
            return true;
        } catch (Exception error) {
            if (pendingBrowserFileChooser == callback) pendingBrowserFileChooser = null;
            try { callback.onReceiveValue(null); } catch (Exception ignored) { }
            Log.w(TAG, "Unable to launch browser file chooser", error);
            Toast.makeText(this, "تعذر فتح اختيار الملفات على هذا الجهاز",
                    Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_BROWSER_FILE_CHOOSER) {
            completeBrowserFileChooser(resultCode, data);
            return;
        }
        if (requestCode == REQUEST_WELCOME_PORTRAIT || requestCode == REQUEST_BRAND_PORTRAIT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri uri = data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) { }
                showPortraitEditor(uri, requestCode == REQUEST_WELCOME_PORTRAIT);
            }
            return;
        }
        if (requestCode == REQUEST_INTERNAL_SHARE_TO_CAST) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri selected = data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(selected,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) { }
                pendingCastShareUri = selected;
                showPairedCastDevicesForShare();
            } else {
                pendingCastShareUri = null;
                pendingCastShareClientId = "";
                pendingCastShareIp = "";
                pendingCastShareFingerprint = "";
            }
            return;
        }
        if (requestCode == 9318) {
            // The authoritative check runs in onResume against PackageManager's installed version.
            return;
        }
        if (requestCode != REQUEST_BROWSER_VOICE || resultCode != RESULT_OK || data == null) return;
        java.util.ArrayList<String> matches = data.getStringArrayListExtra(
                android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (matches != null && !matches.isEmpty()) {
            browserAddress.setText(matches.get(0));
            navigateBrowserAddress();
        }
    }

    private void buildBrowserHomePanel() {
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(22));
        scroll.addView(content, new android.widget.ScrollView.LayoutParams(
                android.widget.ScrollView.LayoutParams.MATCH_PARENT,
                android.widget.ScrollView.LayoutParams.WRAP_CONTENT));

        TextView welcome = makeText("أهلاً بك في متصفح أبو عزت", 22, Color.WHITE, true);
        welcome.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        content.addView(welcome, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42)));
        TextView subtitle = makeText("اختَر موقعك المفضل أو ابحث بالريموت / المايك", 13,
                Color.rgb(165, 190, 220), false);
        subtitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        content.addView(subtitle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32)));

        TextView socialTitle = makeText("مواقع التواصل الاجتماعي", 17, Color.rgb(244, 198, 91), true);
        socialTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        titleParams.topMargin = dp(8);
        content.addView(socialTitle, titleParams);

        String[][] socials = {
                {"YouTube", "https://www.youtube.com", "youtube.com"},
                {"Facebook", "https://www.facebook.com", "facebook.com"},
                {"TikTok", "https://www.tiktok.com", "tiktok.com"},
                {"Instagram", "https://www.instagram.com", "instagram.com"},
                {"X", "https://x.com", "x.com"},
                {"Threads", "https://www.threads.net", "threads.net"}
        };
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(112));
            rowParams.topMargin = dp(7);
            content.addView(row, rowParams);
            for (int col = 0; col < 3; col++) {
                String[] item = socials[rowIndex * 3 + col];
                addBrowserTile(row, item[0], item[1], item[2], true);
            }
        }

        TextView sitesTitle = makeText("مواقعك المضافة", 17, Color.rgb(244, 198, 91), true);
        sitesTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams sitesTitleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
        sitesTitleParams.topMargin = dp(12);
        content.addView(sitesTitle, sitesTitleParams);

        browserBookmarksContainer = new LinearLayout(this);
        browserBookmarksContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(browserBookmarksContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        refreshBrowserBookmarks();

        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(88));
        addParams.topMargin = dp(8);
        content.addView(addRow, addParams);
        TextView add = makeText("＋   إضافة موقع جديد", 16, Color.WHITE, true);
        add.setGravity(Gravity.CENTER);
        add.setFocusable(true);
        add.setClickable(true);
        add.setBackground(roundedBackground(Color.rgb(17, 42, 70),
                Color.rgb(242, 190, 76), 16));
        add.setOnFocusChangeListener((v, focused) -> v.setBackground(roundedBackground(
                focused ? Color.rgb(43, 66, 108) : Color.rgb(17, 42, 70),
                focused ? Color.rgb(255, 196, 87) : Color.rgb(242, 190, 76), 16)));
        add.setOnClickListener(v -> showAddBrowserSiteDialog());
        addRow.addView(add, new LinearLayout.LayoutParams(dp(280), dp(76)));
        browserHomePanel.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void addBrowserTile(LinearLayout row, String title, String url, String domain, boolean social) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(true);
        tile.setClickable(true);
        tile.setPadding(dp(8), dp(6), dp(8), dp(6));
        tile.setBackground(browserFocusBackground(Color.rgb(16, 31, 54),
                Color.rgb(53, 82, 126), 16, false));
        tile.setOnFocusChangeListener((v, focused) -> {
            v.setBackground(browserFocusBackground(
                    focused ? Color.rgb(35, 58, 91) : Color.rgb(16, 31, 54),
                    focused ? Color.rgb(244, 198, 91) : Color.rgb(53, 82, 126), 16, focused));
            v.setScaleX(focused ? 1.05f : 1f);
            v.setScaleY(focused ? 1.05f : 1f);
        });
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageResource(android.R.drawable.ic_menu_view);
        tile.addView(icon, new LinearLayout.LayoutParams(dp(48), dp(48)));
        loadBrowserFavicon(icon, domain);
        TextView label = makeText(title, 13, Color.WHITE, true);
        label.setMaxLines(1); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        tile.addView(label, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28)));
        tile.setOnClickListener(v -> {
            String safeUrl = normalizeBrowserBookmarkUrl(url);
            if (safeUrl.isEmpty()) { Toast.makeText(this, "رابط الموقع المحفوظ غير صالح", Toast.LENGTH_SHORT).show(); return; }
            pendingBrowserUrl = ""; browserAddress.setText(safeUrl); navigateBrowserAddress();
        });
        tile.setContentDescription("المفضلة: " + title + "، اضغط للفتح واضغط مطولاً للإجراءات");
        if (!social) tile.setOnLongClickListener(v -> { showBrowserBookmarkActions(title, url); return true; });
        LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        tileParams.setMargins(dp(5), dp(2), dp(5), dp(2));
        row.addView(tile, tileParams);
    }

    private void loadBrowserFavicon(ImageView target, String domain) {
        if (target == null || domain == null || domain.trim().isEmpty() || isFinishing() || isDestroyed()) return;
        String safeDomain = domain.trim().toLowerCase(Locale.ROOT);
        if (!safeDomain.matches("[a-z0-9.-]+")) return;
        String faviconUrl = "https://www.google.com/s2/favicons?domain=" + Uri.encode(safeDomain) + "&sz=96";
        Thread thread = new Thread(() -> {
            Bitmap bitmap = null;
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(faviconUrl).openConnection();
                connection.setConnectTimeout(4000);
                connection.setReadTimeout(4000);
                connection.setRequestProperty("Accept", "image/*");
                connection.setRequestProperty("User-Agent", "AboAdamReceiver/Browser");
                connection.setInstanceFollowRedirects(true);
                try (java.io.InputStream input = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(input);
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not load browser favicon for " + domain, e);
            } finally {
                if (connection != null) connection.disconnect();
            }
            final Bitmap image = bitmap;
            if (image != null) runOnUiThread(() -> {
                if (target.getParent() != null && !isFinishing() && !isDestroyed()) target.setImageBitmap(image);
                else if (!image.isRecycled()) image.recycle();
            });
        }, "BrowserFavicon");
        thread.setDaemon(true); thread.setPriority(Thread.MIN_PRIORITY); thread.start();
    }

    private void showAddBrowserSiteDialog() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(4), dp(12), 0);
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("اسم الموقع (مثلاً: موقعي المفضل)");
        EditText address = new EditText(this);
        address.setSingleLine(true);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setHint("https://example.com");
        panel.addView(name);
        panel.addView(address);
        AlertDialog dialog = newReceiverDialogBuilder().setTitle("إضافة موقع للمفضلة")
                .setView(panel).setNegativeButton("إلغاء", null)
                .setPositiveButton("إضافة", null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String siteName = name.getText().toString().trim();
            String siteUrl = address.getText().toString().trim();
            if (siteUrl.length() > 4096) { address.setError("الرابط طويل جداً"); return; }
            siteName = siteName.replaceAll("\\s+", " ");
            if (siteName.isEmpty()) siteName = "موقع جديد";
            if (siteName.length() > 80) { name.setError("الاسم يجب ألا يتجاوز 80 حرفاً"); return; }
            siteUrl = normalizeBrowserBookmarkUrl(siteUrl);
            if (siteUrl.isEmpty()) { address.setError("اكتب رابط http أو https صالحاً"); return; }
            org.json.JSONArray sites = getBrowserBookmarks();
            if (sites.length() >= 100) { address.setError("وصلت للحد الأقصى وهو 100 موقع"); return; }
            for (int i = 0; i < sites.length(); i++) {
                JSONObject existing = sites.optJSONObject(i);
                if (existing != null && siteUrl.equals(normalizeBrowserBookmarkUrl(existing.optString("url", "")))) {
                    Toast.makeText(this, "الموقع موجود بالفعل في المفضلة", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    return;
                }
            }
            JSONObject item = new JSONObject();
            try {
                item.put("name", siteName); item.put("url", siteUrl);
                item.put("domain", Uri.parse(siteUrl).getHost().toLowerCase(Locale.ROOT));
                item.put("saved_at", System.currentTimeMillis()); item.put("source", "manual"); sites.put(0, item);
            }
            catch (Exception ignored) { }
            getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit()
                    .putString("browser_bookmarks", sites.toString()).apply();
            refreshBrowserBookmarks();
            dialog.dismiss();
            Toast.makeText(this, "تمت إضافة الموقع للمفضلة", Toast.LENGTH_SHORT).show();
        }));
        dialog.show();
    }

    private org.json.JSONArray getBrowserBookmarks() {
        try {
            String raw = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).getString("browser_bookmarks", "[]");
            org.json.JSONArray source = new org.json.JSONArray(raw == null ? "[]" : raw);
            org.json.JSONArray clean = new org.json.JSONArray();
            java.util.HashSet<String> seen = new java.util.HashSet<>();
            for (int i = 0; i < source.length() && clean.length() < 100; i++) {
                JSONObject item = source.optJSONObject(i); if (item == null) continue;
                String url = normalizeBrowserBookmarkUrl(item.optString("url", ""));
                if (url.isEmpty() || !seen.add(url)) continue;
                JSONObject safe = new JSONObject(item.toString()); safe.put("url", url);
                String title = item.optString("name", "").trim().replaceAll("\\s+", " ");
                if (title.isEmpty()) title = Uri.parse(url).getHost();
                safe.put("name", title.length() > 80 ? title.substring(0, 80) : title);
                safe.put("domain", Uri.parse(url).getHost().toLowerCase(Locale.ROOT)); clean.put(safe);
            }
            return clean;
        } catch (Exception e) { Log.w(TAG, "Invalid browser bookmark storage", e); return new org.json.JSONArray(); }
    }

    private String normalizeBrowserBookmarkUrl(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        if (value.length() > 4096 || !value.matches("(?i)^https?://.+")) return "";
        try {
            Uri uri = Uri.parse(value); String scheme = uri.getScheme(), host = uri.getHost();
            if (scheme == null || host == null || host.isEmpty() || uri.getUserInfo() != null) return "";
            scheme = scheme.toLowerCase(Locale.ROOT); String authority = host.toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            if (port > 0 && !((scheme.equals("https") && port == 443) || (scheme.equals("http") && port == 80)))
                authority += ":" + port;
            String path = uri.getEncodedPath(); if (path == null || path.isEmpty()) path = "/";
            return scheme + "://" + authority + path
                    + (uri.getEncodedQuery() == null ? "" : "?" + uri.getEncodedQuery())
                    + (uri.getEncodedFragment() == null ? "" : "#" + uri.getEncodedFragment());
        } catch (Exception e) { return ""; }
    }

    private void showBrowserBookmarkActions(String title, String url) {
        String[] actions = {"فتح الموقع", "تعديل الاسم", "نسخ الرابط", "حذف من المفضلة"};
        newReceiverDialogBuilder().setTitle(title).setItems(actions, (dialog, which) -> {
            if (which == 0) { if (browserAddress != null) { browserAddress.setText(url); navigateBrowserAddress(); } }
            else if (which == 1) renameBrowserBookmark(title, url);
            else if (which == 2) {
                android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("رابط الموقع", url));
                    Toast.makeText(this, "تم نسخ الرابط", Toast.LENGTH_SHORT).show();
                }
            } else if (which == 3) newReceiverDialogBuilder().setTitle("حذف الموقع")
                    .setMessage("هل تريد حذف الموقع من المفضلة؟")
                    .setPositiveButton("حذف", (d, w) -> removeBrowserBookmark(url))
                    .setNegativeButton("إلغاء", null).show();
        }).setNegativeButton("إغلاق", null).show();
    }

    private void renameBrowserBookmark(String oldTitle, String url) {
        EditText input = new EditText(this); input.setSingleLine(true); input.setText(oldTitle);
        input.setSelection(input.length());
        AlertDialog dialog = newReceiverDialogBuilder().setTitle("تعديل اسم الموقع").setView(input)
                .setNegativeButton("إلغاء", null).setPositiveButton("حفظ", null).create();
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String title = input.getText().toString().trim().replaceAll("\\s+", " ");
            if (title.isEmpty() || title.length() > 80) { input.setError("اكتب اسماً من 1 إلى 80 حرفاً"); return; }
            org.json.JSONArray sites = getBrowserBookmarks();
            for (int i = 0; i < sites.length(); i++) {
                JSONObject item = sites.optJSONObject(i);
                if (item != null && url.equals(item.optString("url", ""))) {
                    try { item.put("name", title); } catch (org.json.JSONException error) {
                        Log.w(TAG, "Could not rename browser bookmark", error);
                        input.setError("تعذر حفظ الاسم، حاول مرة أخرى"); return;
                    }
                    break;
                }
            }
            getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit().putString("browser_bookmarks", sites.toString()).apply();
            refreshBrowserBookmarks(); dialog.dismiss();
            Toast.makeText(this, "تم تعديل اسم الموقع", Toast.LENGTH_SHORT).show();
        }));
        dialog.show();
    }

    private void refreshBrowserBookmarks() {
        if (browserBookmarksContainer == null) return;
        browserBookmarksContainer.removeAllViews();
        org.json.JSONArray sites = getBrowserBookmarks();
        if (sites.length() == 0) {
            TextView empty = makeText("لا توجد مواقع محفوظة بعد. افتح صفحة واضغط حفظ الصفحة.", 13,
                    Color.rgb(190, 205, 225), false);
            empty.setGravity(Gravity.CENTER); empty.setPadding(dp(12), dp(18), dp(12), dp(18));
            browserBookmarksContainer.addView(empty, new LinearLayout.LayoutParams(-1, dp(64))); return;
        }
        for (int start = 0; start < sites.length(); start += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            browserBookmarksContainer.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(112)));
            for (int i = start; i < Math.min(start + 3, sites.length()); i++) {
                JSONObject site = sites.optJSONObject(i);
                if (site == null) continue;
                String name = site.optString("name", "موقع");
                String url = site.optString("url", "");
                String domain = site.optString("domain", Uri.parse(url).getHost());
                addBrowserTile(row, name, url, domain, false);
            }
        }
    }

    private void removeBrowserBookmark(String url) {
        String target = normalizeBrowserBookmarkUrl(url);
        org.json.JSONArray old = getBrowserBookmarks(), updated = new org.json.JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !target.equals(normalizeBrowserBookmarkUrl(item.optString("url", "")))) updated.put(item);
        }
        getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit().putString("browser_bookmarks", updated.toString()).apply();
        refreshBrowserBookmarks(); Toast.makeText(this, "تم حذف الموقع من المفضلة", Toast.LENGTH_SHORT).show();
    }

    // Browser essentials: lightweight tab sessions, history, preferences and privacy tools.
    private final java.util.ArrayList<String> browserTabUrls = new java.util.ArrayList<>();
    private int browserTabIndex = 0;

    private void restoreBrowserTabs() {
        if (!browserTabUrls.isEmpty()) return;
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        try {
            org.json.JSONArray saved = new org.json.JSONArray(prefs.getString("browser_tabs", "[]"));
            for (int i = 0; i < saved.length() && browserTabUrls.size() < MAX_BROWSER_TABS; i++) {
                String url = saved.optString(i, "");
                if (isHttpUrl(url) && !browserTabUrls.contains(url)) browserTabUrls.add(url);
            }
            browserTabIndex = Math.max(0, Math.min(prefs.getInt("browser_tab_index", 0), browserTabUrls.size() - 1));
        } catch (Exception e) {
            Log.w(TAG, "Could not restore browser tabs", e);
        }
        if (browserTabUrls.isEmpty()) {
            String current = fallbackWebView == null ? "" : fallbackWebView.getUrl();
            if (!isHttpUrl(current)) current = prefs.getString("homepage", "https://www.google.com");
            browserTabUrls.add(current);
            browserTabIndex = 0;
        }
    }

    private void saveCurrentBrowserTabUrl() {
        if (fallbackWebView == null || browserTabIndex < 0 || browserTabIndex >= browserTabUrls.size()) return;
        String liveUrl = fallbackWebView.getUrl();
        if (isHttpUrl(liveUrl)) browserTabUrls.set(browserTabIndex, liveUrl);
    }

    private void persistBrowserTabs() {
        browserTabIndex = Math.max(0, Math.min(browserTabIndex, Math.max(0, browserTabUrls.size() - 1)));
        org.json.JSONArray saved = new org.json.JSONArray();
        for (String url : browserTabUrls) if (isHttpUrl(url)) saved.put(url);
        getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit()
                .putString("browser_tabs", saved.toString())
                .putInt("browser_tab_index", Math.max(0, browserTabIndex)).apply();
    }

    private void showBrowserTabs() {
        restoreBrowserTabs();
        if (browserTabUrls.isEmpty()) {
            String current = fallbackWebView == null ? "" : fallbackWebView.getUrl();
            browserTabUrls.add(isHttpUrl(current) ? current : "https://www.google.com");
            browserTabIndex = 0;
        }
        String[] choices = new String[browserTabUrls.size() + 2];
        for (int i = 0; i < browserTabUrls.size(); i++) {
            choices[i] = (i == browserTabIndex ? "● " : "") + "تبويب " + (i + 1) + " — " + browserTabUrls.get(i);
        }
        choices[choices.length - 2] = "＋ فتح تبويب جديد";
        choices[choices.length - 1] = "× إغلاق التبويب الحالي";
        newReceiverDialogBuilder().setTitle("علامات التبويب")
                .setItems(choices, (dialog, which) -> {
                    if (which == browserTabUrls.size()) {
                        String home = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                                .getString("homepage", "https://www.google.com");
                        if (browserTabUrls.size() >= MAX_BROWSER_TABS) {
                            Toast.makeText(this, "وصلت للحد الأقصى: 20 تبويب", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        saveCurrentBrowserTabUrl();
                        browserTabUrls.add(home);
                        browserTabIndex = browserTabUrls.size() - 1;
                        persistBrowserTabs();
                        refreshBrowserTabStrip();
                        if (fallbackWebView != null) { applyBrowserUserAgentForUrl(fallbackWebView, home); fallbackWebView.loadUrl(home); }
                        if (browserAddress != null) browserAddress.setText(home);
                        Toast.makeText(this, "تم فتح تبويب جديد", Toast.LENGTH_SHORT).show();
                    } else if (which == browserTabUrls.size() + 1) {
                        if (browserTabUrls.size() > 1) {
                            saveCurrentBrowserTabUrl();
                            browserTabUrls.remove(browserTabIndex);
                            browserTabIndex = Math.min(browserTabIndex, browserTabUrls.size() - 1);
                            persistBrowserTabs();
                            refreshBrowserTabStrip();
                            loadSelectedBrowserTab();
                        } else {
                            Toast.makeText(this, "هذا آخر تبويب مفتوح", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        openBrowserTab(which);
                    }
                }).setNegativeButton("إغلاق", null).show();
    }

    private void openBrowserTab(int index) {
        if (index < 0 || index >= browserTabUrls.size()) return;
        boolean switchingTab = index != browserTabIndex;
        if (switchingTab) saveCurrentBrowserTabUrl();
        browserTabIndex = index;
        persistBrowserTabs();
        String url = browserTabUrls.get(index);
        browserTabProgress = switchingTab ? 0 : browserTabProgress;
        if (browserAddress != null) browserAddress.setText(url);
        refreshBrowserTabStrip();
        if (switchingTab && fallbackWebView != null && isHttpUrl(url)) { applyBrowserUserAgentForUrl(fallbackWebView, url); fallbackWebView.loadUrl(url); }
    }

    private void rememberBrowserVisit(String url) {
        if (!isHttpUrl(url)) return;
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        String normalized = url.trim();
        try { normalized = Uri.parse(normalized).buildUpon().fragment(null).build().toString(); }
        catch (Exception ignored) { }
        org.json.JSONArray old;
        try { old = new org.json.JSONArray(prefs.getString("history", "[]")); }
        catch (Exception error) { old = new org.json.JSONArray(); }
        if (old.length() > 0) {
            JSONObject first = old.optJSONObject(0);
            if (first != null && normalized.equals(first.optString("url", ""))) return;
        }
        org.json.JSONArray next = new org.json.JSONArray();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        JSONObject item = new JSONObject();
        try {
            String title = fallbackWebView != null && normalized.equals(
                    Uri.parse(fallbackWebView.getUrl() == null ? "" : fallbackWebView.getUrl())
                            .buildUpon().fragment(null).build().toString())
                    ? fallbackWebView.getTitle() : null;
            if (title == null || title.trim().isEmpty()) title = Uri.parse(normalized).getHost();
            item.put("url", normalized);
            item.put("title", title == null ? "صفحة ويب" : title.trim());
            item.put("visited", System.currentTimeMillis());
            next.put(item);
            seen.add(normalized);
            for (int i = 0; i < old.length() && next.length() < 100; i++) {
                JSONObject previous = old.optJSONObject(i);
                if (previous == null) continue;
                String previousUrl = previous.optString("url", "").trim();
                if (!isHttpUrl(previousUrl)) continue;
                String key = previousUrl;
                try { key = Uri.parse(previousUrl).buildUpon().fragment(null).build().toString(); }
                catch (Exception ignored) { }
                if (seen.add(key)) next.put(previous);
            }
            prefs.edit().putString("history", next.toString()).apply();
        } catch (Exception error) {
            Log.w(TAG, "Could not update browser history", error);
        }
    }

    private void showBrowserHistory() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        org.json.JSONArray saved;
        try { saved = new org.json.JSONArray(prefs.getString("history", "[]")); }
        catch (Exception error) { saved = new org.json.JSONArray(); }

        final java.util.ArrayList<JSONObject> entries = new java.util.ArrayList<>();
        final java.util.HashSet<String> uniqueUrls = new java.util.HashSet<>();
        for (int i = 0; i < saved.length(); i++) {
            JSONObject item = saved.optJSONObject(i);
            if (item == null) continue;
            String url = item.optString("url", "").trim();
            if (!isHttpUrl(url)) continue;
            String key = url;
            try { key = Uri.parse(url).buildUpon().fragment(null).build().toString(); }
            catch (Exception ignored) { }
            if (uniqueUrls.add(key)) entries.add(item);
        }
        java.util.Collections.sort(entries, (left, right) ->
                Long.compare(right.optLong("visited", 0L), left.optLong("visited", 0L)));

        if (entries.isEmpty()) {
            newReceiverDialogBuilder().setTitle("سجل التصفح")
                    .setMessage("السجل فارغ. المواقع التي تزورها ستظهر هنا.")
                    .setPositiveButton("إغلاق", null).show();
            return;
        }

        final java.util.ArrayList<String> urls = new java.util.ArrayList<>();
        final java.util.ArrayList<String> titles = new java.util.ArrayList<>();
        final java.util.HashSet<String> selected = new java.util.HashSet<>();
        for (JSONObject item : entries) {
            String url = item.optString("url", "");
            String title = item.optString("title", "").trim();
            if (title.isEmpty() || title.equals(url) || title.startsWith("http://")
                    || title.startsWith("https://")) {
                try {
                    String host = Uri.parse(url).getHost();
                    title = host == null || host.isEmpty() ? "صفحة ويب" : host;
                } catch (Exception ignored) { title = "صفحة ويب"; }
            }
            urls.add(url);
            titles.add(title);
        }

        android.widget.ListView list = new android.widget.ListView(this);
        list.setBackgroundColor(Color.rgb(12, 22, 39));
        list.setDivider(new android.graphics.drawable.ColorDrawable(Color.rgb(55, 75, 101)));
        list.setDividerHeight(dp(1));
        list.setChoiceMode(android.widget.ListView.CHOICE_MODE_MULTIPLE);
        final boolean[] selectionMode = {false};
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_2, android.R.id.text1, titles) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View row = super.getView(position, convertView, parent);
                String url = urls.get(position);
                boolean checked = selected.contains(url);
                TextView titleView = row.findViewById(android.R.id.text1);
                TextView addressView = row.findViewById(android.R.id.text2);
                titleView.setText((checked ? "✓  " : "") + titles.get(position));
                titleView.setTextColor(checked ? Color.rgb(100, 210, 160) : Color.WHITE);
                titleView.setTextSize(15);
                titleView.setSingleLine(true);
                titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                String host;
                try { host = Uri.parse(url).getHost(); }
                catch (Exception ignored) { host = null; }
                String time = formatBrowserVisitTime(entries.get(position).optLong("visited", 0L));
                addressView.setText((host == null ? url : host) + (time.isEmpty() ? "" : " • " + time));
                addressView.setTextColor(Color.LTGRAY);
                addressView.setTextSize(11);
                addressView.setSingleLine(true);
                addressView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.setBackgroundColor(checked ? Color.rgb(31, 65, 70) : Color.rgb(23, 35, 54));
                row.setPadding(dp(16), dp(9), dp(16), dp(9));
                return row;
            }
        };
        list.setAdapter(adapter);

        final AlertDialog[] dialogRef = new AlertDialog[1];
        AlertDialog dialog = newReceiverDialogBuilder().setTitle("سجل التصفح • " + urls.size())
                .setView(list)
                .setPositiveButton("حذف المحدد", (d, w) -> {
                    if (selected.isEmpty()) return;
                    org.json.JSONArray remaining = new org.json.JSONArray();
                    for (JSONObject item : entries) {
                        if (!selected.contains(item.optString("url", ""))) remaining.put(item);
                    }
                    prefs.edit().putString("history", remaining.toString()).apply();
                    Toast.makeText(this, "تم حذف " + selected.size() + " موقع", Toast.LENGTH_SHORT).show();
                    if (dialogRef[0] != null) dialogRef[0].dismiss();
                    showBrowserHistory();
                })
                .setNeutralButton("مسح السجل", (d, w) -> newReceiverDialogBuilder()
                        .setTitle("مسح سجل التصفح")
                        .setMessage("هل تريد حذف سجل التصفح بالكامل؟ لن يتم حذف الكوكيز أو تسجيلات الدخول.")
                        .setPositiveButton("مسح السجل", (confirm, which) -> {
                            prefs.edit().putString("history", "[]").apply();
                            Toast.makeText(this, "تم مسح سجل التصفح", Toast.LENGTH_SHORT).show();
                            if (dialogRef[0] != null) dialogRef[0].dismiss();
                        })
                        .setNegativeButton("إلغاء", null).show())
                .setNegativeButton("إغلاق", null).create();

        Runnable refreshSelection = () -> {
            adapter.notifyDataSetChanged();
            dialog.setTitle(selectionMode[0]
                    ? "تم تحديد " + selected.size() + " من " + urls.size()
                    : "سجل التصفح • " + urls.size());
            if (dialog.isShowing()) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!selected.isEmpty());
            }
        };
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= urls.size()) return;
            String url = urls.get(position);
            if (selectionMode[0]) {
                if (!selected.add(url)) selected.remove(url);
                list.setItemChecked(position, selected.contains(url));
                refreshSelection.run();
            } else if (isHttpUrl(url)) {
                if (browserAddress != null) {
                    browserAddress.setText(url);
                    navigateBrowserAddress();
                } else if (fallbackWebView != null) {
                    applyBrowserUserAgentForUrl(fallbackWebView, url);
                    fallbackWebView.loadUrl(url);
                    pendingBrowserUrl = url;
                }
                dialog.dismiss();
            }
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= urls.size()) return true;
            selectionMode[0] = true;
            String url = urls.get(position);
            selected.add(url);
            list.setItemChecked(position, true);
            refreshSelection.run();
            Toast.makeText(this, "اختار مواقع إضافية ثم اضغط حذف المحدد", Toast.LENGTH_LONG).show();
            return true;
        });
        dialogRef[0] = dialog;
        dialog.setOnShowListener(d -> refreshSelection.run());
        dialog.show();
        refreshSelection.run();
    }

    private String formatBrowserVisitTime(long timestamp) {
        if (timestamp <= 0L) return "";
        try {
            java.text.DateFormat date = android.text.format.DateFormat.getDateFormat(this);
            java.text.DateFormat time = android.text.format.DateFormat.getTimeFormat(this);
            java.util.Date visited = new java.util.Date(timestamp);
            return date.format(visited) + " " + time.format(visited);
        } catch (Exception ignored) {
            return "";
        }
    }

    private void saveCurrentBrowserPage() {
        String rawUrl = fallbackWebView == null ? null : fallbackWebView.getUrl();
        String url = normalizeBrowserBookmarkUrl(rawUrl);
        if (url.isEmpty()) { Toast.makeText(this, "افتح صفحة ويب صالحة أولاً", Toast.LENGTH_SHORT).show(); return; }
        org.json.JSONArray sites = getBrowserBookmarks();
        for (int i = 0; i < sites.length(); i++) {
            JSONObject existing = sites.optJSONObject(i);
            if (existing != null && url.equals(normalizeBrowserBookmarkUrl(existing.optString("url", "")))) {
                Toast.makeText(this, "الصفحة محفوظة بالفعل", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        if (sites.length() >= 100) { Toast.makeText(this, "وصلت للحد الأقصى وهو 100 موقع محفوظ", Toast.LENGTH_LONG).show(); return; }
        JSONObject item = new JSONObject();
        try {
            String title = fallbackWebView.getTitle();
            title = title == null ? "" : title.trim().replaceAll("\\s+", " ");
            if (title.isEmpty()) title = Uri.parse(url).getHost();
            if (title.length() > 80) title = title.substring(0, 80);
            item.put("name", title); item.put("url", url);
            item.put("domain", Uri.parse(url).getHost().toLowerCase(Locale.ROOT));
            item.put("saved_at", System.currentTimeMillis()); item.put("source", "browser");
            sites.put(0, item);
            getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit()
                    .putString("browser_bookmarks", sites.toString()).apply();
            refreshBrowserBookmarks();
            Toast.makeText(this, "تم حفظ الصفحة في المفضلة", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) { }
    }

    private void showBrowserSettings() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(4), dp(12), 0);
        android.widget.CheckBox javascript = new android.widget.CheckBox(this);
        javascript.setText("تشغيل JavaScript");
        javascript.setChecked(prefs.getBoolean("javascript", true));
        android.widget.CheckBox cookies = new android.widget.CheckBox(this);
        cookies.setText("السماح بملفات تعريف الارتباط وتسجيل الدخول");
        cookies.setChecked(prefs.getBoolean("cookies", true));
        android.widget.CheckBox desktop = new android.widget.CheckBox(this);
        desktop.setText("عرض نسخة سطح المكتب");
        desktop.setChecked(prefs.getBoolean("desktop", false));
        android.widget.CheckBox ads = new android.widget.CheckBox(this);
        ads.setText("مانع الإعلانات");
        ads.setChecked(prefs.getBoolean("adblock_enabled", true));
        EditText home = new EditText(this);
        home.setSingleLine(true);
        home.setHint("https://www.google.com");
        home.setText(prefs.getString("homepage", "https://www.google.com"));
        panel.addView(javascript); panel.addView(cookies); panel.addView(desktop); panel.addView(ads);
        panel.addView(makeText("الصفحة الرئيسية", 14, Color.WHITE, true));
        panel.addView(home);
        newReceiverDialogBuilder().setTitle("إعدادات المتصفح").setView(panel)
                .setNegativeButton("إلغاء", null).setPositiveButton("حفظ", (d, w) -> {
                    String homepage = home.getText().toString().trim();
                    if (!isHttpUrl(homepage)) homepage = "https://www.google.com";
                    prefs.edit().putBoolean("javascript", javascript.isChecked())
                            .putBoolean("cookies", cookies.isChecked())
                            .putBoolean("desktop", desktop.isChecked())
                            .putBoolean("adblock_enabled", ads.isChecked())
                            .putString("homepage", homepage).apply();
                    if (fallbackWebView != null) {
                        WebSettings settings = fallbackWebView.getSettings();
                        settings.setJavaScriptEnabled(javascript.isChecked());
                        settings.setUserAgentString(desktop.isChecked()
                                ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                                : WebSettings.getDefaultUserAgent(this));
                        CookieManager manager = CookieManager.getInstance();
                        manager.setAcceptCookie(cookies.isChecked());
                        if (android.os.Build.VERSION.SDK_INT >= 21)
                            manager.setAcceptThirdPartyCookies(fallbackWebView, cookies.isChecked());
                        BrowserParitySettings.apply(this, fallbackWebView, isTelevisionDevice());
                        applyBrowserUserAgent(fallbackWebView);
                    }
                    Toast.makeText(this, "تم حفظ الإعدادات؛ أعد تحميل الصفحة لتطبيق كل التغييرات", Toast.LENGTH_LONG).show();
                }).show();
    }

    // In-app download center backed by Android DownloadManager.
    private void showBrowserDownloads() {
        android.app.DownloadManager manager =
                (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        if (manager == null) {
            Toast.makeText(this, "مدير التنزيلات غير متاح على هذا الجهاز", Toast.LENGTH_LONG).show();
            return;
        }
        java.util.ArrayList<Long> ids = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> statuses = new java.util.ArrayList<>();
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        android.database.Cursor cursor = null;
        try {
            cursor = manager.query(new android.app.DownloadManager.Query());
            if (cursor != null) {
                int idCol = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_ID);
                int titleCol = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_TITLE);
                int statusCol = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_STATUS);
                int bytesCol = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                int totalCol = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                int reasonCol = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_REASON);
                while (cursor.moveToNext()) {
                    if (idCol < 0 || statusCol < 0) continue;
                    long id = cursor.getLong(idCol);
                    int status = cursor.getInt(statusCol);
                    String title = titleCol < 0 ? "ملف تم تنزيله" : cursor.getString(titleCol);
                    if (title == null || title.trim().isEmpty()) title = "ملف تم تنزيله";
                    long downloaded = bytesCol < 0 ? 0L : cursor.getLong(bytesCol);
                    long total = totalCol < 0 ? -1L : cursor.getLong(totalCol);
                    String state;
                    if (status == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                        state = "مكتمل";
                    } else if (status == android.app.DownloadManager.STATUS_RUNNING
                            || status == android.app.DownloadManager.STATUS_PENDING
                            || status == android.app.DownloadManager.STATUS_PAUSED) {
                        if (total > 0L) {
                            int percent = (int) Math.min(100L, (downloaded * 100L) / total);
                            state = "جارٍ التنزيل " + percent + "%";
                        } else {
                            state = status == android.app.DownloadManager.STATUS_PAUSED
                                    ? "متوقف مؤقتًا" : "جارٍ التنزيل";
                        }
                    } else {
                        int reason = reasonCol < 0 ? 0 : cursor.getInt(reasonCol);
                        state = "فشل التنزيل" + (reason == 0 ? "" : " (" + reason + ")");
                    }
                    ids.add(id);
                    statuses.add(status);
                    labels.add(title + "\n" + state);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not query browser downloads", e);
        } finally {
            if (cursor != null) cursor.close();
        }
        if (labels.isEmpty()) {
            newReceiverDialogBuilder().setTitle("تنزيلات متصفح أبو عزت")
                    .setMessage("لا توجد تنزيلات حتى الآن")
                    .setPositiveButton("إغلاق", null).show();
            return;
        }
        newReceiverDialogBuilder().setTitle("تنزيلات متصفح أبو عزت")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    long id = ids.get(which);
                    if (statuses.get(which) != android.app.DownloadManager.STATUS_SUCCESSFUL) {
                        Toast.makeText(this, "التنزيل لم يكتمل بعد", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Uri uri = manager.getUriForDownloadedFile(id);
                    if (uri == null) {
                        Toast.makeText(this, "تعذّر الوصول إلى الملف الذي تم تنزيله", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String mime = manager.getMimeTypeForDownloadedFile(id);
                    if (mime == null || mime.trim().isEmpty()) mime = "*/*";
                    android.content.Intent open = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                    open.setDataAndType(uri, mime);
                    open.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(open);
                    } catch (Exception e) {
                        Toast.makeText(this, "لا يوجد تطبيق لفتح هذا النوع من الملفات", Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("مدير التنزيلات", (dialog, which) -> {
                    try {
                        startActivity(new android.content.Intent("android.intent.action.VIEW_DOWNLOADS"));
                    } catch (Exception e) {
                        Toast.makeText(this, "افتح تطبيق الملفات ومجلد Downloads", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("إغلاق", null).show();
    }

    private void showBrowserFindInPage() {
        if (!tvBrowserMode || fallbackWebView == null || fallbackWebView.getVisibility() != View.VISIBLE) {
            Toast.makeText(this, "افتح صفحة ويب أولاً للبحث داخلها", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(8), dp(16), dp(4));
        EditText query = new EditText(this);
        query.setSingleLine(true);
        query.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        query.setTextColor(Color.WHITE);
        query.setHintTextColor(Color.LTGRAY);
        query.setHint("اكتب كلمة للبحث عنها في الصفحة");
        query.setSelectAllOnFocus(true);
        TextView status = makeText("اكتب كلمة ثم اضغط بحث", 13, Color.LTGRAY, false);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button previous = new Button(this);
        previous.setText("السابق");
        Button next = new Button(this);
        next.setText("التالي");
        Button search = new Button(this);
        search.setText("بحث");
        actions.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1f));
        actions.addView(search, new LinearLayout.LayoutParams(0, dp(48), 1f));
        actions.addView(next, new LinearLayout.LayoutParams(0, dp(48), 1f));
        panel.addView(query, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)));
        panel.addView(status, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34)));
        panel.addView(actions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("بحث داخل الصفحة").setView(panel)
                .setNegativeButton("إغلاق", null).create();
        Runnable runSearch = () -> {
            String value = query.getText().toString().trim();
            if (value.isEmpty()) {
                fallbackWebView.clearMatches();
                status.setText("اكتب كلمة للبحث عنها في الصفحة");
                return;
            }
            fallbackWebView.findAllAsync(value);
        };
        fallbackWebView.setFindListener((active, total, done) -> {
            if (done) status.setText(total == 0 ? "لم يتم العثور على نتائج"
                    : "النتيجة " + (active + 1) + " من " + total);
        });
        search.setOnClickListener(v -> runSearch.run());
        next.setOnClickListener(v -> {
            if (query.getText().toString().trim().isEmpty()) runSearch.run();
            else fallbackWebView.findNext(true);
        });
        previous.setOnClickListener(v -> {
            if (query.getText().toString().trim().isEmpty()) runSearch.run();
            else fallbackWebView.findNext(false);
        });
        dialog.setOnDismissListener(d -> {
            if (fallbackWebView != null) {
                fallbackWebView.clearMatches();
                fallbackWebView.setFindListener(null);
            }
        });
        dialog.setOnShowListener(d -> query.requestFocus());
        dialog.show();
    }

    private void showBrowserMenu() {
        if (browserMenuButton == null) {
            showBrowserMenuFallback();
            return;
        }
        android.widget.PopupMenu popup = new android.widget.PopupMenu(this, browserMenuButton, Gravity.END);
        String[] options = {
                "⬇ مدير التنزيلات", "⟳ تحديث الصفحة", "🕘 سجل التصفح",
                "⭐ المواقع المحفوظة", "⭐ حفظ الصفحة الحالية",
                "🔎 بحث داخل الصفحة", "⚙ إعدادات المتصفح",
                "🔗 مشاركة رابط الصفحة", "📋 نسخ رابط الصفحة", "🌐 فتح في متصفح خارجي",
                "⟳ تحديث بدون كاش", "■ إيقاف تحميل الصفحة",
                "＋ تكبير الصفحة", "－ تصغير الصفحة",
                "🖥 التبديل بين الهاتف وسطح المكتب",
                "🧹 مسح كاش المتصفح فقط", "🗑 مسح سجل التصفح",
                "⚠ مسح كل بيانات المواقع وتسجيلات الدخول",
                "🧭 اختيار User-Agent للمتصفح", "🎯 لوحة التقاط الوسائط", "🎥 User-Agent مخصص لـ TikTok LIVE"
        };
        for (int i = 0; i < options.length; i++) popup.getMenu().add(0, i, i, options[i]);
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0: showBrowserDownloads(); return true;
                case 1: if (fallbackWebView != null) fallbackWebView.reload(); return true;
                case 2: showBrowserHistory(); return true;
                case 3: showBrowserStartPage(); refreshBrowserBookmarks(); return true;
                case 4: saveCurrentBrowserPage(); return true;
                case 5: showBrowserFindInPage(); return true;
                case 6: showBrowserSettings(); return true;
                case 7: shareCurrentBrowserPage(); return true;
                case 8: copyCurrentBrowserPage(); return true;
                case 9: openCurrentBrowserPageExternally(); return true;
                case 10: reloadBrowserWithoutCache(); return true;
                case 11:
                    if (fallbackWebView != null) fallbackWebView.stopLoading();
                    if (browserProgress != null) browserProgress.setVisibility(View.GONE);
                    browserTabProgress = 100;
                    updateBrowserNavigationControls();
                    refreshBrowserTabStrip();
                    Toast.makeText(this, "تم إيقاف التحميل", Toast.LENGTH_SHORT).show();
                    return true;
                case 12: if (fallbackWebView != null) fallbackWebView.zoomIn(); return true;
                case 13: if (fallbackWebView != null) fallbackWebView.zoomOut(); return true;
                case 14: toggleBrowserDesktopMode(); return true;
                case 15: clearBrowserMemoryCache(); return true;
                case 16:
                    getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit()
                            .putString("history", "[]").apply();
                    Toast.makeText(this, "تم مسح سجل التصفح فقط؛ تسجيلات الدخول محفوظة", Toast.LENGTH_SHORT).show();
                    return true;
                case 17: confirmClearAllBrowserData(); return true;
                case 18: showBrowserUserAgentDialog(); return true;
                case 19: showBrowserCapturePanel(); return true;
                case 20: showTikTokLiveBrowserUserAgentDialog(); return true;
                default: return false;
            }
        });
        popup.show();
    }

    private void showBrowserMenuFallback() {
        String[] options = {
                "⬇ مدير التنزيلات", "⟳ تحديث الصفحة", "🕘 سجل التصفح",
                "⭐ المواقع المحفوظة", "⭐ حفظ الصفحة الحالية",
                "🔎 بحث داخل الصفحة", "⚙ إعدادات المتصفح",
                "🔗 مشاركة رابط الصفحة", "📋 نسخ رابط الصفحة", "🌐 فتح في متصفح خارجي",
                "⟳ تحديث بدون كاش", "■ إيقاف تحميل الصفحة",
                "＋ تكبير الصفحة", "－ تصغير الصفحة",
                "🖥 التبديل بين الهاتف وسطح المكتب",
                "🧹 مسح كاش المتصفح فقط", "🗑 مسح سجل التصفح",
                "⚠ مسح كل بيانات المواقع وتسجيلات الدخول",
                "🧭 اختيار User-Agent للمتصفح", "🎯 لوحة التقاط الوسائط", "🎥 User-Agent مخصص لـ TikTok LIVE"
        };
        newReceiverDialogBuilder().setTitle("قائمة المتصفح").setItems(options, (d, which) -> {
            switch (which) {
                case 0: showBrowserDownloads(); break;
                case 1: if (fallbackWebView != null) fallbackWebView.reload(); break;
                case 2: showBrowserHistory(); break;
                case 3: showBrowserStartPage(); refreshBrowserBookmarks(); break;
                case 4: saveCurrentBrowserPage(); break;
                case 5: showBrowserFindInPage(); break;
                case 6: showBrowserSettings(); break;
                case 7: shareCurrentBrowserPage(); break;
                case 8: copyCurrentBrowserPage(); break;
                case 9: openCurrentBrowserPageExternally(); break;
                case 10: reloadBrowserWithoutCache(); break;
                case 11: if (fallbackWebView != null) fallbackWebView.stopLoading(); break;
                case 12: if (fallbackWebView != null) fallbackWebView.zoomIn(); break;
                case 13: if (fallbackWebView != null) fallbackWebView.zoomOut(); break;
                case 14: toggleBrowserDesktopMode(); break;
                case 15: clearBrowserMemoryCache(); break;
                case 16:
                    getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit().putString("history", "[]").apply();
                    Toast.makeText(this, "تم مسح سجل التصفح فقط؛ تسجيلات الدخول محفوظة", Toast.LENGTH_SHORT).show();
                    break;
                case 17: confirmClearAllBrowserData(); break;
                case 18: showBrowserUserAgentDialog(); break;
                case 19: showBrowserCapturePanel(); break;
                case 20: showTikTokLiveBrowserUserAgentDialog(); break;
            }
        }).show();
    }

    private String currentBrowserPageUrl() {
        String url = fallbackWebView == null ? "" : fallbackWebView.getUrl();
        return isHttpUrl(url) ? url : "";
    }

    private void shareCurrentBrowserPage() {
        String url = currentBrowserPageUrl();
        if (url.isEmpty()) {
            Toast.makeText(this, "افتح صفحة أولاً", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = fallbackWebView.getTitle();
        android.content.Intent share = new android.content.Intent(android.content.Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(android.content.Intent.EXTRA_TEXT,
                (title == null || title.trim().isEmpty() ? "" : title + "\n") + url);
        startActivity(android.content.Intent.createChooser(share, "مشاركة الصفحة"));
    }

    private void copyCurrentBrowserPage() {
        String url = currentBrowserPageUrl();
        if (url.isEmpty()) {
            Toast.makeText(this, "افتح صفحة أولاً", Toast.LENGTH_SHORT).show();
            return;
        }
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Page URL", url));
            Toast.makeText(this, "تم نسخ الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    private void openCurrentBrowserPageExternally() {
        String url = currentBrowserPageUrl();
        if (url.isEmpty()) {
            Toast.makeText(this, "افتح صفحة أولاً", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "لا يوجد متصفح خارجي متاح", Toast.LENGTH_SHORT).show();
        }
    }

    private void reloadBrowserWithoutCache() {
        String url = currentBrowserPageUrl();
        if (url.isEmpty() || fallbackWebView == null) return;
        java.util.HashMap<String, String> headers = new java.util.HashMap<>();
        headers.put("Cache-Control", "no-cache");
        headers.put("Pragma", "no-cache");
        applyBrowserUserAgentForUrl(fallbackWebView, url);
        fallbackWebView.loadUrl(url, headers);
    }

    private String getConfiguredBrowserUserAgent() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        String custom = prefs.getString("browser_user_agent", "").trim();
        if (!custom.isEmpty()) return custom;
        if (prefs.getBoolean("desktop", false)) {
            return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
        }
        String system = WebSettings.getDefaultUserAgent(this);
        return system == null || system.trim().isEmpty()
                ? "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
                : system;
    }

    private void applyBrowserUserAgent(WebView target) {
        if (target == null) return;
        try {
            target.getSettings().setUserAgentString(getConfiguredBrowserUserAgent());
        } catch (Exception e) {
            Log.w(TAG, "Could not apply browser User-Agent", e);
        }
    }

    // TikTok LIVE has an isolated identity: changing the general browser UA never overwrites it.
    private boolean isDramaLiveBrowserPage(String value) {
        if (!isHttpUrl(value)) return false;
        try {
            String host = Uri.parse(value).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("dramalive.cc") || host.endsWith(".dramalive.cc");
        } catch (Exception ignored) { return false; }
    }

    private boolean isTikTokLiveBrowserPage(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            String path = uri.getPath();
            if (host == null || path == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            path = path.toLowerCase(Locale.ROOT);
            return (host.equals("tiktok.com") || host.endsWith(".tiktok.com"))
                    && path.matches(".*/live(?:/.*)?$");
        } catch (Exception ignored) {
            return false;
        }
    }

    private String getTikTokLiveBrowserUserAgent() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        String saved = prefs.getString("tiktok_live_user_agent", "").trim();
        if (saved.length() >= 20 && saved.length() <= 1024
                && saved.indexOf('\r') < 0 && saved.indexOf('\n') < 0) return saved;
        String system = WebSettings.getDefaultUserAgent(this);
        if (system == null || system.trim().isEmpty()) {
            return "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
        }
        return system.replaceAll(";\\s*wv", "").replace("Version/4.0 ", "").trim();
    }

    private void applyBrowserUserAgentForUrl(WebView target, String url) {
        if (target == null) return;
        try {
            String value = isTikTokLiveBrowserPage(url)
                    ? getTikTokLiveBrowserUserAgent() : getConfiguredBrowserUserAgent();
            target.getSettings().setUserAgentString(value);
        } catch (Exception e) {
            Log.w(TAG, "Could not apply page-specific browser User-Agent", e);
        }
    }

    private void showTikTokLiveBrowserUserAgentDialog() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        String system = WebSettings.getDefaultUserAgent(this);
        if (system == null || system.trim().isEmpty()) system = getConfiguredBrowserUserAgent();
        system = system.replaceAll(";\\s*wv", "").replace("Version/4.0 ", "").trim();
        final String[] labels = {
                "تلقائي (WebView بدون علامة التطبيق)",
                "Chrome Android",
                "Chrome Windows",
                "Chrome macOS",
                "Safari iPhone",
                "User-Agent مخصص",
                "إعادة ضبط إلى التلقائي"
        };
        final String[] values = {
                system,
                "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
                "",
                ""
        };
        String current = prefs.getString("tiktok_live_user_agent", "").trim();
        int selected = 0;
        for (int i = 0; i < values.length - 1; i++) {
            if (!values[i].isEmpty() && values[i].equals(current)) selected = i;
        }
        if (!current.isEmpty() && selected == 0 && !current.equals(values[0])) selected = 5;
        newReceiverDialogBuilder().setTitle("User-Agent الخاص بـ TikTok LIVE")
                .setMessage("إعداد مستقل لصفحات البث المباشر فقط. لن يغيّر هوية المواقع الأخرى أو يمسح تسجيلات الدخول.")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (which == 5) {
                        EditText input = new EditText(this);
                        input.setSingleLine(false);
                        input.setMinLines(2);
                        input.setText(current);
                        input.setHint("الصق User-Agent الخاص بالبث المباشر");
                        newReceiverDialogBuilder().setTitle("User-Agent مخصص لـ TikTok LIVE")
                                .setView(input).setNegativeButton("إلغاء", null)
                                .setPositiveButton("حفظ", (d, w) -> {
                                    String value = input.getText().toString().trim();
                                    if (value.length() < 20 || value.length() > 1024
                                            || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
                                        Toast.makeText(this, "User-Agent غير صالح؛ استخدم 20 إلى 1024 حرفاً في سطر واحد", Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    prefs.edit().putString("tiktok_live_user_agent", value).apply();
                                    reloadTikTokLivePageIfActive();
                                    Toast.makeText(this, "تم حفظ User-Agent الخاص بـ TikTok LIVE", Toast.LENGTH_SHORT).show();
                                }).show();
                    } else if (which == 6) {
                        prefs.edit().remove("tiktok_live_user_agent").apply();
                        dialog.dismiss();
                        reloadTikTokLivePageIfActive();
                        Toast.makeText(this, "عاد TikTok LIVE إلى User-Agent التلقائي", Toast.LENGTH_SHORT).show();
                    } else {
                        prefs.edit().putString("tiktok_live_user_agent", values[which]).apply();
                        dialog.dismiss();
                        reloadTikTokLivePageIfActive();
                        Toast.makeText(this, "تم تطبيق: " + labels[which], Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("إغلاق", null).show();
    }

    private void reloadTikTokLivePageIfActive() {
        if (fallbackWebView == null) return;
        String url = fallbackWebView.getUrl();
        if (!isTikTokLiveBrowserPage(url)) {
            Toast.makeText(this, "سيُستخدم الإعداد عند فتح صفحة TikTok LIVE التالية", Toast.LENGTH_SHORT).show();
            return;
        }
        applyBrowserUserAgentForUrl(fallbackWebView, url);
        fallbackWebView.reload();
    }

    private void showBrowserUserAgentDialog() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        final String[] labels = {
                "تلقائي حسب وضع الهاتف / سطح المكتب",
                "Chrome Android",
                "Chrome Windows",
                "Chrome macOS",
                "Safari iPhone",
                "User-Agent مخصص"
        };
        final String[] values = {
                "",
                "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
                ""
        };
        String current = prefs.getString("browser_user_agent", "").trim();
        int selected = 0;
        for (int i = 1; i < values.length - 1; i++) {
            if (values[i].equals(current)) selected = i;
        }
        if (!current.isEmpty() && selected == 0) selected = values.length - 1;
        newReceiverDialogBuilder().setTitle("وكيل المستخدم (User-Agent)")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (which == labels.length - 1) {
                        EditText input = new EditText(this);
                        input.setSingleLine(false);
                        input.setMinLines(2);
                        input.setText(current);
                        input.setHint("الصق User-Agent المخصص هنا");
                        newReceiverDialogBuilder().setTitle("User-Agent مخصص")
                                .setMessage("سيتم حفظه لهذا المتصفح فقط، ولن تُحذف ملفات الدخول أو الكوكيز.")
                                .setView(input).setNegativeButton("إلغاء", null)
                                .setPositiveButton("حفظ", (d, w) -> {
                                    String value = input.getText().toString().trim();
                                    if (value.length() < 20 || value.length() > 1024
                                            || value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
                                        Toast.makeText(this, "User-Agent غير صالح؛ يجب أن يكون بين 20 و1024 حرفاً وفي سطر واحد", Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    prefs.edit().putString("browser_user_agent", value).apply();
                                    applyBrowserUserAgent(fallbackWebView);
                                    if (fallbackWebView != null && isHttpUrl(fallbackWebView.getUrl())) fallbackWebView.reload();
                                    Toast.makeText(this, "تم حفظ User-Agent المخصص", Toast.LENGTH_SHORT).show();
                                }).show();
                    } else {
                        prefs.edit().putString("browser_user_agent", values[which]).apply();
                        applyBrowserUserAgent(fallbackWebView);
                        if (fallbackWebView != null && isHttpUrl(fallbackWebView.getUrl())) fallbackWebView.reload();
                        dialog.dismiss();
                        Toast.makeText(this, "تم تطبيق: " + labels[which], Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("إغلاق", null).show();
    }

    private void toggleBrowserDesktopMode() {
        SharedPreferences prefs = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE);
        boolean next = !prefs.getBoolean("desktop", false);
        prefs.edit().putBoolean("desktop", next).apply();
        if (fallbackWebView != null) {
            BrowserParitySettings.apply(this, fallbackWebView, isTelevisionDevice());
            applyBrowserUserAgent(fallbackWebView);
            String url = currentBrowserPageUrl();
            if (!url.isEmpty()) fallbackWebView.reload();
        }
        Toast.makeText(this, next ? "تم تفعيل وضع سطح المكتب" : "تم تفعيل وضع الهاتف",
                Toast.LENGTH_SHORT).show();
    }

    private void clearBrowserMemoryCache() {
        if (fallbackWebView != null) BrowserParitySettings.clearMemoryCache(fallbackWebView);
        Toast.makeText(this, "تم مسح كاش الصفحات فقط؛ الكوكيز وتسجيلات الدخول محفوظة",
                Toast.LENGTH_LONG).show();
    }

    private void confirmClearAllBrowserData() {
        newReceiverDialogBuilder().setTitle("مسح كل بيانات المواقع")
                .setMessage("سيتم حذف الكوكيز وتسجيلات الدخول وذاكرة المواقع. لن يتم ذلك إلا بعد تأكيدك.")
                .setPositiveButton("مسح كل البيانات", (dialog, w) -> {
                    getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).edit()
                            .putString("history", "[]").apply();
                    if (fallbackWebView != null) fallbackWebView.clearCache(true);
                    CookieManager.getInstance().removeAllCookies(null);
                    CookieManager.getInstance().flush();
                    Toast.makeText(this, "تم مسح بيانات المواقع", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("احتفاظ بالبيانات", null).show();
    }

    private void navigateBrowserAddress() {
        if (browserAddress == null || fallbackWebView == null) return;
        String target = browserAddress.getText().toString().trim()
                .replaceAll("[\\r\\n\\t]", "");
        if (target.length() > 4096) {
            browserAddress.setError("الرابط طويل جداً");
            return;
        }
        if (target.isEmpty()) return;
        if (target.length() > 2048) {
            browserAddress.setError("عنوان الموقع أطول من المسموح");
            return;
        }
        if (!target.matches("(?i)^https?://.*")) {
            target = (target.contains(" ") || !target.contains("."))
                    ? "https://www.google.com/search?q=" + Uri.encode(target)
                    : "https://" + target;
        }
        if (!isHttpUrl(target)) {
            browserAddress.setError("اكتب عنوان موقع يبدأ بـ http أو https");
            Toast.makeText(this, "اكتب عنوان موقع صحيح", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingBrowserUrl = target;
        browserAddress.setError(null);
        if (browserTabUrls.isEmpty()) {
            browserTabUrls.add(target);
            browserTabIndex = 0;
        } else if (browserTabIndex >= 0 && browserTabIndex < browserTabUrls.size()) {
            browserTabUrls.set(browserTabIndex, target);
        }
        persistBrowserTabs();
        refreshBrowserTabStrip();
        browserAddress.setText(target);
        updateBrowserAddressChrome();
        applyBrowserUserAgentForUrl(fallbackWebView, target);
        fallbackWebView.loadUrl(target);
        browserAddress.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(browserAddress.getWindowToken(), 0);
        if (browserHomePanel != null) browserHomePanel.setVisibility(View.GONE);
        fallbackWebView.setVisibility(View.VISIBLE);
        fallbackWebView.requestFocus();
    }

    private void showWebFallback(String pageUrl) {
        if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
        if (!isHttpUrl(pageUrl)) {
            showWelcome();
            Toast.makeText(this, "الرابط غير صالح للتشغيل", Toast.LENGTH_LONG).show();
            return;
        }
        fallbackStreamCaptured = false;
        fallbackPageUrl = pageUrl;
        stopCurrentPlayer();
        hideImage();
        hideHomeArtworkForMedia();
        welcomeBackground.setVisibility(View.GONE);
        if (welcomePortraitFrame != null) welcomePortraitFrame.setVisibility(View.GONE);
        if (welcomeGreetingOverlay != null) welcomeGreetingOverlay.setVisibility(View.GONE);
        welcomeScreen.setVisibility(View.GONE);
        connectionCard.setVisibility(View.GONE);
        playerView.setVisibility(View.GONE);

        if (fallbackWebView == null) {
            fallbackWebView = new WebView(this);
            fallbackWebView.setBackgroundColor(Color.BLACK);
            fallbackWebView.setClickable(true);
            fallbackWebView.setFocusable(true);
            fallbackWebView.setFocusableInTouchMode(true);
            // Keep native taps, scrolling, long-press, and text selection available.
            // Returning false lets WebView handle the complete touch gesture itself.
            fallbackWebView.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                    view.requestFocus();
                    if (browserAddress != null) browserAddress.clearFocus();
                }
                // Never consume mouse/touch input; let Chromium handle click, drag,
                // text selection, wheel scrolling and long-press natively.
                return false;
            });
            fallbackWebView.setOnHoverListener((view, event) -> {
                if (event.getActionMasked() == android.view.MotionEvent.ACTION_HOVER_MOVE
                        || event.getActionMasked() == android.view.MotionEvent.ACTION_HOVER_ENTER) {
                    revealBrowserToolbar();
                    if (android.os.Build.VERSION.SDK_INT >= 24
                            && event.getToolType(0) == android.view.MotionEvent.TOOL_TYPE_MOUSE) {
                        view.setPointerIcon(android.view.PointerIcon.getSystemIcon(
                                MainActivity.this, android.view.PointerIcon.TYPE_ARROW));
                    }
                }
                // Returning false is essential: WebView must receive the hover event.
                return false;
            });
            WebSettings settings = fallbackWebView.getSettings();
            fallbackWebView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                settings.setSafeBrowsingEnabled(true);
            }
            settings.setJavaScriptEnabled(getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                    .getBoolean("javascript", true));
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            }
            settings.setGeolocationEnabled(false);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN) {
                settings.setAllowFileAccessFromFileURLs(false);
                settings.setAllowUniversalAccessFromFileURLs(false);
            }
            settings.setDomStorageEnabled(true);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setLoadsImagesAutomatically(true);
            // Use a responsive mobile layout on phones by default. Desktop mode is
            // retained when explicitly enabled in browser settings, and remains the
            // default on Android TV where D-pad navigation needs desktop-sized pages.
            boolean desktopLayout = isTelevisionDevice()
                    || getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                            .getBoolean("desktop", false);
            settings.setUseWideViewPort(desktopLayout);
            // Keep TV pages at native viewport scale; overview mode plus a 75% initial
            // scale made both sites and HTML5 video appear smaller than the display.
            settings.setLoadWithOverviewMode(false);
            settings.setUserAgentString(desktopLayout
                    ? "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                    : WebSettings.getDefaultUserAgent(this));
            settings.setTextZoom(isTelevisionDevice() ? 85 : 100);
            fallbackWebView.setInitialScale(0);
            settings.setSupportZoom(true);
            settings.setBuiltInZoomControls(true);
            settings.setDisplayZoomControls(false);
            settings.setJavaScriptCanOpenWindowsAutomatically(false); // لا تسمح بفتح نافذة تلقائيًا دون نقرة المستخدم
            settings.setSupportMultipleWindows(true);
            // Apply the shared Cast-compatible profile after the legacy defaults.
            BrowserParitySettings.apply(this, fallbackWebView, isTelevisionDevice());
            applyBrowserUserAgent(fallbackWebView);
            fallbackWebView.addJavascriptInterface(new ReceiverBrowserCaptureBridge(fallbackWebView), "AboEzzatBridge");
            CookieManager.getInstance().setAcceptCookie(getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                    .getBoolean("cookies", true));
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                CookieManager.getInstance().setAcceptThirdPartyCookies(fallbackWebView,
                        getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).getBoolean("cookies", true));
            }
            fallbackWebView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                    Uri uri = request == null ? null : request.getUrl();
                    if (uri == null) return true;
                    boolean gesture = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N
                            && request.hasGesture();
                    return handleBrowserNavigationRequest(view, uri.toString(), gesture);
                }

                @Override
                @SuppressWarnings("deprecation")
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    return handleBrowserNavigationRequest(view, url, true);
                }

                @Override
                public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                    super.doUpdateVisitedHistory(view, url, isReload);
                    if (view == fallbackWebView && isHttpUrl(url)) {
                        rememberBrowserVisit(url);
                        saveCurrentBrowserTabUrl();
                        updateBrowserAddressChrome();
                        updateBrowserNavigationControls();
                        refreshBrowserTabStrip();
                    }
                }

                @Override
                public android.webkit.WebResourceResponse shouldInterceptRequest(
                        WebView view, android.webkit.WebResourceRequest request) {
                    String candidate = request == null || request.getUrl() == null
                            ? "" : request.getUrl().toString();
                    // A page can expose its real media only after JavaScript/player
                    // startup. Watch subresource requests as well as static page HTML.
                    // Never intercept or replay the page URL itself.
                    if (!candidate.isEmpty()
                            && getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE).getBoolean("adblock_enabled", true)
                            && isKnownBrowserAdRequest(candidate)) {
                        return new android.webkit.WebResourceResponse("text/plain", "UTF-8",
                                new java.io.ByteArrayInputStream(new byte[0]));
                    }
                    boolean sharedMediaCandidate = sharedBrowserCaptureMode
                            && (isBrowserCaptureVideoCandidate(candidate)
                                || isBrowserCaptureAudioCandidate(candidate)
                                || isAudioOnlyBrowserRequest(candidate, request));
                    boolean playbackVideoCandidate = !sharedBrowserCaptureMode
                            && isBrowserCaptureVideoCandidate(candidate)
                            && !isAudioOnlyBrowserRequest(candidate, request);
                    if (!candidate.isEmpty() && (sharedMediaCandidate || playbackVideoCandidate)
                            && !isImageUrl(candidate) && (!tvBrowserMode || sharedBrowserCaptureMode)
                            && !candidate.equals(fallbackPageUrl)
                            && (!fallbackStreamCaptured || sharedBrowserCaptureMode)) {
                        final boolean forSharedDownload = sharedBrowserCaptureMode;
                        final java.util.Map<String, String> capturedHeaders = new java.util.LinkedHashMap<>();
                        try {
                            java.util.Map<String, String> requestHeaders = request == null
                                    ? null : request.getRequestHeaders();
                            if (requestHeaders != null) {
                                for (java.util.Map.Entry<String, String> entry : requestHeaders.entrySet()) {
                                    String key = entry.getKey();
                                    String value = entry.getValue();
                                    if (key != null && value != null && value.length() <= 8192
                                            && !value.contains("\r") && !value.contains("\n")) {
                                        String lower = key.toLowerCase(Locale.ROOT);
                                        if ("user-agent".equals(lower) || "referer".equals(lower)
                                                || "origin".equals(lower) || "accept".equals(lower)
                                                || "accept-language".equals(lower) || "cookie".equals(lower)) {
                                            capturedHeaders.put(key, value);
                                        }
                                    }
                                }
                            }
                        } catch (Exception ignored) { }
                        if (!capturedHeaders.containsKey("Referer")
                                && !capturedHeaders.containsKey("referer")) {
                            String activeFrame = isDramaLiveBrowserPage(fallbackPageUrl)
                                    && isHttpUrl(lastSharedBrowserActiveFrameUrl)
                                    ? lastSharedBrowserActiveFrameUrl : fallbackPageUrl;
                            capturedHeaders.put("Referer", activeFrame);
                        }
                        if (forSharedDownload) {
                            queueSharedBrowserMediaCandidate(candidate, capturedHeaders);
                        } else {
                            runOnUiThread(() -> {
                                if (fallbackWebView == null
                                        || fallbackWebView.getVisibility() != View.VISIBLE
                                        || !isDirectStreamUrl(candidate) || fallbackStreamCaptured) return;
                                fallbackStreamCaptured = true;
                                Log.i(TAG, "Captured public media request from fallback page");
                                extractionStatus = "stream_captured";
                                persistExtractionState();
                                playContent(candidate, null);
                            });
                        }
                    }
                    return super.shouldInterceptRequest(view, request);
                }

                @Override
                public void onReceivedError(WebView view, android.webkit.WebResourceRequest request,
                        android.webkit.WebResourceError error) {
                    super.onReceivedError(view, request, error);
                    if (view != fallbackWebView || request == null || !request.isForMainFrame()) return;
                    String failedUrl = request.getUrl() == null ? "" : request.getUrl().toString();
                    String activeUrl = view.getUrl();
                    if (!failedUrl.isEmpty() && activeUrl != null && !failedUrl.equals(activeUrl)) return;
                    browserTabProgress = 100;
                    updateBrowserNavigationControls();
                    if (browserProgress != null) {
                        browserProgress.setContentDescription("فشل تحميل الصفحة");
                        browserProgress.setVisibility(View.GONE);
                    }
                    if (browserAddress != null && !browserAddress.hasFocus()) {
                        browserAddress.setError("تعذر تحميل الصفحة");
                    }
                    String description = error == null ? "" : String.valueOf(error.getDescription());
                    Log.w(TAG, "Main browser page load failed: " + failedUrl + " (" + description + ")");
                    Toast.makeText(MainActivity.this, "تعذر تحميل الصفحة. تحقق من الاتصال أو أعد المحاولة.",
                            Toast.LENGTH_LONG).show();
                }

                @Override
                public void onReceivedHttpError(WebView view, android.webkit.WebResourceRequest request,
                        android.webkit.WebResourceResponse response) {
                    super.onReceivedHttpError(view, request, response);
                    if (view != fallbackWebView || request == null || !request.isForMainFrame()
                            || response == null || response.getStatusCode() < 400) return;
                    String failedUrl = request.getUrl() == null ? "" : request.getUrl().toString();
                    String activeUrl = view.getUrl();
                    if (!failedUrl.isEmpty() && activeUrl != null && !failedUrl.equals(activeUrl)) return;
                    Log.w(TAG, "Main browser HTTP error " + response.getStatusCode() + ": " + failedUrl);
                    browserTabProgress = 100;
                    updateBrowserNavigationControls();
                    if (browserProgress != null) {
                        browserProgress.setContentDescription("استجاب الموقع بخطأ HTTP " + response.getStatusCode());
                        browserProgress.setVisibility(View.GONE);
                    }
                }

                @Override
                public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler,
                        android.net.http.SslError error) {
                    // Never let the browser bypass certificate validation, even after a user prompt.
                    handler.cancel();
                    browserTabProgress = 100;
                    runOnUiThread(() -> {
                        if (browserProgress != null) {
                            browserProgress.setContentDescription("تم رفض شهادة أمان الموقع");
                            browserProgress.setVisibility(View.GONE);
                        }
                        updateBrowserNavigationControls();
                        Toast.makeText(MainActivity.this,
                                "تم إيقاف الاتصال: شهادة أمان الموقع غير موثوقة", Toast.LENGTH_LONG).show();
                    });
                }

                @Override
                public void onSafeBrowsingHit(WebView view, android.webkit.WebResourceRequest request,
                        int threatType, android.webkit.SafeBrowsingResponse response) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                        response.backToSafety(true);
                        browserTabProgress = 100;
                        runOnUiThread(() -> {
                            if (browserProgress != null) {
                                browserProgress.setContentDescription("تم حظر الصفحة بواسطة التصفح الآمن");
                                browserProgress.setVisibility(View.GONE);
                            }
                            updateBrowserNavigationControls();
                            Toast.makeText(MainActivity.this,
                                    "تم حظر موقع تحذر منه ميزة التصفح الآمن", Toast.LENGTH_LONG).show();
                        });
                    }
                }

                @Override
                public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                    // Never keep a WebView whose renderer Android has already killed.
                    // Keep the failed URL so the user can retry from the optional browser shortcut.
                    String failedUrl = fallbackPageUrl;
                    Log.e(TAG, "Fallback browser renderer exited; didCrash="
                            + (detail != null && detail.didCrash()));
                    if (fallbackWebView == view) fallbackWebView = null;
                    fallbackStreamCaptured = false;
                    if (failedUrl != null && isHttpUrl(failedUrl)) pendingBrowserUrl = failedUrl;
                    runOnUiThread(() -> {
                        if (webFullscreenView != null) closeWebFullscreen();
                        if (!isFinishing()) {
                            showWelcome();
                            Toast.makeText(MainActivity.this,
                                    "أندرويد أوقف محرك صفحة الويب. رجّعنا الشاشة الرئيسية؛ اضغط المتصفح لإعادة المحاولة.",
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                    try { view.destroy(); } catch (Exception ignored) { }
                    return true;
                }

                @Override
                public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                    super.onPageStarted(view, url, favicon);
                    if (view == fallbackWebView) {
                        boolean tikTokLivePage = isTikTokLiveBrowserPage(url);
                        if (receiverTikTokLiveAutoCaptureMode && !tikTokLivePage) {
                            receiverTikTokLiveAutoCaptureMode = false;
                            sharedBrowserCaptureMode = false;
                            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
                            synchronized (sharedBrowserCaptureLock) {
                                sharedBrowserCaptureCandidates.clear();
                            }
                            lastSharedBrowserActiveFrameUrl = "";
                            lastSharedBrowserAudioUrl = null;
                            lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
                            updateBrowserMediaButton();
                        }
                        if (tikTokLivePage && !sharedBrowserCaptureMode) {
                            sharedBrowserCaptureMode = true;
                            receiverTikTokLiveAutoCaptureMode = true;
                        }
                    }
                    if (view == fallbackWebView && sharedBrowserCaptureMode) {
                        fallbackPageUrl = url == null ? "" : url;
                        lastSharedBrowserActiveFrameUrl = "";
                        synchronized (sharedBrowserCaptureLock) {
                            sharedBrowserCaptureCandidates.clear();
                        }
                        lastSharedBrowserAudioUrl = null;
                        lastSharedBrowserVideoOptions = new java.util.ArrayList<>();
                        lastSharedBrowserTitle = "";
                        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
                    }
                    if (view == fallbackWebView) {
                        if (isHttpUrl(url)) {
                            fallbackPageUrl = url;
                            if (browserAddress != null && !browserAddress.hasFocus()) {
                                browserAddress.setText(url);
                                browserAddress.setError(null);
                            }
                        }
                        browserTabProgress = 0;
                        if (browserProgress != null) {
                            browserProgress.setProgress(0);
                            browserProgress.setContentDescription("بدء تحميل الصفحة: 0%");
                            browserProgress.setVisibility(View.VISIBLE);
                        }
                        updateBrowserNavigationControls();
                        updateBrowserAddressChrome();
                        refreshBrowserTabStrip();
                    }
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    // Use the live URL rather than the callback URL: WebView can deliver
                    // a late finish callback after a fast redirect or SPA transition.
                    String finishedUrl = view == null ? null : view.getUrl();
                    if (view == fallbackWebView && sharedBrowserCaptureMode) injectReceiverBrowserCapture(view);
                    if (view == fallbackWebView && isTikTokLiveBrowserPage(finishedUrl)) {
                        injectReceiverTikTokLiveAutoplay(view);
                    }
                    // Match Cast browser protections in both phone and TV browser modes.
                    // The injectors are page-aware and leave normal page content untouched.
                    if (view == fallbackWebView && isHttpUrl(finishedUrl)) {
                        injectReceiverYouTubeAdSkip(view);
                        injectReceiverPopupAndOverlayBlocker(view);
                        injectReceiverXRouteTracker(view);
                        if (sharedBrowserCaptureMode && isXBrowserPage(finishedUrl)) {
                            extractReceiverXViaSyndication(finishedUrl);
                        }
                    }
                    if (view == fallbackWebView) {
                        // A delayed onPageFinished callback may belong to an older
                        // navigation. Always synchronize chrome from WebView's live URL.
                        String currentUrl = finishedUrl;
                        if (isHttpUrl(currentUrl)) {
                            fallbackPageUrl = currentUrl;
                            if (browserTabUrls.isEmpty()) {
                                browserTabUrls.add(currentUrl);
                                browserTabIndex = 0;
                            } else if (browserTabIndex >= 0 && browserTabIndex < browserTabUrls.size()) {
                                browserTabUrls.set(browserTabIndex, currentUrl);
                            }
                            persistBrowserTabs();
                            rememberBrowserVisit(currentUrl);
                            if (browserAddress != null && !browserAddress.hasFocus()) {
                                browserAddress.setText(currentUrl);
                                browserAddress.setError(null);
                                updateBrowserAddressChrome();
                                browserAddress.setSelection(browserAddress.getText().length());
                            }
                        }
                        browserTabProgress = 100;
                        updateBrowserNavigationControls();
                        refreshBrowserTabStrip();
                        // The progress bar belongs to the TV toolbar; phone mode
                        // uses the compact tab progress state above.
                        if (browserProgress != null) {
                            browserProgress.setProgress(100);
                            browserProgress.setContentDescription("اكتمل تحميل الصفحة");
                            browserProgress.setVisibility(View.GONE);
                        }
                    }
                    // Some sites ship desktop-only layouts without a viewport meta tag.
                    // Apply a conservative TV fit without changing the page's login/session.
                    if (view == fallbackWebView && isHttpUrl(finishedUrl)
                            && finishedUrl.equals(fallbackPageUrl)) {
                        // Only supply a viewport when the site omitted one. Do not force
                        // desktop pages into an artificial 80% zoom or clamp their layout.
                        String fitScript = "(function(){try{"
                                + "var h=document.head||document.getElementsByTagName('head')[0];"
                                + "if(h&&!document.querySelector('meta[name=viewport]')){"
                                + "var m=document.createElement('meta');m.name='viewport';"
                                + "m.content='width=device-width,initial-scale=1,maximum-scale=3,user-scalable=yes';"
                                + "h.appendChild(m);}"
                                + "}catch(e){}})();";
                        view.evaluateJavascript(fitScript, null);
                    }
                    if (tvBrowserMode && view == fallbackWebView) {
                        if (isTelevisionDevice()) {
                            view.evaluateJavascript(getTvRemoteNavigationScript(), null);
                            // TV pages receive D-pad focus navigation only in TV mode.
                            if (browserAddress != null) browserAddress.clearFocus();
                            view.setFocusable(true);
                            view.setFocusableInTouchMode(true);
                            view.requestFocus();
                        } else {
                            // Phone mode must never inherit the TV's yellow focus frame.
                            view.evaluateJavascript("(function(){"
                                    + "var s=document.getElementById('abo-ezzat-tv-focus-style');if(s)s.remove();"
                                    + "var r=document.getElementById('abo-ezzat-tv-focus-ring');if(r)r.remove();"
                                    + "document.querySelectorAll('.abo-ezzat-remote-focus').forEach(function(e){e.classList.remove('abo-ezzat-remote-focus');});"
                                    + "})();", null);
                            view.setFocusable(true);
                            view.setFocusableInTouchMode(true);
                        }
                    }
                }
            });
            fallbackWebView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
                if (!isHttpUrl(url) || isKnownBrowserAdRequest(url)) {
                    Toast.makeText(MainActivity.this, "تم رفض رابط تنزيل غير آمن أو إعلاني", Toast.LENGTH_SHORT).show();
                    return;
                }
                try {
                    android.app.DownloadManager.Request request =
                            new android.app.DownloadManager.Request(Uri.parse(url));
                    if (mimeType != null && !mimeType.trim().isEmpty()) request.setMimeType(mimeType);
                    if (userAgent != null && !userAgent.trim().isEmpty())
                        request.addRequestHeader("User-Agent", userAgent);
                    String downloadReferer = fallbackWebView == null ? "" : fallbackWebView.getUrl();
                    if (isHttpUrl(downloadReferer)) request.addRequestHeader("Referer", downloadReferer);
                    String cookie = android.webkit.CookieManager.getInstance().getCookie(url);
                    if (cookie != null && !cookie.trim().isEmpty()) request.addRequestHeader("Cookie", cookie);
                    String fileName = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType);
                    if (fileName == null || fileName.trim().isEmpty()) fileName = "browser-download";
                    fileName = fileName.replaceAll("[\\\\/:*?\\\"<>|]", "_").trim();
                    if (fileName.length() > 160) fileName = fileName.substring(0, 160);
                    request.setTitle(fileName);
                    request.setDescription("تنزيل من متصفح أبو آدم");
                    request.setNotificationVisibility(
                            android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName);
                    android.app.DownloadManager manager =
                            (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                    if (manager != null) {
                        manager.enqueue(request);
                        Toast.makeText(MainActivity.this, "بدأ التنزيل — ستجد الملف في Downloads", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(MainActivity.this, "مدير التنزيلات غير متاح", Toast.LENGTH_LONG).show();
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Browser download could not be queued", e);
                    Toast.makeText(MainActivity.this, "تعذّر بدء التنزيل", Toast.LENGTH_LONG).show();
                }
            });
            fallbackWebView.setWebChromeClient(new WebChromeClient() {
                @Override
                public boolean onShowFileChooser(WebView view,
                        android.webkit.ValueCallback<Uri[]> filePathCallback,
                        WebChromeClient.FileChooserParams fileChooserParams) {
                    return launchBrowserFileChooser(fileChooserParams, filePathCallback);
                }

                @Override
                public void onGeolocationPermissionsShowPrompt(String origin,
                        android.webkit.GeolocationPermissions.Callback callback) {
                    callback.invoke(origin, false, false);
                    Toast.makeText(MainActivity.this,
                            "الوصول إلى موقع الجهاز غير مسموح به من المتصفح", Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onPermissionRequest(android.webkit.PermissionRequest request) {
                    if (request != null) request.deny();
                }

                @Override
                public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                        android.os.Message resultMsg) {
                    // The approved-popup overlay exists only in TV browser mode.
                    // Phone mode keeps target=_blank links in the current tab via the
                    // page-level popup guard instead of creating an orphan WebView.
                    if (!tvBrowserMode || !isUserGesture || view != fallbackWebView) return false;
                    if (pendingPopupWebView != null) {
                        discardRequestedPopup(pendingPopupWebView);
                    }
                    if (popupRequestDialog != null) {
                        popupRequestDialog.setOnCancelListener(null);
                        popupRequestDialog.dismiss();
                        popupRequestDialog = null;
                    }
                    WebView popup = new WebView(MainActivity.this);
                    WebSettings popupSettings = popup.getSettings();
                    BrowserParitySettings.apply(MainActivity.this, popup, isTelevisionDevice());
                    popupSettings.setLoadsImagesAutomatically(getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                            .getBoolean("images", true));
                    popupSettings.setMediaPlaybackRequiresUserGesture(
                            getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                                    .getBoolean("media_gesture", false));
                    popupSettings.setJavaScriptCanOpenWindowsAutomatically(false);
                    popupSettings.setSupportMultipleWindows(false);
                    popupSettings.setTextZoom(isTelevisionDevice() ? 85 : 100);
                    applyBrowserUserAgent(popup);
                    // Popup media can be the actual player window opened by a site.
                    // Give it the same capture bridge as the primary browser, without
                    // allowing popup navigation callbacks to replace the main tab URL.
                    popup.addJavascriptInterface(new ReceiverBrowserCaptureBridge(popup), "AboEzzatBridge");
                    // Keep file-origin pages from reaching local files or cross-origin network resources.
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN) {
                        popupSettings.setAllowFileAccessFromFileURLs(false);
                        popupSettings.setAllowUniversalAccessFromFileURLs(false);
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                        popupSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
                    }
                    popupSettings.setGeolocationEnabled(false);
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        popupSettings.setSafeBrowsingEnabled(true);
                    }
                    boolean acceptBrowserCookies = getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                            .getBoolean("cookies", true);
                    CookieManager.getInstance().setAcceptCookie(acceptBrowserCookies);
                    if (android.os.Build.VERSION.SDK_INT >= 21) {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(popup,
                                getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                                        .getBoolean("cookies", true));
                    }
                    popup.setWebViewClient(new WebViewClient() {
                        @Override public boolean shouldOverrideUrlLoading(WebView w, android.webkit.WebResourceRequest req) {
                            Uri u = req == null ? null : req.getUrl();
                            if (u == null) return true;
                            boolean gesture = req != null
                                    && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N
                                    && req.hasGesture();
                            return handleBrowserNavigationRequest(w, u.toString(), gesture);
                        }
                        @Override @SuppressWarnings("deprecation")
                        public boolean shouldOverrideUrlLoading(WebView w, String url) {
                            return handleBrowserNavigationRequest(w, url, true);
                        }
                        @Override public android.webkit.WebResourceResponse shouldInterceptRequest(
                                WebView w, android.webkit.WebResourceRequest req) {
                            Uri uri = req == null ? null : req.getUrl();
                            String resource = uri == null ? "" : uri.toString();
                            if (!resource.isEmpty()
                                    && getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                                            .getBoolean("adblock_enabled", true)
                                    && isKnownBrowserAdRequest(resource)) {
                                return new android.webkit.WebResourceResponse("text/plain", "UTF-8",
                                        new java.io.ByteArrayInputStream(new byte[0]));
                            }
                            // Popup players frequently load the actual HLS/MP4/FLV URL
                            // from a cross-origin iframe. Mirror the main browser's
                            // request-level capture so those streams are not missed.
                            if (sharedBrowserCaptureMode && !resource.isEmpty()
                                    && !isImageUrl(resource)
                                    && (isBrowserCaptureVideoCandidate(resource)
                                        || isBrowserCaptureAudioCandidate(resource)
                                        || isAudioOnlyBrowserRequest(resource, req))) {
                                java.util.Map<String, String> headers = new java.util.LinkedHashMap<>();
                                try {
                                    java.util.Map<String, String> source = req == null
                                            ? null : req.getRequestHeaders();
                                    if (source != null) {
                                        for (java.util.Map.Entry<String, String> entry : source.entrySet()) {
                                            String key = entry.getKey(), value = entry.getValue();
                                            if (key == null || value == null || value.length() > 8192
                                                    || value.contains("\r") || value.contains("\n")) continue;
                                            String lower = key.toLowerCase(Locale.ROOT);
                                            if ("user-agent".equals(lower) || "referer".equals(lower)
                                                    || "origin".equals(lower) || "accept".equals(lower)
                                                    || "accept-language".equals(lower) || "cookie".equals(lower)) {
                                                headers.put(key, value);
                                            }
                                        }
                                    }
                                } catch (Exception ignored) { }
                                if (!headers.containsKey("Referer") && !headers.containsKey("referer")) {
                                    String referer = (isDramaLiveBrowserPage(fallbackPageUrl)
                                            && isHttpUrl(lastSharedBrowserActiveFrameUrl))
                                            ? lastSharedBrowserActiveFrameUrl : fallbackPageUrl;
                                    if (isHttpUrl(referer)) headers.put("Referer", referer);
                                }
                                if (isBrowserCaptureAudioCandidate(resource)
                                        || isAudioOnlyBrowserRequest(resource, req)) {
                                    lastSharedBrowserAudioUrl = resource;
                                } else {
                                    queueSharedBrowserMediaCandidate(resource, headers);
                                }
                            }
                            return super.shouldInterceptRequest(w, req);
                        }
                        @Override public void onPageStarted(WebView w, String url, android.graphics.Bitmap icon) {
                            super.onPageStarted(w, url, icon);
                            if (isHttpUrl(url)) applyBrowserUserAgentForUrl(w, url);
                        }
                        @Override public void onPageFinished(WebView w, String url) {
                            super.onPageFinished(w, url);
                            if ((w == pendingPopupWebView || w == activePopupWebView)
                                    && isHttpUrl(url)) {
                                applyBrowserUserAgentForUrl(w, url);
                                injectReceiverYouTubeAdSkip(w);
                                injectReceiverPopupAndOverlayBlocker(w);
                                if (isTikTokLiveBrowserPage(url)) injectReceiverTikTokLiveAutoplay(w);
                                if (sharedBrowserCaptureMode) injectReceiverBrowserCapture(w);
                                Log.d(TAG, "Popup page loaded: " + Uri.parse(url).getHost());
                            }
                        }
                        @Override public void onReceivedSslError(WebView w, android.webkit.SslErrorHandler handler,
                                android.net.http.SslError error) {
                            // Never proceed through an invalid, expired, or intercepted TLS certificate.
                            handler.cancel();
                            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                    "تم إيقاف الاتصال: شهادة أمان الموقع غير موثوقة", Toast.LENGTH_LONG).show());
                        }
                        @Override public void onSafeBrowsingHit(WebView w, android.webkit.WebResourceRequest req,
                                int threatType, android.webkit.SafeBrowsingResponse response) {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
                                response.backToSafety(true);
                                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                        "تم حظر نافذة لموقع تحذر منه ميزة التصفح الآمن", Toast.LENGTH_LONG).show());
                            }
                        }
                        @Override public boolean onRenderProcessGone(WebView w,
                                android.webkit.RenderProcessGoneDetail detail) {
                            Log.e(TAG, "Popup renderer exited; didCrash="
                                    + (detail != null && detail.didCrash()));
                            runOnUiThread(() -> {
                                if (w == pendingPopupWebView) pendingPopupWebView = null;
                                if (w == activePopupWebView) {
                                    if (browserOverlay != null && w.getParent() == browserOverlay) {
                                        browserOverlay.removeView(w);
                                    }
                                    activePopupWebView = null;
                                }
                                try { w.destroy(); } catch (Exception ignored) { }
                                Toast.makeText(MainActivity.this,
                                        "تم إغلاق النافذة بسبب توقف محرك الصفحة", Toast.LENGTH_SHORT).show();
                            });
                            return true;
                        }
                    });
                    popup.setWebChromeClient(new WebChromeClient() {
                        @Override public boolean onShowFileChooser(WebView view,
                                android.webkit.ValueCallback<Uri[]> callback,
                                WebChromeClient.FileChooserParams params) {
                            return launchBrowserFileChooser(params, callback);
                        }
                        @Override public void onCloseWindow(WebView window) {
                            if (window == pendingPopupWebView) {
                                discardRequestedPopup(window);
                            } else if (window == activePopupWebView) {
                                if (browserOverlay != null && window.getParent() == browserOverlay) {
                                    browserOverlay.removeView(window);
                                }
                                activePopupWebView = null;
                                try { window.stopLoading(); window.destroy(); } catch (Exception ignored) { }
                            }
                        }
                        @Override public void onGeolocationPermissionsShowPrompt(String origin,
                                android.webkit.GeolocationPermissions.Callback callback) {
                            callback.invoke(origin, false, false);
                        }
                        @Override public void onPermissionRequest(android.webkit.PermissionRequest request) {
                            if (request != null) request.deny();
                        }
                        @Override public boolean onCreateWindow(WebView view, boolean isDialog,
                                boolean isUserGesture, android.os.Message message) {
                            return false;
                        }
                    });
                    popup.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
                        if (!isHttpUrl(url)) return;
                        try {
                            android.app.DownloadManager.Request download =
                                    new android.app.DownloadManager.Request(Uri.parse(url));
                            if (mimeType != null && !mimeType.trim().isEmpty()) download.setMimeType(mimeType);
                            if (userAgent != null && !userAgent.trim().isEmpty()) {
                                download.addRequestHeader("User-Agent", userAgent);
                            }
                            String referrer = popup.getUrl();
                            if (isHttpUrl(referrer)) download.addRequestHeader("Referer", referrer);
                            String cookie = CookieManager.getInstance().getCookie(url);
                            if (cookie != null && !cookie.trim().isEmpty()) {
                                download.addRequestHeader("Cookie", cookie);
                            }
                            String filename = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType);
                            download.setTitle(filename);
                            download.setDescription("تنزيل من نافذة المتصفح");
                            download.setNotificationVisibility(
                                    android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                            download.setDestinationInExternalPublicDir(
                                    android.os.Environment.DIRECTORY_DOWNLOADS, filename);
                            android.app.DownloadManager manager =
                                    (android.app.DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                            if (manager != null) {
                                manager.enqueue(download);
                                Toast.makeText(MainActivity.this, "بدأ تنزيل الملف", Toast.LENGTH_SHORT).show();
                            }
                        } catch (Exception error) {
                            Toast.makeText(MainActivity.this, "تعذر بدء تنزيل الملف", Toast.LENGTH_SHORT).show();
                        }
                    });
                    pendingPopupWebView = popup;
                    android.webkit.WebView.WebViewTransport transport =
                            (android.webkit.WebView.WebViewTransport) resultMsg.obj;
                    transport.setWebView(popup);
                    resultMsg.sendToTarget();
                    popupHandler.postDelayed(() -> {
                        if (pendingPopupWebView != popup || isFinishing()) return;
                        popupRequestDialog = new AlertDialog.Builder(MainActivity.this)
                                .setTitle("نافذة منبثقة")
                                .setMessage("الموقع يريد فتح نافذة جديدة. افتحها؟")
                                .setPositiveButton("فتح النافذة", (d, which) -> openRequestedPopup(popup))
                                .setNegativeButton("إغلاق", (d, which) -> discardRequestedPopup(popup))
                                .setOnCancelListener(d -> discardRequestedPopup(popup))
                                .create();
                        popupRequestDialog.setOnShowListener(d -> {
                            popupRequestDialog.getButton(AlertDialog.BUTTON_POSITIVE).requestFocus();
                        });
                        popupRequestDialog.show();
                    }, 1000L);
                    return true;
                }

                @Override
                public void onReceivedTitle(WebView view, String title) {
                    if (view != fallbackWebView) return;
                    if (browserTabIndex >= 0 && browserTabIndex < browserTabUrls.size()) {
                        refreshBrowserTabStrip();
                    }
                    if (browserAddress != null && !browserAddress.hasFocus() && isHttpUrl(view.getUrl())) {
                        browserAddress.setContentDescription("عنوان الصفحة الحالية: "
                                + (title == null || title.trim().isEmpty() ? view.getUrl() : title.trim()));
                    }
                }

                @Override
                public void onProgressChanged(WebView view, int progress) {
                    if (view == fallbackWebView && browserProgress != null) {
                        browserProgress.setProgress(progress);
                        browserProgress.setContentDescription(progress >= 100
                                ? "اكتمل تحميل الصفحة" : "تحميل الصفحة: " + progress + "%");
                        browserProgress.setVisibility(progress >= 100 ? View.GONE : View.VISIBLE);
                    }
                    if (view == fallbackWebView && browserTabProgress != progress) {
                        browserTabProgress = progress;
                        updateBrowserNavigationControls();
                        if (progress == 100 || progress % 20 == 0) refreshBrowserTabStrip();
                    }
                }

                @Override
                public void onShowCustomView(View view, CustomViewCallback callback) {
                    if (webFullscreenView != null) {
                        callback.onCustomViewHidden();
                        return;
                    }
                    webFullscreenView = view;
                    webFullscreenCallback = callback;
                    fallbackWebView.setVisibility(View.GONE);
                    if (browserToolbar != null && browserToolbar.getParent() instanceof ViewGroup) {
                        browserToolbarOriginalParent = (ViewGroup) browserToolbar.getParent();
                        browserToolbarOriginalParent.removeView(browserToolbar);
                        browserToolbar.setBackgroundColor(Color.argb(232, 3, 12, 32));
                        root.addView(browserToolbar, new FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT, dp(isTelevisionDevice() ? 56 : 104),
                                Gravity.TOP));
                        browserToolbarInFullscreen = true;
                        browserToolbar.setVisibility(View.GONE);
                        browserToolbar.setOnTouchListener((toolbarView, event) -> {
                            if (event.getAction() == android.view.MotionEvent.ACTION_UP) {
                                browserChromeHandler.removeCallbacks(hideFullscreenBrowserToolbar);
                                browserChromeHandler.postDelayed(hideFullscreenBrowserToolbar, 3200L);
                            }
                            return false;
                        });
                    }
                    view.setOnTouchListener((videoView, event) -> {
                        if (event.getAction() == android.view.MotionEvent.ACTION_DOWN
                                || event.getAction() == android.view.MotionEvent.ACTION_MOVE) {
                            revealBrowserToolbar();
                        }
                        return false;
                    });
                    root.addView(webFullscreenView, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
                    keepPersistentBrandBadgeOnTop();
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                    getWindow().getDecorView().setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_FULLSCREEN
                                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                }

                @Override
                public void onHideCustomView() {
                    if (webFullscreenView == null) return;
                    root.removeView(webFullscreenView);
                    webFullscreenView = null;
                    if (webFullscreenCallback != null) {
                        webFullscreenCallback.onCustomViewHidden();
                        webFullscreenCallback = null;
                    }
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                    if (fallbackWebView != null) fallbackWebView.setVisibility(View.VISIBLE);
                    restoreBrowserToolbarAfterFullscreen();
                }
            });
            root.addView(fallbackWebView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (fallbackWebView.getParent() == null) {
            root.addView(fallbackWebView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }
        fallbackWebView.setVisibility(View.VISIBLE);
        fallbackWebView.setFocusable(true);
        fallbackWebView.setFocusableInTouchMode(true);
        fallbackWebView.requestFocus(View.FOCUS_DOWN);
        applyBrowserUserAgentForUrl(fallbackWebView, pageUrl);
        fallbackWebView.loadUrl(pageUrl);
        keepPersistentBrandBadgeOnTop();
        // Opening a normal browser page is not a media-extraction failure.
        // Avoid showing a misleading failure toast every time the browser opens.
    }

    /**
     * Shared navigation policy for the main browser and approved TV popups.
     * HTTP(S) remains in WebView; external app/deep links require a user gesture
     * and an explicit confirmation. Unsafe local/script schemes are never launched.
     */
    private boolean handleBrowserNavigationRequest(WebView source, String rawUrl, boolean userGesture) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return true;
        String target = rawUrl.trim();
        if ("about:blank".equalsIgnoreCase(target)) return false;
        if (isHttpUrl(target)) {
            applyBrowserUserAgentForUrl(source, target);
            return getSharedPreferences("AboEzzatBrowser", MODE_PRIVATE)
                    .getBoolean("adblock_enabled", true) && isKnownBrowserAdRequest(target);
        }
        Uri uri;
        try {
            uri = Uri.parse(target);
        } catch (Exception ignored) {
            return true;
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String currentUrl = source == null ? "" : source.getUrl();
        if (isTikTokBrowserPage(currentUrl) && isTikTokAppRedirectTarget(target)) {
            Log.d(TAG, "Blocked TikTok app redirect; keeping navigation in browser");
            return true;
        }
        if (!userGesture) {
            Log.d(TAG, "Blocked non-user-initiated external navigation: " + scheme);
            return true;
        }
        if (!("intent".equals(scheme) || "market".equals(scheme) || "mailto".equals(scheme)
                || "tel".equals(scheme) || "sms".equals(scheme) || "smsto".equals(scheme)
                || "geo".equals(scheme) || "whatsapp".equals(scheme)
                || "tiktok".equals(scheme) || scheme.startsWith("snssdk"))) {
            Log.w(TAG, "Blocked unsupported browser URL scheme: " + scheme);
            return true;
        }
        showBrowserExternalNavigationConsent(target, source);
        return true;
    }

    private boolean isTikTokBrowserPage(String url) {
        if (url == null) return false;
        try {
            String host = Uri.parse(url).getHost();
            return host != null && (host.equalsIgnoreCase("tiktok.com")
                    || host.toLowerCase(Locale.ROOT).endsWith(".tiktok.com"));
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isTikTokAppRedirectTarget(String url) {
        if (url == null) return false;
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            return host.equals("onelink.me") || host.endsWith(".onelink.me")
                    || scheme.equals("tiktok") || scheme.startsWith("snssdk")
                    || (scheme.equals("intent") && url.toLowerCase(Locale.ROOT).contains("snssdk"));
        } catch (Exception ignored) {
            return false;
        }
    }

    private void showBrowserExternalNavigationConsent(String target, WebView source) {
        String label = "رابط خارجي";
        try {
            Uri parsed = Uri.parse(target);
            if (parsed.getHost() != null) label = parsed.getHost();
            else if (parsed.getScheme() != null) label = parsed.getScheme().toUpperCase(Locale.ROOT);
        } catch (Exception ignored) { }
        final String destination = target;
        final WebView origin = source;
        newReceiverDialogBuilder().setTitle("فتح رابط خارج المتصفح")
                .setMessage("الموقع يطلب فتح تطبيق أو خدمة خارج المتصفح:\n" + label
                        + "\n\nهل تريد المتابعة؟")
                .setPositiveButton("فتح", (dialog, which) -> openBrowserExternalTarget(destination, origin))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void openBrowserExternalTarget(String target, WebView source) {
        if (target == null || target.trim().isEmpty()) return;
        try {
            Intent intent;
            String lower = target.toLowerCase(Locale.ROOT);
            if (lower.startsWith("intent:")) {
                intent = Intent.parseUri(target, Intent.URI_INTENT_SCHEME);
                intent.setComponent(null);
                intent.setSelector(null);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                String fallback = intent.getStringExtra("browser_fallback_url");
                if (intent.resolveActivity(getPackageManager()) == null) {
                    if (isHttpUrl(fallback)) {
                        WebView destination = source != null ? source : fallbackWebView;
                        if (destination != null) destination.loadUrl(fallback);
                    } else {
                        Toast.makeText(this, "لا يوجد تطبيق يدعم هذا الرابط", Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
            } else {
                Uri uri = Uri.parse(target);
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if (!("market".equals(scheme) || "mailto".equals(scheme) || "tel".equals(scheme)
                        || "sms".equals(scheme) || "smsto".equals(scheme) || "geo".equals(scheme)
                        || "whatsapp".equals(scheme) || "tiktok".equals(scheme)
                        || scheme.startsWith("snssdk"))) return;
                intent = new Intent(Intent.ACTION_VIEW, uri);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
            }
            if (intent.resolveActivity(getPackageManager()) != null) {
                startActivity(intent);
            } else {
                Toast.makeText(this, "لا يوجد تطبيق مثبت لفتح هذا الرابط", Toast.LENGTH_LONG).show();
            }
        } catch (Exception error) {
            Log.w(TAG, "External browser navigation failed", error);
            Toast.makeText(this, "تعذر فتح الرابط الخارجي", Toast.LENGTH_SHORT).show();
        }
    }

    private void openRequestedPopup(WebView popup) {
        if (popup == null || browserOverlay == null || !tvBrowserMode || isFinishing() || isDestroyed()) {
            discardRequestedPopup(popup);
            return;
        }
        if (activePopupWebView != null && activePopupWebView != popup) {
            WebView previous = activePopupWebView;
            activePopupWebView = null;
            try {
                if (previous.getParent() == browserOverlay) browserOverlay.removeView(previous);
                previous.stopLoading();
                previous.destroy();
            } catch (Exception ignored) { }
        }
        if (pendingPopupWebView == popup) pendingPopupWebView = null;
        if (pendingBrowserFileChooser != null) {
            try { pendingBrowserFileChooser.onReceiveValue(null); } catch (Exception ignored) { }
            pendingBrowserFileChooser = null;
        }
        if (popupRequestDialog != null) {
            popupRequestDialog.setOnCancelListener(null);
            popupRequestDialog.dismiss();
            popupRequestDialog = null;
        }
        activePopupWebView = popup;
        popup.setBackgroundColor(Color.BLACK);
        popup.setFocusable(true);
        popup.setFocusableInTouchMode(true);
        popup.setVisibility(View.VISIBLE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        if (popup.getParent() instanceof ViewGroup) {
            ((ViewGroup) popup.getParent()).removeView(popup);
        }
        browserOverlay.addView(popup, lp);
        popup.bringToFront();
        popup.requestFocus();
        Toast.makeText(this, "النافذة المنبثقة مفتوحة — اضغط رجوع للعودة", Toast.LENGTH_SHORT).show();
    }

    private void discardRequestedPopup(WebView popup) {
        if (popup == null) return;
        if (pendingPopupWebView == popup) pendingPopupWebView = null;
        if (activePopupWebView == popup) {
            activePopupWebView = null;
            if (browserOverlay != null && popup.getParent() == browserOverlay) {
                browserOverlay.removeView(popup);
            }
        }
        try {
            popup.stopLoading();
            popup.setWebChromeClient(null);
            popup.setWebViewClient(null);
            popup.destroy();
        } catch (Exception ignored) { }
    }

    private boolean closeWebFullscreen() {
        if (webFullscreenView == null) return false;
        if (webFullscreenCallback != null) {
            webFullscreenCallback.onCustomViewHidden();
            webFullscreenCallback = null;
        }
        root.removeView(webFullscreenView);
        webFullscreenView = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        if (fallbackWebView != null) fallbackWebView.setVisibility(View.VISIBLE);
        return true;
    }

    private void startSharedLinkMediaExtraction(String pageUrl, MediaOperationContext operation) {
        operation.markStage("استخراج الرابط");
        if (!isHttpUrl(pageUrl)) {
            Toast.makeText(this, "رابط الصفحة غير صالح", Toast.LENGTH_LONG).show();
            return;
        }
        // YouTube pages need the same fresh NewPipe extraction path used by
        // native YouTube playback. Generic HTML metadata often returns a stale
        // googlevideo URL (HTTP 403) or no media URL at all.
        if (isYouTubeUrl(pageUrl)) {
            Toast.makeText(this, "جاري استخراج رابط YouTube حديث...", Toast.LENGTH_SHORT).show();
            final String browserCookies = getYouTubeBrowserCookies(pageUrl);
            YoutubeDirectExtractor.extract(pageUrl,
                    getPlayerSettingsPrefs().getInt("max_video_height", 0),
                    browserCookies,
                    new YoutubeDirectExtractor.Callback() {
                @Override public void onSuccess(String videoUrl, String audioUrl,
                                                String title, String quality) {
                    if (isFinishing() || isDestroyed()) return;
                    if (!isHttpUrl(videoUrl)) {
                        showSharedLinkExtractionFallback(pageUrl,
                                "مستخرج YouTube لم يرجع رابط فيديو صالحًا.");
                        return;
                    }
                    java.util.Map<String, String> headers = new java.util.LinkedHashMap<>();
                    String userAgent = YoutubeDirectExtractor.getStreamUserAgent();
                    if (userAgent != null && !userAgent.trim().isEmpty()) {
                        headers.put("User-Agent", userAgent);
                    }
                    headers.put("Referer", "https://www.youtube.com/");
                    headers.put("Origin", "https://www.youtube.com");
                    headers.put("Accept-Language", "ar-EG,ar;q=0.9,en-US;q=0.8");
                    String safeTitle = title == null || title.trim().isEmpty()
                            ? historyTitleForUrl(pageUrl) : title;
                    operation.setExtractedMedia(videoUrl, audioUrl, "YouTube · " + quality, safeTitle);
                    runOnUiThread(() -> showSharedMediaOptionsDialog(
                            videoUrl, audioUrl, "YouTube · " + quality,
                            safeTitle, headers, pageUrl, operation));
                }

                @Override public void onError(String reason) {
                    if (isFinishing() || isDestroyed()) return;
                    operation.markStage("فشل استخراج YouTube");
                    recordSharedOperationFailure(operation, "استخراج YouTube للمشاركة", "",
                            reason == null ? "تعذر استخراج رابط YouTube حديث" : reason);
                    showSharedLinkExtractionFallback(pageUrl, reason);
                }
            });
            return;
        }

        Toast.makeText(this, "جاري استخراج رابط الفيديو المباشر...", Toast.LENGTH_SHORT).show();
        String cookies = "";
        try {
            cookies = CookieManager.getInstance().getCookie(pageUrl);
        } catch (Exception ignored) { }
        final String requestCookies = cookies;
        FastMediaExtractor.extractDirectMedia(pageUrl, requestCookies,
                new FastMediaExtractor.ExtractorCallback() {
            @Override public void onSuccess(String videoUrl, String audioUrl, String platform) {
                if (isFinishing() || isDestroyed()) return;
                if (!isHttpUrl(videoUrl)) {
                    showSharedLinkExtractionFallback(pageUrl, "لم يرجع المستخرج رابط فيديو مباشر صالحًا.");
                    return;
                }
                java.util.Map<String, String> headers = new java.util.LinkedHashMap<>();
                headers.put("User-Agent", FastMediaExtractor.requestUserAgent(platform));
                headers.put("Referer", pageUrl);
                if (requestCookies != null && !requestCookies.trim().isEmpty()) {
                    headers.put("Cookie", requestCookies);
                }
                String title = historyTitleForUrl(pageUrl);
                final java.util.Map<String, String> requestHeaders = headers;
                operation.setExtractedMedia(videoUrl, audioUrl, platform, title);
                runOnUiThread(() -> showSharedMediaOptionsDialog(
                        videoUrl, audioUrl, platform, title, requestHeaders, pageUrl, operation));
            }

            @Override public void onError(String error) {
                if (isFinishing() || isDestroyed()) return;
                String failureReason = error == null || error.trim().isEmpty()
                        ? "لم يتم العثور على رابط فيديو مباشر صالح" : error;
                // Keep share-to-download extraction failures in the same unified
                // diagnostics history as playback/download/FFmpeg failures.
                operation.markStage("فشل استخراج رابط التنزيل");
                recordSharedOperationFailure(operation, "استخراج رابط التنزيل", "", failureReason);
                showSharedLinkExtractionFallback(pageUrl, failureReason);
            }
        });
    }

    private void startSharedDownloadWithProgress(String videoUrl, String audioUrl,
            String title, java.util.Map<String, String> headers, boolean asMp3,
            String pageUrl, String platform, String selectedQuality,
            MediaOperationContext operation) {
        operation.setSelectedMedia(videoUrl, audioUrl, selectedQuality, asMp3 ? "MP3" : "Video");
        operation.markStage("تنزيل الوسائط");
        final String operationId = operation.getOperationId();
        final int navy = Color.rgb(8, 19, 34);
        final int panel = Color.rgb(18, 39, 62);
        final int gold = Color.rgb(226, 183, 91);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(18), dp(22), dp(12));
        root.setBackgroundColor(navy);

        TextView headline = new TextView(this);
        headline.setText(asMp3 ? "جاري تجهيز ملف MP3" : "جاري تنزيل الفيديو");
        headline.setTextColor(Color.WHITE);
        headline.setTextSize(19);
        headline.setGravity(Gravity.RIGHT);
        root.addView(headline);

        TextView status = new TextView(this);
        status.setText("جاري الاتصال بالمصدر وتجهيز التنزيل...");
        status.setTextColor(Color.rgb(202, 215, 228));
        status.setTextSize(14);
        status.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(12);
        root.addView(status, statusParams);

        ProgressBar progressBar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(1000);
        progressBar.setIndeterminate(true);
        if (Build.VERSION.SDK_INT >= 21) progressBar.setProgressTintList(
                android.content.res.ColorStateList.valueOf(gold));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(9));
        barParams.topMargin = dp(16);
        root.addView(progressBar, barParams);

        TextView details = new TextView(this);
        details.setText("جارٍ حساب الحجم والوقت المتبقي...");
        details.setTextColor(Color.rgb(175, 193, 211));
        details.setTextSize(12);
        details.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(10);
        root.addView(details, detailParams);

        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setColor(panel);
        bg.setCornerRadius(dp(18));
        root.setBackground(bg);

        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("AboAdam · مدير التنزيلات")
                .setView(root)
                .setCancelable(false)
                .create();
        dialog.show();
        final long startedAt = android.os.SystemClock.elapsedRealtime();
        final Handler timerHandler = new Handler(Looper.getMainLooper());
        final Runnable timer = new Runnable() {
            @Override public void run() {
                if (!dialog.isShowing()) return;
                long seconds = (android.os.SystemClock.elapsedRealtime() - startedAt) / 1000L;
                details.setText("الوقت المنقضي: " + String.format(java.util.Locale.US,
                        "%02d:%02d", seconds / 60L, seconds % 60L));
                timerHandler.postDelayed(this, 1000L);
            }
        };
        timerHandler.post(timer);

        HistoryMediaDownloader.download(this, videoUrl, audioUrl, title, headers, asMp3,
                new HistoryMediaDownloader.Callback() {
            @Override public void onProgress(String phase, long currentBytes, long totalBytes) {
                runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    status.setText(phase == null ? "جاري التنزيل..." : phase);
                    if (totalBytes > 0L && currentBytes >= 0L) {
                        progressBar.setIndeterminate(false);
                        int percent = (int) Math.min(1000L,
                                Math.max(0L, currentBytes * 1000L / totalBytes));
                        progressBar.setProgress(percent);
                        details.setText(String.format(java.util.Locale.US, "%.1f%%  ·  %s / %s",
                                percent / 10.0, formatDownloadBytes(currentBytes),
                                formatDownloadBytes(totalBytes)));
                    } else {
                        progressBar.setIndeterminate(true);
                    }
                });
            }

            @Override public void onFinished(boolean success, String message) {
                runOnUiThread(() -> {
                    timerHandler.removeCallbacks(timer);
                    if (dialog.isShowing()) dialog.dismiss();
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                        if (!success) showScopedDownloadFailureReportActions(operation, pageUrl,
                                videoUrl, audioUrl, title, platform, selectedQuality, asMp3, message);
                    }
                });
            }
        });
    }

    private void showScopedDownloadFailureReportActions(MediaOperationContext operation, String pageUrl,
            String videoUrl, String audioUrl, String title, String platform,
            String selectedQuality, boolean asMp3, String reason) {
        // Build from this download callback's immutable request context. Never
        // select failures[0], which may belong to an unrelated earlier operation.
        org.json.JSONObject entry = new org.json.JSONObject();
        try {
            entry.put("time", System.currentTimeMillis());
            entry.put("operation_id", operation == null ? "" : operation.getOperationId());
            entry.put("operation_stage", operation == null ? "تنزيل الوسائط" : operation.getStage());
            entry.put("operation_source_url", operation == null ? (pageUrl == null ? "" : pageUrl) : operation.getSourceUrl());
            entry.put("operation_platform", operation == null ? (platform == null ? "unknown" : platform) : operation.getPlatform());
            entry.put("operation_quality", operation == null ? (selectedQuality == null ? "unknown" : selectedQuality) : operation.getSelectedQuality());
            entry.put("operation_action", operation == null ? "" : operation.getAction());
            entry.put("operation_action", operation == null ? "" : operation.getAction());
            entry.put("phase", asMp3 ? "تنزيل وتحويل MP3" : "تنزيل الفيديو");
            entry.put("requested_url", pageUrl == null ? "" : pageUrl);
            entry.put("resolved_url", videoUrl == null ? "" : videoUrl);
            entry.put("reason", reason == null ? "فشل التنزيل دون رسالة تفصيلية" : reason);
            entry.put("version", getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
            entry.put("source_platform", platform == null ? "unknown" : platform);
            entry.put("selected_quality", selectedQuality == null ? "unknown" : selectedQuality);
            entry.put("download_type", asMp3 ? "MP3" : "Video");
            entry.put("download_video_url", videoUrl == null ? "" : videoUrl);
            entry.put("download_audio_url", audioUrl == null ? "" : audioUrl);
            entry.put("media_title", title == null ? "" : title);
        } catch (Exception ignored) { }
        final String report = buildFailedMediaReport(entry, false);
        newReceiverDialogBuilder()
                .setTitle("فشل تنزيل الوسائط")
                .setMessage((reason == null || reason.trim().isEmpty()
                        ? "تعذر إكمال تنزيل الملف." : reason)
                        + "\\n\\nهذا التقرير مرتبط بعملية التنزيل الحالية فقط.")
                .setPositiveButton("نسخ التقرير", (dialog, which) -> copyFailedMediaReport(report))
                .setNeutralButton("عرض QR للتقرير", (dialog, which) -> showDiagnosticReportQr(report))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private String formatDownloadBytes(long bytes) {
        if (bytes < 0L) return "—";
        if (bytes < 1024L) return bytes + " B";
        double value = bytes / 1024.0;
        if (value < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", value);
        value /= 1024.0;
        if (value < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", value);
        return String.format(java.util.Locale.US, "%.2f GB", value / 1024.0);
    }

    private void showSharedMediaOptionsDialog(String videoUrl, String audioUrl, String platform,
            String title, java.util.Map<String, String> requestHeaders, String pageUrl,
            MediaOperationContext operation) {
        if (isFinishing() || isDestroyed() || !isHttpUrl(videoUrl)) return;

        final int navy = Color.rgb(10, 24, 44);
        final int card = Color.rgb(20, 43, 69);
        final int gold = Color.rgb(242, 190, 76);
        LinearLayout options = new LinearLayout(this);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setPadding(dp(16), dp(8), dp(16), dp(8));

        String[] labels = {
                "▶   تشغيل على الريسيفر",
                "⬇   تحميل الفيديو",
                "♫   تحميل الصوت فقط (MP3)",
                "▣   فتح الصفحة في المتصفح"
        };
        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle("تم استخراج رابط الفيديو المباشر")
                .setMessage("المصدر: " + platform + "\nاختار هتعمل إيه:")
                .setView(options)
                .setNegativeButton("إغلاق", null)
                .create();

        Runnable[] actions = new Runnable[] {
                () -> queueIncomingMedia(videoUrl, audioUrl, requestHeaders, pageUrl),
                () -> showSharedDownloadQualityPicker(pageUrl, videoUrl, audioUrl,
                        title, platform, requestHeaders, false, operation),
                () -> showSharedDownloadQualityPicker(pageUrl, videoUrl, audioUrl,
                        title, platform, requestHeaders, true, operation),
                () -> {
                    pendingBrowserUrl = pageUrl;
                    openTvBrowser();
                }
        };

        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView option = new TextView(this);
            option.setText(labels[i]);
            option.setTextColor(Color.WHITE);
            option.setTextSize(17);
            option.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            option.setPadding(dp(18), dp(12), dp(18), dp(12));
            option.setMinHeight(dp(58));
            option.setFocusable(true);
            option.setClickable(true);
            android.graphics.drawable.GradientDrawable background =
                    new android.graphics.drawable.GradientDrawable();
            background.setColor(card);
            background.setCornerRadius(dp(12));
            background.setStroke(dp(1), i == 0 ? gold : Color.rgb(65, 91, 118));
            option.setBackground(background);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = dp(9);
            options.addView(option, params);
            option.setOnClickListener(v -> {
                if (!dialog.isShowing()) return;
                dialog.dismiss();
                actions[index].run();
            });
        }

        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(
                        new android.graphics.drawable.ColorDrawable(navy));
                dialog.getWindow().setLayout(
                        Math.min(getResources().getDisplayMetrics().widthPixels - dp(28), dp(560)),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            if (options.getChildCount() > 0) options.getChildAt(0).requestFocus();
        });
        dialog.show();
    }


    private void showSharedDownloadQualityPicker(String pageUrl, String fallbackVideoUrl,
            String fallbackAudioUrl, String title, String platform,
            java.util.Map<String, String> headers, boolean audioOnly,
            MediaOperationContext operation) {
        operation.markStage("اختيار الجودة");
        YoutubeDirectExtractor.QualityCallback callback = new YoutubeDirectExtractor.QualityCallback() {
            @Override public void onSuccess(java.util.List<YoutubeDirectExtractor.QualityOption> options) {
                displaySharedDownloadQualityPicker(options, fallbackVideoUrl, fallbackAudioUrl,
                        title, headers, audioOnly, pageUrl, platform, operation);
            }
            @Override public void onError(String reason) {
                java.util.List<YoutubeDirectExtractor.QualityOption> fallback = new java.util.ArrayList<>();
                String source = audioOnly
                        ? (fallbackAudioUrl == null || fallbackAudioUrl.isEmpty()
                            ? fallbackVideoUrl : fallbackAudioUrl)
                        : fallbackVideoUrl;
                if (isHttpUrl(source)) {
                    fallback.add(new YoutubeDirectExtractor.QualityOption(source,
                            audioOnly ? null : fallbackAudioUrl, title,
                            audioOnly ? "جودة المصدر المتاحة" : "جودة المصدر الافتراضية"));
                }
                if (fallback.isEmpty()) {
                    Toast.makeText(MainActivity.this,
                            reason == null ? "تعذر استخراج الجودات" : reason,
                            Toast.LENGTH_LONG).show();
                    return;
                }
                displaySharedDownloadQualityPicker(fallback, fallbackVideoUrl,
                        fallbackAudioUrl, title, headers, audioOnly, pageUrl, platform, operation);
            }
        };

        if (isYouTubeUrl(pageUrl)) {
            if (audioOnly) YoutubeDirectExtractor.extractAvailableAudioQualities(pageUrl, callback);
            else YoutubeDirectExtractor.extractAvailableQualities(pageUrl, callback);
            return;
        }
        if (NewPipeDirectExtractor.supportsUrl(pageUrl)) {
            NewPipeDirectExtractor.extractAvailableQualities(pageUrl, audioOnly, callback);
            return;
        }

        // Social/CDN links (TikTok, Instagram, Facebook, X, Threads, etc.)
        // may expire shortly after extraction. Resolve the page again only when
        // the user starts a download, instead of reusing the old signed URL.
        String cookies = "";
        if (headers != null) {
            for (java.util.Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && "cookie".equalsIgnoreCase(entry.getKey())
                        && entry.getValue() != null) {
                    cookies = entry.getValue();
                    break;
                }
            }
        }
        FastMediaExtractor.extractDirectMedia(pageUrl, cookies,
                new FastMediaExtractor.ExtractorCallback() {
            @Override public void onSuccess(String freshVideoUrl, String freshAudioUrl,
                                            String freshPlatform) {
                String source = audioOnly
                        ? (isHttpUrl(freshAudioUrl) ? freshAudioUrl : freshVideoUrl)
                        : freshVideoUrl;
                if (!isHttpUrl(source)) {
                    // Keep the previously extracted URL as a last-resort path;
                    // some public pages block a second metadata request even
                    // while their already-resolved media URL is still valid.
                    String previous = audioOnly
                            ? (isHttpUrl(fallbackAudioUrl) ? fallbackAudioUrl : fallbackVideoUrl)
                            : fallbackVideoUrl;
                    if (!isHttpUrl(previous)) {
                        Toast.makeText(MainActivity.this,
                                "المصدر لم يوفر رابط تنزيل صالحًا",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    source = previous;
                    freshVideoUrl = fallbackVideoUrl;
                    freshAudioUrl = fallbackAudioUrl;
                }
                java.util.List<YoutubeDirectExtractor.QualityOption> refreshed =
                        new java.util.ArrayList<>();
                refreshed.add(new YoutubeDirectExtractor.QualityOption(source,
                        audioOnly ? null : freshAudioUrl, title,
                        audioOnly ? "المسار الصوتي المتاح من المصدر · MP3"
                                : "الجودة المباشرة المتاحة من المصدر"));
                operation.setExtractedMedia(freshVideoUrl, freshAudioUrl, freshPlatform, title);
                displaySharedDownloadQualityPicker(refreshed, freshVideoUrl,
                        freshAudioUrl, title, headers, audioOnly, pageUrl, freshPlatform, operation);
            }

            @Override public void onError(String reason) {
                String previous = audioOnly
                        ? (isHttpUrl(fallbackAudioUrl) ? fallbackAudioUrl : fallbackVideoUrl)
                        : fallbackVideoUrl;
                if (isHttpUrl(previous)) {
                    java.util.List<YoutubeDirectExtractor.QualityOption> fallback =
                            new java.util.ArrayList<>();
                    fallback.add(new YoutubeDirectExtractor.QualityOption(previous,
                            audioOnly ? null : fallbackAudioUrl, title,
                            "الرابط المستخرج سابقًا · محاولة احتياطية"));
                    displaySharedDownloadQualityPicker(fallback, fallbackVideoUrl,
                            fallbackAudioUrl, title, headers, audioOnly, pageUrl, platform, operation);
                    return;
                }
                Toast.makeText(MainActivity.this,
                        "تعذر استخراج رابط حديث أو استخدام الرابط السابق: "
                                + (reason == null ? "خطأ غير معروف" : reason),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void displaySharedDownloadQualityPicker(
            java.util.List<YoutubeDirectExtractor.QualityOption> qualityOptions,
            String fallbackVideoUrl, String fallbackAudioUrl, String title,
            java.util.Map<String, String> headers, boolean audioOnly,
            String pageUrl, String platform, MediaOperationContext operation) {
        if (isFinishing() || isDestroyed() || qualityOptions == null || qualityOptions.isEmpty()) return;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(10), dp(18), dp(8));

        TextView hint = new TextView(this);
        hint.setText(audioOnly ? "اختار مسار الصوت المتاح قبل تحويله إلى MP3:"
                : "اختار مسار الفيديو المتاح للتنزيل:");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(15);
        hint.setGravity(Gravity.RIGHT);
        content.addView(hint);

        android.widget.RadioGroup group = new android.widget.RadioGroup(this);
        group.setOrientation(android.widget.RadioGroup.VERTICAL);
        int firstId = View.NO_ID;
        for (int i = 0; i < qualityOptions.size(); i++) {
            YoutubeDirectExtractor.QualityOption item = qualityOptions.get(i);
            android.widget.RadioButton choice = new android.widget.RadioButton(this);
            choice.setId(View.generateViewId());
            choice.setText(item.quality == null ? "جودة متاحة" : item.quality);
            choice.setTextColor(Color.WHITE);
            choice.setTextSize(15);
            choice.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(242, 190, 76)));
            choice.setTag(i);
            group.addView(choice);
            if (firstId == View.NO_ID) firstId = choice.getId();
        }
        if (firstId != View.NO_ID) group.check(firstId);
        content.addView(group);

        AlertDialog picker = newReceiverDialogBuilder()
                .setTitle(audioOnly ? "اختيار مسار الصوت" : "اختيار مسار الفيديو")
                .setView(content)
                .setPositiveButton("متابعة", (dialog, which) -> {
                    int selectedId = group.getCheckedRadioButtonId();
                    android.widget.RadioButton selected = group.findViewById(selectedId);
                    int index = selected != null && selected.getTag() instanceof Integer
                            ? (Integer) selected.getTag() : 0;
                    if (index < 0 || index >= qualityOptions.size()) index = 0;
                    YoutubeDirectExtractor.QualityOption chosen = qualityOptions.get(index);
                    if (audioOnly) {
                        operation.setSelectedMedia(chosen.videoUrl, null, chosen.quality, "MP3");
                        startSharedDownloadWithProgress(chosen.videoUrl, null, title, headers, true,
                                pageUrl, platform, chosen.quality, operation);
                    } else {
                        operation.setSelectedMedia(chosen.videoUrl, chosen.audioUrl, chosen.quality, "Video");
                        startSharedDownloadWithProgress(chosen.videoUrl, chosen.audioUrl,
                                title, headers, false, pageUrl, platform, chosen.quality, operation);
                    }
                })
                .setNegativeButton("إلغاء", null)
                .create();
        picker.show();
    }


    // Run the existing WebView capture engine without exposing the browser UI.
    // WebView remains attached and configured for autoplay so its public media
    // requests can be observed; the browser chrome and page are kept off-screen.
    private void openHiddenSharedBrowserCapture(String pageUrl) {
        sharedBrowserCaptureMode = true;
        fallbackStreamCaptured = false;
        fallbackPageUrl = pageUrl;
        synchronized (sharedBrowserCaptureLock) {
            sharedBrowserCaptureCandidates.clear();
        }
        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        pendingBrowserUrl = pageUrl;
        openTvBrowser();
        if (browserOverlay != null) {
            browserOverlay.setAlpha(0f);
            browserOverlay.setVisibility(View.INVISIBLE);
        }
        if (fallbackWebView != null) {
            fallbackWebView.setAlpha(0f);
            fallbackWebView.setVisibility(View.INVISIBLE);
        }
        Log.i(TAG, "Started hidden shared-page media capture");
    }

    private void showSharedLinkExtractionFallback(String pageUrl, String reason) {
        // YouTube can reject anonymous NewPipe extraction for an IP with
        // LOGIN_REQUIRED / anti-bot responses. Keep direct extraction first,
        // then automatically start the existing media-request capture path.
        // The captured rendition is handed to the same play/download chooser.
        if (isYouTubeUrl(pageUrl)) {
            sharedBrowserCaptureMode = true;
            fallbackStreamCaptured = false;
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            openHiddenSharedBrowserCapture(pageUrl);
            Toast.makeText(this,
                    "جاري تشغيل محرك الالتقاط المخفي واستخراج مسارات الفيديو والصوت...",
                    Toast.LENGTH_LONG).show();

            return;
        }
        // Facebook share/r URLs frequently return HTTP 400 from the lightweight
        // mobile/mbasic endpoints even when the public Reel is viewable in a browser.
        // Fall back to the existing in-app WebView capture engine automatically,
        // so the user does not have to dismiss an error and reopen the same page.
        boolean facebookShareReel = false;
        try {
            Uri failedUri = Uri.parse(pageUrl == null ? "" : pageUrl);
            String host = failedUri.getHost() == null ? "" : failedUri.getHost().toLowerCase(Locale.ROOT);
            String path = failedUri.getPath() == null ? "" : failedUri.getPath().toLowerCase(Locale.ROOT);
            boolean facebookHost = host.equals("facebook.com") || host.endsWith(".facebook.com")
                    || host.equals("fb.watch") || host.endsWith(".fb.watch");
            // Facebook has separate short-link families for Reels (/share/r/)
            // and ordinary video posts (/share/v/). Both can return HTTP 400 from
            // the lightweight mobile endpoints, so route either through the same
            // in-app WebView media-request capture engine.
            boolean facebookShareVideo = path.startsWith("/share/r/")
                    || path.startsWith("/share/v/")
                    || path.startsWith("/reel/")
                    || path.startsWith("/watch/")
                    || path.startsWith("/videos/");
            facebookShareReel = facebookHost && facebookShareVideo;
        } catch (Exception ignored) { }
        if (facebookShareReel) {
            sharedBrowserCaptureMode = true;
            fallbackStreamCaptured = false;
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            openHiddenSharedBrowserCapture(pageUrl);
            Toast.makeText(this,
                    "جاري التقاط مسارات الفيديو والصوت من Facebook في الخلفية...",
                    Toast.LENGTH_LONG).show();

            return;
        }
        // Instagram share links (/share/<code>) are short redirect pages, not
        // canonical media pages. Lightweight extractors may receive only the
        // redirect shell and report that no direct video URL exists. Open the
        // final page in Receiver's WebView and capture the actual CDN requests
        // made by Instagram's player; the shared chooser then pairs video/audio
        // tracks and exposes the same play/download quality actions as other sites.
        boolean instagramVideoShare = false;
        try {
            Uri failedUri = Uri.parse(pageUrl == null ? "" : pageUrl);
            String host = failedUri.getHost() == null ? "" : failedUri.getHost().toLowerCase(Locale.ROOT);
            String path = failedUri.getPath() == null ? "" : failedUri.getPath().toLowerCase(Locale.ROOT);
            boolean instagramHost = host.equals("instagram.com") || host.endsWith(".instagram.com");
            boolean instagramVideoPath = path.startsWith("/share/")
                    || path.startsWith("/reel/") || path.startsWith("/reels/")
                    || path.startsWith("/p/") || path.startsWith("/tv/");
            instagramVideoShare = instagramHost && instagramVideoPath;
        } catch (Exception ignored) { }
        if (instagramVideoShare) {
            instagramCaptureWaitAttempts = 0;
            sharedBrowserCaptureMode = true;
            fallbackStreamCaptured = false;
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            openHiddenSharedBrowserCapture(pageUrl);
            Toast.makeText(this,
                    "جاري التقاط مسارات الفيديو والصوت من Instagram في الخلفية...",
                    Toast.LENGTH_LONG).show();

            return;
        }
        // Threads share links may resolve to a page shell whose embedded media
        // JSON is not present in the anonymous HTML response. Keep direct parsing
        // first, then reuse the same WebView network-capture path used by other
        // social platforms; captured video/audio candidates feed the common chooser.
        boolean threadsShare = false;
        try {
            Uri failedUri = Uri.parse(pageUrl == null ? "" : pageUrl);
            String host = failedUri.getHost() == null ? "" : failedUri.getHost().toLowerCase(Locale.ROOT);
            String path = failedUri.getPath() == null ? "" : failedUri.getPath().toLowerCase(Locale.ROOT);
            threadsShare = (host.equals("threads.com") || host.endsWith(".threads.com")
                    || host.equals("threads.net") || host.endsWith(".threads.net"))
                    && (path.startsWith("/share/") || path.startsWith("/t/") || path.startsWith("/@"));
        } catch (Exception ignored) { }
        if (threadsShare) {
            sharedBrowserCaptureMode = true;
            fallbackStreamCaptured = false;
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            openHiddenSharedBrowserCapture(pageUrl);
            Toast.makeText(this,
                    "جاري التقاط مسارات الفيديو والصوت من Threads في الخلفية...",
                    Toast.LENGTH_LONG).show();

            return;
        }
        // X/Twitter posts can expose the video only after the page player requests
        // video.twimg.com HLS/MP4 renditions. Reuse the shared capture engine so
        // separate audio/video tracks reach the same quality and download chooser.
        boolean xPost = false;
        try {
            Uri failedUri = Uri.parse(pageUrl == null ? "" : pageUrl);
            String host = failedUri.getHost() == null ? "" : failedUri.getHost().toLowerCase(Locale.ROOT);
            String path = failedUri.getPath() == null ? "" : failedUri.getPath().toLowerCase(Locale.ROOT);
            xPost = (host.equals("x.com") || host.endsWith(".x.com")
                    || host.equals("twitter.com") || host.endsWith(".twitter.com"))
                    && (path.startsWith("/")) && (path.contains("/status/") || path.startsWith("/i/web/"));
        } catch (Exception ignored) { }
        if (xPost) {
            sharedBrowserCaptureMode = true;
            fallbackStreamCaptured = false;
            synchronized (sharedBrowserCaptureLock) {
                sharedBrowserCaptureCandidates.clear();
            }
            sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
            openHiddenSharedBrowserCapture(pageUrl);
            Toast.makeText(this,
                    "جاري التقاط مسارات الفيديو والصوت من X في الخلفية...",
                    Toast.LENGTH_LONG).show();

            return;
        }
        showFailureReportActions(pageUrl, reason, false);
    }

    private boolean isHttpUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            String scheme = uri.getScheme();
            return uri.getHost() != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (Exception ignored) {
            return false;
        }
    }

    // Network media protocols accepted by the native player. Keep ordinary page/API
    // fetching HTTP(S)-only; RTSP is accepted only as a playback source.
    private boolean isPlayableNetworkUrl(String value) {
        if (isHttpUrl(value)) return true;
        if (value == null || value.trim().isEmpty()) return false;
        try {
            Uri uri = Uri.parse(value.trim());
            return "rtsp".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    // Use an explicitly configured Cobalt instance; never hardcode an untrusted public API.
    private String resolveWithConfiguredCobalt(String pageUrl) {
        String configured = getSharedPreferences("receiver_settings", MODE_PRIVATE)
                .getString("cobalt_endpoint", "").trim();
        if (configured.isEmpty()) return null;
        // Try authorized/self-hosted Cobalt endpoints in order until one succeeds.
        String[] endpoints = configured.split("[,;\\s]+");
        for (String endpoint : endpoints) {
            if (!isHttpUrl(endpoint)) continue;
            String resolved = resolveWithCobaltEndpoint(pageUrl, endpoint);
            if (resolved != null) return resolved;
        }
        return null;
    }

    private String resolveWithCobaltEndpoint(String pageUrl, String endpoint) {
        HttpURLConnection api = null;
        try {
            api = (HttpURLConnection) new URL(endpoint).openConnection();
            api.setRequestMethod("POST");
            api.setConnectTimeout(8000);
            api.setReadTimeout(20000);
            api.setDoOutput(true);
            api.setRequestProperty("Content-Type", "application/json");
            api.setRequestProperty("Accept", "application/json");
            JSONObject request = new JSONObject();
            request.put("url", pageUrl);
            request.put("downloadMode", "auto");
            request.put("videoQuality", "1080");
            try (OutputStream out = api.getOutputStream()) {
                out.write(request.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = api.getResponseCode();
            if (code < 200 || code >= 300) {
                Log.w(TAG, "Cobalt API returned HTTP " + code);
                return null;
            }
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(api.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && body.length() < 1024 * 1024) body.append(line);
            }
            JSONObject response = new JSONObject(body.toString());
            String state = response.optString("status", "");
            String mediaUrl = response.optString("url", "");
            if (("tunnel".equals(state) || "redirect".equals(state))
                    && isHttpUrl(mediaUrl)) {
                return mediaUrl;
            }

            // Cobalt can return a picker for posts containing several media items.
            // Prefer an explicit video entry; if the API omits item types, use the
            // first valid HTTP(S) item rather than discarding the entire post.
            if ("picker".equals(state)) {
                org.json.JSONArray picker = response.optJSONArray("picker");
                if (picker != null) {
                    String firstValid = null;
                    for (int i = 0; i < picker.length(); i++) {
                        JSONObject item = picker.optJSONObject(i);
                        if (item == null) continue;
                        String candidate = item.optString("url", "");
                        String type = item.optString("type", "").toLowerCase(Locale.ROOT);
                        if (!isHttpUrl(candidate)) continue;
                        if (type.contains("video")) return candidate;
                        if (type.isEmpty() && firstValid == null) firstValid = candidate;
                    }
                    if (firstValid != null) return firstValid;
                }
            }
            Log.w(TAG, "Cobalt response is not a direct media URL; status=" + state);
        } catch (Exception e) {
            Log.w(TAG, "Cobalt API request failed", e);
        } finally {
            if (api != null) api.disconnect();
        }
        return null;
    }

    // Raw whitespace is not valid inside an HTTP URL and some Drama Live
    // endpoints accidentally arrive with spaces inserted by the source app.
    // Remove literal ASCII whitespace only; preserve encoded values such as %20.
    private String normalizeIncomingHttpUrl(String value) {
        if (value == null) return null;
        StringBuilder normalized = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch > 0x20 && ch != 0x7F) normalized.append(ch);
        }
        return normalized.toString();
    }

    // natively play media URLs; resolve page URLs to a direct stream instead of opening another app.
    private void queueIncomingMedia(String mediaUrl, String audioUrl) {
        queueIncomingMedia(mediaUrl, audioUrl, java.util.Collections.emptyMap());
    }

    private void queueIncomingMedia(String mediaUrl, String audioUrl, java.util.Map<String, String> headers) {
        queueIncomingMedia(mediaUrl, audioUrl, headers, null);
    }


    private boolean isLikelySeparateAudioTrack(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("mp4a_")
                || (lower.contains("vencode_tag=") && lower.contains("audio"))
                || lower.contains("mime=audio")
                || lower.contains("audio_track")) {
            return true;
        }
        try {
            Uri uri = Uri.parse(value);
            String mime = uri.getQueryParameter("mime");
            if (mime != null && mime.toLowerCase(Locale.ROOT).startsWith("audio/")) {
                return true;
            }
            String type = uri.getQueryParameter("type");
            if (type != null && type.toLowerCase(Locale.ROOT).startsWith("audio/")) {
                return true;
            }
            String path = uri.getPath();
            if (path == null) return false;
            String lowerPath = path.toLowerCase(Locale.ROOT);
            int dot = lowerPath.lastIndexOf('.');
            if (dot < 0 || dot == lowerPath.length() - 1) return false;
            String extension = lowerPath.substring(dot + 1);
            return "m4a".equals(extension) || "aac".equals(extension)
                    || "mp3".equals(extension) || "oga".equals(extension)
                    || "ogg".equals(extension) || "opus".equals(extension)
                    || "wav".equals(extension) || "flac".equals(extension)
                    || "wma".equals(extension) || "aiff".equals(extension)
                    || "aif".equals(extension) || "amr".equals(extension);
        } catch (Exception ignored) {
            return false;
        }
    }

    private void queueIncomingMedia(String mediaUrl, String audioUrl,
                                    java.util.Map<String, String> headers, String sourceUrl) {
        MediaFormatRepairPipeline oldRepair = mediaFormatRepairPipeline;
        mediaFormatRepairPipeline = null;
        if (oldRepair != null) oldRepair.stop();
        mediaFormatRepairAttemptedUrl = "";
        mediaUrl = normalizeIncomingHttpUrl(mediaUrl);
        audioUrl = normalizeIncomingHttpUrl(audioUrl);
        sourceUrl = normalizeIncomingHttpUrl(sourceUrl);
        boolean incomingWvcProxy = isWvcProxyIndexUrl(mediaUrl);
        if (incomingWvcProxy) {
            Log.w(TAG, "WVC proxy shell intercepted at queue entry; sourceUrlPresent="
                    + (isHttpUrl(sourceUrl) && !isWvcProxyIndexUrl(sourceUrl))
                    + ", endpointHost=" + Uri.parse(mediaUrl).getHost()
                    + ", endpointPort=" + Uri.parse(mediaUrl).getPort());
        }
        String originalMediaCandidate = mediaUrl;
        // A queued transport command belongs to the previous SetAVTransportURI
        // request unless a new Play/Pause/Stop arrives after this request begins.
        synchronized (playerLock) {
            pendingDlnaTransportCommand = "";
            pendingDlnaSeekPositionMs = -1L;
        }
        externalVlcFallbackLaunched = false;
        extractionStatus = "preparing";
        playbackStatusMessage = "استلم أبو عزت ريسيفر الرابط؛ جاري تجهيز الفيديو. لم يبدأ التشغيل بعد.";
        persistExtractionState();
        pendingBrowserUrl = "";
        if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);

        if (mediaUrl != null && !mediaUrl.trim().isEmpty() && !isPlayableNetworkUrl(mediaUrl)) mediaUrl = null;
        // Separate audio renditions remain HTTP(S); RTSP carries its own session tracks.
        if (audioUrl != null && !audioUrl.trim().isEmpty() && !isHttpUrl(audioUrl)) audioUrl = null;
        if (audioUrl == null && isLikelySeparateAudioTrack(mediaUrl)) {
            audioUrl = mediaUrl;
            mediaUrl = null;
        }
        if ((mediaUrl == null || mediaUrl.trim().isEmpty())
                && (audioUrl == null || audioUrl.trim().isEmpty())) {
            String failedSource = isHttpUrl(sourceUrl) ? sourceUrl
                    : (isHttpUrl(originalMediaCandidate) ? originalMediaCandidate : "");
            if (!failedSource.isEmpty()) {
                originalIncomingMediaUrl = failedSource;
                String reason = "تعذر تجهيز رابط الوسائط المستلم؛ جاري تحويل الرابط الأصلي إلى VLC.";
                recordReceiverFailure("استخراج الرابط", failedSource, "", reason);
                launchExternalVlcFallback(failedSource);
            }
            return;
        }

        boolean incomingVideo = mediaUrl != null && !mediaUrl.trim().isEmpty();
        boolean incomingAudio = audioUrl != null && !audioUrl.trim().isEmpty();
        // A new video (or a duplicate audio rendition) starts a separate capture
        // rather than merging unrelated items into the current pending item.
        if (pendingPlayback != null && incomingVideo
                && pendingVisualUrl != null && !pendingVisualUrl.isEmpty()) {
            dispatchPendingIncomingMedia();
        } else if (pendingPlayback != null && incomingAudio
                && pendingAudioUrl != null && !pendingAudioUrl.isEmpty()) {
            dispatchPendingIncomingMedia();
        }

        if (incomingVideo) pendingVisualUrl = mediaUrl;
        if (incomingAudio) pendingAudioUrl = audioUrl;
        // Replace request context on every incoming item. Never let headers or a
        // source page from a previous TikTok stream leak into a new playback.
        pendingPlaybackHeaders = headers == null
                ? new java.util.LinkedHashMap<>()
                : new java.util.LinkedHashMap<>(headers);
        pendingPlaybackSourceUrl = sourceUrl == null ? "" : sourceUrl;

        if (pendingPlayback != null) mediaHandler.removeCallbacks(pendingPlayback);
        pendingPlayback = this::dispatchPendingIncomingMedia;
        mediaHandler.postDelayed(pendingPlayback, 700L);
    }

    private void dispatchPendingIncomingMedia() {
        String mediaUrl = pendingVisualUrl;
        String audioUrl = pendingAudioUrl;
        java.util.Map<String, String> headers = pendingPlaybackHeaders == null
                ? java.util.Collections.emptyMap()
                : new java.util.LinkedHashMap<>(pendingPlaybackHeaders);
        String sourceUrl = pendingPlaybackSourceUrl;
        if (pendingPlayback != null) mediaHandler.removeCallbacks(pendingPlayback);
        pendingPlayback = null;
        pendingVisualUrl = null;
        pendingAudioUrl = null;
        pendingPlaybackHeaders = java.util.Collections.emptyMap();
        pendingPlaybackSourceUrl = null;
        processIncomingMedia(mediaUrl, audioUrl, headers, sourceUrl);
    }

    private void processIncomingMedia(String mediaUrl, String audioUrl,
                                      java.util.Map<String, String> headers, String sourceUrl) {
        String originalMediaUrl = mediaUrl;
        String originalAudioUrl = audioUrl;
        originalIncomingMediaUrl = sourceUrl != null && !sourceUrl.trim().isEmpty()
                ? sourceUrl : (mediaUrl == null ? (audioUrl == null ? "" : audioUrl) : mediaUrl);
        sourcePageRetryAttempted = false;
        currentPlaybackFallbackUrl = isYouTubeUrl(sourceUrl) ? sourceUrl
                : (isYouTubeUrl(mediaUrl) ? mediaUrl : "");
        boolean hasMedia = mediaUrl != null && !mediaUrl.trim().isEmpty();
        boolean hasAudio = audioUrl != null && !audioUrl.trim().isEmpty();

        // Never trust WVC's video/mp4 response header for its local /proxy/.../index.html
        // shell. Resolve the original source page when supplied; otherwise send the
        // proxy endpoint through page extraction instead of feeding HTML to Media3.
        if (hasMedia && isWvcProxyIndexUrl(mediaUrl)) {
            String pageToResolve = isHttpUrl(sourceUrl) && !isWvcProxyIndexUrl(sourceUrl)
                    ? sourceUrl : mediaUrl;
            extractionInProgress = true;
            extractionStatus = "wvc_proxy_page_detected";
            playbackStatusMessage = "وصل رابط وسيط من Web Video Caster؛ جاري تحليل الصفحة بدل تشغيلها كملف MP4.";
            persistExtractionState();
            Log.w(TAG, "WVC proxy index endpoint detected; bypassing Media3 direct playback.");
            resolveSharedVideoToStream(pageToResolve);
            return;
        }

        // TikTok LIVE pull-* URLs are already extracted, signed CDN streams.
        // Do not discard them and re-resolve the source page (which can lose the
        // captured media URL and its request headers). Keep the legacy page refresh
        // behavior only for standard TikTok video CDN URLs.
        if (hasMedia && !hasAudio && isTikTokCdnVideoUrl(mediaUrl)
                && !isTikTokLiveCdnVideoUrl(mediaUrl)
                && !isTikTokSignedMp4CdnUrl(mediaUrl)
                && isTikTokSourcePageUrl(sourceUrl)) {
            resolveSharedVideoToStream(sourceUrl);
            return;
        }
        if (!hasMedia && !hasAudio) {
            if ((originalMediaUrl != null && !originalMediaUrl.trim().isEmpty())
                    || (originalAudioUrl != null && !originalAudioUrl.trim().isEmpty())) {
                String reason = "الرابط المستلم لم يكن عنوان HTTP/HTTPS صالحًا أو لم يكن مدعومًا.";
                recordReceiverFailure("استلام الرابط", originalIncomingMediaUrl, "", reason);
                if (isHttpUrl(originalIncomingMediaUrl)) {
                    launchExternalVlcFallback(originalIncomingMediaUrl);
                } else {
                    Toast.makeText(this, "رابط غير مدعوم؛ استخدم رابط HTTP أو HTTPS صالحًا.", Toast.LENGTH_LONG).show();
                }
            }
            return;
        }
        // Preserve the legacy live-provider HLS route before NewPipe or generic
        // extractors get a chance to interpret this provider-specific endpoint as
        // an HTML page and fetch its rotating JavaScript player bundle.
        if (hasMedia && !hasAudio && isKnownHtmlHlsPlaylistUrl(mediaUrl)
                && !isWvcProxyIndexUrl(mediaUrl)) {
            extractionInProgress = false;
            extractionAttemptCount = 0;
            extractionStatus = "known_html_hls_direct";
            playbackStatusMessage = "تم التعرف على مسار البث المباشر؛ جاري تمريره إلى مشغّل HLS.";
            persistExtractionState();
            Log.i(TAG, "Routing known live-provider index endpoint directly before NewPipe/page extractors.");
            playContent(mediaUrl, null, headers);
            return;
        }

        // A known index.html endpoint may be either an HLS manifest served from an
        // .html path or a real HTML player shell. Inspect it before choosing playback.
        if (hasMedia && isDirectStreamUrl(mediaUrl)) {
            extractionInProgress = false;
            extractionAttemptCount = 0;
            extractionStatus = "preparing";
            playbackStatusMessage = "تم تحديد رابط مباشر؛ جاري تحميله في مشغّل الفيديو.";
            persistExtractionState();
        }
        if (hasMedia && !isImageUrl(mediaUrl) && !isDirectStreamUrl(mediaUrl)
                && !isPhoneLocalMediaUrl(mediaUrl) && !hasAudio
                && (mediaUrl.startsWith("http://") || mediaUrl.startsWith("https://"))) {
            if (isYouTubeUrl(mediaUrl)) {
                extractYouTubeOnReceiver(mediaUrl, headers);
            } else if (isSocialVideoUrl(mediaUrl)) {
                // Social pages use the social-specific extractor plus the generic
                // page parser as fallback; do not invoke social extraction for every site.
                resolveSharedVideoToStream(mediaUrl);
            } else if (NewPipeDirectExtractor.supportsUrl(mediaUrl)) {
                extractionInProgress = true;
                extractionStatus = "newpipe_extracting";
                playbackStatusMessage = "جاري استخراج رابط الوسائط من الخدمة المدعومة…";
                persistExtractionState();
                runOnUiThread(() -> {
                    if (receiverStatusText != null) receiverStatusText.setText("جاري استخراج رابط الفيديو…");
                });
                final String sourcePage = mediaUrl;
                NewPipeDirectExtractor.extract(sourcePage, new FastMediaExtractor.ExtractorCallback() {
                    @Override public void onSuccess(String video, String audio, String service) {
                        extractionInProgress = false;
                        extractionStatus = "newpipe_extracted";
                        playbackStatusMessage = "تم استخراج رابط مباشر بواسطة " + service;
                        persistExtractionState();
                        playContent(video, audio, headers);
                    }
                    @Override public void onError(String reason) {
                        extractionInProgress = false;
                        extractionStatus = "newpipe_failed";
                        playbackStatusMessage = "تعذر استخراج رابط الوسائط: " + reason;
                        persistExtractionState();
                        resolveSharedVideoToStream(sourcePage);
                    }
                });
            } else {
                resolveSharedVideoToStream(mediaUrl);
            }
            return;
        }
        playContent(mediaUrl, audioUrl, headers);
    }

    private void openYouTubeInTvApp(String videoUrl) {
        // Prefer an installed YouTube / SmartTube client so playback is handled by
        // the TV app rather than treating a YouTube page or googlevideo track as a
        // normal ExoPlayer URL.
        String[] preferredPackages = {
                "com.google.android.youtube.tv",
                "com.amazon.firetv.youtube",
                "com.google.android.youtube",
                "com.liskovsoft.smarttubetv",
                "com.liskovsoft.smarttubetv.beta"
        };
        for (String packageName : preferredPackages) {
            try {
                android.content.Intent target = new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, Uri.parse(videoUrl));
                target.setPackage(packageName);
                target.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(target);
                Log.i(TAG, "Opened YouTube URL with " + packageName);
                return;
            } catch (Exception ignored) {
                // Try the next known YouTube-compatible package.
            }
        }

        // No compatible TV app accepted the link. Keep the user inside Receiver:
        // its embedded WebView can inspect the page and hand a discovered stream
        // to the existing ExoPlayer fallback path.
        Log.i(TAG, "No installed YouTube app accepted the URL; opening Receiver browser");
        pendingBrowserUrl = videoUrl;
        try {
            openTvBrowser();
            Toast.makeText(this,
                    "لا يوجد تطبيق YouTube متوافق؛ جاري فتح الفيديو داخل متصفح الريسيفر.",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.w(TAG, "Receiver browser fallback failed for YouTube", e);
            Toast.makeText(this, "تعذّر فتح فيديو YouTube داخل الريسيفر.", Toast.LENGTH_LONG).show();
        }
    }

    private boolean isImageUrl(String url) {
        if (url == null) {
            return false;
        }

        try {
            String path = Uri.parse(url).getPath();

            if (path == null) {
                return false;
            }

            path = path.toLowerCase(Locale.ROOT);

            String lowerUrl = url.toLowerCase(Locale.ROOT);
            String decodedUrl = Uri.decode(lowerUrl);
            String query = Uri.parse(url).getQuery();
            String lowerQuery = query == null ? "" : query.toLowerCase(Locale.ROOT);
            boolean imageMimeParameter = decodedUrl.contains("media_type=image/")
                    || decodedUrl.contains("mime=image/")
                    || lowerQuery.contains("media_type=image/")
                    || lowerQuery.contains("mime=image/");
            return path.endsWith(".jpg")
                    || path.endsWith(".jpeg")
                    || path.endsWith(".png")
                    || path.endsWith(".webp")
                    || path.endsWith(".gif")
                    || path.endsWith(".bmp")
                    || path.endsWith(".avif")
                    || path.endsWith(".heic")
                    || path.endsWith(".heif")
                    || path.endsWith(".tif")
                    || path.endsWith(".tiff")
                    || lowerQuery.matches(".*(?:format|fm|type)=(?:jpg|jpeg|png|webp|gif|bmp|avif|heic|heif)(?:&.*)?")
                    || imageMimeParameter
                    || lowerUrl.matches(".*[?&](?:media_type|mime)=image%2f[a-z0-9.+-]+.*");

        } catch (Exception e) {
            return false;
        }
    }

    private boolean handleImageRemoteKey(int keyCode) {
        if (imageView == null || imageView.getVisibility() != View.VISIBLE) return false;
        if (playerSettingsButton != null && playerSettingsButton.hasFocus()) return false;
        if (keyCode == android.view.KeyEvent.KEYCODE_BACK || keyCode == android.view.KeyEvent.KEYCODE_ESCAPE) {
            resetImageTransform();
            hideImage();
            showWelcome();
            return true;
        }
        boolean wasVisible = imageControlsVisible;
        showImageControls();
        if (!wasVisible || (playerSettingsButton != null && !playerSettingsButton.hasFocus())) {
            if (playerSettingsButton != null) playerSettingsButton.requestFocus();
            return true;
        }
        switch (keyCode) {
            case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
            case android.view.KeyEvent.KEYCODE_ENTER:
                if (imageZoomScale > 1.0f) resetImageTransform();
                else { imageZoomScale = 2.0f; applyImageTransform(); }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_UP:
                if (imageZoomScale > 1.0f) { imagePanY += dp(35); applyImageTransform(); }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_DOWN:
                if (imageZoomScale > 1.0f) { imagePanY -= dp(35); applyImageTransform(); }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_LEFT:
                if (imageZoomScale > 1.0f) { imagePanX += dp(35); applyImageTransform(); }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_RIGHT:
                if (imageZoomScale > 1.0f) { imagePanX -= dp(35); applyImageTransform(); }
                return true;
            case android.view.KeyEvent.KEYCODE_BACK:
            case android.view.KeyEvent.KEYCODE_ESCAPE:
                resetImageTransform();
                hideImage();
                showWelcome();
                return true;
            default:
                return false;
        }
    }

    private void applyImageTransform() {
        if (imageView == null) return;
        imageView.setScaleX(imageZoomScale);
        imageView.setScaleY(imageZoomScale);
        imageView.setTranslationX(imagePanX);
        imageView.setTranslationY(imagePanY);
    }

    private void resetImageTransform() {
        imageZoomScale = 1.0f;
        imagePanX = 0f;
        imagePanY = 0f;
        applyImageTransform();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK
                && event.getAction() == android.view.KeyEvent.ACTION_UP) {
            if (activePopupWebView != null) {
                WebView popup = activePopupWebView;
                if (popup.canGoBack()) popup.goBack();
                else discardRequestedPopup(popup);
                return true;
            }
            if (pendingPopupWebView != null) {
                discardRequestedPopup(pendingPopupWebView);
                if (popupRequestDialog != null && popupRequestDialog.isShowing()) {
                    popupRequestDialog.dismiss();
                }
                return true;
            }
        }
        if (event.getAction() == android.view.KeyEvent.ACTION_DOWN
                && handleImageRemoteKey(event.getKeyCode())) {
            return true;
        }

        // Consistent hardware-remote controls while the native ExoPlayer surface is active.
        if (event.getAction() == android.view.KeyEvent.ACTION_DOWN
                && playerView != null && playerView.getVisibility() == View.VISIBLE
                && currentPlaybackHasVideo && player != null) {
            int key = event.getKeyCode();
            if (key == android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                togglePlaybackFromRemote();
                return true;
            }
            // OK/Enter is left to the focused native Play/Pause button or the
            // focused top-row action. DPAD arrows remain native focus navigation.
            if ((key == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                    || key == android.view.KeyEvent.KEYCODE_ENTER
                    || key == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)
                    && (!playerControllerVisible || getCurrentFocus() == null
                    || getCurrentFocus() == playerView)) {
                togglePlaybackFromRemote();
                return true;
            }
            if (key == android.view.KeyEvent.KEYCODE_DPAD_UP
                    || key == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                    || key == android.view.KeyEvent.KEYCODE_DPAD_LEFT
                    || key == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                showPlayerController();
            }
            if (key == android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                seekByConfiguredIncrement(1);
                return true;
            }
            if (key == android.view.KeyEvent.KEYCODE_MEDIA_REWIND) {
                seekByConfiguredIncrement(-1);
                return true;
            }
        }

        // Keep native focus for browser chrome/address input. On the page, the TV
        // remote controls a visible virtual pointer; OK sends a touch to the WebView.
        if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && isTvBrowserPageVisible()
                && (browserAddress == null || !browserAddress.hasFocus())) {
            int key = event.getKeyCode();
            WebView target = activePopupWebView != null ? activePopupWebView : fallbackWebView;
            if (target != null) {
                String direction = null;
                if (key == android.view.KeyEvent.KEYCODE_DPAD_UP) direction = "up";
                else if (key == android.view.KeyEvent.KEYCODE_DPAD_DOWN) direction = "down";
                else if (key == android.view.KeyEvent.KEYCODE_DPAD_LEFT) direction = "left";
                else if (key == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) direction = "right";
                if (direction != null) {
                    revealBrowserToolbar();
                    target.evaluateJavascript("window.__aboRemoteMove&&window.__aboRemoteMove('"
                            + direction + "');", null);
                    return true;
                }
                if (key == android.view.KeyEvent.KEYCODE_DPAD_CENTER
                        || key == android.view.KeyEvent.KEYCODE_ENTER
                        || key == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    target.evaluateJavascript("window.__aboRemoteActivate&&window.__aboRemoteActivate();", null);
                    return true;
                }
            }
        }

        // Fallback spatial focus navigation remains available for popup windows.
        if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && isTvBrowserPageVisible()
                && (browserAddress == null || !browserAddress.hasFocus())) {
            WebView target = activePopupWebView != null ? activePopupWebView : fallbackWebView;
            if (target != null) {
                String direction = null;
                switch (event.getKeyCode()) {
                    case android.view.KeyEvent.KEYCODE_DPAD_UP: direction = "up"; break;
                    case android.view.KeyEvent.KEYCODE_DPAD_DOWN: direction = "down"; break;
                    case android.view.KeyEvent.KEYCODE_DPAD_LEFT: direction = "left"; break;
                    case android.view.KeyEvent.KEYCODE_DPAD_RIGHT: direction = "right"; break;
                    case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
                    case android.view.KeyEvent.KEYCODE_ENTER:
                    case android.view.KeyEvent.KEYCODE_NUMPAD_ENTER:
                        target.evaluateJavascript("window.__aboRemoteActivate&&window.__aboRemoteActivate();", null);
                        return true;
                    case android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                        target.evaluateJavascript("window.__aboRemotePlayerCommand&&window.__aboRemotePlayerCommand('toggle');", null);
                        return true;
                    case android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                        target.evaluateJavascript("window.__aboRemotePlayerCommand&&window.__aboRemotePlayerCommand('forward');", null);
                        return true;
                    case android.view.KeyEvent.KEYCODE_MEDIA_REWIND:
                        target.evaluateJavascript("window.__aboRemotePlayerCommand&&window.__aboRemotePlayerCommand('rewind');", null);
                        return true;
                    case android.view.KeyEvent.KEYCODE_MENU:
                        target.evaluateJavascript("window.__aboRemotePlayerCommand&&window.__aboRemotePlayerCommand('settings');", null);
                        return true;
                    case android.view.KeyEvent.KEYCODE_INFO:
                    case android.view.KeyEvent.KEYCODE_ZOOM_IN:
                        target.evaluateJavascript("window.__aboRemotePlayerCommand&&window.__aboRemotePlayerCommand('fullscreen');", null);
                        return true;
                    default: break;
                }
                if (direction != null) {
                    target.evaluateJavascript("window.__aboRemoteMove&&window.__aboRemoteMove('" + direction + "');", null);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void applyPendingDlnaTransportCommand() {
        synchronized (playerLock) {
            if (player == null || (pendingDlnaTransportCommand.isEmpty()
                    && pendingDlnaSeekPositionMs < 0L)
                    || pendingPlayback != null
                    || player.getCurrentMediaItem() == null
                    || player.getCurrentMediaItem().localConfiguration == null) return;
            // STATE_READY can still arrive from the previous item after a new
            // SetAVTransportURI has updated currentPlaybackUrl. Apply the queued
            // command only when ExoPlayer confirms it has loaded that exact item.
            String loadedUrl = player.getCurrentMediaItem().localConfiguration.uri.toString();
            if (currentPlaybackUrl == null || currentPlaybackUrl.isEmpty()
                    || !currentPlaybackUrl.equals(loadedUrl)) {
                Log.d(TAG, "Keeping queued DLNA command until the requested media item is loaded");
                return;
            }
            long seekPositionMs = pendingDlnaSeekPositionMs;
            pendingDlnaSeekPositionMs = -1L;
            if (seekPositionMs >= 0L) {
                player.seekTo(seekPositionMs);
                Log.i(TAG, "Applied queued DLNA seek: positionMs=" + seekPositionMs);
            }
            String command = pendingDlnaTransportCommand;
            pendingDlnaTransportCommand = "";
            if (command.isEmpty()) return;
            switch (command) {
                case "dlna_play":
                    if (player.getPlaybackState() == Player.STATE_ENDED) player.seekToDefaultPosition();
                    player.play();
                    break;
                case "dlna_pause":
                    player.pause();
                    break;
                case "dlna_stop":
                    savePlaybackPositionLocked();
                    player.stop();
                    player.clearMediaItems();
                    currentPlaybackUrl = "";
                    hideImage();
                    showWelcome();
                    break;
                default:
                    Log.w(TAG, "Discarding unsupported queued DLNA command");
                    break;
            }
            Log.i(TAG, "Applied queued DLNA transport command: " + command);
        }
    }

    private void handleRemoteCommand(String command) {
        synchronized (playerLock) {
            boolean isDlnaSeek = command != null && command.startsWith("dlna_seek:");
            boolean isDlnaTransport = "dlna_play".equals(command)
                    || "dlna_pause".equals(command) || "dlna_stop".equals(command);
            if ((isDlnaTransport || isDlnaSeek)
                    && (player == null || pendingPlayback != null
                    || "preparing".equals(extractionStatus) || extractionInProgress)) {
                // DLNA controls belong to this Receiver session only. Never forward
                // them to Android's global media session while the requested item loads.
                if (isDlnaSeek) {
                    try {
                        pendingDlnaSeekPositionMs = Math.max(0L,
                                Long.parseLong(command.substring("dlna_seek:".length())));
                        Log.i(TAG, "Queued DLNA seek until Receiver media is ready");
                    } catch (NumberFormatException invalidSeek) {
                        Log.w(TAG, "Ignoring invalid queued DLNA seek command");
                    }
                } else {
                    pendingDlnaTransportCommand = command;
                    Log.i(TAG, "Queued DLNA transport command until Receiver player is ready: " + command);
                }
                return;
            }
            // Volume buttons control Fire TV's system/media volume, not ExoPlayer's
            // per-player gain. FLAG_SHOW_UI asks Fire OS to display its volume panel.
            if ("volume_up".equals(command) || "volume_down".equals(command) || "mute".equals(command)) {
                android.media.AudioManager audioManager =
                        (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                if (audioManager != null) {
                    int adjustment = "volume_up".equals(command)
                            ? android.media.AudioManager.ADJUST_RAISE
                            : "volume_down".equals(command)
                            ? android.media.AudioManager.ADJUST_LOWER
                            : android.media.AudioManager.ADJUST_TOGGLE_MUTE;
                    audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                            adjustment,
                            android.media.AudioManager.FLAG_SHOW_UI
                                    | android.media.AudioManager.FLAG_PLAY_SOUND);
                }
                return;
            }

            if (command.startsWith("dlna_volume:")) {
                try {
                    int percent = Math.max(0, Math.min(100,
                            Integer.parseInt(command.substring("dlna_volume:".length()))));
                    android.media.AudioManager audioManager =
                            (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                    boolean systemVolumeApplied = false;
                    if (audioManager != null && !audioManager.isVolumeFixed()) {
                        int maxVolume = audioManager.getStreamMaxVolume(
                                android.media.AudioManager.STREAM_MUSIC);
                        int targetVolume = Math.round(maxVolume * (percent / 100f));
                        audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                targetVolume,
                                android.media.AudioManager.FLAG_SHOW_UI
                                        | android.media.AudioManager.FLAG_PLAY_SOUND);
                        systemVolumeApplied = true;
                    }
                    // Use Fire TV's system media-volume path whenever the device exposes
                    // adjustable system volume. Only fixed-volume devices need player gain.
                    if (player != null) player.setVolume(systemVolumeApplied ? 1f : percent / 100f);
                    getSharedPreferences("AboEzzatDlnaState", MODE_PRIVATE).edit()
                            .putLong("volume_percent", percent).apply();
                    Log.i(TAG, "DLNA volume applied: percent=" + percent
                            + ", systemVolume=" + systemVolumeApplied);
                } catch (Exception volumeError) {
                    Log.w(TAG, "Could not apply DLNA volume", volumeError);
                }
                return;
            }

            if (isDlnaSeek) {
                try {
                    long seekMs = Math.max(0L,
                            Long.parseLong(command.substring("dlna_seek:".length())));
                    if (player != null && player.getCurrentMediaItem() != null
                            && player.getCurrentMediaItem().localConfiguration != null) {
                        player.seekTo(seekMs);
                        Log.i(TAG, "Applied DLNA seek to Receiver player: positionMs=" + seekMs);
                    } else {
                        Log.w(TAG, "Ignoring DLNA seek because Receiver has no loaded media item");
                    }
                } catch (NumberFormatException invalidSeek) {
                    Log.w(TAG, "Ignoring invalid DLNA seek command");
                }
                return;
            }

            if (player == null) {
                // If playback is happening in another TV app (for example SmartTube),
                // route media keys through Android's active media-session system.
                // Volume is handled at system level as well, because ExoPlayer may not exist.
                android.media.AudioManager audioManager =
                        (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                if ("volume_up".equals(command) || "volume_down".equals(command) || "mute".equals(command)) {
                    if (audioManager != null) {
                        if ("volume_up".equals(command)) {
                            audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                    android.media.AudioManager.ADJUST_RAISE,
                                    android.media.AudioManager.FLAG_SHOW_UI | android.media.AudioManager.FLAG_PLAY_SOUND);
                        } else if ("volume_down".equals(command)) {
                            audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                    android.media.AudioManager.ADJUST_LOWER,
                                    android.media.AudioManager.FLAG_SHOW_UI | android.media.AudioManager.FLAG_PLAY_SOUND);
                        } else {
                            audioManager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                    android.media.AudioManager.ADJUST_TOGGLE_MUTE,
                                    android.media.AudioManager.FLAG_SHOW_UI | android.media.AudioManager.FLAG_PLAY_SOUND);
                        }
                    }
                    return;
                }
                int keyCode;
                switch (command) {
                    // DLNA transport commands must never control another app's
                    // active Android media session.
                    case "play_pause":
                        keyCode = android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                        break;
                    case "rw":
                        keyCode = android.view.KeyEvent.KEYCODE_MEDIA_REWIND;
                        break;
                    case "ff":
                        keyCode = android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
                        break;
                    case "stop":
                        keyCode = android.view.KeyEvent.KEYCODE_MEDIA_STOP;
                        break;
                    case "previous":
                        keyCode = android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS;
                        break;
                    case "next":
                        keyCode = android.view.KeyEvent.KEYCODE_MEDIA_NEXT;
                        break;
                    default:
                        Log.w(TAG, "Unsupported remote command with no local player: " + command);
                        return;
                }
                if (audioManager != null) {
                    long now = android.os.SystemClock.uptimeMillis();
                    android.view.KeyEvent down = new android.view.KeyEvent(
                            now, now, android.view.KeyEvent.ACTION_DOWN, keyCode, 0);
                    android.view.KeyEvent up = new android.view.KeyEvent(
                            now, now, android.view.KeyEvent.ACTION_UP, keyCode, 0);
                    audioManager.dispatchMediaKeyEvent(down);
                    audioManager.dispatchMediaKeyEvent(up);
                    Log.i(TAG, "Dispatched remote media key to Android media session: " + command);
                } else {
                    Log.w(TAG, "No AudioManager available for remote command: " + command);
                }
                return;
            }
            switch (command) {
                case "dlna_play":
                    if (player.getPlaybackState() == Player.STATE_ENDED) player.seekToDefaultPosition();
                    player.play();
                    break;
                case "dlna_pause":
                    player.pause();
                    break;
                case "dlna_stop":
                    savePlaybackPositionLocked();
                    player.stop();
                    player.clearMediaItems();
                    currentPlaybackUrl = "";
                    hideImage();
                    showWelcome();
                    break;
                case "play_pause":
                    if (player.isPlaying()) {
                        player.pause();
                    } else {
                        // ExoPlayer remains in STATE_ENDED after a video finishes.
                        // Calling play() alone does not rewind an ended item.
                        if (player.getPlaybackState() == Player.STATE_ENDED) {
                            player.seekToDefaultPosition();
                        }
                        player.play();
                    }
                    break;
                case "rw":
                    player.seekTo(Math.max(0L, player.getCurrentPosition() - 10000L));
                    break;
                case "ff":
                    long duration = player.getDuration();
                    long target = player.getCurrentPosition() + 10000L;
                    player.seekTo(duration > 0 ? Math.min(target, duration) : target);
                    break;
                case "stop":
                    savePlaybackPositionLocked();
                    player.stop();
                    player.clearMediaItems();
                    currentPlaybackUrl = "";
                    // Stop means close the current video/image and return to the
                    // receiver home screen, while keeping the HTTP server alive.
                    hideImage();
                    showWelcome();
                    break;
                case "previous":
                case "prev":
                    if (managedQueueActive) {
                        if (managedPlaybackQueueIndex > 0) {
                            managedPlaybackQueueIndex--;
                            playManagedQueueItem();
                        } else {
                            Toast.makeText(this, "ده أول فيديو في قائمة التشغيل", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        playQueueRelative(-1);
                    }
                    break;
                case "next":
                    if (managedQueueActive) {
                        advanceManagedQueue();
                    } else {
                        playQueueRelative(1);
                    }
                    break;
                // System volume commands are handled before player-specific controls.
                default:
                    Log.w(TAG, "Unsupported remote command: " + command);
                    break;
            }
        }
    }

    private void stopCurrentPlayer() {
        stopTikTokFfmpegPipeline();
        // Cancel startup buffering even if the player was already released/null.
        if (pendingStartupPlayback != null) {
            startupBufferHandler.removeCallbacks(pendingStartupPlayback);
            pendingStartupPlayback = null;
        }
        synchronized (playerLock) {
            if (player != null) {
                savePlaybackPositionLocked();
                player.stop();
                player.clearMediaItems();
            }
        }
        // Preserve the last saved position; do not overwrite it with position zero on shutdown.
        currentPlaybackUrl = "";
    }

    private void rememberPlaybackUrl(String url) {
        if (url == null || url.trim().isEmpty() || isCastMediaPortUrl(url)) return;
        if (playbackQueueIndex >= 0 && playbackQueueIndex < playbackQueue.size()
                && url.equals(playbackQueue.get(playbackQueueIndex))) return;
        if (playbackQueueIndex >= 0 && playbackQueueIndex < playbackQueue.size() - 1) {
            playbackQueue.subList(playbackQueueIndex + 1, playbackQueue.size()).clear();
        }
        if (!playbackQueue.isEmpty() && playbackQueue.get(playbackQueue.size() - 1).equals(url)) {
            playbackQueueIndex = playbackQueue.size() - 1;
            return;
        }
        playbackQueue.add(url);
        playbackQueueIndex = playbackQueue.size() - 1;
        // Persist a bounded history so recent items survive app restarts.
        if (playbackQueue.size() > 100) {
            playbackQueue.remove(0);
            playbackQueueIndex = Math.max(0, playbackQueueIndex - 1);
        }
        savePlaybackHistory();
    }

    private void loadPlaybackHistory() {
        if (playbackPrefs == null) return;
        String raw = playbackPrefs.getString("recent_playback_urls", "[]");
        try {
            org.json.JSONArray array = new org.json.JSONArray(raw);
            playbackQueue.clear();
            for (int i = 0; i < array.length() && playbackQueue.size() < 100; i++) {
                String url = array.optString(i, "");
                if (isHttpUrl(url) && !isCastMediaPortUrl(url) && !playbackQueue.contains(url)) playbackQueue.add(url);
            }
            playbackQueueIndex = playbackQueue.size() - 1;
            loadPlaybackHistoryItems();
            // Remove any previously persisted bearer-token media URLs from both history stores.
            savePlaybackHistory();
            savePlaybackHistoryItems();

        } catch (Exception e) {
            Log.w(TAG, "Unable to load playback history", e);
            playbackQueue.clear();
            playbackQueueIndex = -1;
        }
    }


    private String historyTitleForUrl(String url) {
        try {
            Uri uri = Uri.parse(url);
            String path = uri.getLastPathSegment();
            if (path != null && !path.trim().isEmpty()) {
                path = path.replaceAll("[._-]+", " ").trim();
                if (path.length() > 52) path = path.substring(0, 49) + "...";
                return path;
            }
            return uri.getHost() == null ? "فيديو محفوظ" : uri.getHost();
        } catch (Exception e) {
            return "فيديو محفوظ";
        }
    }

    private void loadPlaybackHistoryItems() {
        playbackHistoryItems.clear();
        try {
            org.json.JSONArray array = new org.json.JSONArray(
                    playbackPrefs.getString("recent_playback_items", "[]"));
            for (int i = 0; i < array.length() && playbackHistoryItems.size() < 100; i++) {
                org.json.JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String video = item.optString("video", "");
                String audio = item.optString("audio", "");
                String title = item.optString("title", "");
                java.util.Map<String, String> headers = new java.util.LinkedHashMap<>();
                org.json.JSONObject storedHeaders = item.optJSONObject("headers");
                if (storedHeaders != null) {
                    java.util.Iterator<String> names = storedHeaders.keys();
                    while (names.hasNext()) {
                        String key = names.next();
                        String value = storedHeaders.optString(key, "");
                        if (!value.isEmpty()) headers.put(key, value);
                    }
                }
                if ((isHttpUrl(video) && !isCastMediaPortUrl(video))
                        || (isHttpUrl(audio) && !isCastMediaPortUrl(audio))) {
                    if (!isHttpUrl(video) || isCastMediaPortUrl(video)) video = "";
                    if (!isHttpUrl(audio) || isCastMediaPortUrl(audio)) audio = "";
                    playbackHistoryItems.add(new PlaybackHistoryItem(video, audio,
                            title.isEmpty() ? historyTitleForUrl(video.isEmpty() ? audio : video) : title,
                            headers));
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to load paired playback history", e);
        }
        // Migrate older single-URL history entries without losing them.
        if (playbackHistoryItems.isEmpty()) {
            for (int i = playbackQueue.size() - 1; i >= 0 && playbackHistoryItems.size() < 100; i--) {
                String url = playbackQueue.get(i);
                playbackHistoryItems.add(new PlaybackHistoryItem(url, "", historyTitleForUrl(url)));
            }
            savePlaybackHistoryItems();
        }
    }

    private void savePlaybackHistoryItems() {
        if (playbackPrefs == null) return;
        org.json.JSONArray array = new org.json.JSONArray();
        for (PlaybackHistoryItem item : playbackHistoryItems) {
            org.json.JSONObject object = new org.json.JSONObject();
            try {
                object.put("video", item.videoUrl);
                object.put("audio", item.audioUrl);
                object.put("title", item.title);
                org.json.JSONObject storedHeaders = new org.json.JSONObject();
                if (item.headers != null) {
                    for (java.util.Map.Entry<String, String> entry : item.headers.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null) {
                            storedHeaders.put(entry.getKey(), entry.getValue());
                        }
                    }
                }
                object.put("headers", storedHeaders);
                array.put(object);
            } catch (Exception ignored) { }
        }
        playbackPrefs.edit().putString("recent_playback_items", array.toString()).apply();
    }

    private java.util.Map<String, String> historySafeHeaders(java.util.Map<String, String> source) {
        java.util.Map<String, String> safe = new java.util.LinkedHashMap<>();
        if (source == null) return safe;
        for (java.util.Map.Entry<String, String> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            String key = entry.getKey().toLowerCase(Locale.ROOT);
            if (("user-agent".equals(key) || "referer".equals(key) || "origin".equals(key)
                    || "accept".equals(key) || "accept-language".equals(key))
                    && entry.getValue().length() <= 2048
                    && !entry.getValue().contains("\r") && !entry.getValue().contains("\n")) {
                safe.put(entry.getKey(), entry.getValue());
            }
        }
        return safe;
    }

    private void rememberPlaybackItem(String videoUrl, String audioUrl,
                                      java.util.Map<String, String> requestHeaders) {
        String video = isHttpUrl(videoUrl) && !isCastMediaPortUrl(videoUrl) ? videoUrl : "";
        String audio = isHttpUrl(audioUrl) && !isCastMediaPortUrl(audioUrl) ? audioUrl : "";
        if (video.isEmpty() && audio.isEmpty()) return;
        for (int i = playbackHistoryItems.size() - 1; i >= 0; i--) {
            PlaybackHistoryItem old = playbackHistoryItems.get(i);
            if (video.equals(old.videoUrl) && audio.equals(old.audioUrl)) {
                playbackHistoryItems.remove(i);
            }
        }
        String title = historyTitleForUrl(video.isEmpty() ? audio : video);
        playbackHistoryItems.add(new PlaybackHistoryItem(video, audio, title,
                historySafeHeaders(requestHeaders)));
        while (playbackHistoryItems.size() > 100) playbackHistoryItems.remove(0);
        savePlaybackHistoryItems();
    }


    private void loadPlaybackHistoryThumbnailAsync(PlaybackHistoryItem item, ImageView target) {
        if (item == null || target == null) return;
        final String sourceUrl = item.videoUrl == null || item.videoUrl.isEmpty()
                ? item.audioUrl : item.videoUrl;
        if (sourceUrl == null || sourceUrl.isEmpty()) return;
        target.setTag(sourceUrl);
        Thread worker = new Thread(() -> {
            Bitmap bitmap = null;
            // Thumbnails are reproducible previews; keep them in cache, never in persistent files.
            File directory = new File(getCacheDir(), "playback_history_thumbnails");
            if (!directory.exists()) directory.mkdirs();
            File cached = new File(directory, Integer.toHexString(sourceUrl.hashCode()) + ".jpg");
            try {
                if (cached.isFile() && cached.length() > 0) {
                    bitmap = BitmapFactory.decodeFile(cached.getAbsolutePath());
                }
                if (bitmap == null) {
                    MediaMetadataRetriever retriever = new MediaMetadataRetriever();
                    try {
                        retriever.setDataSource(sourceUrl, historySafeHeaders(item.headers));
                        Bitmap frame = retriever.getFrameAtTime(1_000_000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                        if (frame != null) {
                            int width = Math.min(320, frame.getWidth());
                            int height = Math.max(1, Math.round(frame.getHeight()
                                    * (width / (float) Math.max(1, frame.getWidth()))));
                            bitmap = Bitmap.createScaledBitmap(frame, width, height, true);
                            if (bitmap != frame) frame.recycle();
                            try (FileOutputStream output = new FileOutputStream(cached)) {
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output);
                                output.flush();
                            }
                            trimTemporaryDirectory(directory, 64L * 1024L * 1024L);
                        }
                    } finally {
                        retriever.release();
                    }
                }
            } catch (Exception e) {
                Log.d(TAG, "History thumbnail unavailable for this stream type");
            }
            final Bitmap result = bitmap;
            if (result != null) runOnUiThread(() -> {
                if (sourceUrl.equals(target.getTag()) && !isFinishing() && !isDestroyed()) {
                    target.setColorFilter(null);
                    target.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    target.setImageBitmap(result);
                }
            });
        }, "ReceiverHistoryThumbnail");
        worker.setDaemon(true);
        worker.start();
    }

    private String shortenHistoryUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost() == null ? "" : uri.getHost();
            String path = uri.getPath() == null ? "" : uri.getPath();
            String shortPath = path.length() > 26 ? "…" + path.substring(path.length() - 25) : path;
            return host + shortPath;
        } catch (Exception e) {
            return url.length() > 48 ? url.substring(0, 45) + "…" : url;
        }
    }

    private void showPlaybackHistory() {
        if (playbackHistoryItems.isEmpty()) {
            newReceiverDialogBuilder().setTitle("سجل المشاهدة")
                    .setMessage("لسه مفيش فيديوهات محفوظة. الفيديوهات اللي تشغّلها هتظهر هنا.")
                    .setPositiveButton("حسنًا", null).show();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(8));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = new TextView(this);
        heading.setText("آخر الفيديوهات");
        heading.setTextSize(18);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        heading.setTextColor(0xFFFFFFFF);
        header.addView(heading, new LinearLayout.LayoutParams(0, dp(48), 1f));
        TextView clear = new TextView(this);
        clear.setText("مسح السجل");
        clear.setTextSize(13);
        clear.setTextColor(0xFFFF8A80);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(dp(12), dp(8), dp(12), dp(8));
        clear.setBackgroundResource(android.R.drawable.list_selector_background);
        header.addView(clear, new LinearLayout.LayoutParams(-2, dp(44)));
        root.addView(header);
        View separator = new View(this);
        separator.setBackgroundColor(0x33FFFFFF);
        root.addView(separator, new LinearLayout.LayoutParams(-1, dp(1)));

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        java.util.ArrayList<PlaybackHistoryItem> recent = new java.util.ArrayList<>();
        for (int i = playbackHistoryItems.size() - 1; i >= 0; i--) recent.add(playbackHistoryItems.get(i));
        for (int i = 0; i < recent.size(); i++) {
            PlaybackHistoryItem item = recent.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            ImageView thumb = new ImageView(this);
            thumb.setImageResource(android.R.drawable.ic_media_play);
            thumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            thumb.setColorFilter(0xFFFFFFFF);
            thumb.setBackgroundColor(0xFF263746);
            loadPlaybackHistoryThumbnailAsync(item, thumb);
            LinearLayout.LayoutParams thumbParams = new LinearLayout.LayoutParams(dp(76), dp(54));
            thumbParams.setMargins(0, 0, dp(12), 0);
            row.addView(thumb, thumbParams);
            LinearLayout labels = new LinearLayout(this);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(this);
            title.setText(item.title);
            title.setTextColor(0xFFFFFFFF);
            title.setTextSize(15);
            title.setMaxLines(1);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView url = new TextView(this);
            String displayUrl = shortenHistoryUrl(item.videoUrl.isEmpty() ? item.audioUrl : item.videoUrl);
            if (!item.audioUrl.isEmpty()) displayUrl += "  •  صوت + صورة";
            url.setText(displayUrl);
            url.setTextColor(0xFFB0BEC5);
            url.setTextSize(11);
            url.setMaxLines(1);
            url.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            labels.addView(title);
            labels.addView(url);
            LinearLayout downloadActions = new LinearLayout(this);
            downloadActions.setOrientation(LinearLayout.HORIZONTAL);
            downloadActions.setGravity(Gravity.CENTER_VERTICAL);
            TextView mp4Button = new TextView(this);
            mp4Button.setText("تحميل MP4");
            mp4Button.setTextSize(12);
            mp4Button.setTextColor(0xFF80CBC4);
            mp4Button.setGravity(Gravity.CENTER);
            mp4Button.setPadding(dp(10), dp(7), dp(10), dp(7));
            mp4Button.setBackgroundResource(android.R.drawable.list_selector_background);
            TextView mp3Button = new TextView(this);
            mp3Button.setText("تحميل MP3");
            mp3Button.setTextSize(12);
            mp3Button.setTextColor(0xFF90CAF9);
            mp3Button.setGravity(Gravity.CENTER);
            mp3Button.setPadding(dp(10), dp(7), dp(10), dp(7));
            mp3Button.setBackgroundResource(android.R.drawable.list_selector_background);
            downloadActions.addView(mp4Button);
            downloadActions.addView(mp3Button);
            labels.addView(downloadActions);
            row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
            mp4Button.setOnClickListener(v -> startHistoryDownload(item, false));
            mp3Button.setOnClickListener(v -> startHistoryDownload(item, true));
            row.setOnClickListener(v -> {
                historyScrollPosition = scroll.getScrollY();
                reopenHistoryAfterPlayback = true;
                String video = item.videoUrl;
                String audio = item.audioUrl;
                clearPendingServerMedia();
                queueIncomingMedia(video.isEmpty() ? null : video, audio.isEmpty() ? null : audio,
                        item.headers == null ? java.util.Collections.emptyMap() : item.headers);
                if (historyDialog != null) historyDialog.dismiss();
            });
            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
            View divider = new View(this);
            divider.setBackgroundColor(0x22FFFFFF);
            list.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        scroll.addView(list);
        scroll.setOnScrollChangeListener((View view, int x, int y, int oldX, int oldY) -> {
            historyScrollPosition = y;
        });
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        AlertDialog dialog = newReceiverDialogBuilder().setView(root)
                .setNegativeButton("إغلاق", null).create();
        historyDialog = dialog;
        clear.setOnClickListener(v -> newReceiverDialogBuilder()
                .setTitle("مسح سجل المشاهدة؟")
                .setMessage("سيتم حذف الفيديوهات المحفوظة من هذا الجهاز.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("مسح", (d, w) -> {
                    playbackQueue.clear();
                    playbackQueueIndex = -1;
                    historyScrollPosition = 0;
                    reopenHistoryAfterPlayback = false;
                    playbackHistoryItems.clear();
                    savePlaybackHistory();
                    savePlaybackHistoryItems();
                    dialog.dismiss();
                    Toast.makeText(this, "تم مسح سجل المشاهدة", Toast.LENGTH_SHORT).show();
                }).show());
        dialog.show();
        scroll.post(() -> scroll.scrollTo(0, Math.max(0, historyScrollPosition)));
    }

    private void startHistoryDownload(PlaybackHistoryItem item, boolean asMp3) {
        if (item == null) return;
        boolean hls = isHlsMediaUrl(item.videoUrl) || isHlsMediaUrl(item.audioUrl)
                || isKnownHtmlHlsPlaylistUrl(item.videoUrl);
        if (hls) {
            final android.widget.EditText minutesInput = new android.widget.EditText(this);
            minutesInput.setSingleLine(true);
            minutesInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            minutesInput.setText(player != null && player.isCurrentMediaItemLive() ? "30" : "0");
            minutesInput.setSelectAllOnFocus(true);
            long estimatedBytes = estimateCurrentPlaybackBytes(0L);
            String estimate = estimatedBytes > 0
                    ? "الحجم التقريبي: " + android.text.format.Formatter.formatFileSize(this, estimatedBytes)
                    : "الحجم يتغير حسب معدل البث والجودة المختارة.";
            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setPadding(dp(20), dp(8), dp(20), dp(4));
            TextView hint = makeText("مدة التسجيل بالدقائق (0 = تنزيل القائمة المسجلة كاملة)", 14, Color.WHITE, false);
            content.addView(hint);
            content.addView(minutesInput, new LinearLayout.LayoutParams(-1, dp(52)));
            TextView sizeHint = makeText(estimate, 12, 0xFFB8C7D9, false);
            content.addView(sizeHint);
            minutesInput.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    long minutes = 0L;
                    try { minutes = Long.parseLong(s.toString().trim()); } catch (Exception ignored) { }
                    long bytes = estimateCurrentPlaybackBytes(minutes > 0L ? minutes * 60L : 0L);
                    if (bytes > 0L) {
                        sizeHint.setText("الحجم التقريبي: " + android.text.format.Formatter.formatFileSize(MainActivity.this, bytes));
                    } else {
                        sizeHint.setText("الحجم يتغير حسب معدل البث والجودة المختارة.");
                    }
                }
                @Override public void afterTextChanged(android.text.Editable s) { }
            });
            newReceiverDialogBuilder().setTitle("تنزيل بث HLS")
                    .setMessage("للبث المباشر حدد مدة التسجيل. إذا كان الفيديو مسجلًا اترك القيمة 0 لتنزيله كاملًا.")
                    .setView(content)
                    .setPositiveButton("متابعة", (dialog, which) -> {
                        long minutes = 0L;
                        try { minutes = Long.parseLong(minutesInput.getText().toString().trim()); }
                        catch (Exception ignored) { }
                        if (minutes < 0L || minutes > 1440L) {
                            Toast.makeText(this, "أدخل مدة بين 0 و1440 دقيقة", Toast.LENGTH_LONG).show();
                            return;
                        }
                        startHistoryDownloadNow(item, asMp3, minutes * 60L);
                    })
                    .setNegativeButton("إلغاء", null).show();
            return;
        }
        startHistoryDownloadNow(item, asMp3, 0L);
    }

    private long estimateCurrentPlaybackBytes(long requestedDurationSeconds) {
        if (player == null) return -1L;
        try {
            long bitrate = 0L;
            if (player.getVideoFormat() != null && player.getVideoFormat().bitrate > 0)
                bitrate += player.getVideoFormat().bitrate;
            if (player.getAudioFormat() != null && player.getAudioFormat().bitrate > 0)
                bitrate += player.getAudioFormat().bitrate;
            if (bitrate <= 0L) return -1L;
            long durationSeconds = requestedDurationSeconds;
            if (durationSeconds <= 0L) {
                long durationMs = player.getDuration();
                if (durationMs <= 0L || durationMs == androidx.media3.common.C.TIME_UNSET)
                    return -1L;
                durationSeconds = durationMs / 1000L;
            }
            return Math.max(1L, (bitrate / 8L) * durationSeconds);
        } catch (Exception ignored) {
            return -1L;
        }
    }

    private void startHistoryDownloadNow(PlaybackHistoryItem item, boolean asMp3, long durationSeconds) {
        ProgressDialog progress = new ProgressDialog(this);
        progress.setTitle(asMp3 ? "تحميل MP3" : "تحميل MP4");
        progress.setMessage("جاري تنزيل الوسائط وتجهيز الملف...");
        progress.setIndeterminate(true);
        progress.setCancelable(false);
        progress.show();
        HistoryMediaDownloader.download(this, item.videoUrl, item.audioUrl, item.title,
                item.headers, asMp3, durationSeconds, (success, message) -> runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (progress.isShowing()) progress.dismiss();
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                    if (!success) showLatestDownloadFailureReportActions(message);
                }));
    }

    private void savePlaybackHistory() {
        if (playbackPrefs == null) return;
        org.json.JSONArray array = new org.json.JSONArray();
        for (String url : playbackQueue) array.put(url);
        playbackPrefs.edit().putString("recent_playback_urls", array.toString()).apply();
    }

    private void playQueueRelative(int delta) {
        if (playbackQueue.isEmpty()) {
            Toast.makeText(this, "مفيش فيديو سابق أو تالي في سجل التشغيل", Toast.LENGTH_SHORT).show();
            return;
        }
        int target = playbackQueueIndex + delta;
        if (target < 0 || target >= playbackQueue.size()) {
            Toast.makeText(this, delta < 0 ? "ده أول فيديو في سجل التشغيل" : "ده آخر فيديو في سجل التشغيل",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        playbackQueueIndex = target;
        String url = playbackQueue.get(target);
        queueIncomingMedia(url, null);
    }

    private String buildTikTokFailureDiagnostic() {
        StringBuilder detail = new StringBuilder("TikTok playback diagnostic:");
        TikTokFfmpegHlsPipeline pipeline = tikTokFfmpegHlsPipeline;
        detail.append("\n- FFmpeg/HLS pipeline: ")
                .append(pipeline == null ? "not active" : pipeline.getDiagnostic())
                .append("\n- ").append(getTikTokRequestHeaderDiagnostic())
                .append("\n- ").append(getTikTokCdnResponseDiagnostic());
        return detail.toString();
    }

    private String getTikTokCdnResponseDiagnostic() {
        synchronized (tikTokCdnDiagnosticLock) {
            if (lastTikTokCdnResponseDiagnostic == null || lastTikTokCdnResponseDiagnostic.isEmpty()) {
                return "TikTok CDN response: no HTTP response captured";
            }
            return lastTikTokCdnResponseDiagnostic + " / http_status=" + lastTikTokCdnHttpStatus
                    + " / bytes_received=" + lastTikTokCdnBytesReceived
                    + " / transfer_ended=" + lastTikTokCdnTransferEnded
                    + " / eof_reached=" + lastTikTokCdnReachedEof
                    + " / transfer_duration_ms=" + lastTikTokCdnTransferDurationMs
                    + " / first_bytes_hex=" + lastTikTokCdnInitialBytes
                    + " / flv_probe={" + lastTikTokCdnFlvProbe + "}"
                    + " / read_error=" + lastTikTokCdnReadError;
        }
    }

    private String getTikTokRequestHeaderDiagnostic() {
        java.util.Map<String, String> headers = currentPlaybackHeaders;
        if (headers == null) headers = java.util.Collections.emptyMap();
        boolean ua = false, referer = false, origin = false, cookie = false;
        boolean fetchSite = false, fetchMode = false, fetchDest = false;
        int cookieLength = 0;
        for (java.util.Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
            String value = entry.getValue() == null ? "" : entry.getValue();
            ua |= "user-agent".equals(key) && !value.isEmpty();
            referer |= "referer".equals(key) && !value.isEmpty();
            origin |= "origin".equals(key) && !value.isEmpty();
            if ("cookie".equals(key)) { cookie = !value.isEmpty(); cookieLength = value.length(); }
            fetchSite |= "sec-fetch-site".equals(key) && !value.isEmpty();
            fetchMode |= "sec-fetch-mode".equals(key) && !value.isEmpty();
            fetchDest |= "sec-fetch-dest".equals(key) && !value.isEmpty();
        }
        return "TikTok request context: UA=" + ua + ", Referer=" + referer
                + ", Origin=" + origin + ", Cookie=" + cookie + " (" + cookieLength + " chars)"
                + ", Sec-Fetch=" + fetchSite + "/" + fetchMode + "/" + fetchDest
                + ", headerCount=" + headers.size();
    }

    private void appendHttpResponseHeaderDiagnostics(StringBuilder detail, Throwable error) {
        if (detail == null || error == null) return;
        Throwable current = error;
        int depth = 0;
        while (current != null && depth++ < 6) {
            Class<?> type = current.getClass();
            while (type != null) {
                for (String fieldName : new String[]{"headerFields", "responseHeaders"}) {
                    try {
                        java.lang.reflect.Field field = type.getDeclaredField(fieldName);
                        field.setAccessible(true);
                        Object raw = field.get(current);
                        if (!(raw instanceof java.util.Map)) continue;
                        java.util.Map<?, ?> map = (java.util.Map<?, ?>) raw;
                        StringBuilder selected = new StringBuilder();
                        for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                            String key = entry.getKey() == null ? "" : entry.getKey().toString();
                            String lower = key.toLowerCase(Locale.ROOT);
                            if (!("server".equals(lower) || "via".equals(lower)
                                    || "content-type".equals(lower) || "retry-after".equals(lower)
                                    || "x-cache".equals(lower) || "content-length".equals(lower))) continue;
                            String value = String.valueOf(entry.getValue());
                            if (value.length() > 120) value = value.substring(0, 120);
                            if (selected.length() > 0) selected.append("; ");
                            selected.append(key).append("=").append(value);
                        }
                        if (selected.length() > 0) detail.append(" / Response headers: ").append(selected);
                        return;
                    } catch (Exception ignored) {}
                }
                type = type.getSuperclass();
            }
            current = current.getCause();
        }
    }

    private String getPlaybackFailureDiagnostic(androidx.media3.common.PlaybackException error) {
        if (error == null) return "UNKNOWN";
        StringBuilder detail = new StringBuilder(error.getErrorCodeName());
        Throwable cause = error.getCause();
        int depth = 0;
        while (cause != null && depth++ < 6) {
            detail.append(" / ").append(cause.getClass().getSimpleName());
            // Read HTTP responseCode reflectively for compatibility across Media3 versions.
            if (cause.getClass().getSimpleName().contains("InvalidResponseCode")) {
                Class<?> type = cause.getClass();
                while (type != null) {
                    try {
                        java.lang.reflect.Field field = type.getDeclaredField("responseCode");
                        field.setAccessible(true);
                        detail.append(" HTTP ").append(field.getInt(cause));
                        break;
                    } catch (Exception ignored) {
                        type = type.getSuperclass();
                    }
                }
            }
            cause = cause.getCause();
        }
        appendHttpResponseHeaderDiagnostics(detail, error.getCause());
        return detail.toString();
    }

    private boolean isHlsMediaUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        try {
            String path = Uri.parse(value).getPath();
            String mime = currentDlnaMimeType == null ? "" : currentDlnaMimeType.toLowerCase(Locale.ROOT);
            return (path != null && path.toLowerCase(Locale.ROOT).endsWith(".m3u8"))
                    || mime.contains("mpegurl") || mime.contains("m3u");
        } catch (Exception ignored) {
            return false;
        }
    }

    private String getHlsRequestHeaderDiagnostic() {
        java.util.Map<String, String> headers = currentPlaybackHeaders;
        if (headers == null) headers = java.util.Collections.emptyMap();
        boolean ua = false, referer = false, origin = false, cookie = false, accept = false;
        for (java.util.Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
            String value = entry.getValue() == null ? "" : entry.getValue();
            if (value.isEmpty()) continue;
            ua |= "user-agent".equals(key);
            referer |= "referer".equals(key);
            origin |= "origin".equals(key);
            cookie |= "cookie".equals(key);
            accept |= "accept".equals(key);
        }
        return "HLS request context: User-Agent=" + ua + ", Referer=" + referer
                + ", Origin=" + origin + ", Cookie=" + cookie + ", Accept=" + accept
                + ", headerCount=" + headers.size();
    }

    private void playContent(String mediaUrl, String audioUrl) {
        playContent(mediaUrl, audioUrl, java.util.Collections.emptyMap());
    }

    private void playContent(String mediaUrl, String audioUrl, java.util.Map<String, String> requestHeaders) {
        final String historyVideoUrl = mediaUrl;
        final String historyAudioUrl = audioUrl;
        currentPlaybackAudioFallbackAttempted = false;
        behindLiveWindowRecoveryAttempted = false;

        if (mediaUrl != null
                && !mediaUrl.trim().isEmpty()
                && isImageUrl(mediaUrl)) {

            showImage(mediaUrl);
            if (audioUrl != null && !audioUrl.trim().isEmpty()) {
                if (managedQueueActive) managedQueueCurrentItemStarted = true;
                playAudioAlongsideImage(audioUrl);
            }
            return;
        }

        imageSlideshowRunning = false;
        imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
        receivedImageQueue.clear();
        receivedImageIndex = -1;
        String playbackUrl = mediaUrl;

        // طلب صوت فقط.
        if (playbackUrl == null
                || playbackUrl.trim().isEmpty()) {

            playbackUrl = audioUrl;
            audioUrl = null;
        }

        if (playbackUrl == null
                || playbackUrl.trim().isEmpty()) {
            return;
        }

        smartTubeFallbackAttempted = false;
        externalVlcFallbackLaunched = false;
        currentPlaybackUrl = playbackUrl;
        if (managedQueueActive) {
            managedQueueCurrentItemStarted = true;
            managedQueueExpectedPlayerUrl = "";
        }
        currentPlaybackHasVideo = mediaUrl != null && !mediaUrl.trim().isEmpty() && !isImageUrl(mediaUrl);
        if (audioNowPlayingPanel != null) {
            audioNowPlayingPanel.setVisibility(currentPlaybackHasVideo ? View.GONE : View.VISIBLE);
            if (!currentPlaybackHasVideo) updateAudioNowPlaying(null);
        }
        currentPlaybackAudioUrl = audioUrl == null ? "" : audioUrl;
        if (!currentPlaybackHasVideo && currentPlaybackAudioUrl.isEmpty()) currentPlaybackAudioUrl = playbackUrl;
        java.util.Map<String, String> effectiveHeaders = requestHeaders == null
                ? new java.util.LinkedHashMap<>() : new java.util.LinkedHashMap<>(requestHeaders);
        // HLS providers behind Cloudflare may reject ExoPlayer's default user-agent.
        // Add a neutral Android browser identity only when the sender supplied none.
        // Never fabricate Referer, Origin, or Cookie: those must come from the source app.
        if (isHlsMediaUrl(playbackUrl)) {
            boolean hasUserAgent = false;
            boolean hasAccept = false;
            for (String key : effectiveHeaders.keySet()) {
                if (key == null) continue;
                hasUserAgent |= "user-agent".equalsIgnoreCase(key);
                hasAccept |= "accept".equalsIgnoreCase(key);
            }
            if (!hasUserAgent) effectiveHeaders.put("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
            if (!hasAccept) effectiveHeaders.put("Accept", "*/*");
        }
        // TikTok webapp-prime links are signed MP4 CDN URLs. Request them as a browser
        // media fetch when the sender did not supply the original browser headers.
        if (isTikTokCdnVideoUrl(playbackUrl)) {
            boolean hasUserAgent = false;
            boolean hasReferer = false;
            boolean hasAccept = false;
            for (String key : effectiveHeaders.keySet()) {
                if (key == null) continue;
                hasUserAgent |= "user-agent".equalsIgnoreCase(key);
                hasReferer |= "referer".equalsIgnoreCase(key);
                hasAccept |= "accept".equalsIgnoreCase(key);
            }
            if (!hasUserAgent) effectiveHeaders.put("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
            if (!hasReferer) effectiveHeaders.put("Referer", "https://www.tiktok.com/");
            if (!hasAccept) effectiveHeaders.put("Accept", "*/*");
        }
        requestHeaders = effectiveHeaders;
        currentPlaybackHeaders = effectiveHeaders;
        // Home shortcuts must never sit above or steal DPAD focus from ExoPlayer.
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
        rememberPlaybackUrl(playbackUrl);
        rememberPlaybackItem(historyVideoUrl, historyAudioUrl, effectiveHeaders);
        if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);
        hideImage();

        if (fallbackWebView != null) fallbackWebView.setVisibility(View.GONE);
        if (webFullscreenView != null) closeWebFullscreen();
        welcomeBackground.setVisibility(View.GONE);
        if (welcomePortraitFrame != null) welcomePortraitFrame.setVisibility(View.GONE);
        if (welcomeGreetingOverlay != null) welcomeGreetingOverlay.setVisibility(View.GONE);
        welcomeScreen.setVisibility(View.GONE);
        connectionCard.setVisibility(View.GONE);
        hideHomeConnectionCardForPlayback();
        playerView.setVisibility(View.VISIBLE);
        if (playerSubtitleButton != null) playerSubtitleButton.setVisibility(View.GONE);
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
        playerView.setFocusable(true);
        playerView.setFocusableInTouchMode(true);
        playerView.requestFocus();

        // TikTok LIVE FLV is remuxed by the bundled FFmpeg engine into a rolling
        // local HLS playlist. All other media keeps the existing Media3 path.
        boolean tikTokFlvPlayback = isTikTokLiveCdnVideoUrl(playbackUrl)
                && playbackUrl.toLowerCase(Locale.ROOT).contains(".flv");
        stopTikTokFfmpegPipeline();
        

        try {
            synchronized (playerLock) {
                if (player == null) {
                    player = createReceiverPlayer(false);
                    applySavedPlayerSettings();
                    player.addListener(new Player.Listener() {
                        @Override
                        public void onIsPlayingChanged(boolean isPlaying) {
                            if (isPlaying) {
                                if (managedQueueActive && managedQueueCurrentItemStarted) {
                                    try {
                                        if (player != null && player.getCurrentMediaItem() != null
                                                && player.getCurrentMediaItem().localConfiguration != null) {
                                            managedQueueExpectedPlayerUrl = player.getCurrentMediaItem()
                                                    .localConfiguration.uri.toString();
                                        }
                                    } catch (Exception ignored) { }
                                }
                                setPlayerBufferingVisible(false);
                                extractionStatus = "playing";
                                if (isTikTokLiveCdnVideoUrl(currentPlaybackUrl)
                                        && currentPlaybackUrl.toLowerCase(Locale.ROOT).contains(".flv")) {
                                    tikTokFfmpegPlaybackStarted = true;
                                    playbackStatusMessage = "TikTok LIVE يعمل عبر FFmpeg/HLS.";
                                } else {
                                    playbackStatusMessage = "بدأ تشغيل الفيديو على شاشة Receiver.";
                                }
                                persistExtractionState();
                            } else {
                                persistExtractionState();
                            }
                        }

                        @Override
                        public void onTracksChanged(androidx.media3.common.Tracks tracks) {
                            lastPlayerRendererDiagnostic = "Media3 tracks: " + String.valueOf(tracks);
                            Log.i(TAG, lastPlayerRendererDiagnostic);
                        }

                        @Override
                        public void onMediaMetadataChanged(MediaMetadata mediaMetadata) {
                            if (!currentPlaybackHasVideo) updateAudioNowPlaying(mediaMetadata);
                        }

                        @Override
                        public void onVideoSizeChanged(androidx.media3.common.VideoSize videoSize) {
                            // Keep rotation metadata from the stream and let PlayerView fit
                            // the rotated aspect ratio rather than forcing landscape/portrait.
                            lastPlayerRendererDiagnostic = "Video renderer size="
                                    + videoSize.width + "x" + videoSize.height
                                    + ", rotation=" + videoSize.unappliedRotationDegrees
                                    + ", playerState=" + (player == null ? "null" : player.getPlaybackState())
                                    + ", isPlaying=" + (player != null && player.isPlaying());
                            Log.d(TAG, lastPlayerRendererDiagnostic);
                            if (playerView != null) {
                                playerView.setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
                            }
                        }

                        @Override
                        public void onPlayerError(androidx.media3.common.PlaybackException error) {
                            // A terminal Media3 error ends adaptive prebuffering. Cancel its
                            // polling callback so it cannot keep the loading overlay visible
                            // while the external-player fallback is being launched.
                            if (pendingStartupPlayback != null) {
                                startupBufferHandler.removeCallbacks(pendingStartupPlayback);
                                pendingStartupPlayback = null;
                            }
                            setPlayerBufferingVisible(false);
                            String detail = getPlaybackFailureDiagnostic(error);
                            // A live HLS/DASH playlist can move beyond a previously saved
                            // playback position. Recover once at the current live edge instead
                            // of recording a terminal failure or leaving the user on a spinner.
                            if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
                                    && player != null
                                    && !behindLiveWindowRecoveryAttempted) {
                                behindLiveWindowRecoveryAttempted = true;
                                try {
                                    player.seekToDefaultPosition();
                                    player.prepare();
                                    player.play();
                                    playbackStatusMessage = "تم تحديث موضع البث المباشر واستكمال التشغيل.";
                                    Log.w(TAG, "Recovered BehindLiveWindow by seeking to the current live edge.");
                                    return;
                                } catch (Exception recoveryError) {
                                    Log.w(TAG, "BehindLiveWindow live-edge recovery failed.", recoveryError);
                                }
                            }
                            if (startMediaFormatRepairAfterUnsupportedFormat(error)) {
                                return;
                            }
                            if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_TIMEOUT
                                    && player != null) {
                                long duration = player.getDuration();
                                long buffered = Math.max(0L,
                                        player.getBufferedPosition() - player.getCurrentPosition());
                                detail += "\\nPlayback snapshot: state=" + player.getPlaybackState()
                                        + ", playWhenReady=" + player.getPlayWhenReady()
                                        + ", isPlaying=" + player.isPlaying()
                                        + ", loading=" + player.isLoading()
                                        + ", suppression=" + player.getPlaybackSuppressionReason()
                                        + ", positionMs=" + player.getCurrentPosition()
                                        + ", durationMs=" + duration
                                        + ", bufferedMs=" + buffered
                                        + ", tracks=" + player.getCurrentTracks();
                            }
                            // X/Twitter can return a malformed fragment for its separate AAC HLS
                            // rendition. Retry the video playlist without optional audio once.
                            String failedResponse = lastMediaHttpResponseDiagnostic == null
                                    ? "" : lastMediaHttpResponseDiagnostic;
                            boolean failedOnSeparateAudio = false;
                            if (currentPlaybackAudioUrl != null
                                    && !currentPlaybackAudioUrl.trim().isEmpty()) {
                                try {
                                    Uri audioUri = Uri.parse(currentPlaybackAudioUrl);
                                    String audioHost = audioUri.getHost();
                                    String audioPath = audioUri.getEncodedPath();
                                    boolean responseMatchesAudio = audioHost != null
                                            && failedResponse.contains(audioHost)
                                            && (audioPath == null || audioPath.isEmpty()
                                                || failedResponse.contains(audioPath));
                                    // Some CDNs return a tiny/truncated audio fragment with
                                    // HTTP 200. Treat a malformed parser response on a known
                                    // separate audio request as an audio-track failure, not
                                    // as proof that the video itself is unusable.
                                    boolean suspiciouslyShortAudio = lastMediaHttpBytesReceived > 0
                                            && lastMediaHttpBytesReceived < 1024;
                                    failedOnSeparateAudio = responseMatchesAudio || suspiciouslyShortAudio;
                                } catch (Exception ignored) { }
                            }
                            if (!currentPlaybackAudioFallbackAttempted
                                    && failedOnSeparateAudio
                                    && error.errorCode == androidx.media3.common.PlaybackException
                                            .ERROR_CODE_PARSING_CONTAINER_MALFORMED
                                    && player != null
                                    && currentPlaybackUrl != null
                                    && !currentPlaybackUrl.trim().isEmpty()) {
                                currentPlaybackAudioFallbackAttempted = true;
                                String failedAudio = currentPlaybackAudioUrl;
                                currentPlaybackAudioUrl = "";
                                try {
                                    DefaultMediaSourceFactory videoOnlyFactory =
                                            createMediaSourceFactory(currentPlaybackHeaders, currentPlaybackUrl);
                                    player.setMediaSource(videoOnlyFactory.createMediaSource(
                                            createPlaybackMediaItem(currentPlaybackUrl)));
                                    player.prepare();
                                    player.play();
                                    playbackStatusMessage = "تعذر تحليل مسار الصوت المنفصل؛ تمت إعادة محاولة الفيديو بدونه.";
                                    Log.w(TAG, "Retrying X/Twitter video without malformed separate audio rendition.");
                                    return;
                                } catch (Exception retryError) {
                                    currentPlaybackAudioUrl = failedAudio;
                                    Log.w(TAG, "Video-only retry after separate audio failure could not start.", retryError);
                                }
                            }
                            // Signed media URLs can expire between capture and playback.
                            // If Cast supplied the original page, retry its extractors once
                            // instead of leaving the Receiver on a dead CDN URL.
                            String sourcePageForRetry = originalIncomingMediaUrl == null
                                    ? "" : originalIncomingMediaUrl.trim();
                            if (!sourcePageRetryAttempted && isHttpUrl(sourcePageForRetry)
                                    && !sourcePageForRetry.equalsIgnoreCase(currentPlaybackUrl)
                                    && !isTikTokSourcePageUrl(sourcePageForRetry)
                                    && !isDirectStreamUrl(sourcePageForRetry)) {
                                sourcePageRetryAttempted = true;
                                Log.w(TAG, "Direct playback failed; retrying extraction from original source page once.");
                                playbackStatusMessage = "انتهت صلاحية رابط الفيديو؛ جاري تحديثه من الصفحة الأصلية…";
                                persistExtractionState();
                                // YouTube CDN URLs are short-lived and can return HTTP 403
                                // even when the original watch page and authenticated session
                                // are still valid. Re-run the dedicated YouTube extractor with
                                // the same incoming headers/cookie context instead of sending
                                // the watch page to the generic HTML resolver.
                                if (isYouTubeUrl(sourcePageForRetry)) {
                                    extractYouTubeOnReceiver(sourcePageForRetry, currentPlaybackHeaders);
                                } else {
                                    resolveSharedVideoToStream(sourcePageForRetry);
                                }
                                return;
                            }
                            if (isTikTokLiveCdnVideoUrl(currentPlaybackUrl)
                                    && currentPlaybackUrl.toLowerCase(Locale.ROOT).contains(".flv")) {
                                TikTokFfmpegHlsPipeline pipeline = tikTokFfmpegHlsPipeline;
                                detail += "\n" + (pipeline == null
                                        ? "TikTok FFmpeg/HLS pipeline is no longer active."
                                        : pipeline.getDiagnostic());
                                tikTokFfmpegFailureRecorded = true;
                                if (pipeline != null) pipeline.stop();
                            } else if (isTikTokCdnVideoUrl(currentPlaybackUrl)) {
                                detail += "\n" + getTikTokRequestHeaderDiagnostic();
                                detail += "\n" + getTikTokCdnResponseDiagnostic();
                            }
                            if (isHlsMediaUrl(currentPlaybackUrl)) {
                                detail += "\n" + getHlsRequestHeaderDiagnostic();
                            }
                            detail += "\nNetwork response: " + lastMediaHttpResponseDiagnostic
                                    + ", bytes transferred=" + lastMediaHttpBytesReceived;
                            extractionStatus = "error";
                            playbackStatusMessage = "فشل تشغيل الفيديو: " + detail;
                            recordReceiverFailure("تشغيل الوسائط",
                                    originalIncomingMediaUrl == null || originalIncomingMediaUrl.isEmpty()
                                            ? currentPlaybackUrl : originalIncomingMediaUrl,
                                    currentPlaybackUrl, detail);
                            persistExtractionState();
                            // Avoid logging full exceptions: signed CDN URLs may contain temporary tokens.
                            Log.e(TAG, "Media3 playback failed: " + detail);
                            runOnUiThread(() -> {
                                // Keep playback failures inside Receiver. Automatic VLC handoff
                                // can steal focus and race a second Receiver playback attempt,
                                // leaving two player screens with neither actually playing.
                                externalVlcFallbackLaunched = true;
                                if (receiverStatusText != null) {
                                    receiverStatusText.setText("تعذر تشغيل الوسائط داخل الريسيفر؛ راجع تقرير التشغيل.");
                                }
                                Log.w(TAG, "Automatic VLC fallback suppressed after Media3 playback error.");
                            });
                        }

                        @Override
                        public void onPlaybackStateChanged(int playbackState) {
                            lastPlayerRendererDiagnostic = "Media3 playback state=" + playbackState
                                    + ", isPlaying=" + (player != null && player.isPlaying())
                                    + ", positionMs=" + (player == null ? -1L : player.getCurrentPosition())
                                    + ", bufferedMs=" + (player == null ? -1L
                                    : Math.max(0L, player.getBufferedPosition() - player.getCurrentPosition()))
                                    + ", tracks=" + (player == null ? "unavailable" : player.getCurrentTracks());
                            Log.i(TAG, lastPlayerRendererDiagnostic);
                            if (playbackState == Player.STATE_READY) {
                                applyPendingDlnaTransportCommand();
                            }
                            if (playbackState == Player.STATE_BUFFERING && pendingStartupPlayback == null) {
                                if (playerBufferingProgress != null) {
                                    playerBufferingProgress.setIndeterminate(true);
                                }
                                if (playerBufferingText != null) {
                                    playerBufferingText.setText(
                                            "التشغيل متوقف مؤقتًا — جاري استكمال البيانات...");
                                }
                            } else if (playbackState == Player.STATE_READY
                                    && pendingStartupPlayback == null
                                    && playerBufferingProgress != null) {
                                playerBufferingProgress.setIndeterminate(false);
                            }
                            setPlayerBufferingVisible(playbackState == Player.STATE_BUFFERING
                                    || pendingStartupPlayback != null
                                    || (tikTokFfmpegHlsPipeline != null
                                    && !tikTokFfmpegPlaybackStarted
                                    && !tikTokFfmpegFailureRecorded));
                            if (playbackState != Player.STATE_ENDED
                                    || playbackPrefs == null
                                    || player == null
                                    || player.getCurrentMediaItem() == null
                                    || player.getCurrentMediaItem().localConfiguration == null) {
                                return;
                            }
                            // Use the URL owned by this ended media item, not the mutable
                            // global currentPlaybackUrl, which may already refer to a new request.
                            String endedUrl = player.getCurrentMediaItem()
                                    .localConfiguration.uri.toString();
                            if (endedUrl != null && !endedUrl.isEmpty()) {
                                playbackPrefs.edit()
                                        .remove("position_" + endedUrl.hashCode())
                                        .apply();
                            }
                            // Refresh the confirmed-active status at natural end so a later Cast
                            // request cannot mistake a finished item for ongoing playback.
                            persistExtractionState();
                            if (managedQueueActive && managedQueueCurrentItemStarted
                                    && !managedQueueExpectedPlayerUrl.isEmpty()
                                    && endedUrl.equals(managedQueueExpectedPlayerUrl)) {
                                advanceManagedQueue();
                                return;
                            }
                            if (player.getRepeatMode() == Player.REPEAT_MODE_OFF
                                    && getPlaybackRepeatMode() == Player.REPEAT_MODE_ALL
                                    && playbackQueue.size() > 1) {
                                playbackQueueIndex = 0;
                                queueIncomingMedia(playbackQueue.get(0), null);
                            }
                        }
                    });
                    player.setVolume(muted ? 0.0f : lastNonZeroVolume);
                    playerView.setPlayer(player);
                }

                savePlaybackPositionLocked();
                player.stop();
                player.clearMediaItems();

                if (tikTokFlvPlayback) {
                    startTikTokFfmpegHlsPipeline(playbackUrl, effectiveHeaders);
                } else {
                    if (audioUrl != null
                            && !audioUrl.trim().isEmpty()) {

                        DefaultMediaSourceFactory factory = createMediaSourceFactory(requestHeaders);

                        MediaItem videoItem = createPlaybackMediaItem(playbackUrl);
                        MediaSource preloaded = getManagedQueuePreloadedSource(playbackUrl);
                        if (preloaded != null) {
                            // The managed preloader stores a merged A/V source when the
                            // queue item has separate DASH renditions.
                            player.setMediaSource(preloaded);
                        } else {
                            MediaSource videoSource = factory.createMediaSource(videoItem);
                            MediaSource audioSource = factory.createMediaSource(
                                    createPlaybackMediaItem(audioUrl));
                            player.setMediaSource(new MergingMediaSource(
                                    true, videoSource, audioSource));
                        }

                    } else {
                        MediaSource preloaded = getManagedQueuePreloadedSource(playbackUrl);
                        player.setMediaSource(preloaded != null ? preloaded
                                : createMediaSourceFactory(requestHeaders)
                                        .createMediaSource(createPlaybackMediaItem(playbackUrl)));
                    }

                    int requestedMaxHeight = pendingRemoteMaxVideoHeight;
                    pendingRemoteMaxVideoHeight = 0;
                    int savedMaxHeight = getPlayerSettingsPrefs().getInt("max_video_height", 0);
                    int effectiveMaxHeight = requestedMaxHeight >= 144 && requestedMaxHeight <= 4320
                            ? requestedMaxHeight : savedMaxHeight;
                    SharedPreferences dataSettings = getSharedPreferences("receiver_settings", MODE_PRIVATE);
                    if (dataSettings.getBoolean("data_saver_enabled", false)) {
                        int saverCap = dataSettings.getInt("data_saver_max_video_height", 480);
                        if (saverCap < 144 || saverCap > 4320) saverCap = 480;
                        effectiveMaxHeight = effectiveMaxHeight > 0
                                ? Math.min(effectiveMaxHeight, saverCap) : saverCap;
                    }
                    TrackSelectionParameters.Builder remoteTrackBuilder =
                            player.getTrackSelectionParameters().buildUpon();
                    remoteTrackBuilder.setMaxVideoSize(Integer.MAX_VALUE,
                            effectiveMaxHeight <= 0 ? Integer.MAX_VALUE : effectiveMaxHeight);
                    player.setTrackSelectionParameters(remoteTrackBuilder.build());
                    player.prepare();
                    if (managedQueueActive && managedQueueCurrentItemStarted) {
                        try {
                            if (player.getCurrentMediaItem() != null
                                    && player.getCurrentMediaItem().localConfiguration != null) {
                                managedQueueExpectedPlayerUrl = player.getCurrentMediaItem()
                                        .localConfiguration.uri.toString();
                            }
                        } catch (Exception ignored) { }
                    }
                    long savedPosition = playbackPrefs == null ? 0L
                            : playbackPrefs.getLong("position_" + playbackUrl.hashCode(), 0L);
                    // Never restore an old timestamp into a live window: the playlist
                    // may have advanced since that position was saved.
                    if (savedPosition > 5000L && !player.isCurrentMediaItemLive()) {
                        player.seekTo(savedPosition);
                        Toast.makeText(MainActivity.this, "تم استئناف التشغيل من آخر موضع محفوظ", Toast.LENGTH_SHORT).show();
                    }
                    // Let Media3 own startup buffering. Calling play() immediately sets
                    // playWhenReady; Media3 begins decoding as soon as its renderer/load-control
                    // requirements are met. A separate byte/time polling gate can leave the
                    // player prepared with a valid duration and buffered bytes but never start it
                    // on short, segmented, or slow social-media streams.
                    if (pendingStartupPlayback != null) {
                        startupBufferHandler.removeCallbacks(pendingStartupPlayback);
                        pendingStartupPlayback = null;
                    }
                    Log.i(TAG, "Starting Media3 playback without external startup gate: url="
                            + redactSensitiveUrl(playbackUrl)
                            + ", state=" + player.getPlaybackState()
                            + ", durationMs=" + player.getDuration()
                            + ", bufferedMs=" + Math.max(0L,
                                    player.getBufferedPosition() - player.getCurrentPosition()));
                    player.play();
                    if (isDashManifestUrl(playbackUrl)) {
                        final String diagnosticUrl = playbackUrl;
                        new Handler(Looper.getMainLooper()).postDelayed(() -> showDashPlaybackDiagnostic(diagnosticUrl), 15000L);
                    }
                }
            }
            // Keep the screen clean when a newly received video starts.
            playerView.hideController();
            focusPlayPauseAsPlayerHome();

        } catch (Exception e) {
            Log.e(TAG, "Playback error", e);
            showWelcome();
            if (currentPlaybackHasVideo) {
                launchExternalVlcFallback(currentPlaybackUrl);
            }
        }
    }

    // Some live IPTV providers serve an HLS playlist from an .html URL.
    // Media3 otherwise infers a progressive HTML resource from the suffix and
    // never starts the HLS parser. Restrict the override to the three-segment
    // /<type>/<id>/index.html playlist pattern; ordinary web pages remain unchanged.
    private void applyKnownPlaylistMimeType(MediaItem.Builder builder, String url) {
        if (builder == null || url == null) return;
        try {
            Uri uri = Uri.parse(url);
            String path = uri.getPath();
            String lowerUrl = url.toLowerCase(Locale.ROOT);
            String lowerPath = path == null ? "" : path.toLowerCase(Locale.ROOT);

            // Some providers expose a manifest at an extension-less URL and
            // identify its format only through MIME/format query parameters.
            String dlnaMime = currentDlnaMimeType == null ? ""
                    : currentDlnaMimeType.toLowerCase(Locale.ROOT);
            boolean hlsManifest = lowerPath.endsWith(".m3u8")
                    || lowerUrl.contains("application/vnd.apple.mpegurl")
                    || lowerUrl.contains("application/x-mpegurl")
                    || dlnaMime.contains("mpegurl")
                    || lowerUrl.contains("format=m3u8")
                    || lowerUrl.contains("playlist.m3u8")
                    || lowerUrl.contains("chunklist");
            boolean dashManifest = lowerUrl.contains("application/dash+xml")
                    || dlnaMime.contains("dash+xml")
                    || lowerUrl.contains("format=mpd") || lowerPath.endsWith(".mpd");
            boolean smoothManifest = lowerPath.endsWith(".ism") || lowerPath.endsWith(".ismc")
                    || lowerUrl.contains(".ism/manifest") || lowerUrl.contains("format=smoothstreaming");

            boolean bodyConfirmedHls = detectedHlsManifestUrls.contains(url);
            // Keep compatibility with the legacy live-provider route shape,
            // but never apply it to a WVC local proxy shell.
            boolean knownHtmlHlsRoute = isKnownHtmlHlsPlaylistUrl(url)
                    && !isWvcProxyIndexUrl(url);
            if (hlsManifest || bodyConfirmedHls || knownHtmlHlsRoute) {
                builder.setMimeType(MimeTypes.APPLICATION_M3U8);
                Log.i(TAG, "Treating URL as an HLS playlist");
            } else if (dashManifest) {
                builder.setMimeType(MimeTypes.APPLICATION_MPD);
                Log.i(TAG, "Treating URL as a DASH manifest");
            } else if (smoothManifest) {
                builder.setMimeType(MimeTypes.APPLICATION_SS);
                Log.i(TAG, "Treating URL as a SmoothStreaming manifest");
            } else if ("video/mp4".equals(dlnaMime) || "video/x-m4v".equals(dlnaMime)) {
                builder.setMimeType(MimeTypes.VIDEO_MP4);
                Log.i(TAG, "Using MP4 MIME type advertised by DLNA metadata");
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not inspect playback URL for playlist MIME override", e);
        }
    }

    private MediaItem createPlaybackMediaItem(String url) {
        MediaItem.Builder builder = new MediaItem.Builder().setUri(url);
        applyKnownPlaylistMimeType(builder, url);
        // Applies only to live media: keep a moderate live-edge target instead of
        // letting the larger VOD safety buffer add excessive live latency.
        builder.setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
                .setTargetOffsetMs(8000L)
                .build());
        return builder.build();
    }

    // Pre-buffer VOD before starting. Live streams use a smaller target to preserve live latency.
    private void startAfterAdaptiveBuffer(String requestedUrl) {
        if (pendingStartupPlayback != null) {
            startupBufferHandler.removeCallbacks(pendingStartupPlayback);
            pendingStartupPlayback = null;
        }
        setPlayerBufferingVisible(true);
        if (playerBufferingProgress != null) {
            playerBufferingProgress.setIndeterminate(false);
            playerBufferingProgress.setProgress(0);
        }
        if (playerBufferingText != null) {
            playerBufferingText.setText("جاري تجهيز الفيديو قبل التشغيل...");
        }
        final long startupBufferStartedAtMs = android.os.SystemClock.elapsedRealtime();
        pendingStartupPlayback = new Runnable() {
            @Override public void run() {
                synchronized (playerLock) {
                    if (player == null || !requestedUrl.equals(currentPlaybackUrl)
                            || player.getPlaybackState() == Player.STATE_IDLE
                            || player.getPlaybackState() == Player.STATE_ENDED) {
                        // Only this exact polling task may clear its pending state. A stale
                        // callback from an older request must never hide a newer playback's UI.
                        if (pendingStartupPlayback == this) {
                            pendingStartupPlayback = null;
                            // A stale poll must not hide the overlay for a newer media item.
                            if (requestedUrl.equals(currentPlaybackUrl)) {
                                setPlayerBufferingVisible(false);
                            }
                        }
                        return;
                    }
                    boolean live = player.isCurrentMediaItemLive();
                    long targetBufferMs = live ? 3000L : 5000L;
                    long durationMs = player.getDuration();
                    if (durationMs != C.TIME_UNSET && durationMs > 0L) {
                        long remainingMs = Math.max(1000L, durationMs - player.getCurrentPosition());
                        targetBufferMs = Math.min(targetBufferMs, remainingMs);
                    }
                    long bufferedMs = Math.max(0L,
                            player.getBufferedPosition() - player.getCurrentPosition());
                    int bufferPercent = (int) Math.min(100L,
                            (bufferedMs * 100L) / Math.max(1L, targetBufferMs));
                    boolean enoughBuffered = bufferedMs >= targetBufferMs;
                    // Never hold startup indefinitely on streams that cannot fill the
                    // preferred safety buffer. After 12 seconds, start once Media3 has
                    // at least its normal 2.5-second playback buffer available.
                    boolean minimumBufferReached = bufferedMs >= 2500L;
                    boolean startupWaitExpired = android.os.SystemClock.elapsedRealtime()
                            - startupBufferStartedAtMs >= 12000L;
                    if (playerBufferingProgress != null) {
                        playerBufferingProgress.setIndeterminate(false);
                        playerBufferingProgress.setProgress(bufferPercent);
                    }
                    if (playerBufferingText != null) {
                        String state = player.isLoading()
                                ? "جاري التخزين المؤقت"
                                : "في انتظار وصول البيانات";
                        playerBufferingText.setText(state + ": " + bufferPercent + "%");
                    }
                    if (enoughBuffered || (startupWaitExpired && minimumBufferReached)) {
                        pendingStartupPlayback = null;
                        boolean startedWithMinimumBuffer = !enoughBuffered;
                        Log.i(TAG, "Adaptive startup buffer ready: live=" + live + ", buffered="
                                + bufferedMs + "ms, target=" + targetBufferMs + "ms, minimumFallback="
                                + startedWithMinimumBuffer);
                        if (playerBufferingProgress != null) {
                            playerBufferingProgress.setProgress(enoughBuffered ? 100 : bufferPercent);
                        }
                        if (playerBufferingText != null) {
                            playerBufferingText.setText(enoughBuffered
                                    ? "اكتمل التخزين المؤقت: 100% — بدء التشغيل"
                                    : "بدء التشغيل بالبيانات المتاحة — استكمال التحميل أثناء التشغيل");
                        }
                        // Prefer the measured target; the bounded timeout fallback starts
                        // only after a real minimum buffer is present.
                        setPlayerBufferingVisible(false);
                        player.play();
                        return;
                    }
                }
                startupBufferHandler.postDelayed(this, 250L);
            }
        };
        startupBufferHandler.post(pendingStartupPlayback);
    }

    private void updateAudioNowPlaying(MediaMetadata metadata) {
        if (audioNowPlayingPanel == null || audioTitleView == null || audioArtistView == null) return;
        CharSequence title = metadata == null ? null : metadata.title;
        CharSequence artist = metadata == null ? null : metadata.artist;
        CharSequence album = metadata == null ? null : metadata.albumTitle;
        String fallback = "مقطع صوتي";
        try {
            String fileName = getUrlDeclaredFilename(currentPlaybackUrl);
            if (fileName == null || fileName.trim().isEmpty()) {
                String segment = Uri.parse(currentPlaybackUrl).getLastPathSegment();
                fileName = segment == null ? "" : segment;
            }
            if (fileName != null && !fileName.trim().isEmpty()) {
                fallback = URLDecoder.decode(fileName, "UTF-8");
                int dot = fallback.lastIndexOf('.');
                if (dot > 0) fallback = fallback.substring(0, dot);
                fallback = fallback.replace('_', ' ').replace('-', ' ').trim();
            }
        } catch (Exception ignored) { }
        audioTitleView.setText(title == null || title.toString().trim().isEmpty()
                ? fallback : title.toString());
        String byline = artist == null ? "" : artist.toString().trim();
        if (album != null && !album.toString().trim().isEmpty()) {
            byline = byline.isEmpty() ? album.toString() : byline + " • " + album;
        }
        audioArtistView.setText(byline.isEmpty() ? "يتم تشغيل الصوت الآن" : byline);
        if (audioArtworkView != null && metadata != null && metadata.artworkData != null
                && metadata.artworkData.length > 0) {
            Bitmap cover = BitmapFactory.decodeByteArray(metadata.artworkData, 0, metadata.artworkData.length);
            if (cover != null) {
                audioArtworkView.clearColorFilter();
                audioArtworkView.setImageBitmap(cover);
            }
        }
    }

    private boolean startMediaFormatRepairAfterUnsupportedFormat(
            androidx.media3.common.PlaybackException error) {
        if (error == null || player == null || currentPlaybackUrl == null) return false;
        boolean unsupported = error.errorCode
                == androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                || error.errorCode
                == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED;
        if (!unsupported) return false;
        final String sourceUrl = currentPlaybackUrl.trim();
        if (sourceUrl.isEmpty() || !isHttpUrl(sourceUrl) || !isDirectFileForFormatRepair(sourceUrl)
                || isHlsMediaUrl(sourceUrl) || isDashManifestUrl(sourceUrl)
                || isWvcProxyIndexUrl(sourceUrl) || sourceUrl.equals(mediaFormatRepairAttemptedUrl)) {
            return false;
        }
        mediaFormatRepairAttemptedUrl = sourceUrl;
        MediaFormatRepairPipeline previous = mediaFormatRepairPipeline;
        if (previous != null) previous.stop();
        extractionStatus = "format_repair";
        playbackStatusMessage = "الصيغة غير مدعومة؛ جاري تجهيز نسخة MP4 متوافقة…";
        if (playerBufferingText != null) playerBufferingText.setText("جاري تحويل الصيغة إلى MP4…");
        setPlayerBufferingVisible(true);
        persistExtractionState();
        final MediaFormatRepairPipeline pipeline = new MediaFormatRepairPipeline(
                this, sourceUrl, currentPlaybackHeaders, new MediaFormatRepairPipeline.Listener() {
            @Override public void onSuccess(File output) {
                if (!sourceUrl.equals(mediaFormatRepairAttemptedUrl)
                        || !sourceUrl.equals(currentPlaybackUrl) || player == null) {
                    try { output.delete(); } catch (Exception ignored) { }
                    return;
                }
                try {
                    synchronized (playerLock) {
                        String repairedUrl = Uri.fromFile(output).toString();
                        currentPlaybackUrl = repairedUrl;
                        currentPlaybackAudioUrl = "";
                        currentPlaybackAudioFallbackAttempted = false;
                        player.setMediaItem(createPlaybackMediaItem(repairedUrl));
                        player.prepare();
                        player.play();
                    }
                    extractionStatus = "format_repaired";
                    playbackStatusMessage = "تم تجهيز MP4 متوافق؛ الترجمة غير مفعّلة تلقائيًا.";
                    setPlayerBufferingVisible(false);
                    persistExtractionState();
                    Toast.makeText(MainActivity.this, "تم إصلاح صيغة الفيديو وتشغيل MP4 متوافق",
                            Toast.LENGTH_LONG).show();
                } catch (Exception startError) {
                    extractionStatus = "error";
                    playbackStatusMessage = "تم تحويل الفيديو لكن تعذّر بدء تشغيل النسخة المتوافقة.";
                    setPlayerBufferingVisible(false);
                    recordReceiverFailure("إعادة تشغيل الفيديو بعد تحويل الصيغة",
                            originalIncomingMediaUrl, Uri.fromFile(output).toString(),
                            startError.getClass().getSimpleName());
                    persistExtractionState();
                }
            }

            @Override public void onFailure(String diagnostic) {
                if (!sourceUrl.equals(currentPlaybackUrl)) return;
                extractionStatus = "error";
                playbackStatusMessage = "تعذّر تحويل الصيغة؛ لم يتم تغيير الملف الأصلي.";
                setPlayerBufferingVisible(false);
                recordReceiverFailure("تحويل صيغة الفيديو", originalIncomingMediaUrl,
                        sourceUrl, diagnostic);
                persistExtractionState();
            }
        });
        mediaFormatRepairPipeline = pipeline;
        try {
            pipeline.start();
            return true;
        } catch (Exception startError) {
            mediaFormatRepairPipeline = null;
            setPlayerBufferingVisible(false);
            Log.w(TAG, "Could not start media format repair.", startError);
            return false;
        }
    }

    private boolean isDirectFileForFormatRepair(String value) {
        try {
            Uri uri = Uri.parse(value);
            String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
            String filename = getUrlDeclaredFilename(value).toLowerCase(Locale.ROOT);
            String candidate = filename.isEmpty() ? path : filename;
            return candidate.matches(".*\\.(mp4|m4v|mkv|webm|mov|avi|flv|3gp|ogv|wmv)$");
        } catch (Exception ignored) {
            return false;
        }
    }

    private void setPlayerBufferingVisible(boolean visible) {
        runOnUiThread(() -> {
            if (playerBufferingOverlay == null || playerView == null) return;
            boolean playbackVisible = playerView.getVisibility() == View.VISIBLE;
            boolean show = visible && playbackVisible;
            playerBufferingOverlay.setVisibility(show ? View.VISIBLE : View.GONE);
        });
    }

    private void startTikTokFfmpegHlsPipeline(String sourceUrl,
                                               java.util.Map<String, String> headers) {
        stopTikTokFfmpegPipeline();
        final long attemptToken = tikTokFfmpegPlaybackAttemptToken;
        tikTokFfmpegPlaybackStarted = false;
        tikTokFfmpegFailureRecorded = false;
        extractionStatus = "preparing";
        playbackStatusMessage = "جاري التحميل...";
        if (playerBufferingText != null) {
            playerBufferingText.setText("جاري التحميل...");
        }
        setPlayerBufferingVisible(true);

        final TikTokFfmpegHlsPipeline pipeline = new TikTokFfmpegHlsPipeline(
                this, sourceUrl, headers, new TikTokFfmpegHlsPipeline.Listener() {
            @Override
            public void onPlaylistReady(File playlist) {
                if (attemptToken != tikTokFfmpegPlaybackAttemptToken
                        || !sourceUrl.equals(currentPlaybackUrl)
                        || player == null) return;
                try {
                    synchronized (playerLock) {
                        if (player == null) return;
                        String localPlaylist = Uri.fromFile(playlist).toString();
                        player.setMediaItem(createPlaybackMediaItem(localPlaylist));
                        player.prepare();
                        player.play();
                    }
                    playbackStatusMessage = "تم تجهيز TikTok LIVE؛ جاري تشغيل HLS المحلي.";
                    persistExtractionState();
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (attemptToken != tikTokFfmpegPlaybackAttemptToken
                                || !sourceUrl.equals(currentPlaybackUrl)
                                || tikTokFfmpegPlaybackStarted
                                || tikTokFfmpegFailureRecorded
                                || player == null || !player.getPlayWhenReady()) return;
                        int state = player.getPlaybackState();
                        if (state == Player.STATE_READY && player.isPlaying()) return;
                        TikTokFfmpegHlsPipeline active = tikTokFfmpegHlsPipeline;
                        String detail = (active == null ? "TikTok FFmpeg/HLS pipeline unavailable."
                                : active.getDiagnostic())
                                + "\nMedia3 state=" + state
                                + ", isLoading=" + player.isLoading()
                                + ", playWhenReady=" + player.getPlayWhenReady();
                        failTikTokFfmpegPlayback(sourceUrl, detail, attemptToken);
                    }, 30000L);
                } catch (Exception error) {
                    TikTokFfmpegHlsPipeline active = tikTokFfmpegHlsPipeline;
                    String detail = (active == null ? "TikTok FFmpeg/HLS pipeline unavailable."
                            : active.getDiagnostic())
                            + "\nMedia3 setup error: " + error.getClass().getSimpleName();
                    failTikTokFfmpegPlayback(sourceUrl, detail, attemptToken);
                }
            }

            @Override
            public void onFailure(String diagnostic) {
                failTikTokFfmpegPlayback(sourceUrl, diagnostic, attemptToken);
            }

            @Override
            public void onFinished(String diagnostic) {
                if (attemptToken != tikTokFfmpegPlaybackAttemptToken
                        || !sourceUrl.equals(currentPlaybackUrl)) return;
                playbackStatusMessage = "انتهى مصدر بث TikTok LIVE.";
                persistExtractionState();
                Log.i(TAG, "TikTok FFmpeg/HLS input finished.");
            }
        });
        tikTokFfmpegHlsPipeline = pipeline;
        try {
            pipeline.start();
        } catch (Exception error) {
            failTikTokFfmpegPlayback(sourceUrl,
                    pipeline.getDiagnostic() + "\nPipeline start error: "
                            + error.getClass().getSimpleName(), attemptToken);
        }
    }

    private void failTikTokFfmpegPlayback(String sourceUrl, String diagnostic,
                                          long attemptToken) {
        if (attemptToken != tikTokFfmpegPlaybackAttemptToken
                || !sourceUrl.equals(currentPlaybackUrl)
                || tikTokFfmpegFailureRecorded) return;
        tikTokFfmpegFailureRecorded = true;
        extractionStatus = "error";
        playbackStatusMessage = "فشل تشغيل TikTok LIVE عبر FFmpeg/HLS.";
        persistExtractionState();
        setPlayerBufferingVisible(false);
        recordReceiverFailure("تشغيل TikTok LIVE عبر FFmpeg/HLS",
                originalIncomingMediaUrl == null || originalIncomingMediaUrl.isEmpty()
                        ? sourceUrl : originalIncomingMediaUrl,
                sourceUrl, diagnostic);
        TikTokFfmpegHlsPipeline activePipeline = tikTokFfmpegHlsPipeline;
        if (activePipeline != null) activePipeline.stop();
        Log.e(TAG, "TikTok FFmpeg/HLS playback failed: "
                + diagnostic.replace('\n', ' '));
        launchExternalVlcFallback(sourceUrl);
    }

    private void stopTikTokFfmpegPipeline() {
        tikTokFfmpegPlaybackAttemptToken++;
        tikTokFfmpegPlaybackStarted = false;
        TikTokFfmpegHlsPipeline pipeline = tikTokFfmpegHlsPipeline;
        tikTokFfmpegHlsPipeline = null;
        if (pipeline != null) {
            try { pipeline.stop(); } catch (Exception ignored) { }
        }
    }

    private SharedPreferences getPlayerSettingsPrefs() {
        return getSharedPreferences("AboEzzatReceiverPlayerSettings", MODE_PRIVATE);
    }

    private void applySavedPlayerSettings() {
        if (player == null) return;
        SharedPreferences prefs = getPlayerSettingsPrefs();
        float speed = prefs.getFloat("playback_speed", 1.0f);
        player.setPlaybackParameters(new PlaybackParameters(speed));
        int savedRepeatMode = prefs.getInt("repeat_mode",
                prefs.getBoolean("repeat_one", false) ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        if (savedRepeatMode != Player.REPEAT_MODE_ONE && savedRepeatMode != Player.REPEAT_MODE_ALL) {
            savedRepeatMode = Player.REPEAT_MODE_OFF;
        }
        player.setRepeatMode(savedRepeatMode == Player.REPEAT_MODE_ALL
                ? Player.REPEAT_MODE_OFF : savedRepeatMode);
        prefs.edit().putInt("repeat_mode", savedRepeatMode).apply();
        int maxVideoHeight = prefs.getInt("max_video_height", 0);
        TrackSelectionParameters.Builder trackBuilder = player.getTrackSelectionParameters().buildUpon();
        trackBuilder.setMaxVideoSize(Integer.MAX_VALUE,
                maxVideoHeight <= 0 ? Integer.MAX_VALUE : maxVideoHeight);
        // Subtitles are opt-in: never select embedded text tracks automatically.
        trackBuilder.setPreferredTextLanguages(new String[] {"ar", "ara", "ar-SA", "ar-EG"});
        trackBuilder.setSelectTextByDefault(false);
        trackBuilder.setSelectUndeterminedTextLanguage(false);
        trackBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
        player.setTrackSelectionParameters(trackBuilder.build());
        long seekMs = prefs.getLong("seek_increment_ms", 10000L);
        player.setSeekBackIncrementMs(seekMs);
        player.setSeekForwardIncrementMs(seekMs);
        if (playerView != null) {
            playerView.setResizeMode(prefs.getInt("resize_mode",
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT));
        }
    }

    private int getPlaybackRepeatMode() {
        SharedPreferences prefs = getPlayerSettingsPrefs();
        int mode = prefs.getInt("repeat_mode",
                prefs.getBoolean("repeat_one", false) ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        return mode == Player.REPEAT_MODE_ONE || mode == Player.REPEAT_MODE_ALL
                ? mode : Player.REPEAT_MODE_OFF;
    }

    private String playbackRepeatModeLabel(int mode) {
        if (mode == Player.REPEAT_MODE_ONE) return "تكرار مرة واحدة";
        if (mode == Player.REPEAT_MODE_ALL) return "تكرار القائمة";
        return "التكرار متوقف";
    }

    private void updatePlaybackRepeatControl() {
        if (playerRepeatControlButton == null) return;
        int mode = getPlaybackRepeatMode();
        playerRepeatControlButton.setText(mode == Player.REPEAT_MODE_OFF ? "↻" :
                mode == Player.REPEAT_MODE_ONE ? "↻¹" : "🔁");
        playerRepeatControlButton.setContentDescription("تكرار التشغيل: " + playbackRepeatModeLabel(mode));
        playerRepeatControlButton.setAlpha(mode == Player.REPEAT_MODE_OFF ? 0.78f : 1f);
    }

    private void cyclePlaybackRepeatMode() {
        if (player == null) return;
        int current = getPlaybackRepeatMode();
        int next = current == Player.REPEAT_MODE_OFF ? Player.REPEAT_MODE_ONE
                : current == Player.REPEAT_MODE_ONE ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF;
        player.setRepeatMode(next == Player.REPEAT_MODE_ONE ? Player.REPEAT_MODE_ONE : Player.REPEAT_MODE_OFF);
        getPlayerSettingsPrefs().edit().putInt("repeat_mode", next)
                .putBoolean("repeat_one", next == Player.REPEAT_MODE_ONE).apply();
        updatePlaybackRepeatControl();
        Toast.makeText(this, playbackRepeatModeLabel(next), Toast.LENGTH_SHORT).show();
    }

    private void showPlaybackSettingsDialog() {
        if (imageView != null && imageView.getVisibility() == View.VISIBLE) {
            showImageSettingsDialog();
            return;
        }
        if (player == null || currentPlaybackUrl == null || currentPlaybackUrl.isEmpty()) {
            Toast.makeText(this, "لا يوجد محتوى يعمل حاليًا", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences prefs = getPlayerSettingsPrefs();
        String speed = String.format(Locale.US, "%.2fx",
                player.getPlaybackParameters().speed);
        String repeat = playbackRepeatModeLabel(getPlaybackRepeatMode());
        String[] options = {
                "🔊  مسار الصوت",
                "💬  مسار الترجمة",
                "↺  إعادة التشغيل من البداية",
                "⏩  سرعة التشغيل (" + speed + ")",
                "▣  أبعاد الصورة",
                "🔁  تكرار الفيديو (" + repeat + ")",
                "⏪  مدة التقديم والترجيع",
                "⏰  مؤقت النوم"
        };
        newReceiverDialogBuilder()
                .setTitle("إعدادات المشغل")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: showPlaybackTrackDialog(C.TRACK_TYPE_AUDIO); break;
                        case 1: showPlaybackTrackDialog(C.TRACK_TYPE_TEXT); break;
                        case 2: restartCurrentVideo(); break;
                        case 3: showPlaybackSpeedDialog(); break;
                        case 4: showPlaybackResizeDialog(); break;
                        case 5: cyclePlaybackRepeatMode(); break;
                        case 6: showSeekIncrementDialog(); break;
                        case 7: showSleepTimerDialog(); break;
                    }
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void showCurrentPlaybackDownloadOptions() {
        boolean hasVideo = currentPlaybackHasVideo && currentPlaybackUrl != null && !currentPlaybackUrl.isEmpty();
        String audio = currentPlaybackAudioUrl == null ? "" : currentPlaybackAudioUrl;
        if (audio.isEmpty() && currentPlaybackUrl != null) audio = currentPlaybackUrl;
        boolean hasAudio = currentPlaybackHasVideo || !audio.isEmpty();
        if (!hasVideo && !hasAudio) {
            Toast.makeText(this, "لا توجد وسائط قابلة للتنزيل حاليًا", Toast.LENGTH_SHORT).show();
            return;
        }
        java.util.ArrayList<String> options = new java.util.ArrayList<>();
        if (hasVideo) options.add("تنزيل فيديو MP4 بأعلى جودة");
        if (hasAudio) options.add("تنزيل صوت MP3 بأعلى جودة");
        newReceiverDialogBuilder().setTitle("تنزيل الوسائط الحالية")
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    boolean asMp3 = hasVideo ? which == 1 : true;
                    String video = hasVideo ? currentPlaybackUrl : "";
                    String audioUrl = !currentPlaybackAudioUrl.isEmpty() ? currentPlaybackAudioUrl : "";
                    PlaybackHistoryItem item = new PlaybackHistoryItem(video, audioUrl,
                            "وسائط AboEzzat", currentPlaybackHeaders);
                    startHistoryDownload(item, asMp3);
                }).setNegativeButton("إلغاء", null).show();
    }

    private long getImageSlideshowIntervalMs() {
        return getPlayerSettingsPrefs().getLong("image_slideshow_interval_ms", 5000L);
    }

    private void showImageSlideshowDurationDialog() {
        final int[] seconds = {3, 5, 10, 15, 30};
        String[] labels = {"3 ثوانٍ", "5 ثوانٍ", "10 ثوانٍ", "15 ثانية", "30 ثانية"};
        long current = getImageSlideshowIntervalMs() / 1000L;
        int selected = 1;
        for (int i = 0; i < seconds.length; i++) if (seconds[i] == current) selected = i;
        newReceiverDialogBuilder().setTitle("مدة عرض كل صورة")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    getPlayerSettingsPrefs().edit()
                            .putLong("image_slideshow_interval_ms", seconds[which] * 1000L).apply();
                    dialog.dismiss();
                    if (imageSlideshowRunning) {
                        imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
                        imageSlideshowHandler.postDelayed(imageSlideshowRunnable, getImageSlideshowIntervalMs());
                    }
                    showImageControls();
                }).setNegativeButton("إغلاق", null).show();
    }

    private void showImageSettingsDialog() {
        String[] options = {"ملاءمة الصورة للشاشة", "ملء الشاشة مع قص الأطراف", "تكبير الصورة", "إعادة ضبط التكبير والتحريك", "مدة عرض الشرائح"};
        newReceiverDialogBuilder().setTitle("إعدادات عرض الصورة")
                .setItems(options, (dialog, which) -> {
                    if (imageView == null || imageView.getVisibility() != View.VISIBLE) return;
                    switch (which) {
                        case 0: imageView.setScaleType(ImageView.ScaleType.FIT_CENTER); resetImageTransform(); break;
                        case 1: imageView.setScaleType(ImageView.ScaleType.CENTER_CROP); resetImageTransform(); break;
                        case 2: imageZoomScale = Math.min(4.0f, Math.max(1.5f, imageZoomScale * 1.5f)); applyImageTransform(); break;
                        case 3: imageView.setScaleType(ImageView.ScaleType.FIT_CENTER); resetImageTransform(); break;
                        case 4: showImageSlideshowDurationDialog(); return;
                    }
                    showImageControls();
                }).setNegativeButton("إغلاق", null).show();
    }

    private TextView makeImageControl(String glyph) {
        TextView control = new TextView(this);
        control.setText(glyph);
        control.setTextColor(Color.WHITE);
        control.setTextSize(20);
        control.setGravity(Gravity.CENTER);
        control.setBackground(roundedBackground(
                Color.argb(255, 25, 43, 64), Color.argb(180, 75, 112, 137), 14));
        control.setElevation(dp(2));
        control.setFocusable(true);
        control.setClickable(true);
        return control;
    }

    private void navigateReceivedImage(int delta) {
        if (receivedImageQueue.isEmpty()) return;
        int next = receivedImageIndex + delta;
        if (next < 0 || next >= receivedImageQueue.size()) {
            if (delta > 0 && imageSlideshowRunning) next = 0;
            else return;
        }
        receivedImageIndex = next;
        navigatingImageQueue = true;
        showImage(receivedImageQueue.get(receivedImageIndex));
        navigatingImageQueue = false;
        showImageControls();
    }

    private void toggleImageSlideshow() {
        if (receivedImageQueue.size() < 2) {
            Toast.makeText(this, "استقبل أكتر من صورة لاستخدام عرض الشرائح", Toast.LENGTH_SHORT).show();
            return;
        }
        imageSlideshowRunning = !imageSlideshowRunning;
        imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
        if (imageSlideshowRunning) imageSlideshowHandler.postDelayed(imageSlideshowRunnable, getImageSlideshowIntervalMs());
        if (imagePlayPauseControl != null) imagePlayPauseControl.setText(imageSlideshowRunning ? "⏸" : "▶");
        showImageControls();
    }

    private void showImageControls() {
        if (imageView == null || imageView.getVisibility() != View.VISIBLE) return;
        setImageControlsVisible(true);
        imageControlsHandler.removeCallbacks(hideImageControlsRunnable);
        imageControlsHandler.postDelayed(hideImageControlsRunnable, 2000L);
    }

    private void setImageControlsVisible(boolean visible) {
        imageControlsVisible = visible;
        boolean imageActive = imageView != null && imageView.getVisibility() == View.VISIBLE;
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (imagePlaybackControls != null) imagePlaybackControls.setVisibility(imageActive && visible ? View.VISIBLE : View.GONE);
        if (imagePlayPauseControl != null) imagePlayPauseControl.setText(imageSlideshowRunning ? "⏸" : "▶");
        if (imagePreviousControl != null) imagePreviousControl.setAlpha(receivedImageIndex > 0 ? 1f : 0.45f);
        if (imageNextControl != null) imageNextControl.setAlpha(receivedImageIndex >= 0 && receivedImageIndex < receivedImageQueue.size() - 1 ? 1f : 0.45f);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        keepPersistentBrandBadgeOnTop();
    }

    private String playbackQualityCode(int height) {
        if (height == 480) return "SD";
        if (height == 720) return "HD";
        if (height == 1080) return "FHD";
        return "AU";
    }

    private void updatePlaybackQualityControl() {
        if (playerQualityControlButton == null) return;
        int height = getPlayerSettingsPrefs().getInt("max_video_height", 0);
        String code = playbackQualityCode(height);
        playerQualityControlButton.setText(code);
        playerQualityControlButton.setContentDescription(
                "جودة الفيديو الحالية: " + code + " — اضغط للتبديل بين SD وHD وFHD وAU");
    }

    private void cyclePlaybackQuality() {
        SharedPreferences prefs = getPlayerSettingsPrefs();
        int current = prefs.getInt("max_video_height", 0);
        int next = current == 480 ? 720 : current == 720 ? 1080
                : current == 1080 ? 0 : 480;
        prefs.edit().putInt("max_video_height", next).apply();
        if (player != null) {
            TrackSelectionParameters.Builder builder =
                    player.getTrackSelectionParameters().buildUpon();
            builder.setMaxVideoSize(Integer.MAX_VALUE,
                    next <= 0 ? Integer.MAX_VALUE : next);
            player.setTrackSelectionParameters(builder.build());
        }
        updatePlaybackQualityControl();
        String code = playbackQualityCode(next);
        Toast.makeText(this, "جودة الفيديو: " + code, Toast.LENGTH_SHORT).show();
    }

    private void showPlaybackTrackDialog(int trackType) {
        if (player == null) return;
        Tracks tracks = player.getCurrentTracks();
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        java.util.ArrayList<TrackSelectionOverride> overrides = new java.util.ArrayList<>();
        int selected = -1;
        if (trackType == C.TRACK_TYPE_TEXT) labels.add("إيقاف الترجمة");
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != trackType) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                androidx.media3.common.Format format = group.getTrackFormat(i);
                String language = format.language == null ? "" : format.language;
                String label = format.label == null || format.label.isEmpty()
                        ? language : format.label;
                if (label == null || label.isEmpty()) label = trackType == C.TRACK_TYPE_AUDIO
                        ? "صوت " + (labels.size() + 1) : "ترجمة " + (labels.size() + 1);
                labels.add(label + (language.isEmpty() ? "" : " (" + language + ")"));
                overrides.add(new TrackSelectionOverride(group.getMediaTrackGroup(), i));
                if (group.isTrackSelected(i)) selected = labels.size() - 1;
            }
        }
        if (labels.isEmpty() || (trackType == C.TRACK_TYPE_AUDIO && overrides.isEmpty())) {
            Toast.makeText(this, trackType == C.TRACK_TYPE_AUDIO
                    ? "لا توجد مسارات صوت إضافية في هذا الفيديو"
                    : "لا توجد ترجمة مدمجة في هذا الفيديو", Toast.LENGTH_SHORT).show();
            return;
        }
        if (trackType == C.TRACK_TYPE_TEXT && selected < 0) selected = 0;
        final int initial = Math.max(0, selected);
        newReceiverDialogBuilder()
                .setTitle(trackType == C.TRACK_TYPE_AUDIO ? "اختيار مسار الصوت" : "اختيار الترجمة")
                .setSingleChoiceItems(labels.toArray(new String[0]), initial, (dialog, which) -> {
                    TrackSelectionParameters.Builder builder = player.getTrackSelectionParameters().buildUpon()
                            .clearOverridesOfType(trackType);
                    if (trackType == C.TRACK_TYPE_TEXT && which == 0) {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
                    } else {
                        int overrideIndex = trackType == C.TRACK_TYPE_TEXT ? which - 1 : which;
                        builder.setTrackTypeDisabled(trackType, false);
                        builder.setOverrideForType(overrides.get(overrideIndex));
                    }
                    player.setTrackSelectionParameters(builder.build());
                    dialog.dismiss();
                }).setNegativeButton("إغلاق", null).show();
    }

    private void stylePlayerControllerFocus() {
        if (playerView == null) return;
        stylePlayerControllerFocusRecursive(playerView);
    }

    private void stylePlayerControllerFocusRecursive(View view) {
        if (view == null) return;
        if (!(view instanceof ViewGroup) && (view.isClickable() || view.isFocusable())) {
            view.setFocusable(true);
            view.setFocusableInTouchMode(true);
            if (android.os.Build.VERSION.SDK_INT >= 26) view.setDefaultFocusHighlightEnabled(false);
            view.setBackground(browserFocusBackground(Color.TRANSPARENT,
                    Color.TRANSPARENT, 10, false));
            view.setOnFocusChangeListener((focusedView, focused) -> {
                // Transparent at rest; a slim cool-blue outline and subtle tint
                // identify only the currently focused playback control.
                focusedView.setBackground(browserFocusBackground(
                        focused ? Color.argb(48, 105, 185, 255) : Color.TRANSPARENT,
                        focused ? Color.rgb(244, 198, 91) : Color.TRANSPARENT,
                        10, focused));
                focusedView.setElevation(focused ? dp(4) : 0);
            });
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                stylePlayerControllerFocusRecursive(group.getChildAt(i));
            }
        }
    }

    private void focusPlayPauseAsPlayerHome() {
        if (playerView == null) return;
        playerView.post(() -> {
            if (playerView == null || playerView.getVisibility() != View.VISIBLE) return;
            stylePlayerControllerFocus();
            View playPause = playerView.findViewById(androidx.media3.ui.R.id.exo_play_pause);
            if (playPause != null) {
                playPause.setFocusable(true);
                playPause.setFocusableInTouchMode(true);
                int topActionId = playerSettingsControlButton == null ? View.NO_ID : playerSettingsControlButton.getId();
                playPause.setNextFocusUpId(topActionId);
                if (playerSettingsControlButton != null) playerSettingsControlButton.setNextFocusDownId(playPause.getId());
                if (playerDownloadControlButton != null) playerDownloadControlButton.setNextFocusDownId(playPause.getId());
                if (playerSubtitleControlButton != null) playerSubtitleControlButton.setNextFocusDownId(playPause.getId());
                playPause.requestFocus();
            } else {
                playerView.requestFocus();
            }
            // Initial remote focus must not reveal playback controls.
            playerView.hideController();
        });
    }

    private void togglePlaybackFromRemote() {
        if (player == null) return;
        synchronized (playerLock) {
            if (player.isPlaying()) player.pause();
            else {
                if (player.getPlaybackState() == Player.STATE_ENDED) player.seekToDefaultPosition();
                player.play();
            }
        }
        if (playerView != null) showPlayerController();
    }

    private void showPlayerController() {
        if (playerView == null || playerView.getVisibility() != View.VISIBLE) return;
        playerView.showController();
        schedulePlayerControllerAutoHide();
    }

    private void schedulePlayerControllerAutoHide() {
        playerControlsHandler.removeCallbacks(hidePlayerControlsRunnable);
        if (playerView != null && playerView.getVisibility() == View.VISIBLE) {
            playerControlsHandler.postDelayed(hidePlayerControlsRunnable, 2000L);
        }
    }

    private void seekByConfiguredIncrement(int direction) {
        if (player == null) return;
        synchronized (playerLock) {
            long increment = player.getSeekForwardIncrement();
            long duration = player.getDuration();
            long target = Math.max(0L, player.getCurrentPosition() + (direction >= 0 ? increment : -increment));
            player.seekTo(duration > 0 ? Math.min(target, duration) : target);
        }
        if (playerView != null) showPlayerController();
    }

    private void restartCurrentVideo() {
        if (player == null) return;
        synchronized (playerLock) {
            player.seekTo(0L);
            player.play();
            if (playbackPrefs != null && currentPlaybackUrl != null) {
                playbackPrefs.edit().remove("position_" + currentPlaybackUrl.hashCode()).apply();
            }
        }
        Toast.makeText(this, "بدأ الفيديو من البداية", Toast.LENGTH_SHORT).show();
    }

    private void showPlaybackSpeedDialog() {
        final float[] values = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};
        final String[] labels = {"0.5x", "0.75x", "عادي (1.0x)", "1.25x", "1.5x", "1.75x", "2.0x"};
        int selected = 2;
        float current = player == null ? 1.0f : player.getPlaybackParameters().speed;
        for (int i = 0; i < values.length; i++) {
            if (Math.abs(values[i] - current) < 0.01f) selected = i;
        }
        newReceiverDialogBuilder()
                .setTitle("سرعة التشغيل")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (player != null) {
                        player.setPlaybackParameters(new PlaybackParameters(values[which]));
                        getPlayerSettingsPrefs().edit().putFloat("playback_speed", values[which]).apply();
                    }
                    dialog.dismiss();
                    Toast.makeText(this, "سرعة التشغيل: " + labels[which], Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void showPlaybackResizeDialog() {
        final int[] modes = {
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT,
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL,
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        };
        String[] labels = {"ملاءمة الشاشة (بدون قص)", "ملء الشاشة", "تكبير مع قص الأطراف"};
        int current = playerView == null
                ? androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                : getPlayerSettingsPrefs().getInt("resize_mode", androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
        int selected = 0;
        for (int i = 0; i < modes.length; i++) if (modes[i] == current) selected = i;
        newReceiverDialogBuilder()
                .setTitle("أبعاد الصورة")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    if (playerView != null) playerView.setResizeMode(modes[which]);
                    getPlayerSettingsPrefs().edit().putInt("resize_mode", modes[which]).apply();
                    dialog.dismiss();
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void showSleepTimerDialog() {
        final long[] minutes = {15, 30, 45, 60, 90, 120, 0};
        final String[] labels = {
                "15 دقيقة", "30 دقيقة", "45 دقيقة", "ساعة واحدة",
                "ساعة ونصف", "ساعتان", "إلغاء مؤقت النوم"
        };
        newReceiverDialogBuilder()
                .setTitle("مؤقت النوم")
                .setItems(labels, (dialog, which) -> {
                    sleepTimerHandler.removeCallbacks(sleepTimerRunnable == null
                            ? () -> { } : sleepTimerRunnable);
                    sleepTimerRunnable = null;
                    if (minutes[which] == 0) {
                        Toast.makeText(this, "تم إلغاء مؤقت النوم", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    final long delayMs = minutes[which] * 60_000L;
                    sleepTimerRunnable = () -> {
                        if (player != null) {
                            player.pause();
                            if (playerView != null && playerView.getVisibility() == View.VISIBLE) {
                                showPlayerController();
                            }
                        }
                        sleepTimerRunnable = null;
                        Toast.makeText(this, "انتهى مؤقت النوم وتم إيقاف التشغيل", Toast.LENGTH_LONG).show();
                    };
                    sleepTimerHandler.postDelayed(sleepTimerRunnable, delayMs);
                    Toast.makeText(this, "سيتم إيقاف التشغيل بعد " + labels[which],
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void showSeekIncrementDialog() {
        final int[] seconds = {10, 15, 30, 60};
        String[] labels = {"10 ثوانٍ", "15 ثانية", "30 ثانية", "60 ثانية"};
        long currentMs = getPlayerSettingsPrefs().getLong("seek_increment_ms", 10000L);
        int selected = 0;
        for (int i = 0; i < seconds.length; i++) {
            if (seconds[i] * 1000L == currentMs) selected = i;
        }
        newReceiverDialogBuilder()
                .setTitle("مدة التقديم والترجيع")
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    long value = seconds[which] * 1000L;
                    if (player != null) {
                        player.setSeekBackIncrementMs(value);
                        player.setSeekForwardIncrementMs(value);
                    }
                    getPlayerSettingsPrefs().edit().putLong("seek_increment_ms", value).apply();
                    dialog.dismiss();
                    Toast.makeText(this, "تم ضبط التقديم والترجيع إلى " + labels[which],
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

        private void showSubtitleOptionsDialog() {
        if (player == null || currentPlaybackUrl == null || currentPlaybackUrl.trim().isEmpty()) {
            Toast.makeText(this, "لا يوجد فيديو يعمل حاليًا", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = {
                "اختيار مسار ترجمة مدمج",
                "البحث عن ترجمة عربية",
                "إيقاف الترجمة"
        };
        newReceiverDialogBuilder()
                .setTitle("الترجمة")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showPlaybackTrackDialog(C.TRACK_TYPE_TEXT);
                    } else if (which == 1) {
                        searchAndApplyArabicSubtitle();
                    } else {
                        TrackSelectionParameters.Builder builder =
                                player.getTrackSelectionParameters().buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
                        player.setTrackSelectionParameters(builder.build());
                        Toast.makeText(this, "تم إيقاف الترجمة", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

// Arabic subtitles are searched only after the user presses the on-screen button.
    // Guest API access is provided by subtitles.website; availability/rate limits depend on that service.
    private boolean hasSupportedArabicSubtitleTrack() {
        if (player == null) return false;
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_TEXT) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                androidx.media3.common.Format format = group.getTrackFormat(i);
                String language = format.language == null ? "" : format.language.toLowerCase(Locale.ROOT);
                if (language.equals("ar") || language.startsWith("ar-") || language.equals("ara")) return true;
            }
        }
        return false;
    }

    // Subtitle search is user-initiated only; playback never performs background searches.

    private void searchAndApplyArabicSubtitle() {
        final String videoUrl = currentPlaybackUrl;
        if (videoUrl == null || videoUrl.trim().isEmpty() || player == null) {
            Toast.makeText(this, "لا يوجد فيديو يعمل حاليًا", Toast.LENGTH_SHORT).show();
            return;
        }
        String title = guessSubtitleTitle(videoUrl);
        if (title.isEmpty()) {
            promptSubtitleTitleAndSearch();
            return;
        }
        searchArabicSubtitle(title, videoUrl);
    }

    private void promptSubtitleTitleAndSearch() {
        EditText titleInput = new EditText(this);
        titleInput.setSingleLine(true);
        titleInput.setHint("اسم الفيلم أو المسلسل بالإنجليزي");
        titleInput.setText(guessSubtitleTitle(currentPlaybackUrl));
        newReceiverDialogBuilder()
                .setTitle("البحث عن ترجمة عربية")
                .setMessage("اكتب اسم الفيلم أو الحلقة لو اسم الرابط غير واضح.")
                .setView(titleInput)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("بحث", (dialog, which) -> {
                    String title = titleInput.getText().toString().trim();
                    if (!title.isEmpty()) searchArabicSubtitle(title, currentPlaybackUrl);
                    else Toast.makeText(this, "اكتب اسم الفيلم أولًا", Toast.LENGTH_SHORT).show();
                }).show();
    }

    private String guessSubtitleTitle(String mediaUrl) {
        try {
            if (mediaUrl != null && mediaUrl.startsWith("file:")
                    && isHttpUrl(originalIncomingMediaUrl)) {
                mediaUrl = originalIncomingMediaUrl;
            }
            String name = getUrlDeclaredFilename(mediaUrl);
            if (name.isEmpty()) {
                android.net.Uri uri = android.net.Uri.parse(mediaUrl);
                name = uri.getLastPathSegment();
            }
            if (name == null || name.trim().isEmpty()) return "";
            try { name = URLDecoder.decode(name, "UTF-8"); } catch (Exception ignored) { }
            int dot = name.lastIndexOf('.');
            if (dot > 0) name = name.substring(0, dot);
            name = name.replace('_', ' ').replace('.', ' ').replace('-', ' ');
            name = name.replaceAll("(?i)\\b(480p|720p|1080p|2160p|4k|8k|web[- ]?dl|webrip|bluray|blu[- ]?ray|hdrip|x264|x265|h264|h265|hevc|aac|dts)\\b", " ");
            name = name.replaceAll("\\s+", " ").trim();
            if (name.matches("(?i)^(index|master|playlist|video|stream|manifest|segment|file|media)$")) return "";
            return name;
        } catch (Exception e) {
            return "";
        }
    }

    private void searchArabicSubtitle(String title, String videoUrl) {
        searchArabicSubtitle(title, videoUrl, false);
    }

    private void searchArabicSubtitle(String title, String videoUrl, boolean automatic) {
        if (!automatic) Toast.makeText(this, "جارٍ البحث عن ترجمة عربية…", Toast.LENGTH_SHORT).show();
        Thread thread = new Thread(() -> {
            String downloadUrl = null;
            String subtitleName = "";
            String errorMessage = null;
            HttpURLConnection connection = null;
            try {
                String endpoint = "https://subtitles.website/strapi/api/search/subtitles?title="
                        + java.net.URLEncoder.encode(title, "UTF-8")
                        + "&language=ar&format=srt";
                connection = (HttpURLConnection) new URL(endpoint).openConnection();
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(20000);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("User-Agent", "AboEzzat Receiver Android");
                int status = connection.getResponseCode();
                if (status == 429) {
                    errorMessage = "وصل البحث للحد المجاني اليومي لمزوّد الترجمة (10 طلبات للضيف). جرّب بعد إعادة ضبط الحد اليومي.";
                    throw new java.io.IOException("Subtitle provider daily guest limit reached");
                }
                if (status == 401 || status == 403) {
                    errorMessage = "مزوّد الترجمة رفض الطلب. قد تحتاج الخدمة إلى مفتاح API أو أن الوصول غير متاح حاليًا.";
                    throw new java.io.IOException("Subtitle provider authorization failed: " + status);
                }
                if (status < 200 || status >= 300) {
                    throw new java.io.IOException("Subtitle search HTTP " + status);
                }
                StringBuilder jsonText = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        connection.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) jsonText.append(line);
                }
                JSONObject response = new JSONObject(jsonText.toString());
                org.json.JSONArray results = response.optJSONArray("data");
                if (results == null) results = response.optJSONArray("subtitles");
                int bestDownloads = -1;
                if (results != null) {
                    for (int i = 0; i < results.length(); i++) {
                        JSONObject item = results.optJSONObject(i);
                        if (item == null) continue;
                        String candidate = item.optString("download_url", "");
                        if (candidate.isEmpty()) candidate = item.optString("url", "");
                        if (candidate.isEmpty()) continue;
                        JSONObject language = item.optJSONObject("language");
                        String languageCode = language == null ? item.optString("language", "")
                                : language.optString("code", "");
                        String languageName = language == null ? "" : language.optString("name", "");
                        boolean arabic = "ar".equalsIgnoreCase(languageCode)
                                || "ara".equalsIgnoreCase(languageCode)
                                || "arabic".equalsIgnoreCase(languageCode)
                                || "العربية".equals(languageName);
                        // The endpoint is asked for Arabic; tolerate providers that omit language metadata.
                        if (!arabic && !languageCode.isEmpty()) continue;
                        int downloads = item.optInt("downloads", 0);
                        if (downloadUrl == null || downloads > bestDownloads) {
                            downloadUrl = candidate;
                            bestDownloads = downloads;
                            subtitleName = item.optString("release",
                                    item.optString("film_title", title));
                        }
                    }
                }
                if (downloadUrl == null) {
                    errorMessage = "لم يتم العثور على ترجمة عربية لهذا الفيلم.";
                } else {
                    if (!downloadUrl.startsWith("http://") && !downloadUrl.startsWith("https://")) {
                        if (!downloadUrl.startsWith("/")) downloadUrl = "/" + downloadUrl;
                        downloadUrl = "https://subtitles.website/strapi" + downloadUrl;
                    }
                    File cacheDir = new File(getCacheDir(), "arabic_subtitles");
                    if (!cacheDir.exists() && !cacheDir.mkdirs()) {
                        throw new java.io.IOException("Could not create subtitle cache");
                    }
                    File subtitleFile = new File(cacheDir, "subtitle_" + Math.abs(videoUrl.hashCode()) + ".srt");
                    HttpURLConnection downloadConnection = (HttpURLConnection) new URL(downloadUrl).openConnection();
                    downloadConnection.setConnectTimeout(15000);
                    downloadConnection.setReadTimeout(30000);
                    downloadConnection.setInstanceFollowRedirects(true);
                    downloadConnection.setRequestProperty("User-Agent", "AboEzzat Receiver Android");
                    try {
                        int downloadStatus = downloadConnection.getResponseCode();
                        if (downloadStatus < 200 || downloadStatus >= 300) {
                            throw new java.io.IOException("Subtitle download HTTP " + downloadStatus);
                        }
                        try (InputStream raw = downloadConnection.getInputStream();
                             BufferedInputStream buffered = new BufferedInputStream(raw)) {
                            buffered.mark(4);
                            int first = buffered.read();
                            int second = buffered.read();
                            buffered.reset();
                            if (first == 'P' && second == 'K') {
                                boolean extracted = false;
                                try (ZipInputStream zip = new ZipInputStream(buffered)) {
                                    ZipEntry entry;
                                    while ((entry = zip.getNextEntry()) != null) {
                                        if (!entry.isDirectory() && entry.getName().toLowerCase(Locale.ROOT).endsWith(".srt")) {
                                            try (FileOutputStream out = new FileOutputStream(subtitleFile)) {
                                                byte[] buffer = new byte[8192];
                                                int count;
                                                while ((count = zip.read(buffer)) != -1) out.write(buffer, 0, count);
                                            }
                                            extracted = true;
                                            break;
                                        }
                                    }
                                }
                                if (!extracted) throw new java.io.IOException("ZIP did not contain SRT");
                            } else {
                                try (FileOutputStream out = new FileOutputStream(subtitleFile)) {
                                    byte[] buffer = new byte[8192];
                                    int count;
                                    while ((count = buffered.read(buffer)) != -1) out.write(buffer, 0, count);
                                }
                            }
                        }
                    } finally {
                        downloadConnection.disconnect();
                    }
                    if (subtitleFile.length() < 20) throw new java.io.IOException("Subtitle file is empty");
                    trimTemporaryDirectory(cacheDir, 32L * 1024L * 1024L);
                    final File readyFile = subtitleFile;
                    final String readyName = subtitleName;
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        if (!videoUrl.equals(currentPlaybackUrl)) {
                            Toast.makeText(MainActivity.this, "الفيديو اتغير قبل اكتمال البحث؛ لم يتم تطبيق الترجمة.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (applySubtitleFile(readyFile)) {
                            Toast.makeText(MainActivity.this, "تم تشغيل الترجمة العربية" +
                                    (readyName.isEmpty() ? "" : ": " + readyName), Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this, "تم تنزيل الترجمة لكن تعذّر إضافتها للفيديو.", Toast.LENGTH_LONG).show();
                        }
                    });
                }
            } catch (Exception e) {
                Log.w(TAG, "Arabic subtitle search/download failed", e);
                if (errorMessage == null) errorMessage = "تعذّر البحث أو تنزيل الترجمة. جرّب لاحقًا.";
            } finally {
                if (connection != null) connection.disconnect();
            }
            if (errorMessage != null && !automatic) {
                final String message = errorMessage;
                runOnUiThread(() -> {
                    if (!isFinishing()) new AlertDialog.Builder(MainActivity.this)
                            .setTitle("الترجمة العربية")
                            .setMessage(message)
                            .setPositiveButton("حسنًا", null)
                            .show();
                });
            }
        }, "ReceiverArabicSubtitleSearch");
        thread.setDaemon(true);
        thread.start();
    }

    private boolean applySubtitleFile(File subtitleFile) {
        if (player == null || currentPlaybackUrl == null || currentPlaybackUrl.trim().isEmpty()
                || subtitleFile == null || !subtitleFile.isFile()) return false;
        try {
            synchronized (playerLock) {
                long position = Math.max(0L, player.getCurrentPosition());
                boolean wasPlaying = player.isPlaying();
                savePlaybackPositionLocked();
                MediaItem.SubtitleConfiguration subtitleConfig =
                        new MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subtitleFile))
                                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                                .setLanguage("ar")
                                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                .build();
                MediaItem.Builder videoItemBuilder = new MediaItem.Builder()
                        .setUri(currentPlaybackUrl);
                applyKnownPlaylistMimeType(videoItemBuilder, currentPlaybackUrl);
                MediaItem videoItem = videoItemBuilder
                        .setSubtitleConfigurations(java.util.Collections.singletonList(subtitleConfig))
                        .build();
                DefaultMediaSourceFactory factory = createMediaSourceFactory(currentPlaybackHeaders);
                MediaSource videoSource = factory.createMediaSource(videoItem);
                if (currentPlaybackAudioUrl != null && !currentPlaybackAudioUrl.trim().isEmpty()) {
                    MediaSource audioSource = factory.createMediaSource(
                            createPlaybackMediaItem(currentPlaybackAudioUrl));
                    player.setMediaSource(new MergingMediaSource(true, videoSource, audioSource));
                } else {
                    player.setMediaSource(videoSource);
                }
                // A downloaded subtitle is enabled only because the user explicitly requested it.
                player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setSelectTextByDefault(true)
                        .build());
                player.prepare();
                player.seekTo(position);
                if (wasPlaying) player.play();
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Could not apply Arabic subtitle", e);
            return false;
        }
    }

    private String describeTikTokFlvBytes(byte[] data, int length) {
        if (data == null || length <= 0) return "empty";
        int size = Math.min(length, data.length);
        if (size < 9) return "header=incomplete(" + size + ")";
        boolean signature = data[0] == 'F' && data[1] == 'L' && data[2] == 'V';
        int headerSize = ((data[5] & 0xFF) << 24) | ((data[6] & 0xFF) << 16)
                | ((data[7] & 0xFF) << 8) | (data[8] & 0xFF);
        StringBuilder out = new StringBuilder();
        out.append("signature=").append(signature ? "FLV" : "invalid")
                .append(", version=").append(data[3] & 0xFF)
                .append(", flags=").append(data[4] & 0xFF)
                .append(", header_size=").append(headerSize);
        if (!signature || headerSize < 9 || headerSize > size) return out.toString() + ", tags=unavailable";
        int position = headerSize + 4; // Skip PreviousTagSize0.
        int tags = 0, audio = 0, video = 0, script = 0, malformed = 0;
        StringBuilder types = new StringBuilder();
        while (position + 11 <= size && tags < 512) {
            int type = data[position] & 0xFF;
            int dataSize = ((data[position + 1] & 0xFF) << 16)
                    | ((data[position + 2] & 0xFF) << 8) | (data[position + 3] & 0xFF);
            long next = (long) position + 11L + dataSize + 4L;
            if (next > size) {
                malformed++;
                break;
            }
            tags++;
            if (type == 8) audio++;
            else if (type == 9) video++;
            else if (type == 18) script++;
            if (types.length() < 120) {
                if (types.length() > 0) types.append(',');
                types.append(type).append(':').append(dataSize);
            }
            position = (int) next;
        }
        out.append(", tags=").append(tags)
                .append(", audio_tags=").append(audio)
                .append(", video_tags=").append(video)
                .append(", script_tags=").append(script)
                .append(", incomplete_tag=").append(malformed > 0)
                .append(", tag_types=[").append(types).append("]");
        return out.toString();
    }

    private String describeTikTokTransferError(Throwable error) {
        if (error == null) return "none";
        StringBuilder out = new StringBuilder();
        Throwable current = error;
        int depth = 0;
        while (current != null && depth++ < 6) {
            if (out.length() > 0) out.append(" -> ");
            out.append(current.getClass().getSimpleName());
            String message = current.getMessage();
            if (message != null && !message.trim().isEmpty()) {
                // Exception messages can contain signed URLs. Keep only a short,
                // URL-redacted summary for the local diagnostic.
                String safe = redactSensitiveUrl(message);
                safe = safe.replaceAll("https?://\\S+", "[URL]");
                if (safe.length() > 140) safe = safe.substring(0, 140);
                out.append('(').append(safe).append(')');
            }
            current = current.getCause();
        }
        return out.toString();
    }

    private boolean isCastMediaPortUrl(String value) {
        try { return Uri.parse(value).getPort() == 8088; }
        catch (Exception ignored) { return false; }
    }

    private void configurePinnedCastMediaConnection(HttpURLConnection connection, String mediaUrl)
            throws Exception {
        if (isCastMediaPortUrl(mediaUrl) && !isPhoneLocalMediaUrl(mediaUrl)) {
            throw new java.security.cert.CertificateException("Unpinned or plaintext Cast media URL rejected");
        }
        if (!isPhoneLocalMediaUrl(mediaUrl)) return;
        if (!(connection instanceof HttpsURLConnection)) {
            throw new java.security.cert.CertificateException("Cast media requires HTTPS");
        }
        String host = Uri.parse(mediaUrl).getHost();
        String pin = getSharedPreferences("AboEzzatReceiverMediaTlsPins", MODE_PRIVATE)
                .getString("pin_" + host.toLowerCase(Locale.ROOT), "");
        if (pin == null || !pin.matches("[A-Za-z0-9_-]{43}")) {
            throw new java.security.cert.CertificateException("Cast media certificate has not been pinned");
        }
        final byte[] expectedPin = android.util.Base64.decode(pin,
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        if (expectedPin.length != 32) throw new java.security.cert.CertificateException("Invalid media pin");
        X509TrustManager trustManager = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                throw new CertificateException("Client certificates are not accepted");
            }
            @Override public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                if (chain == null || chain.length == 0
                        || !matchesCastMediaCertificate(chain[0], expectedPin)) {
                    throw new CertificateException("Cast media certificate pin mismatch");
                }
            }
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new javax.net.ssl.TrustManager[]{trustManager}, new java.security.SecureRandom());
        HttpsURLConnection https = (HttpsURLConnection) connection;
        https.setSSLSocketFactory(sslContext.getSocketFactory());
        https.setHostnameVerifier((hostname, session) -> {
            if (hostname == null || !host.equalsIgnoreCase(hostname)) return false;
            try {
                java.security.cert.Certificate[] peer = session.getPeerCertificates();
                return peer.length > 0 && peer[0] instanceof X509Certificate
                        && matchesCastMediaCertificate((X509Certificate) peer[0], expectedPin);
            } catch (Exception ignored) { return false; }
        });
        connection.setInstanceFollowRedirects(false);
    }

    private OkHttpClient createPinnedCastMediaClient(String host) throws Exception {
        if (host == null || host.trim().isEmpty()) throw new IllegalArgumentException("Missing media host");
        String pin = getSharedPreferences("AboEzzatReceiverMediaTlsPins", MODE_PRIVATE)
                .getString("pin_" + host.toLowerCase(Locale.ROOT), "");
        if (pin == null || !pin.matches("[A-Za-z0-9_-]{43}")) {
            throw new java.security.cert.CertificateException("Cast media certificate has not been pinned");
        }
        final byte[] expectedPin = android.util.Base64.decode(pin,
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        if (expectedPin.length != 32) throw new java.security.cert.CertificateException("Invalid media pin length");
        X509TrustManager trustManager = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                throw new CertificateException("Client certificates are not accepted");
            }
            @Override public void checkServerTrusted(X509Certificate[] chain, String authType)
                    throws CertificateException {
                if (chain == null || chain.length == 0 || !matchesCastMediaCertificate(chain[0], expectedPin)) {
                    throw new CertificateException("Cast media certificate pin mismatch");
                }
            }
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, new javax.net.ssl.TrustManager[]{trustManager}, new java.security.SecureRandom());
        HostnameVerifier hostnameVerifier = (hostname, session) -> {
            if (hostname == null || !host.equalsIgnoreCase(hostname)) return false;
            try {
                java.security.cert.Certificate[] peer = session.getPeerCertificates();
                return peer.length > 0 && peer[0] instanceof X509Certificate
                        && matchesCastMediaCertificate((X509Certificate) peer[0], expectedPin);
            } catch (Exception ignored) { return false; }
        };
        return new OkHttpClient.Builder()
                .sslSocketFactory(sslContext.getSocketFactory(), trustManager)
                .hostnameVerifier(hostnameVerifier)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
    }

    private boolean matchesCastMediaCertificate(X509Certificate certificate, byte[] expectedPin) {
        try {
            certificate.checkValidity();
            byte[] actual = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(certificate.getEncoded());
            return java.security.MessageDigest.isEqual(actual, expectedPin);
        } catch (Exception ignored) { return false; }
    }

    // Keep transient network interruptions recoverable while never retrying TLS,
    // parsing, missing-file, or permanent HTTP client errors.
    private static final class ReceiverNetworkRetryPolicy
            extends androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy {
        ReceiverNetworkRetryPolicy() {
            super(Integer.MAX_VALUE);
        }

        @Override
        public long getRetryDelayMsFor(
                androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo info) {
            java.io.IOException error = info.exception;
            Throwable cause = error;
            while (cause != null) {
                if (cause instanceof javax.net.ssl.SSLException
                        || cause instanceof androidx.media3.common.ParserException
                        || cause instanceof java.io.FileNotFoundException
                        || cause instanceof androidx.media3.datasource.HttpDataSource.CleartextNotPermittedException
                        || cause instanceof androidx.media3.exoplayer.upstream.Loader.UnexpectedLoaderException) {
                    return C.TIME_UNSET;
                }
                cause = cause.getCause();
            }
            if (androidx.media3.datasource.DataSourceException
                    .isCausedByPositionOutOfRange(error)) {
                return C.TIME_UNSET;
            }
            if (error instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                int code = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) error)
                        .responseCode;
                if (code != 408 && code != 429 && code != 500
                        && code != 502 && code != 503 && code != 504) {
                    return C.TIME_UNSET;
                }
            }
            // Retry transient I/O failures with a capped backoff until connectivity returns.
            return Math.min(Math.max(0L, (info.errorCount - 1L) * 1000L), 5000L);
        }
    }

    private DefaultMediaSourceFactory createMediaSourceFactory(java.util.Map<String, String> requestHeaders) {
        return createMediaSourceFactory(requestHeaders, currentPlaybackUrl);
    }

    private DefaultMediaSourceFactory createMediaSourceFactory(
            java.util.Map<String, String> requestHeaders, String sourceMediaUrl) {
        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(20000).setReadTimeoutMs(60000)
                .setTransferListener(new androidx.media3.datasource.TransferListener() {
                    @Override
                    public void onTransferInitializing(androidx.media3.datasource.DataSource source,
                                                       androidx.media3.datasource.DataSpec dataSpec,
                                                       boolean isNetwork) {}

                    @Override
                    public void onTransferStart(androidx.media3.datasource.DataSource source,
                                                androidx.media3.datasource.DataSpec dataSpec,
                                                boolean isNetwork) {
                        String requestUrl = dataSpec.uri == null ? "" : dataSpec.uri.toString();
                        String responseUrl = source.getUri() == null ? "" : source.getUri().toString();
                        String host = "";
                        String path = "";
                        try {
                            Uri parsed = Uri.parse(responseUrl.isEmpty() ? requestUrl : responseUrl);
                            host = parsed.getHost() == null ? "" : parsed.getHost();
                            path = parsed.getPath() == null ? "" : parsed.getPath();
                        } catch (Exception ignored) { }
                        StringBuilder response = new StringBuilder("Media HTTP response: host=")
                                .append(host).append(", path=")
                                .append(path.length() > 80 ? path.substring(0, 80) : path);
                        String status = "unknown";
                        try {
                            java.lang.reflect.Method method = source.getClass().getMethod("getResponseCode");
                            Object value = method.invoke(source);
                            if (value instanceof Number) status = String.valueOf(((Number) value).intValue());
                        } catch (Exception ignored) { }
                        if (source instanceof androidx.media3.datasource.HttpDataSource) {
                            java.util.Map<String, java.util.List<String>> headers =
                                    ((androidx.media3.datasource.HttpDataSource) source).getResponseHeaders();
                            if (headers != null) {
                                for (java.util.Map.Entry<String, java.util.List<String>> entry : headers.entrySet()) {
                                    String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
                                    if (!("content-type".equals(key) || "content-length".equals(key)
                                            || "server".equals(key) || "accept-ranges".equals(key)
                                            || "content-range".equals(key) || "content-encoding".equals(key)
                                            || "transfer-encoding".equals(key) || "cache-control".equals(key)
                                            || "connection".equals(key) || "location".equals(key))) continue;
                                    String value = entry.getValue() == null ? "" : String.join(", ", entry.getValue());
                                    if ("location".equals(key)) value = redactSensitiveUrl(value);
                                    if (value.length() > 180) value = value.substring(0, 180);
                                    response.append(" / ").append(key).append("=").append(value);
                                }
                            }
                        }
                        lastMediaHttpResponseDiagnostic = response.toString() + ", status=" + status;
                        lastMediaHttpBytesReceived = 0L;
                        if (isTikTokCdnVideoUrl(requestUrl)) {
                            synchronized (tikTokCdnDiagnosticLock) {
                                lastTikTokCdnResponseDiagnostic = response.toString();
                                lastTikTokCdnHttpStatus = status;
                                lastTikTokCdnBytesReceived = 0L;
                                lastTikTokCdnInitialBytes = "not captured";
                                lastTikTokCdnTransferEnded = false;
                                lastTikTokCdnReachedEof = false;
                                lastTikTokCdnTransferStartMs = System.currentTimeMillis();
                                lastTikTokCdnTransferDurationMs = -1L;
                                lastTikTokCdnReadError = "none";
                                lastTikTokCdnFlvProbe = "capturing";
                            }
                        }
                        Log.i(TAG, lastMediaHttpResponseDiagnostic);
                    }

                    @Override
                    public void onBytesTransferred(androidx.media3.datasource.DataSource source,
                                                   androidx.media3.datasource.DataSpec dataSpec,
                                                   boolean isNetwork, int bytesTransferred) {
                        if (bytesTransferred > 0) {
                            lastMediaHttpBytesReceived += bytesTransferred;
                            if (isTikTokCdnVideoUrl(dataSpec.uri.toString())) {
                                synchronized (tikTokCdnDiagnosticLock) {
                                    lastTikTokCdnBytesReceived += bytesTransferred;
                                }
                            }
                        }
                    }

                    @Override
                    public void onTransferEnd(androidx.media3.datasource.DataSource source,
                                              androidx.media3.datasource.DataSpec dataSpec,
                                              boolean isNetwork) {
                        lastMediaHttpResponseDiagnostic += ", transfer=ended, bytes="
                                + lastMediaHttpBytesReceived;
                        if (isTikTokCdnVideoUrl(dataSpec.uri.toString())) {
                            synchronized (tikTokCdnDiagnosticLock) {
                                lastTikTokCdnTransferEnded = true;
                                if (lastTikTokCdnTransferStartMs > 0L) {
                                    lastTikTokCdnTransferDurationMs =
                                            Math.max(0L, System.currentTimeMillis() - lastTikTokCdnTransferStartMs);
                                }
                            }
                        }
                    }
                });
        java.util.Map<String, String> safe = new java.util.LinkedHashMap<>();
        if (requestHeaders != null) {
            for (java.util.Map.Entry<String, String> entry : requestHeaders.entrySet()) {
                String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase(Locale.ROOT);
                if (("user-agent".equals(key) || "referer".equals(key) || "origin".equals(key)
                        || "accept".equals(key) || "accept-language".equals(key) || "cookie".equals(key)
                        || "sec-fetch-site".equals(key) || "sec-fetch-mode".equals(key)
                        || "sec-fetch-dest".equals(key) || "sec-ch-ua".equals(key)
                        || "sec-ch-ua-mobile".equals(key) || "sec-ch-ua-platform".equals(key)
                        || "priority".equals(key))
                        && entry.getValue() != null
                        && entry.getValue().length() <= ("cookie".equals(key) ? 8192 : 2048)
                        && !entry.getValue().contains("\r") && !entry.getValue().contains("\n")) {
                    safe.put(entry.getKey(), entry.getValue());
                }
            }
        }
        applyYouTubePlaybackDefaults(safe, sourceMediaUrl);
        httpFactory.setDefaultRequestProperties(safe);
        if (isCastMediaPortUrl(sourceMediaUrl) && !isPhoneLocalMediaUrl(sourceMediaUrl)) {
            throw new IllegalStateException("Plaintext or malformed Cast media URL rejected");
        }
        androidx.media3.datasource.DataSource.Factory networkFactory = httpFactory;
        if (isPhoneLocalMediaUrl(sourceMediaUrl)) {
            try {
                String mediaHost = Uri.parse(sourceMediaUrl).getHost();
                OkHttpClient pinnedMediaClient = createPinnedCastMediaClient(mediaHost);
                networkFactory = new OkHttpDataSource.Factory(pinnedMediaClient);
            } catch (Exception pinError) {
                Log.e(TAG, "Pinned local media TLS setup failed; refusing plaintext fallback", pinError);
                throw new IllegalStateException("Local media certificate verification failed", pinError);
            }
        }
        androidx.media3.datasource.DataSource.Factory upstreamFactory =
                new DefaultDataSource.Factory(this, networkFactory);
        // Buffer only the first 64 KiB for bounded FLV tag diagnostics. No media
        // payload or signed URL is written to logs or persistent storage.
        androidx.media3.datasource.DataSource.Factory diagnosticFactory = () -> {
            final androidx.media3.datasource.DataSource upstream = upstreamFactory.createDataSource();
            return new androidx.media3.datasource.DataSource() {
                private boolean captureTikTok;
                private final java.io.ByteArrayOutputStream captured = new java.io.ByteArrayOutputStream(4096);
                private final StringBuilder capturedHex = new StringBuilder();
                private int capturedByteCount;

                private void recordMediaRequestFailure(androidx.media3.datasource.DataSpec dataSpec,
                                                       java.io.IOException error) {
                    String host = "";
                    String path = "";
                    try {
                        Uri parsed = dataSpec == null || dataSpec.uri == null ? Uri.EMPTY : dataSpec.uri;
                        host = parsed.getHost() == null ? "" : parsed.getHost();
                        path = parsed.getPath() == null ? "" : parsed.getPath();
                    } catch (Exception ignored) { }
                    String status = "unavailable";
                    try {
                        if (error instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
                            status = String.valueOf(
                                    ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) error).responseCode);
                        }
                    } catch (Exception ignored) { }
                    String safePath = path.length() > 100 ? path.substring(0, 100) : path;
                    lastMediaHttpResponseDiagnostic = "Failed media request: host=" + host
                            + ", path=" + safePath + ", status=" + status
                            + ", error=" + error.getClass().getSimpleName();
                    lastMediaHttpBytesReceived = 0L;
                    Log.w(TAG, lastMediaHttpResponseDiagnostic);
                }

                private void publishProbe() {
                    if (!captureTikTok) return;
                    byte[] bytes = captured.toByteArray();
                    String probe = describeTikTokFlvBytes(bytes, bytes.length);
                    synchronized (tikTokCdnDiagnosticLock) {
                        lastTikTokCdnFlvProbe = probe;
                        if (capturedHex.length() > 0) lastTikTokCdnInitialBytes = capturedHex.toString();
                    }
                }

                private void recordReadError(java.io.IOException error) {
                    if (!captureTikTok) return;
                    publishProbe();
                    synchronized (tikTokCdnDiagnosticLock) {
                        lastTikTokCdnReadError = describeTikTokTransferError(error);
                    }
                }

                @Override
                public void addTransferListener(androidx.media3.datasource.TransferListener listener) {
                    upstream.addTransferListener(listener);
                }

                @Override
                public long open(androidx.media3.datasource.DataSpec dataSpec) throws java.io.IOException {
                    captureTikTok = isTikTokCdnVideoUrl(dataSpec.uri.toString());
                    captured.reset();
                    capturedHex.setLength(0);
                    capturedByteCount = 0;
                    if (captureTikTok) {
                        synchronized (tikTokCdnDiagnosticLock) {
                            lastTikTokCdnInitialBytes = "waiting";
                            lastTikTokCdnFlvProbe = "waiting";
                            lastTikTokCdnReadError = "none";
                        }
                    }
                    try {
                        return upstream.open(dataSpec);
                    } catch (java.io.IOException error) {
                        recordMediaRequestFailure(dataSpec, error);
                        recordReadError(error);
                        throw error;
                    }
                }

                @Override
                public int read(byte[] buffer, int offset, int length) throws java.io.IOException {
                    try {
                        int count = upstream.read(buffer, offset, length);
                        if (captureTikTok && count == androidx.media3.common.C.RESULT_END_OF_INPUT) {
                            synchronized (tikTokCdnDiagnosticLock) {
                                lastTikTokCdnReachedEof = true;
                            }
                            publishProbe();
                        }
                        if (captureTikTok && count > 0) {
                            int room = 65536 - captured.size();
                            if (room > 0) captured.write(buffer, offset, Math.min(room, count));
                            if (capturedByteCount < 16) {
                                int take = Math.min(16 - capturedByteCount, count);
                                for (int i = 0; i < take; i++) {
                                    if (capturedHex.length() > 0) capturedHex.append(' ');
                                    capturedHex.append(String.format(Locale.ROOT, "%02X",
                                            buffer[offset + i] & 0xFF));
                                }
                                capturedByteCount += take;
                                synchronized (tikTokCdnDiagnosticLock) {
                                    lastTikTokCdnInitialBytes = capturedHex.toString();
                                }
                            }
                        }
                        return count;
                    } catch (java.io.IOException error) {
                        recordReadError(error);
                        throw error;
                    }
                }

                @Override
                public android.net.Uri getUri() {
                    return upstream.getUri();
                }

                @Override
                public java.util.Map<String, java.util.List<String>> getResponseHeaders() {
                    return upstream.getResponseHeaders();
                }

                @Override
                public void close() throws java.io.IOException {
                    if (captureTikTok) publishProbe();
                    try {
                        upstream.close();
                    } catch (java.io.IOException error) {
                        recordReadError(error);
                        throw error;
                    }
                }
            };
        };
        return new DefaultMediaSourceFactory(diagnosticFactory)
                .setLoadErrorHandlingPolicy(new ReceiverNetworkRetryPolicy());
    }

    // الصورة تظل ظاهرة بينما يشغّل ExoPlayer الصوت في الخلفية.

    /**
     * YouTube-only fallback: keep AboEzzat Receiver as the primary player.
     * SmartTube is attempted only after Media3 reports a playback error.
     * Ordinary MP4/HLS/DASH links are not handed to SmartTube.
     */
    /**
     * SmartTube is only a fallback for the original YouTube page URL.
     * Arbitrary direct MP4/HLS links remain Receiver/ExoPlayer content.
     */
    private boolean tryOpenSmartTubeFallback(String failedUrl) {
        if (!isYouTubeUrl(failedUrl)) return false;
        Uri uri;
        try {
            uri = Uri.parse(failedUrl.trim());
        } catch (Exception ignored) {
            return false;
        }
        String[] smartTubePackages = {
                "com.liskovsoft.smarttubetv.beta",
                "com.liskovsoft.smarttubetv"
        };
        for (String packageName : smartTubePackages) {
            try {
                android.content.Intent intent = new android.content.Intent(
                        android.content.Intent.ACTION_VIEW, uri);
                intent.setPackage(packageName);
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                if (intent.resolveActivity(getPackageManager()) != null) {
                    startActivity(intent);
                    Log.i(TAG, "Opened original YouTube page in SmartTube: " + packageName);
                    return true;
                }
            } catch (Exception e) {
                Log.w(TAG, "SmartTube fallback failed for " + packageName, e);
            }
        }
        return false;
    }

    private void playAudioAlongsideImage(String audioUrl) {
        stopTikTokFfmpegPipeline();
        
        currentPlaybackUrl = audioUrl;
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
        try {
            synchronized (playerLock) {
                if (player == null) {
                    player = createReceiverPlayer(true);
                    player.setVolume(muted ? 0.0f : lastNonZeroVolume);
                    playerView.setPlayer(player);
                }
                savePlaybackPositionLocked();
                player.stop();
                player.clearMediaItems();
                MediaSource preloadedAudio = getManagedQueuePreloadedSource(audioUrl);
                if (preloadedAudio != null) player.setMediaSource(preloadedAudio);
                else player.setMediaItem(MediaItem.fromUri(audioUrl));
                if (managedQueueActive && managedQueueCurrentItemStarted) {
                    managedQueueExpectedPlayerUrl = player.getCurrentMediaItem() != null
                            && player.getCurrentMediaItem().localConfiguration != null
                            ? player.getCurrentMediaItem().localConfiguration.uri.toString() : "";
                }
                player.prepare();
                long savedPosition = playbackPrefs == null ? 0L
                        : playbackPrefs.getLong("position_" + audioUrl.hashCode(), 0L);
                if (savedPosition > 5000L) player.seekTo(savedPosition);
                player.play();
                playerView.setVisibility(View.GONE);
            }
        } catch (Exception e) {
            Log.e(TAG, "Audio with image playback error", e);
            showWelcome();
        }
    }

    // Conservative host-based ad filter for the optional fallback browser.
    // It targets known ad/analytics domains only and avoids generic media/CDN hosts.
    private boolean isKnownBrowserAdRequest(String requestUrl) {
        try {
            android.net.Uri uri = android.net.Uri.parse(requestUrl);
            String host = uri.getHost();
            if (host == null) return false;
            host = host.toLowerCase(java.util.Locale.ROOT);
            String[] domains = {
                    "doubleclick.net", "googlesyndication.com", "adservice.google.com",
                    "googleadservices.com", "adnxs.com", "criteo.com", "outbrain.com",
                    "taboola.com", "popads.net", "popcash.net", "propellerads.com",
                    "exoclick.com", "smartadserver.com", "scorecardresearch.com",
                    "zedo.com", "adroll.com", "pubmatic.com", "rubiconproject.com",
                    "adsrvr.org", "advertising.com", "adform.net", "amazon-adsystem.com",
                    "bidswitch.net", "casalemedia.com", "contextweb.com", "demdex.net",
                    "everesttech.net", "flashtalking.com", "lijit.com", "media.net",
                    "moatads.com", "openx.net", "quantserve.com", "rlcdn.com",
                    "sharethrough.com", "simpli.fi", "teads.tv", "thetradedesk.com",
                    "triplelift.com", "undertone.com", "yieldmo.com", "33across.com",
                    "adsterra.com", "trafficstars.com", "hilltopads.net", "adcash.com",
                    "clickadu.com", "admaven.com", "monetag.com", "mgid.com",
                    "revcontent.com", "trafficjunky.net", "juicyads.com", "exdynsrv.com"
            };
            for (String domain : domains) if (host.equals(domain) || host.endsWith("." + domain)) return true;
        } catch (Exception ignored) { }
        return false;
    }

    private void showImage(String imageUrl) {
        final long imageRequestGeneration = ++imageLoadGeneration;
        if (isCastMediaPortUrl(imageUrl) && !isPhoneLocalMediaUrl(imageUrl)) {
            Toast.makeText(this, "رابط صورة Cast غير مشفر أو غير موثوق.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!managedQueueActive && !navigatingImageQueue && imageUrl != null && !imageUrl.trim().isEmpty()) {
            if (receivedImageIndex < 0 || receivedImageQueue.isEmpty()
                    || !imageUrl.equals(receivedImageQueue.get(receivedImageQueue.size() - 1))) {
                receivedImageQueue.add(imageUrl);
                receivedImageIndex = receivedImageQueue.size() - 1;
                while (receivedImageQueue.size() > MAX_RECEIVED_IMAGE_HISTORY) {
                    receivedImageQueue.remove(0);
                    receivedImageIndex = Math.max(0, receivedImageIndex - 1);
                }
            }
        }
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        stopCurrentPlayer();
        resetImageTransform();

        playerView.setVisibility(View.GONE);
        // Never leave the startup prebuffer overlay covering the home screen.
        setPlayerBufferingVisible(false);
        if (playerSubtitleButton != null) playerSubtitleButton.setVisibility(View.GONE);
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        currentImageUrl = imageUrl;
        setImageControlsVisible(false);
        if (fallbackWebView != null) fallbackWebView.setVisibility(View.GONE);
        welcomeScreen.setVisibility(View.GONE);
        welcomeBackground.setVisibility(View.GONE);
        if (welcomePortraitFrame != null) welcomePortraitFrame.setVisibility(View.GONE);
        if (welcomeGreetingOverlay != null) welcomeGreetingOverlay.setVisibility(View.GONE);
        connectionCard.setVisibility(View.GONE);

        if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);
        hideHomeConnectionCardForPlayback();
        imageView.setVisibility(View.VISIBLE);
        imageLoading.setVisibility(View.VISIBLE);
        imageView.setImageDrawable(null);

        Bitmap preloadedImage = null;
        if (managedQueueActive && managedPlaybackQueueIndex >= 0) {
            preloadedImage = managedQueuePreloadedImages.remove(managedPlaybackQueueIndex);
        }
        if (preloadedImage != null && !preloadedImage.isRecycled()) {
            imageLoading.setVisibility(View.GONE);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setImageBitmap(preloadedImage);
            imageView.setVisibility(View.VISIBLE);
            showImageControls();
            if (playerSettingsButton != null) playerSettingsButton.bringToFront();
            if (playerDownloadButton != null) playerDownloadButton.bringToFront();
            if (playerSubtitleButton != null) playerSubtitleButton.bringToFront();
            persistExtractionState();
            if (managedQueueActive && managedPlaybackQueueIndex < managedPlaybackQueue.size()) {
                JSONObject currentQueueItem = managedPlaybackQueue.get(managedPlaybackQueueIndex);
                if (currentQueueItem.optString("audio", "").isEmpty()) {
                    final long queueSession = managedQueueSessionId;
                    managedQueueHandler.removeCallbacksAndMessages(null);
                    managedQueueHandler.postDelayed(() -> {
                        if (managedQueueActive && managedQueueSessionId == queueSession) advanceManagedQueue();
                    }, getImageSlideshowIntervalMs());
                }
            }
            return;
        }

        Thread imageThread = new Thread(() -> {
            Bitmap bitmap = null;
            HttpURLConnection connection = null;
            try {
                // Read dimensions first, then decode near the actual display resolution.
                // This avoids allocating hundreds of megabytes for 4K/8K phone photos.
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                connection = (HttpURLConnection) new URL(imageUrl).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
                configurePinnedCastMediaConnection(connection, imageUrl);
                connection.connect();
                int response = connection.getResponseCode();
                if (response < 200 || response >= 300) {
                    throw new java.io.IOException("Image server returned HTTP " + response);
                }
                try (java.io.InputStream input = connection.getInputStream()) {
                    BitmapFactory.decodeStream(input, null, bounds);
                } finally {
                    connection.disconnect();
                    connection = null;
                }

                int targetWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
                int targetHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);
                int sample = 1;
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    while ((bounds.outWidth / (sample * 2)) >= targetWidth
                            && (bounds.outHeight / (sample * 2)) >= targetHeight) {
                        sample *= 2;
                    }
                }

                BitmapFactory.Options decode = new BitmapFactory.Options();
                decode.inSampleSize = sample;
                decode.inPreferredConfig = Bitmap.Config.ARGB_8888;
                decode.inScaled = false;
                connection = (HttpURLConnection) new URL(imageUrl).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8");
                // The second request downloads the actual bitmap, so it must use
                // the same pinned Cast certificate validation as the bounds request.
                configurePinnedCastMediaConnection(connection, imageUrl);
                connection.connect();
                int imageResponse = connection.getResponseCode();
                if (imageResponse < 200 || imageResponse >= 300) {
                    throw new java.io.IOException("Image download returned HTTP " + imageResponse);
                }
                try (java.io.InputStream input = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(input, null, decode);
                }
            } catch (Exception e) {
                Log.e(TAG, "Image loading error for " + redactSensitiveUrl(imageUrl), e);
            } finally {
                if (connection != null) connection.disconnect();
            }

            final Bitmap result = bitmap;
            runOnUiThread(() -> {
                if (imageRequestGeneration != imageLoadGeneration || isFinishing() || isDestroyed()) {
                    if (result != null && !result.isRecycled()) result.recycle();
                    return;
                }
                imageLoading.setVisibility(View.GONE);
                if (result != null && !isFinishing()) {
                    imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    imageView.setImageBitmap(result);
                    imageView.setVisibility(View.VISIBLE);
                    showImageControls();
                    if (playerSettingsButton != null) playerSettingsButton.bringToFront();
                    if (playerDownloadButton != null) playerDownloadButton.bringToFront();
                    if (playerSubtitleButton != null) playerSubtitleButton.bringToFront();
                    showImageControls();
                    persistExtractionState();
                    if (managedQueueActive && managedPlaybackQueueIndex >= 0
                            && managedPlaybackQueueIndex < managedPlaybackQueue.size()) {
                        JSONObject currentQueueItem = managedPlaybackQueue.get(managedPlaybackQueueIndex);
                        if (currentQueueItem.optString("audio", "").isEmpty()) {
                            final long queueSession = managedQueueSessionId;
                            managedQueueHandler.removeCallbacksAndMessages(null);
                            managedQueueHandler.postDelayed(() -> {
                                if (managedQueueActive && managedQueueSessionId == queueSession) {
                                    advanceManagedQueue();
                                }
                            }, getImageSlideshowIntervalMs());
                        }
                    }
                } else {
                    persistExtractionState();
                    boolean skipFailedQueueImage = managedQueueActive && managedPlaybackQueueIndex >= 0;
                    final long failedQueueSession = managedQueueSessionId;
                    showWelcome();
                    if (skipFailedQueueImage) {
                        managedQueueHandler.postDelayed(() -> {
                            if (managedQueueActive && managedQueueSessionId == failedQueueSession) {
                                advanceManagedQueue();
                            }
                        }, 1000L);
                    }
                    Toast.makeText(MainActivity.this,
                            "تعذّر تحميل الصورة من أبو عزت كاست. تأكد أن تطبيق كاست وخادم بث الوسائط يعملان على نفس شبكة Wi-Fi.",
                            Toast.LENGTH_LONG).show();
                }
            });
        }, "ReceiverImageLoader");
        imageThread.setDaemon(true);
        imageThread.start();
    }

    private void hideImage() {
        imageLoadGeneration++;
        imageSlideshowRunning = false;
        imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
        receivedImageQueue.clear();
        receivedImageIndex = -1;
        if (imagePlaybackControls != null) imagePlaybackControls.setVisibility(View.GONE);
        imageControlsHandler.removeCallbacks(hideImageControlsRunnable);
        resetImageTransform();
        imageView.setVisibility(View.GONE);
        imageLoading.setVisibility(View.GONE);
        imageView.setImageDrawable(null);
        persistExtractionState();
    }

    private void showWelcome() {
        // Closing the browser is a safe point to drop Chromium's HTTP/resource cache.
        // Cookies and website local storage are intentionally retained.
        boolean leavingBrowser = tvBrowserMode
                || (browserOverlay != null && browserOverlay.getVisibility() == View.VISIBLE);
        if (leavingBrowser) {
            try {
                if (fallbackWebView != null) fallbackWebView.clearCache(true);
            } catch (Exception error) {
                Log.w(TAG, "Could not clear WebView resource cache", error);
            }
            // WebView's resource cache is cleared above. Do not touch unrelated
            // temporary files here because another transfer may still be running.
        }
        // Leaving playback for Home is an explicit stop: invalidate the managed
        // queue session and discard any delayed server media so a later item
        // cannot reopen itself after the user has returned to the home screen.
        cancelManagedPlaybackQueue();
        clearPendingServerMedia();
        if (pendingPlayback != null) mediaHandler.removeCallbacks(pendingPlayback);
        pendingPlayback = null;
        pendingVisualUrl = null;
        pendingAudioUrl = null;
        pendingPlaybackHeaders = java.util.Collections.emptyMap();
        pendingPlaybackSourceUrl = null;
        tvBrowserMode = false;
        if (browserOverlay != null) browserOverlay.setVisibility(View.GONE);
        // Returning home must stop playback, not merely hide the player UI.
        stopCurrentPlayer();
        hideImage();
        if (webFullscreenView != null) closeWebFullscreen();
        if (fallbackWebView != null) {
            fallbackWebView.stopLoading();
            fallbackWebView.setVisibility(View.GONE);
        }
        playerView.setVisibility(View.GONE);
        // The buffering overlay is a root sibling of PlayerView; hide it on Home explicitly.
        if (playerBufferingOverlay != null) {
            playerBufferingOverlay.setVisibility(View.GONE);
        }
        if (playerSubtitleButton != null) playerSubtitleButton.setVisibility(View.GONE);
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        imageControlsHandler.removeCallbacks(hideImageControlsRunnable);
        welcomeScreen.setVisibility(View.GONE);
        restoreHomeArtworkVisibility();
        if (connectionCard != null) connectionCard.setVisibility(View.VISIBLE);
        if (welcomePortraitFrame != null) {
            String savedPortrait = getSharedPreferences("receiver_settings", MODE_PRIVATE).getString("welcome_portrait_uri", "");
            welcomePortraitFrame.setVisibility(savedPortrait == null || savedPortrait.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (connectionCard != null) connectionCard.setVisibility(View.VISIBLE);
        if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.VISIBLE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.VISIBLE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.VISIBLE);
        if (playerSettingsButton != null) playerSettingsButton.setVisibility(View.GONE);
        if (playerDownloadButton != null) playerDownloadButton.setVisibility(View.GONE);
        if (playerSubtitleButton != null) playerSubtitleButton.setVisibility(View.GONE);
        imageControlsHandler.removeCallbacks(hideImageControlsRunnable);
        imageControlsVisible = false;

        updateConnectionInfo();
        if (settingsHomeButton != null) {
            settingsHomeButton.post(() -> {
                if (!isFinishing() && settingsHomeButton.getVisibility() == View.VISIBLE) {
                    settingsHomeButton.requestFocus();
                }
            });
        }
    }

    @Override
    public void onBackPressed() {
        if (closeWebFullscreen()) return;
        if (activePopupWebView != null) {
            try { browserOverlay.removeView(activePopupWebView); activePopupWebView.destroy(); } catch (Exception ignored) { }
            activePopupWebView = null;
            if (fallbackWebView != null) fallbackWebView.requestFocus();
            return;
        }
        if (popupRequestDialog != null && popupRequestDialog.isShowing()) {
            popupRequestDialog.dismiss();
            return;
        }

        boolean homeVisible = welcomeBackground != null
                && welcomeBackground.getVisibility() == View.VISIBLE
                && connectionCard != null && connectionCard.getVisibility() == View.VISIBLE
                && settingsHomeButton != null && settingsHomeButton.getVisibility() == View.VISIBLE
                && (browserOverlay == null || browserOverlay.getVisibility() != View.VISIBLE)
                && (playerView == null || playerView.getVisibility() != View.VISIBLE);
        if (homeVisible) {
            if (backPressedOnceAtHome) {
                backPressHandler.removeCallbacks(resetHomeBackPress);
                backPressedOnceAtHome = false;
                // Finish only the UI Activity. ReceiverServerService is independent
                // and must remain alive to accept Cast requests in the background.
                finish();
                return;
            }
            backPressedOnceAtHome = true;
            backPressHandler.removeCallbacks(resetHomeBackPress);
            backPressHandler.postDelayed(resetHomeBackPress, 1800L);
            Toast.makeText(this, "اضغط رجوع مرة ثانية للخروج", Toast.LENGTH_SHORT).show();
            return;
        }
        backPressHandler.removeCallbacks(resetHomeBackPress);
        backPressedOnceAtHome = false;

        boolean browserVisible = tvBrowserMode && browserOverlay != null
                && browserOverlay.getVisibility() == View.VISIBLE
                && fallbackWebView != null && fallbackWebView.getVisibility() == View.VISIBLE;
        if (browserVisible && backPressedOnceInBrowser) {
            backPressHandler.removeCallbacks(resetBrowserBackPress);
            backPressedOnceInBrowser = false;
            showWelcome();
            return;
        }
        if (browserVisible && fallbackWebView.canGoBack()) {
            backPressedOnceInBrowser = true;
            backPressHandler.removeCallbacks(resetBrowserBackPress);
            backPressHandler.postDelayed(resetBrowserBackPress, 1800L);
            fallbackWebView.goBack();
            Toast.makeText(this, "اضغط رجوع مرة ثانية بسرعة للعودة للرئيسية", Toast.LENGTH_SHORT).show();
            return;
        }

        // One Back from playback/image/browser-without-history returns to the app home
        // and stops media or web loading so audio/video cannot continue behind the home UI.
        backPressHandler.removeCallbacks(resetBrowserBackPress);
        backPressedOnceInBrowser = false;
        boolean restoreHistory = reopenHistoryAfterPlayback;
        showWelcome();
        if (restoreHistory) {
            reopenHistoryAfterPlayback = false;
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) showPlaybackHistory();
            }, 120L);
        }
    }

    private TextView createWelcomeTextLayer(String value, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setPadding(dp(6), dp(2), dp(6), dp(2));
        view.setShadowLayer(dp(2), 0f, dp(1), Color.argb(150, 0, 0, 0));
        view.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        view.setVisibility(editableWelcomeArtwork ? View.VISIBLE : View.GONE);
        return view;
    }

    private void setEditableWelcomeLayersVisible(boolean visible) {
        setWelcomeTextLayerVisibility(welcomeBrandOverlay, visible);
        setWelcomeTextLayerVisibility(welcomeBrandTvIconOverlay, visible);
        setWelcomeTextLayerVisibility(welcomeBrandSubtitleOverlay, visible);
        setWelcomeTextLayerVisibility(welcomeStatusHeadingOverlay, visible);
        setWelcomeTextLayerVisibility(welcomeStatusHintOverlay, visible);
        setWelcomeTextLayerVisibility(welcomeRemembranceOverlay, visible);
        setWelcomeTextLayerVisibility(welcomeGreetingOverlay, visible);
        if (connectionCard != null && visible) connectionCard.setVisibility(View.GONE);
    }

    // Home and Media are mutually exclusive presentation layers. Keep the Home
    // views attached (and their decoded drawables in memory), but make the entire
    // Home layer GONE while media is active. Returning Home only changes visibility;
    // it does not rebuild the artwork or reload bundled resources.
    private void hideHomeArtworkForMedia() {
        setHomeArtworkVisibility(false);
    }

    private void restoreHomeArtworkVisibility() {
        setHomeArtworkVisibility(true);
    }

    private void setHomeArtworkVisibility(boolean visible) {
        if (!visible || isMediaSurfaceVisible()) {
            if (welcomeBackground != null) welcomeBackground.setVisibility(View.GONE);
            if (welcomePortraitFrame != null) welcomePortraitFrame.setVisibility(View.GONE);
            if (welcomeGreetingOverlay != null) welcomeGreetingOverlay.setVisibility(View.GONE);
            if (welcomeBrandOverlay != null) welcomeBrandOverlay.setVisibility(View.GONE);
            if (welcomeBrandTvIconOverlay != null) welcomeBrandTvIconOverlay.setVisibility(View.GONE);
            if (welcomeBrandSubtitleOverlay != null) welcomeBrandSubtitleOverlay.setVisibility(View.GONE);
            if (welcomeStatusHeadingOverlay != null) welcomeStatusHeadingOverlay.setVisibility(View.GONE);
            if (welcomeStatusHintOverlay != null) welcomeStatusHintOverlay.setVisibility(View.GONE);
            if (welcomeRemembranceOverlay != null) welcomeRemembranceOverlay.setVisibility(View.GONE);
            if (overlayHudHomeRenderer != null) overlayHudHomeRenderer.setVisibility(View.GONE);
            if (welcomeScreen != null) welcomeScreen.setVisibility(View.GONE);
            if (connectionCard != null) connectionCard.setVisibility(View.GONE);
            if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.GONE);
            if (browserHomeButton != null) browserHomeButton.setVisibility(View.GONE);
            if (shareHomeButton != null) shareHomeButton.setVisibility(View.GONE);
            if (browserShortcut != null) browserShortcut.setVisibility(View.GONE);
            if (persistentBrandBadge != null) persistentBrandBadge.setVisibility(View.GONE);
            for (View element : customWelcomeElements) {
                if (element != null) element.setVisibility(View.GONE);
            }
            return;
        }

        if (welcomeBackground != null) welcomeBackground.setVisibility(View.VISIBLE);
        android.content.SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        String portrait = prefs.getString("welcome_portrait_uri", "");
        if (welcomePortraitFrame != null) welcomePortraitFrame.setVisibility(
                portrait == null || portrait.isEmpty() ? View.GONE : View.VISIBLE);
        setEditableWelcomeLayersVisible(editableWelcomeArtwork);
        boolean hudEnabled = getSharedPreferences(OverlayHudRenderer.PREFS_NAME, MODE_PRIVATE)
                .getBoolean("show_on_home", false);
        if (overlayHudHomeRenderer != null) {
            overlayHudHomeRenderer.setVisibility(hudEnabled ? View.VISIBLE : View.GONE);
        }
        if (hudEnabled) setEditableWelcomeLayersVisible(false);
        if (connectionCard != null) connectionCard.setVisibility(View.VISIBLE);
        if (settingsHomeButton != null) settingsHomeButton.setVisibility(View.VISIBLE);
        if (browserHomeButton != null) browserHomeButton.setVisibility(View.VISIBLE);
        if (shareHomeButton != null) shareHomeButton.setVisibility(View.VISIBLE);
        if (persistentBrandBadge != null) keepPersistentBrandBadgeOnTop();
        for (View element : customWelcomeElements) {
            if (element != null) element.setVisibility(View.VISIBLE);
        }
    }

    private void applyOverlayHudHomeState() {
        if (root == null) return;
        android.content.SharedPreferences hudPrefs =
                getSharedPreferences(OverlayHudRenderer.PREFS_NAME, MODE_PRIVATE);
        boolean enabled = hudPrefs.getBoolean("show_on_home", false);
        if (!enabled) {
            if (overlayHudHomeRenderer != null) {
                root.removeView(overlayHudHomeRenderer);
                overlayHudHomeRenderer = null;
            }
            if (!isMediaSurfaceVisible()) {
                setEditableWelcomeLayersVisible(editableWelcomeArtwork);
            }
            return;
        }

        if (overlayHudHomeRenderer == null) {
            overlayHudHomeRenderer = new OverlayHudRenderer(this);
            overlayHudHomeRenderer.setEditMode(false);
            int insertAt = connectionCard != null && connectionCard.getParent() == root
                    ? root.indexOfChild(connectionCard) : root.getChildCount();
            root.addView(overlayHudHomeRenderer, Math.max(0, insertAt),
                    new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT));
        }

        boolean mediaVisible = isMediaSurfaceVisible();
        overlayHudHomeRenderer.setVisibility(mediaVisible ? View.GONE : View.VISIBLE);
        if (!mediaVisible) {
            // The HUD replaces the editable text layer only; the original background,
            // user-selected portraits, floral photo frames, and connection card remain.
            setEditableWelcomeLayersVisible(false);
        }
    }

    private void setWelcomeTextLayerVisibility(TextView layer, boolean artworkVisible) {
        if (layer == null) return;
        boolean hasDrawableArtwork = layer == welcomeBrandTvIconOverlay
                && layer.getBackground() != null;
        boolean hasText = layer.getText() != null && layer.getText().length() > 0;
        layer.setVisibility(artworkVisible && (hasText || hasDrawableArtwork)
                ? View.VISIBLE : View.GONE);
    }

    private android.graphics.RectF getWelcomeImageContentRect() {
        if (welcomeBackground == null || welcomeBackground.getDrawable() == null) return new android.graphics.RectF();
        android.graphics.drawable.Drawable drawable = welcomeBackground.getDrawable();
        int iw = drawable.getIntrinsicWidth(), ih = drawable.getIntrinsicHeight();
        int vw = welcomeBackground.getWidth(), vh = welcomeBackground.getHeight();
        if (iw <= 0 || ih <= 0 || vw <= 0 || vh <= 0) return new android.graphics.RectF();
        float scale = Math.min(vw / (float) iw, vh / (float) ih);
        float dw = iw * scale, dh = ih * scale;
        return new android.graphics.RectF((vw - dw) / 2f, (vh - dh) / 2f,
                (vw + dw) / 2f, (vh + dh) / 2f);
    }

    private void updateWelcomePortraitBounds() {
        if (root == null || welcomeBackground == null || welcomePortraitFrame == null) return;
        android.graphics.RectF image = getWelcomeImageContentRect();
        if (image.width() <= 0 || image.height() <= 0) return;
        int left = welcomeBackground.getLeft() + Math.round(image.left);
        int top = welcomeBackground.getTop() + Math.round(image.top);
        int diameter = Math.round(image.width() * 0.370f);
        FrameLayout.LayoutParams portraitParams = new FrameLayout.LayoutParams(diameter, diameter);
        portraitParams.gravity = Gravity.TOP | Gravity.LEFT;
        // Use absolute coordinates instead of margins so RTL margin resolution cannot shift the photo.
        welcomePortraitFrame.setLayoutParams(portraitParams);
        // Match the editor preview to the approved 1344x756 artwork's clear inner aperture.
        welcomePortraitFrame.setX(left + image.width() * 0.315f);
        welcomePortraitFrame.setY(top + image.height() * 0.045f);

        int greetingWidth = Math.round(image.width() * 0.50f);
        int greetingHeight = Math.round(image.height() * 0.105f);
        FrameLayout.LayoutParams greetingParams = new FrameLayout.LayoutParams(greetingWidth, greetingHeight);
        greetingParams.gravity = Gravity.TOP | Gravity.LEFT;
        welcomeGreetingOverlay.setLayoutParams(greetingParams);
        welcomeGreetingOverlay.setX(left + image.width() * 0.25f);
        welcomeGreetingOverlay.setY(top + image.height() * 0.655f);
        // Positions follow the original artwork: TV brand, Wi-Fi status, greeting band, dhikr band.
        placeWelcomeText(welcomeBrandOverlay, left, top, image.width(), image.height(), .145f, .125f, .285f, .085f, .050f);
        // A drawn TV pictogram, aligned immediately beside the brand title.
        placeWelcomeText(welcomeBrandTvIconOverlay, left, top, image.width(), image.height(), .092f, .132f, .047f, .064f, .028f);
        placeWelcomeText(welcomeBrandSubtitleOverlay, left, top, image.width(), image.height(), .145f, .207f, .285f, .050f, .026f);
        placeWelcomeText(welcomeStatusHeadingOverlay, left, top, image.width(), image.height(), .625f, .112f, .355f, .075f, .043f);
        placeWelcomeText(welcomeStatusHintOverlay, left, top, image.width(), image.height(), .610f, .188f, .385f, .070f, .034f);
        placeAdaptiveWelcomeText(welcomeGreetingOverlay, left, top, image.width(), image.height(), .735f, .112f, .64f, .054f);
        placeAdaptiveWelcomeText(welcomeRemembranceOverlay, left, top, image.width(), image.height(), .855f, .085f, .88f, .038f);
        // Keep artwork ordering inside the Home layer only; never promote Home
        // siblings above the video PlayerView.
    }

    /** Small gold Wi-Fi glyph beside the editable ready/status heading. */
    private static final class WelcomeWifiDrawable extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        WelcomeWifiDrawable(float density) { this.density = density; }
        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.top + b.height() * .43f;
            float radius = Math.min(b.width(), b.height()) * .43f;
            paint.setColor(0xFFF7C452);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.6f, density * 1.8f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (float factor : new float[]{1f, .68f, .36f}) {
                RectF arc = new RectF(cx - radius * factor, cy - radius * factor,
                        cx + radius * factor, cy + radius * factor);
                canvas.drawArc(arc, 225f, 90f, false, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, b.bottom - radius * .28f, Math.max(1.7f, density * 1.8f), paint);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Gold television pictogram drawn as vector artwork, not a text label. */
    private static final class WelcomeTelevisionDrawable extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        WelcomeTelevisionDrawable(float density) { this.density = density; }
        private float d(float v) { return v * density; }
        @Override public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float w = b.width(), h = b.height(), cx = b.exactCenterX();
            float top = b.top + h * .28f, bottom = b.bottom - h * .20f;
            float left = b.left + w * .08f, right = b.right - w * .08f;
            paint.setColor(0xFFF7C452);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(d(1.4f), Math.min(w,h) * .055f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            canvas.drawRoundRect(new RectF(left, top, right, bottom), d(3), d(3), paint);
            Path antenna = new Path();
            antenna.moveTo(cx, top); antenna.lineTo(cx - w * .15f, b.top + h * .08f);
            antenna.moveTo(cx, top); antenna.lineTo(cx + w * .15f, b.top + h * .08f);
            canvas.drawPath(antenna, paint);
            canvas.drawLine(cx - w * .12f, bottom + h * .07f, cx + w * .12f, bottom + h * .07f, paint);
            canvas.drawLine(cx, bottom + h * .02f, cx, bottom + h * .12f, paint);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Fine gold floral corner-work for editable photo and text frames. */
    /** Gold Islamic arabesque foliage and blossoms for portrait and text frames. */
    /** Gold leafy Islamic ornamental garland. No pink flowers or inner rings. */
    private static final class WelcomeFloralFrameDrawable extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density; private final int style;
        WelcomeFloralFrameDrawable(float density,int style){this.density=density;this.style=style;}
        private float d(float n){return n*density;}
        private void leaf(Canvas c,float x,float y,float angle,float scale){
            c.save();c.translate(x,y);c.rotate(angle);p.setStyle(Paint.Style.FILL);p.setColor(0xffc58b32);
            c.drawOval(-d(2.2f)*scale,-d(7.5f)*scale,d(2.2f)*scale,d(1.5f)*scale,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(.65f)*scale);p.setColor(0xffffe7a0);
            c.drawLine(0,-d(6.5f)*scale,0,d(.5f)*scale,p);c.restore();
        }
        private void blossom(Canvas c,float x,float y,float scale){
            c.save();c.translate(x,y);
            for(int i=0;i<8;i++){c.save();c.rotate(i*45);p.setStyle(Paint.Style.FILL);
                p.setColor((i%2==0)?0xffd7a348:0xfff0ca70);
                c.drawOval(new RectF(-d(2.2f)*scale,-d(8.5f)*scale,d(2.2f)*scale,-d(2.5f)*scale),p);c.restore();}
            p.setColor(0xffffe7a0);c.drawCircle(0,0,d(2.5f)*scale,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(.6f));p.setColor(0xff9c6b24);c.drawCircle(0,0,d(2.5f)*scale,p);c.restore();
        }
        private void corner(Canvas c,float x,float y,float sx,float sy){
            c.save();c.translate(x,y);c.scale(sx,sy);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d(1.5f));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xffffd978);
            Path q=new Path();q.moveTo(0,d(22));q.cubicTo(d(1),d(8),d(9),d(1),d(23),0);
            q.cubicTo(d(14),d(1),d(13),d(12),d(6),d(13));q.cubicTo(d(1),d(13),d(1),d(6),d(7),d(6));c.drawPath(q,p);
            leaf(c,d(12),d(5),38,1);leaf(c,d(7),d(14),-42,.85f);blossom(c,d(23),0,.75f);c.restore();
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();if(b.width()<=0||b.height()<=0)return;
            if(style==0||style==3){
                float x=b.exactCenterX(),y=b.exactCenterY(),r=Math.min(b.width(),b.height())*.5f-d(7);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(2.8f));p.setColor(0xffc58b32);c.drawCircle(x,y,r,p);
                p.setStrokeWidth(d(1));p.setColor(0xffffe7a0);c.drawCircle(x,y,r-d(4),p);
                for(int i=0;i<64;i++){double a=Math.PI*2*i/64;float px=x+(float)Math.cos(a)*(r-d(10));
                    float py=y+(float)Math.sin(a)*(r-d(10));float angle=(float)Math.toDegrees(a)+90;
                    leaf(c,px,py,angle-42,1);leaf(c,px,py,angle+42,.82f);}
                for(int i=0;i<8;i++){double a=Math.PI*2*i/8;float px=x+(float)Math.cos(a)*(r-d(3));
                    float py=y+(float)Math.sin(a)*(r-d(3));blossom(c,px,py,.85f);}
                return;
            }
            RectF r=new RectF(b.left+d(8),b.top+d(8),b.right-d(8),b.bottom-d(8));
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(2.6f));p.setColor(0xffc58b32);c.drawRoundRect(r,d(5),d(5),p);
            p.setStrokeWidth(d(1));p.setColor(0xffffe7a0);c.drawRoundRect(new RectF(r.left+d(3),r.top+d(3),r.right-d(3),r.bottom-d(3)),d(4),d(4),p);
            int count=Math.max(4,Math.min(24,(int)(r.width()/d(24))));
            for(int i=1;i<count;i++){float x=r.left+r.width()*i/count;
                leaf(c,x,r.top+d(4),90,1);leaf(c,x,r.top+d(4),-90,.8f);
                leaf(c,x,r.bottom-d(4),90,1);leaf(c,x,r.bottom-d(4),-90,.8f);}
            corner(c,r.left+d(3),r.top+d(3),1,1);corner(c,r.right-d(3),r.top+d(3),-1,1);
            corner(c,r.left+d(3),r.bottom-d(3),1,-1);corner(c,r.right-d(3),r.bottom-d(3),-1,-1);
        }
        @Override public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}
        @Override public void setColorFilter(android.graphics.ColorFilter f){p.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
    }
    private static final class WelcomeOrnamentPanelDrawable extends android.graphics.drawable.Drawable {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final float density;WelcomeOrnamentPanelDrawable(float density){this.density=density;}private float d(float n){return n*density;}
 private void leaf(Canvas c,float x,float y,float a){c.save();c.translate(x,y);c.rotate(a);p.setStyle(Paint.Style.FILL);p.setColor(0xFFD5A044);c.drawOval(new RectF(-d(1.8f),-d(5),d(1.8f),d(1)),p);c.restore();}
 private void blossom(Canvas c,float x,float y){c.save();c.translate(x,y);p.setStyle(Paint.Style.FILL);p.setColor(0xFFD7A348);for(int i=0;i<8;i++){c.save();c.rotate(i*45);c.drawOval(new RectF(-d(1.7f),-d(7),d(1.7f),-d(2)),p);c.restore();}p.setColor(0xFFF4C75F);c.drawCircle(0,0,d(2),p);c.restore();}
 private void curl(Canvas c,float x,float y,float sx,float sy){c.save();c.translate(x,y);c.scale(sx,sy);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(1.6f));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xFFFFD978);Path q=new Path();q.moveTo(0,d(19));q.cubicTo(d(1),d(7),d(9),d(1),d(20),0);q.cubicTo(d(13),d(1),d(11),d(11),d(5),d(12));q.cubicTo(d(1),d(12),d(1),d(6),d(6),d(6));c.drawPath(q,p);leaf(c,d(12),d(5),38);leaf(c,d(7),d(13),-42);blossom(c,d(20),0);c.restore();}
 @Override public void draw(Canvas c){Rect b=getBounds();if(b.width()<=0||b.height()<=0)return;RectF fill=new RectF(b.left+d(3),b.top+d(3),b.right-d(3),b.bottom-d(3));p.setShader(new android.graphics.LinearGradient(fill.left,fill.top,fill.right,fill.bottom,new int[]{0xEF07172D,0xF51B304B,0xEF07172D},null,android.graphics.Shader.TileMode.CLAMP));p.setStyle(Paint.Style.FILL);c.drawRect(fill,p);p.setShader(null);
 RectF r=new RectF(b.left+d(7),b.top+d(7),b.right-d(7),b.bottom-d(7));p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.MITER);p.setStrokeWidth(d(3));p.setColor(0xFFD49A3A);c.drawRect(r,p);p.setStrokeWidth(d(1));p.setColor(0xFFFFE7A0);c.drawRect(new RectF(r.left+d(2),r.top+d(2),r.right-d(2),r.bottom-d(2)),p);
 int n=Math.max(5,Math.min(18,(int)(r.width()/d(26))));for(int i=1;i<n;i++){float x=r.left+r.width()*i/n;leaf(c,x,r.top+d(2),90);leaf(c,x,r.top+d(2),-90);leaf(c,x,r.bottom-d(2),90);leaf(c,x,r.bottom-d(2),-90);}
 curl(c,r.left+d(2),r.top+d(2),1,1);curl(c,r.right-d(2),r.top+d(2),-1,1);curl(c,r.left+d(2),r.bottom-d(2),1,-1);curl(c,r.right-d(2),r.bottom-d(2),-1,-1);
 float x=r.centerX(),y=r.bottom-d(1);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(1.3f));p.setColor(0xFFFFD978);Path q=new Path();q.moveTo(x-d(36),y);q.cubicTo(x-d(22),y-d(7),x-d(12),y+d(5),x,y+d(5));q.cubicTo(x+d(12),y+d(5),x+d(22),y-d(7),x+d(36),y);c.drawPath(q,p);blossom(c,x,y+d(2));}
 @Override public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}@Override public void setColorFilter(android.graphics.ColorFilter f){p.setColorFilter(f);invalidateSelf();}@Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
}
    private android.graphics.drawable.Drawable createWelcomeLuxuryPanel() {
        return new WelcomeOrnamentPanelDrawable(getResources().getDisplayMetrics().density);
    }

    private void placeAdaptiveWelcomeText(TextView view, int left, int top, float width, float height,
                                          float y, float h, float maxFraction, float fontScale) {
        if (view == null) return;
        view.setSingleLine(true);
        view.setMaxLines(1);
        view.setEllipsize(null);
        // Keep the decorative panel deliberately wider than its lettering.
        int targetWidth = Math.max(dp(180), Math.round(width * maxFraction));
        float measured = view.getPaint().measureText(view.getText() == null ? "" : view.getText().toString());
        float available = Math.max(dp(36), targetWidth - dp(58));
        float requested = Math.max(dp(12), width * fontScale);
        float fitted = measured > 0 ? requested * Math.min(1f, available / measured) : requested;
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(dp(12), fitted));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(targetWidth,
                Math.max(dp(42), Math.round(height * h)));
        params.gravity = Gravity.TOP | Gravity.LEFT;
        view.setLayoutParams(params);
        view.setX(left + (width - targetWidth) / 2f);
        view.setY(top + height * y);
    }

    private void placeWelcomeText(TextView view, int left, int top, float width, float height,
                                  float x, float y, float w, float h, float fontScale) {
        if (view == null) return;
        int vw = Math.round(width * w), vh = Math.round(height * h);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(vw, vh);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        view.setLayoutParams(params);
        view.setX(left + width * x);
        view.setY(top + height * y);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(dp(10), width * fontScale));
        view.setMaxLines(view == welcomeBrandOverlay ? 2 : 1);
        view.setSingleLine(view != welcomeBrandOverlay);
        view.setIncludeFontPadding(false);
        // Keep every editable label inside its own artwork slot. Account for compound
        // icons (Wi-Fi) and padding before reducing the type size to the real inner width.
        view.post(() -> {
            if (view.getWidth() <= 0) return;
            float available = Math.max(dp(18), view.getWidth() - view.getCompoundPaddingLeft()
                    - view.getCompoundPaddingRight() - dp(6));
            CharSequence label = view.getText();
            if (label == null || label.length() == 0) return;
            float measured = view.getPaint().measureText(label.toString());
            if (measured > available && measured > 0f) {
                float current = view.getTextSize();
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                        Math.max(dp(8), current * available / measured * .96f));
            }
        });
        if (view == welcomeStatusHintOverlay) view.setTextDirection(View.TEXT_DIRECTION_RTL);
        // Fit single-line labels into their own visual area instead of clipping the final words.
        if (view != welcomeBrandOverlay && view.getText() != null) {
            float measured = view.getPaint().measureText(view.getText().toString());
            float available = Math.max(dp(12), vw - dp(18));
            if (measured > available && measured > 0f) {
                float fitted = view.getTextSize() * available / measured;
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(dp(8), fitted));
            }
        }
        view.setEllipsize(null);
    }

    private void applySavedWelcomeElements() {
        if (root == null || welcomeBackground == null) return;
        for (View old : customWelcomeElements) root.removeView(old);
        customWelcomeElements.clear();
        android.graphics.RectF image = getWelcomeImageContentRect();
        if (image.width() <= 0 || image.height() <= 0) return;
        int baseLeft = welcomeBackground.getLeft() + Math.round(image.left);
        int baseTop = welcomeBackground.getTop() + Math.round(image.top);
        try {
            JSONArray array = new JSONArray(getSharedPreferences("welcome_designer", MODE_PRIVATE)
                    .getString("elements", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                boolean frame = "frame".equals(item.optString("type"));
                int w = Math.max(dp(48), Math.round(image.width() * (float) item.optDouble("w", .3)));
                int h = Math.max(dp(40), Math.round(image.height() * (float) item.optDouble("h", .2)));
                int style = item.optInt("style", 0);
                // Keep circular frame geometry square in the receiver too, not only in the editor.
                if (frame && (style == 0 || style == 3)) {
                    int diameter = Math.min(w, h);
                    w = diameter;
                    h = diameter;
                }
                float radius = (style == 0 || style == 3) ? Math.min(w, h) / 2f
                        : style == 2 ? dp(18) : style == 1 ? dp(3) : 0f;
                FrameLayout element = new FrameLayout(this);
                GradientDrawable outline = new GradientDrawable();
                outline.setColor(Color.TRANSPARENT);
                if (style == 0 || style == 3) outline.setShape(GradientDrawable.OVAL);
                else outline.setCornerRadius(radius);
                outline.setStroke(frame ? dp(style == 4 ? 2 : 5) : dp(1),
                        style == 3 ? Color.LTGRAY : Color.rgb(238, 177, 55));
                element.setBackground(outline);
                // Keep the decorative frame outside the clipping boundary; photoClip
                // below is responsible for clipping only the actual photograph.
                element.setClipToOutline(false);
                // Ornamental floral corners are drawn above both photo and text frames.
                element.setForeground(new WelcomeFloralFrameDrawable(
                        getResources().getDisplayMetrics().density, style));
                if (frame) {
                    FrameLayout photoClip = new FrameLayout(this);
                    GradientDrawable clip = new GradientDrawable();
                    clip.setColor(Color.TRANSPARENT);
                    if (style == 0 || style == 3) clip.setShape(GradientDrawable.OVAL);
                    else clip.setCornerRadius(Math.max(0f, radius - dp(style == 4 ? 0 : 7)));
                    photoClip.setBackground(clip);
                    photoClip.setClipToOutline(true);
                    int inset = style == 4 ? 0 : dp(7);
                    FrameLayout.LayoutParams clipParams = new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
                    clipParams.setMargins(inset, inset, inset, inset);
                    element.addView(photoClip, clipParams);
                    ImageView photo = new ImageView(this);
                    photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    String uri = item.optString("uri", "");
                    if (!uri.isEmpty()) {
                        try { photo.setImageURI(Uri.parse(uri)); } catch (Exception ignored) { }
                    }
                    photoClip.addView(photo, new FrameLayout.LayoutParams(-1, -1));
                } else {
                    TextView text = new TextView(this);
                    text.setText(item.optString("text", ""));
                    text.setTextColor(item.optInt("textColor", Color.WHITE));
                    text.setTextSize((float) item.optDouble("textSize", 21));
                    text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                    text.setGravity(Gravity.CENTER);
                    element.addView(text, new FrameLayout.LayoutParams(-1, -1));
                }
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(w, h);
                params.gravity = Gravity.TOP | Gravity.LEFT;
                // Restore normalized X/Y as physical root coordinates, independent of RTL margins.
                root.addView(element, params);
                element.setX(baseLeft + image.width() * (float) item.optDouble("x", .2));
                element.setY(baseTop + image.height() * (float) item.optDouble("y", .2));
                customWelcomeElements.add(element);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not restore custom welcome elements", e);
        }
        // applySavedWelcomeElements may run from a posted layout callback after onResume;
        // re-check the active surface so freshly recreated Home layers cannot cover media.
        if (isMediaSurfaceVisible()) hideHomeArtworkForMedia();
    }

    private boolean isMediaSurfaceVisible() {
        return (playerView != null && playerView.getVisibility() == View.VISIBLE)
                || (imageView != null && imageView.getVisibility() == View.VISIBLE)
                || (fallbackWebView != null && fallbackWebView.getVisibility() == View.VISIBLE)
                || (browserOverlay != null && browserOverlay.getVisibility() == View.VISIBLE);
    }

    private void chooseCustomPortrait(boolean welcomePortrait) {
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, welcomePortrait ? REQUEST_WELCOME_PORTRAIT : REQUEST_BRAND_PORTRAIT);
        } catch (Exception e) {
            Toast.makeText(this, "تعذّر فتح معرض الصور", Toast.LENGTH_LONG).show();
        }
    }

    private void showPortraitEditor(Uri uri, boolean welcomePortrait) {
        final String prefix = welcomePortrait ? "welcome_portrait_" : "brand_portrait_";
        SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        // A newly selected photo must start centered; never inherit the previous photo's crop.
        String previousUri = prefs.getString(prefix + "uri", "");
        boolean samePhoto = uri.toString().equals(previousUri);
        final float[] rotation = {samePhoto ? prefs.getFloat(prefix + "rotation", 0f) : 0f};
        final float[] zoom = {samePhoto ? prefs.getFloat(prefix + "zoom", 1f) : 1f};
        final float[] panX = {samePhoto ? prefs.getFloat(prefix + "pan_x", 0f) : 0f};
        final float[] panY = {samePhoto ? prefs.getFloat(prefix + "pan_y", 0f) : 0f};
        int size = dp(220);
        FrameLayout previewFrame = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setColor(Color.rgb(8, 20, 37));
        circle.setStroke(dp(3), Color.rgb(242, 190, 76));
        previewFrame.setBackground(circle);
        previewFrame.setClipToOutline(true);
        ImageView preview = new ImageView(this);
        preview.setImageURI(uri);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        previewFrame.addView(preview, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        Runnable applyPreview = () -> {
            preview.setRotation(rotation[0]);
            preview.setScaleX(zoom[0]);
            preview.setScaleY(zoom[0]);
            preview.setTranslationX(panX[0]);
            preview.setTranslationY(panY[0]);
        };
        // Drag the image itself to center the face inside the circular crop.
        previewFrame.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.setTag(new float[]{event.getRawX(), event.getRawY(), panX[0], panY[0]});
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    Object dragState = view.getTag();
                    if (dragState instanceof float[]) {
                        float[] start = (float[]) dragState;
                        float limit = dp(110);
                        panX[0] = Math.max(-limit, Math.min(limit, start[2] + event.getRawX() - start[0]));
                        panY[0] = Math.max(-limit, Math.min(limit, start[3] + event.getRawY() - start[1]));
                        applyPreview.run();
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.performClick();
                    return true;
                default:
                    return true;
            }
        });
        applyPreview.run();

        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(16), dp(12), dp(16), dp(12));
        content.addView(previewFrame, new android.widget.LinearLayout.LayoutParams(size, size));
        TextView hint = new TextView(this);
        hint.setText("اسحب الصورة بإصبعك لتوسيط الوجه، واستخدم أزرار التدوير والتكبير، ثم اضغط حفظ.");
        hint.setTextColor(Color.rgb(215, 224, 235));
        hint.setTextSize(14);
        hint.setGravity(Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams hintParams = new android.widget.LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = dp(12);
        content.addView(hint, hintParams);

        android.widget.LinearLayout controls = new android.widget.LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        String[] labels = {"↶", "−", "+", "↷"};
        for (int i = 0; i < labels.length; i++) {
            final int action = i;
            Button control = new Button(this);
            control.setText(labels[i]);
            control.setTextSize(20);
            control.setOnClickListener(v -> {
                if (action == 0) rotation[0] -= 90f;
                else if (action == 1) zoom[0] = Math.max(0.7f, zoom[0] - 0.1f);
                else if (action == 2) zoom[0] = Math.min(2.5f, zoom[0] + 0.1f);
                else rotation[0] += 90f;
                applyPreview.run();
            });
            android.widget.LinearLayout.LayoutParams controlParams = new android.widget.LinearLayout.LayoutParams(
                    0, dp(52), 1f);
            controlParams.setMargins(dp(3), dp(8), dp(3), dp(4));
            controls.addView(control, controlParams);
        }
        content.addView(controls);
        AlertDialog dialog = newReceiverDialogBuilder()
                .setTitle(welcomePortrait ? "ضبط الصورة الكبيرة" : "ضبط الصورة الصغيرة")
                .setView(content)
                .setPositiveButton("حفظ", (d, which) -> {
                    prefs.edit().putString(prefix + "uri", uri.toString())
                            .putFloat(prefix + "rotation", rotation[0])
                            .putFloat(prefix + "zoom", zoom[0])
                            .putFloat(prefix + "pan_x", panX[0])
                            .putFloat(prefix + "pan_y", panY[0]).apply();
                    applySavedPortrait(welcomePortrait ? welcomePortraitImage : persistentBrandPortrait,
                            welcomePortrait);
                    if (welcomePortrait) {
                        welcomePortraitFrame.setVisibility(View.VISIBLE);
                        updateWelcomePortraitBounds();
                    }
                    Toast.makeText(this, "تم حفظ الصورة", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إلغاء", null)
                .create();
        dialog.show();
    }

    private void applySavedPortrait(ImageView target, boolean welcomePortrait) {
        if (target == null) return;
        String prefix = welcomePortrait ? "welcome_portrait_" : "brand_portrait_";
        SharedPreferences prefs = getSharedPreferences("receiver_settings", MODE_PRIVATE);
        String savedUri = prefs.getString(prefix + "uri", "");
        if (savedUri == null || savedUri.isEmpty()) {
            if (!welcomePortrait) {
                target.setImageResource(R.drawable.app_icon);
                boolean hidden = prefs.getBoolean("brand_portrait_hidden", false);
                if (persistentBrandBadge != null) persistentBrandBadge.setVisibility(hidden ? View.GONE : View.VISIBLE);
            }
            return;
        }
        try {
            String previouslyApplied = welcomePortrait ? appliedWelcomePortraitUri : appliedBrandPortraitUri;
            if (!savedUri.equals(previouslyApplied)) {
                target.setImageURI(Uri.parse(savedUri));
                if (welcomePortrait) appliedWelcomePortraitUri = savedUri;
                else appliedBrandPortraitUri = savedUri;
            }
            target.setRotation(prefs.getFloat(prefix + "rotation", 0f));
            float zoom = prefs.getFloat(prefix + "zoom", 1f);
            target.setScaleX(zoom);
            target.setScaleY(zoom);
            float previewPanX = prefs.getFloat(prefix + "pan_x", 0f);
            float previewPanY = prefs.getFloat(prefix + "pan_y", 0f);
            // Pan values are authored in the 220dp editor preview; scale them to the actual
            // portrait aperture so a small 44/64dp badge cannot be pushed off-center.
            target.post(() -> {
                float scale = target.getWidth() > 0 ? target.getWidth() / (float) dp(220) : 1f;
                target.setTranslationX(previewPanX * scale);
                target.setTranslationY(previewPanY * scale);
            });
        } catch (Exception e) {
            Log.w(TAG, "Could not restore saved portrait", e);
        }
    }

    @Override
    protected void onDestroy() {
        if (pendingBrowserFileChooser != null) {
            try { pendingBrowserFileChooser.onReceiveValue(null); } catch (Exception ignored) { }
            pendingBrowserFileChooser = null;
        }
        MediaFormatRepairPipeline activeRepair = mediaFormatRepairPipeline;
        mediaFormatRepairPipeline = null;
        if (activeRepair != null) activeRepair.stop();
        // Stop image-session callbacks before the Activity and its views are destroyed.
        // Otherwise an active slideshow can keep reposting itself against a dead Activity.
        imageLoadGeneration++;
        sharedBrowserCaptureHandler.removeCallbacks(flushSharedBrowserCapture);
        sharedBrowserCaptureMode = false;
        synchronized (sharedBrowserCaptureLock) {
            sharedBrowserCaptureCandidates.clear();
        }
        managedQueueHandler.removeCallbacksAndMessages(null);
        managedQueueActive = false;
        managedPlaybackQueue.clear();
        managedPlaybackQueueIndex = -1;
        managedQueueSessionId++;
        imageSlideshowRunning = false;
        imageSlideshowHandler.removeCallbacks(imageSlideshowRunnable);
        imageControlsHandler.removeCallbacks(hideImageControlsRunnable);
        backPressHandler.removeCallbacks(resetBrowserBackPress);
        backPressHandler.removeCallbacks(resetHomeBackPress);
        playbackProgressHandler.removeCallbacks(playbackProgressRunnable);
        if (sleepTimerRunnable != null) sleepTimerHandler.removeCallbacks(sleepTimerRunnable);
        if (pendingStartupPlayback != null) startupBufferHandler.removeCallbacks(pendingStartupPlayback);
        synchronized (playerLock) {
            savePlaybackPositionLocked();
        }
        if (pendingPlayback != null) {
            mediaHandler.removeCallbacks(pendingPlayback);
            pendingPlayback = null;
        }

        if (popupRequestDialog != null) {
            popupRequestDialog.setOnCancelListener(null);
            popupRequestDialog.dismiss();
            popupRequestDialog = null;
        }
        if (pendingPopupWebView != null) discardRequestedPopup(pendingPopupWebView);
        if (activePopupWebView != null) discardRequestedPopup(activePopupWebView);
        if (fallbackWebView != null) {
            fallbackWebView.stopLoading();
            fallbackWebView.destroy();
            fallbackWebView = null;
        }
        clearFutureManagedQueuePreloads(-1);
        for (Bitmap bitmap : managedQueuePreloadedImages.values()) {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
        managedQueuePreloadedImages.clear();
        managedQueueImagePreloadExecutor.shutdownNow();
        if (managedQueuePreloadManager != null) {
            managedQueuePreloadManager.release();
            managedQueuePreloadManager = null;
            managedQueuePreloadManagerBuilder = null;
        }
        synchronized (playerLock) {
            if (player != null) {
                player.release();
                player = null;
            }
        }
        stopTikTokFfmpegPipeline();

        // The Activity owns the player and releases it above. Clear the shared
        // playback status synchronously so Cast cannot mistake a destroyed
        // player/image session for active playback during the freshness window.
        getSharedPreferences("AboEzzatReceiverState", MODE_PRIVATE).edit()
                .putBoolean("media_active", false)
                .putString("media_type", "none")
                .putLong("media_state_updated_at", System.currentTimeMillis())
                .commit();

        super.onDestroy();
    }
}
