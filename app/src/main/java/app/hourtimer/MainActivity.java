package app.hourtimer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/** Shows the page and gives it storage, the clipboard, the notification and other apps. The screens are in assets/index.html. */
public class MainActivity extends Activity {
    private static final String DRIVE = "com.google.android.apps.docs";
    private static final String SHEETS = "com.google.android.apps.docs.editors.sheets";
    private FrameLayout root;
    private WebView web;
    private boolean ready, asked;
    private float top, bottom;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable reopen = this::reopen;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#0D0D0D"));
        getWindow().setDecorFitsSystemWindows(false);
        // the page leaves room for the status bar and the buttons itself; the keyboard makes the page shorter
        root.setOnApplyWindowInsetsListener((v, all) -> {
            Insets bars = all.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int ime = all.getInsets(WindowInsets.Type.ime()).bottom;
            float d = getResources().getDisplayMetrics().density;
            boolean keyboard = ime > bars.bottom;
            top = bars.top / d;
            bottom = keyboard ? 0 : bars.bottom / d;
            root.setPadding(0, 0, 0, keyboard ? ime : 0);
            if (web == null) start(); // the first time, once the bar sizes are known
            else sendBars();
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void start() {
        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0D0D0D"));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setTextZoom(100);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Phone(), "HT");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                sendBars();
                check();
            }

            @Override // the page never goes anywhere else
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override // if the phone runs short of memory, open the page again instead of crashing
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                reopen();
                return true;
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.loadUrl("file:///android_asset/index.html");
    }

    private void reopen() {
        ready = false;
        clock.removeCallbacks(reopen);
        root.removeView(web);
        web.destroy();
        start();
    }

    /** If the page doesn't answer within 5 seconds, open it again. Nothing is lost, because everything is saved as it changes. */
    private void check() {
        clock.removeCallbacks(reopen);
        clock.postDelayed(reopen, 5000);
        web.evaluateJavascript("document.querySelectorAll('#nav button').length", n -> {
            if (!"3".equals(n)) return;
            clock.removeCallbacks(reopen);
            ready = true;
            ask();
        });
    }

    /** Asks to show the notification, but only when a timer is going and the page is fully open, so the question can't get in its way. */
    private void ask() {
        if (!ready || asked || !Notice.any(this) || Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        asked = true;
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    private void sendBars() {
        run("{const e=document.documentElement;e.style.setProperty('--st','" + top + "px');e.style.setProperty('--sb','" + bottom + "px')}");
    }

    private void run(String js) {
        if (web != null) web.evaluateJavascript(js, null);
    }

    @Override // tapping the notification while the app is open
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra(Notice.TIMER, false)) run("window.onTimer&&onTimer()");
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web == null) return;
        web.evaluateJavascript("window.onBack?onBack():'exit'", r -> {
            if (r == null || r.contains("exit")) moveTaskToBack(true);
        });
    }

    // The page only rests when the app is really out of sight, not when something small opens on top of it
    @Override
    protected void onStart() {
        super.onStart();
        if (web == null) return;
        web.onResume();
        run("window.onShow&&onShow()");
        if (web.getProgress() == 100) check();
    }

    @Override
    protected void onStop() {
        clock.removeCallbacks(reopen);
        if (web != null) web.onPause();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        clock.removeCallbacks(reopen);
        if (web != null) web.destroy();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        Notice.show(this);
    }

    /** What the page can ask the phone to do. */
    private class Phone {
        private final SharedPreferences saved = getSharedPreferences("hours", Context.MODE_PRIVATE);

        @JavascriptInterface
        public String get(String key) {
            return saved.getString(key, null);
        }

        @JavascriptInterface
        public void set(String key, String value) {
            saved.edit().putString(key, value).apply();
        }

        @JavascriptInterface
        public String version() {
            return BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")";
        }

        @JavascriptInterface
        public void copy(String text) {
            runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Hours", text)));
        }

        /** The timers that are going, for the notification. */
        @JavascriptInterface
        public void timers(String list) {
            runOnUiThread(() -> {
                Notice.keep(MainActivity.this, list);
                Notice.show(MainActivity.this);
                ask();
            });
        }

        /** "drive", "sheets", or the link of a saved sheet. */
        @JavascriptInterface
        public void open(String what) {
            runOnUiThread(() -> {
                if ("drive".equals(what)) launch(DRIVE, "https://drive.google.com/");
                else if ("sheets".equals(what)) launch(SHEETS, "https://docs.google.com/spreadsheets/");
                else if (what.startsWith("https://docs.google.com/spreadsheets/")) view(what);
            });
        }
    }

    private void launch(String app, String site) {
        Intent i = getPackageManager().getLaunchIntentForPackage(app);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, Uri.parse(site));
        go(i);
    }

    private void view(String link) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(new Intent(i).setPackage(SHEETS));
        } catch (ActivityNotFoundException e) {
            go(i);
        }
    }

    private void go(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            run("document.getElementById('toast')&&(document.getElementById('toast').textContent='No app can open this')&&document.getElementById('toast').classList.add('on')");
        }
    }
}
