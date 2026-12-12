package local.smsforwarder;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public final class SendResult extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences settings = context.getSharedPreferences(MainActivity.SETTINGS, Context.MODE_PRIVATE);
        String job = intent.getStringExtra("job");
        if (job == null || !job.equals(settings.getString("job", null))) {
            return;
        }
        int remaining = settings.getInt("pending", 0) - 1;
        boolean failed = settings.getBoolean("failed", false) || getResultCode() != Activity.RESULT_OK;
        SharedPreferences.Editor update = settings.edit().putInt("pending", remaining)
            .putBoolean("failed", failed);
        if (remaining == 0) {
            update.remove("job").putString("status", failed ? "发送失败（可能有部分短信已发出）" : "已发送");
        }
        update.apply();
    }
}
