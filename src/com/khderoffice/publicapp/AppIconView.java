package com.khderoffice.publicapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * Clean, original app-style icons drawn programmatically on a canvas.
 * Brand colours are used so each service is recognisable at a glance, but
 * every glyph here is drawn from simple shapes written for this app —
 * no copied logos or protected assets.
 */
public class AppIconView extends View {
    private final String id;
    // v3.1.0 وضع ناعم متل المعاينة: دائرة باستيل + أيقونة خطية بلون واحد.
    private boolean soft = false;
    private int softColor = 0xFF7A1F2E, softBg = 0;
    public void setSoft(int color, int bg) { soft = true; softColor = color; softBg = bg; invalidate(); }
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);

    public AppIconView(Context ctx, String id) {
        super(ctx);
        this.id = id == null ? "" : id.toLowerCase(java.util.Locale.US);
        setContentDescription(this.id);
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        tp.setTextAlign(Paint.Align.CENTER);
    }

    @Override protected void onMeasure(int wSpec, int hSpec) {
        int s = Math.min(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
        if (s <= 0) s = (int) (52 * getResources().getDisplayMetrics().density);
        setMeasuredDimension(s, s);
    }

    private void tile(Canvas c, float w, int c1, int c2, float radiusFrac) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, w, w,
                0xFF000000 | c1, 0xFF000000 | c2, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(0, 0, w, w), w * radiusFrac, w * radiusFrac, p);
        p.setShader(null);
        // soft top highlight, like a real launcher icon
        p.setColor(Color.argb(46, 255, 255, 255));
        c.drawRoundRect(new RectF(0, 0, w, w * 0.52f), w * radiusFrac, w * radiusFrac, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, w * 0.016f));
        p.setColor(Color.argb(90, 255, 255, 255));
        float in = w * 0.012f;
        c.drawRoundRect(new RectF(in, in, w - in, w - in),
                w * radiusFrac, w * radiusFrac, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void circle(Canvas c, float cx, float cy, float r, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(cx, cy, r, p);
    }

    private void ring(Canvas c, float cx, float cy, float r, float stroke, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setColor(color);
        c.drawCircle(cx, cy, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2,
                      float stroke, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        c.drawLine(x1, y1, x2, y2, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void text(Canvas c, String s, float cx, float cy, float size, int color) {
        tp.setColor(color);
        tp.setTextSize(size);
        Paint.FontMetrics fm = tp.getFontMetrics();
        c.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, tp);
    }

    private void play(Canvas c, float w, int color) {
        Path path = new Path();
        path.moveTo(w * 0.40f, w * 0.32f);
        path.lineTo(w * 0.40f, w * 0.68f);
        path.lineTo(w * 0.70f, w * 0.50f);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(path, p);
    }

    private void sparkle(Canvas c, float cx, float cy, float r, int color) {
        Path path = new Path();
        path.moveTo(cx, cy - r);
        path.quadTo(cx, cy, cx + r, cy);
        path.quadTo(cx, cy, cx, cy + r);
        path.quadTo(cx, cy, cx - r, cy);
        path.quadTo(cx, cy, cx, cy - r);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(path, p);
    }

    private void bubble(Canvas c, float w, int fill) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawCircle(w * 0.50f, w * 0.47f, w * 0.30f, p);
        Path tail = new Path();
        tail.moveTo(w * 0.30f, w * 0.66f);
        tail.lineTo(w * 0.24f, w * 0.84f);
        tail.lineTo(w * 0.46f, w * 0.72f);
        tail.close();
        c.drawPath(tail, p);
    }

    private void phone(Canvas c, float w, int color) {
        // simple handset arc with two earpieces
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * 0.085f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        c.drawArc(new RectF(w * 0.33f, w * 0.30f, w * 0.67f, w * 0.64f),
                115, 140, false, p);
        p.setStyle(Paint.Style.FILL);
        circle(c, w * 0.375f, w * 0.355f, w * 0.055f, color);
        circle(c, w * 0.625f, w * 0.355f, w * 0.055f, color);
    }

    private void softGlyph(Canvas c, float w) {
        int col = softColor;
        float st = w * 0.062f;
        if (softBg != 0) circle(c, w/2f, w/2f, w*0.48f, softBg);
        switch (id) {
            case "home": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(col);
                Path h = new Path();
                h.moveTo(w*0.24f, w*0.52f); h.lineTo(w*0.50f, w*0.28f);
                h.lineTo(w*0.76f, w*0.52f); h.lineTo(w*0.70f, w*0.52f);
                h.lineTo(w*0.70f, w*0.74f); h.lineTo(w*0.30f, w*0.74f);
                h.lineTo(w*0.30f, w*0.52f); h.close();
                c.drawPath(h, p); p.setStyle(Paint.Style.FILL);
                break; }
            case "apps": {
                p.setStyle(Paint.Style.FILL); p.setColor(col);
                for (int i=0;i<4;i++) {
                    float x=w*(i%2==0?0.28f:0.54f), y=w*(i<2?0.28f:0.54f);
                    c.drawRoundRect(new RectF(x,y,x+w*0.18f,y+w*0.18f),w*0.06f,w*0.06f,p);
                } break; }
            case "music": {
                line(c,w*0.44f,w*0.32f,w*0.44f,w*0.66f,st,col);
                line(c,w*0.72f,w*0.27f,w*0.72f,w*0.60f,st,col);
                line(c,w*0.44f,w*0.32f,w*0.72f,w*0.27f,w*0.10f,col);
                circle(c,w*0.37f,w*0.68f,w*0.09f,col);
                circle(c,w*0.65f,w*0.62f,w*0.09f,col);
                break; }
            case "settings": {
                for (int i=0;i<8;i++){ double a=Math.PI*i/4.0;
                    line(c,w*0.5f+(float)Math.cos(a)*w*0.17f,w*0.5f+(float)Math.sin(a)*w*0.17f,
                         w*0.5f+(float)Math.cos(a)*w*0.28f,w*0.5f+(float)Math.sin(a)*w*0.28f,st,col);}
                ring(c,w*0.5f,w*0.5f,w*0.13f,st,col);
                break; }
            case "browser": {
                ring(c,w*0.5f,w*0.5f,w*0.26f,st,col);
                line(c,w*0.24f,w*0.5f,w*0.76f,w*0.5f,w*0.045f,col);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w*0.045f); p.setColor(col);
                c.drawArc(new RectF(w*0.37f,w*0.24f,w*0.63f,w*0.76f),90,180,false,p);
                c.drawArc(new RectF(w*0.37f,w*0.24f,w*0.63f,w*0.76f),270,180,false,p);
                p.setStyle(Paint.Style.FILL);
                break; }
            case "vpn": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
                Path sh=new Path();
                sh.moveTo(w*0.50f,w*0.22f); sh.lineTo(w*0.70f,w*0.30f);
                sh.lineTo(w*0.70f,w*0.50f);
                sh.quadTo(w*0.70f,w*0.68f,w*0.50f,w*0.80f);
                sh.quadTo(w*0.30f,w*0.68f,w*0.30f,w*0.50f);
                sh.lineTo(w*0.30f,w*0.30f); sh.close();
                c.drawPath(sh,p); p.setStyle(Paint.Style.FILL);
                line(c,w*0.41f,w*0.52f,w*0.48f,w*0.60f,st,col);
                line(c,w*0.48f,w*0.60f,w*0.61f,w*0.42f,st,col);
                break; }
            case "qr": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st); p.setColor(col);
                c.drawRoundRect(new RectF(w*0.26f,w*0.26f,w*0.46f,w*0.46f),w*0.05f,w*0.05f,p);
                c.drawRoundRect(new RectF(w*0.54f,w*0.26f,w*0.74f,w*0.46f),w*0.05f,w*0.05f,p);
                c.drawRoundRect(new RectF(w*0.26f,w*0.54f,w*0.46f,w*0.74f),w*0.05f,w*0.05f,p);
                p.setStyle(Paint.Style.FILL);
                circle(c,w*0.36f,w*0.36f,w*0.045f,col);
                circle(c,w*0.64f,w*0.36f,w*0.045f,col);
                circle(c,w*0.36f,w*0.64f,w*0.045f,col);
                c.drawRect(w*0.56f,w*0.56f,w*0.64f,w*0.64f,p);
                c.drawRect(w*0.66f,w*0.66f,w*0.74f,w*0.74f,p);
                break; }
            case "study": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
                Path b=new Path();
                b.moveTo(w*0.50f,w*0.38f);
                b.quadTo(w*0.37f,w*0.29f,w*0.25f,w*0.33f);
                b.lineTo(w*0.25f,w*0.70f);
                b.quadTo(w*0.37f,w*0.66f,w*0.50f,w*0.74f);
                b.quadTo(w*0.63f,w*0.66f,w*0.75f,w*0.70f);
                b.lineTo(w*0.75f,w*0.33f);
                b.quadTo(w*0.63f,w*0.29f,w*0.50f,w*0.38f);
                c.drawPath(b,p);
                line(c,w*0.5f,w*0.38f,w*0.5f,w*0.74f,w*0.045f,col);
                p.setStyle(Paint.Style.FILL);
                break; }
            case "muse":
            case "museclone": {
                sparkle(c,w*0.5f,w*0.5f,w*0.27f,col);
                if ("museclone".equals(id)) {
                    // نسخة تانية صغيرة جنب الكبيرة = مستنسخة
                    sparkle(c,w*0.72f,w*0.72f,w*0.14f,col);
                }
                break; }
                        case "calendar": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(col);
                c.drawRoundRect(new RectF(w*0.24f,w*0.28f,w*0.76f,w*0.76f),w*0.08f,w*0.08f,p);
                line(c,w*0.24f,w*0.44f,w*0.76f,w*0.44f,w*0.045f,col);
                line(c,w*0.38f,w*0.20f,w*0.38f,w*0.34f,st,col);
                line(c,w*0.62f,w*0.20f,w*0.62f,w*0.34f,st,col);
                p.setStyle(Paint.Style.FILL);
                circle(c,w*0.38f,w*0.58f,w*0.045f,col);
                circle(c,w*0.52f,w*0.58f,w*0.045f,col);
                circle(c,w*0.66f,w*0.58f,w*0.045f,0xFFF97316);
                break; }
            case "bell": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeCap(Paint.Cap.ROUND); p.setColor(col);
                Path bell=new Path();
                bell.moveTo(w*0.32f,w*0.68f);
                bell.quadTo(w*0.34f,w*0.44f,w*0.42f,w*0.36f);
                bell.quadTo(w*0.50f,w*0.28f,w*0.58f,w*0.36f);
                bell.quadTo(w*0.66f,w*0.44f,w*0.68f,w*0.68f);
                bell.close(); c.drawPath(bell,p);
                line(c,w*0.28f,w*0.68f,w*0.72f,w*0.68f,st,col);
                p.setStyle(Paint.Style.FILL);
                circle(c,w*0.5f,w*0.76f,w*0.05f,col);
                break; }
            case "palette": {
                ring(c,w*0.5f,w*0.5f,w*0.27f,st,col);
                circle(c,w*0.40f,w*0.40f,w*0.055f,col);
                circle(c,w*0.60f,w*0.38f,w*0.055f,col);
                circle(c,w*0.38f,w*0.60f,w*0.055f,col);
                circle(c,w*0.60f,w*0.62f,w*0.075f,col);
                break; }
            case "mic": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeCap(Paint.Cap.ROUND); p.setColor(col);
                c.drawRoundRect(new RectF(w*0.42f,w*0.22f,w*0.58f,w*0.56f),w*0.08f,w*0.08f,p);
                c.drawArc(new RectF(w*0.32f,w*0.38f,w*0.68f,w*0.70f),0,180,false,p);
                line(c,w*0.5f,w*0.70f,w*0.5f,w*0.80f,st,col);
                p.setStyle(Paint.Style.FILL);
                break; }
            case "files": {
                // مجلد بسحّاب ضغط
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
                Path f=new Path();
                f.moveTo(w*0.22f,w*0.34f); f.lineTo(w*0.44f,w*0.34f);
                f.lineTo(w*0.52f,w*0.42f); f.lineTo(w*0.78f,w*0.42f);
                f.lineTo(w*0.78f,w*0.74f); f.lineTo(w*0.22f,w*0.74f);
                f.close(); c.drawPath(f,p);
                p.setStyle(Paint.Style.FILL);
                for (int i=0;i<3;i++)
                    c.drawRoundRect(new RectF(w*0.465f,w*(0.46f+i*0.09f),
                            w*0.535f,w*(0.515f+i*0.09f)),w*0.02f,w*0.02f,p);
                break; }
            case "play": { play(c,w,col); break; }
            case "pause": {
                p.setStyle(Paint.Style.FILL); p.setColor(col);
                c.drawRoundRect(new RectF(w*0.34f,w*0.30f,w*0.45f,w*0.70f),w*0.04f,w*0.04f,p);
                c.drawRoundRect(new RectF(w*0.55f,w*0.30f,w*0.66f,w*0.70f),w*0.04f,w*0.04f,p);
                break; }
            case "clone": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
                c.drawRoundRect(new RectF(w*0.34f,w*0.22f,w*0.78f,w*0.66f),w*0.08f,w*0.08f,p);
                c.drawRoundRect(new RectF(w*0.22f,w*0.34f,w*0.66f,w*0.78f),w*0.08f,w*0.08f,p);
                p.setStyle(Paint.Style.FILL);
                break; }
            case "mail": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
                c.drawRoundRect(new RectF(w*0.20f,w*0.30f,w*0.80f,w*0.70f),w*0.07f,w*0.07f,p);
                Path flap=new Path();
                flap.moveTo(w*0.22f,w*0.34f); flap.lineTo(w*0.50f,w*0.56f);
                flap.lineTo(w*0.78f,w*0.34f); c.drawPath(flap,p);
                p.setStyle(Paint.Style.FILL);
                break; }
            case "phone": {
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st);
                p.setStrokeJoin(Paint.Join.ROUND); p.setColor(col);
                c.drawRoundRect(new RectF(w*0.34f,w*0.20f,w*0.66f,w*0.80f),w*0.07f,w*0.07f,p);
                line(c,w*0.44f,w*0.70f,w*0.56f,w*0.70f,st,col);
                p.setStyle(Paint.Style.FILL);
                break; }
            case "update": {
                line(c,w*0.50f,w*0.74f,w*0.50f,w*0.34f,st,col);
                line(c,w*0.34f,w*0.48f,w*0.50f,w*0.30f,st,col);
                line(c,w*0.66f,w*0.48f,w*0.50f,w*0.30f,st,col);
                line(c,w*0.28f,w*0.80f,w*0.72f,w*0.80f,st,col);
                break; }
            default: {
                sparkle(c,w*0.5f,w*0.5f,w*0.24f,col);
                break; }
        }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = Math.min(getWidth(), getHeight());
        if (w <= 0) return;
        if (soft) { softGlyph(c, w); return; }
        int white = Color.WHITE;
        switch (id) {
            case "facebook":
                tile(c, w, 0x1877F2, 0x0D4FB8, 0.24f);
                text(c, "f", w * 0.52f, w * 0.60f, w * 0.78f, white);
                break;
            case "instagram":
                tile(c, w, 0xFEDA75, 0xD62976, 0.27f);
                p.setShader(new LinearGradient(0, w, w, 0,
                        new int[]{0xFFFEDA75, 0xFFFA7E1E, 0xFFD62976, 0xFF962FBF, 0xFF4F5BD5},
                        null, Shader.TileMode.CLAMP));
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(0, 0, w, w), w * 0.27f, w * 0.27f, p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.055f);
                p.setColor(white);
                c.drawRoundRect(new RectF(w * 0.24f, w * 0.24f, w * 0.76f, w * 0.76f),
                        w * 0.16f, w * 0.16f, p);
                p.setStyle(Paint.Style.FILL);
                ring(c, w * 0.5f, w * 0.5f, w * 0.135f, w * 0.05f, white);
                circle(c, w * 0.675f, w * 0.325f, w * 0.04f, white);
                break;
            case "tiktok":
                tile(c, w, 0x111116, 0x000000, 0.24f);
                text(c, "♪", w * 0.465f, w * 0.52f, w * 0.72f, 0xFF25F4EE);
                text(c, "♪", w * 0.535f, w * 0.52f, w * 0.72f, 0xFFFE2C55);
                text(c, "♪", w * 0.50f, w * 0.52f, w * 0.72f, white);
                break;
            case "youtube":
                tile(c, w, 0x2B2B30, 0x111114, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFF0033);
                c.drawRoundRect(new RectF(w * 0.14f, w * 0.26f, w * 0.86f, w * 0.74f),
                        w * 0.16f, w * 0.16f, p);
                play(c, w, white);
                break;
            case "whatsapp":
                tile(c, w, 0x25D366, 0x128C7E, 0.5f);
                bubble(c, w, white);
                // green handset inside the white bubble
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.07f);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(0xFF128C7E);
                c.drawArc(new RectF(w * 0.36f, w * 0.32f, w * 0.64f, w * 0.60f),
                        115, 140, false, p);
                p.setStyle(Paint.Style.FILL);
                circle(c, w * 0.405f, w * 0.37f, w * 0.045f, 0xFF128C7E);
                circle(c, w * 0.595f, w * 0.37f, w * 0.045f, 0xFF128C7E);
                break;
            case "telegram": {
                tile(c, w, 0x37AEE2, 0x1E96C8, 0.5f);
                Path plane = new Path();
                plane.moveTo(w * 0.76f, w * 0.28f);
                plane.lineTo(w * 0.26f, w * 0.48f);
                plane.lineTo(w * 0.44f, w * 0.56f);
                plane.lineTo(w * 0.50f, w * 0.76f);
                plane.lineTo(w * 0.60f, w * 0.60f);
                plane.lineTo(w * 0.70f, w * 0.68f);
                plane.close();
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                c.drawPath(plane, p);
                break;
            }
            case "gmail": {
                // original envelope glyph in mail colours
                tile(c, w, 0xFFFFFF, 0xE8EAED, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFEA4335);
                Path flap = new Path();
                flap.moveTo(w * 0.18f, w * 0.30f);
                flap.lineTo(w * 0.50f, w * 0.56f);
                flap.lineTo(w * 0.82f, w * 0.30f);
                flap.lineTo(w * 0.82f, w * 0.42f);
                flap.lineTo(w * 0.50f, w * 0.66f);
                flap.lineTo(w * 0.18f, w * 0.42f);
                flap.close();
                c.drawPath(flap, p);
                p.setColor(0xFF4285F4);
                c.drawRect(w * 0.18f, w * 0.30f, w * 0.30f, w * 0.74f, p);
                p.setColor(0xFF34A853);
                c.drawRect(w * 0.70f, w * 0.30f, w * 0.82f, w * 0.74f, p);
                p.setColor(0xFFFBBC04);
                c.drawRect(w * 0.30f, w * 0.66f, w * 0.70f, w * 0.74f, p);
                break;
            }
            case "proton mail":
            case "proton": {
                tile(c, w, 0x6D4AFF, 0x3B1E9E, 0.24f);
                // shield + envelope, drawn from simple shapes
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.055f);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(white);
                Path shield = new Path();
                shield.moveTo(w * 0.50f, w * 0.18f);
                shield.lineTo(w * 0.76f, w * 0.28f);
                shield.lineTo(w * 0.76f, w * 0.52f);
                shield.quadTo(w * 0.76f, w * 0.74f, w * 0.50f, w * 0.84f);
                shield.quadTo(w * 0.24f, w * 0.74f, w * 0.24f, w * 0.52f);
                shield.lineTo(w * 0.24f, w * 0.28f);
                shield.close();
                c.drawPath(shield, p);
                p.setStyle(Paint.Style.FILL);
                text(c, "P", w * 0.50f, w * 0.52f, w * 0.42f, white);
                break;
            }
            case "deepseek":
                tile(c, w, 0x4D6BFE, 0x2B3FE0, 0.24f);
                // friendly whale silhouette from simple shapes
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                c.drawOval(new RectF(w * 0.20f, w * 0.38f, w * 0.72f, w * 0.66f), p);
                Path tail = new Path();
                tail.moveTo(w * 0.68f, w * 0.46f);
                tail.lineTo(w * 0.86f, w * 0.30f);
                tail.lineTo(w * 0.84f, w * 0.52f);
                tail.lineTo(w * 0.86f, w * 0.66f);
                tail.close();
                c.drawPath(tail, p);
                circle(c, w * 0.34f, w * 0.50f, w * 0.035f, 0xFF2B3FE0);
                line(c, w * 0.30f, w * 0.74f, w * 0.62f, w * 0.74f, w * 0.045f,
                        Color.argb(200, 255, 255, 255));
                break;
            case "chatgpt":
                tile(c, w, 0x10A37F, 0x0B7A63, 0.24f);
                // interlocking knot of three rounded bars
                for (int i = 0; i < 3; i++) {
                    c.save();
                    c.rotate(i * 60f, w / 2f, w / 2f);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(w * 0.075f);
                    p.setColor(white);
                    c.drawRoundRect(new RectF(w * 0.30f, w * 0.24f, w * 0.70f, w * 0.76f),
                            w * 0.18f, w * 0.18f, p);
                    c.restore();
                }
                p.setStyle(Paint.Style.FILL);
                break;
            case "gemini":
                tile(c, w, 0x1B1F3B, 0x0E1230, 0.24f);
                p.setShader(new LinearGradient(0, 0, w, w,
                        new int[]{0xFF4796E3, 0xFF9177C7, 0xFFD96570},
                        null, Shader.TileMode.CLAMP));
                sparkle(c, w * 0.5f, w * 0.5f, w * 0.32f, white);
                p.setShader(null);
                break;
            case "grok":
                tile(c, w, 0x1A1A1E, 0x000000, 0.24f);
                line(c, w * 0.30f, w * 0.28f, w * 0.70f, w * 0.72f, w * 0.11f, white);
                line(c, w * 0.70f, w * 0.28f, w * 0.30f, w * 0.72f, w * 0.11f, white);
                break;
            case "claude":
                tile(c, w, 0xF5EFE6, 0xEADBC8, 0.24f);
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI * i / 3.0;
                    line(c, w * 0.5f, w * 0.5f,
                            w * 0.5f + (float) Math.cos(a) * w * 0.27f,
                            w * 0.5f + (float) Math.sin(a) * w * 0.27f,
                            w * 0.085f, 0xFFD97757);
                }
                circle(c, w * 0.5f, w * 0.5f, w * 0.055f, 0xFFD97757);
                break;
            case "copilot":
                tile(c, w, 0x14213D, 0x0B1226, 0.24f);
                ring(c, w * 0.5f, w * 0.5f, w * 0.26f, w * 0.11f, 0xFF38BDF8);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.11f);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(0xFFF472B6);
                c.drawArc(new RectF(w * 0.24f, w * 0.24f, w * 0.76f, w * 0.76f),
                        -40, 130, false, p);
                p.setColor(0xFFFBBF24);
                c.drawArc(new RectF(w * 0.24f, w * 0.24f, w * 0.76f, w * 0.76f),
                        150, 90, false, p);
                p.setStyle(Paint.Style.FILL);
                break;
            case "commands":
                tile(c, w, 0x25D366, 0x0E7A5F, 0.26f);
                bubble(c, w, white);
                text(c, ">_", w * 0.5f, w * 0.475f, w * 0.30f, 0xFF0E7A5F);
                break;
            case "twonr":
                tile(c, w, 0xFFFFFF, 0xF1F1F4, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFDC143C);
                c.drawRect(new RectF(0, w * 0.52f, w, w), p);
                // re-clip bottom corners
                p.setColor(0xFFDC143C);
                c.drawRoundRect(new RectF(0, w * 0.52f, w, w), w * 0.24f, w * 0.24f, p);
                c.drawRect(new RectF(0, w * 0.52f, w, w * 0.80f), p);
                phone(c, w, 0xFF1F2937);
                text(c, "+48", w * 0.5f, w * 0.78f, w * 0.26f, white);
                break;
            case "notes":
                tile(c, w, 0xFDE68A, 0xF59E0B, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                c.drawRoundRect(new RectF(w * 0.26f, w * 0.20f, w * 0.74f, w * 0.82f),
                        w * 0.06f, w * 0.06f, p);
                line(c, w * 0.36f, w * 0.38f, w * 0.64f, w * 0.38f, w * 0.045f, 0xFFD97706);
                line(c, w * 0.36f, w * 0.52f, w * 0.64f, w * 0.52f, w * 0.045f, 0xFFD97706);
                line(c, w * 0.36f, w * 0.66f, w * 0.54f, w * 0.66f, w * 0.045f, 0xFFD97706);
                break;
            case "tasks":
                tile(c, w, 0x34D399, 0x059669, 0.24f);
                circle(c, w * 0.5f, w * 0.5f, w * 0.30f, white);
                line(c, w * 0.37f, w * 0.52f, w * 0.47f, w * 0.62f, w * 0.075f, 0xFF059669);
                line(c, w * 0.47f, w * 0.62f, w * 0.65f, w * 0.39f, w * 0.075f, 0xFF059669);
                break;
            case "calc":
                tile(c, w, 0x2B2B30, 0x111114, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFF9F0A);
                c.drawRoundRect(new RectF(w * 0.22f, w * 0.18f, w * 0.78f, w * 0.36f),
                        w * 0.05f, w * 0.05f, p);
                for (int r = 0; r < 3; r++)
                    for (int colI = 0; colI < 3; colI++)
                        circle(c, w * (0.32f + colI * 0.18f), w * (0.52f + r * 0.16f),
                                w * 0.045f, r == 2 && colI == 2 ? 0xFFFF9F0A : white);
                break;
            case "timer":
                tile(c, w, 0x8B5CF6, 0x6D28D9, 0.5f);
                circle(c, w * 0.5f, w * 0.54f, w * 0.30f, white);
                line(c, w * 0.5f, w * 0.54f, w * 0.5f, w * 0.38f, w * 0.055f, 0xFF6D28D9);
                line(c, w * 0.5f, w * 0.54f, w * 0.63f, w * 0.60f, w * 0.055f, 0xFF6D28D9);
                line(c, w * 0.40f, w * 0.16f, w * 0.60f, w * 0.16f, w * 0.07f, white);
                break;
            case "clock":
                tile(c, w, 0x38BDF8, 0x2563EB, 0.5f);
                ring(c, w * 0.5f, w * 0.5f, w * 0.30f, w * 0.05f, white);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.04f);
                p.setColor(Color.argb(190, 255, 255, 255));
                c.drawOval(new RectF(w * 0.36f, w * 0.20f, w * 0.64f, w * 0.80f), p);
                line(c, w * 0.21f, w * 0.5f, w * 0.79f, w * 0.5f, w * 0.04f,
                        Color.argb(190, 255, 255, 255));
                p.setStyle(Paint.Style.FILL);
                break;
            case "password":
                tile(c, w, 0xFBBF24, 0xD97706, 0.24f);
                ring(c, w * 0.40f, w * 0.42f, w * 0.16f, w * 0.085f, white);
                line(c, w * 0.51f, w * 0.53f, w * 0.74f, w * 0.76f, w * 0.085f, white);
                line(c, w * 0.64f, w * 0.66f, w * 0.74f, w * 0.58f, w * 0.07f, white);
                line(c, w * 0.72f, w * 0.74f, w * 0.80f, w * 0.66f, w * 0.07f, white);
                break;
            case "qr":
                tile(c, w, 0xFFFFFF, 0xE5E7EB, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF111827);
                float[][] squares = {{0.20f, 0.20f}, {0.58f, 0.20f}, {0.20f, 0.58f}};
                for (float[] s : squares) {
                    c.drawRoundRect(new RectF(w * s[0], w * s[1], w * (s[0] + 0.22f),
                            w * (s[1] + 0.22f)), w * 0.04f, w * 0.04f, p);
                    p.setColor(white);
                    c.drawRoundRect(new RectF(w * (s[0] + 0.055f), w * (s[1] + 0.055f),
                            w * (s[0] + 0.165f), w * (s[1] + 0.165f)), w * 0.03f, w * 0.03f, p);
                    p.setColor(0xFF111827);
                    c.drawRect(new RectF(w * (s[0] + 0.085f), w * (s[1] + 0.085f),
                            w * (s[0] + 0.135f), w * (s[1] + 0.135f)), p);
                }
                c.drawRect(new RectF(w * 0.58f, w * 0.58f, w * 0.68f, w * 0.68f), p);
                c.drawRect(new RectF(w * 0.72f, w * 0.72f, w * 0.82f, w * 0.82f), p);
                c.drawRect(new RectF(w * 0.72f, w * 0.58f, w * 0.82f, w * 0.64f), p);
                break;
            case "convert":
                tile(c, w, 0x2DD4BF, 0x0D9488, 0.24f);
                line(c, w * 0.28f, w * 0.38f, w * 0.66f, w * 0.38f, w * 0.08f, white);
                line(c, w * 0.58f, w * 0.29f, w * 0.70f, w * 0.38f, w * 0.08f, white);
                line(c, w * 0.58f, w * 0.47f, w * 0.70f, w * 0.38f, w * 0.08f, white);
                line(c, w * 0.72f, w * 0.64f, w * 0.34f, w * 0.64f, w * 0.08f, white);
                line(c, w * 0.42f, w * 0.55f, w * 0.30f, w * 0.64f, w * 0.08f, white);
                line(c, w * 0.42f, w * 0.73f, w * 0.30f, w * 0.64f, w * 0.08f, white);
                break;
            case "dhikr":
                tile(c, w, 0x065F46, 0x047857, 0.24f);
                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * 2 * i / 12.0 - Math.PI / 2;
                    circle(c, w * 0.5f + (float) Math.cos(a) * w * 0.27f,
                            w * 0.5f + (float) Math.sin(a) * w * 0.27f,
                            w * 0.052f, i == 0 ? 0xFFFBBF24 : white);
                }
                circle(c, w * 0.5f, w * 0.5f, w * 0.07f, 0xFFFBBF24);
                break;
            case "dns":
                tile(c, w, 0x6366F1, 0x4338CA, 0.24f);
                ring(c, w * 0.5f, w * 0.5f, w * 0.28f, w * 0.05f, white);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.04f);
                p.setColor(Color.argb(200, 255, 255, 255));
                c.drawOval(new RectF(w * 0.37f, w * 0.22f, w * 0.63f, w * 0.78f), p);
                line(c, w * 0.23f, w * 0.38f, w * 0.77f, w * 0.38f, w * 0.04f,
                        Color.argb(200, 255, 255, 255));
                line(c, w * 0.23f, w * 0.62f, w * 0.77f, w * 0.62f, w * 0.04f,
                        Color.argb(200, 255, 255, 255));
                p.setStyle(Paint.Style.FILL);
                circle(c, w * 0.5f, w * 0.5f, w * 0.045f, 0xFF67E8F9);
                break;
            case "device":
                tile(c, w, 0x475569, 0x1E293B, 0.24f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.055f);
                p.setColor(white);
                c.drawRoundRect(new RectF(w * 0.32f, w * 0.16f, w * 0.68f, w * 0.84f),
                        w * 0.08f, w * 0.08f, p);
                p.setStyle(Paint.Style.FILL);
                line(c, w * 0.44f, w * 0.75f, w * 0.56f, w * 0.75f, w * 0.045f, white);
                circle(c, w * 0.5f, w * 0.44f, w * 0.09f, 0xFF38BDF8);
                break;
            case "links":
                tile(c, w, 0xA855F7, 0x7C3AED, 0.24f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.085f);
                p.setColor(white);
                c.save();
                c.rotate(-45, w / 2f, w / 2f);
                c.drawRoundRect(new RectF(w * 0.18f, w * 0.38f, w * 0.56f, w * 0.62f),
                        w * 0.12f, w * 0.12f, p);
                c.drawRoundRect(new RectF(w * 0.44f, w * 0.38f, w * 0.82f, w * 0.62f),
                        w * 0.12f, w * 0.12f, p);
                c.restore();
                p.setStyle(Paint.Style.FILL);
                break;
            case "muse":
                // v2.5.3: أيقونة Muse نظامية الشكل بطلب خضر — بلاطة
                // متدرجة فيروزي/أزرق، M بيضاء عريضة مرسومة بمسار،
                // ونجمة صفراء. رسم أصلي بالكود، بدون أصول منسوخة.
                tile(c, w, 0x2DD4BF, 0x1D6FF2, 0.28f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.115f);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(Color.argb(70, 0, 60, 90));
                Path shadow = new Path();
                shadow.moveTo(w * 0.27f, w * 0.74f);
                shadow.lineTo(w * 0.27f, w * 0.32f);
                shadow.lineTo(w * 0.50f, w * 0.58f);
                shadow.lineTo(w * 0.73f, w * 0.32f);
                shadow.lineTo(w * 0.73f, w * 0.74f);
                c.save(); c.translate(0, w * 0.022f); c.drawPath(shadow, p); c.restore();
                p.setColor(white);
                c.drawPath(shadow, p);
                p.setStyle(Paint.Style.FILL);
                sparkle(c, w * 0.78f, w * 0.22f, w * 0.13f, 0xFFFBBF24);
                sparkle(c, w * 0.78f, w * 0.22f, w * 0.055f, 0xFFFFF3C4);
                break;
            case "shakla":
                tile(c, w, 0x7C3AED, 0x0EA5E9, 0.28f);
                text(c, "\u0634", w * 0.5f, w * 0.56f, w * 0.56f, white);
                sparkle(c, w * 0.76f, w * 0.24f, w * 0.11f, 0xFFFBBF24);
                break;
            case "office":
                tile(c, w, 0x1E3A5F, 0x0F2440, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF2DD4BF);
                Path roof = new Path();
                roof.moveTo(w * 0.20f, w * 0.46f);
                roof.lineTo(w * 0.50f, w * 0.24f);
                roof.lineTo(w * 0.80f, w * 0.46f);
                roof.lineTo(w * 0.72f, w * 0.46f);
                roof.lineTo(w * 0.72f, w * 0.78f);
                roof.lineTo(w * 0.58f, w * 0.78f);
                roof.lineTo(w * 0.58f, w * 0.58f);
                roof.lineTo(w * 0.42f, w * 0.58f);
                roof.lineTo(w * 0.42f, w * 0.78f);
                roof.lineTo(w * 0.28f, w * 0.78f);
                roof.lineTo(w * 0.28f, w * 0.46f);
                roof.close();
                c.drawPath(roof, p);
                circle(c, w * 0.5f, w * 0.44f, w * 0.045f, 0xFFFBBF24);
                break;
            case "music":
                tile(c, w, 0x7C3AED, 0xEC4899, 0.28f);
                // Eighth notes: two stems, a beam, two note heads.
                line(c, w * 0.42f, w * 0.30f, w * 0.42f, w * 0.68f, w * 0.07f, white);
                line(c, w * 0.74f, w * 0.24f, w * 0.74f, w * 0.62f, w * 0.07f, white);
                line(c, w * 0.42f, w * 0.30f, w * 0.74f, w * 0.24f, w * 0.11f, white);
                circle(c, w * 0.34f, w * 0.70f, w * 0.11f, white);
                circle(c, w * 0.66f, w * 0.64f, w * 0.11f, white);
                break;
            case "monitor":
                tile(c, w, 0x0EA5E9, 0x0369A1, 0.24f);
                float[] bars = {0.34f, 0.52f, 0.42f, 0.66f};
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                for (int i = 0; i < bars.length; i++) {
                    float x = w * (0.24f + i * 0.15f);
                    c.drawRoundRect(new RectF(x, w * (0.78f - bars[i]), x + w * 0.09f, w * 0.78f),
                            w * 0.03f, w * 0.03f, p);
                }
                break;
            case "sessions":
                tile(c, w, 0xF472B6, 0xDB2777, 0.24f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb(150, 255, 255, 255));
                c.drawRoundRect(new RectF(w * 0.30f, w * 0.20f, w * 0.80f, w * 0.62f),
                        w * 0.08f, w * 0.08f, p);
                p.setColor(white);
                c.drawRoundRect(new RectF(w * 0.20f, w * 0.36f, w * 0.70f, w * 0.80f),
                        w * 0.08f, w * 0.08f, p);
                circle(c, w * 0.34f, w * 0.50f, w * 0.045f, 0xFFDB2777);
                line(c, w * 0.30f, w * 0.66f, w * 0.60f, w * 0.66f, w * 0.05f, 0xFFDB2777);
                break;
            case "apps":
                tile(c, w, 0x334155, 0x0F172A, 0.24f);
                int[] cols = {0xFF2DD4BF, 0xFF38BDF8, 0xFFF472B6, 0xFFFBBF24};
                for (int i = 0; i < 4; i++) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(cols[i]);
                    float x = w * (i % 2 == 0 ? 0.24f : 0.54f);
                    float y = w * (i < 2 ? 0.24f : 0.54f);
                    c.drawRoundRect(new RectF(x, y, x + w * 0.22f, y + w * 0.22f),
                            w * 0.07f, w * 0.07f, p);
                }
                break;
            case "settings":
                tile(c, w, 0x64748B, 0x334155, 0.5f);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4.0;
                    line(c, w * 0.5f + (float) Math.cos(a) * w * 0.20f,
                            w * 0.5f + (float) Math.sin(a) * w * 0.20f,
                            w * 0.5f + (float) Math.cos(a) * w * 0.32f,
                            w * 0.5f + (float) Math.sin(a) * w * 0.32f,
                            w * 0.09f, white);
                }
                circle(c, w * 0.5f, w * 0.5f, w * 0.21f, white);
                circle(c, w * 0.5f, w * 0.5f, w * 0.10f, 0xFF475569);
                break;
            case "pwcheck":
                tile(c, w, 0x0F766E, 0x134E4A, 0.26f);
                text(c, "\u2713", w * 0.5f, w * 0.56f, w * 0.58f, white);
                break;
            case "crypt":
                tile(c, w, 0x7C3AED, 0x4C1D95, 0.26f);
                ring(c, w * 0.5f, w * 0.40f, w * 0.13f, w * 0.055f, white);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(w * 0.30f, w * 0.48f, w * 0.70f, w * 0.78f),
                        w * 0.08f, w * 0.08f, p);
                circle(c, w * 0.5f, w * 0.63f, w * 0.05f, 0xFF4C1D95);
                break;
            case "hash":
                tile(c, w, 0x334155, 0x0F172A, 0.26f);
                text(c, "#", w * 0.5f, w * 0.58f, w * 0.62f, 0xFF5EEAD4);
                break;
            case "percent":
                tile(c, w, 0xDB2777, 0x831843, 0.26f);
                text(c, "%", w * 0.5f, w * 0.58f, w * 0.58f, white);
                break;
            case "uuid":
                tile(c, w, 0x0E7490, 0x164E63, 0.26f);
                text(c, "◇", w * 0.5f, w * 0.58f, w * 0.62f, white);
                break;
            case "netcheck":
                tile(c, w, 0x0369A1, 0x0C4A6E, 0.26f);
                ring(c, w * 0.5f, w * 0.5f, w * 0.24f, w * 0.06f, white);
                circle(c, w * 0.5f, w * 0.5f, w * 0.07f, white);
                break;
            case "events":
                tile(c, w, 0xB45309, 0x78350F, 0.26f);
                text(c, "⏳", w * 0.5f, w * 0.58f, w * 0.52f, white);
                break;
            case "currency":
                tile(c, w, 0x15803D, 0x14532D, 0.26f);
                text(c, "⇄", w * 0.5f, w * 0.58f, w * 0.58f, white);
                break;
            case "money":
                tile(c, w, 0xBE185D, 0x831843, 0.26f);
                text(c, "🧺", w * 0.5f, w * 0.58f, w * 0.5f, white);
                break;
            case "activity":
                tile(c, w, 0x475569, 0x1E293B, 0.26f);
                text(c, "☰", w * 0.5f, w * 0.58f, w * 0.58f, white);
                break;
            case "home":
                // v2.9.2 بيت أزرق بسيط متل شريط المعاينة السفلي.
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF2563EB);
                Path house = new Path();
                house.moveTo(w * 0.50f, w * 0.16f);
                house.lineTo(w * 0.86f, w * 0.48f);
                house.lineTo(w * 0.76f, w * 0.48f);
                house.lineTo(w * 0.76f, w * 0.84f);
                house.lineTo(w * 0.58f, w * 0.84f);
                house.lineTo(w * 0.58f, w * 0.62f);
                house.lineTo(w * 0.42f, w * 0.62f);
                house.lineTo(w * 0.42f, w * 0.84f);
                house.lineTo(w * 0.24f, w * 0.84f);
                house.lineTo(w * 0.24f, w * 0.48f);
                house.lineTo(w * 0.14f, w * 0.48f);
                house.close();
                c.drawPath(house, p);
                break;
            case "browser":
                tile(c, w, 0x38BDF8, 0x2563EB, 0.28f);
                ring(c, w * 0.5f, w * 0.5f, w * 0.27f, w * 0.055f, white);
                line(c, w * 0.23f, w * 0.5f, w * 0.77f, w * 0.5f, w * 0.045f, white);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.045f);
                c.drawArc(new RectF(w * 0.36f, w * 0.23f, w * 0.64f, w * 0.77f), 90, 180, false, p);
                c.drawArc(new RectF(w * 0.36f, w * 0.23f, w * 0.64f, w * 0.77f), 270, 180, false, p);
                p.setStyle(Paint.Style.FILL);
                break;
            case "vpn":
                tile(c, w, 0x2563EB, 0x7C3AED, 0.5f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                Path shieldPath = new Path();
                shieldPath.moveTo(w * 0.50f, w * 0.20f);
                shieldPath.lineTo(w * 0.72f, w * 0.29f);
                shieldPath.lineTo(w * 0.72f, w * 0.50f);
                shieldPath.quadTo(w * 0.72f, w * 0.70f, w * 0.50f, w * 0.82f);
                shieldPath.quadTo(w * 0.28f, w * 0.70f, w * 0.28f, w * 0.50f);
                shieldPath.lineTo(w * 0.28f, w * 0.29f);
                shieldPath.close();
                c.drawPath(shieldPath, p);
                line(c, w * 0.40f, w * 0.52f, w * 0.48f, w * 0.61f, w * 0.065f, 0xFF2563EB);
                line(c, w * 0.48f, w * 0.61f, w * 0.63f, w * 0.40f, w * 0.065f, 0xFF2563EB);
                break;
            case "study":
                tile(c, w, 0xF59E0B, 0xF97316, 0.28f);
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                Path book = new Path();
                book.moveTo(w * 0.50f, w * 0.38f);
                book.quadTo(w * 0.36f, w * 0.28f, w * 0.22f, w * 0.32f);
                book.lineTo(w * 0.22f, w * 0.72f);
                book.quadTo(w * 0.36f, w * 0.68f, w * 0.50f, w * 0.76f);
                book.quadTo(w * 0.64f, w * 0.68f, w * 0.78f, w * 0.72f);
                book.lineTo(w * 0.78f, w * 0.32f);
                book.quadTo(w * 0.64f, w * 0.28f, w * 0.50f, w * 0.38f);
                book.close();
                c.drawPath(book, p);
                line(c, w * 0.5f, w * 0.38f, w * 0.5f, w * 0.76f, w * 0.035f, 0xFFF59E0B);
                // قبعة تخرج صغيرة فوق الكتاب
                p.setColor(white);
                Path cap = new Path();
                cap.moveTo(w * 0.50f, w * 0.14f);
                cap.lineTo(w * 0.78f, w * 0.26f);
                cap.lineTo(w * 0.50f, w * 0.38f);
                cap.lineTo(w * 0.22f, w * 0.26f);
                cap.close();
                c.drawPath(cap, p);
                break;
            case "files":
                tile(c, w, 0xF9A8D4, 0x0F5132, 0.28f);
                p.setStyle(Paint.Style.FILL); p.setColor(white);
                c.drawRoundRect(new RectF(w*0.24f,w*0.38f,w*0.76f,w*0.74f),w*0.06f,w*0.06f,p);
                c.drawRoundRect(new RectF(w*0.24f,w*0.30f,w*0.48f,w*0.42f),w*0.05f,w*0.05f,p);
                p.setColor(0xFF0F5132);
                for (int i=0;i<3;i++)
                    c.drawRoundRect(new RectF(w*0.47f,w*(0.46f+i*0.09f),
                            w*0.53f,w*(0.515f+i*0.09f)),w*0.02f,w*0.02f,p);
                break;
            default:
                tile(c, w, 0x2DD4BF, 0x2563EB, 0.26f);
                text(c, id.isEmpty() ? "?" : id.substring(0, 1).toUpperCase(java.util.Locale.US),
                        w * 0.5f, w * 0.54f, w * 0.5f, white);
                break;
        }
    }
}
