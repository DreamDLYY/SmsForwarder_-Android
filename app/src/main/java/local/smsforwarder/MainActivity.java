package local.smsforwarder;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.LinkedHashSet;

public final class MainActivity extends Activity {
    static final String SETTINGS = "forwarding";
    private static final String[] SMS_PERMISSIONS = {
        Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS
    };
    private SharedPreferences settings;
    private EditText destination;
    private Button toggle;
    private TextView status;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
        (preferences, key) -> refresh();

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences(SETTINGS, MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding, padding, padding);
        scroll.addView(form);

        TextView heading = new TextView(this);
        heading.setText("短信转发");
        heading.setTextSize(30);
        form.addView(heading);

        destination = new EditText(this);
        destination.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        destination.setMinLines(2);
        destination.setHint("接收号码，用逗号或换行分隔");
        destination.setText(settings.getString("destination", ""));
        form.addView(destination);

        toggle = new Button(this);
        toggle.setOnClickListener(this::toggleForwarding);
        form.addView(toggle);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, padding, 0, padding);
        form.addView(status);

        TextView explanation = new TextView(this);
        explanation.setText("开启后，新收到的短信正文会通过本机 SIM 卡分别发送到填写的号码，可能产生短信费用。请确认所有接收人都可以接收这些内容。");
        form.addView(explanation);
        setContentView(scroll);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        settings.registerOnSharedPreferenceChangeListener(listener);
        refresh();
    }

    @Override
    protected void onPause() {
        settings.unregisterOnSharedPreferenceChangeListener(listener);
        super.onPause();
    }

    private boolean hasSmsPermissions() {
        for (String permission : SMS_PERMISSIONS) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    private void toggleForwarding(View view) {
        if (settings.getBoolean("enabled", false) && hasSmsPermissions()) {
            settings.edit().putBoolean("enabled", false).apply();
            return;
        }
        LinkedHashSet<String> numbers = new LinkedHashSet<>();
        for (String entry : destination.getText().toString().trim().split("[,，\\r\\n]+")) {
            String number = entry.replaceAll("[ ()-]", "");
            if (!number.isEmpty() && !number.matches("[+]?[0-9]{6,15}")) {
                destination.setError("请检查号码，用逗号或换行分隔");
                return;
            }
            if (!number.isEmpty()) {
                numbers.add(number);
            }
        }
        if (numbers.isEmpty()) {
            destination.setError("请至少输入一个手机号");
            return;
        }
        String normalized = android.text.TextUtils.join("\n", numbers);
        destination.setText(normalized);
        settings.edit().putString("destination", normalized).putBoolean("enabled", false).apply();
        if (hasSmsPermissions()) {
            settings.edit().putBoolean("enabled", true).apply();
        } else {
            requestPermissions(SMS_PERMISSIONS, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 1 && results.length > 0) {
            boolean granted = hasSmsPermissions();
            settings.edit().putBoolean("enabled", granted).apply();
            if (!granted) {
                destination.setError("请在系统设置中允许接收和发送短信");
            }
        }
    }

    private void refresh() {
        boolean enabled = settings.getBoolean("enabled", false) && hasSmsPermissions();
        destination.setEnabled(!enabled);
        toggle.setText(enabled ? "停止转发" : "开启转发");
        status.setText((enabled ? "转发已开启" : "转发已关闭")
            + "\n最近一次：" + settings.getString("status", "暂无记录"));
    }
}
