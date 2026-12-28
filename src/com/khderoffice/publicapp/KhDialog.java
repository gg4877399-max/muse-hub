package com.khderoffice.publicapp;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

// v3.3.0 حوارات مخصصة بهوية التصميم الجديد بدل حوارات النظام
// الرمادية الغامقة: بطاقة عائمة فاتحة بزوايا كبيرة وظل، خط Tajawal،
// ألوان اللوحة المختارة، أزرار واضحة مقروءة، بلا إيموجي.
// نفس واجهة AlertDialog.Builder المستعملة بالتطبيق حتى تتبدل كل
// الحوارات دفعة وحدة وتبقى الوظائف متل ما هي.
class KhDialog extends Dialog {
    KhDialog(MainActivity a) {
        super(a);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            getWindow().setDimAmount(0.45f);
        }
    }

    static class Builder {
        final MainActivity a;
        CharSequence title, message;
        View view;
        CharSequence[] items;
        DialogInterface.OnClickListener itemsListener;
        CharSequence posText, negText, neuText;
        DialogInterface.OnClickListener posListener, negListener, neuListener;
        boolean cancelable = true;

        Builder(MainActivity a) { this.a = a; }
        Builder setTitle(CharSequence t) { title = t; return this; }
        Builder setMessage(CharSequence m) { message = m; return this; }
        Builder setView(View v) { view = v; return this; }
        Builder setItems(CharSequence[] it, DialogInterface.OnClickListener l) {
            items = it; itemsListener = l; return this;
        }
        Builder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) {
            posText = t; posListener = l; return this;
        }
        Builder setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) {
            negText = t; negListener = l; return this;
        }
        Builder setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) {
            neuText = t; neuListener = l; return this;
        }
        Builder setCancelable(boolean c) { cancelable = c; return this; }

        // إزالة الإيموجي والرموز من أول النص (الأيقونة مرسومة بدلها).
        static String clean(CharSequence s) {
            if (s == null) return "";
            String t = s.toString().trim();
            int i = 0;
            while (i < t.length()) {
                int cp = t.codePointAt(i);
                if (cp >= 0x1F000 || (cp >= 0x2600 && cp <= 0x27BF)
                        || cp == 0xFE0F || cp == 0x200D || Character.isWhitespace(cp))
                    i += Character.charCount(cp);
                else break;
            }
            return t.substring(i).trim();
        }

        KhDialog create() {
            final KhDialog dlg = new KhDialog(a);
            dlg.setCancelable(cancelable);
            dlg.setCanceledOnTouchOutside(cancelable);

            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(a.softBg(32));
            card.setElevation(a.dp(18));
            card.setPadding(a.dp(22), a.dp(20), a.dp(22), a.dp(18));
            card.setLayoutDirection(a.ar() ? View.LAYOUT_DIRECTION_RTL
                    : View.LAYOUT_DIRECTION_LTR);

            if (title != null && clean(title).length() > 0) {
                LinearLayout head = new LinearLayout(a);
                head.setOrientation(LinearLayout.HORIZONTAL);
                head.setGravity(Gravity.CENTER_VERTICAL);
                // نقطة أيقونة مرسومة بلون اللوحة بدل الإيموجي.
                TextView dot = new TextView(a);
                GradientDrawable dg = new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        new int[]{a.col(5), a.accent2()});
                dg.setCornerRadius(a.dp(999));
                dot.setBackground(dg);
                dot.setElevation(a.dp(4));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        a.dp(14), a.dp(14));
                dlp.setMargins(a.ar() ? a.dp(10) : 0, 0, a.ar() ? 0 : a.dp(10), 0);
                dot.setLayoutParams(dlp);
                head.addView(dot);
                TextView tv = a.text(clean(title), 19, a.col(3), true);
                tv.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                head.addView(tv);
                card.addView(head);
            }
            if (message != null && message.toString().trim().length() > 0) {
                TextView mv = a.text(message.toString(), 15, a.col(3), false);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                mlp.setMargins(0, a.dp(10), 0, 0);
                mv.setLayoutParams(mlp);
                card.addView(mv);
            }

            LinearLayout body = new LinearLayout(a);
            body.setOrientation(LinearLayout.VERTICAL);
            if (view != null) {
                if (view.getParent() instanceof ViewGroup)
                    ((ViewGroup) view.getParent()).removeView(view);
                body.addView(view);
            }
            if (items != null) {
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    Button b = a.button(clean(items[i]), false);
                    b.setGravity(a.ar() ? Gravity.RIGHT | Gravity.CENTER_VERTICAL
                            : Gravity.LEFT | Gravity.CENTER_VERTICAL);
                    b.setOnClickListener(v -> {
                        dlg.dismiss();
                        if (itemsListener != null)
                            itemsListener.onClick(dlg, idx);
                    });
                    body.addView(b);
                }
            }
            if (body.getChildCount() > 0) {
                ScrollView sv = new ScrollView(a);
                sv.setVerticalScrollBarEnabled(false);
                sv.addView(body);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.setMargins(0, a.dp(12), 0, 0);
                sv.setLayoutParams(slp);
                // حد أقصى للارتفاع حتى ما يغطي الحوار الشاشة كلها.
                final int maxH = (int) (a.getResources().getDisplayMetrics()
                        .heightPixels * 0.62f);
                sv.post(() -> {
                    if (sv.getHeight() > maxH) {
                        ViewGroup.LayoutParams lp = sv.getLayoutParams();
                        lp.height = maxH;
                        sv.setLayoutParams(lp);
                    }
                });
                card.addView(sv);
            }

            // الأزرار: أساسي متدرج أولاً، والباقي هادي ومقروء.
            boolean anyBtn = posText != null || negText != null || neuText != null;
            if (anyBtn) {
                LinearLayout btns = new LinearLayout(a);
                btns.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.setMargins(0, a.dp(14), 0, 0);
                btns.setLayoutParams(blp);
                if (posText != null)
                    btns.addView(btn(clean(posText), true,
                            DialogInterface.BUTTON_POSITIVE, posListener, dlg));
                if (neuText != null)
                    btns.addView(btn(clean(neuText), false,
                            DialogInterface.BUTTON_NEUTRAL, neuListener, dlg));
                if (negText != null)
                    btns.addView(btn(clean(negText), false,
                            DialogInterface.BUTTON_NEGATIVE, negListener, dlg));
                card.addView(btns);
            }

            dlg.setContentView(card);
            if (dlg.getWindow() != null) {
                int w = (int) (a.getResources().getDisplayMetrics().widthPixels * 0.92f);
                dlg.getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlg.getWindow().setGravity(Gravity.CENTER);
            }
            // دخول ناعم متل باقي التفاعلات الحية.
            if (a.animations) {
                card.setAlpha(0f);
                card.setScaleX(0.96f);
                card.setScaleY(0.96f);
                card.post(() -> card.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setDuration(180).start());
            }
            return dlg;
        }

        Button btn(String label, boolean primary, final int which,
                   final DialogInterface.OnClickListener l, final KhDialog dlg) {
            Button b = a.button(label, primary);
            b.setOnClickListener(v -> {
                dlg.dismiss();
                if (l != null) l.onClick(dlg, which);
            });
            return b;
        }

        KhDialog show() {
            KhDialog d = create();
            d.show();
            return d;
        }
    }
}
