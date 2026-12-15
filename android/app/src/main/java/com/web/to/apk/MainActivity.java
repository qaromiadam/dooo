package com.web.to.apk;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int PERM_REQUEST = 42;
    private static final int PERM_BRIDGE = 43;
    private static final int PERM_GEO = 44;
    private WebView webView;
    private FrameLayout root;
    private PermissionRequest pendingPermission;
    private android.webkit.GeolocationPermissions.Callback pendingGeo;
    private String pendingGeoOrigin;
    private final java.util.HashMap<String, String> pendingIds = new java.util.HashMap<String, String>();
    private View splashView;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        root = new FrameLayout(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        webView = new WebView(this);
        column.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        showSplash();
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        webView.addJavascriptInterface(new Bridge(), "HtmlApk");
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                java.util.ArrayList<String> missing = new java.util.ArrayList<String>();
                for (String r : request.getResources()) {
                    String perm = null;
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) perm = android.Manifest.permission.CAMERA;
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) perm = android.Manifest.permission.RECORD_AUDIO;
                    if (perm != null && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) missing.add(perm);
                }
                if (missing.isEmpty()) { request.grant(request.getResources()); return; }
                pendingPermission = request;
                requestPermissions(missing.toArray(new String[0]), PERM_REQUEST);
            }
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, android.webkit.GeolocationPermissions.Callback cb) {
                if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) { cb.invoke(origin, true, false); return; }
                pendingGeo = cb;
                pendingGeoOrigin = origin;
                requestPermissions(new String[] { android.Manifest.permission.ACCESS_FINE_LOCATION }, PERM_GEO);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(readAsset("htmlapk.js"), null);
                if (url.endsWith("index.html")) view.evaluateJavascript(readAsset("welcome.js"), null);
                hideSplashSoon();
            }
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) view.loadUrl("file:///android_asset/offline.html");
            }
        });
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == PERM_BRIDGE) {
            for (int i = 0; i < perms.length; i++) {
                String id = pendingIds.remove(perms[i]);
                if (id != null) reply(id, results[i] == PackageManager.PERMISSION_GRANTED);
            }
            return;
        }
        if (code == PERM_GEO) {
            if (pendingGeo != null) {
                boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
                pendingGeo.invoke(pendingGeoOrigin, ok, false);
                pendingGeo = null;
            }
            return;
        }
        if (code != PERM_REQUEST || pendingPermission == null) return;
        boolean all = true;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) all = false;
        if (all) pendingPermission.grant(pendingPermission.getResources()); else pendingPermission.deny();
        pendingPermission = null;
    }

    public class Bridge {
        @android.webkit.JavascriptInterface
        public void request(final String perm, final String id) {
            final String full = "android.permission." + perm;
            runOnUiThread(new Runnable() { public void run() {
                if (checkSelfPermission(full) == PackageManager.PERMISSION_GRANTED) { reply(id, true); return; }
                pendingIds.put(full, id);
                requestPermissions(new String[] { full }, PERM_BRIDGE);
            } });
        }
    }

    private void reply(final String id, final boolean ok) {
        runOnUiThread(new Runnable() { public void run() { webView.evaluateJavascript("window.htmlApkResolve('" + id + "'," + ok + ")", null); } });
    }

    private String readAsset(String name) {
        try {
            java.io.InputStream in = getAssets().open(name);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8");
        } catch (java.io.IOException e) {
            return "";
        }
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void showSplash() {
        FrameLayout s = new FrameLayout(this);
        s.setBackgroundColor(Color.parseColor("#0a0f1f"));
        ImageView icon = new ImageView(this);
        icon.setImageResource(getResources().getIdentifier("app_icon", "drawable", getPackageName()));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        col.addView(icon, new LinearLayout.LayoutParams(dp(96), dp(96)));
        TextView label = new TextView(this);
        label.setText("Loading...(V2.6)");
        label.setTextColor(Color.parseColor("#e2e8f0"));
        label.setGravity(Gravity.CENTER);
        col.addView(label, new LinearLayout.LayoutParams(-2, -2));
        s.addView(col, new FrameLayout.LayoutParams(-1, -1));
        icon.setAlpha(0f);
        icon.setScaleX(0.8f);
        icon.setScaleY(0.8f);
        icon.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(700).start();
        label.setAlpha(0f);
        label.animate().alpha(1f).setStartDelay(400).setDuration(600).start();
        floatIcon(icon, true);
        splashView = s;
        root.addView(s, new FrameLayout.LayoutParams(-1, -1));
    }

    private void hideSplashSoon() {
        {
            if (splashView == null) return;
            final View v = splashView;
            splashView = null;
            v.animate().alpha(0f).setDuration(350).withEndAction(new Runnable() { public void run() { root.removeView(v); } }).start();
        }
    }

    private void floatIcon(final View v, final boolean up) {
        v.animate().translationY(up ? -dp(10) : 0).setDuration(1200)
            .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
            .withEndAction(new Runnable() { public void run() { if (v.isAttachedToWindow()) floatIcon(v, !up); } }).start();
    }
}
