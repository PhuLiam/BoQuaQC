package vn.ngoc.boquaqc;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chạy nền: thấy nút "Bỏ qua"/"Skip" trên YouTube thì tự chạm vào.
 * Kèm 1 nút tròn nổi trên màn hình: XANH = đang bật, XÁM = đang tắt. Chạm để đổi, kéo để di chuyển.
 */
public class SkipAdService extends AccessibilityService {

    static final String PREFS = "stats";
    static final String KEY_ON = "enabled";

    private static final int GREEN = Color.rgb(22, 163, 74);
    private static final int GREY = Color.rgb(107, 114, 128);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastClick = 0;
    private SharedPreferences prefs;

    private WindowManager wm;
    private TextView bubble;
    private WindowManager.LayoutParams bubbleLp;

    // Quét liên tục mỗi 0,5 giây (nhẹ, chỉ đọc cây giao diện)
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            trySkip();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        showBubble();
        handler.post(poll);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        trySkip();
    }

    // ================= BỎ QUA QUẢNG CÁO =================

    private void trySkip() {
        if (prefs == null || !prefs.getBoolean(KEY_ON, true)) return;
        if (SystemClock.uptimeMillis() - lastClick < 1500) return;

        for (AccessibilityNodeInfo root : youtubeRoots()) {
            AccessibilityNodeInfo target = findSkip(root);
            if (target != null && tap(target)) {
                lastClick = SystemClock.uptimeMillis();
                prefs.edit().putInt("skipped", prefs.getInt("skipped", 0) + 1).apply();
                return;
            }
        }
    }

    /** Lấy gốc giao diện của mọi cửa sổ YouTube đang hiện. */
    private List<AccessibilityNodeInfo> youtubeRoots() {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null && isYoutube(r)) out.add(r);
            }
        } catch (Exception ignored) { }
        if (out.isEmpty()) {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r != null && isYoutube(r)) out.add(r);
        }
        return out;
    }

    private boolean isYoutube(AccessibilityNodeInfo n) {
        CharSequence p = n.getPackageName();
        return p != null && p.toString().contains("youtube");
    }

    /** Duyệt toàn bộ cây, tìm nút Bỏ qua (theo ID hoặc chữ). */
    private AccessibilityNodeInfo findSkip(AccessibilityNodeInfo root) {
        ArrayDeque<AccessibilityNodeInfo> q = new ArrayDeque<>();
        q.add(root);
        int guard = 0;
        while (!q.isEmpty() && guard++ < 3000) {
            AccessibilityNodeInfo n = q.poll();
            if (n == null) continue;
            if (n.isVisibleToUser() && looksLikeSkip(n)) return n;
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) q.add(c);
            }
        }
        return null;
    }

    private boolean looksLikeSkip(AccessibilityNodeInfo n) {
        String id = n.getViewIdResourceName();
        if (id != null && id.toLowerCase(Locale.ROOT).contains("skip_ad")) return true;
        return isSkipText(n.getText()) || isSkipText(n.getContentDescription());
    }

    private boolean isSkipText(CharSequence cs) {
        if (cs == null) return false;
        String v = Normalizer.normalize(cs.toString(), Normalizer.Form.NFC)
                .replace(' ', ' ').trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty() || v.length() > 40) return false;
        return v.startsWith("bỏ qua") || v.equals("skip") || v.startsWith("skip ad");
    }

    /** Chạm như ngón tay thật vào giữa nút; nếu lỗi thì dùng lệnh click. */
    private boolean tap(AccessibilityNodeInfo n) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (r.width() > 0 && r.height() > 0) {
            Path path = new Path();
            path.moveTo(r.exactCenterX(), r.exactCenterY());
            GestureDescription g = new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, 60))
                    .build();
            if (dispatchGesture(g, null, null)) return true;
        }
        AccessibilityNodeInfo cur = n;
        for (int i = 0; i < 6 && cur != null; i++) {
            if (cur.isClickable() && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            cur = cur.getParent();
        }
        return false;
    }

    // ================= NÚT NỔI BẬT/TẮT =================

    @SuppressLint("ClickableViewAccessibility")
    private void showBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        bubble = new TextView(this);
        bubble.setGravity(Gravity.CENTER);
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        bubble.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);

        int size = dp(48);
        bubbleLp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        bubbleLp.gravity = Gravity.TOP | Gravity.START;
        bubbleLp.x = prefs.getInt("bx", 0);
        bubbleLp.y = prefs.getInt("by", dp(300));

        bubble.setOnTouchListener(new android.view.View.OnTouchListener() {
            float sx, sy; int ox, oy; boolean moved;
            @Override public boolean onTouch(android.view.View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY();
                        ox = bubbleLp.x; oy = bubbleLp.y; moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - sx), dy = (int) (e.getRawY() - sy);
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                        if (moved) {
                            bubbleLp.x = ox + dx; bubbleLp.y = oy + dy;
                            wm.updateViewLayout(bubble, bubbleLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            prefs.edit().putInt("bx", bubbleLp.x).putInt("by", bubbleLp.y).apply();
                        } else {
                            boolean on = prefs.getBoolean(KEY_ON, true);
                            prefs.edit().putBoolean(KEY_ON, !on).apply();
                            paintBubble();
                        }
                        return true;
                }
                return false;
            }
        });

        paintBubble();
        try { wm.addView(bubble, bubbleLp); } catch (Exception ignored) { }
    }

    private void paintBubble() {
        if (bubble == null) return;
        boolean on = prefs.getBoolean(KEY_ON, true);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        // BẬT = nền TRẮNG chữ đen; TẮT = nền XÁM chữ trắng, mờ
        d.setColor(on ? Color.WHITE : GREY);
        d.setStroke(dp(3), on ? Color.rgb(31, 41, 55) : Color.WHITE);
        bubble.setBackground(d);
        bubble.setTextColor(on ? Color.rgb(17, 24, 39) : Color.WHITE);
        bubble.setText(on ? "BẬT" : "TẮT");
        bubble.setAlpha(on ? 0.95f : 0.6f);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (wm != null && bubble != null) {
            try { wm.removeView(bubble); } catch (Exception ignored) { }
        }
        super.onDestroy();
    }
}
