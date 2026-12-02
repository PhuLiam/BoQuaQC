package vn.ngoc.boquaqc;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.Locale;

/**
 * Dịch vụ chạy nền: theo dõi màn hình YouTube, thấy nút "Bỏ qua"/"Skip" thì tự bấm.
 */
public class SkipAdService extends AccessibilityService {

    // ID nút bỏ qua mà YouTube từng dùng (YouTube có thể đổi theo phiên bản)
    private static final String[] SKIP_IDS = {
            "com.google.android.youtube:id/skip_ad_button",
            "com.google.android.youtube:id/skip_ad_button_text",
            "com.google.android.youtube:id/modern_skip_ad_text",
            "com.google.android.apps.youtube.music:id/skip_ad_button",
    };

    // Chữ trên nút (so khớp nguyên cụm, không phân biệt hoa thường)
    private static final String[] SKIP_TEXTS = {
            "bỏ qua", "bỏ qua quảng cáo", "bỏ qua các quảng cáo",
            "skip", "skip ad", "skip ads",
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastClick = 0;
    private boolean youtubeOnScreen = false;

    // Quét định kỳ mỗi 0,7 giây khi đang mở YouTube, phòng khi nút hiện mà không có sự kiện
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (youtubeOnScreen) {
                trySkip();
                handler.postDelayed(this, 700);
            }
        }
    };

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        boolean isYt = pkg.startsWith("com.google.android.youtube")
                || pkg.startsWith("com.google.android.apps.youtube.music");

        if (isYt && !youtubeOnScreen) {
            youtubeOnScreen = true;
            handler.post(poll);
        } else if (!isYt && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            youtubeOnScreen = false;
        }
        if (isYt) trySkip();
    }

    private void trySkip() {
        // Người dùng tạm tắt trong app → không bấm gì
        if (!getSharedPreferences("stats", MODE_PRIVATE).getBoolean("enabled", true)) return;
        if (SystemClock.uptimeMillis() - lastClick < 1500) return; // tránh bấm liên tục
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        CharSequence rootPkg = root.getPackageName();
        if (rootPkg == null || !rootPkg.toString().contains("youtube")) {
            youtubeOnScreen = false;
            return;
        }

        // 1) Tìm theo ID nút
        for (String id : SKIP_IDS) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(id);
            if (nodes != null) for (AccessibilityNodeInfo n : nodes) {
                if (n.isVisibleToUser() && clickNodeOrParent(n)) return;
            }
        }
        // 2) Tìm theo chữ "Bỏ qua" / "Skip"
        for (String t : new String[]{"Bỏ qua", "Skip"}) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(t);
            if (nodes != null) for (AccessibilityNodeInfo n : nodes) {
                if (n.isVisibleToUser() && isSkipLabel(n) && clickNodeOrParent(n)) return;
            }
        }
    }

    private boolean isSkipLabel(AccessibilityNodeInfo n) {
        String text = n.getText() != null ? n.getText().toString() : "";
        String desc = n.getContentDescription() != null ? n.getContentDescription().toString() : "";
        for (String s : new String[]{text, desc}) {
            String v = s.trim().toLowerCase(Locale.ROOT);
            for (String k : SKIP_TEXTS) if (v.equals(k)) return true;
        }
        return false;
    }

    private boolean clickNodeOrParent(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo cur = n;
        for (int i = 0; i < 4 && cur != null; i++) {
            if (cur.isClickable() && cur.isEnabled()) {
                if (cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    lastClick = SystemClock.uptimeMillis();
                    countSkip();
                    return true;
                }
            }
            cur = cur.getParent();
        }
        return false;
    }

    private void countSkip() {
        SharedPreferences p = getSharedPreferences("stats", MODE_PRIVATE);
        p.edit().putInt("skipped", p.getInt("skipped", 0) + 1).apply();
    }

    @Override public void onInterrupt() { }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
