package io.github.shreshth.vndusd;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;

/**
 * The converter app: the same page as the web app, bundled in the APK and served from a private
 * https address (app.local) so it keeps its saved settings and can fetch the rate. Works offline.
 * The widget opens it with "from" and "amt" extras, which become ?from=vnd&amt=10000 for the page.
 */
public class MainActivity extends Activity {
    static final String HOST = "app.local";
    static final String HOME = "https://" + HOST + "/index.html";

    private WebView web;
    private boolean clearHistory;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String path = u.getPath();
                if (path == null || path.isEmpty() || path.equals("/")) path = "/index.html";
                try {
                    InputStream in = getAssets().open("www" + path);
                    return new WebResourceResponse(mime(path), path.endsWith(".png") ? null : "utf-8", in);
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
                            new HashMap<>(), new ByteArrayInputStream(new byte[0]));
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;   // links out of the app (the rate source) open in the browser
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (clearHistory) { clearHistory = false; view.clearHistory(); }
            }
        });

        web.loadUrl(urlFor(getIntent()));
        refreshWidgets();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.hasExtra("from")) {
            clearHistory = true;   // Back from a range opened by the widget leaves the app
            web.loadUrl(urlFor(intent));
        }
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();   // the page keeps each zoom in its history
        else super.onBackPressed();
    }

    @Override
    protected void onResume() { super.onResume(); web.onResume(); }

    @Override
    protected void onPause() { web.onPause(); super.onPause(); }

    static String urlFor(Intent i) {
        if (i == null) return HOME;
        String from = i.getStringExtra("from");
        long amt = i.getLongExtra("amt", 0);
        if (("vnd".equals(from) || "usd".equals(from)) && amt > 0) return HOME + "?from=" + from + "&amt=" + amt;
        return HOME;
    }

    static String mime(String path) {
        if (path.endsWith(".html")) return "text/html";
        if (path.endsWith(".js")) return "text/javascript";
        if (path.endsWith(".webmanifest")) return "application/manifest+json";
        if (path.endsWith(".json")) return "application/json";
        if (path.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    /** Opening the app also refreshes the widget's rate. */
    private void refreshWidgets() {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        int[] ids = m.getAppWidgetIds(new ComponentName(this, RateWidget.class));
        if (ids.length == 0) return;
        Intent i = new Intent(this, RateWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        sendBroadcast(i);
    }
}
