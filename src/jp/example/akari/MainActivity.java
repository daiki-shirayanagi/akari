package jp.example.akari;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import java.util.Locale;

public final class MainActivity extends Activity implements Torch.Listener, DialView.Listener {
    private static final long HIDE_AFTER = 3000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private Torch torch;
    private DialView dial;
    private LinearLayout bar;
    private Button screenButton, torchButton;

    private boolean torchMode, torchLit, touching, shown = true, shownAtDown, started;
    private float screenLevel, torchLevel;
    private String error;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getPreferences(MODE_PRIVATE);
        screenLevel = prefs.getFloat("screen", .75f);
        torchLevel = prefs.getFloat("torch", .3f);
        torch = new Torch(this, this);
        torchMode = torch.max > 0 && prefs.getBoolean("torchMode", false);

        dial = new DialView(this, this);
        screenButton = button("画面", false);
        torchButton = button("背面ライト", true);
        bar = new LinearLayout(this);
        int gap = dp(6);
        for (Button x : new Button[]{screenButton, torchButton}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(56), 1);
            p.setMargins(gap, 0, gap, 0);
            bar.addView(x, p);
        }
        FrameLayout root = new FrameLayout(this);
        root.addView(dial);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.setMargins(dp(18), 0, dp(18), dp(56));
        root.addView(bar, p);
        setContentView(root);

        getWindow().setDecorFitsSystemWindows(false);
        WindowInsetsController c = getWindow().getInsetsController();
        if (c != null) {
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsets.Type.systemBars());
        }
        render();
    }

    @Override protected void onStart() { super.onStart(); started = true; apply(); reveal(); }

    @Override protected void onStop() {
        started = false;
        torch.set(0);   // 裏に回ったら消す
        ui.removeCallbacks(hide);
        prefs.edit().putFloat("screen", screenLevel).putFloat("torch", torchLevel).putBoolean("torchMode", torchMode).apply();
        super.onStop();
    }
    @Override protected void onDestroy() { torch.close(); super.onDestroy(); }

    /* ---- 明るさ ---- */

    /**
     * 画面モードは50%を境に2段構え。上半分は白のまま端末の輝度を変え、下半分は輝度を最低にして白を黒へ近づける。
     * 目は暗いほうの変化に敏感なので、輝度は下側ほど細かく動くカーブにする。
     */
    private float backlight() { return screenLevel <= .5f ? 0 : (float) Math.pow(screenLevel * 2 - 1, 2.2); }
    private int gray() { return Math.round(255 * Math.min(1, screenLevel * 2)); }

    private int paper() { return torchMode ? 0xff000000 : 0xff000000 | gray() * 0x010101; }
    private int ink() { return torchMode || gray() < 118 ? 0xffffffff : 0xff1a1a1a; }

    private int torchStep() {
        if (torchLevel <= 0) return 0;
        return Math.max(1, Math.round(torchLevel * torch.max));
    }

    private void apply() {
        WindowManager.LayoutParams a = getWindow().getAttributes();
        float want = torchMode ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : backlight();
        if (a.screenBrightness != want) { a.screenBrightness = want; getWindow().setAttributes(a); }
        torch.set(started && torchMode ? torchStep() : 0);
        render();
    }

    private void render() {
        String s;
        if (error != null) s = error;
        else if (!torchMode && screenLevel < .5f) s = "輝度は最低  白さ " + Math.round(gray() / 2.55f) + "%";
        else if (!torchMode) s = torch.max == 0 ? "画面の輝度(背面ライトはありません)" : String.format(Locale.US, "画面の輝度  %.3f", backlight());
        else if (torchStep() == 0) s = "消灯";
        else if (!torchLit) s = "ライトは消えています。なぞると点灯します";
        else if (torch.max == 1) s = "点灯中(この端末は明るさを変えられません)";
        else s = "背面ライト  " + torchStep() + " / " + torch.max + " 段";
        dial.set(torchMode ? torchLevel : screenLevel, paper(), ink(), !torchMode, s);
        style(screenButton, !torchMode);
        style(torchButton, torchMode);
        torchButton.setEnabled(torch.max > 0);
        torchButton.setAlpha(torch.max > 0 ? 1 : .4f);
    }

    @Override public void onLevel(float p) {
        error = null;
        if (torchMode) torchLevel = p; else screenLevel = p;
        reveal();
        apply();
    }

    /* ---- ライトからの通知 ---- */
    @Override public void onTorchState(boolean on) { torchLit = on; if (on) error = null; if (dial != null) render(); }
    @Override public void onOutsideLevel(int level) {
        if (!torchMode || touching || !started) return;
        torchLevel = level / (float) torch.max;
        render(); reveal();
    }
    @Override public void onTorchError(String m) { if (torchMode) { error = m; render(); reveal(); } }

    /* ---- 表示の出し入れ ---- */
    private final Runnable hide = () -> fade(false);

    @Override public void onTouch(boolean down) {
        touching = down;
        if (down) { shownAtDown = shown; ui.removeCallbacks(hide); }
        else if (shown) reveal();
    }
    @Override public void onTap() { if (shownAtDown) { ui.removeCallbacks(hide); fade(false); } else reveal(); }

    private void reveal() {
        fade(true);
        ui.removeCallbacks(hide);
        // 読み上げ操作中とエラー表示中は消さない
        if (!touching && error == null && !getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
            ui.postDelayed(hide, HIDE_AFTER);
    }
    private void fade(boolean on) {
        if (shown == on) return;
        shown = on;
        if (on) bar.setVisibility(View.VISIBLE);
        bar.animate().alpha(on ? 1 : 0).setDuration(on ? 80 : 400)
            .setUpdateListener(v -> dial.setChrome(bar.getAlpha()))
            .withEndAction(() -> { dial.setChrome(shown ? 1 : 0); if (!shown) bar.setVisibility(View.INVISIBLE); });
    }

    /* ---- ボタン ---- */
    private Button button(String text, boolean mode) {
        Button x = new Button(this);
        x.setText(text); x.setTextSize(16); x.setStateListAnimator(null);
        x.setOnClickListener(v -> { torchMode = mode; error = null; apply(); reveal(); });
        return x;
    }
    private void style(Button x, boolean on) {
        int ink = ink(), paper = paper();
        String key = on + " " + ink + " " + paper;
        if (key.equals(x.getTag())) return;
        x.setTag(key);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(28)); g.setColor(on ? ink : paper); g.setStroke(dp(1), ink);
        x.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44888888), g, null));
        x.setTextColor(on ? paper : ink);
        x.setSelected(on);
    }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
