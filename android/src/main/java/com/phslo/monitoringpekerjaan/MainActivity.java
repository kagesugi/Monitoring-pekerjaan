package com.phslo.monitoringpekerjaan;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.content.pm.PackageManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Monitoring Pekerjaan — PT Pelita Hati SLO.
 * Membuka aplikasi web (https://kagesugi.github.io/Monitoring-pekerjaan/) layar penuh.
 * Halaman itu meminta link web app Apps Script (/exec) sekali lalu menyimpannya di perangkat.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://kagesugi.github.io/Monitoring-pekerjaan/";
    private WebView web;

    /** Domain yang tetap dibuka di dalam aplikasi; lainnya (Maps, file, WhatsApp) dibuka di aplikasi lain. */
    private static boolean isInternal(Uri uri) {
        String host = uri.getHost() == null ? "" : uri.getHost();
        String scheme = uri.getScheme() == null ? "" : uri.getScheme();
        if (!scheme.equals("https")) return false;
        return host.equals("kagesugi.github.io")
                || host.equals("script.google.com")
                || host.endsWith(".googleusercontent.com")
                || host.equals("accounts.google.com");
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0A1A33"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0A1A33"));
        root.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // Android 15 menampilkan aplikasi sampai ke tepi layar: beri jarak sebesar status bar & navigation bar.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                top = i.top; bottom = i.bottom; left = i.left; right = i.right;
            } else {
                top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft(); right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(left, top, right, bottom);
            return insets;
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(s.getUserAgentString() + " MonitoringPekerjaanApp/1.2");

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true); // web app Apps Script berjalan di dalam frame

        web.setWebChromeClient(new WebChromeClient()); // dialog konfirmasi/peringatan bawaan
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (!request.isForMainFrame() || isInternal(uri)) return false;
                openExternal(uri);
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) showOffline();
            }
        });
        web.setDownloadListener((url, ua, cd, mime, len) -> openExternal(Uri.parse(url)));
        // Halaman pembuka mengirim link web app ke sini agar pengingat latar belakang tahu alamatnya.
        web.addJavascriptInterface(new Bridge(), "AndroidApp");

        // Pengingat permohonan: izin notifikasi (Android 13+) dan pemeriksaan berkala.
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        ReminderJobService.schedule(this);
        ReminderJobService.runNow(this);

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(START_URL);
    }

    /** Dipanggil dari JavaScript halaman pembuka (kagesugi.github.io). */
    private class Bridge {
        @JavascriptInterface
        public void setExecUrl(String url) {
            if (url == null || !url.matches("^https://script\\.google\\.com/[\\w./-]+/exec/?$")) return;
            String old = getSharedPreferences(ReminderJobService.PREFS, MODE_PRIVATE).getString(ReminderJobService.KEY_EXEC, "");
            getSharedPreferences(ReminderJobService.PREFS, MODE_PRIVATE).edit().putString(ReminderJobService.KEY_EXEC, url).apply();
            if (!url.equals(old)) ReminderJobService.runNow(MainActivity.this);
        }

        /** Status untuk Pengaturan → Notifikasi HP (JSON). */
        @JavascriptInterface
        public String status() {
            android.content.SharedPreferences sp = getSharedPreferences(ReminderJobService.PREFS, MODE_PRIVATE);
            boolean perm = Build.VERSION.SDK_INT < 33
                    || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            boolean enabled = nm == null || nm.areNotificationsEnabled();
            try {
                return new org.json.JSONObject()
                        .put("version", "1.2")
                        .put("execSaved", !sp.getString(ReminderJobService.KEY_EXEC, "").isEmpty())
                        .put("permission", perm && enabled)
                        .put("last", sp.getString(ReminderJobService.KEY_LAST, ""))
                        .toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        /** Tampilkan notifikasi contoh untuk memastikan HP dapat menerima notifikasi. */
        @JavascriptInterface
        public String testNotification() {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1));
                return "Izin notifikasi belum diberikan. Izinkan pada dialog yang muncul, lalu coba lagi.";
            }
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return "Layanan notifikasi tidak tersedia.";
            nm.notify(999, ReminderJobService.build(MainActivity.this, "Notifikasi uji — Monitoring Pekerjaan",
                    "Notifikasi berfungsi. Pengingat permohonan SLO akan tampil seperti ini."));
            return "Notifikasi uji dikirim. Periksa bilah notifikasi HP.";
        }

        /** Periksa pengingat sekarang (dipanggil di utas latar WebView). */
        @JavascriptInterface
        public String checkNow() {
            return ReminderJobService.checkAndRecord(MainActivity.this);
        }
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    /** Halaman saat tidak ada koneksi, dengan tombol Coba lagi. */
    private void showOffline() {
        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;height:100vh;display:grid;place-items:center;background:#0a1a33;color:#fff;"
                + "font-family:sans-serif;text-align:center;padding:24px;box-sizing:border-box}"
                + "h1{font-size:20px;margin:0 0 8px}p{color:#c7d6ee;font-size:14px;margin:0 0 20px;line-height:1.5}"
                + "button{height:46px;padding:0 22px;border:0;border-radius:12px;background:#2563eb;color:#fff;font-size:15px;font-weight:700}"
                + "</style></head><body><div><h1>Tidak ada koneksi</h1>"
                + "<p>Monitoring Pekerjaan membutuhkan internet.<br>Periksa jaringan lalu coba lagi.</p>"
                + "<button onclick=\"location.href='" + START_URL + "'\">Coba lagi</button></div></body></html>";
        web.loadDataWithBaseURL(START_URL, html, "text/html", "utf-8", START_URL);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (web != null) web.saveState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        CookieManager.getInstance().flush();
        super.onPause();
    }
}
