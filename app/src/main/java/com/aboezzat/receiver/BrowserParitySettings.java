package com.aboezzat.receiver;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

/**
 * Shared browser profile for the Receiver's phone and TV browser.
 * Keeps persistent cookies and site storage intact; cache cleanup is always explicit.
 */
final class BrowserParitySettings {
    private static final String PREFS = "AboEzzatBrowser";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private BrowserParitySettings() { }

    static void apply(Context context, WebView webView, boolean television) {
        if (context == null || webView == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        WebSettings settings = webView.getSettings();
        boolean javascript = prefs.getBoolean("javascript", true);
        boolean cookies = prefs.getBoolean("cookies", true);
        boolean desktop = television || prefs.getBoolean("desktop", false);

        // 1-4: rendering and script compatibility.
        settings.setJavaScriptEnabled(javascript);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);

        // 5-8: viewport and responsive layout.
        settings.setUseWideViewPort(desktop);
        settings.setLoadWithOverviewMode(false);
        settings.setLayoutAlgorithm(WebSettings.LayoutAlgorithm.NORMAL);
        settings.setTextZoom(television ? 85 : 100);

        // 9-12: user-controlled zoom without intrusive overlay controls.
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        webView.setInitialScale(0);

        // 13-16: media, navigation, and popup safety.
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(true);
        settings.setNeedInitialFocus(true);

        // 17-20: local-file and geolocation protections.
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            settings.setAllowFileAccessFromFileURLs(false);
            settings.setAllowUniversalAccessFromFileURLs(false);
        }

        // 21-23: secure transport defaults and safe browsing.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }
        settings.setBlockNetworkImage(false);

        // 24-27: typography and predictable page defaults.
        settings.setDefaultTextEncodingName("UTF-8");
        settings.setDefaultFontSize(16);
        settings.setDefaultFixedFontSize(13);
        settings.setMinimumFontSize(8);

        // 28-30: normal HTTP caching and persistent login state.
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setUserAgentString(desktop ? DESKTOP_UA : WebSettings.getDefaultUserAgent(context));
        CookieManager manager = CookieManager.getInstance();
        manager.setAcceptCookie(cookies);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            manager.setAcceptThirdPartyCookies(webView, cookies);
        }
    }

    /** Clears only the in-memory WebView cache; cookies, logins, and site data remain. */
    static void clearMemoryCache(WebView webView) {
        if (webView != null) webView.clearCache(false);
    }
}
