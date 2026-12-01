package com.inhouse.whatsapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ChatNotifications extends NotificationListenerService {
    private static final String CHANNEL = "chat_mirrors";
    private final Map<String, String> lastMessage = new LinkedHashMap<>();

    static boolean enabled(Context context) {
        return context.getSharedPreferences("privacy", MODE_PRIVATE).getBoolean("mirror", false);
    }

    @Override public void onNotificationPosted(StatusBarNotification posted) {
        Provider provider = Provider.forPackage(posted.getPackageName());
        if (provider == null || !enabled(this)) return;
        Notification original = posted.getNotification();
        if ((original.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT)) != 0) return;
        Bundle extras = original.extras;
        if (extras == null || (!Notification.CATEGORY_MESSAGE.equals(original.category)
                && extras.getParcelableArray(Notification.EXTRA_MESSAGES) == null)) return;

        CharSequence title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
        if (TextUtils.isEmpty(title)) title = extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence preview = null;
        if (getSharedPreferences("privacy", MODE_PRIVATE).getBoolean("previews", false)) {
            preview = extras.getCharSequence(Notification.EXTRA_TEXT);
        }
        // Only transient comparison data is kept. No notification text is persisted or sent.
        String fingerprint = title + "|" + extras.getCharSequence(Notification.EXTRA_TEXT) + "|" + original.when;
        if (fingerprint.equals(lastMessage.put(posted.getKey(), fingerprint))) return;
        if (lastMessage.size() > 200) lastMessage.remove(lastMessage.keySet().iterator().next());

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Chats de WhatsApp y Telegram",
            NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(this, NotificationActivity.class).setData(
            Uri.parse("inhouse-whatsapp://notification/" + provider.name())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent target = PendingIntent.getActivity(this, provider.ordinal(), open,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification copy = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.notice_icon)
            .setContentTitle(TextUtils.isEmpty(title) ? provider.label : title)
            .setSubText(provider.label)
            .setContentText(TextUtils.isEmpty(preview) ? "Nuevo mensaje" : preview)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentIntent(target)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build();
        manager.notify(posted.getKey(), 172, copy);
    }

    @Override public void onNotificationRemoved(StatusBarNotification posted) {
        if (Provider.forPackage(posted.getPackageName()) == null) return;
        lastMessage.remove(posted.getKey());
        getSystemService(NotificationManager.class).cancel(posted.getKey(), 172);
    }

    @Override public void onListenerDisconnected() {
        lastMessage.clear();
    }
}
