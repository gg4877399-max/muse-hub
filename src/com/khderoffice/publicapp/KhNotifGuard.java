package com.khderoffice.publicapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

/** v1.3.0 حارس إشعارات النسخ، متل مكتب خضر الخاص تماماً:
 *  إشعار النسخة بيوصل عبر FCM برا VPN وبيفتح النسخة من برا
 *  بوابة Muse Hub، وهاد تسريب موقع. الحارس بيلغي إشعارات
 *  النسخ فوراً إذا VPN فاصل وبيخليها بس وVPN شغال، وبيحفظ
 *  العدد بس بلا محتوى حتى يرجع VPN. بيحتاج المستخدم يفعّله
 *  مرة وحدة من إعدادات الوصول للإشعارات. */
public class KhNotifGuard extends NotificationListenerService {
    boolean isClonePkg(String pkg) {
        if (pkg == null) return false;
        try {
            SharedPreferences sp = getSharedPreferences("public", MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString("clones", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m != null && pkg.equals(m.optString("clonePkg")))
                    return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    boolean vpnUp() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                if (caps != null && caps.hasTransport(
                        NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn != null && isClonePkg(sbn.getPackageName()) && !vpnUp()) {
                SharedPreferences sp =
                        getSharedPreferences("khnotif", MODE_PRIVATE);
                sp.edit().putInt("held", sp.getInt("held", 0) + 1).apply();
                cancelNotification(sbn.getKey());
            }
        } catch (Throwable ignored) { }
    }

    @Override public void onListenerConnected() {
        try {
            if (vpnUp()) return;
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) for (StatusBarNotification sbn : active)
                if (isClonePkg(sbn.getPackageName()))
                    cancelNotification(sbn.getKey());
        } catch (Throwable ignored) { }
    }
}
