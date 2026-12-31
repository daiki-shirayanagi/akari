package jp.example.akari;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.view.accessibility.AccessibilityNodeInfo.RangeInfo;

/** 画面全体が調整面。どこを上下になぞっても、線が指と同じ距離だけ動く。 */
final class DialView extends View {
    interface Listener { void onLevel(float p); void onTap(); void onTouch(boolean down); }

    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp, sp;
    private final int slop;
    private float level, startY, startLevel;
    private boolean dragging;
    private int paper = 0xffffffff, ink = 0xff1a1a1a;
    private boolean halfMark;
    private String detail = "";
    float chrome = 1;   // 数字と線の不透明度

    DialView(Context c, Listener l) {
        super(c);
        listener = l;
        dp = getResources().getDisplayMetrics().density;
        sp = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 1, getResources().getDisplayMetrics());
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setFocusable(true);
        setContentDescription("明るさ");
    }

    void set(float p, int paper, int ink, boolean halfMark, String detail) {
        level = p; this.paper = paper; this.ink = ink; this.halfMark = halfMark; this.detail = detail;
        setStateDescription(Math.round(p * 100) + "%、" + detail);
        invalidate();
    }
    void setChrome(float a) { chrome = a; invalidate(); }

    private float top() { return getHeight() * .2f; }
    private float range() { return getHeight() * .5f; }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(paper);
        if (chrome <= 0) return;
        int a = Math.round(255 * chrome);
        float y = top() + (1 - level) * range(), x = 28 * dp;
        paint.setColor(ink); paint.setAlpha(a);
        c.drawRect(0, y - dp, getWidth(), y + dp, paint);
        if (halfMark) {   // 輝度の調整と、色を暗くする調整の境目
            float h = top() + .5f * range();
            c.drawRect(getWidth() - 28 * dp, h - dp / 2, getWidth(), h + dp / 2, paint);
        }
        paint.setTextSize(64 * dp);
        c.drawText(Math.round(level * 100) + "%", x, y - 18 * dp, paint);
        paint.setTextSize(Math.min(16 * sp, 24 * dp));
        c.drawText(detail, x, y + 32 * dp, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startY = e.getY(); startLevel = level; dragging = false;
                listener.onTouch(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.abs(e.getY() - startY) > slop) {
                    dragging = true; startY = e.getY(); startLevel = level;
                }
                if (dragging) follow(e.getY());
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) follow(e.getY()); else performClick();
                // fall through
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                listener.onTouch(false);
                return true;
        }
        return false;
    }
    private void follow(float y) {
        float p = startLevel + (startY - y) / range();
        // 端で止まったら、折り返した瞬間から動くように基準を置き直す
        if (p < 0 || p > 1) { p = p < 0 ? 0 : 1; startLevel = p; startY = y; }
        if (p != level) listener.onLevel(p);
    }
    @Override public boolean performClick() { super.performClick(); listener.onTap(); return true; }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo n) {
        super.onInitializeAccessibilityNodeInfo(n);
        n.setClassName("android.widget.SeekBar");
        n.setRangeInfo(new RangeInfo(RangeInfo.RANGE_TYPE_PERCENT, 0, 100, level * 100));
        n.addAction(AccessibilityAction.ACTION_SCROLL_FORWARD);
        n.addAction(AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        int d = action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD ? -1 : 0;
        if (d == 0) return super.performAccessibilityAction(action, args);
        listener.onLevel(Math.max(0, Math.min(1, level + d * .05f)));
        return true;
    }
}
