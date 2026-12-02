package vn.ngoc.boquaqc;

import android.accessibilityservice.AccessibilityButtonController;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;

import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chạy nền: thấy nút "Bỏ qua"/"Skip" trên YouTube thì tự chạm vào.
 * Bấm nút Trợ năng của hệ thống để bật/tắt nhanh.
 */
public class SkipAdService extends AccessibilityService {

    static final String PREFS = "stats";
    static final String KEY_ON = "enabled";


    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastClick = 0;
    private SharedPreferences prefs;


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
        registerA11yButton();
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

    // ================= NÚT TRỢ NĂNG CỦA HỆ THỐNG =================

    /** Bấm nút Trợ năng (nút tròn có icon app) để bật/tắt, kèm thông báo. */
    private void registerA11yButton() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        getAccessibilityButtonController().registerAccessibilityButtonCallback(
                new AccessibilityButtonController.AccessibilityButtonCallback() {
                    @Override
                    public void onClicked(AccessibilityButtonController controller) {
                        boolean on = !prefs.getBoolean(KEY_ON, true);
                        prefs.edit().putBoolean(KEY_ON, on).apply();
                        Toast t = Toast.makeText(SkipAdService.this,
                                on ? "✅ ĐÃ BẬT – tự bỏ qua quảng cáo" : "⛔ ĐÃ TẮT – không bỏ qua quảng cáo",
                                Toast.LENGTH_SHORT);
                        t.show();
                    }
                });
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override public void onInterrupt() { }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
