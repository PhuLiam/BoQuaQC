package vn.ngoc.boquaqc;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Màn hình duy nhất: báo trạng thái + nút mở cài đặt Trợ năng. */
public class MainActivity extends Activity {

    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(60, 60, 60, 60);

        TextView title = new TextView(this);
        title.setText("Bỏ Qua QC");
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);

        status = new TextView(this);
        status.setTextSize(17);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 40, 0, 40);

        Button open = new Button(this);
        open.setText("Mở cài đặt Trợ năng");
        open.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        TextView guide = new TextView(this);
        guide.setTextSize(14);
        guide.setPadding(0, 40, 0, 0);
        guide.setText("Cách bật: bấm nút trên → Ứng dụng đã cài đặt (hoặc Dịch vụ đã tải xuống) → "
                + "Bỏ Qua QC → Bật.\n\nSau đó cứ mở YouTube như bình thường, app sẽ tự bấm "
                + "\"Bỏ qua\" mỗi khi nút này hiện ra. Quảng cáo không có nút Bỏ qua thì app không bỏ qua được.");

        box.addView(title);
        box.addView(status);
        box.addView(open);
        box.addView(guide);
        setContentView(box);
    }

    @Override
    protected void onResume() {
        super.onResume();
        int n = getSharedPreferences("stats", MODE_PRIVATE).getInt("skipped", 0);
        if (isServiceOn()) {
            status.setText("✅ Đang BẬT\nĐã tự bỏ qua " + n + " quảng cáo");
            status.setTextColor(Color.rgb(20, 140, 60));
        } else {
            status.setText("⛔ Đang TẮT – hãy bật trong Trợ năng");
            status.setTextColor(Color.rgb(200, 40, 40));
        }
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
}
