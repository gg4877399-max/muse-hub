package com.khderoffice.publicapp;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.RSAKeyGenParameterSpec;
import java.util.*;
import java.util.zip.*;
import javax.security.auth.x500.X500Principal;

/**
 * Real on-device APK cloning (v4.8.0).
 *
 * How: copy the installed single APK, rename its package to a same-length
 * mutated name (so every binary structure keeps its offsets), rewrite
 * ONLY the exact package string plus the exact authorities/permissions
 * declared in the manifest (collected across all splits) in
 * AndroidManifest.xml, resources.arsc and binary res XML.
 * Dex files are copied byte-for-byte, never rewritten: v6.4.0 root
 * cause proven on the cloud phone with Muse 21.0.0.28.138 —
 * renaming the exact package string inside dex breaks the dex
 * string_ids sort order ('com.facebook.aurc' then
 * 'com.facebook.aura.action.ASSIST'), dex2oat verification fails
 * with "Out-of-order string_ids" and the clone crashes on open
 * ("Muse keeps stopping"). No same-length rename can preserve the
 * order when renamed authority/permission strings sit interleaved
 * among pkg.* strings, so dex stays identical and code that needs
 * the package reads it at runtime via getPackageName(). Class
 * names are never touched either. Native
 * .so files are copied byte-for-byte, baseline profiles are dropped
 * (their dex checksums no longer match), string-pool sorted flags are
 * cleared (renaming breaks sort order), dex checksums are fixed, the
 * old signature is stripped and the clone is re-signed with APK
 * Signature Scheme v2 using a key generated in AndroidKeyStore.
 * The clone then installs side-by-side as a second copy.
 *
 * Honest limits: split APKs are refused by the caller; apps that verify
 * their signing certificate / Play Integrity (WhatsApp, banking, DRM)
 * will refuse or ban — caller blocks WhatsApp and warns. Data does not
 * copy; the clone starts empty and gets no Play updates.
 */
public class KhClone {

    // ---------- package name mutation (same length) ----------
    public interface Exists { boolean exists(String pkg); }

    public static String mutatePackage(String pkg, Exists exists) {
        // mutate last alphabetic char of last segment, then walk left
        char[] c = pkg.toCharArray();
        for (int pos = c.length - 1; pos >= 0; pos--) {
            if (!Character.isLetter(c[pos])) continue;
            for (int step = 1; step < 26; step++) {
                char orig = c[pos];
                char repl = (char) (Character.isLowerCase(orig)
                        ? 'a' + (orig - 'a' + step) % 26
                        : 'A' + (orig - 'A' + step) % 26);
                if (repl == orig) continue;
                c[pos] = repl;
                String cand = new String(c);
                if (!cand.equals(pkg) && !exists.exists(cand)) return cand;
                c[pos] = orig;
            }
            // only mutate within last segment to keep it recognisable
            if (pkg.lastIndexOf('.') >= pos) break;
        }
        return null;
    }

    // ---------- AndroidKeyStore signing key ----------
    static Object[] signingKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        String alias = "public_clone_key";
        if (!ks.containsAlias(alias)) {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore");
            kpg.initialize(new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_SIGN)
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setAlgorithmParameterSpec(new RSAKeyGenParameterSpec(2048,
                            RSAKeyGenParameterSpec.F4))
                    .setCertificateSubject(new X500Principal(
                            "CN=Khder Office Public Clone,O=Local,C=XX"))
                    .setCertificateSerialNumber(java.math.BigInteger.ONE)
                    .setCertificateNotBefore(new Date(System.currentTimeMillis() - 86400000L))
                    .setCertificateNotAfter(new Date(
                            System.currentTimeMillis() + 20L * 365 * 24 * 3600 * 1000))
                    .build());
            kpg.generateKeyPair();
        }
        PrivateKey key = (PrivateKey) ks.getKey(alias, null);
        Certificate cert = ks.getCertificate(alias);
        return new Object[]{key, (X509Certificate) cert};
    }

    static boolean extractNativeLibs = true;
    static boolean pendingAddAppName = false;
    static Object[] cachedKey = null;
    static boolean cachedKeyIsSoftware = false;

    /** v6.3.0 authorities/permissions من كل الأجزاء المقسمة معاً:
     *  authority معرّف بالأساس ومستعمل بكود جزء مقسم لازم يتبدل
     *  بنفس الاسم بكل الأجزاء، وإلا النسخة بتسأل عن مزوّد الأصل. */
    public static Map<String, String> collectRenamesFor(File[] srcs,
                                                         String pkg, String newPkg) {
        Map<String, String> all = new LinkedHashMap<>();
        if (srcs != null) for (File src : srcs) {
            try { all.putAll(collectRenames(src, readCentral(src), pkg, newPkg)); }
            catch (Exception ignored) { }
        }
        return all;
    }

    public static void cloneApk(Context ctx, File src, String pkg, String newPkg,
                                File out, boolean extractNative) throws Exception {
        cloneApk(ctx, src, pkg, newPkg, out, extractNative, null, false);
    }

    public static void cloneApk(Context ctx, File src, String pkg, String newPkg,
                                File out, boolean extractNative,
                                Map<String, String> extraRenames) throws Exception {
        cloneApk(ctx, src, pkg, newPkg, out, extractNative, extraRenames, false);
    }

    /** v6.5.0 hideLauncher: النسخة ما إلها أيقونة برا مكتب خضر.
     *  فئة LAUNCHER بالمانيفست بتتحول لـDEFAULT، فالنسخة ما بتظهر
     *  باللانشر ولا بدرج التطبيقات، وبتتفتح بس من جوا مكتب خضر
     *  بمكوّن صريح (MAIN) وببوابة VPN ووقت نيويورك. */
    public static void cloneApk(Context ctx, File src, String pkg, String newPkg,
                                File out, boolean extractNative,
                                Map<String, String> extraRenames,
                                boolean hideLauncher) throws Exception {
        cloneApk(ctx, src, pkg, newPkg, out, extractNative, extraRenames,
                hideLauncher, false);
    }

    /** v6.6.0 tzWrap: وسيط وقت أمريكي جوّا النسخة نفسها. بينضاف
     *  dex صغير فيه كلاس Application وريث كلاس التطبيق الأصلي،
     *  بيفرض America/New_York وLocale أمريكي من attachBaseContext
     *  قبل أي كود بالتطبيق، فالنسخة بتشوف وقت أمريكا حتى لو وقت
     *  الهاتف سوري، بلا روت وبلا تغيير وقت الهاتف يدويًا. */
    public static void cloneApk(Context ctx, File src, String pkg, String newPkg,
                                File out, boolean extractNative,
                                Map<String, String> extraRenames,
                                boolean hideLauncher,
                                boolean tzWrap) throws Exception {
        extractNativeLibs = extractNative;
        // v6.0.0 مفتاح واحد لكل الأجزاء وكل النسخ: تبديل المفتاح بين
        // split وsplit أو بين نسخة ونسخة بيخلي الجلسة/إعادة التثبيت ترفض.
        if (cachedKey == null) {
            try {
                cachedKey = signingKey();
                ((X509Certificate) cachedKey[1]).checkValidity();
                cachedKeyIsSoftware = false;
            } catch (Throwable e) {
                cachedKey = softwareKey(ctx);
                cachedKeyIsSoftware = true;
            }
        }
        try {
            cloneApkCore(src, pkg, newPkg, out,
                    (PrivateKey) cachedKey[0], (X509Certificate) cachedKey[1],
                    extraRenames, hideLauncher, tzWrap);
        } catch (Throwable e) {
            if (cachedKeyIsSoftware) throw e instanceof Exception
                    ? (Exception) e : new Exception(e);
            // التوقيع نفسه فشل بمفتاح النظام: جرّب الاحتياطي مرة وحدة
            cachedKey = softwareKey(ctx);
            cachedKeyIsSoftware = true;
            cloneApkCore(src, pkg, newPkg, out,
                    (PrivateKey) cachedKey[0], (X509Certificate) cachedKey[1],
                    extraRenames, hideLauncher, tzWrap);
        }
    }

    static Object[] softwareKey(Context ctx) throws Exception {
        File f = new File(ctx.getFilesDir(), "clone-signing.p12");
        char[] pw = "public-clone-local".toCharArray();
        KeyStore ks = KeyStore.getInstance("PKCS12");
        if (f.exists()) {
            try {
                FileInputStream in = new FileInputStream(f);
                try { ks.load(in, pw); } finally { in.close(); }
                if (ks.containsAlias("clone")) {
                    X509Certificate old =
                            (X509Certificate) ks.getCertificate("clone");
                    old.checkValidity(); // v6.0.0 شهادة 1956 المنتهية تنرفض وتتولد من جديد
                    return new Object[]{ks.getKey("clone", pw), old};
                }
            } catch (Exception bad) {
                try { f.delete(); } catch (Exception ignored) { }
                ks = KeyStore.getInstance("PKCS12");
            }
        }
        ks.load(null, pw);
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();
        X509Certificate cert = selfSigned(kp);
        ks.setKeyEntry("clone", kp.getPrivate(), pw, new Certificate[]{cert});
        FileOutputStream os = new FileOutputStream(f);
        try { ks.store(os, pw); } finally { os.close(); }
        return new Object[]{kp.getPrivate(), cert};
    }

    // Minimal self-signed X.509 v3 cert (DER by hand; no BouncyCastle).
    static X509Certificate selfSigned(KeyPair kp) throws Exception {
        byte[] spki = kp.getPublic().getEncoded();
        byte[] name = derSeq(derSet(derSeq(derOid(new int[]{2,5,4,3}),
                derUtf8("Khder Office Clone"))));
        long now = System.currentTimeMillis();
        byte[] validity = derSeq(derUtc(new Date(now - 86400000L)),
                derUtc(new Date(now + 20L * 365 * 24 * 3600 * 1000)));
        byte[] alg = derSeq(derOid(new int[]{1,2,840,113549,1,1,11}), derNull());
        ByteArrayOutputStream tbs = new ByteArrayOutputStream();
        tbs.write(derExplicit(0, derInt(2)));
        tbs.write(derInt(1));
        tbs.write(alg); tbs.write(name); tbs.write(validity); tbs.write(name);
        tbs.write(spki);
        byte[] tbsB = derSeq(tbs.toByteArray());
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(kp.getPrivate()); sig.update(tbsB);
        byte[] cert = derSeq(tbsB, alg, derBitString(sig.sign()));
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(cert));
    }
    static byte[] derLen(int n) {
        if (n < 128) return new byte[]{(byte) n};
        if (n < 256) return new byte[]{(byte) 0x81, (byte) n};
        return new byte[]{(byte) 0x82, (byte) (n >> 8), (byte) n};
    }
    static byte[] derTlv(int tag, byte[] body) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag); o.write(derLen(body.length)); o.write(body);
        return o.toByteArray();
    }
    static byte[] derSeq(byte[]... parts) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] x : parts) o.write(x);
        return derTlv(0x30, o.toByteArray());
    }
    static byte[] derSet(byte[] x) throws Exception { return derTlv(0x31, x); }
    static byte[] derExplicit(int n, byte[] x) throws Exception {
        return derTlv(0xa0 + n, x);
    }
    static byte[] derInt(int v) throws Exception {
        return derTlv(0x02, new byte[]{(byte) v});
    }
    static byte[] derNull() { return new byte[]{0x05, 0x00}; }
    static byte[] derUtf8(String s) throws Exception {
        return derTlv(0x0c, s.getBytes(StandardCharsets.UTF_8));
    }
    static byte[] derBitString(byte[] b) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0); o.write(b);
        return derTlv(0x03, o.toByteArray());
    }
    static byte[] derUtc(Date d) throws Exception {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(
                "yyMMddHHmmss'Z'", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return derTlv(0x17, f.format(d).getBytes(StandardCharsets.US_ASCII));
    }
    static byte[] derOid(int[] arcs) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(arcs[0] * 40 + arcs[1]);
        for (int i = 2; i < arcs.length; i++) {
            int v = arcs[i];
            int[] stack = new int[5]; int sp = 0;
            stack[sp++] = v & 0x7f; v >>= 7;
            while (v > 0) { stack[sp++] = 0x80 | (v & 0x7f); v >>= 7; }
            while (sp > 0) o.write(stack[--sp]);
        }
        return derTlv(0x06, o.toByteArray());
    }

    // ---------- core (pure Java, testable on desktop) ----------
    static class Entry {
        String name; int method; long crc, compSize, size, localOff; int extAttr;
        int modTime, modDate;
    }

    public static void cloneApkCore(File src, String pkg, String newPkg, File out,
                                    PrivateKey key, X509Certificate cert) throws Exception {
        cloneApkCore(src, pkg, newPkg, out, key, cert, null);
    }

    public static void cloneApkCore(File src, String pkg, String newPkg, File out,
                                    PrivateKey key, X509Certificate cert,
                                    Map<String, String> extraRenames) throws Exception {
        cloneApkCore(src, pkg, newPkg, out, key, cert, extraRenames, false);
    }

    public static void cloneApkCore(File src, String pkg, String newPkg, File out,
                                    PrivateKey key, X509Certificate cert,
                                    Map<String, String> extraRenames,
                                    boolean hideLauncher) throws Exception {
        cloneApkCore(src, pkg, newPkg, out, key, cert, extraRenames,
                hideLauncher, false);
    }

    public static void cloneApkCore(File src, String pkg, String newPkg, File out,
                                    PrivateKey key, X509Certificate cert,
                                    Map<String, String> extraRenames,
                                    boolean hideLauncher,
                                    boolean tzWrap) throws Exception {
        pendingAddAppName = false;
        List<Entry> entries = readCentral(src);
        // v6.2.0: authorities/permissions الحقيقية من المانيفست نفسه.
        // authority متل pkg.provider.FooProvider بيشبه اسم كلاس فكان
        // الاستبدال الانتقائي يحميه ويتعارض مع الأصل (Muse:
        // com.facebook.aura.provider.AccessLibraryContentProvider).
        // v6.3.0: خريطة كل الأجزاء المقسمة بتغلب حتى يتوحد الاسم.
        Map<String, String> rename = collectRenames(src, entries, pkg, newPkg);
        if (extraRenames != null) rename.putAll(extraRenames);
        // v6.5.0 إخفاء الأيقونة: LAUNCHER -> DEFAULT بمانيفست النسخة
        // بس (axmlRetarget بيضيف النص الجديد لمخزن النصوص وبيوجه
        // خاصية name بعنصر category إله). بلا أيقونة برا المكتب.
        if (hideLauncher) rename.put("android.intent.category.LAUNCHER",
                "android.intent.category.DEFAULT");
        // v6.7.2 سد تسريب الموقع/الشريحة: نسخة Muse ما إلها صلاحية
        // موقع ولا هاتف أصلاً (اسم الصلاحية بينكسر بالمانيفست)،
        // فما بتقدر تقرأ GPS ولا بلد الشريحة حتى لو انطلبت.
        if (tzWrap) {
            String[] strip = {"ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION",
                    "ACCESS_BACKGROUND_LOCATION", "READ_PHONE_STATE",
                    "READ_PHONE_NUMBERS", "READ_SMS", "RECEIVE_SMS",
                    "ACCESS_MEDIA_LOCATION", "POST_NOTIFICATIONS"};
            for (String perm : strip)
                rename.put("android.permission." + perm,
                        "android.permission." + perm.substring(0, perm.length() - 1) + "X");
        }
        // v6.6.0 توسيع أسماء المكوّنات النسبية لحزمة الأصل
        try {
            for (String[] at : manifestAttrs(src, entries)) {
                if (!at[1].equals("name")) continue;
                if (!(at[0].equals("activity") || at[0].equals("activity-alias")
                        || at[0].equals("service") || at[0].equals("receiver")
                        || at[0].equals("provider"))) continue;
                if (at[2].startsWith("."))
                    rename.put(at[2], pkg + at[2]);
                else if (at[2].indexOf('.') < 0)
                    rename.put(at[2], pkg + "." + at[2]);
            }
        } catch (Exception ignored) { }
        // v6.6.0 وسيط الوقت الأمريكي: كلاس Application الأصلي
        // بيصير أب لوسيطنا، والمانيفست بيوجّه android:name للوسيط.
        byte[] tzDex = null;
        String tzDexName = null;
        if (tzWrap) {
            String[] mi = manifestInfo(src, entries);
            String appClass = mi[0];
            int minSdk = 0;
            try { minSdk = Integer.parseInt(mi[1]); } catch (Exception ignored) { }
            boolean noAppClass = appClass == null || appClass.isEmpty();
            if (minSdk > 0 && minSdk < 21)
                throw new Exception("tzWrap: legacy multidex app (minSdk " + minSdk + ")");
            int maxDex = 0;
            for (Entry e : entries) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("classes(\\d*)\\.dex").matcher(e.name);
                if (m.matches())
                    maxDex = Math.max(maxDex,
                            m.group(1).isEmpty() ? 1 : Integer.parseInt(m.group(1)));
            }
            if (maxDex == 0)
                throw new Exception("tzWrap: no classes.dex in base APK");
            String orig = noAppClass ? "android.app.Application"
                    : appClass.startsWith(".") ? pkg + appClass
                    : appClass.indexOf('.') < 0 ? pkg + "." + appClass : appClass;
            // v6.6.0 كلاس Application وFactory عند Meta نهائيان
            // (final) فالوراثة بتكرش VerifyError (مثبت عالسحابي).
            // الحل: وسيط AppComponentFactory بالتفويض للأصلي،
            // بيفرض وقت أمريكا قبل إنشاء أي مكوّن. بلا Factory
            // بالمانيفست منرجع لوسيط Application الوريث.
            String factory = mi.length > 2 ? mi[2] : "";
            if (factory != null && !factory.isEmpty()) {
                String origFactory = factory.startsWith(".") ? pkg + factory
                        : factory.indexOf('.') < 0 ? pkg + "." + factory : factory;
                rename.put(factory, "khder.tz.TzFactory");
                tzDex = tzDexBytes(orig, origFactory);
            } else if (noAppClass) {
                // تطبيق بلا android:name: منضيف الخاصية للمانيفست
                // ومنوجّهها لوسيطنا الوريث android.app.Application.
                pendingAddAppName = true;
                tzDex = tzDexBytes(orig, null);
            } else {
                rename.put(appClass, "khder.tz.TzApp");
                tzDex = tzDexBytes(orig, null);
            }
            tzDexName = "classes" + (maxDex + 1) + ".dex";
        }
        File tmp = new File(out.getParentFile(), out.getName() + ".unsigned");
        List<Entry> written = new ArrayList<>();
        RandomAccessFile raf = new RandomAccessFile(src, "r");
        BufferedOutputStream os = new BufferedOutputStream(new FileOutputStream(tmp));
        long offset = 0;
        try {
            for (Entry e : entries) {
                String n = e.name;
                String up = n.toUpperCase(Locale.US);
                if (up.startsWith("META-INF/") && (up.endsWith(".SF") || up.endsWith(".RSA")
                        || up.endsWith(".DSA") || up.endsWith(".EC")
                        || up.equals("META-INF/MANIFEST.MF"))) continue;
                // v6.3.0 ملف بروفايل الأساس فيه بصمة dex الأصل؛ بعد
                // تبديل الحزمة بصمته ما عادت تطابق، فبينحذف والنسخة
                // بتتجمع من جديد بدل ما تحاول تستعمل بروفايل غلط.
                if (n.equals("assets/dexopt/baseline.prof")
                        || n.equals("assets/dexopt/baseline.profm")) continue;
                // locate data
                raf.seek(e.localOff);
                byte[] lh = new byte[30]; raf.readFully(lh);
                if (u32(lh, 0) != 0x04034b50L) throw new IOException("bad local header " + n);
                int nameLen = u16(lh, 26), extraLen = u16(lh, 28);
                long dataOff = e.localOff + 30 + nameLen + extraLen;
                // v6.3.0 المكتبات الأصلية .so بتننسخ حرفياً بلا أي
                // تبديل: تبديل نص الحزمة جوّاتها كان بيكسر أسماء
                // كلاسات/رموز عند تطبيقات Meta وReact Native.
                // v6.4.0 dex ما بينلمس أبداً: تبديل الحزمة جوّاته
                // بيكسر ترتيب string_ids وبيكرش النسخة عند الفتح
                // (مثبت بلوغ الهاتف السحابي مع Muse).
                boolean transform = n.equals("AndroidManifest.xml")
                        || n.equals("resources.arsc")
                        || (n.startsWith("res/") && n.endsWith(".xml"))
                        || (n.startsWith("assets/") && (n.endsWith(".json")
                            || n.endsWith(".xml") || n.endsWith(".properties")
                            || n.endsWith(".txt")));
                Entry w = new Entry();
                w.name = n; w.modTime = e.modTime; w.modDate = e.modDate; w.extAttr = e.extAttr;
                byte[] compData = null; // compressed bytes to write
                if (transform) {
                    byte[] raw = readEntryData(raf, dataOff, e);
                    byte[] mod = transformBytes(raw, pkg, newPkg, n.endsWith(".dex"),
                            rename, n);
                    w.crc = crc32(mod); w.size = mod.length;
                    // v5.1.0: resources.arsc and native libs must stay
                    // stored+aligned or the installer refuses clones of
                    // apps that shipped them deflated.
                    if (e.method == 0 || n.equals("resources.arsc")
                            || (n.endsWith(".so") && !extractNativeLibs)) {
                        w.method = 0; compData = mod;
                    } else {
                        w.method = 8; compData = deflate(mod);
                    }
                    w.compSize = compData.length;
                } else {
                    w.method = e.method; w.crc = e.crc; w.size = e.size; w.compSize = e.compSize;
                }
                // local header with alignment padding for stored entries
                byte[] nameB = n.getBytes(StandardCharsets.UTF_8);
                int align = 0;
                if (w.method == 0) align = n.endsWith(".so") ? 4096 : 4;
                int extra = 0;
                if (align > 0) {
                    long dataStart = offset + 30 + nameB.length;
                    int pad = (int) ((align - (dataStart % align)) % align);
                    if (pad > 0 && pad < 4) pad += align;
                    extra = pad;
                }
                w.localOff = offset;
                ByteArrayOutputStream hdr = new ByteArrayOutputStream();
                w32(hdr, 0x04034b50L); w16(hdr, 20); w16(hdr, 0x0800); // UTF-8 flag
                w16(hdr, w.method); w16(hdr, w.modTime); w16(hdr, w.modDate);
                w32(hdr, w.crc); w32(hdr, w.compSize); w32(hdr, w.size);
                w16(hdr, nameB.length); w16(hdr, extra);
                hdr.write(nameB);
                if (extra > 0) { // zipalign padding extra field
                    w16(hdr, 0xd935); w16(hdr, extra - 4);
                    for (int i = 0; i < extra - 4; i++) hdr.write(0);
                }
                byte[] hb = hdr.toByteArray();
                os.write(hb); offset += hb.length;
                if (compData != null) {
                    os.write(compData); offset += compData.length;
                } else {
                    raf.seek(dataOff);
                    byte[] buf = new byte[65536]; long left = e.compSize;
                    while (left > 0) {
                        int r = raf.read(buf, 0, (int) Math.min(buf.length, left));
                        if (r < 0) throw new IOException("short entry " + n);
                        os.write(buf, 0, r); offset += r; left -= r;
                    }
                }
                written.add(w);
            }
            if (tzDex != null) {
                Entry w = new Entry();
                w.name = tzDexName; w.method = 8;
                w.crc = crc32(tzDex); w.size = tzDex.length;
                byte[] comp = deflate(tzDex);
                w.compSize = comp.length;
                byte[] nameB = tzDexName.getBytes(StandardCharsets.UTF_8);
                w.localOff = offset;
                ByteArrayOutputStream hdr = new ByteArrayOutputStream();
                w32(hdr, 0x04034b50L); w16(hdr, 20); w16(hdr, 0x0800);
                w16(hdr, w.method); w16(hdr, 0); w16(hdr, 0x21);
                w32(hdr, w.crc); w32(hdr, w.compSize); w32(hdr, w.size);
                w16(hdr, nameB.length); w16(hdr, 0);
                hdr.write(nameB);
                byte[] hb = hdr.toByteArray();
                os.write(hb); offset += hb.length;
                os.write(comp); offset += comp.length;
                written.add(w);
            }
            long cdStart = offset;
            for (Entry w : written) {
                byte[] nameB = w.name.getBytes(StandardCharsets.UTF_8);
                ByteArrayOutputStream cd = new ByteArrayOutputStream();
                w32(cd, 0x02014b50L); w16(cd, 20); w16(cd, 20); w16(cd, 0x0800);
                w16(cd, w.method); w16(cd, w.modTime); w16(cd, w.modDate);
                w32(cd, w.crc); w32(cd, w.compSize); w32(cd, w.size);
                w16(cd, nameB.length); w16(cd, 0); w16(cd, 0); w16(cd, 0); w16(cd, 0);
                w32(cd, w.extAttr); w32(cd, w.localOff);
                cd.write(nameB);
                byte[] cb = cd.toByteArray();
                os.write(cb); offset += cb.length;
            }
            long cdSize = offset - cdStart;
            ByteArrayOutputStream eo = new ByteArrayOutputStream();
            w32(eo, 0x06054b50L); w16(eo, 0); w16(eo, 0);
            w16(eo, written.size()); w16(eo, written.size());
            w32(eo, cdSize); w32(eo, cdStart); w16(eo, 0);
            os.write(eo.toByteArray());
        } finally {
            os.close(); raf.close();
        }
        signV2(tmp, out, key, cert);
        tmp.delete();
    }

    static List<Entry> readCentral(File f) throws Exception {
        RandomAccessFile raf = new RandomAccessFile(f, "r");
        try {
            long len = raf.length();
            int tail = (int) Math.min(len, 65557);
            byte[] buf = new byte[tail];
            raf.seek(len - tail); raf.readFully(buf);
            int eocd = -1;
            for (int i = tail - 22; i >= 0; i--) {
                if (u32(buf, i) == 0x06054b50L) { eocd = i; break; }
            }
            if (eocd < 0) throw new IOException("no EOCD");
            int count = u16(buf, eocd + 10);
            long cdOff = u32(buf, eocd + 16);
            List<Entry> out = new ArrayList<>();
            raf.seek(cdOff);
            for (int i = 0; i < count; i++) {
                byte[] h = new byte[46]; raf.readFully(h);
                if (u32(h, 0) != 0x02014b50L) throw new IOException("bad central dir");
                Entry e = new Entry();
                e.method = u16(h, 10); e.modTime = u16(h, 12); e.modDate = u16(h, 14);
                e.crc = u32(h, 16); e.compSize = u32(h, 20); e.size = u32(h, 24);
                int nl = u16(h, 28), xl = u16(h, 30), cl = u16(h, 32);
                e.extAttr = (int) u32(h, 38); e.localOff = u32(h, 42);
                byte[] nb = new byte[nl]; raf.readFully(nb);
                e.name = new String(nb, StandardCharsets.UTF_8);
                raf.skipBytes(xl + cl);
                if (e.compSize == 0xffffffffL || e.size == 0xffffffffL
                        || e.localOff == 0xffffffffL)
                    throw new IOException("zip64 not supported");
                out.add(e);
            }
            return out;
        } finally { raf.close(); }
    }

    static byte[] readEntryData(RandomAccessFile raf, long dataOff, Entry e) throws Exception {
        raf.seek(dataOff);
        byte[] comp = new byte[(int) e.compSize];
        raf.readFully(comp);
        if (e.method == 0) return comp;
        Inflater inf = new Inflater(true);
        inf.setInput(comp);
        byte[] raw = new byte[(int) e.size];
        int got = 0;
        while (got < raw.length) {
            int r = inf.inflate(raw, got, raw.length - got);
            if (r == 0) break;
            got += r;
        }
        inf.end();
        if (got != raw.length) throw new IOException("inflate short " + e.name);
        return raw;
    }

    // ---------- exact same-length package replacement (v6.3.0) ----------
    static byte[] transformBytes(byte[] data, String pkg, String newPkg, boolean dex,
                                 Map<String, String> rename, String entryName)
            throws Exception {
        boolean manifest = entryName.equals("AndroidManifest.xml");
        if (!manifest) {
            // ثوابت authority/permission المعروفة بالضبط (dex/arsc/res):
            // بتنبدل حتى لو آخر قطعة بتشبه كلاس، لأنها بهالسياق
            // معرفات مو أسماء كلاسات (الكلاسات بالdex بصيغة /).
            for (Map.Entry<String, String> r : rename.entrySet()) {
                replaceExact(data, r.getKey().getBytes(StandardCharsets.UTF_8),
                        r.getValue().getBytes(StandardCharsets.UTF_8), 1);
                replaceExact(data, r.getKey().getBytes(StandardCharsets.UTF_16LE),
                        r.getValue().getBytes(StandardCharsets.UTF_16LE), 2);
            }
        }
        // v6.3.0 الحزمة بالضبط بس. أي لاحقة بعد نقطة (كلاس مشفر
        // pkg.a، نشاط pkg.screens.c، أكشن، مفتاح) ما بتنلمس أبداً:
        // تبديلها كان سبب كراش Muse عند الفتح.
        replacePackageExact(data, pkg.getBytes(StandardCharsets.UTF_8),
                newPkg.getBytes(StandardCharsets.UTF_8), 1);
        // UTF-16LE form (arsc / AXML string pools)
        byte[] p16 = pkg.getBytes(StandardCharsets.UTF_16LE);
        byte[] n16 = newPkg.getBytes(StandardCharsets.UTF_16LE);
        replacePackageExact(data, p16, n16, 2);
        if (manifest) {
            // المانيفست: منبدل قيمة android:authorities وpermission
            // بس، ومنترك android:name (اسم الكلاس) متل ما هو، حتى لو
            // نفس النص مشترك بمخزن النصوص بين الاثنين.
            boolean retargeted = false;
            if (!rename.isEmpty()) {
                try {
                    byte[] nd = axmlRetarget(data, rename);
                    retargeted = nd != data;
                    data = nd;
                } catch (Exception ignored) { /* فحص ما بعد النسخ بيكشف التعارض */ }
            }
            // تبديل الحزمة بيكسر ترتيب مخزن النصوص المرتب، فمنمسح
            // علم الترتيب حتى البحث يضل يلاقي النصوص (بحث خطي).
            if (!retargeted) clearAxmlSorted(data);
            if (pendingAddAppName) {
                try { data = axmlAddApplicationName(data, "khder.tz.TzApp"); }
                catch (Exception e) { throw e; }
            }
        }
        if (entryName.equals("resources.arsc")) clearArscSorted(data);
        // v6.4.0 ملفات res/xml الثنائية كمان مخزن نصوصها مرتب،
        // وتبديل المعرفات بيكسر الترتيب فمنمسح العلم متل المانيفست.
        if (!manifest && entryName.endsWith(".xml")) clearAxmlSorted(data);
        if (dex) fixDex(data);
        return data;
    }

    static void clearAxmlSorted(byte[] d) {
        try {
            Axml ax = axmlPool(d);
            int flags = (int) u32(d, ax.poolOff + 16);
            put32(d, ax.poolOff + 16, flags & ~1);
        } catch (Exception ignored) { }
    }

    // resources.arsc: امشِ على القطع وامسح علم الترتيب (bit 0) من
    // أعلام كل مخزن نصوص (عام + نوع/مفتاح جوّا كل حزمة).
    static void clearArscSorted(byte[] d) {
        try {
            if (d.length < 12 || u16(d, 0) != 0x0002) return;
            int header = u16(d, 2);
            long size = Math.min(u32(d, 4), d.length);
            int off = header;
            while (off + 8 <= size) {
                int type = u16(d, off), hsz = u16(d, off + 2);
                long csz = u32(d, off + 4);
                if (csz < 8 || off + csz > size) break;
                if (type == 0x0001) clearPoolSorted(d, off);
                else if (type == 0x0200) { // package chunk
                    int sub = off + Math.max(hsz, 8);
                    while (sub + 8 <= off + csz) {
                        int st = u16(d, sub);
                        long ssz = u32(d, sub + 4);
                        if (ssz < 8 || sub + ssz > off + csz) break;
                        if (st == 0x0001) clearPoolSorted(d, sub);
                        sub += (int) ssz;
                    }
                }
                off += (int) csz;
            }
        } catch (Exception ignored) { }
    }

    static void clearPoolSorted(byte[] d, int poolOff) {
        if (poolOff + 20 > d.length) return;
        int flags = (int) u32(d, poolOff + 16);
        put32(d, poolOff + 16, flags & ~1);
    }

    static void replaceExact(byte[] d, byte[] oldB, byte[] newB, int step) {
        if (oldB.length != newB.length || oldB.length == 0) return;
        outer:
        for (int i = 0; i + oldB.length <= d.length; i++) {
            for (int j = 0; j < oldB.length; j++)
                if (d[i + j] != oldB[j]) continue outer;
            int after = i + oldB.length;
            int next = after < d.length ? d[after] & 0xff : 0;
            // نص أطول بيكمل بعدها (كلاس فرعي/لاحقة) ما بينلمس
            if (isIdent(next) || next == '.') continue;
            System.arraycopy(newB, 0, d, i, newB.length);
            i += oldB.length - 1;
        }
    }

    // ---------- v6.2.0 manifest-aware authority/permission renaming ----------
    static Map<String, String> collectRenames(File src, List<Entry> entries,
                                              String pkg, String newPkg) {
        Map<String, String> rename = new LinkedHashMap<>();
        try {
            Entry man = null;
            for (Entry e : entries)
                if (e.name.equals("AndroidManifest.xml")) { man = e; break; }
            if (man == null) return rename;
            RandomAccessFile raf = new RandomAccessFile(src, "r");
            byte[] raw;
            try {
                raf.seek(man.localOff);
                byte[] lh = new byte[30]; raf.readFully(lh);
                long dataOff = man.localOff + 30 + u16(lh, 26) + u16(lh, 28);
                raw = readEntryData(raf, dataOff, man);
            } finally { raf.close(); }
            List<String[]> attrs = axmlAttrs(raw); // {element, attr, value}
            // v6.3.0: نوع الحساب وسلطة المزامنة بملفات res/xml
            // (authenticator/syncadapter) كمان معرفات لازم تتبدل.
            try {
                RandomAccessFile raf2 = new RandomAccessFile(src, "r");
                try {
                    for (Entry e : entries) {
                        if (!e.name.startsWith("res/xml")
                                || !e.name.endsWith(".xml")) continue;
                        raf2.seek(e.localOff);
                        byte[] lh = new byte[30]; raf2.readFully(lh);
                        if (u32(lh, 0) != 0x04034b50L) continue;
                        long dataOff = e.localOff + 30 + u16(lh, 26) + u16(lh, 28);
                        try { attrs.addAll(axmlAttrs(readEntryData(raf2, dataOff, e))); }
                        catch (Exception ignored) { }
                    }
                } finally { raf2.close(); }
            } catch (Exception ignored) { }
            Set<String> taken = new HashSet<>();
            for (String[] a : attrs) {
                if (a[1].equals("authorities")) {
                    for (String part : a[2].split(";")) taken.add(part.trim());
                } else if (a[0].equals("permission") && a[1].equals("name")) {
                    taken.add(a[2]);
                }
            }
            for (String[] a : attrs) {
                if (a[1].equals("authorities")) {
                    StringBuilder joined = new StringBuilder();
                    for (String part : a[2].split(";")) {
                        String p = part.trim();
                        String np = renamedId(p, pkg, newPkg, taken, rename);
                        if (joined.length() > 0) joined.append(';');
                        joined.append(np == null ? p : np);
                    }
                    if (!joined.toString().equals(a[2]))
                        rename.put(a[2], joined.toString());
                } else if (a[0].equals("permission") && a[1].equals("name")) {
                    renamedId(a[2], pkg, newPkg, taken, rename);
                } else if (a[1].equals("accountType")
                        || a[1].equals("contentAuthority")) {
                    // بس إذا تابع لحزمة التطبيق نفسه، مو خدمة خارجية
                    if (a[2].equals(pkg) || a[2].startsWith(pkg + "."))
                        renamedId(a[2], pkg, newPkg, taken, rename);
                } else if (a[1].equals("name")
                        && (a[0].equals("uses-permission")
                            || a[0].equals("uses-permission-sdk-23")
                            || a[0].equals("permission-group"))
                        && a[2].startsWith(pkg + ".")) {
                    // إذن خاص بالتطبيق مستعمل ومو معرّف هون (معرّف
                    // بجزء تاني أو بالأصل): بدّله حتى ثابت dex يطابق.
                    renamedId(a[2], pkg, newPkg, taken, rename);
                } else if ((a[1].equals("permission")
                        || a[1].equals("readPermission")
                        || a[1].equals("writePermission"))
                        && a[2].startsWith(pkg + ".")) {
                    renamedId(a[2], pkg, newPkg, taken, rename);
                }
            }
        } catch (Exception ignored) { }
        return rename;
    }

    static String renamedId(String old, String pkg, String newPkg,
                            Set<String> taken, Map<String, String> rename) {
        if (old == null || old.isEmpty()) return null;
        if (rename.containsKey(old)) return rename.get(old);
        String cand = null;
        if (old.equals(pkg)) cand = newPkg;
        else if (old.startsWith(pkg + "."))
            cand = newPkg + old.substring(pkg.length());
        else if (old.startsWith(newPkg + ".") || old.equals(newPkg)) return null;
        else {
            // authority/permission باسم غريب عن الحزمة: بدّل حرف أخير
            // بنفس الطول حتى ما يتعارض مع الأصل عند التثبيت.
            char[] c = old.toCharArray();
            for (int pos = c.length - 1; pos >= 0 && cand == null; pos--) {
                if (!Character.isLetter(c[pos])) continue;
                for (int step = 1; step < 26; step++) {
                    char orig = c[pos];
                    c[pos] = (char) (Character.isLowerCase(orig)
                            ? 'a' + (orig - 'a' + step) % 26
                            : 'A' + (orig - 'A' + step) % 26);
                    String s = new String(c);
                    if (!taken.contains(s) && !rename.containsValue(s)) {
                        cand = s; break;
                    }
                    c[pos] = orig;
                }
            }
        }
        if (cand == null || cand.equals(old)) return null;
        rename.put(old, cand);
        return cand;
    }

    // Minimal binary-XML (AXML) reader: string pool + start elements.
    static class Axml {
        List<String> strings = new ArrayList<>();
        boolean utf8;
        int poolOff, poolSize, poolHeader, styleCount, stylesStart;
        int[] styleOffsets = new int[0];
        byte[] styleData = new byte[0];
    }

    static Axml axmlPool(byte[] d) throws Exception {
        if (d.length < 8 || u32(d, 0) != 0x00080003L)
            throw new IOException("not AXML");
        int off = 8;
        while (off + 8 <= d.length) {
            int type = u16(d, off), header = u16(d, off + 2);
            long size = u32(d, off + 4);
            if (size < 8 || off + size > d.length) break;
            if (type == 0x0001) {
                Axml ax = new Axml();
                ax.poolOff = off; ax.poolSize = (int) size; ax.poolHeader = header;
                int count = (int) u32(d, off + 8);
                ax.styleCount = (int) u32(d, off + 12);
                int flags = (int) u32(d, off + 16);
                int stringsStart = (int) u32(d, off + 20);
                ax.stylesStart = (int) u32(d, off + 24);
                ax.utf8 = (flags & 0x100) != 0;
                for (int i = 0; i < count; i++) {
                    int so = (int) u32(d, off + header + i * 4);
                    ax.strings.add(axmlString(d, off + stringsStart + so, ax.utf8));
                }
                if (ax.styleCount > 0) {
                    ax.styleOffsets = new int[ax.styleCount];
                    for (int i = 0; i < ax.styleCount; i++)
                        ax.styleOffsets[i] = (int) u32(d,
                                off + header + (count + i) * 4);
                    if (ax.stylesStart > 0 && ax.stylesStart < size)
                        ax.styleData = Arrays.copyOfRange(d,
                                off + ax.stylesStart, off + (int) size);
                }
                return ax;
            }
            off += (int) size;
        }
        throw new IOException("no string pool");
    }

    static String axmlString(byte[] d, int off, boolean utf8) {
        if (utf8) {
            int p = off;
            int[] r = axmlLen8(d, p); p += r[1]; // utf16 length, skipped
            r = axmlLen8(d, p); p += r[1];
            return new String(d, p, r[0], StandardCharsets.UTF_8);
        }
        int len = u16(d, off), p = off + 2;
        if ((len & 0x8000) != 0) {
            len = ((len & 0x7fff) << 16) | u16(d, p); p += 2;
        }
        return new String(d, p, len * 2, StandardCharsets.UTF_16LE);
    }

    static int[] axmlLen8(byte[] d, int off) {
        int v = d[off] & 0xff;
        if ((v & 0x80) != 0)
            return new int[]{((v & 0x7f) << 8) | (d[off + 1] & 0xff), 2};
        return new int[]{v, 1};
    }

    static List<String[]> axmlAttrs(byte[] d) throws Exception {
        Axml ax = axmlPool(d);
        List<String[]> out = new ArrayList<>();
        int off = 8;
        while (off + 8 <= d.length) {
            int type = u16(d, off);
            long size = u32(d, off + 4);
            if (size < 8 || off + size > d.length) break;
            if (type == 0x0102 && size >= 36) { // start element
                int nameIdx = (int) u32(d, off + 20);
                int attrStart = u16(d, off + 24);
                int attrSize = u16(d, off + 26);
                int attrCount = u16(d, off + 28);
                String elem = poolStr(ax, nameIdx);
                for (int i = 0; i < attrCount; i++) {
                    int a = off + 16 + attrStart + i * attrSize;
                    if (a + 20 > off + size) break;
                    String an = poolStr(ax, (int) u32(d, a + 4));
                    int raw = (int) u32(d, a + 8);
                    if (an != null && raw >= 0) {
                        String val = poolStr(ax, raw);
                        if (val != null) out.add(new String[]{elem, an, val});
                    }
                }
            }
            off += (int) size;
        }
        return out;
    }

    static String poolStr(Axml ax, int idx) {
        return idx >= 0 && idx < ax.strings.size() ? ax.strings.get(idx) : null;
    }

    static boolean axmlQualifies(String elem, String attr) {
        if (attr.equals("authorities") || attr.equals("permission")
                || attr.equals("readPermission") || attr.equals("writePermission"))
            return true;
        if (attr.equals("name") && elem.equals("category")) return true;
        // v6.6.0 وسيط الوقت: android:name بعنصر application بس
        if (attr.equals("name") && elem.equals("application")) return true;
        if (attr.equals("appComponentFactory")
                && elem.equals("application")) return true;
        // v6.6.0 أسماء مكوّنات نسبية (.Main) لازم تتوسع لحزمة
        // الأصل، وإلا النظام بيوسعها لحزمة النسخة والكلاس ما بينوجد
        if (attr.equals("name") && (elem.equals("activity")
                || elem.equals("activity-alias") || elem.equals("service")
                || elem.equals("receiver") || elem.equals("provider")))
            return true;
        return attr.equals("name") && (elem.equals("permission")
                || elem.equals("uses-permission")
                || elem.equals("uses-permission-sdk-23")
                || elem.equals("permission-group"));
    }

    // Rebuilds the string pool with renamed values appended and points
    // only the qualifying attributes at them. android:name (the class)
    // keeps pointing at the original string.
    static byte[] axmlRetarget(byte[] d, Map<String, String> rename)
            throws Exception {
        Axml ax = axmlPool(d);
        Map<String, Integer> indexOf = new HashMap<>();
        for (int i = 0; i < ax.strings.size(); i++)
            if (!indexOf.containsKey(ax.strings.get(i)))
                indexOf.put(ax.strings.get(i), i);
        List<String> strings = new ArrayList<>(ax.strings);
        // first pass: which attributes need retargeting?
        List<int[]> patches = new ArrayList<>(); // {attrOffInChunkRel, newIdx}
        int off = 8;
        while (off + 8 <= d.length) {
            int type = u16(d, off);
            long size = u32(d, off + 4);
            if (size < 8 || off + size > d.length) break;
            if (type == 0x0102 && size >= 36) {
                String elem = poolStr(ax, (int) u32(d, off + 20));
                int attrStart = u16(d, off + 24);
                int attrSize = u16(d, off + 26);
                int attrCount = u16(d, off + 28);
                for (int i = 0; i < attrCount; i++) {
                    int a = off + 16 + attrStart + i * attrSize;
                    if (a + 20 > off + size) break;
                    String an = poolStr(ax, (int) u32(d, a + 4));
                    int raw = (int) u32(d, a + 8);
                    String val = poolStr(ax, raw);
                    if (elem == null || an == null || val == null) continue;
                    if (!axmlQualifies(elem, an)) continue;
                    String nv = rename.get(val);
                    if (nv == null && an.equals("authorities")
                            && val.contains(";")) {
                        // جزء تبدل بالاستبدال الانتقائي وجزء لا: بدّل الباقي
                        StringBuilder joined = new StringBuilder();
                        for (String part : val.split(";")) {
                            String p = part.trim();
                            String np = rename.get(p);
                            if (joined.length() > 0) joined.append(';');
                            joined.append(np == null ? p : np);
                        }
                        if (!joined.toString().equals(val))
                            nv = joined.toString();
                    }
                    if (nv == null) continue;
                    Integer idx = indexOf.get(nv);
                    if (idx == null) {
                        idx = strings.size();
                        strings.add(nv);
                        indexOf.put(nv, idx);
                    }
                    patches.add(new int[]{a, idx});
                }
            }
            off += (int) size;
        }
        if (patches.isEmpty()) return d;
        // rebuild pool chunk
        ByteArrayOutputStream strData = new ByteArrayOutputStream();
        int[] offsets = new int[strings.size()];
        for (int i = 0; i < strings.size(); i++) {
            offsets[i] = strData.size();
            String s = strings.get(i);
            if (ax.utf8) {
                byte[] b = s.getBytes(StandardCharsets.UTF_8);
                writeLen8(strData, s.length());
                writeLen8(strData, b.length);
                strData.write(b); strData.write(0);
            } else {
                int len = s.length();
                if (len >= 0x8000) {
                    write16(strData, 0x8000 | (len >> 16));
                    write16(strData, len & 0xffff);
                } else write16(strData, len);
                strData.write(s.getBytes(StandardCharsets.UTF_16LE));
                write16(strData, 0);
            }
        }
        while (strData.size() % 4 != 0) strData.write(0);
        int header = Math.max(ax.poolHeader, 28);
        int stringsStart = header + (strings.size() + ax.styleCount) * 4;
        int stylesStart = ax.styleCount > 0
                ? stringsStart + strData.size() : 0;
        int poolSize = stringsStart + strData.size()
                + (ax.styleCount > 0 ? ax.styleData.length : 0);
        while (poolSize % 4 != 0) poolSize++;
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        write16(pool, 0x0001); write16(pool, header); write32(pool, poolSize);
        write32(pool, strings.size()); write32(pool, ax.styleCount);
        write32(pool, ax.utf8 ? 0x100 : 0);
        write32(pool, stringsStart); write32(pool, stylesStart);
        while (pool.size() < header) pool.write(0);
        for (int o : offsets) write32(pool, o);
        for (int o : ax.styleOffsets) write32(pool, o);
        pool.write(strData.toByteArray());
        if (ax.styleCount > 0) pool.write(ax.styleData);
        while (pool.size() < poolSize) pool.write(0);
        byte[] poolB = pool.toByteArray();
        // assemble: header + before-pool + new pool + after-pool
        int delta = poolB.length - ax.poolSize;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(d, 0, ax.poolOff);
        out.write(poolB);
        out.write(d, ax.poolOff + ax.poolSize,
                d.length - ax.poolOff - ax.poolSize);
        byte[] nd = out.toByteArray();
        put32(nd, 4, nd.length);
        for (int[] p : patches) {
            int a = p[0] > ax.poolOff ? p[0] + delta : p[0];
            put32(nd, a + 8, p[1]); // rawValue
            if ((nd[a + 15] & 0xff) == 0x03) put32(nd, a + 16, p[1]); // typed string
        }
        return nd;
    }


    /** يضيف android:name="khder.tz.TzApp" لعنصر application إذا
     *  ما كان موجود أصلاً (تطبيقات بلا كلاس Application مخصص)،
     *  حتى يشتغل وسيط تزييف المنطقة عليها كمان. */
    static byte[] axmlAddApplicationName(byte[] d, String value) throws Exception {
        Axml ax = axmlPool(d);
        List<String> strings = new ArrayList<>(ax.strings);
        Map<String, Integer> indexOf = new HashMap<>();
        for (int i = 0; i < strings.size(); i++)
            if (!indexOf.containsKey(strings.get(i))) indexOf.put(strings.get(i), i);
        String nsUri = "http://schemas.android.com/apk/res/android";
        for (String need : new String[]{"name", nsUri, value})
            if (!indexOf.containsKey(need)) {
                indexOf.put(need, strings.size());
                strings.add(need);
            }
        // rebuild string pool with any added strings
        ByteArrayOutputStream strData = new ByteArrayOutputStream();
        int[] offsets = new int[strings.size()];
        for (int i = 0; i < strings.size(); i++) {
            offsets[i] = strData.size();
            String str = strings.get(i);
            if (ax.utf8) {
                byte[] b = str.getBytes(StandardCharsets.UTF_8);
                writeLen8(strData, str.length());
                writeLen8(strData, b.length);
                strData.write(b); strData.write(0);
            } else {
                int len = str.length();
                if (len >= 0x8000) {
                    write16(strData, 0x8000 | (len >> 16));
                    write16(strData, len & 0xffff);
                } else write16(strData, len);
                strData.write(str.getBytes(StandardCharsets.UTF_16LE));
                write16(strData, 0);
            }
        }
        while (strData.size() % 4 != 0) strData.write(0);
        int header = Math.max(ax.poolHeader, 28);
        int stringsStart = header + (strings.size() + ax.styleCount) * 4;
        int stylesStart = ax.styleCount > 0 ? stringsStart + strData.size() : 0;
        int poolSize = stringsStart + strData.size()
                + (ax.styleCount > 0 ? ax.styleData.length : 0);
        while (poolSize % 4 != 0) poolSize++;
        ByteArrayOutputStream pool = new ByteArrayOutputStream();
        write16(pool, 0x0001); write16(pool, header); write32(pool, poolSize);
        write32(pool, strings.size()); write32(pool, ax.styleCount);
        write32(pool, ax.utf8 ? 0x100 : 0);
        write32(pool, stringsStart); write32(pool, stylesStart);
        while (pool.size() < header) pool.write(0);
        for (int o : offsets) write32(pool, o);
        for (int o : ax.styleOffsets) write32(pool, o);
        pool.write(strData.toByteArray());
        if (ax.styleCount > 0) pool.write(ax.styleData);
        while (pool.size() < poolSize) pool.write(0);
        byte[] poolB = pool.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(d, 0, ax.poolOff);
        out.write(poolB);
        out.write(d, ax.poolOff + ax.poolSize, d.length - ax.poolOff - ax.poolSize);
        byte[] nd = out.toByteArray();
        put32(nd, 4, nd.length);
        // extend resource-id map (0x0180) to cover added strings
        int off = 8;
        while (off + 8 <= nd.length) {
            int type = u16(nd, off);
            long size = u32(nd, off + 4);
            if (size < 8 || off + size > nd.length) break;
            if (type == 0x0180) {
                int have = (int) ((size - 8) / 4);
                if (have < strings.size()) {
                    int add = (strings.size() - have) * 4;
                    ByteArrayOutputStream o2 = new ByteArrayOutputStream();
                    o2.write(nd, 0, off + (int) size);
                    for (int i = have; i < strings.size(); i++)
                        write32(o2, "name".equals(strings.get(i)) ? 0x01010003 : 0);
                    o2.write(nd, off + (int) size, nd.length - off - (int) size);
                    nd = o2.toByteArray();
                    put32(nd, off + 4, size + add);
                    put32(nd, 4, nd.length);
                } else {
                    int nameIdx = indexOf.get("name");
                    if (u32(nd, off + 8 + nameIdx * 4) == 0)
                        put32(nd, off + 8 + nameIdx * 4, 0x01010003);
                }
                break;
            }
            off += (int) size;
        }
        // find application start-element and append the attribute
        Axml ax2 = axmlPool(nd);
        off = 8;
        while (off + 8 <= nd.length) {
            int type = u16(nd, off);
            long size = u32(nd, off + 4);
            if (size < 8 || off + size > nd.length) break;
            if (type == 0x0102 && size >= 36) {
                String elem = poolStr(ax2, (int) u32(nd, off + 20));
                if ("application".equals(elem)) {
                    int attrStart = u16(nd, off + 24);
                    int attrSize = u16(nd, off + 26);
                    int attrCount = u16(nd, off + 28);
                    for (int i = 0; i < attrCount; i++) {
                        int a = off + 16 + attrStart + i * attrSize;
                        if ("name".equals(poolStr(ax2, (int) u32(nd, a + 4))))
                            return nd; // already has a name
                    }
                    int insertAt = off + 16 + attrStart + attrCount * attrSize;
                    ByteArrayOutputStream attr = new ByteArrayOutputStream();
                    write32(attr, indexOf.get(nsUri));
                    write32(attr, indexOf.get("name"));
                    write32(attr, indexOf.get(value));
                    write16(attr, 8); attr.write(0); attr.write(0x03);
                    write32(attr, indexOf.get(value));
                    ByteArrayOutputStream o3 = new ByteArrayOutputStream();
                    o3.write(nd, 0, insertAt);
                    o3.write(attr.toByteArray());
                    o3.write(nd, insertAt, nd.length - insertAt);
                    nd = o3.toByteArray();
                    put32(nd, off + 4, size + 20);
                    // attrCount is u16 at off+28
                    nd[off + 28] = (byte) ((attrCount + 1) & 0xff);
                    nd[off + 29] = (byte) (((attrCount + 1) >> 8) & 0xff);
                    put32(nd, 4, nd.length);
                    return nd;
                }
            }
            off += (int) size;
        }
        throw new Exception("tzWrap: no application element in manifest");
    }

    static void writeLen8(ByteArrayOutputStream o, int v) {
        if (v >= 0x80) { o.write(0x80 | (v >> 8)); o.write(v & 0xff); }
        else o.write(v);
    }
    static void write16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xff); o.write((v >> 8) & 0xff);
    }
    static void write32(ByteArrayOutputStream o, long v) throws IOException {
        o.write(le32(v));
    }

    // v6.3.0: الحزمة بالضبط بس، وبلا أي لاحقة. اللي بعدها نقطة
    // أو حرف معرّف هو اسم كلاس/أكشن/مفتاح تابع للأصل وما بينلمس،
    // لأن الكلاسات نفسها (بصيغة / بالdex) ما بتتغير أبداً. المسموح
    // بعدها: نهاية النص، أو : لاسم عملية pkg:remote، أو / لاسم
    // مكوّن مسطّح pkg/.MainActivity، أو أي فاصل تاني.
    static void replacePackageExact(byte[] d, byte[] oldB, byte[] newB, int step) {
        outer:
        for (int i = 0; i + oldB.length <= d.length; i++) {
            for (int j = 0; j < oldB.length; j++)
                if (d[i + j] != oldB[j]) continue outer;
            // preceding char must not extend a longer identifier, but
            // string-pool entries are preceded by length bytes that can
            // look like digits (e.g. length 51 = '3'); those sit right
            // after the previous string's NUL terminator.
            if (i >= step) {
                int prev = d[i - step] & 0xff;
                if ((isIdent(prev) || prev == '.')
                        && !isLengthPrefix(d, i, step)) continue;
            }
            int after = i + oldB.length;
            int next = after < d.length ? d[after] & 0xff : 0;
            if (next == '.' || isIdent(next)) continue;
            System.arraycopy(newB, 0, d, i, newB.length);
            i += oldB.length - 1;
        }
    }

    // v5.1.0 fix: string-pool/dex strings are preceded by a length
    // prefix whose byte can look like a letter (e.g. length 67 = 'C'
    // for pkg.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION). The old check
    // skipped those, so the permission stayed duplicated and Android
    // refused every such clone. Verify the encoded length against the
    // actual string length up to its terminator.
    static boolean isLengthPrefix(byte[] d, int i, int step) {
        int strLen = 0;
        for (int k = i; k + step - 1 < d.length; k += step) {
            if (step == 1 && d[k] == 0) break;
            if (step == 2 && d[k] == 0 && d[k + 1] == 0) break;
            strLen++;
            if (strLen > 100000) return false;
        }
        if (step == 2) {
            if (i < 2) return false;
            int v = (d[i - 2] & 0xff) | ((d[i - 1] & 0xff) << 8);
            if (v == strLen) return true;
            if (i >= 4) { // two-uint16 encoding for long strings
                int hi = (d[i - 4] & 0xff) | ((d[i - 3] & 0xff) << 8);
                if ((hi & 0x8000) != 0
                        && (((hi & 0x7fff) << 16) | v) == strLen) return true;
            }
            return false;
        }
        // UTF-8 pools: [utf16len][utf8len] each 1-2 bytes; dex: uleb128.
        int byteLen = 0;
        for (int k = i; k < d.length && d[k] != 0; k++) byteLen++;
        for (int back = 1; back <= 4 && i - back >= 0; back++) {
            int v = d[i - back] & 0xff;
            if (v == strLen || v == byteLen) return true;
            if (back >= 2) {
                int v2 = ((d[i - back] & 0x7f) << 8) | (d[i - back + 1] & 0xff);
                if (v2 == strLen || v2 == byteLen) return true;
                int uleb = (d[i - back] & 0x7f)
                        | ((d[i - back + 1] & 0x7f) << 7);
                if (uleb == strLen) return true;
            }
        }
        return false;
    }

    static boolean isIdent(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9') || c == '_' || c == '$';
    }

    static void fixDex(byte[] d) throws Exception {
        if (d.length < 112 || d[0] != 'd' || d[1] != 'e' || d[2] != 'x') return;
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        sha1.update(d, 32, d.length - 32);
        System.arraycopy(sha1.digest(), 0, d, 12, 20);
        Adler32 ad = new Adler32();
        ad.update(d, 12, d.length - 12);
        long v = ad.getValue();
        d[8] = (byte) v; d[9] = (byte) (v >> 8); d[10] = (byte) (v >> 16); d[11] = (byte) (v >> 24);
    }

    // ---------- v6.6.0 وسيط الوقت الأمريكي جوّا النسخة ----------
    static List<String[]> manifestAttrs(File src, List<Entry> entries)
            throws Exception {
        Entry man = null;
        for (Entry e : entries)
            if (e.name.equals("AndroidManifest.xml")) { man = e; break; }
        if (man == null) throw new IOException("no manifest");
        RandomAccessFile raf = new RandomAccessFile(src, "r");
        try {
            raf.seek(man.localOff);
            byte[] lh = new byte[30]; raf.readFully(lh);
            long dataOff = man.localOff + 30 + u16(lh, 26) + u16(lh, 28);
            return axmlAttrs(readEntryData(raf, dataOff, man));
        } finally { raf.close(); }
    }

    /** كلاس Application الأصلي + minSdk من مانيفست الأساس. */
    static String[] manifestInfo(File src, List<Entry> entries) throws Exception {
        Entry man = null;
        for (Entry e : entries)
            if (e.name.equals("AndroidManifest.xml")) { man = e; break; }
        if (man == null) throw new IOException("no manifest");
        RandomAccessFile raf = new RandomAccessFile(src, "r");
        byte[] d;
        try {
            raf.seek(man.localOff);
            byte[] lh = new byte[30]; raf.readFully(lh);
            long dataOff = man.localOff + 30 + u16(lh, 26) + u16(lh, 28);
            d = readEntryData(raf, dataOff, man);
        } finally { raf.close(); }
        Axml ax = axmlPool(d);
        String app = "", minSdk = "0", factory = "";
        int off = 8;
        while (off + 8 <= d.length) {
            int type = u16(d, off);
            long size = u32(d, off + 4);
            if (size < 8 || off + size > d.length) break;
            if (type == 0x0102 && size >= 36) {
                String elem = poolStr(ax, (int) u32(d, off + 20));
                int attrStart = u16(d, off + 24);
                int attrSize = u16(d, off + 26);
                int attrCount = u16(d, off + 28);
                for (int i = 0; i < attrCount; i++) {
                    int a = off + 16 + attrStart + i * attrSize;
                    if (a + 20 > off + size) break;
                    String an = poolStr(ax, (int) u32(d, a + 4));
                    int raw = (int) u32(d, a + 8);
                    String val = poolStr(ax, raw);
                    if ("application".equals(elem) && "name".equals(an)
                            && val != null) app = val;
                    if ("application".equals(elem)
                            && "appComponentFactory".equals(an)
                            && val != null) factory = val;
                    if ("uses-sdk".equals(elem) && "minSdkVersion".equals(an)) {
                        if (val != null) minSdk = val;
                        else if ((d[a + 15] & 0xff) == 0x10)
                            minSdk = String.valueOf(u32(d, a + 16));
                    }
                }
            }
            off += (int) size;
        }
        return new String[]{app, minSdk, factory};
    }

    static byte[] tzDexBytes(String origClass, String origFactory)
            throws Exception {
        return new TzDex(origClass, origFactory).build();
    }

    /** مولّد dex صغير لوسيط الوقت الأمريكي. وضعان:
     *  Factory (المفضل): TzFactory وريث AppComponentFactory بيفوّض
     *  للFactory الأصلي وبيفرض America/New_York قبل إنشاء أي
     *  مكوّن — بيشتغل حتى لو Application/Factory الأصليان final
     *  متل Muse. وضع Application: TzApp وريث Application الأصلي
     *  + TzRx بيعيد الفرض عند تغيير منطقة النظام. */
    static class TzDex {
        final String orig, origFactory;
        final boolean factoryMode;
        final String app = "Lkhder/tz/TzApp;", rx = "Lkhder/tz/TzRx;";
        final String fac = "Lkhder/tz/TzFactory;";
        final String acf = "Landroid/app/AppComponentFactory;";
        final String ctx = "Landroid/content/Context;";
        final String intent = "Landroid/content/Intent;";
        final String filter = "Landroid/content/IntentFilter;";
        final String receiver = "Landroid/content/BroadcastReceiver;";
        final String str = "Ljava/lang/String;";
        final String tz = "Ljava/util/TimeZone;";
        final String locale = "Ljava/util/Locale;";
        final Set<String> strings = new TreeSet<>();
        final Set<String> types = new TreeSet<>();
        final List<Proto> protos = new ArrayList<>();
        final List<Fld> fields = new ArrayList<>();
        final List<Mth> methods = new ArrayList<>();
        Map<String, Integer> sIdx, tIdx;
        TzDex(String origClass, String origFactoryClass) {
            orig = "L" + origClass.replace('.', '/') + ";";
            factoryMode = origFactoryClass != null;
            origFactory = factoryMode
                    ? "L" + origFactoryClass.replace('.', '/') + ";" : null;
            if (factoryMode) strings.add(origFactoryClass);
        }
        static class Proto {
            String ret; List<String> params;
            Proto(String r, String... p) { ret = r; params = Arrays.asList(p); }
            String key() { return ret + params.toString(); }
            String shorty() {
                StringBuilder b = new StringBuilder();
                b.append(ret.equals("V") ? 'V' : ret.equals("Z") ? 'Z' : 'L');
                for (String p : params)
                    b.append(p.equals("Z") ? 'Z' : p.equals("V") ? 'V'
                            : p.equals("J") ? 'J' : 'L');
                return b.toString();
            }
        }
        static class Fld { String cls, type, name;
            Fld(String c, String t, String n) { cls = c; type = t; name = n; } }
        static class Mth { String cls, name; Proto proto;
            Mth(String c, String n, Proto p) { cls = c; name = n; proto = p; } }
        static class Code { int regs, ins, outs; short[] insns;
            int tryStart = -1, tryCount, handlerAddr; }
        Proto proto(String ret, String... params) {
            Proto p = new Proto(ret, params);
            for (Proto q : protos) if (q.key().equals(p.key())) return q;
            protos.add(p); return p;
        }
        Mth method(String cls, String name, Proto p) {
            // تكرار method_id بيخلي الديكس غير صالح (Out-of-order
            // method_ids) والنسخة بتكرش عند الفتح — كان يصير مع
            // كل تطبيق بلا AppComponentFactory لأن <init> الوسيط
            // بينضاف مرتين. منمنع التكرار من الأساس.
            for (Mth m : methods)
                if (m.cls.equals(cls) && m.name.equals(name)
                        && m.proto.key().equals(p.key())) return m;
            Mth m = new Mth(cls, name, p); methods.add(m); return m;
        }
        int mIdx(String cls, String name, Proto p) {
            for (int i = 0; i < methods.size(); i++) {
                Mth m = methods.get(i);
                if (m.cls.equals(cls) && m.name.equals(name)
                        && m.proto.key().equals(p.key())) return i;
            }
            throw new IllegalStateException("method " + cls + name);
        }
        int fIdx(String cls, String name) {
            for (int i = 0; i < fields.size(); i++)
                if (fields.get(i).cls.equals(cls)
                        && fields.get(i).name.equals(name)) return i;
            throw new IllegalStateException("field " + name);
        }
        int pIdx(Proto p) {
            for (int i = 0; i < protos.size(); i++)
                if (protos.get(i).key().equals(p.key())) return i;
            throw new IllegalStateException("proto");
        }
        static void add(List<Short> l, int... v) {
            for (int x : v) l.add((short) x);
        }
        void invoke(List<Short> l, int op, int mIdx, int... regs) {
            int g = regs.length == 5 ? regs[4] : 0;
            int c = regs.length > 0 ? regs[0] : 0;
            int d = regs.length > 1 ? regs[1] : 0;
            int e = regs.length > 2 ? regs[2] : 0;
            int f = regs.length > 3 ? regs[3] : 0;
            add(l, op | (regs.length << 12) | (g << 8), mIdx,
                    c | (d << 4) | (e << 8) | (f << 12));
        }
        void constStr(List<Short> l, int reg, String s) {
            add(l, 0x1a | (reg << 8), sIdx.get(s));
        }
        static short[] shorts(List<Short> l) {
            short[] a = new short[l.size()];
            for (int i = 0; i < a.length; i++) a[i] = l.get(i);
            return a;
        }
        Code applyCode(Proto pStrTz, Proto pTzV, Proto pLocV,
                       Proto pSetProp, Proto pSetenv) {
            Code apply = new Code(); apply.regs = 3; apply.ins = 0; apply.outs = 3;
            List<Short> l = new ArrayList<>();
            // v6.7.5 سرعة الرد: الفرض الثقيل (ICU/ULocale/LocaleList/
            // setenv) كان ينعاد كل ثانيتين وعند إنشاء كل مكوّن،
            // فبيتقل عملية النسخة وردودها. هلّق فحص خفيف أولاً:
            // إذا الوقت نيويورك واللغة أمريكية وICU نيويورك أصلاً،
            // منرجع فوراً بلا أي فرض. أي انحراف = فرض كامل متل قبل،
            // فالحماية نفسها والفحص ضل كل ثانيتين.
            java.util.List<Integer> driftJumps = new ArrayList<>();
            invoke(l, 0x71, mIdx(tz, "getDefault", proto(tz)));
            add(l, 0x0c);
            invoke(l, 0x6e, mIdx(tz, "getID", proto(str)), 0);
            add(l, 0x0c);
            constStr(l, 1, "America/New_York");
            invoke(l, 0x6e, mIdx(str, "equals",
                    proto("Z", "Ljava/lang/Object;")), 1, 0);
            add(l, 0x0a);
            driftJumps.add(l.size()); add(l, 0x38, 0); // if-eqz -> full
            invoke(l, 0x71, mIdx(locale, "getDefault", proto(locale)));
            add(l, 0x0c);
            add(l, 0x62 | (1 << 8), fIdx(locale, "US"));
            invoke(l, 0x6e, mIdx(locale, "equals",
                    proto("Z", "Ljava/lang/Object;")), 1, 0);
            add(l, 0x0a);
            driftJumps.add(l.size()); add(l, 0x38, 0);
            invoke(l, 0x71, mIdx("Landroid/icu/util/TimeZone;", "getDefault",
                    proto("Landroid/icu/util/TimeZone;")));
            add(l, 0x0c);
            invoke(l, 0x6e, mIdx("Landroid/icu/util/TimeZone;", "getID",
                    proto(str)), 0);
            add(l, 0x0c);
            constStr(l, 1, "America/New_York");
            invoke(l, 0x6e, mIdx(str, "equals",
                    proto("Z", "Ljava/lang/Object;")), 1, 0);
            add(l, 0x0a);
            driftJumps.add(l.size()); add(l, 0x38, 0);
            add(l, 0x0e); // return-void: كل شي مضبوط، بلا فرض ثقيل
            int fullPos = l.size();
            for (int jp : driftJumps) l.set(jp + 1, (short) (fullPos - jp));
            constStr(l, 0, "America/New_York");
            invoke(l, 0x71, mIdx(tz, "getTimeZone", pStrTz), 0);
            add(l, 0x0c);
            invoke(l, 0x71, mIdx(tz, "setDefault", pTzV), 0);
            add(l, 0x62, fIdx(locale, "US"));
            invoke(l, 0x71, mIdx(locale, "setDefault", pLocV), 0);
            constStr(l, 0, "user.timezone");
            constStr(l, 1, "America/New_York");
            invoke(l, 0x71, mIdx("Ljava/lang/System;", "setProperty", pSetProp), 0, 1);
            int tryStart = l.size();
            constStr(l, 0, "TZ");
            constStr(l, 1, "America/New_York");
            add(l, 0x12 | (2 << 8) | (1 << 12));
            invoke(l, 0x71, mIdx("Landroid/system/Os;", "setenv", pSetenv), 0, 1, 2);
            // v6.7.2 ICU الأصلي (Hermes/React Native/WebView) ما بيقرأ
            // TimeZone.setDefault لحاله؛ منفرض ICU وULocale كمان،
            // وخاصية persist.sys.timezone على مستوى عملية النسخة.
            constStr(l, 0, "persist.sys.timezone");
            constStr(l, 1, "America/New_York");
            invoke(l, 0x71, mIdx("Ljava/lang/System;", "setProperty", pSetProp), 0, 1);
            constStr(l, 0, "America/New_York");
            invoke(l, 0x71, mIdx("Landroid/icu/util/TimeZone;", "getTimeZone",
                    proto("Landroid/icu/util/TimeZone;", str)), 0);
            add(l, 0x0c);
            invoke(l, 0x71, mIdx("Landroid/icu/util/TimeZone;", "setDefault",
                    proto("V", "Landroid/icu/util/TimeZone;")), 0);
            constStr(l, 0, "en-US");
            invoke(l, 0x71, mIdx("Landroid/icu/util/ULocale;", "forLanguageTag",
                    proto("Landroid/icu/util/ULocale;", str)), 0);
            add(l, 0x0c);
            invoke(l, 0x71, mIdx("Landroid/icu/util/ULocale;", "setDefault",
                    proto("V", "Landroid/icu/util/ULocale;")), 0);
            constStr(l, 0, "en-US");
            invoke(l, 0x71, mIdx("Landroid/os/LocaleList;", "forLanguageTags",
                    proto("Landroid/os/LocaleList;", str)), 0);
            add(l, 0x0c);
            invoke(l, 0x71, mIdx("Landroid/os/LocaleList;", "setDefault",
                    proto("V", "Landroid/os/LocaleList;")), 0);
            apply.tryStart = tryStart;
            apply.tryCount = l.size() - tryStart;
            apply.handlerAddr = l.size();
            add(l, 0x0e);
            apply.insns = shorts(l);
            return apply;
        }
        byte[] build() throws Exception {
            Proto pVV = proto("V");
            Proto pCtxV = proto("V", ctx);
            Proto pStrTz = proto(tz, str);
            Proto pTzV = proto("V", tz);
            Proto pLocV = proto("V", locale);
            Proto pSetProp = proto(str, str, str);
            Proto pSetenv = proto("V", str, str, "Z");
            Proto pStrV = proto("V", str);
            Proto pReg = proto(intent, receiver, filter);
            Proto pOnRx = proto("V", ctx, intent);
            String cl = "Ljava/lang/ClassLoader;";
            String application = "Landroid/app/Application;";
            String activity = "Landroid/app/Activity;";
            String service = "Landroid/app/Service;";
            String provider = "Landroid/content/ContentProvider;";
            String appInfo = "Landroid/content/pm/ApplicationInfo;";
            Proto pInstApp = proto(application, cl, str);
            Proto pInstAct = proto(activity, cl, str, intent);
            Proto pInstSvc = proto(service, cl, str, intent);
            Proto pInstRx = proto(receiver, cl, str, intent);
            Proto pInstProv = proto(provider, cl, str);
            Proto pInstCl = proto(cl, cl, appInfo);
            Proto pDelegate = proto(acf);
            Proto pForName = proto("Ljava/lang/Class;", str);
            Proto pNewInst = proto("Ljava/lang/Object;");
            String holder = factoryMode ? fac : app;
            method(holder, "apply", pVV);
            method(tz, "getTimeZone", pStrTz);
            method(tz, "setDefault", pTzV);
            method(locale, "setDefault", pLocV);
            method("Ljava/lang/System;", "setProperty", pSetProp);
            method("Landroid/system/Os;", "setenv", pSetenv);
            // v6.7.2 ICU + خيط إعادة فرض دوري
            method("Landroid/icu/util/TimeZone;", "getTimeZone",
                    proto("Landroid/icu/util/TimeZone;", str));
            method("Landroid/icu/util/TimeZone;", "setDefault",
                    proto("V", "Landroid/icu/util/TimeZone;"));
            method("Landroid/icu/util/ULocale;", "forLanguageTag",
                    proto("Landroid/icu/util/ULocale;", str));
            method("Landroid/icu/util/ULocale;", "setDefault",
                    proto("V", "Landroid/icu/util/ULocale;"));
            method("Landroid/os/LocaleList;", "forLanguageTags",
                    proto("Landroid/os/LocaleList;", str));
            method("Landroid/os/LocaleList;", "setDefault",
                    proto("V", "Landroid/os/LocaleList;"));
            // فحص الانحراف الخفيف قبل الفرض الثقيل (متل الخاصة)
            method(tz, "getDefault", proto(tz));
            method(tz, "getID", proto(str));
            method(locale, "getDefault", proto(locale));
            method(locale, "equals", proto("Z", "Ljava/lang/Object;"));
            method(str, "equals", proto("Z", "Ljava/lang/Object;"));
            method("Landroid/icu/util/TimeZone;", "getDefault",
                    proto("Landroid/icu/util/TimeZone;"));
            method("Landroid/icu/util/TimeZone;", "getID", proto(str));
            method(rx, "<init>", pVV);
            method(rx, "run", pVV);
            method("Ljava/lang/Object;", "<init>", pVV);
            method("Ljava/lang/Thread;", "<init>",
                    proto("V", "Ljava/lang/Runnable;"));
            method("Ljava/lang/Thread;", "setDaemon", proto("V", "Z"));
            method("Ljava/lang/Thread;", "start", pVV);
            method("Ljava/lang/Thread;", "sleep", proto("V", "J"));
            fields.add(new Fld(locale, locale, "US"));
            List<Object[]> defs = new ArrayList<>();
            if (factoryMode) {
                method(acf, "<init>", pVV);
                method(fac, "<init>", pVV);
                method(fac, "delegate", pDelegate);
                method("Ljava/lang/Class;", "forName", pForName);
                method("Ljava/lang/Class;", "newInstance", pNewInst);
                String[][] inst = {
                        {"instantiateApplication", null},
                        {"instantiateActivity", null},
                        {"instantiateService", null},
                        {"instantiateReceiver", null},
                        {"instantiateProvider", null},
                        {"instantiateClassLoader", null}};
                Proto[] instProtos = {pInstApp, pInstAct, pInstSvc,
                        pInstRx, pInstProv, pInstCl};
                for (int i = 0; i < inst.length; i++) {
                    method(fac, inst[i][0], instProtos[i]);
                    method(acf, inst[i][0], instProtos[i]);
                }
                fields.add(new Fld(fac, acf, "delegate"));
            } else {
                method(orig, "<init>", pVV);
                method(orig, "attachBaseContext", pCtxV);
                method(orig, "onCreate", pVV);
                method(receiver, "<init>", pVV);
                method(app, "<init>", pVV);
                method(app, "attachBaseContext", pCtxV);
                method(app, "onCreate", pVV);
                method(rx, "<init>", pVV);
                method(rx, "onReceive", pOnRx);
                method(filter, "<init>", pStrV);
                method(ctx, "registerReceiver", pReg);
            }
            String[] strs = {"America/New_York", "user.timezone", "TZ",
                    "android.intent.action.TIMEZONE_CHANGED", "<init>",
                    "apply", "attachBaseContext", "onCreate", "onReceive",
                    "getTimeZone", "setDefault", "setProperty", "setenv",
                    "registerReceiver", "US", "delegate", "forName",
                    "newInstance", "instantiateApplication",
                    "instantiateActivity", "instantiateService",
                    "instantiateReceiver", "instantiateProvider",
                    "instantiateClassLoader", "persist.sys.timezone",
                    "en-US", "forLanguageTag", "run", "setDaemon",
                    "start", "sleep", "getDefault", "getID", "equals"};
            for (String s : strs) strings.add(s);
            for (Proto p : protos) {
                strings.add(p.shorty());
                types.add(p.ret); types.addAll(p.params);
            }
            for (Mth m : methods) { strings.add(m.name); types.add(m.cls); }
            for (Fld f : fields) { strings.add(f.name); types.add(f.cls); types.add(f.type); }
            types.add(holder);
            types.add(rx); types.add("Ljava/lang/Runnable;");
            if (!factoryMode) { types.add(orig); types.add(receiver); }
            for (String t : types) strings.add(t);
            List<String> strList = new ArrayList<>(strings);
            sIdx = new HashMap<>();
            for (int i = 0; i < strList.size(); i++) sIdx.put(strList.get(i), i);
            List<String> typeList = new ArrayList<>(types);
            tIdx = new HashMap<>();
            for (int i = 0; i < typeList.size(); i++) tIdx.put(typeList.get(i), i);
            Collections.sort(protos, (a, b) -> {
                int c = Integer.compare(tIdx.get(a.ret), tIdx.get(b.ret));
                if (c != 0) return c;
                int n = Math.min(a.params.size(), b.params.size());
                for (int i = 0; i < n; i++) {
                    c = Integer.compare(tIdx.get(a.params.get(i)),
                            tIdx.get(b.params.get(i)));
                    if (c != 0) return c;
                }
                return Integer.compare(a.params.size(), b.params.size());
            });
            Collections.sort(fields, (a, b) -> {
                int c = Integer.compare(tIdx.get(a.cls), tIdx.get(b.cls));
                if (c != 0) return c;
                c = Integer.compare(sIdx.get(a.name), sIdx.get(b.name));
                return c != 0 ? c : Integer.compare(tIdx.get(a.type), tIdx.get(b.type));
            });
            Collections.sort(methods, (a, b) -> {
                int c = Integer.compare(tIdx.get(a.cls), tIdx.get(b.cls));
                if (c != 0) return c;
                c = Integer.compare(sIdx.get(a.name), sIdx.get(b.name));
                return c != 0 ? c : Integer.compare(pIdx(a.proto), pIdx(b.proto));
            });
            int applyIdx = mIdx(holder, "apply", pVV);
            Code apply = applyCode(pStrTz, pTzV, pLocV, pSetProp, pSetenv);
            List<Short> l;
            if (factoryMode) {
                Code init = new Code(); init.regs = 3; init.ins = 1; init.outs = 2;
                l = new ArrayList<>();
                invoke(l, 0x70, mIdx(acf, "<init>", pVV), 2);
                // v6.7.2 الفرض من أول لحظة بإنشاء الوسيط نفسه،
                // وخيط daemon بيعيد الفرض كل ثانيتين حتى لو
                // التطبيق أو النظام رجّع منطقة سورية بعدين.
                invoke(l, 0x71, applyIdx);
                int tTry = l.size();
                add(l, 0x22, tIdx.get(rx));
                invoke(l, 0x70, mIdx(rx, "<init>", pVV), 0);
                add(l, 0x22 | (1 << 8), tIdx.get("Ljava/lang/Thread;"));
                invoke(l, 0x70, mIdx("Ljava/lang/Thread;", "<init>",
                        proto("V", "Ljava/lang/Runnable;")), 1, 0);
                add(l, 0x12 | (0 << 8) | (1 << 12));
                invoke(l, 0x6e, mIdx("Ljava/lang/Thread;", "setDaemon",
                        proto("V", "Z")), 1, 0);
                invoke(l, 0x6e, mIdx("Ljava/lang/Thread;", "start", pVV), 1);
                init.tryStart = tTry;
                init.tryCount = l.size() - tTry;
                init.handlerAddr = l.size();
                add(l, 0x0e); init.insns = shorts(l);
                // TzRx: حلقة إعادة فرض
                Code rxInit2 = new Code(); rxInit2.regs = 1; rxInit2.ins = 1; rxInit2.outs = 1;
                l = new ArrayList<>();
                invoke(l, 0x70, mIdx("Ljava/lang/Object;", "<init>", pVV), 0);
                add(l, 0x0e); rxInit2.insns = shorts(l);
                Code run2 = new Code(); run2.regs = 3; run2.ins = 1; run2.outs = 2;
                l = new ArrayList<>();
                int loopPos = l.size();
                invoke(l, 0x71, applyIdx);
                int sTry = l.size();
                add(l, 0x16 | (0 << 8), 2000, 0); // const-wide/32 v0, 2000
                invoke(l, 0x71, mIdx("Ljava/lang/Thread;", "sleep",
                        proto("V", "J")), 0);
                run2.tryStart = sTry;
                run2.tryCount = l.size() - sTry;
                int gotoPos = l.size();
                add(l, 0x28, 0); // goto loop (patch)
                run2.handlerAddr = l.size();
                int goto2Pos = l.size();
                add(l, 0x28, 0);
                l.set(gotoPos + 1, (short) (loopPos - gotoPos));
                l.set(goto2Pos + 1, (short) (loopPos - goto2Pos));
                run2.insns = shorts(l);
                // delegate(): كسول، بيرجع Factory الأصلي أو null
                Code del = new Code(); del.regs = 2; del.ins = 1; del.outs = 1;
                l = new ArrayList<>();
                add(l, 0x54 | (0 << 8) | (1 << 12), fIdx(fac, "delegate"));
                int ifNePos = l.size();
                add(l, 0x39 | (0 << 8), 0); // if-nez v0, ret (patch)
                int tryStart = l.size();
                constStr(l, 0, origFactory.substring(1,
                        origFactory.length() - 1).replace('/', '.'));
                invoke(l, 0x71, mIdx("Ljava/lang/Class;", "forName", pForName), 0);
                add(l, 0x0c);
                invoke(l, 0x6e, mIdx("Ljava/lang/Class;", "newInstance", pNewInst), 0);
                add(l, 0x0c);
                add(l, 0x1f, tIdx.get(acf)); // check-cast v0
                add(l, 0x5b | (0 << 8) | (1 << 12), fIdx(fac, "delegate"));
                del.tryStart = tryStart;
                del.tryCount = l.size() - tryStart;
                int retPos = l.size();
                add(l, 0x11); // return-object v0
                del.handlerAddr = l.size();
                add(l, 0x12 | (0 << 8)); // const/4 v0, 0
                add(l, 0x11);
                l.set(ifNePos + 1, (short) (retPos - ifNePos));
                del.insns = shorts(l);
                Object[][] virt = new Object[6][];
                String[] names = {"instantiateApplication",
                        "instantiateActivity", "instantiateService",
                        "instantiateReceiver", "instantiateProvider",
                        "instantiateClassLoader"};
                Proto[] ps = {pInstApp, pInstAct, pInstSvc, pInstRx,
                        pInstProv, pInstCl};
                for (int i = 0; i < names.length; i++) {
                    int argc = ps[i].params.size();
                    Code c = new Code();
                    c.ins = argc + 1;
                    c.regs = argc + 3; // v0,v1 + params
                    c.outs = argc + 1;
                    int p0 = 2;
                    l = new ArrayList<>();
                    invoke(l, 0x71, applyIdx);
                    invoke(l, 0x70, mIdx(fac, "delegate", pDelegate), p0);
                    add(l, 0x0c); // move-result-object v0
                    int ifEqPos = l.size();
                    add(l, 0x38 | (0 << 8), 0); // if-eqz v0, super (patch)
                    int[] args = new int[argc + 1];
                    args[0] = 0;
                    for (int k = 0; k < argc; k++) args[k + 1] = p0 + 1 + k;
                    invoke(l, 0x6e, mIdx(acf, names[i], ps[i]), args);
                    add(l, 0x0c);
                    add(l, 0x11);
                    int superPos = l.size();
                    int[] sargs = new int[argc + 1];
                    for (int k = 0; k <= argc; k++) sargs[k] = p0 + k;
                    invoke(l, 0x6f, mIdx(acf, names[i], ps[i]), sargs);
                    add(l, 0x0c);
                    add(l, 0x11);
                    l.set(ifEqPos + 1, (short) (superPos - ifEqPos));
                    c.insns = shorts(l);
                    virt[i] = new Object[]{mIdx(fac, names[i], ps[i]), 0x1, c};
                }
                defs.add(new Object[]{fac, acf,
                        new Object[][]{
                                {mIdx(fac, "<init>", pVV), 0x10001, init},
                                {applyIdx, 0x9, apply},
                                {mIdx(fac, "delegate", pDelegate), 0x2, del}},
                        virt,
                        new Object[][]{{fIdx(fac, "delegate"), 0x2}}});
                defs.add(new Object[]{rx, "Ljava/lang/Object;",
                        new Object[][]{{mIdx(rx, "<init>", pVV), 0x10001, rxInit2}},
                        new Object[][]{{mIdx(rx, "run", pVV), 0x1, run2}},
                        new Object[0][],
                        new String[]{"Ljava/lang/Runnable;"}});
            } else {
                Code appInit = new Code(); appInit.regs = 1; appInit.ins = 1; appInit.outs = 1;
                l = new ArrayList<>();
                invoke(l, 0x70, mIdx(orig, "<init>", pVV), 0);
                add(l, 0x0e); appInit.insns = shorts(l);
                Code attach = new Code(); attach.regs = 5; attach.ins = 2; attach.outs = 3;
                l = new ArrayList<>();
                invoke(l, 0x71, applyIdx);
                invoke(l, 0x6f, mIdx(orig, "attachBaseContext", pCtxV), 3, 4);
                int aTry = l.size();
                add(l, 0x22, tIdx.get(rx));
                invoke(l, 0x70, mIdx(rx, "<init>", pVV), 0);
                add(l, 0x22 | (1 << 8), tIdx.get(filter));
                constStr(l, 2, "android.intent.action.TIMEZONE_CHANGED");
                invoke(l, 0x70, mIdx(filter, "<init>", pStrV), 1, 2);
                invoke(l, 0x6e, mIdx(ctx, "registerReceiver", pReg), 3, 0, 1);
                attach.tryStart = aTry;
                attach.tryCount = l.size() - aTry;
                attach.handlerAddr = l.size();
                invoke(l, 0x71, applyIdx);
                add(l, 0x0e); attach.insns = shorts(l);
                Code onCreate = new Code(); onCreate.regs = 1; onCreate.ins = 1; onCreate.outs = 1;
                l = new ArrayList<>();
                invoke(l, 0x71, applyIdx);
                invoke(l, 0x6f, mIdx(orig, "onCreate", pVV), 0);
                add(l, 0x0e); onCreate.insns = shorts(l);
                Code rxInit = new Code(); rxInit.regs = 1; rxInit.ins = 1; rxInit.outs = 1;
                l = new ArrayList<>();
                invoke(l, 0x70, mIdx(receiver, "<init>", pVV), 0);
                add(l, 0x0e); rxInit.insns = shorts(l);
                Code onRx = new Code(); onRx.regs = 2; onRx.ins = 2; onRx.outs = 0;
                l = new ArrayList<>();
                invoke(l, 0x71, applyIdx);
                add(l, 0x0e); onRx.insns = shorts(l);
                defs.add(new Object[]{app, orig,
                        new Object[][]{
                                {mIdx(app, "<init>", pVV), 0x10001, appInit},
                                {applyIdx, 0x9, apply}},
                        new Object[][]{
                                {mIdx(app, "attachBaseContext", pCtxV), 0x4, attach},
                                {mIdx(app, "onCreate", pVV), 0x1, onCreate}},
                        new Object[0][]});
                defs.add(new Object[]{rx, receiver,
                        new Object[][]{{mIdx(rx, "<init>", pVV), 0x10001, rxInit}},
                        new Object[][]{{mIdx(rx, "onReceive", pOnRx), 0x1, onRx}},
                        new Object[0][]});
            }
            Collections.sort(defs, (a, b) -> Integer.compare(
                    tIdx.get((String) a[0]), tIdx.get((String) b[0])));
            for (Object[] d : defs) {
                Arrays.sort((Object[][]) d[2],
                        (a, b) -> Integer.compare((Integer) a[0], (Integer) b[0]));
                Arrays.sort((Object[][]) d[3],
                        (a, b) -> Integer.compare((Integer) a[0], (Integer) b[0]));
                Arrays.sort((Object[][]) d[4],
                        (a, b) -> Integer.compare((Integer) a[0], (Integer) b[0]));
            }
            // ---- layout ----
            int stringIdsOff = 112;
            int typeIdsOff = stringIdsOff + strList.size() * 4;
            int protoIdsOff = typeIdsOff + typeList.size() * 4;
            int fieldIdsOff = protoIdsOff + protos.size() * 12;
            int methodIdsOff = fieldIdsOff + fields.size() * 8;
            int classDefsOff = methodIdsOff + methods.size() * 8;
            int dataOff = classDefsOff + defs.size() * 32;
            int off = dataOff;
            int[] strDataOff = new int[strList.size()];
            List<byte[]> strData = new ArrayList<>();
            for (int i = 0; i < strList.size(); i++) {
                String s = strList.get(i);
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                writeUleb(b, s.length());
                b.write(s.getBytes(StandardCharsets.UTF_8));
                b.write(0);
                strData.add(b.toByteArray());
                strDataOff[i] = off; off += b.size();
            }
            off = align4(off);
            Map<String, Integer> typeListOff = new HashMap<>();
            List<byte[]> typeLists = new ArrayList<>();
            List<Integer> typeListOffs = new ArrayList<>();
            for (Proto p : protos) {
                if (p.params.isEmpty() || typeListOff.containsKey(p.params.toString()))
                    continue;
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                write32(b, p.params.size());
                for (String t : p.params) write16(b, tIdx.get(t));
                while (b.size() % 4 != 0) b.write(0);
                typeListOff.put(p.params.toString(), off);
                typeLists.add(b.toByteArray()); typeListOffs.add(off);
                off += b.size();
            }
            Map<Code, Integer> codeOff = new IdentityHashMap<>();
            List<byte[]> codeBytes = new ArrayList<>();
            List<Integer> codeOffs = new ArrayList<>();
            for (Object[] d : defs) {
                for (int part = 2; part <= 3; part++) {
                    for (Object[] e : (Object[][]) d[part]) {
                        Code c = (Code) e[2];
                        off = align4(off);
                        byte[] cb = codeBytes(c);
                        codeOff.put(c, off);
                        codeBytes.add(cb); codeOffs.add(off);
                        off += cb.length;
                    }
                }
            }
            int[] classDataOff = new int[defs.size()];
            List<byte[]> classData = new ArrayList<>();
            for (int i = 0; i < defs.size(); i++) {
                Object[] d = defs.get(i);
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                Object[][] instFields = (Object[][]) d[4];
                writeUleb(b, 0); writeUleb(b, instFields.length);
                Object[][] direct = (Object[][]) d[2];
                Object[][] virt = (Object[][]) d[3];
                writeUleb(b, direct.length); writeUleb(b, virt.length);
                int prev = 0;
                for (Object[] e : instFields) {
                    writeUleb(b, (Integer) e[0] - prev); prev = (Integer) e[0];
                    writeUleb(b, (Integer) e[1]);
                }
                prev = 0;
                for (Object[] e : direct) {
                    writeUleb(b, (Integer) e[0] - prev); prev = (Integer) e[0];
                    writeUleb(b, (Integer) e[1]);
                    writeUleb(b, codeOff.get((Code) e[2]));
                }
                prev = 0;
                for (Object[] e : virt) {
                    writeUleb(b, (Integer) e[0] - prev); prev = (Integer) e[0];
                    writeUleb(b, (Integer) e[1]);
                    writeUleb(b, codeOff.get((Code) e[2]));
                }
                classDataOff[i] = off;
                classData.add(b.toByteArray());
                off += b.size();
            }
            off = align4(off);
            int mapOff = off;
            List<int[]> map = new ArrayList<>();
            map.add(new int[]{0x0000, 1, 0});
            map.add(new int[]{0x0001, strList.size(), stringIdsOff});
            map.add(new int[]{0x0002, typeList.size(), typeIdsOff});
            map.add(new int[]{0x0003, protos.size(), protoIdsOff});
            map.add(new int[]{0x0004, fields.size(), fieldIdsOff});
            map.add(new int[]{0x0005, methods.size(), methodIdsOff});
            map.add(new int[]{0x0006, defs.size(), classDefsOff});
            if (!typeLists.isEmpty())
                map.add(new int[]{0x1001, typeLists.size(), typeListOffs.get(0)});
            map.add(new int[]{0x1000, 1, mapOff});
            map.add(new int[]{0x2000, defs.size(), classDataOff[0]});
            map.add(new int[]{0x2001, codeBytes.size(), codeOffs.get(0)});
            map.add(new int[]{0x2002, strList.size(), strDataOff[0]});
            Collections.sort(map, (a, b) -> Integer.compare(a[2], b[2]));
            int total = mapOff + 4 + map.size() * 12;
            byte[] dex = new byte[total];
            System.arraycopy("dex\n035\0".getBytes(StandardCharsets.US_ASCII),
                    0, dex, 0, 8);
            put32(dex, 32, total);
            put32(dex, 36, 112);
            put32(dex, 40, 0x12345678L);
            put32(dex, 52, mapOff);
            put32(dex, 56, strList.size()); put32(dex, 60, stringIdsOff);
            put32(dex, 64, typeList.size()); put32(dex, 68, typeIdsOff);
            put32(dex, 72, protos.size()); put32(dex, 76, protoIdsOff);
            put32(dex, 80, fields.size()); put32(dex, 84, fieldIdsOff);
            put32(dex, 88, methods.size()); put32(dex, 92, methodIdsOff);
            put32(dex, 96, defs.size()); put32(dex, 100, classDefsOff);
            put32(dex, 104, total - dataOff); put32(dex, 108, dataOff);
            for (int i = 0; i < strList.size(); i++)
                put32(dex, stringIdsOff + i * 4, strDataOff[i]);
            for (int i = 0; i < typeList.size(); i++)
                put32(dex, typeIdsOff + i * 4, sIdx.get(typeList.get(i)));
            for (int i = 0; i < protos.size(); i++) {
                Proto p = protos.get(i);
                int o = protoIdsOff + i * 12;
                put32(dex, o, sIdx.get(p.shorty()));
                put32(dex, o + 4, tIdx.get(p.ret));
                put32(dex, o + 8, p.params.isEmpty() ? 0
                        : typeListOff.get(p.params.toString()));
            }
            for (int i = 0; i < fields.size(); i++) {
                Fld f = fields.get(i);
                int o = fieldIdsOff + i * 8;
                put16(dex, o, tIdx.get(f.cls));
                put16(dex, o + 2, tIdx.get(f.type));
                put32(dex, o + 4, sIdx.get(f.name));
            }
            for (int i = 0; i < methods.size(); i++) {
                Mth m = methods.get(i);
                int o = methodIdsOff + i * 8;
                put16(dex, o, tIdx.get(m.cls));
                put16(dex, o + 2, pIdx(m.proto));
                put32(dex, o + 4, sIdx.get(m.name));
            }
            for (int i = 0; i < defs.size(); i++) {
                Object[] d = defs.get(i);
                int o = classDefsOff + i * 32;
                put32(dex, o, tIdx.get((String) d[0]));
                put32(dex, o + 4, 0x1);
                put32(dex, o + 8, tIdx.get((String) d[1]));
                if (d.length > 5) put32(dex, o + 12, typeListOff.get(
                        Arrays.asList((String[]) d[5]).toString()));
                put32(dex, o + 16, 0xffffffffL);
                put32(dex, o + 24, classDataOff[i]);
            }
            for (int i = 0; i < strData.size(); i++)
                System.arraycopy(strData.get(i), 0, dex, strDataOff[i],
                        strData.get(i).length);
            for (int i = 0; i < typeLists.size(); i++)
                System.arraycopy(typeLists.get(i), 0, dex, typeListOffs.get(i),
                        typeLists.get(i).length);
            for (int i = 0; i < codeBytes.size(); i++)
                System.arraycopy(codeBytes.get(i), 0, dex, codeOffs.get(i),
                        codeBytes.get(i).length);
            for (int i = 0; i < classData.size(); i++)
                System.arraycopy(classData.get(i), 0, dex, classDataOff[i],
                        classData.get(i).length);
            put32(dex, mapOff, map.size());
            for (int i = 0; i < map.size(); i++) {
                int o = mapOff + 4 + i * 12;
                put16(dex, o, map.get(i)[0]);
                put32(dex, o + 4, map.get(i)[1]);
                put32(dex, o + 8, map.get(i)[2]);
            }
            fixDex(dex);
            return dex;
        }
        static int align4(int v) { return (v + 3) & ~3; }
        static void put16(byte[] b, int o, int v) {
            b[o] = (byte) v; b[o + 1] = (byte) (v >> 8);
        }
        static byte[] codeBytes(Code c) throws Exception {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            write16(b, c.regs); write16(b, c.ins); write16(b, c.outs);
            write16(b, c.tryStart >= 0 ? 1 : 0);
            write32(b, 0);
            write32(b, c.insns.length);
            for (short s : c.insns) write16(b, s & 0xffff);
            if (c.tryStart >= 0) {
                if (c.insns.length % 2 != 0) write16(b, 0);
                write32(b, c.tryStart);
                write16(b, c.tryCount);
                write16(b, 1);
                writeUleb(b, 1);
                b.write(0);
                writeUleb(b, c.handlerAddr);
            }
            return b.toByteArray();
        }
        static void writeUleb(ByteArrayOutputStream b, int v) {
            do {
                int cur = v & 0x7f;
                v >>>= 7;
                if (v != 0) cur |= 0x80;
                b.write(cur);
            } while (v != 0);
        }
    }

    // ---------- APK Signature Scheme v2 ----------
    static void signV2(File unsigned, File out, PrivateKey key, X509Certificate cert)
            throws Exception {
        RandomAccessFile raf = new RandomAccessFile(unsigned, "r");
        long len = raf.length();
        byte[] tail = new byte[22];
        raf.seek(len - 22); raf.readFully(tail);
        if (u32(tail, 0) != 0x06054b50L) throw new IOException("bad EOCD for signing");
        long cdSize = u32(tail, 12), cdOff = u32(tail, 16);
        // content digest over: [0,cdOff) + CD + EOCD(with cdOff as-is here,
        // because signing block is inserted at cdOff and EOCD offset in the
        // final file points after the block; per spec the EOCD used for
        // digest has CD offset = signing block start = cdOff)
        List<byte[]> chunkDigests = new ArrayList<>();
        digestSection(raf, 0, cdOff, chunkDigests);
        digestSection(raf, cdOff, cdSize, chunkDigests);
        // EOCD section from memory
        digestBytes(tail, chunkDigests);
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0x5a);
        md.update(le32(chunkDigests.size()));
        for (byte[] cd : chunkDigests) md.update(cd);
        byte[] contentDigest = md.digest();

        final int ALG = 0x0103; // RSASSA-PKCS1-v1_5 with SHA-256
        ByteArrayOutputStream digests = new ByteArrayOutputStream();
        ByteArrayOutputStream oneDigest = new ByteArrayOutputStream();
        oneDigest.write(le32(ALG)); oneDigest.write(lp(contentDigest));
        digests.write(lp(oneDigest.toByteArray()));
        ByteArrayOutputStream certs = new ByteArrayOutputStream();
        certs.write(lp(cert.getEncoded()));
        ByteArrayOutputStream signedData = new ByteArrayOutputStream();
        signedData.write(lp(digests.toByteArray()));
        signedData.write(lp(certs.toByteArray()));
        signedData.write(lp(new byte[0])); // additional attributes: empty seq
        byte[] sd = signedData.toByteArray();

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(key); sig.update(sd);
        byte[] signature = sig.sign();
        ByteArrayOutputStream oneSig = new ByteArrayOutputStream();
        oneSig.write(le32(ALG)); oneSig.write(lp(signature));
        ByteArrayOutputStream sigs = new ByteArrayOutputStream();
        sigs.write(lp(oneSig.toByteArray()));
        ByteArrayOutputStream signer = new ByteArrayOutputStream();
        signer.write(lp(sd));
        signer.write(lp(sigs.toByteArray()));
        signer.write(lp(cert.getPublicKey().getEncoded()));
        byte[] signerB = signer.toByteArray();

        // v2 block value: sequence (uint32 total) of length-prefixed signers
        ByteArrayOutputStream v2val = new ByteArrayOutputStream();
        v2val.write(lp(lp(signerB)));
        byte[] v2 = v2val.toByteArray();
        long pairLen = 4L + v2.length;
        long blockSize = 8 + 8 + pairLen + 8 + 16; // size fields + pair + magic
        // block: uint64(size-8) pairs uint64(size-8) magic
        ByteArrayOutputStream block = new ByteArrayOutputStream();
        block.write(le64(blockSize - 8));
        block.write(le64(pairLen));
        block.write(le32(0x7109871a));
        block.write(v2);
        block.write(le64(blockSize - 8));
        block.write("APK Sig Block 42".getBytes(StandardCharsets.US_ASCII));
        byte[] blockB = block.toByteArray();
        if (blockB.length != blockSize) throw new IOException("signing block size mismatch");

        BufferedOutputStream os = new BufferedOutputStream(new FileOutputStream(out));
        try {
            copyRange(raf, 0, cdOff, os);
            os.write(blockB);
            copyRange(raf, cdOff, cdSize, os);
            byte[] eocd = tail.clone();
            put32(eocd, 16, cdOff + blockB.length);
            os.write(eocd);
        } finally { os.close(); raf.close(); }
    }

    static void digestSection(RandomAccessFile raf, long off, long size,
                              List<byte[]> out) throws Exception {
        raf.seek(off);
        long left = size;
        byte[] buf = new byte[1024 * 1024];
        while (left > 0) {
            int want = (int) Math.min(buf.length, left);
            raf.readFully(buf, 0, want);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((byte) 0xa5); md.update(le32(want)); md.update(buf, 0, want);
            out.add(md.digest());
            left -= want;
        }
        if (size == 0) { /* empty section contributes no chunks */ }
    }

    static void digestBytes(byte[] b, List<byte[]> out) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0xa5); md.update(le32(b.length)); md.update(b);
        out.add(md.digest());
    }

    static void copyRange(RandomAccessFile raf, long off, long size, OutputStream os)
            throws Exception {
        raf.seek(off);
        byte[] buf = new byte[65536]; long left = size;
        while (left > 0) {
            int r = raf.read(buf, 0, (int) Math.min(buf.length, left));
            if (r < 0) throw new IOException("short copy");
            os.write(buf, 0, r); left -= r;
        }
    }

    // ---------- small helpers ----------
    static byte[] lp(byte[] b) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(le32(b.length)); o.write(b);
        return o.toByteArray();
    }
    static byte[] le32(long v) {
        return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }
    static byte[] le64(long v) {
        byte[] b = new byte[8];
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >> (8 * i));
        return b;
    }
    static void put32(byte[] b, int off, long v) {
        b[off] = (byte) v; b[off + 1] = (byte) (v >> 8);
        b[off + 2] = (byte) (v >> 16); b[off + 3] = (byte) (v >> 24);
    }
    static int u16(byte[] b, int o) { return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8); }
    static long u32(byte[] b, int o) {
        return (b[o] & 0xffL) | ((b[o + 1] & 0xffL) << 8)
                | ((b[o + 2] & 0xffL) << 16) | ((b[o + 3] & 0xffL) << 24);
    }
    static void w16(OutputStream o, int v) throws IOException {
        o.write(v & 0xff); o.write((v >> 8) & 0xff);
    }
    static void w32(OutputStream o, long v) throws IOException { o.write(le32(v)); }
    static long crc32(byte[] b) { CRC32 c = new CRC32(); c.update(b); return c.getValue(); }
    static byte[] deflate(byte[] raw) throws IOException {
        Deflater def = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        def.setInput(raw); def.finish();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        while (!def.finished()) {
            int r = def.deflate(buf);
            if (r > 0) o.write(buf, 0, r);
        }
        def.end();
        return o.toByteArray();
    }
}
