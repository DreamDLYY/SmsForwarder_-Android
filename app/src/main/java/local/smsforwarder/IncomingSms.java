package local.smsforwarder;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Telephony;
import android.telephony.PhoneNumberUtils;
import android.telephony.SmsManager;
import android.telephony.SmsMessage;
import android.telephony.SubscriptionManager;
import android.util.Log;
import java.util.ArrayList;
import java.util.UUID;

public final class IncomingSms extends BroadcastReceiver {
    static final String TAG = "SmsForwarder";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }
        Log.i(TAG, "SMS broadcast received");
        SharedPreferences settings = context.getSharedPreferences(MainActivity.SETTINGS, Context.MODE_PRIVATE);
        if (!settings.getBoolean("enabled", false)) {
            Log.i(TAG, "Skipped: forwarding disabled");
            return;
        }
        String destination = settings.getString("destination", "");
        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (destination.isEmpty() || messages == null || messages.length == 0 || messages[0] == null) {
            Log.w(TAG, "Skipped: missing destination or SMS data");
            return;
        }
        String sender = messages[0].getOriginatingAddress();
        ArrayList<String> recipients = new ArrayList<>();
        for (String number : destination.split("\n")) {
            if (sender == null || !PhoneNumberUtils.compare(sender, number)) {
                recipients.add(number);
            }
        }
        if (recipients.isEmpty()) {
            Log.i(TAG, "Skipped: sender is the only destination");
            settings.edit().remove("job").putString("status", "已跳过接收号码发来的短信").apply();
            return;
        }

        StringBuilder body = new StringBuilder();
        for (SmsMessage message : messages) {
            if (message != null && message.getMessageBody() != null) {
                body.append(message.getMessageBody());
            }
        }
        if (body.length() == 0) {
            Log.w(TAG, "Skipped: empty SMS body");
            return;
        }

        try {
            SmsManager manager;
            if (Build.VERSION.SDK_INT >= 31) {
                int subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId();
                if (!SubscriptionManager.isValidSubscriptionId(subscriptionId)) {
                    Log.w(TAG, "Skipped: no default SMS SIM");
                    settings.edit().remove("job").putString("status", "请在系统设置中指定默认短信 SIM 卡").apply();
                    return;
                }
                manager = context.getSystemService(SmsManager.class).createForSubscriptionId(subscriptionId);
            } else {
                manager = SmsManager.getDefault();
            }
            ArrayList<String> parts = manager.divideMessage(body.toString());
            Log.i(TAG, "Sending: recipients=" + recipients.size() + ", partsPerRecipient=" + parts.size());
            String job = UUID.randomUUID().toString();
            settings.edit().putString("job", job).putInt("pending", parts.size() * recipients.size())
                .putBoolean("failed", false).putString("status", "正在发送").apply();
            int receiptIndex = 0;
            for (String recipient : recipients) {
                ArrayList<PendingIntent> receipts = new ArrayList<>();
                try {
                    for (int index = 0; index < parts.size(); index++) {
                        Intent receipt = new Intent(context, SendResult.class)
                            .setData(Uri.parse("smsforwarder://sent/" + job + "/" + receiptIndex++))
                            .putExtra("job", job);
                        receipts.add(PendingIntent.getBroadcast(context, 0, receipt,
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
                    }
                    if (parts.size() == 1) {
                        manager.sendTextMessage(recipient, null, parts.get(0), receipts.get(0), null);
                    } else {
                        manager.sendMultipartTextMessage(recipient, null, parts, receipts, null);
                    }
                } catch (RuntimeException exception) {
                    Log.w(TAG, "Send request failed: " + exception.getClass().getSimpleName());
                    for (PendingIntent receipt : receipts) {
                        receipt.cancel();
                    }
                    SendResult.record(settings, job, parts.size(), false);
                }
            }
        } catch (RuntimeException exception) {
            Log.w(TAG, "SMS setup failed: " + exception.getClass().getSimpleName());
            settings.edit().remove("job").putString("status", "无法发送，请检查短信权限与 SIM 卡").apply();
        }
    }
}
