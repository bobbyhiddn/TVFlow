package tv.flow.shell;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;

/** One page from your own computer, full screen. The remote's buttons reach the page as keys, and nothing runs once you leave. */
public class Main extends Activity {
    WebView web;
    TextView word;
    FrameLayout all;
    Uri page;
    boolean failed;
    final Runnable again = () -> { if (web != null && page != null) { failed = false; web.loadUrl(page.toString()); } };

    /** Only addresses inside a home: 10.x, 172.16 to 172.31, and 192.168.x. */
    static boolean home(Uri at) {
        String host = at == null || at.getHost() == null ? "" : at.getHost();
        return at != null && ("http".equals(at.getScheme()) || "https".equals(at.getScheme()))
            && host.matches("(10\\.\\d{1,3}|172\\.(1[6-9]|2\\d|3[01])|192\\.168)\\.\\d{1,3}\\.\\d{1,3}");
    }

    boolean same(Uri a) { return page != null && home(a) && String.valueOf(a.getAuthority()).equals(page.getAuthority()); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        all = new FrameLayout(this);
        word = new TextView(this);
        word.setTextSize(22);
        word.setTextColor(0xffdfe6ee);
        word.setGravity(Gravity.CENTER);
        setContentView(all);
        make();
        open(getIntent());
    }

    void make() {
        all.removeAllViews();
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame() && !same(r.getUrl()); }

            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) trouble("The computer is not answering. Trying again…", true);
            }

            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) {
                if (!r.isForMainFrame()) return;
                boolean key = e.getStatusCode() == 401 || e.getStatusCode() == 403;
                trouble(key ? "This TV needs a new key. Open the page once from the computer." : "The page has a problem. Trying again…", !key);
            }

            @Override public void onPageFinished(WebView v, String url) {
                if (failed) return;
                word.setVisibility(View.GONE);
                web.setVisibility(View.VISIBLE);
                web.requestFocus();
            }

            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {  // The TV ran out of memory. Start the page over.
                web.destroy();
                make();
                all.postDelayed(again, 500);
                return true;
            }
        });
        all.addView(web, new FrameLayout.LayoutParams(-1, -1));
        all.addView(word, new FrameLayout.LayoutParams(-1, -1));
    }

    void trouble(String text, boolean retry) {
        failed = true;
        word.setText(text);
        word.setVisibility(View.VISIBLE);
        web.setVisibility(View.INVISIBLE);
        all.removeCallbacks(again);
        if (retry) all.postDelayed(again, 4000);
    }

    void open(Intent asked) {
        Uri to = asked.getData();
        if (!home(to)) {
            if (page == null) finish();
            return;
        }
        boolean here = !failed && same(to) && to.getQuery() == null && String.valueOf(to.getFragment()).equals(String.valueOf(page.getFragment())) && String.valueOf(to.getPath()).equals(page.getPath());
        Uri old = page;
        page = to.getQueryParameter("key") == null ? to : to.buildUpon().clearQuery().build();  // The key is used once, and not kept.
        if (here) return;  // Already open, so it comes back as it was.
        all.removeCallbacks(again);
        failed = false;
        if (old != null) web.setVisibility(View.INVISIBLE);  // Do not flash the page that was open before.
        web.loadUrl(to.toString());
    }

    @Override protected void onNewIntent(Intent asked) { super.onNewIntent(asked); open(asked); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {  // The page closes what is open. If nothing was, leave.
            if (failed) moveTaskToBack(true);
            else web.evaluateJavascript("!(document.activeElement||document.body).dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}))",
                used -> { if (!"true".equals(used)) moveTaskToBack(true); });
        }
        return true;
    }

    @Override protected void onResume() {
        super.onResume();
        web.onResume();
        web.resumeTimers();
        if (failed) all.post(again);
    }

    @Override protected void onPause() {
        web.onPause();
        web.pauseTimers();
        all.removeCallbacks(again);
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onDestroy() {
        all.removeAllViews();
        web.resumeTimers();
        web.destroy();
        super.onDestroy();
    }
}
