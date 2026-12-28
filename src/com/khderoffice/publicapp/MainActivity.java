package com.khderoffice.publicapp;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TimeZone;
import java.util.zip.GZIPInputStream;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Muse Hub 1.3.1 — نسخة النشر للعامة، بأمان مكتب خضر الخاص نفسه.
 * الشكل والنظام متل مكتب خضر الأساسي تماماً: نيومورفيك ناعم،
 * بطاقات بارزة، شريط سفلي عائم، حوارات وحركات ناعمة، و٤ ثيمات بس.
 * استنساخ أيقوني + VPN WireGuard بإعداد المستخدم نفسه + تزييف منطقة
 * America/New_York جوّا النسخ + بريد مؤقت + رقم مؤقت.
 * بلا متصفح وبلا أغاني وبلا أي مفاتيح أو حسابات خاصة مضمّنة:
 * إعداد VPN بيستورده كل مستخدم وبيتخزن مشفر على جهازه، ومفتاح
 * توقيع النسخ المستنسخة بينعمل على جهازه هو.
 */
public class MainActivity extends Activity {
    // ٤ ثيمات بس، لوحاتها من مكتب خضر الأساسي حرفياً.
    // palette: bg1, bg2, card, text, muted, accent, accent2
    static final int[][] PALETTES = {
            {0xF6E8E4, 0xEFD9E8, 0xFFF7F2, 0x3A2233, 0x7A5A6E, 0xC2417A, 0x8B5CF6}, // فجر خضر
            {0xE2E7F2, 0xD8DEEC, 0xEEF1F8, 0x1D2340, 0x46527A, 0x4F46E5, 0x7C6CF0}, // تقويم ناعم
            {0x20242F, 0x1A1E28, 0x2A2F3D, 0xF2F4FA, 0xB4BCD2, 0x9A86FF, 0xB79CFF}, // ناعم ليلي
            {0x1B1030, 0x120A24, 0x2A1B4A, 0xF6F0FF, 0xC4B2E8, 0x8B5CF6, 0xEC4899}, // ليل خضر البنفسجي
    };
    static final String[] PALETTE_NAMES = {
            "فجر خضر", "تقويم ناعم", "ناعم ليلي", "ليل خضر البنفسجي"};
    // خلفية كل ثيم من خلفيات الأساسي الجاهزة: 3 ألوان تدرج + توهج
    static final int[][] THEME_WALLPAPERS = {
            {0xFBD9C2, 0xF6C6D9, 0xDCC7F2, 0xF59E6C}, // غروب الشام
            {0xDCE9F7, 0xEAF1FB, 0xF3EAF8, 0x7FB2E5}, // سماء هادية
            {0x2A1E4A, 0x1E1B3A, 0x3B2A5E, 0xA78BFA}, // ليل بنفسجي
            {0x2A1E4A, 0x1E1B3A, 0x3B2A5E, 0xA78BFA}, // ليل بنفسجي
    };
    // ألوان حية من الثيم المفعّل فعلياً (بتتحدث مع كل تبديل ثيم)
    static int BG, CARD, CARD2, TXT, MUT, ACC;
    static final int OK = 0xFF0E9F6E, BAD = 0xFFD64545;
    static final int REQ_VPN = 41, REQ_CONF = 42;
    // قناة تحديث Muse Hub العامة بس — منفصلة عن أي نسخة خاصة
    static final String UPDATE_MANIFEST_URL =
            "https://khder-office-updates.gg4877399.workers.dev/muse-hub-manifest.json";
    static final String UPDATE_HOST = "khder-office-updates.gg4877399.workers.dev";

    SharedPreferences prefs;
    LinearLayout content, tabBar;
    int theme = 0, prevTab = 0;
    boolean animations = true;
    TextView statusStrip, cloneStatus, updateStatus;
    int tab = 0; // 0 clone, 1 vpn, 2 mail, 3 number, 4 settings(+update)
    volatile boolean updateBusy = false;
    Typeface font, fontBold, fontBlack;

    GoBackend vpnBackend;
    Tunnel vpnTunnel;
    volatile String vpnState = "down";
    volatile boolean vpnManualOff = false, vpnReconnecting = false;
    volatile boolean ownTunnelUp = false;
    final Object vpnLock = new Object();
    volatile boolean vpnConnecting = false;
    volatile long vpnLastAttemptAt = 0;
    volatile int vpnFailCount = 0;
    volatile String vpnLastError = "";
    volatile long lastVpnRefreshAt = 0, lastVpnDropAt = 0;
    String pendingGatePkg = null, pendingGateLabel = null;
    volatile long pendingGateAt = 0;
    String lastCloneLaunchPkg = null;
    volatile long lastCloneLaunchAt = 0;
    long vpnCheckAt = 0; boolean vpnCheckVal = false;
    String lastCountry = "", lastCountryName = "", lastIp = "";
    long lastCountryAt = 0;

    volatile boolean mailPolling = false;
    volatile int mailGen = 0;
    String lastMailCode = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("public", MODE_PRIVATE);
        // v1.3.0 الحماية إلزامية متل الخاصة: ما عاد في مفتاح إطفاء
        // للبوابة ولا لتزييف المنطقة، وأي إطفاء قديم بينلغى.
        prefs.edit().putBoolean("gateOn", true)
                .putBoolean("tzWrap", true).apply();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                "android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("notifPermAsked", false)) {
            prefs.edit().putBoolean("notifPermAsked", true).apply();
            try { requestPermissions(new String[]{
                    "android.permission.POST_NOTIFICATIONS"}, 43); }
            catch (Throwable ignored) { }
        }
        theme = Math.max(0, Math.min(PALETTES.length - 1, prefs.getInt("theme", 0)));
        applyThemeColors();
        try {
            font = Typeface.createFromAsset(getAssets(), "fonts/Tajawal-Regular.ttf");
            fontBold = Typeface.createFromAsset(getAssets(), "fonts/Tajawal-Bold.ttf");
            fontBlack = Typeface.createFromAsset(getAssets(), "fonts/Tajawal-ExtraBold.ttf");
        } catch (Throwable e) {
            font = Typeface.DEFAULT; fontBold = Typeface.DEFAULT_BOLD;
            fontBlack = Typeface.DEFAULT_BOLD;
        }
        if (getIntent() != null && "com.khderoffice.publicapp.INSTALL_STATUS"
                .equals(getIntent().getAction())) handleInstallStatus(getIntent());
        buildShell();
        showTab(0);
        startWatchdog();
        if (prefs.getBoolean("vpnAuto", false) && vpnEncFile().exists()
                && VpnService.prepare(this) == null) vpnSetState(true, true);
        maybeAutoCheckUpdate();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i != null && "com.khderoffice.publicapp.INSTALL_STATUS".equals(i.getAction()))
            handleInstallStatus(i);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VPN) {
            if (res == RESULT_OK) vpnSetState(true, false);
            else toast("ما انسمح VPN، فما اشتغل");
        } else if (req == REQ_CONF && res == RESULT_OK && data != null
                && data.getData() != null) {
            final Uri uri = data.getData();
            new Thread(() -> {
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while (in != null && (n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    if (in != null) in.close();
                    saveVpnConfig(new String(bos.toByteArray(), StandardCharsets.UTF_8),
                            "WireGuard");
                    runOnUiThread(() -> { toast("انحفظ إعداد VPN مشفر ✅ عم نتصل..."); showTab(1); if (ownTunnelUp) reconnectVpnForGate(); else connectVpn(); });
                } catch (Exception e) {
                    runOnUiThread(() -> toast("فشل استيراد الإعداد: " + e.getMessage()));
                }
            }).start();
        }
    }

    void handleInstallStatus(Intent i) {
        boolean isUpdate = i.getData() != null
                && String.valueOf(i.getData()).contains("/update/");
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(confirm); } catch (Throwable ignored) { }
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            toast(isUpdate ? "انثبت تحديث Muse Hub ✅" : "انثبتت النسخة التانية ✅");
            if (tab == 0) showTab(0);
            if (isUpdate && tab == 4) showTab(4);
        } else if (status != -999) {
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            toast((isUpdate ? "ما انثبت التحديث" : "ما انثبتت النسخة")
                    + (msg == null ? "" : ": " + msg));
        }
    }

    // ---------- واجهة: نظام مكتب خضر الأساسي نفسه ----------
    boolean ar() { return true; }
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    int clampTheme(int t) { return Math.max(0, Math.min(PALETTES.length - 1, t)); }
    int col(int idx) { return 0xFF000000 | PALETTES[clampTheme(theme)][idx]; }
    int accent2() { return 0xFF000000 | PALETTES[clampTheme(theme)][6]; }
    void applyThemeColors() {
        BG = col(0); CARD = col(2); TXT = col(3); MUT = col(4); ACC = col(5);
        CARD2 = softTint();
    }
    int blend(int c1, int c2, float ratio) {
        int r = (int) (Color.red(c1) * (1 - ratio) + Color.red(c2) * ratio);
        int g = (int) (Color.green(c1) * (1 - ratio) + Color.green(c2) * ratio);
        int b = (int) (Color.blue(c1) * (1 - ratio) + Color.blue(c2) * ratio);
        return Color.rgb(r, g, b);
    }
    boolean darkBase() {
        int c = col(3);
        return (0.299 * Color.red(c) + 0.587 * Color.green(c)
                + 0.114 * Color.blue(c)) > 150;
    }
    int softTint() { return blend(col(2), col(5), darkBase() ? 0.22f : 0.10f); }
    int onAccent() {
        int c = col(5);
        double lum = 0.299 * Color.red(c) + 0.587 * Color.green(c)
                + 0.114 * Color.blue(c);
        return lum > 165 ? 0xFF2A1A1E : Color.WHITE;
    }
    void haptic(View v) {
        if (!animations || v == null) return;
        try { v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP); }
        catch (Throwable ignored) { }
    }

    GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }

    // نيومورفيك متل الأساسي: سطح واحد، ظل غامق تحت-يمين وفاتح فوق-يسار
    int neuSurface() { return col(2); }
    GradientDrawable neuLayer(int r, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }
    android.graphics.drawable.Drawable neuBg(int radiusDp, boolean pressed) {
        boolean dark = darkBase();
        int surface = neuSurface();
        int r = dp(Math.min(radiusDp, 40));
        if (pressed) {
            GradientDrawable base = new GradientDrawable();
            base.setColor(blend(surface, dark ? Color.WHITE : Color.BLACK, 0.03f));
            base.setCornerRadius(r);
            GradientDrawable innerDark = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.argb(dark ? 120 : 34, 40, 52, 70),
                            Color.argb(0, 40, 52, 70)});
            innerDark.setCornerRadius(r);
            GradientDrawable innerLight = new GradientDrawable(
                    GradientDrawable.Orientation.BR_TL,
                    new int[]{Color.argb(dark ? 46 : 150, 255, 255, 255),
                            Color.argb(0, 255, 255, 255)});
            innerLight.setCornerRadius(r);
            android.graphics.drawable.LayerDrawable layers =
                    new android.graphics.drawable.LayerDrawable(
                            new android.graphics.drawable.Drawable[]{
                                    base, innerDark, innerLight});
            layers.setLayerInset(1, 0, 0, dp(14), dp(14));
            layers.setLayerInset(2, dp(14), dp(14), 0, 0);
            return layers;
        }
        int S = 6;
        GradientDrawable darkFar = neuLayer(r, Color.argb(dark ? 70 : 24, 40, 48, 70));
        GradientDrawable darkNear = neuLayer(r, Color.argb(dark ? 110 : 40, 40, 48, 70));
        GradientDrawable lightFar = neuLayer(r, Color.argb(dark ? 10 : 80, 255, 255, 255));
        GradientDrawable lightNear = neuLayer(r, Color.argb(dark ? 16 : 110, 255, 255, 255));
        GradientDrawable face = new GradientDrawable();
        face.setColor(surface);
        face.setCornerRadius(r);
        face.setStroke(Math.max(1, dp(1)), Color.argb(dark ? 22 : 45, 255, 255, 255));
        android.graphics.drawable.LayerDrawable layers =
                new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{
                                darkFar, darkNear, lightFar, lightNear, face});
        layers.setLayerInset(0, dp(S + 5), dp(S + 5), dp(S - 5), dp(S - 5));
        layers.setLayerInset(1, dp(S + 2), dp(S + 2), dp(S - 2), dp(S - 2));
        layers.setLayerInset(2, dp(S - 5), dp(S - 5), dp(S + 5), dp(S + 5));
        layers.setLayerInset(3, dp(S - 2), dp(S - 2), dp(S + 2), dp(S + 2));
        layers.setLayerInset(4, dp(S), dp(S), dp(S), dp(S));
        return layers;
    }
    android.graphics.drawable.Drawable softBg(int radiusDp) {
        return neuBg(radiusDp, false);
    }
    GradientDrawable accentBg(int radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{blend(col(5), Color.BLACK, 0.12f), col(5),
                        blend(col(5), accent2(), 0.65f)});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }
    GradientDrawable bgGradient() {
        int[] w = THEME_WALLPAPERS[clampTheme(theme)];
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF000000 | w[0], 0xFF000000 | w[1], 0xFF000000 | w[2]});
        g.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return g;
    }

    TextView text(String s, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(bold ? fontBold : font);
        v.setGravity(Gravity.RIGHT);
        v.setLineSpacing(dp(2), 1.1f);
        return v;
    }

    Button button(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(fontBold);
        b.setMinHeight(dp(58));
        if (primary) {
            b.setBackground(accentBg(22));
            b.setTextColor(onAccent());
            b.setElevation(dp(6));
        } else {
            b.setBackground(softBg(22));
            b.setTextColor(col(3));
            b.setElevation(dp(1));
        }
        b.setPadding(dp(18), dp(13), dp(18), dp(13));
        b.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                haptic(v);
                if (!primary) v.setBackground(neuBg(22, true));
                if (animations)
                    v.animate().scaleX(0.98f).scaleY(0.98f).setDuration(90).start();
            } else if (e.getAction() == MotionEvent.ACTION_UP
                    || e.getAction() == MotionEvent.ACTION_CANCEL) {
                if (!primary) v.setBackground(softBg(22));
                if (animations)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
            }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, dp(4));
        b.setLayoutParams(lp);
        return b;
    }

    LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(softBg(32));
        l.setElevation(dp(1));
        l.setPadding(dp(24), dp(22), dp(24), dp(22));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(14));
        l.setLayoutParams(lp);
        content.addView(l);
        return l;
    }

    // حقل إدخال مضغوط لجوا متل حقول الأساسي
    EditText input(String hint) {
        EditText in = new EditText(this);
        in.setHint(hint);
        in.setTextColor(col(3));
        in.setHintTextColor(col(4));
        in.setTypeface(font);
        in.setTextSize(15);
        in.setGravity(Gravity.RIGHT);
        in.setBackground(neuBg(22, true));
        in.setPadding(dp(20), dp(14), dp(20), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        in.setLayoutParams(lp);
        return in;
    }

    void pressAnim(View v) {
        v.setOnTouchListener((view, e) -> {
            if (!animations) return false;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                haptic(view);
                view.animate().scaleX(0.955f).scaleY(0.955f).setDuration(90).start();
            } else if (e.getAction() == MotionEvent.ACTION_UP
                    || e.getAction() == MotionEvent.ACTION_CANCEL)
                view.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2.2f))
                        .setDuration(220).start();
            return false;
        });
    }

    void animateContent() {
        if (!animations || content == null) return;
        int dir = tab >= prevTab ? -1 : 1; // RTL
        content.setAlpha(0f);
        content.setTranslationX(dp(26) * dir);
        content.animate().alpha(1f).translationX(0)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f))
                .setDuration(300).start();
        int n = Math.min(content.getChildCount(), 10);
        for (int i = 0; i < n; i++) {
            View child = content.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(22));
            child.setScaleX(0.965f); child.setScaleY(0.965f);
            child.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f))
                    .setStartDelay(i * 34L).setDuration(320).start();
        }
    }

    // ترويسة الشاشة متل الأساسي: شارة + عنوان كبير + وصف + خط ملوّن
    void header(String title, String sub) {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(softBg(34));
        hero.setElevation(dp(1));
        hero.setPadding(dp(24), dp(22), dp(24), dp(20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(16));
        hero.setLayoutParams(lp);
        TextView badge = text("Muse Hub", 12, col(5), true);
        badge.setGravity(Gravity.RIGHT);
        hero.addView(badge);
        TextView h = text(title, 32, col(3), true);
        if (fontBlack != null) h.setTypeface(fontBlack);
        h.setPadding(0, dp(5), 0, 0);
        hero.addView(h);
        if (sub != null && !sub.isEmpty()) {
            TextView sv = text(sub, 13, col(4), false);
            sv.setPadding(0, dp(5), 0, 0);
            hero.addView(sv);
        }
        View line = new View(this);
        GradientDrawable lg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{col(5), accent2()});
        lg.setCornerRadius(dp(3));
        line.setBackground(lg);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(dp(56), dp(5));
        llp.setMargins(0, dp(13), 0, 0);
        llp.gravity = Gravity.RIGHT;
        line.setLayoutParams(llp);
        hero.addView(line);
        statusStrip = text("", 13, col(4), true);
        statusStrip.setPadding(0, dp(12), 0, 0);
        hero.addView(statusStrip);
        content.addView(hero);
        refreshStrip();
    }

    // توست بهوية التصميم متل الأساسي
    private Toast prettyToast;
    void toast(String s) {
        try {
            if (prettyToast != null) prettyToast.cancel();
            TextView tv = new TextView(this);
            tv.setText(s);
            tv.setTextSize(15);
            tv.setTextColor(onAccent());
            tv.setTypeface(fontBold);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(22), dp(13), dp(22), dp(13));
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{col(5), accent2()});
            bg.setCornerRadius(dp(999));
            bg.setStroke(dp(1), Color.argb(90, 255, 255, 255));
            tv.setBackground(bg);
            tv.setElevation(dp(10));
            prettyToast = new Toast(this);
            prettyToast.setDuration(Toast.LENGTH_SHORT);
            prettyToast.setView(tv);
            prettyToast.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, dp(110));
            prettyToast.show();
        } catch (Throwable ignored) {
            try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
            catch (Throwable ignored2) { }
        }
    }

    void copy(String label, String value) {
        if (value == null || value.isEmpty()) { toast("ما في شي للنسخ لسا"); return; }
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, value));
        toast("اننسخ ✅ " + value);
    }

    String nyTime() {
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("America/New_York"));
        return f.format(new Date());
    }

    void refreshStrip() {
        if (statusStrip == null) return;
        boolean up = isVpnConnected();
        statusStrip.setText((up ? "🟢 VPN متصل" : "🔴 VPN فاصل")
                + (lastCountry.isEmpty() ? "" : " · الدولة: " + lastCountryName
                        + " (" + lastCountry + ")")
                + "\n🕐 نيويورك " + nyTime() + " · المنطقة المزيفة America/New_York");
        statusStrip.setTextColor(col(4));
    }

    void buildShell() {
        applyThemeColors();
        FrameLayout root = new FrameLayout(this);
        root.setBackground(bgGradient());
        // طبقة مواءمة بلون الثيم فوق الخلفية حتى النص يضل واضح
        View harmonize = new View(this);
        int base = col(0);
        harmonize.setBackgroundColor(Color.argb(darkBase() ? 150 : 64,
                Color.red(base), Color.green(base), Color.blue(base)));
        root.addView(harmonize, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // توهجات ناعمة بلون الخلفية ورا البطاقات، متل الأساسي
        int glow = 0xFF000000 | THEME_WALLPAPERS[clampTheme(theme)][3];
        int[][] orbs = {{58, -150, 400}, {42, 260, 340}, {34, 620, 300}, {26, 980, 260}};
        int[] orbColors = {glow, accent2(), glow, col(5)};
        for (int i = 0; i < orbs.length; i++) {
            View orb = new View(this);
            GradientDrawable og = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{Color.argb(orbs[i][0], Color.red(orbColors[i]),
                            Color.green(orbColors[i]), Color.blue(orbColors[i])),
                            Color.argb(8, Color.red(orbColors[i]),
                                    Color.green(orbColors[i]), Color.blue(orbColors[i]))});
            og.setShape(GradientDrawable.OVAL);
            orb.setBackground(og);
            FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(
                    dp(orbs[i][2]), dp(orbs[i][2]));
            olp.setMargins(dp(i % 2 == 0 ? 180 : -130), dp(orbs[i][1]), 0, 0);
            orb.setLayoutParams(olp);
            root.addView(orb);
            View ring = new View(this);
            GradientDrawable rg = new GradientDrawable();
            rg.setShape(GradientDrawable.OVAL);
            rg.setColor(Color.TRANSPARENT);
            rg.setStroke(dp(1), Color.argb(52, Color.red(orbColors[i]),
                    Color.green(orbColors[i]), Color.blue(orbColors[i])));
            ring.setBackground(rg);
            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(
                    dp(orbs[i][2] + 90), dp(orbs[i][2] + 90));
            rlp.setMargins(dp(i % 2 == 0 ? 135 : -175), dp(orbs[i][1] - 45), 0, 0);
            ring.setLayoutParams(rlp);
            root.addView(ring);
        }
        try {
            getWindow().setStatusBarColor(col(0));
            getWindow().setNavigationBarColor(col(1));
            getWindow().getDecorView().setSystemUiVisibility(darkBase() ? 0
                    : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } catch (Throwable ignored) { }

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        main.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(16), dp(18), dp(24));
        scroll.addView(content);
        main.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackground(softBg(34));
        tabBar.setElevation(dp(2));
        tabBar.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabLp.setMargins(dp(14), dp(6), dp(14), dp(12));
        main.addView(tabBar, tabLp);

        root.addView(main, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        buildTabBar();
    }

    void buildTabBar() {
        if (tabBar == null) return;
        tabBar.removeAllViews();
        String[] icons = {"clone", "vpn", "mail", "phone", "settings"};
        String[] labels = {"الاستنساخ", "VPN", "البريد", "الرقم", "الإعدادات"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean selected = tab == idx;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2), dp(7), dp(2), dp(6));
            if (selected) {
                item.setBackground(accentBg(24));
                item.setElevation(dp(3));
            }
            AppIconView icon = new AppIconView(this, icons[i]);
            icon.setSoft(selected ? onAccent() : col(4),
                    selected ? Color.argb(46, 255, 255, 255) : Color.TRANSPARENT);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(32), dp(32));
            ilp.gravity = Gravity.CENTER_HORIZONTAL;
            icon.setLayoutParams(ilp);
            TextView lab = new TextView(this);
            lab.setText(labels[i]);
            lab.setTextSize(11);
            lab.setGravity(Gravity.CENTER);
            lab.setTextColor(selected ? onAccent() : col(4));
            lab.setTypeface(selected ? fontBold : font);
            item.addView(icon);
            item.addView(lab);
            if (selected && animations) {
                item.setScaleX(0.92f);
                item.setScaleY(0.92f);
                item.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
            }
            item.setOnClickListener(v -> { haptic(v); showTab(idx); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            tabBar.addView(item, lp);
        }
    }

    void showTab(int idx) {
        prevTab = tab;
        tab = idx;
        mailPolling = false; mailGen++;
        buildTabBar();
        content.removeAllViews();
        if (idx == 0) {
            header("استنساخ التطبيقات", "نسخة تانية من أي تطبيق، بحساب وبيانات لحالها");
            showClone();
        } else if (idx == 1) {
            header("VPN وتزييف المنطقة", "نفق كامل ووقت نيويورك جوّا النسخ");
            showVpn();
        } else if (idx == 2) {
            header("بريد مؤقت", "صندوق سريع والكود بيبين كبير وبيننسخ بضغطة");
            showMail();
        } else if (idx == 3) {
            header("رقم مؤقت", "أرقام عامة لاستقبال SMS جوّا التطبيق");
            showNumber();
        } else {
            header("الإعدادات", "مظهر وتحديث Muse Hub");
            showSettings();
        }
        animateContent();
    }

    // الإعدادات متل الأساسي: ألوان التصميم (٤ ثيمات بس، معاينة هاتف
    // مصغرة وبتتطبق فوراً على كل الشاشات وينحفظ الاختيار) + التحديث
    void showSettings() {
        LinearLayout colorCard = card();
        colorCard.addView(text("ألوان التصميم", 17, TXT, true));
        colorCard.addView(text(
                "٤ ثيمات ناعمة مختارة بشكلها. كبس المعاينة وبيتطبق فوراً على كل الشاشات وينحفظ.",
                12, MUT, false));
        LinearLayout pRow = null;
        for (int idx = 0; idx < PALETTES.length; idx++) {
            final int tIdx = idx;
            if (idx % 2 == 0) {
                pRow = new LinearLayout(this);
                pRow.setOrientation(LinearLayout.HORIZONTAL);
                colorCard.addView(pRow);
            }
            boolean chosen = theme == idx;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable itemBg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF000000 | PALETTES[idx][0],
                            0xFF000000 | PALETTES[idx][1]});
            itemBg.setCornerRadius(dp(24));
            itemBg.setStroke(dp(chosen ? 3 : 1),
                    chosen ? (0xFF000000 | PALETTES[idx][5])
                            : Color.argb(90, 128, 128, 128));
            item.setBackground(itemBg);
            LinearLayout mini = new LinearLayout(this);
            mini.setOrientation(LinearLayout.VERTICAL);
            mini.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable miniBg = new GradientDrawable();
            miniBg.setColor(0xFF000000 | PALETTES[idx][2]);
            miniBg.setCornerRadius(dp(16));
            mini.setBackground(miniBg);
            View line1 = new View(this);
            GradientDrawable l1 = new GradientDrawable();
            l1.setColor(0xFF000000 | PALETTES[idx][3]); l1.setCornerRadius(dp(99));
            line1.setBackground(l1);
            mini.addView(line1, new LinearLayout.LayoutParams(dp(64), dp(8)));
            View line2 = new View(this);
            GradientDrawable l2 = new GradientDrawable();
            l2.setColor(0xFF000000 | PALETTES[idx][4]); l2.setCornerRadius(dp(99));
            line2.setBackground(l2);
            LinearLayout.LayoutParams l2lp = new LinearLayout.LayoutParams(dp(44), dp(6));
            l2lp.setMargins(0, dp(6), 0, dp(10));
            mini.addView(line2, l2lp);
            View pill = new View(this);
            GradientDrawable pg = new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xFF000000 | PALETTES[idx][5],
                            0xFF000000 | PALETTES[idx][6]});
            pg.setCornerRadius(dp(99));
            pill.setBackground(pg);
            mini.addView(pill, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(18)));
            item.addView(mini);
            TextView lab = text((chosen ? "✓ " : "") + PALETTE_NAMES[idx], 14,
                    0xFF000000 | PALETTES[idx][3], true);
            lab.setGravity(Gravity.CENTER);
            lab.setPadding(0, dp(8), 0, 0);
            item.addView(lab);
            item.setOnClickListener(v -> applyTheme(tIdx));
            pressAnim(item);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ilp.setMargins(dp(4), dp(4), dp(4), dp(4));
            pRow.addView(item, ilp);
        }
        showUpdate();
    }

    // تفعيل الثيم فعلياً: بينحفظ، وكل الشاشات بتنبنى من جديد بألوانه
    void applyTheme(int idx) {
        theme = clampTheme(idx);
        prefs.edit().putInt("theme", theme).apply();
        applyThemeColors();
        buildShell();
        showTab(4);
        if (animations && content != null) {
            content.setAlpha(0f);
            content.animate().alpha(1f).setDuration(380).start();
        }
        toast("تطبق ثيم " + PALETTE_NAMES[theme] + " ✅");
    }

    // ---------- شبكة عامة ----------
    /** v1.3.0 VPN فاصل = صفر نت بكل التطبيق إجبارياً متل الخاصة:
     *  بريد ورقم وأي طلب بيوقف فوراً حتى ما يطلع IP الحقيقي. */
    void requireVpnNet() throws Exception {
        if (!isVpnConnected())
            throw new Exception("VPN فاصل — وقفنا النت حمايةً إلك، شغّل VPN وارجع");
    }

    JSONObject httpJson(String method, String url, JSONObject body) throws Exception {
        requireVpnNet();
        HttpURLConnection cn = (HttpURLConnection) new URL(url).openConnection();
        cn.setRequestMethod(method);
        cn.setConnectTimeout(15000); cn.setReadTimeout(20000);
        cn.setInstanceFollowRedirects(true);
        cn.setRequestProperty("Accept", "application/json, text/plain, */*");
        cn.setRequestProperty("Accept-Language", "en-US,en;q=0.9,ar;q=0.8");
        cn.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
        if (body != null) {
            cn.setRequestProperty("Content-Type", "application/json");
            cn.setDoOutput(true);
            OutputStream os = cn.getOutputStream();
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.close();
        }
        int code = cn.getResponseCode();
        InputStream in = code >= 400 ? cn.getErrorStream() : cn.getInputStream();
        if (in == null) throw new Exception("HTTP " + code);
        if ("gzip".equalsIgnoreCase(cn.getContentEncoding())) in = new GZIPInputStream(in);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) {
            requireVpnNet(); // فصل VPN بنص الطلب = وقف فوري
            bos.write(buf, 0, n);
        }
        in.close();
        if (code >= 400) throw new Exception("HTTP " + code);
        String s = new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
        int brace = s.indexOf('{');
        if (brace > 0) s = s.substring(brace);
        return new JSONObject(s);
    }

    JSONObject httpRetry(String url) throws Exception {
        Exception last = null;
        for (int i = 0; i < 3; i++) {
            try { return httpJson("GET", url, null); }
            catch (Exception e) {
                last = e;
                try { Thread.sleep(700L * (i + 1)); } catch (Exception ignored) { }
            }
        }
        throw last == null ? new Exception("فشل الطلب") : last;
    }

    static String extractCode(String text) {
        if (text == null) return "";
        java.util.regex.Matcher near = java.util.regex.Pattern.compile(
                "(?i)(?:launch code|code|otp|pin|verification|verify|رمز التأكيد|رمز|كود|تحقق)"
                + "[^0-9]{0,60}([0-9][0-9 \\-]{3,12}[0-9])").matcher(text);
        String best = "";
        while (near.find()) {
            String c = near.group(1).replaceAll("[ \\-]", "");
            if (c.length() == 8 || c.length() == 6) return c;
            if (best.isEmpty() && c.length() >= 4 && c.length() <= 8) best = c;
        }
        if (!best.isEmpty()) return best;
        java.util.regex.Matcher any = java.util.regex.Pattern
                .compile("\\b([0-9]{4,8})\\b").matcher(text);
        while (any.find()) {
            String c = any.group(1);
            if (c.length() == 8 || c.length() == 6) return c;
            if (best.isEmpty()) best = c;
        }
        return best;
    }

    static String stripHtml(String s) {
        if (s == null) return "";
        String out = s.replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?is)<head[^>]*>.*?</head>", " ")
                .replaceAll("(?is)<!--.*?-->", " ");
        out = out.replaceAll("(?is)<br\\s*/?>", "\n")
                .replaceAll("(?is)</p>", "\n").replaceAll("(?is)</div>", "\n")
                .replaceAll("(?is)</tr>", "\n").replaceAll("(?s)<[^>]+>", " ");
        java.util.regex.Matcher ent = java.util.regex.Pattern
                .compile("&#(\\d+);").matcher(out);
        StringBuffer sb = new StringBuffer();
        while (ent.find()) {
            int cp = 0;
            try { cp = Integer.parseInt(ent.group(1)); } catch (Exception ignored) { }
            ent.appendReplacement(sb, cp > 31 && cp < 0x10000
                    ? java.util.regex.Matcher.quoteReplacement(String.valueOf((char) cp)) : " ");
        }
        ent.appendTail(sb);
        out = sb.toString().replace("&nbsp;", " ").replace("&amp;", "&")
                .replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#039;", "'").replace("&apos;", "'");
        return out.replaceAll("[ \\t\\u00a0]+", " ").replaceAll("\\n[ \\n]+", "\n").trim();
    }

    // ---------- VPN + تزييف منطقة ----------
    File vpnEncFile() { return new File(getFilesDir(), "vpn.enc"); }
    File vpnMetaFile() { return new File(getFilesDir(), "vpn.meta"); }

    SecretKey vpnKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias("public_office_vpn")) {
            KeyStore.Entry e = ks.getEntry("public_office_vpn", null);
            if (e instanceof KeyStore.SecretKeyEntry)
                return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        }
        KeyGenerator kg = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder("public_office_vpn",
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return kg.generateKey();
    }

    /** تنضيف إعداد WireGuard قبل الحفظ: BOM وأسوار markdown وCRLF
     *  ومفاتيح wg-quick (Table/PreUp/PostUp...) اللي مكتبة النفق
     *  بترفضها وبتفشل الاتصال، مع إنها مو لازمة جوّا التطبيق. */
    static String normalizeVpnConfig(String text) {
        if (text == null) return "";
        String t = text.replace("\uFEFF", "").replace("\r\n", "\n")
                .replace("\r", "\n");
        StringBuilder out = new StringBuilder();
        for (String raw : t.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("```")) continue;
            String low = line.toLowerCase(Locale.US);
            if (low.startsWith("table") || low.startsWith("preup")
                    || low.startsWith("postup") || low.startsWith("predown")
                    || low.startsWith("postdown")
                    || low.startsWith("saveconfig")) continue;
            out.append(line).append("\n");
        }
        return out.toString().trim() + "\n";
    }

    static Config parseVpnConfig(String text) throws Exception {
        Config cfg = Config.parse(new ByteArrayInputStream(
                normalizeVpnConfig(text).getBytes(StandardCharsets.UTF_8)));
        if (cfg.getInterface().getAddresses().isEmpty())
            throw new Exception("الإعداد بلا Address بالواجهة");
        if (cfg.getPeers().isEmpty())
            throw new Exception("الإعداد بلا Peer");
        for (com.wireguard.config.Peer peer : cfg.getPeers())
            if (!peer.getEndpoint().isPresent())
                throw new Exception("الإعداد بلا Endpoint للخادم");
        return cfg;
    }

    static byte[] readFully(File f) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    void saveVpnConfig(String configText, String sourceName) throws Exception {
        configText = normalizeVpnConfig(configText);
        Config cfg = parseVpnConfig(configText);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, vpnKey());
        JSONObject stored = new JSONObject();
        stored.put("iv", Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP));
        stored.put("data", Base64.encodeToString(
                cipher.doFinal(configText.getBytes(StandardCharsets.UTF_8)),
                Base64.NO_WRAP));
        FileOutputStream out = new FileOutputStream(vpnEncFile());
        out.write(stored.toString().getBytes(StandardCharsets.UTF_8)); out.close();
        JSONObject meta = new JSONObject();
        meta.put("name", sourceName == null ? "WireGuard" : sourceName);
        StringBuilder ep = new StringBuilder();
        for (com.wireguard.config.Peer peer : cfg.getPeers())
            if (peer.getEndpoint().isPresent()) {
                if (ep.length() > 0) ep.append(", ");
                ep.append(peer.getEndpoint().get().toString());
            }
        meta.put("endpoint", ep.toString());
        FileOutputStream mout = new FileOutputStream(vpnMetaFile());
        mout.write(meta.toString().getBytes(StandardCharsets.UTF_8)); mout.close();
    }

    String loadVpnConfig() throws Exception {
        // قراءة كاملة: read() وحدة ما بتضمن كل الملف وبتكسر فك التشفير
        JSONObject stored = new JSONObject(
                new String(readFully(vpnEncFile()), StandardCharsets.UTF_8));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, vpnKey(), new GCMParameterSpec(128,
                Base64.decode(stored.getString("iv"), Base64.NO_WRAP)));
        return new String(cipher.doFinal(
                Base64.decode(stored.getString("data"), Base64.NO_WRAP)),
                StandardCharsets.UTF_8);
    }

    JSONObject vpnMeta() {
        try {
            if (!vpnMetaFile().exists()) return null;
            return new JSONObject(new String(
                    readFully(vpnMetaFile()), StandardCharsets.UTF_8));
        } catch (Exception e) { return null; }
    }

    boolean isVpnConnected() {
        long now = System.currentTimeMillis();
        if (now - vpnCheckAt < 800) return vpnCheckVal;
        boolean up = false;
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) for (Network net : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps != null && caps.hasTransport(
                        NetworkCapabilities.TRANSPORT_VPN)) { up = true; break; }
            }
            if (!up) {
                Enumeration<NetworkInterface> ifs =
                        NetworkInterface.getNetworkInterfaces();
                while (ifs != null && ifs.hasMoreElements()) {
                    NetworkInterface ni = ifs.nextElement();
                    String nm = ni.getName();
                    if (ni.isUp() && (nm.startsWith("tun") || nm.startsWith("ppp")
                            || nm.startsWith("wg"))
                            && ni.getInterfaceAddresses() != null
                            && !ni.getInterfaceAddresses().isEmpty()) { up = true; break; }
                }
            }
        } catch (Exception ignored) { }
        vpnCheckAt = now; vpnCheckVal = up;
        return up;
    }

    Tunnel vpnTunnel() {
        if (vpnTunnel == null) vpnTunnel = new Tunnel() {
            @Override public String getName() { return "public"; }
            @Override public void onStateChange(State state) {
                vpnState = state == State.UP ? "up" : "down";
                ownTunnelUp = state == State.UP;
                vpnCheckAt = 0;
                if (state == State.UP) {
                    lastVpnRefreshAt = System.currentTimeMillis();
                    runOnUiThread(() -> onVpnBack());
                } else {
                    // أي فصل بيصفّر حكم دولة IP: ما بينفتح شي على
                    // فحص قديم من قبل الفصل.
                    lastVpnDropAt = System.currentTimeMillis();
                    lastCountryAt = 0; lastCountry = ""; lastIp = "";
                }
                runOnUiThread(() -> {
                    refreshStrip();
                    if (tab == 1) showTab(1);
                });
            }
        };
        return vpnTunnel;
    }

    /** VPN كامل إجبارياً متل الخاصة: كل الترافيك جوّا النفق وDNS
     *  جوّا النفق، MTU 1280 على نت موبايل ضعيف وkeepalive ٢٥ث.
     *  أغلاط كانت تمنع الاتصال/النت وانصلحت: مسار ::/0 وDNS IPv6
     *  مع إعداد IPv4 بس كانوا يخنقوا النفق، فهلّق كل عيلة عناوين
     *  بتاخد مسارها وDNS تبعها بس إذا موجودة بالإعداد فعلاً. */
    Config fullTunnel(Config parsed) throws Exception {
        com.wireguard.config.Interface iface = parsed.getInterface();
        boolean hasV4 = false, hasV6 = false;
        for (com.wireguard.config.InetNetwork a : iface.getAddresses()) {
            if (a.getAddress() instanceof java.net.Inet6Address) hasV6 = true;
            else hasV4 = true;
        }
        if (!hasV4 && !hasV6) throw new Exception("الإعداد بلا Address");
        com.wireguard.config.Interface.Builder ib =
                new com.wireguard.config.Interface.Builder();
        ib.setKeyPair(iface.getKeyPair());
        ib.addAddresses(iface.getAddresses());
        boolean dnsKept = false;
        for (InetAddress dns : iface.getDnsServers()) {
            boolean dnsV6 = dns instanceof java.net.Inet6Address;
            if ((dnsV6 && hasV6) || (!dnsV6 && hasV4)) {
                ib.addDnsServer(dns);
                dnsKept = true;
            }
        }
        if (!dnsKept)
            ib.addDnsServer(InetAddress.getByName(hasV4 ? "1.1.1.1"
                    : "2606:4700:4700::1111"));
        ib.addDnsSearchDomains(iface.getDnsSearchDomains());
        if (iface.getListenPort().isPresent()) ib.setListenPort(iface.getListenPort().get());
        int mtu = iface.getMtu().isPresent() ? iface.getMtu().get() : 1280;
        ib.setMtu(Math.min(mtu, 1280));
        List<com.wireguard.config.Peer> peers = new ArrayList<>();
        for (com.wireguard.config.Peer peer : parsed.getPeers()) {
            com.wireguard.config.Peer.Builder pb =
                    new com.wireguard.config.Peer.Builder()
                    .setPublicKey(peer.getPublicKey());
            if (hasV4) pb.addAllowedIp(
                    com.wireguard.config.InetNetwork.parse("0.0.0.0/0"));
            if (hasV6) pb.addAllowedIp(
                    com.wireguard.config.InetNetwork.parse("::/0"));
            if (peer.getEndpoint().isPresent()) pb.setEndpoint(peer.getEndpoint().get());
            if (peer.getPreSharedKey().isPresent())
                pb.setPreSharedKey(peer.getPreSharedKey().get());
            pb.setPersistentKeepalive(peer.getPersistentKeepalive()
                    .isPresent() ? peer.getPersistentKeepalive().get() : 25);
            peers.add(pb.build());
        }
        if (peers.isEmpty()) throw new Exception("الإعداد بلا Peer");
        return new Config.Builder().setInterface(ib.build()).addPeers(peers).build();
    }

    void connectVpn() {
        if (!vpnEncFile().exists()) {
            toast("استورد إعداد WireGuard تبعك أولاً");
            return;
        }
        if (ownTunnelUp && isVpnConnected()) {
            toast("VPN متصل أصلاً 🟢");
            return;
        }
        if (vpnConnecting) {
            toast("VPN عم يتصل، استنى شوي...");
            return;
        }
        Intent prep = VpnService.prepare(this);
        if (prep != null) { startActivityForResult(prep, REQ_VPN); return; }
        vpnSetState(true, false);
    }

    void vpnSetState(final boolean up, final boolean auto) {
        vpnManualOff = !up;
        if (!up && !auto) { pendingGatePkg = null; pendingGateLabel = null; }
        if (up) prefs.edit().putBoolean("vpnAuto", true).apply();
        else prefs.edit().putBoolean("vpnAuto", false).apply();
        if (up) {
            if (vpnConnecting) return; // محاولة وحدة بنفس الوقت
            vpnConnecting = true;
            vpnLastAttemptAt = System.currentTimeMillis();
        }
        new Thread(() -> {
            // كل تغييرات حالة النفق متسلسلة بقفل واحد: الحارس
            // واليدوي والبوابة كانوا يتصارعوا باتصالات متزامنة
            // ويكسروا بعض، فما كان يتصل أبداً.
            synchronized (vpnLock) {
            try {
                if (vpnBackend == null)
                    vpnBackend = new GoBackend(getApplicationContext());
                Config cfg = null;
                if (up) cfg = fullTunnel(parseVpnConfig(loadVpnConfig()));
                Tunnel.State st = vpnBackend.setState(vpnTunnel(),
                        up ? Tunnel.State.UP : Tunnel.State.DOWN, cfg);
                vpnState = st == Tunnel.State.UP ? "up" : "down";
                ownTunnelUp = st == Tunnel.State.UP;
                if (ownTunnelUp) {
                    lastVpnRefreshAt = System.currentTimeMillis();
                    vpnFailCount = 0;
                    vpnLastError = "";
                } else if (up) {
                    vpnFailCount++;
                    vpnLastError = "النفق ما قام";
                }
                final boolean okUp = up && ownTunnelUp;
                runOnUiThread(() -> {
                    vpnCheckAt = 0; refreshStrip();
                    if (okUp) onVpnBack();
                    toast(okUp ? "VPN متصل 🟢"
                            : up ? "ما اتصل VPN 🔴 جرّب تاني أو بدّل السيرفر"
                            : "VPN انفصل 🔴");
                    if (tab == 1) showTab(1);
                    if (okUp) checkCountry(null);
                });
            } catch (Throwable e) {
                vpnState = "down";
                ownTunnelUp = false;
                if (up) vpnFailCount++;
                vpnLastError = e.getMessage() == null
                        ? e.toString() : e.getMessage();
                final String err = vpnLastError;
                runOnUiThread(() -> {
                    vpnCheckAt = 0;
                    refreshStrip();
                    if (!auto) toast("فشل VPN: " + err);
                    if (tab == 1) showTab(1);
                });
            } finally {
                if (up) vpnConnecting = false;
            }
            }
        }).start();
    }

    /** حارس: إذا فصل VPN لحاله بيرجع يتصل بمهلة متزايدة، وإذا
     *  طفيته بإيدك ما بيرجع غصب. ما عاد يحاول كل كم ثانية فوق
     *  محاولة شغالة أصلاً. */
    void startWatchdog() {
        new Thread(() -> {
            while (true) {
                try { Thread.sleep(2500); } catch (Exception e) { return; }
                runOnUiThread(this::refreshStrip);
                long wait = vpnFailCount >= 3 ? 60000 : 20000;
                if (!vpnManualOff && prefs.getBoolean("vpnAuto", false)
                        && vpnEncFile().exists() && !isVpnConnected()
                        && !vpnConnecting && !vpnReconnecting
                        && System.currentTimeMillis() - vpnLastAttemptAt > wait
                        && VpnService.prepare(this) == null) {
                    vpnSetState(true, true);
                }
            }
        }).start();
    }

    interface CountryCb { void done(boolean ok, String code); }

    void checkCountry(final CountryCb cb) {
        if (!isVpnConnected()) {
            // فحص الدولة بلا VPN بيكشف IP الحقيقي لخدمات الفحص.
            if (cb != null) cb.done(false, "");
            return;
        }
        if (System.currentTimeMillis() - lastCountryAt < 3 * 60 * 1000
                && !lastCountry.isEmpty()) {
            if (cb != null) cb.done(true, lastCountry);
            return;
        }
        final String[][] sources = {
            {"https://ipwho.is/", "country_code", "country"},
            {"https://api.country.is/", "country", ""},
            {"https://ipinfo.io/json", "country", ""},
            {"https://ipapi.co/json/", "country_code", "country_name"},
        };
        new Thread(() -> {
            for (String[] src : sources) {
                try {
                    HttpURLConnection cn =
                            (HttpURLConnection) new URL(src[0]).openConnection();
                    cn.setConnectTimeout(4000); cn.setReadTimeout(4000);
                    cn.setRequestProperty("User-Agent", "MuseHub/1.0.1");
                    cn.setRequestProperty("Accept", "application/json");
                    if (cn.getResponseCode() < 200 || cn.getResponseCode() >= 300)
                        throw new Exception("HTTP");
                    BufferedReader r = new BufferedReader(new InputStreamReader(
                            cn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder(); String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                    r.close(); cn.disconnect();
                    JSONObject j = new JSONObject(sb.toString());
                    if (j.has("success") && !j.optBoolean("success", true))
                        throw new Exception("success=false");
                    String code = j.optString(src[1], "").trim().toUpperCase(Locale.US);
                    if (code.length() != 2) throw new Exception("no code");
                    String name = src[2].isEmpty() ? "" : j.optString(src[2], "");
                    if (name.isEmpty())
                        name = new Locale("", code).getDisplayCountry(Locale.ENGLISH);
                    final String fCode = code, fName = name;
                    final String ip = j.optString("ip", "");
                    runOnUiThread(() -> {
                        lastCountry = fCode; lastCountryName = fName; lastIp = ip;
                        lastCountryAt = System.currentTimeMillis();
                        refreshStrip();
                        if (tab == 1) showTab(1);
                        if (cb != null) cb.done(true, fCode);
                    });
                    return;
                } catch (Exception ignored) { }
            }
            runOnUiThread(() -> { if (cb != null) cb.done(false, ""); });
        }).start();
    }

    // ---------- حماية متل مكتب خضر الخاص تماماً (v1.3.0) ----------
    boolean notifGuardOn() {
        try {
            String l = Settings.Secure.getString(getContentResolver(),
                    "enabled_notification_listeners");
            return l != null && (l.contains(getPackageName())
                    || l.contains("KhNotifGuard"));
        } catch (Throwable e) { return false; }
    }

    void notifyLocal(String title, String body) {
        try {
            android.app.NotificationManager nm =
                    (android.app.NotificationManager)
                            getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(
                        new android.app.NotificationChannel("musehub_safe",
                                "Muse Hub",
                                android.app.NotificationManager.IMPORTANCE_DEFAULT));
            Intent open = new Intent(this, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(this, 77, open, flags);
            android.app.Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new android.app.Notification.Builder(this, "musehub_safe")
                    : new android.app.Notification.Builder(this);
            nm.notify(7701, b.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title).setContentText(body)
                    .setStyle(new android.app.Notification.BigTextStyle()
                            .bigText(body))
                    .setContentIntent(pi).setAutoCancel(true).build());
        } catch (Throwable ignored) { }
    }

    /** بس يرجع VPN: إشعارات النسخ المحتجزة بلا VPN بيوصلك عددها
     *  بإشعار آمن من Muse Hub بيفتح التطبيق وبوابته، مو النسخة.
     *  وكبسة فتح معلّقة على رجوع VPN بتكمل لحالها. */
    void onVpnBack() {
        if (!isVpnConnected()) return;
        try {
            SharedPreferences sp = getSharedPreferences("khnotif", MODE_PRIVATE);
            int held = sp.getInt("held", 0);
            if (held > 0) {
                sp.edit().putInt("held", 0).apply();
                notifyLocal("عندك " + held + " إشعار نسخ محتجزة",
                        "وصلوا وVPN فاصل فحجزناهم بأمان بلا محتوى. افتح Muse Hub وافتح النسخة من جوا مع VPN.");
            }
        } catch (Throwable ignored) { }
        if (pendingGatePkg != null
                && System.currentTimeMillis() - pendingGateAt < 90000) {
            final String pp = pendingGatePkg, pl = pendingGateLabel;
            pendingGatePkg = null; pendingGateLabel = null;
            new android.os.Handler(getMainLooper()).postDelayed(() -> {
                if (isVpnConnected()) gateOpenClone(pp, pl);
                else {
                    pendingGatePkg = pp; pendingGateLabel = pl;
                    pendingGateAt = System.currentTimeMillis();
                }
            }, 700);
        }
    }

    JSONObject findCloneMeta(String clonePkg) {
        JSONArray arr = clonesMeta();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject m = arr.optJSONObject(i);
            if (m != null && clonePkg.equals(m.optString("clonePkg")))
                return m;
        }
        return null;
    }

    /** الحقيقة من النسخة المثبتة نفسها: وسيط نيويورك موجود فعلاً
     *  والنسخة مخفية بلا أيقونة برا، فما بتتفتح إلا من البوابة. */
    boolean cloneReady(String clonePkg) {
        // نسخ قبل 1.3.1 بلا Factory ديكس وسيطها مكرر وغير صالح
        // وبتكرش عند الفتح: بتنرقّى بمكانها بدل ما تتفتح.
        JSONObject meta = findCloneMeta(clonePkg);
        if (meta != null && meta.optInt("tzWrapV", 0) < 6) return false;
        // الترقية بتتسجل قبل نافذة تثبيت النظام: إذا المستخدم لغى
        // أو Play Protect وقّفها، النسخة المثبتة لسا قديمة وما
        // بتنحسب جاهزة حتى يتحدث وقت تثبيتها فعلياً.
        if (meta != null && meta.optLong("upgradedInPlaceAt", 0) > 0) {
            try {
                long upd = getPackageManager()
                        .getPackageInfo(clonePkg, 0).lastUpdateTime;
                if (upd < meta.optLong("upgradedInPlaceAt", 0))
                    return false;
            } catch (Throwable e) { return false; }
        }
        try {
            ApplicationInfo ai = getPackageManager()
                    .getApplicationInfo(clonePkg, 0);
            boolean wrapped = "khder.tz.TzFactory".equals(ai.appComponentFactory)
                    || "khder.tz.TzApp".equals(ai.className);
            boolean hidden = getPackageManager()
                    .getLaunchIntentForPackage(clonePkg) == null;
            return wrapped && hidden;
        } catch (Throwable e) { return false; }
    }

    /** ترقية نسخة قديمة (ظاهرة/بلا وسيط) بمكانها بلا حذف، متل
     *  الخاصة 6.7.3: نفس اسم الحزمة وبالمفتاح المطابق لتوقيعها،
     *  مع وسيط نيويورك وإخفاء الأيقونة ونزع صلاحيات الكشف،
     *  وبتتثبت فوقها فبياناتها وحسابها بيضلوا. ما في مفتاح مطابق
     *  أو مصدر = منوقف وما منمسح شي. */
    void upgradeOldCloneInPlace(final JSONObject meta) {
        if (meta == null) return;
        if (!ensureInstallPermission()) return;
        final String clonePkg = meta.optString("clonePkg");
        final String origPkg = meta.optString("pkg");
        final String label = meta.optString("label", clonePkg);
        if (clonePkg.isEmpty()) return;
        toast("عم رقّي النسخة القديمة بمكانها بلا حذف — بياناتك بتضل، استنى شوي...");
        new Thread(() -> {
            List<File> outs = new ArrayList<>();
            try {
                PackageManager pm = getPackageManager();
                List<String> sources = new ArrayList<>();
                String srcPkg = origPkg;
                boolean extractNative = true;
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(origPkg, 0);
                    sources.add(ai.sourceDir);
                    if (ai.splitSourceDirs != null)
                        for (String sp : ai.splitSourceDirs)
                            if (sp != null) sources.add(sp);
                    extractNative = (ai.flags
                            & ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS) != 0;
                } catch (Exception noOrig) {
                    JSONArray fa = meta.optJSONArray("files");
                    if (fa != null) for (int k = 0; k < fa.length(); k++) {
                        File f = new File(clonesDir(), fa.optString(k));
                        if (f.exists() && f.length() > 0)
                            sources.add(f.getAbsolutePath());
                    }
                    srcPkg = clonePkg;
                }
                if (sources.isEmpty())
                    throw new Exception("ما لقينا التطبيق الأصلي ولا ملفات النسخة، فما رقّينا شي والقديمة ضلت متل ما هي. ثبّت الأصلي وارجع كبس الترقية.");
                long needBytes = 0;
                for (String sp : sources) needBytes += new File(sp).length();
                if (clonesDir().getUsableSpace()
                        < needBytes * 2 + 50L * 1048576)
                    throw new Exception("المساحة ما بتكفي للترقية، فضّي مساحة أولاً والقديمة ضلت متل ما هي");
                try {
                    PackageInfo inst0 = pm.getPackageInfo(clonePkg,
                            PackageManager.GET_SIGNING_CERTIFICATES);
                    java.util.Set<String> want = signingDigests(inst0);
                    Object[][] cands = new Object[2][];
                    boolean[] candSoft = {false, true};
                    try { cands[0] = KhClone.signingKey(); }
                    catch (Throwable ignored) { }
                    try { cands[1] = KhClone.softwareKey(this); }
                    catch (Throwable ignored) { }
                    boolean matched = false;
                    for (int ci = 0; ci < 2 && !matched; ci++) {
                        if (cands[ci] == null) continue;
                        String hex = sha256Hex(((java.security.cert.X509Certificate)
                                cands[ci][1]).getEncoded());
                        if (want.contains(hex)) {
                            KhClone.cachedKey = cands[ci];
                            KhClone.cachedKeyIsSoftware = candSoft[ci];
                            matched = true;
                        }
                    }
                    if (!matched)
                        throw new Exception("توقيع النسخة القديمة مختلف عن مفاتيحنا الحالية، فأندرويد ما بيقبل التثبيت فوقها وبياناتها ما بتنحفظ إلا بالحذف — وما حذفنا شي، القديمة ضلت متل ما هي.");
                } catch (PackageManager.NameNotFoundException notInstalled) {
                    // مو مثبتة: أي مفتاح بيكفي
                }
                File[] srcFiles = new File[sources.size()];
                for (int i = 0; i < sources.size(); i++)
                    srcFiles[i] = new File(sources.get(i));
                Map<String, String> allRenames =
                        KhClone.collectRenamesFor(srcFiles, srcPkg, clonePkg);
                String stamp = String.valueOf(System.currentTimeMillis());
                long totalSize = 0;
                for (int i = 0; i < sources.size(); i++) {
                    setCloneStatus("عم رقّي " + label + " — جزء "
                            + (i + 1) + "/" + sources.size() + " ...");
                    File out = new File(clonesDir(), "clone-upgrade-"
                            + stamp + (i == 0 ? "" : "-split" + i) + ".apk");
                    KhClone.cloneApk(this, new File(sources.get(i)),
                            srcPkg, clonePkg, out, extractNative,
                            allRenames, true, i == 0);
                    outs.add(out);
                    totalSize += out.length();
                }
                PackageInfo cand = pm.getPackageArchiveInfo(
                        outs.get(0).getAbsolutePath(),
                        PackageManager.GET_SIGNING_CERTIFICATES);
                if (cand == null || !clonePkg.equals(cand.packageName))
                    throw new Exception("فحص الترقية فشل، القديمة ضلت متل ما هي");
                PackageInfo installedInfo = null;
                try {
                    installedInfo = pm.getPackageInfo(clonePkg,
                            PackageManager.GET_SIGNING_CERTIFICATES);
                } catch (Exception ignored) { }
                if (installedInfo != null) {
                    if (cand.versionCode < installedInfo.versionCode)
                        throw new Exception("إصدار الأصلي أقدم من نسختك، فالترقية بمكانها ما بتمشي والقديمة ضلت متل ما هي. حدّث الأصلي أولاً.");
                    java.util.Set<String> a = signingDigests(installedInfo);
                    java.util.Set<String> bset = signingDigests(cand);
                    if (a.isEmpty() || !a.equals(bset))
                        throw new Exception("توقيع النسخة القديمة مختلف عن مفتاحنا الحالي، فأندرويد ما بيقبل التثبيت فوقها وبياناتها ما بتنحفظ إلا بالحذف — وما حذفنا شي، القديمة ضلت متل ما هي.");
                }
                JSONArray arr = clonesMeta();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject m = arr.optJSONObject(i);
                    if (m != null && clonePkg.equals(m.optString("clonePkg"))) {
                        JSONArray filesArr = new JSONArray();
                        for (File f : outs) filesArr.put(f.getName());
                        m.put("files", filesArr);
                        m.put("size", totalSize);
                        m.put("hidden", true);
                        m.put("tzWrap", true);
                        m.put("tzWrapV", 6);
                        m.put("upgradedInPlaceAt", System.currentTimeMillis());
                    }
                }
                saveClonesMeta(arr);
                setCloneStatus("جهزت الترقية — أكد التثبيت فوق القديمة من نافذة النظام، بياناتك بتضل");
                runOnUiThread(() -> {
                    toast("أكد التثبيت فوق النسخة القديمة — بلا حذف وبياناتك وحسابك بيضلوا");
                    installApkFiles(outs, clonePkg, false);
                });
            } catch (Throwable e) {
                for (File f : outs) try { f.delete(); } catch (Exception ignored) { }
                String msg = e instanceof OutOfMemoryError
                        ? "ذاكرة الهاتف ما كفت للترقية، سكّر تطبيقات وجرّب تاني — القديمة ضلت متل ما هي"
                        : "فشلت الترقية والقديمة ضلت متل ما هي: "
                        + (e.getMessage() == null ? e.toString() : e.getMessage());
                setCloneStatus(msg);
                runOnUiThread(() -> toast(msg));
            }
        }).start();
    }

    /** تجديد IP بإعادة اتصال نفقنا الكامل، وبس يرجع البوابة
     *  بتكمل الفتح لحالها بعد كل فحوصات الحماية. */
    void reconnectVpnForGate() {
        if (vpnReconnecting) return;
        vpnReconnecting = true;
        vpnConnecting = true;
        vpnLastAttemptAt = System.currentTimeMillis();
        new Thread(() -> {
            synchronized (vpnLock) {
            try {
                if (vpnBackend == null)
                    vpnBackend = new GoBackend(getApplicationContext());
                vpnBackend.setState(vpnTunnel(), Tunnel.State.DOWN, null);
                Thread.sleep(600);
                Config cfg = fullTunnel(parseVpnConfig(loadVpnConfig()));
                Tunnel.State st = vpnBackend.setState(vpnTunnel(),
                        Tunnel.State.UP, cfg);
                vpnState = st == Tunnel.State.UP ? "up" : "down";
                ownTunnelUp = st == Tunnel.State.UP;
                if (ownTunnelUp) {
                    lastVpnRefreshAt = System.currentTimeMillis();
                    runOnUiThread(() -> { vpnCheckAt = 0; onVpnBack(); });
                }
            } catch (Throwable e) {
                vpnLastError = e.getMessage() == null
                        ? e.toString() : e.getMessage();
            } finally {
                vpnReconnecting = false;
                vpnConnecting = false;
            }
            }
        }).start();
    }

    /** بوابة فتح النسخة متل الخاصة تماماً وإلزامية بلا مفتاح إطفاء:
     *  نسخة مخفية بوسيط نيويورك + بلا صلاحيات كشف ممنوحة + حارس
     *  إشعارات مفعّل + VPN كامل شغال + تجديد IP إذا مرق ١٠ دقايق
     *  + دولة IP أمريكا مؤكدة فعلياً، وإلا ما بتفتح أبداً. */
    void gateOpenClone(final String clonePkg, final String label) {
        if (!cloneReady(clonePkg)) {
            final JSONObject meta = findCloneMeta(clonePkg);
            new KhDialog.Builder(this)
                    .setTitle("هاي نسخة قديمة ظاهرة أو بلا وسيط نيويورك 🛑")
                    .setMessage("نسخة " + label + " انعملت قبل الحماية الكاملة: ممكن تظهر برا Muse Hub أو تشوف وقت هاتفك الحقيقي، فما فتحناها حتى ما تنكشف. الحل بلا حذف: رقّيها بمكانها — منثبت فوقها نفس النسخة مخفية وبوسيط نيويورك وبياناتك وحسابك بيضلوا.")
                    .setPositiveButton("⬆️ رقّيها بمكانها بلا حذف",
                            (d, w) -> upgradeOldCloneInPlace(meta))
                    .setNegativeButton("تمام", null).show();
            return;
        }
        String[] danger = {"android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.READ_PHONE_STATE",
                "android.permission.READ_PHONE_NUMBERS",
                "android.permission.READ_SMS",
                "android.permission.RECEIVE_SMS"};
        for (String perm : danger) {
            if (getPackageManager().checkPermission(perm, clonePkg)
                    == PackageManager.PERMISSION_GRANTED) {
                new KhDialog.Builder(this)
                        .setTitle("صلاحية بتكشف موقعك مفعّلة بالنسخة 🛑")
                        .setMessage("النسخة عندها صلاحية موقع/هاتف/SMS مفعّلة، وهي بتكشف بلدك حتى مع VPN، فما فتحناها. اسحب الصلاحية من إعدادات النسخة وبعدين ارجع افتحها من هون. النسخ الجديدة أصلاً بلا هالصلاحيات من الأساس.")
                        .setPositiveButton("افتح إعدادات النسخة", (d, w) -> {
                            try {
                                startActivity(new Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + clonePkg)));
                            } catch (Exception ignored) { }
                        })
                        .setNegativeButton("تمام", null).show();
                return;
            }
        }
        if (!notifGuardOn()) {
            new KhDialog.Builder(this)
                    .setTitle("فعّل حارس إشعارات Muse Hub أولاً 🛑")
                    .setMessage("بلا الحارس، إشعارات النسخة بتوصل عبر FCM برا VPN وبتفتحها برا البوابة وبتكشف موقعك. فعّل «حارس إشعارات Muse Hub» من إعدادات الوصول للإشعارات مرة وحدة: الإشعارات بتوصل بس وVPN شغال، وبلا VPN بتنحجز (العدد بس بلا محتوى) وبس يرجع VPN بيوصلك إشعار آمن من Muse Hub.")
                    .setPositiveButton("افتح الإعدادات", (d, w) -> {
                        try {
                            startActivity(new Intent(
                                    "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                        } catch (Exception ignored) { }
                    })
                    .setNegativeButton("تمام", null).show();
            return;
        }
        if (!isVpnConnected()) {
            if (!vpnEncFile().exists()) {
                new KhDialog.Builder(this)
                        .setTitle("VPN فاصل 🛑")
                        .setMessage("النسخة ما بتفتح بلا VPN كامل حتى ما ينكشف موقعك. استورد إعداد WireGuard تبعك من قسم VPN وشغّله، وبعدين ارجع.")
                        .setPositiveButton("روح لقسم VPN", (d, w) -> showTab(1))
                        .setNegativeButton("إلغاء", null).show();
                return;
            }
            pendingGatePkg = clonePkg; pendingGateLabel = label;
            pendingGateAt = System.currentTimeMillis();
            toast("ما بتفتح بلا VPN كامل — عم شغّله، وبس يتصل بتفتح لحالها");
            connectVpn();
            return;
        }
        if (ownTunnelUp && vpnEncFile().exists()
                && System.currentTimeMillis() - lastVpnRefreshAt > 10 * 60 * 1000) {
            pendingGatePkg = clonePkg; pendingGateLabel = label;
            pendingGateAt = System.currentTimeMillis();
            toast("عم جدّد IP بإعادة اتصال VPN كامل — بس يرجع بتفتح لحالها");
            reconnectVpnForGate();
            return;
        }
        if ("US".equals(lastCountry) && lastCountryAt > 0
                && System.currentTimeMillis() - lastCountryAt < 3 * 60 * 1000
                && lastVpnDropAt < lastCountryAt && isVpnConnected()) {
            launchClone(clonePkg, label);
            return;
        }
        toast("عم نتحقق إن دولة IP أمريكا...");
        lastCountryAt = 0;
        checkCountry((ok, code) -> {
            if (ok && "US".equals(code)) launchClone(clonePkg, label);
            else new KhDialog.Builder(this)
                    .setTitle("ما فتحناها — IP مو أمريكي 🛑")
                    .setMessage(ok
                            ? "دولة IP الحالية " + lastCountryName + " (" + code
                                    + ")، والنسخة مهيأة لمنطقة نيويورك. بدّل سيرفر VPN لأمريكا وجرّب تاني. ما بتفتح إلا وIP أمريكي مؤكد."
                            : "ما قدرنا نتحقق من دولة IP، فما فتحنا النسخة حمايةً إلك. جرّب تاني بعد شوي.")
                    .setPositiveButton("تمام", null).show();
        });
    }

    void launchClone(String clonePkg, String label) {
        // عملية قديمة من قبل VPN/الوسيط بتحمل وقت واتصالات قديمة؛
        // منقتل خلفيتها حتى تفتح نظيفة. إذا نفس النسخة انفتحت من
        // البوابة وVPN ما فصل من وقتها فهي دافية ونظيفة أصلاً.
        boolean warm = clonePkg.equals(lastCloneLaunchPkg)
                && lastCloneLaunchAt > lastVpnDropAt
                && System.currentTimeMillis() - lastCloneLaunchAt < 6 * 3600 * 1000L;
        if (!warm) {
            try {
                android.app.ActivityManager am = (android.app.ActivityManager)
                        getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) am.killBackgroundProcesses(clonePkg);
            } catch (Throwable ignored) { }
        }
        lastCloneLaunchPkg = clonePkg;
        lastCloneLaunchAt = System.currentTimeMillis();
        try {
            PackageManager pm = getPackageManager();
            Intent launch = null;
            // النسخة المخفية بلا LAUNCHER: منلاقي نشاط MAIN ومنفتحه
            // بمكوّن صريح من جوا Muse Hub بس.
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.setPackage(clonePkg);
            java.util.List<android.content.pm.ResolveInfo> ris =
                    pm.queryIntentActivities(main, 0);
            for (android.content.pm.ResolveInfo ri : ris) {
                if (ri.activityInfo != null && ri.activityInfo.exported) {
                    launch = new Intent(Intent.ACTION_MAIN);
                    launch.setComponent(new android.content.ComponentName(
                            clonePkg, ri.activityInfo.name));
                    break;
                }
            }
            if (launch == null) launch = pm.getLaunchIntentForPackage(clonePkg);
            if (launch == null) {
                toast("النسخة مو مثبتة أو ما إلها واجهة فتح");
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
            toast("انفتحت نسخة " + label + " من جوا Muse Hub، عبر VPN ووقت نيويورك");
        } catch (Exception e) {
            toast("فشل الفتح: " + e.getMessage());
        }
    }

    // [جاهزة, قديمة بدها ترقية]
    int[] cloneCounts() {
        int[] c = new int[2];
        JSONArray metas = clonesMeta();
        for (int i = 0; i < metas.length(); i++) {
            JSONObject m = metas.optJSONObject(i);
            if (m == null) continue;
            String cp = m.optString("clonePkg");
            try { getPackageManager().getPackageInfo(cp, 0); }
            catch (Exception e) { continue; }
            if (cloneReady(cp)) c[0]++; else c[1]++;
        }
        return c;
    }

    JSONObject firstOldCloneMeta() {
        JSONArray metas = clonesMeta();
        for (int i = 0; i < metas.length(); i++) {
            JSONObject m = metas.optJSONObject(i);
            if (m == null) continue;
            String cp = m.optString("clonePkg");
            try { getPackageManager().getPackageInfo(cp, 0); }
            catch (Exception e) { continue; }
            if (!cloneReady(cp)) return m;
        }
        return null;
    }

    /** بطاقة فحص الأمان متل الخاصة 6.7.4: حالة حقيقية فوراً وكبسة
     *  بتفحص بلد IP فعلياً مع زر إصلاح مباشر. */
    void addSecurityCard() {
        int[] c = cloneCounts();
        boolean vpn = isVpnConnected();
        boolean guard = notifGuardOn();
        LinearLayout card = card();
        card.addView(text("🛡️ فحص الأمان", 20, TXT, true));
        final TextView st = text((vpn ? "✅ VPN متصل" : "❌ VPN فاصل — صفر نت بالتطبيق")
                + "\n" + (guard ? "✅ حارس الإشعارات مفعّل"
                        : "❌ حارس الإشعارات مو مفعّل")
                + "\nنسخ جاهزة مخفية: " + c[0]
                + (c[1] > 0 ? " · قديمة بدها ترقية بلا حذف: " + c[1] : "")
                + (lastCountry.isEmpty() ? ""
                        : "\nدولة IP: " + lastCountryName + " (" + lastCountry + ")"),
                14, MUT, false);
        card.addView(st);
        Button check = button("🛡️ افحص هلق", true);
        check.setOnClickListener(v -> {
            if (!isVpnConnected()) {
                st.setText("❌ VPN فاصل — صفر نت بالتطبيق حتى يرجع. شغّل VPN وبعدين افحص.");
                if (vpnEncFile().exists()) connectVpn(); else showTab(1);
                return;
            }
            st.setText("عم نفحص بلد IP فعلياً...");
            lastCountryAt = 0;
            checkCountry((ok, code) -> {
                int[] cc = cloneCounts();
                st.setText(ok && "US".equals(code)
                        ? "✅ IP أمريكي مؤكد (" + lastCountryName + ") — الحماية كاملة: VPN كامل ووقت نيويورك وحارس إشعارات."
                        : ok ? "❌ دولة IP " + lastCountryName + " (" + code
                                + ") مو أمريكا — النسخ ما بتفتح. بدّل سيرفر VPN لأمريكا."
                        : "❌ ما قدرنا نتحقق من دولة IP — النسخ ما بتفتح حتى يتأكد.");
                if (cc[1] > 0) st.append("\nفي " + cc[1]
                        + " نسخة قديمة: كبسها ورقّيها بمكانها بلا حذف.");
                if (!notifGuardOn()) st.append(
                        "\nحارس الإشعارات مو مفعّل: فعّله من قسم VPN.");
            });
        });
        card.addView(check);
        if (!guard) {
            Button g = button("فعّل حارس الإشعارات", false);
            g.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(
                            "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                } catch (Exception ignored) { }
            });
            card.addView(g);
        }
        if (c[1] > 0) {
            Button up = button("⬆️ رقّي النسخة القديمة بلا حذف", false);
            up.setOnClickListener(v -> upgradeOldCloneInPlace(firstOldCloneMeta()));
            card.addView(up);
        }
    }

    void showVpn() {
        LinearLayout c = card();
        c.addView(text("VPN WireGuard", 20, TXT, true));
        JSONObject meta = vpnMeta();
        boolean up = isVpnConnected();
        c.addView(text(!vpnEncFile().exists()
                ? "ما في إعداد مستورد لسا. هالنسخة العامة ما فيها أي VPN جاهز ولا مفاتيح حدا — حط إعداد WireGuard تبعك (من Proton VPN المجاني مثلاً) وبيتخزن مشفر على جهازك بس."
                : "الإعداد: " + (meta == null ? "WireGuard" : meta.optString("name"))
                        + (meta == null || meta.optString("endpoint").isEmpty() ? ""
                                : "\nالخادم: " + meta.optString("endpoint"))
                        + "\nالحالة: " + (vpnConnecting ? "عم يتصل..."
                                : up ? "متصل 🟢" : "فاصل 🔴")
                        + (!up && !vpnLastError.isEmpty()
                                ? "\nآخر خطأ: " + vpnLastError : "")
                        + (lastCountry.isEmpty() ? ""
                                : "\nدولة IP: " + lastCountryName + " (" + lastCountry + ")"
                                        + (lastIp.isEmpty() ? "" : " · " + lastIp)),
                14, MUT, false));
        // الزر لنفقنا نحنا بس: VPN خارجي شغال ما بينحسب اتصالنا
        boolean ownUp = ownTunnelUp && up;
        if (up && !ownUp)
            c.addView(text("في VPN خارجي متصل هلّق. كبس اتصل حتى يشتغل نفق Muse Hub الكامل بداله.",
                    13, MUT, false));
        Button toggle = button(ownUp ? "افصل VPN" : "اتصل VPN", !ownUp);
        toggle.setOnClickListener(v -> { if (ownUp) vpnSetState(false, false); else connectVpn(); });
        c.addView(toggle);
        Button importFile = button("استورد ملف إعداد .conf", false);
        importFile.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try { startActivityForResult(i, REQ_CONF); }
            catch (Exception e) { toast("ما في مدير ملفات"); }
        });
        c.addView(importFile);
        Button paste = button("الصق إعداد WireGuard", false);
        paste.setOnClickListener(v -> {
            EditText in = input("[Interface]\nPrivateKey = ...");
            in.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            in.setMinLines(6);
            new KhDialog.Builder(this)
                    .setTitle("الصق إعداد WireGuard")
                    .setMessage("المفتاح بيتخزن مشفر على جهازك بس وما بينعرض أبداً.")
                    .setView(in)
                    .setPositiveButton("احفظ", (d, w) -> {
                        String cfg = in.getText().toString().trim();
                        new Thread(() -> {
                            try {
                                saveVpnConfig(cfg, "WireGuard");
                                runOnUiThread(() -> { toast("انحفظ مشفر ✅ عم نتصل..."); showTab(1); if (ownTunnelUp) reconnectVpnForGate(); else connectVpn(); });
                            } catch (Exception e) {
                                runOnUiThread(() ->
                                        toast("إعداد غير صالح: " + e.getMessage()));
                            }
                        }).start();
                    })
                    .setNegativeButton("إلغاء", null).show();
        });
        c.addView(paste);
        if (vpnEncFile().exists()) {
            Button check = button("افحص دولة IP هلّق", false);
            check.setOnClickListener(v -> {
                lastCountryAt = 0;
                if (!isVpnConnected()) {
                    toast("VPN فاصل — ما منفحص الدولة بلا VPN حتى ما ينكشف IP الحقيقي");
                    return;
                }
                checkCountry((ok, code) -> toast(ok
                        ? "الدولة: " + lastCountryName + " (" + code + ")"
                        : "فشل الفحص من كل المصادر"));
            });
            c.addView(check);
            Button del = button("احذف إعداد VPN", false);
            del.setOnClickListener(v -> new KhDialog.Builder(this)
                    .setTitle("احذف إعداد VPN؟")
                    .setMessage("بينحذف الإعداد المشفر من جهازك نهائياً.")
                    .setPositiveButton("احذف", (d, w) -> {
                        vpnSetState(false, false);
                        vpnEncFile().delete(); vpnMetaFile().delete();
                        showTab(1);
                    })
                    .setNegativeButton("إلغاء", null).show());
            c.addView(del);
        }

        LinearLayout r = card();
        r.addView(text("تزييف المنطقة", 20, TXT, true));
        r.addView(text("وقت نيويورك هلّق: " + nyTime()
                + "\nالنسخ المستنسخة بتشوف America/New_York ولغة إنجليزية أمريكية جوّاتها، ووقت هاتفك ما بينلمس. وبوابة الفتح ما بتفتح نسخة إلا وVPN شغال ودولة IP أمريكا مؤكدة، فالوقت والموقع بيضلوا متطابقين."
                + "\nبصراحة: هاد أقوى ما بينعمل من طرف التطبيق، مو اختفاء كامل — شريحة الاتصال وبصمة الجهاز وفحص توقيع بعض التطبيقات ممكن تكشف رغم كل شي.",
                14, MUT, false));
        r.addView(text("الحماية إلزامية متل مكتب خضر الخاص، بلا مفتاح إطفاء: النسخ مخفية بلا أيقونة برا Muse Hub وبتتفتح من جوا بس، بوقت نيويورك ولغة أمريكية جوّاتها وبلا صلاحيات موقع/هاتف/SMS من الأساس. البوابة ما بتفتح نسخة إلا وVPN كامل شغال ودولة IP أمريكا مؤكدة وحارس الإشعارات مفعّل، وIP بيتجدّد عند الفتح إذا مرق ١٠ دقايق. وVPN فاصل يعني صفر نت بكل التطبيق: بريد ورقم وتحديث بيوقفوا فوراً حتى ما يطلع IP الحقيقي.",
                13, MUT, false));
        boolean guardOn = notifGuardOn();
        r.addView(text(guardOn ? "✅ حارس إشعارات Muse Hub مفعّل"
                : "❌ حارس إشعارات Muse Hub مو مفعّل — النسخ ما بتفتح قبل تفعيله مرة وحدة",
                14, guardOn ? OK : BAD, true));
        if (!guardOn) {
            Button g = button("فعّل حارس الإشعارات", false);
            g.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(
                            "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                } catch (Exception ignored) { }
            });
            r.addView(g);
        }
        r.addView(text("VPN كامل إجبارياً (كل الترافيك جوّا النفق 0.0.0.0/0 وDNS جوّا النفق)، وإذا فصل لحاله بيرجع يتصل كل ٢.٥ ثانية، وإذا طفيته بإيدك بيضل طافي والنت واقف بالتطبيق. أندرويد بيسمح بـVPN واحد بس بنفس الوقت، فإذا VPN تاني شغال ما منقدر نجدّد IP ولا نضمن إنه كامل مو مقسّم.",
                12, MUT, false));
    }

    // ---------- استنساخ أيقوني ----------
    JSONArray clonesMeta() {
        try { return new JSONArray(prefs.getString("clones", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    void saveClonesMeta(JSONArray arr) {
        prefs.edit().putString("clones", arr.toString()).apply();
    }

    File clonesDir() {
        File d = new File(getFilesDir(), "clones");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    void setCloneStatus(String s) {
        runOnUiThread(() -> { if (cloneStatus != null) cloneStatus.setText(s); });
    }

    /** خلية أيقونة: صورة التطبيق + اسمه تحتها، متل درج التطبيقات. */
    LinearLayout iconCell(Drawable icon, String label, String sub) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setBackground(softBg(28));
        cell.setElevation(dp(1));
        cell.setPadding(dp(6), dp(14), dp(6), dp(10));
        pressAnim(cell);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        cell.addView(iv, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView name = text(label, 12, TXT, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cell.addView(name);
        if (sub != null && !sub.isEmpty()) {
            TextView s = text(sub, 10, MUT, false);
            s.setGravity(Gravity.CENTER);
            s.setMaxLines(1);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(s);
        }
        return cell;
    }

    void addToGrid(GridLayout grid, View cell) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = 0;
        lp.height = GridLayout.LayoutParams.WRAP_CONTENT;
        lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        cell.setLayoutParams(lp);
        grid.addView(cell);
    }

    void showClone() {
        addSecurityCard();
        LinearLayout head = card();
        head.addView(text("كبس أيقونة أي تطبيق لتعمل نسخة تانية مخفية جنب الأصل، بحساب تاني وبيانات لحالها وبلا أيقونة برا Muse Hub. النسخة بوقت نيويورك جوّاتها وبتتفتح من هون بس ببوابة VPN الأمريكي وحارس الإشعارات.",
                13, MUT, false));
        cloneStatus = text("", 13, OK, true);
        head.addView(cloneStatus);

        // نسخي
        JSONArray metas = clonesMeta();
        List<JSONObject> mine = new ArrayList<>();
        for (int i = 0; i < metas.length(); i++) {
            JSONObject m = metas.optJSONObject(i);
            if (m == null) continue;
            try {
                getPackageManager().getPackageInfo(m.optString("clonePkg"), 0);
                mine.add(m);
            } catch (Exception ignored) { }
        }
        if (!mine.isEmpty()) {
            LinearLayout c = card();
            c.addView(text("نسخي — كبس لتفتح من البوابة، كبسة طويلة للترقية/الحذف", 16, TXT, true));
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(3);
            c.addView(grid);
            for (JSONObject m : mine) {
                final String clonePkg = m.optString("clonePkg");
                final String label = m.optString("label", clonePkg);
                Drawable icon;
                try {
                    icon = getPackageManager().getApplicationIcon(clonePkg);
                } catch (Exception e) {
                    icon = getPackageManager().getDefaultActivityIcon();
                }
                LinearLayout cell = iconCell(icon, label, cloneReady(clonePkg)
                        ? "مخفية · بوابة VPN" : "قديمة — رقّيها بلا حذف");
                cell.setOnClickListener(v -> gateOpenClone(clonePkg, label));
                cell.setOnLongClickListener(v -> {
                    new KhDialog.Builder(this)
                            .setTitle(label)
                            .setMessage(cloneReady(clonePkg)
                                    ? "نسخة مخفية جاهزة. احذفها؟ بينحذف التطبيق وبياناته من النظام."
                                    : "نسخة قديمة ظاهرة أو بلا وسيط نيويورك. رقّيها بمكانها بلا حذف وبياناتها بتضل، أو احذفها نهائياً.")
                            .setNeutralButton("⬆️ رقّيها بلا حذف",
                                    (d, w) -> upgradeOldCloneInPlace(findCloneMeta(clonePkg)))
                            .setPositiveButton("احذف", (d, w) -> {
                                try {
                                    startActivity(new Intent(Intent.ACTION_DELETE,
                                            Uri.parse("package:" + clonePkg)));
                                } catch (Exception ignored) { }
                            })
                            .setNegativeButton("إلغاء", null).show();
                    return true;
                });
                addToGrid(grid, cell);
            }
        }

        // كل التطبيقات
        LinearLayout c = card();
        c.addView(text("تطبيقاتك — كبس أيقونة للاستنساخ", 16, TXT, true));
        EditText search = input("ابحث عن تطبيق...");
        c.addView(search);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        c.addView(grid);
        c.addView(text("النسخة بتبدأ فاضية بلا بيانات الأصل، وما بيجيها تحديثات متجر. واتساب ممنوع استنساخه لأنه بيحظر، وتطبيقات البنوك وPlay Integrity غالباً بترفض تشتغل منسوخة.",
                12, MUT, false));

        PackageManager pm = getPackageManager();
        java.util.Set<String> clonePkgs = new java.util.HashSet<>();
        JSONArray allMetas = clonesMeta();
        for (int i = 0; i < allMetas.length(); i++) {
            JSONObject m = allMetas.optJSONObject(i);
            if (m != null) clonePkgs.add(m.optString("clonePkg"));
        }
        List<ApplicationInfo> apps = new ArrayList<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (ai.packageName.equals(getPackageName())) continue;
            if (clonePkgs.contains(ai.packageName)) continue;
            if (pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
            apps.add(ai);
        }
        Collections.sort(apps, (x, y) -> String.valueOf(pm.getApplicationLabel(x))
                .compareToIgnoreCase(String.valueOf(pm.getApplicationLabel(y))));

        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            grid.removeAllViews();
            String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            int shown = 0;
            for (ApplicationInfo ai : apps) {
                String label = String.valueOf(pm.getApplicationLabel(ai));
                if (!q.isEmpty() && !label.toLowerCase(Locale.ROOT).contains(q)
                        && !ai.packageName.toLowerCase(Locale.ROOT).contains(q))
                    continue;
                if (++shown > 120) break;
                Drawable icon;
                try { icon = pm.getApplicationIcon(ai); }
                catch (Exception e) { icon = pm.getDefaultActivityIcon(); }
                boolean split = ai.splitSourceDirs != null
                        && ai.splitSourceDirs.length > 0;
                LinearLayout cell = iconCell(icon, label,
                        split ? "مقسم · بيننسخ كله" : "كبس للنسخ");
                final ApplicationInfo fai = ai;
                cell.setOnClickListener(v -> confirmClone(fai, label));
                addToGrid(grid, cell);
            }
            if (shown == 0)
                grid.addView(text("ما لقينا تطبيق بهالاسم", 13, MUT, false));
        };
        fill[0].run();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { fill[0].run(); }
            public void afterTextChanged(Editable s) { }
        });
    }

    void confirmClone(ApplicationInfo ai, String label) {
        if (ai.packageName.contains("whatsapp")) {
            toast("واتساب ما بيننسخ: بيكشف النسخ المعدلة وبيحظر الرقم");
            return;
        }
        new KhDialog.Builder(this)
                .setTitle("استنسخ " + label + "؟")
                .setMessage("بينعمل نسخة تانية جنب الأصل بحساب وبيانات لحالها"
                        + " وبوقت نيويورك جوّاتها ومخفية بلا أيقونة برا Muse Hub وبلا صلاحيات موقع/هاتف/SMS، وبتتفتح من جوا بس ببوابة VPN الأمريكي."
                        + " البيانات ما بتنتقل، والنسخة ما بيجيها تحديثات متجر، وبعض التطبيقات (بنوك/Play Integrity) ممكن ترفض تشتغل منسوخة.")
                .setPositiveButton("استنسخ", (d, w) -> cloneApp(ai, label))
                .setNegativeButton("إلغاء", null).show();
    }

    boolean ensureInstallPermission() {
        if (Build.VERSION.SDK_INT >= 26
                && !getPackageManager().canRequestPackageInstalls()) {
            toast("اسمح بالتثبيت من Muse Hub أولاً، وبعدها ارجع كبس");
            try {
                startActivity(new Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) { }
            return false;
        }
        return true;
    }

    void cloneApp(final ApplicationInfo ai, final String label) {
        final String pkg = ai.packageName;
        try {
            PackageInfo self = getPackageManager().getPackageInfo(pkg, 0);
            if (self.sharedUserId != null && !self.sharedUserId.isEmpty()) {
                toast("هالتطبيق مربوط بهوية مشتركة وما بيننسخ جنب الأصل");
                return;
            }
        } catch (Exception ignored) { }
        if (!ensureInstallPermission()) return;
        final List<String> sources = new ArrayList<>();
        sources.add(ai.sourceDir);
        if (ai.splitSourceDirs != null)
            for (String sp : ai.splitSourceDirs) if (sp != null) sources.add(sp);
        long need = 0;
        for (String sp : sources) need += new File(sp).length();
        if (clonesDir().getUsableSpace() < need * 2 + 50L * 1048576) {
            toast("المساحة ما بتكفي للنسخ والتثبيت، فضّي مساحة أولاً");
            return;
        }
        final boolean tz = true; // إلزامي متل الخاصة
        setCloneStatus("عم ننسخ " + label + " ... استنى شوي");
        new Thread(() -> {
            List<File> outs = new ArrayList<>();
            try {
                PackageManager pm = getPackageManager();
                String newPkg = KhClone.mutatePackage(pkg, p -> {
                    try { pm.getPackageInfo(p, 0); return true; }
                    catch (Exception e) { return false; }
                });
                if (newPkg == null) throw new Exception("ما لقينا اسم حزمة فاضي");
                File[] srcFiles = new File[sources.size()];
                for (int i = 0; i < sources.size(); i++)
                    srcFiles[i] = new File(sources.get(i));
                Map<String, String> renames =
                        KhClone.collectRenamesFor(srcFiles, pkg, newPkg);
                String stamp = String.valueOf(System.currentTimeMillis());
                long total = 0;
                for (int i = 0; i < sources.size(); i++) {
                    setCloneStatus("عم ننسخ " + label + " — جزء " + (i + 1)
                            + "/" + sources.size() + " ...");
                    File out = new File(clonesDir(), "clone-" + stamp
                            + (i == 0 ? "" : "-split" + i) + ".apk");
                    KhClone.cloneApk(this, new File(sources.get(i)), pkg, newPkg, out,
                            (ai.flags & ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS) != 0,
                            renames, true, tz && i == 0);
                    if (i == 0) {
                        PackageInfo info = pm.getPackageArchiveInfo(
                                out.getAbsolutePath(), 0);
                        if (info == null || !newPkg.equals(info.packageName))
                            throw new Exception("فحص النسخة فشل");
                        PackageInfo full = pm.getPackageArchiveInfo(
                                out.getAbsolutePath(),
                                PackageManager.GET_PROVIDERS
                                        | PackageManager.GET_PERMISSIONS);
                        java.util.Set<String> origIds = new java.util.HashSet<>();
                        try {
                            PackageInfo orig = pm.getPackageInfo(pkg,
                                    PackageManager.GET_PROVIDERS
                                            | PackageManager.GET_PERMISSIONS);
                            if (orig.providers != null)
                                for (android.content.pm.ProviderInfo pr : orig.providers)
                                    if (pr.authority != null)
                                        for (String au : pr.authority.split(";"))
                                            origIds.add(au.trim());
                            if (orig.permissions != null)
                                for (android.content.pm.PermissionInfo pe : orig.permissions)
                                    if (pe.name != null) origIds.add(pe.name);
                        } catch (Exception ignored) { }
                        if (full != null && full.providers != null)
                            for (android.content.pm.ProviderInfo pr : full.providers)
                                if (pr.authority != null)
                                    for (String au : pr.authority.split(";"))
                                        if (au.equals(pkg) || au.startsWith(pkg + ".")
                                                || origIds.contains(au.trim()))
                                            throw new Exception(
                                                    "تعارض authority مع الأصل: " + au);
                        if (full != null && full.permissions != null)
                            for (android.content.pm.PermissionInfo pe : full.permissions)
                                if (pe.name != null && (pe.name.equals(pkg)
                                        || pe.name.startsWith(pkg + ".")
                                        || origIds.contains(pe.name)))
                                    throw new Exception(
                                            "تعارض permission مع الأصل: " + pe.name);
                    }
                    outs.add(out);
                    total += out.length();
                }
                JSONArray metas = clonesMeta();
                JSONObject meta = new JSONObject();
                meta.put("pkg", pkg);
                meta.put("clonePkg", newPkg);
                meta.put("label", label);
                meta.put("size", total);
                meta.put("hidden", true);
                meta.put("tzWrap", true);
                meta.put("tzWrapV", 6);
                JSONArray files = new JSONArray();
                for (File f : outs) files.put(f.getName());
                meta.put("files", files);
                metas.put(meta);
                saveClonesMeta(metas);
                setCloneStatus("جهزت نسخة " + label + " — أكد التثبيت من نافذة النظام");
                installApkFiles(outs, newPkg, false);
            } catch (Throwable e) {
                for (File f : outs) try { f.delete(); } catch (Exception ignored) { }
                String msg = e instanceof OutOfMemoryError
                        ? "ذاكرة الهاتف ما كفت لنسخ هالتطبيق الكبير، سكّر تطبيقات وجرّب تاني"
                        : "فشل النسخ: " + (e.getMessage() == null
                                ? e.toString() : e.getMessage());
                setCloneStatus(msg);
                runOnUiThread(() -> toast(msg));
            }
        }).start();
    }

    void installApkFiles(final List<File> files, final String newPkg,
                         final boolean isUpdate) {
        if (!ensureInstallPermission()) return;
        new Thread(() -> {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            int sessionId = -1;
            try {
                PackageInstaller.SessionParams params =
                        new PackageInstaller.SessionParams(
                                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                long total = 0;
                for (File f : files) total += f.length();
                if (total > 0) params.setSize(total);
                if (Build.VERSION.SDK_INT >= 26 && newPkg != null && !newPkg.isEmpty())
                    params.setAppPackageName(newPkg);
                sessionId = installer.createSession(params);
                try (PackageInstaller.Session session =
                        installer.openSession(sessionId)) {
                    java.util.Set<String> used = new java.util.HashSet<>();
                    for (File f : files) {
                        String name = f.getName();
                        int i = 1;
                        while (!used.add(name)) name = (i++) + "-" + f.getName();
                        try (InputStream in = new FileInputStream(f);
                             OutputStream out = session.openWrite(name, 0, f.length())) {
                            byte[] buf = new byte[65536]; int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                            session.fsync(out);
                        }
                    }
                    Intent status = new Intent(this, MainActivity.class);
                    status.setAction("com.khderoffice.publicapp.INSTALL_STATUS");
                    status.setData(Uri.parse("publicinstall://"
                            + (isUpdate ? "update/" : "clone/") + sessionId));
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
                    PendingIntent pi = PendingIntent.getActivity(
                            this, sessionId, status, flags);
                    session.commit(pi.getIntentSender());
                }
                runOnUiThread(() -> toast(isUpdate
                        ? "أكد تثبيت التحديث من نافذة النظام"
                        : "أكد تثبيت النسخة التانية من نافذة النظام"));
            } catch (Throwable e) {
                try { if (sessionId >= 0) installer.abandonSession(sessionId); }
                catch (Exception ignored) { }
                String msg = (isUpdate ? "فشل تثبيت التحديث: " : "فشل تثبيت النسخة: ")
                        + (e.getMessage() == null ? e.toString() : e.getMessage());
                if (isUpdate) setUpdateStatus(msg); else setCloneStatus(msg);
                runOnUiThread(() -> toast(msg));
            }
        }).start();
    }

    // ---------- تحديث Muse Hub من جوا التطبيق ----------
    long currentVersionCode() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) { return 0; }
    }

    String currentVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (Exception e) { return "?"; }
    }

    void setUpdateStatus(String s) {
        runOnUiThread(() -> { if (updateStatus != null) updateStatus.setText(s); });
    }

    void showUpdate() {
        LinearLayout c = card();
        c.addView(text("تحديث Muse Hub", 20, TXT, true));
        c.addView(text("نسختك الحالية: " + currentVersionName()
                + " (" + currentVersionCode() + ")", 15, TXT, true));
        long last = prefs.getLong("lastUpdateCheck", 0);
        String lastTxt = last == 0 ? "ما انفحص لسا"
                : new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(last));
        updateStatus = text("آخر فحص: " + lastTxt
                + "\nالتطبيق بيفحص لحاله كل ٦ ساعات، وفيك تفحص هلق بإيدك.",
                14, MUT, false);
        c.addView(updateStatus);
        Button check = button("افحص التحديث هلق", true);
        check.setOnClickListener(v -> checkForUpdate(true));
        c.addView(check);
        c.addView(text("كيف بيشتغل: بينزّل النسخة الجديدة من قناة Muse Hub الرسمية، "
                + "وبيتحقق من بصمة SHA-256 ومن نفس توقيع التطبيق ومن رقم الإصدار "
                + "قبل ما يطلب التثبيت. التثبيت بيصير فوق نسختك وبياناتك بتضل، "
                + "وأندرويد بيطلب تأكيدك بنافذة النظام. إذا البصمة أو التوقيع "
                + "ما طابقوا، التحديث بينرفض وما بينثبت شي.", 13, MUT, false));
    }

    void maybeAutoCheckUpdate() {
        if (!isVpnConnected()) return; // صفر نت بلا VPN، ولو فحص تحديث
        long last = prefs.getLong("lastUpdateCheck", 0);
        if (System.currentTimeMillis() - last < 6L * 3600 * 1000) return;
        new Thread(() -> {
            try { Thread.sleep(2500); } catch (InterruptedException ignored) { }
            checkForUpdate(false);
        }).start();
    }

    void checkForUpdate(final boolean manual) {
        if (!isVpnConnected()) {
            if (manual) {
                setUpdateStatus("VPN فاصل — وقفنا النت بالتطبيق حمايةً إلك. شغّل VPN وارجع افحص.");
                toast("VPN فاصل — ما في نت بالتطبيق حتى يرجع");
            }
            return;
        }
        if (updateBusy) {
            if (manual) toast("في فحص أو تنزيل تحديث شغال، استنى شوي");
            return;
        }
        updateBusy = true;
        prefs.edit().putLong("lastUpdateCheck", System.currentTimeMillis()).apply();
        if (manual) setUpdateStatus("عم نفحص قناة التحديث ...");
        new Thread(() -> {
            try {
                JSONObject m = fetchUpdateManifest();
                long code = m.optLong("versionCode", 0);
                String name = m.optString("versionName", "");
                if (code <= currentVersionCode()) {
                    String msg = "نسختك هي الأحدث ✅ " + currentVersionName()
                            + " (" + currentVersionCode() + ")";
                    setUpdateStatus(msg);
                    if (manual) runOnUiThread(() -> toast(msg));
                    return;
                }
                String notes = m.optString("notes", "");
                setUpdateStatus("في تحديث جديد: " + name + " (" + code + ")");
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    new KhDialog.Builder(this)
                            .setTitle("⬆️ تحديث Muse Hub " + name)
                            .setMessage((notes.isEmpty() ? "نسخة جديدة جاهزة." : notes)
                                    + "\n\nبينزّل وبيتحقق من البصمة والتوقيع، "
                                    + "وبعدين أندرويد بيطلب تأكيد التثبيت فوق نسختك.")
                            .setPositiveButton("نزّل وثبّت",
                                    (d, w) -> downloadAndInstallUpdate(m))
                            .setNegativeButton("بعدين", null).show();
                });
            } catch (Throwable e) {
                String msg = "فشل فحص التحديث: "
                        + (e.getMessage() == null ? e.toString() : e.getMessage());
                setUpdateStatus(msg);
                if (manual) runOnUiThread(() -> toast(msg));
            } finally {
                updateBusy = false;
            }
        }).start();
    }

    JSONObject fetchUpdateManifest() throws Exception {
        requireVpnNet();
        HttpURLConnection cn = (HttpURLConnection) new URL(
                UPDATE_MANIFEST_URL + "?t=" + System.currentTimeMillis()).openConnection();
        cn.setConnectTimeout(15000); cn.setReadTimeout(20000);
        cn.setInstanceFollowRedirects(true);
        cn.setRequestProperty("Accept", "application/json");
        cn.setRequestProperty("Cache-Control", "no-cache");
        cn.setRequestProperty("User-Agent", "MuseHub/" + currentVersionName());
        int rc = cn.getResponseCode();
        if (rc != 200) throw new Exception("قناة التحديث ردت " + rc);
        URL fin = cn.getURL();
        if (!"https".equals(fin.getProtocol()) || !UPDATE_HOST.equals(fin.getHost()))
            throw new Exception("رابط التحديث تحوّل لمكان غير رسمي، انرفض");
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                cn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        JSONObject m = new JSONObject(sb.toString());
        String apkUrl = m.optString("apkUrl", "");
        URL u = new URL(apkUrl);
        if (!"https".equals(u.getProtocol()) || !UPDATE_HOST.equals(u.getHost())
                || !"/MuseHub.apk".equals(u.getPath()))
            throw new Exception("رابط ملف التحديث مو رسمي، انرفض");
        String sha = m.optString("sha256", "").toLowerCase(Locale.US);
        if (!sha.matches("[0-9a-f]{64}"))
            throw new Exception("بصمة التحديث ناقصة، انرفض");
        m.put("sha256", sha);
        return m;
    }

    String sha256Hex(byte[] data) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }

    String sha256Hex(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }

    java.util.Set<String> signingDigests(PackageInfo pi) throws Exception {
        java.util.Set<String> out = new java.util.HashSet<>();
        Signature[] sigs = null;
        if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
            SigningInfo si = pi.signingInfo;
            sigs = si.hasMultipleSigners() ? si.getApkContentsSigners()
                    : si.getSigningCertificateHistory();
        } else if (pi.signatures != null) {
            sigs = pi.signatures;
        }
        if (sigs != null)
            for (Signature s : sigs) out.add(sha256Hex(s.toByteArray()));
        return out;
    }

    void downloadAndInstallUpdate(final JSONObject m) {
        if (!isVpnConnected()) {
            toast("VPN فاصل — وقفنا النت بالتطبيق حمايةً إلك");
            return;
        }
        if (updateBusy) { toast("في تحديث شغال، استنى شوي"); return; }
        if (!ensureInstallPermission()) return;
        updateBusy = true;
        final long code = m.optLong("versionCode", 0);
        final String name = m.optString("versionName", "");
        new Thread(() -> {
            File part = null;
            try {
                File dir = new File(getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                part = new File(dir, "MuseHub-" + code + ".apk.part");
                File apk = new File(dir, "MuseHub-" + code + ".apk");
                setUpdateStatus("عم ننزّل تحديث " + name + " ... ٠٪");
                HttpURLConnection cn = (HttpURLConnection)
                        new URL(m.getString("apkUrl")).openConnection();
                cn.setConnectTimeout(20000); cn.setReadTimeout(60000);
                cn.setInstanceFollowRedirects(true);
                cn.setRequestProperty("User-Agent", "MuseHub/" + currentVersionName());
                int rc = cn.getResponseCode();
                if (rc != 200) throw new Exception("تنزيل التحديث رد " + rc);
                URL fin = cn.getURL();
                if (!"https".equals(fin.getProtocol()) || !UPDATE_HOST.equals(fin.getHost()))
                    throw new Exception("التنزيل تحوّل لمكان غير رسمي، انرفض");
                long total = cn.getContentLengthLong();
                if (total <= 0) total = m.optLong("size", 0);
                long done = 0; int lastPct = -1;
                try (InputStream in = cn.getInputStream();
                     OutputStream out = new FileOutputStream(part)) {
                    byte[] buf = new byte[65536]; int n;
                    while ((n = in.read(buf)) > 0) {
                        requireVpnNet(); // فصل VPN بنص التنزيل = وقف وحذف الجزئي
                        out.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int pct = (int) (done * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                setUpdateStatus("عم ننزّل تحديث " + name
                                        + " ... " + pct + "٪");
                            }
                        }
                    }
                }
                long wantSize = m.optLong("size", 0);
                if (wantSize > 0 && part.length() != wantSize)
                    throw new Exception("حجم التحديث ما طابق، انرفض");
                setUpdateStatus("عم نتحقق من بصمة وتوقيع التحديث ...");
                if (!sha256Hex(part).equals(m.getString("sha256")))
                    throw new Exception("بصمة SHA-256 ما طابقت، انرفض التحديث");
                PackageManager pm = getPackageManager();
                int flags = Build.VERSION.SDK_INT >= 28
                        ? PackageManager.GET_SIGNING_CERTIFICATES
                        : PackageManager.GET_SIGNATURES;
                PackageInfo arch = pm.getPackageArchiveInfo(part.getAbsolutePath(), flags);
                if (arch == null || !getPackageName().equals(arch.packageName))
                    throw new Exception("ملف التحديث مو Muse Hub، انرفض");
                long archCode = Build.VERSION.SDK_INT >= 28
                        ? arch.getLongVersionCode() : arch.versionCode;
                if (archCode != code || archCode <= currentVersionCode())
                    throw new Exception("رقم إصدار التحديث ما طابق، انرفض");
                PackageInfo self = pm.getPackageInfo(getPackageName(), flags);
                java.util.Set<String> mine = signingDigests(self);
                java.util.Set<String> theirs = signingDigests(arch);
                boolean sameSigner = false;
                for (String d : theirs) if (mine.contains(d)) sameSigner = true;
                if (!sameSigner)
                    throw new Exception("توقيع التحديث مختلف عن توقيع التطبيق، انرفض");
                if (apk.exists()) apk.delete();
                if (!part.renameTo(apk)) throw new Exception("ما قدرنا نجهز ملف التحديث");
                part = null;
                setUpdateStatus("التحديث جاهز ومتحقق ✅ أكد التثبيت من نافذة النظام");
                List<File> files = new ArrayList<>();
                files.add(apk);
                installApkFiles(files, getPackageName(), true);
            } catch (Throwable e) {
                if (part != null) try { part.delete(); } catch (Exception ignored) { }
                String msg = "فشل التحديث: "
                        + (e.getMessage() == null ? e.toString() : e.getMessage());
                setUpdateStatus(msg);
                runOnUiThread(() -> toast(msg));
            } finally {
                updateBusy = false;
            }
        }).start();
    }

    // ---------- بريد مؤقت ----------
    static final String[] MAIL_DOMAINS = {
            "quietmeadow.in", "cedarhollow.in", "harborviewstudio.in",
            "northbridgeworks.one", "brightlanepapers.info"};

    String createMailSync() throws Exception {
        try {
            JSONArray domains = null;
            try {
                domains = httpJson("GET",
                        "https://mydisposable.email/api/v1/domains", null)
                        .optJSONArray("domains");
            } catch (Exception ignored) { }
            String domain = domains != null && domains.length() > 0
                    ? domains.optString(new Random().nextInt(domains.length()))
                    : MAIL_DOMAINS[new Random().nextInt(MAIL_DOMAINS.length)];
            String chars = "abcdefghijklmnopqrstuvwxyz0123456789";
            StringBuilder name = new StringBuilder("kh");
            Random r = new Random();
            for (int i = 0; i < 16; i++)
                name.append(chars.charAt(r.nextInt(chars.length())));
            String addr = name + "@" + domain;
            prefs.edit().putString("mailAddr", addr)
                    .putString("mailToken", "")
                    .putString("mailProvider", "mydisposable").apply();
            return addr;
        } catch (Exception primary) {
            JSONObject g = httpJson("GET",
                    "https://api.guerrillamail.com/ajax.php?f=get_email_address", null);
            String addr = g.getString("email_addr");
            prefs.edit().putString("mailAddr", addr)
                    .putString("mailToken", g.getString("sid_token"))
                    .putString("mailProvider", "guerrilla").apply();
            return addr;
        }
    }

    static String mailBodyOf(JSONObject o) {
        if (o == null) return "";
        for (String f : new String[]{"text", "textBody", "body", "content",
                "snippet", "preview", "excerpt", "html", "htmlBody", "bodyHtml"}) {
            String v = o.optString(f, "");
            if (!v.trim().isEmpty() && !"null".equals(v)) return stripHtml(v);
        }
        return "";
    }

    List<String[]> fetchInboxSync() throws Exception {
        String addr = prefs.getString("mailAddr", "");
        String token = prefs.getString("mailToken", "");
        List<String[]> out = new ArrayList<>();
        if ("mydisposable".equals(prefs.getString("mailProvider", ""))) {
            JSONObject m = httpRetry("https://mydisposable.email/api/v1/inbox?address="
                    + URLEncoder.encode(addr, "UTF-8"));
            JSONArray arr = m.optJSONArray("messages");
            if (arr != null) for (int i = 0; i < Math.min(arr.length(), 10); i++) {
                JSONObject msg = arr.getJSONObject(i);
                String body = mailBodyOf(msg);
                if (body.isEmpty() && !msg.optString("id").isEmpty()) {
                    try {
                        JSONObject full = httpRetry(
                                "https://mydisposable.email/api/v1/inbox/message?address="
                                        + URLEncoder.encode(addr, "UTF-8") + "&id="
                                        + URLEncoder.encode(msg.optString("id"), "UTF-8"));
                        JSONObject fm = full.optJSONObject("message");
                        body = mailBodyOf(fm == null ? full : fm);
                    } catch (Exception ignored) { }
                }
                out.add(new String[]{msg.optString("from", msg.optString("sender", "")),
                        stripHtml(msg.optString("subject", "")), body});
            }
            return out;
        }
        JSONObject m = httpJson("GET",
                "https://api.guerrillamail.com/ajax.php?f=get_email_list&offset=0&sid_token="
                        + URLEncoder.encode(token, "UTF-8"), null);
        JSONArray arr = m.optJSONArray("list");
        if (arr != null) for (int i = 0; i < Math.min(arr.length(), 10); i++) {
            JSONObject msg = arr.getJSONObject(i);
            String body = msg.optString("mail_body", "");
            try {
                JSONObject full = httpJson("GET",
                        "https://api.guerrillamail.com/ajax.php?f=fetch_email&email_id="
                                + URLEncoder.encode(msg.optString("mail_id"), "UTF-8")
                                + "&sid_token=" + URLEncoder.encode(token, "UTF-8"), null);
                if (!full.optString("mail_body", "").isEmpty())
                    body = full.optString("mail_body");
            } catch (Exception ignored) { }
            body = stripHtml(body);
            if (body.isEmpty()) body = msg.optString("mail_excerpt");
            out.add(new String[]{msg.optString("mail_from"),
                    stripHtml(msg.optString("mail_subject")), body});
        }
        return out;
    }

    void showMail() {
        LinearLayout c = card();
        c.addView(text("بريد مؤقت", 20, TXT, true));
        String addr = prefs.getString("mailAddr", "");
        final TextView addrTv = text(addr.isEmpty() ? "لسا ما عملت بريد" : addr,
                16, TXT, true);
        addrTv.setTextIsSelectable(true);
        c.addView(addrTv);
        final TextView codeTv = text("", 30, OK, true);
        codeTv.setGravity(Gravity.CENTER);
        codeTv.setTextIsSelectable(true);
        c.addView(codeTv);
        final Button copyCode = button("انسخ الكود", true);
        copyCode.setVisibility(View.GONE);
        copyCode.setOnClickListener(v -> copy("code", lastMailCode));
        c.addView(copyCode);
        final TextView inbox = text("", 13, MUT, false);
        inbox.setTextIsSelectable(true);
        Button make = button("اعمل بريد مؤقت جديد", true);
        Button copyAddr = button("انسخ العنوان", false);
        Button refresh = button("حدّث الرسائل", false);
        final Runnable[] refreshRef = new Runnable[1];
        refreshRef[0] = () -> {
            if (prefs.getString("mailAddr", "").isEmpty()) {
                toast("اعمل بريد أول"); return;
            }
            final int gen = ++mailGen;
            if (inbox.getText().length() == 0) inbox.setText("عم يجيب...");
            new Thread(() -> {
                try {
                    List<String[]> msgs = fetchInboxSync();
                    StringBuilder sb = new StringBuilder();
                    String found = "", from = "";
                    if (msgs.isEmpty())
                        sb.append("ما في رسائل لسا — استنى شوي وحدّث تاني");
                    else for (String[] msg : msgs) {
                        String code = extractCode(msg[1] + "\n" + msg[2]);
                        if (found.isEmpty() && !code.isEmpty()) {
                            found = code; from = msg[0];
                        }
                        sb.append("• ").append(msg[0]).append("\n  ").append(msg[1]);
                        if (!code.isEmpty())
                            sb.append("\n  🔑 الكود: ").append(code);
                        sb.append("\n  ").append(msg[2].isEmpty()
                                ? "جسم الرسالة ما وصل بعد، عم نعيد كل ١٠ ثواني."
                                : msg[2].length() > 1200
                                        ? msg[2].substring(0, 1200) + "…" : msg[2])
                          .append("\n\n");
                    }
                    String out = sb.toString();
                    final String fc = found, ff = from;
                    runOnUiThread(() -> {
                        if (gen != mailGen || tab != 2) return;
                        inbox.setText(out);
                        if (!fc.isEmpty()) {
                            lastMailCode = fc;
                            codeTv.setText("الكود: " + fc
                                    + (ff.isEmpty() ? "" : "\n" + ff));
                            copyCode.setVisibility(View.VISIBLE);
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        if (gen == mailGen)
                            inbox.setText(e.getMessage() == null
                                    ? "فشل التحديث، جرّب تاني"
                                    : e.getMessage());
                    });
                }
            }).start();
        };
        make.setOnClickListener(v -> {
            addrTv.setText("عم يعمل...");
            new Thread(() -> {
                try {
                    String a = createMailSync();
                    lastMailCode = "";
                    runOnUiThread(() -> {
                        addrTv.setText(a);
                        codeTv.setText("");
                        copyCode.setVisibility(View.GONE);
                        inbox.setText("");
                        toast("جاهز ✅ انسخه واستعمله");
                        refreshRef[0].run();
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> addrTv.setText(e.getMessage() == null ? "فشل، جرّب مرة تانية (نت؟)" : e.getMessage()));
                }
            }).start();
        });
        c.addView(make);
        copyAddr.setOnClickListener(v -> copy("mail", prefs.getString("mailAddr", "")));
        c.addView(copyAddr);
        refresh.setOnClickListener(v -> refreshRef[0].run());
        c.addView(refresh);
        c.addView(inbox);
        c.addView(text("الرسائل بتتحدث لحالها كل ١٠ ثواني وانت بهالشاشة، والكود بيبين كبير فوق وبيننسخ بضغطة. الصندوق عام لمن يعرف العنوان وبيحذف بعد يوم، فلا تستعمله لحساب مهم ولا كلمة سر.",
                12, MUT, false));
        if (!addr.isEmpty()) {
            refreshRef[0].run();
            mailPolling = true;
            new Thread(() -> {
                while (mailPolling && tab == 2) {
                    try { Thread.sleep(10000); } catch (Exception e) { return; }
                    if (mailPolling && tab == 2)
                        runOnUiThread(() -> { if (tab == 2) refreshRef[0].run(); });
                }
            }).start();
        }
    }

    // ---------- رقم مؤقت ----------
    JSONObject mcpCall(String tool, JSONObject args) throws Exception {
        JSONObject params = new JSONObject();
        params.put("name", tool); params.put("arguments", args);
        JSONObject req = new JSONObject();
        req.put("jsonrpc", "2.0"); req.put("id", 1);
        req.put("method", "tools/call"); req.put("params", params);
        JSONObject resp = httpJson("POST", "https://getvirtualphonenumber.com/mcp", req);
        return resp.getJSONObject("result").optJSONObject("structuredContent");
    }

    void showNumber() {
        LinearLayout c = card();
        c.addView(text("رقم مؤقت", 20, TXT, true));
        c.addView(text("أرقام عامة لاستقبال SMS جوّا التطبيق، متل البريد المؤقت",
                13, MUT, false));
        final TextView status = text("كبس الزر لتجيب أرقام شغالة هلّق", 13, MUT, false);
        c.addView(status);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        c.addView(list);
        final TextView inbox = text("", 13, TXT, false);
        inbox.setTextIsSelectable(true);
        Button fetch = button("جيب أرقام مؤقتة", true);
        fetch.setOnClickListener(v -> {
            status.setText("عم يجيب أرقام...");
            new Thread(() -> {
                try {
                    JSONObject sc = mcpCall("list_numbers",
                            new JSONObject().put("limit", 15));
                    JSONArray nums = sc == null ? null : sc.optJSONArray("numbers");
                    runOnUiThread(() -> {
                        if (tab != 3) return;
                        list.removeAllViews();
                        if (nums == null || nums.length() == 0) {
                            status.setText("ما في أرقام هلّق، جرّب بعد شوي");
                            return;
                        }
                        status.setText("أرقام شغالة: " + nums.length()
                                + " — انسخ واحد واستعمله، وبعدها حدّث الصندوق");
                        for (int i = 0; i < nums.length(); i++) {
                            JSONObject n = nums.optJSONObject(i);
                            if (n == null) continue;
                            final String number = n.optString("number");
                            LinearLayout row = new LinearLayout(this);
                            row.setOrientation(LinearLayout.VERTICAL);
                            row.setBackground(neuBg(22, true));
                            row.setPadding(dp(14), dp(10), dp(14), dp(10));
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.WRAP_CONTENT);
                            lp.setMargins(0, dp(5), 0, dp(5));
                            row.setLayoutParams(lp);
                            TextView numTv = text(number + " · "
                                    + n.optString("country"), 16, TXT, true);
                            numTv.setTextIsSelectable(true);
                            row.addView(numTv);
                            row.addView(text("آخر رسالة: "
                                    + n.optString("last_sms_ago", "-") + " · "
                                    + n.optInt("sms_total") + " رسالة", 12, MUT, false));
                            Button use = button("استعمل هالرقم وانسخه", false);
                            use.setOnClickListener(vv -> {
                                prefs.edit().putString("tempNumber", number).apply();
                                copy("number", number);
                                inbox.setText("الرقم المختار: " + number
                                        + "\nالصقه وين بدك الكود، وبعدها حدّث الصندوق هون");
                            });
                            row.addView(use);
                            list.addView(row);
                        }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> status.setText(e.getMessage() == null ? "فشل، جرّب مرة تانية (نت؟)" : e.getMessage()));
                }
            }).start();
        });
        c.addView(fetch);
        Button refresh = button("حدّث صندوق الرسائل", false);
        refresh.setOnClickListener(v -> {
            String number = prefs.getString("tempNumber", "");
            if (number.isEmpty()) { toast("اختر رقم أول"); return; }
            inbox.setText("عم يجيب الرسائل...");
            new Thread(() -> {
                try {
                    JSONObject sc = mcpCall("get_inbox", new JSONObject()
                            .put("number", number).put("limit", 10));
                    StringBuilder sb = new StringBuilder();
                    sb.append("الرقم: ").append(number).append("\n\n");
                    JSONArray msgs = null;
                    if (sc != null) {
                        msgs = sc.optJSONArray("messages");
                        if (msgs == null) msgs = sc.optJSONArray("sms");
                        if (msgs == null) msgs = sc.optJSONArray("inbox");
                    }
                    if (msgs == null || msgs.length() == 0)
                        sb.append("ما في رسائل لسا — استنى شوي وحدّث تاني");
                    else for (int i = 0; i < msgs.length(); i++) {
                        JSONObject m = msgs.optJSONObject(i);
                        if (m == null) continue;
                        String from = m.optString("from", "");
                        if (from.isEmpty() || "null".equals(from))
                            from = m.optString("service", "SMS");
                        String body = m.optString("text",
                                m.optString("body", m.optString("message", "")));
                        String when = m.optString("ago", m.optString("received", ""));
                        sb.append("• ").append(from).append("  ").append(when)
                          .append("\n  ").append(body).append("\n\n");
                    }
                    String out = sb.toString();
                    runOnUiThread(() -> { if (tab == 3) inbox.setText(out); });
                } catch (Exception e) {
                    runOnUiThread(() -> inbox.setText(e.getMessage() == null ? "فشل التحديث، جرّب تاني" : e.getMessage()));
                }
            }).start();
        });
        c.addView(refresh);
        Button copyCode = button("انسخ آخر كود من الصندوق", false);
        copyCode.setOnClickListener(v -> {
            String code = extractCode(inbox.getText().toString());
            if (!code.isEmpty()) copy("code", code);
            else toast("لسا ما في كود بالصندوق — حدّث أولاً");
        });
        c.addView(copyCode);
        String saved = prefs.getString("tempNumber", "");
        if (!saved.isEmpty())
            inbox.setText("الرقم المختار المحفوظ: " + saved
                    + " — حدّث الصندوق لتشوف الرسائل");
        c.addView(inbox);
        c.addView(text("⚠️ هالأرقام عامة ومشتركة: أي حدا بيقدر يقرأ رسائلها، والكود بيبين كامل ٣٠ دقيقة بس. منيحة لتجربة سريعة، ومو منيحة أبداً لحساب مهم أو بنك أو استرداد. كتير خدمات بترفض الأرقام العامة أصلاً، فإذا ما وصل الكود جرّب رقم تاني.",
                12, MUT, false));
        fetch.callOnClick();
    }
}
