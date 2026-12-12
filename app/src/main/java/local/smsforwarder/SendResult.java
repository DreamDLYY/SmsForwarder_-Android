package local.smsforwarder;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

public final class SendResult extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences settings = context.getSharedPreferences(MainActivity.SETTINGS, Context.MODE_PRIVATE);
        int result = getResultCode();
        Log.i(IncomingSms.TAG, "SMS send result=" + result);
        record(settings, intent.getStringExtra("job"), 1, result == Activity.RESULT_OK);
    }

    static void record(SharedPreferences settings, String job, int count, boolean success) {
        if (job == null || !job.equals(settings.getString("job", null))) {
            return;
        }
        int remaining = settings.getInt("pending", 0) - count;
        boolean failed = settings.getBoolean("failed", false) || !success;
        SharedPreferences.Editor update = settings.edit().putInt("pending", remaining)
            .putBoolean("failed", failed);
        if (remaining == 0) {
            update.remove("job").putString("status", failed ? "部分或全部发送失败" : "已发送给所有目标号码");
        }
        update.apply();
    }
}
