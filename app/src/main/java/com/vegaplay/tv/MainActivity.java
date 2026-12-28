package com.vegaplay.tv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.FrameLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private FrameLayout root;
    private WebView web;
    private View cursor;
    private TextView hint;
    private float cursorX, cursorY;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private long lastDpadTime;
    private final Handler cursorHandler = new Handler(Looper.getMainLooper());
    private static final long CURSOR_HIDE_DELAY_MS = 3000;
    private final Runnable hideCursor = () -> { if (cursor != null) cursor.setVisibility(View.INVISIBLE); };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        buildUi();
        loadSite();
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return false; }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView = view; customViewCallback = callback;
                root.addView(customView, new FrameLayout.LayoutParams(-1, -1));
                customView.setFocusable(true); customView.requestFocus();
                cursor.bringToFront(); hint.bringToFront();
            }
            @Override public void onHideCustomView() {
                if (customView == null) return;
                root.removeView(customView);
                customView = null;
                if (customViewCallback != null) customViewCallback.onCustomViewHidden();
                customViewCallback = null;
                cursor.bringToFront(); hint.bringToFront();
            }
            @Override public void onProgressChanged(WebView view, int progress) {
                if (progress == 100) showHint("Ready · D-pad moves cursor · OK clicks");
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        cursor = new View(this);
        GradientDrawable pointer = new GradientDrawable();
        pointer.setColor(Color.WHITE);
        pointer.setStroke(dp(2), Color.BLACK);
        pointer.setShape(GradientDrawable.OVAL);
        cursor.setBackground(pointer);
        cursor.setElevation(30f);
        root.addView(cursor, new FrameLayout.LayoutParams(dp(20), dp(20)));

        hint = new TextView(this);
        hint.setText("VEGAPLAY TV  ·  D-pad: move  ·  OK: click  ·  BACK: exit / hide");
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(12);
        hint.setTypeface(Typeface.DEFAULT_BOLD);
        hint.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC101827); bg.setCornerRadius(dp(8));
        hint.setBackground(bg);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
        hp.setMargins(dp(12), dp(12), 0, 0);
        root.addView(hint, hp);
        setContentView(root);
        root.post(() -> {
            cursorX = (root.getWidth() - cursor.getWidth()) / 2f;
            cursorY = (root.getHeight() - cursor.getHeight()) / 2f;
            placeCursor();
            revealCursor();
        });
    }

    private void loadSite() { web.loadUrl("https://vegaplay.im/"); }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    private void placeCursor() {
        if (root == null || cursor == null) return;
        cursorX = Math.max(0, Math.min(cursorX, root.getWidth() - cursor.getWidth()));
        cursorY = Math.max(0, Math.min(cursorY, root.getHeight() - cursor.getHeight()));
        // Move immediately: no property animator or interpolation delay on TV remotes.
        cursor.setX(cursorX);
        cursor.setY(cursorY);
        cursor.bringToFront();
        if (hint != null) hint.bringToFront();
    }

    private void revealCursor() {
        if (cursor == null) return;
        cursor.setVisibility(View.VISIBLE);
        cursorHandler.removeCallbacks(hideCursor);
        cursorHandler.postDelayed(hideCursor, CURSOR_HIDE_DELAY_MS);
    }

    private void move(int dx, int dy) {
        revealCursor();
        long now = SystemClock.uptimeMillis();
        float multiplier = (now - lastDpadTime < 180) ? 1.6f : 1f;
        lastDpadTime = now;
        float amount = dp(10f * multiplier);
        cursorX += dx * amount;
        cursorY += dy * amount;

        // When moving down, keep the cursor close to the bottom while the page moves underneath it.
        // Moving up uses a matching upper safe zone so reverse scrolling remains possible.
        if (customView == null && dy > 0 && cursorY > root.getHeight() * 0.90f) {
            int overflow = (int)(cursorY - root.getHeight() * 0.90f);
            web.scrollBy(0, Math.max(dp(24), overflow));
            cursorY = root.getHeight() * 0.90f;
        } else if (customView == null && dy < 0 && cursorY < root.getHeight() * 0.14f && web.getScrollY() > 0) {
            int overflow = (int)(root.getHeight() * 0.14f - cursorY);
            web.scrollBy(0, -Math.max(dp(24), overflow));
            cursorY = root.getHeight() * 0.14f;
        }
        placeCursor();
    }

    private void clickAtCursor() {
        revealCursor();
        View target = customView != null ? customView : web;
        if (target == null || !target.isShown()) return;
        int[] rootPos = new int[2];
        int[] targetPos = new int[2];
        root.getLocationOnScreen(rootPos);
        target.getLocationOnScreen(targetPos);
        float x = cursorX + cursor.getWidth() / 2f + rootPos[0] - targetPos[0];
        float y = cursorY + cursor.getHeight() / 2f + rootPos[1] - targetPos[1];
        x = Math.max(1, Math.min(x, target.getWidth() - 1));
        y = Math.max(1, Math.min(y, target.getHeight() - 1));

        long downTime = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0);
        down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(down);
        down.recycle();

        long upTime = SystemClock.uptimeMillis();
        MotionEvent up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, x, y, 0);
        up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        target.dispatchTouchEvent(up);
        up.recycle();
        showHint("Touch sent to " + (customView != null ? "video" : "page"));
    }

    private void showHint(String text) {
        if (hint == null) return;
        hint.setText(text);
        hint.setVisibility(View.VISIBLE);
        hint.removeCallbacks(hideHint);
        hint.postDelayed(hideHint, 3500);
    }
    private final Runnable hideHint = () -> { if (hint != null) hint.setVisibility(View.GONE); };

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (key) {
                case KeyEvent.KEYCODE_DPAD_UP: move(0,-1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: move(0,1); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: move(-1,0); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: move(1,0); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (event.getRepeatCount() == 0) clickAtCursor();
                    return true;
                case KeyEvent.KEYCODE_MENU: showHint("D-pad moves cursor · Page scrolls when cursor reaches screen edges · OK clicks"); return true;
                case KeyEvent.KEYCODE_BACK:
                    if (customView != null) { web.evaluateJavascript("document.exitFullscreen?.()", null); return true; }
                    if (web.canGoBack()) { web.goBack(); return true; }
                    showHint("Press BACK again to exit");
                    return super.dispatchKeyEvent(event);
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        if (customView != null) { web.evaluateJavascript("document.exitFullscreen?.()", null); return; }
        if (web != null && web.canGoBack()) { web.goBack(); return; }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        cursorHandler.removeCallbacks(hideCursor);
        if (web != null) { web.loadUrl("about:blank"); web.stopLoading(); web.destroy(); }
        super.onDestroy();
    }
}