package vn.ngoc.boquaqc;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Màn hình chính:
 *  - Nút tròn lớn: XANH = đang bật, XÁM = đang tắt. Bấm để bật/tắt.
 *  - Nếu chưa cấp quyền Trợ năng: nút chuyển CAM và dẫn tới chỗ cấp quyền.
 */
public class MainActivity extends Activity {

    static final String PREFS = "stats";
    static final String KEY_ON = "enabled";

    private static final int GREEN = Color.rgb(22, 163, 74);
    private static final int GREY = Color.rgb(75, 85, 99);
    private static final int ORANGE = Color.rgb(234, 88, 12);
    private static final int BG = Color.rgb(17, 17, 17);

    private SharedPreferences prefs;
    private TextView bigButton, statusTitle, statusSub, counter;
    private LinearLayout permissionBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(40), dp(24), dp(24));

        TextView title = text("Bỏ Qua QC", 26, Color.WHITE, true);
        box.addView(title);

        // Nút tròn lớn
        bigButton = text("", 34, Color.WHITE, true);
        bigButton.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(220));
        lp.topMargin = dp(36);
        bigButton.setLayoutParams(lp);
        bigButton.setOnClickListener(v -> onBigButton());
        box.addView(bigButton);

        statusTitle = text("", 24, Color.WHITE, true);
        statusTitle.setPadding(0, dp(28), 0, dp(6));
        box.addView(statusTitle);

        statusSub = text("", 16, Color.rgb(200, 200, 200), false);
        box.addView(statusSub);

        counter = text("", 15, Color.rgb(160, 160, 160), false);
        counter.setPadding(0, dp(18), 0, 0);
        box.addView(counter);

        // Khung hướng dẫn cấp quyền (chỉ hiện khi chưa cấp)
        permissionBox = new LinearLayout(this);
        permissionBox.setOrientation(LinearLayout.VERTICAL);
        permissionBox.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable card = new GradientDrawable();
        card.setColor(Color.rgb(40, 32, 24));
        card.setCornerRadius(dp(16));
        card.setStroke(dp(2), ORANGE);
        permissionBox.setBackground(card);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.topMargin = dp(28);
        permissionBox.setLayoutParams(cp);

        TextView guide = text(
                "Cần cấp quyền 1 lần duy nhất:\n\n"
                        + "① Nếu máy báo \"cài đặt bị hạn chế\": bấm nút A → dấu ⋮ góc trên → "
                        + "\"Cho phép cài đặt hạn chế\".\n\n"
                        + "② Bấm nút B → Ứng dụng đã cài đặt → Bỏ Qua QC → Bật.",
                15, Color.WHITE, false);
        guide.setGravity(Gravity.START);
        permissionBox.addView(guide);

        Button a = button("A. Mở thông tin ứng dụng");
        a.setOnClickListener(v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));
        permissionBox.addView(a);

        Button bb = button("B. Mở cài đặt Trợ năng");
        bb.setOnClickListener(v -> openAccessibility());
        permissionBox.addView(bb);

        box.addView(permissionBox);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.addView(box);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void onBigButton() {
        if (!isServiceOn()) {
            openAccessibility();
            return;
        }
        boolean on = prefs.getBoolean(KEY_ON, true);
        prefs.edit().putBoolean(KEY_ON, !on).apply();
        refresh();
    }

    private void refresh() {
        boolean granted = isServiceOn();
        boolean on = prefs.getBoolean(KEY_ON, true);
        int n = prefs.getInt("skipped", 0);

        int color;
        if (!granted) {
            color = ORANGE;
            bigButton.setText("CẤP\nQUYỀN");
            statusTitle.setText("⚠️ CHƯA HOẠT ĐỘNG");
            statusTitle.setTextColor(ORANGE);
            statusSub.setText("Bấm nút cam để cấp quyền Trợ năng");
            permissionBox.setVisibility(View.VISIBLE);
        } else if (on) {
            color = GREEN;
            bigButton.setText("✓\nĐANG BẬT");
            statusTitle.setText("ĐANG TỰ BỎ QUA QUẢNG CÁO");
            statusTitle.setTextColor(GREEN);
            statusSub.setText("Bấm nút xanh để TẮT");
            permissionBox.setVisibility(View.GONE);
        } else {
            color = GREY;
            bigButton.setText("✕\nĐANG TẮT");
            statusTitle.setText("ĐÃ TẠM DỪNG");
            statusTitle.setTextColor(Color.rgb(156, 163, 175));
            statusSub.setText("Bấm nút xám để BẬT lại");
            permissionBox.setVisibility(View.GONE);
        }

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(color);
        circle.setStroke(dp(6), Color.argb(90, 255, 255, 255));
        bigButton.setBackground(circle);
        bigButton.setElevation(on && granted ? dp(12) : dp(2));

        counter.setText("Đã tự bỏ qua " + n + " quảng cáo");
    }

    private void openAccessibility() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private boolean isServiceOn() {
        String me = new ComponentName(this, SkipAdService.class).flattenToString();
        String on = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        TextUtils.SimpleStringSplitter sp = new TextUtils.SimpleStringSplitter(':');
        sp.setString(on);
        while (sp.hasNext()) if (sp.next().equalsIgnoreCase(me)) return true;
        return false;
    }

    // --- tiện ích ---
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String s) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setAllCaps(false);
        btn.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(ORANGE);
        g.setCornerRadius(dp(12));
        btn.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        p.topMargin = dp(12);
        btn.setLayoutParams(p);
        return btn;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }
}
