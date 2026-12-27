package com.easyvictory.mods;

import android.animation.ValueAnimator;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Shared palette, PNG icon loader (from assets/ev_icons/), and authentic widget styling
 * matching the Easy Victory Carrom overlay across both Menu and CrmExternalMenu.
 */
final class EvIcons {

    static final int BG_DARK = 0xFF0B0302;
    static final int BG_DARK_2 = 0xFF2E0A05;
    static final int SURFACE = 0xFF2C0E08;
    static final int GOLD = 0xFFFF4D1F;
    static final int GOLD_BRIGHT = 0xFFFFB300;
    static final int BORDER_GOLD = 0xFFD8321A;
    static final int TEXT_WHITE = 0xFFFFFFFF;
    static final int TEXT_MUTED = 0xFFD2BFBB;
    static final int TEXT_SUBTLE = 0xFFD2BFBB;
    static final int TEXT_ON_GOLD = 0xFFFFFFFF;
    static final int SWITCH_OFF_THUMB = 0xFF5A2E26;
    static final int ERROR_RED = 0xFFFF5252;

    private EvIcons() {
    }

    static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }

    static float dpF(Context context, float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }

    static GradientDrawable cardBackground(Context context, int fillColor, int strokeColor) {
        return cardBackground(context, fillColor, strokeColor, 5f, 1);
    }

    static GradientDrawable cardBackground(
            Context context, int fillColor, int strokeColor, float radiusDp, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(context, Math.round(radiusDp)));
        if (strokeDp > 0) {
            d.setStroke(dp(context, strokeDp), strokeColor);
        }
        return d;
    }

    static GradientDrawable createMenuPanelBackground(Context ctx) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG_DARK, BG_DARK_2});
        drawable.setCornerRadius(dp(ctx, 16));
        drawable.setStroke(dp(ctx, 2), BORDER_GOLD);
        return drawable;
    }

    /** Icons are drawn in code (no res/ or assets/ lookup), so they work when injected into another APK. */
    static Drawable evIconRaw(Context ctx, String name) {
        if (ctx == null || name == null || name.isEmpty()) return null;
        return new CodeIcon(ctx, name);
    }

    static final class CodeIcon extends Drawable {
        private final String name;
        private final int size;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        private final android.graphics.RectF r = new android.graphics.RectF();

        CodeIcon(Context ctx, String name) {
            this.name = name;
            float d = ctx.getResources().getDisplayMetrics().density;
            this.size = Math.round((name.equals("ev_icon_ev") ? 64f : 24f) * d);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }

        private void stroke() {
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }

        private void fill() { p.setStyle(android.graphics.Paint.Style.FILL); }

        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            c.save();
            c.translate(b.left, b.top);
            c.scale(b.width() / 24f, b.height() / 24f);
            p.setColor(0xFFFFFFFF);
            switch (name) {
                case "ev_icon_telegram":
                    fill();
                    path.reset();
                    path.moveTo(21.8f, 3.2f); path.lineTo(2.6f, 10.6f); path.lineTo(8.9f, 13.1f);
                    path.lineTo(10.9f, 20.4f); path.lineTo(14.0f, 16.1f); path.lineTo(18.9f, 19.8f);
                    path.close();
                    c.drawPath(path, p);
                    break;
                case "ev_icon_layers":
                    stroke();
                    path.reset();
                    path.moveTo(12, 3); path.lineTo(21, 8); path.lineTo(12, 13); path.lineTo(3, 8); path.close();
                    path.moveTo(3, 12); path.lineTo(12, 17); path.lineTo(21, 12);
                    path.moveTo(3, 16); path.lineTo(12, 21); path.lineTo(21, 16);
                    c.drawPath(path, p);
                    break;
                case "ev_icon_palette":
                    stroke(); c.drawCircle(12, 12, 9, p);
                    fill();
                    c.drawCircle(8, 10, 1.6f, p); c.drawCircle(12, 7.5f, 1.6f, p); c.drawCircle(16, 10, 1.6f, p);
                    break;
                case "ev_icon_crosshair":
                    stroke(); c.drawCircle(12, 12, 6.5f, p);
                    c.drawLine(12, 2, 12, 7, p); c.drawLine(12, 17, 12, 22, p);
                    c.drawLine(2, 12, 7, 12, p); c.drawLine(17, 12, 22, 12, p);
                    break;
                case "ev_icon_play":
                    stroke();
                    path.reset(); path.moveTo(8, 5); path.lineTo(19, 12); path.lineTo(8, 19); path.close();
                    c.drawPath(path, p);
                    break;
                case "ev_icon_coins":
                case "ev_icon_queue":
                    stroke();
                    r.set(5, 3, 19, 9); c.drawOval(r, p);
                    c.drawLine(5, 6, 5, 18, p); c.drawLine(19, 6, 19, 18, p);
                    r.set(5, 6.5f, 19, 12.5f); c.drawArc(r, 0, 180, false, p);
                    r.set(5, 12, 19, 18); c.drawArc(r, 0, 180, false, p);
                    r.set(5, 15, 19, 21); c.drawArc(r, 0, 180, false, p);
                    break;
                case "ev_icon_search":
                    stroke(); c.drawCircle(10, 10, 6.5f, p); c.drawLine(15, 15, 21, 21, p);
                    break;
                case "ev_icon_bolt":
                    fill();
                    path.reset();
                    path.moveTo(13, 2); path.lineTo(5, 13); path.lineTo(11, 13); path.lineTo(10, 22);
                    path.lineTo(19, 10); path.lineTo(13, 10); path.close();
                    c.drawPath(path, p);
                    break;
                case "ev_icon_dots": {
                    fill();
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        c.drawCircle(12 + (float) Math.cos(a) * 8.5f, 12 + (float) Math.sin(a) * 8.5f, 1.5f, p);
                    }
                    break;
                }
                case "ev_icon_target":
                    stroke(); c.drawCircle(12, 12, 9, p);
                    fill(); c.drawCircle(12, 12, 4, p);
                    break;
                case "ev_icon_percent":
                    stroke(); c.drawLine(19, 5, 5, 19, p);
                    c.drawCircle(7, 7, 2.6f, p); c.drawCircle(17, 17, 2.6f, p);
                    break;
                case "ev_icon_gamepad":
                    stroke();
                    r.set(2, 7, 22, 18); c.drawRoundRect(r, 5, 5, p);
                    c.drawLine(7, 10, 7, 15, p); c.drawLine(4.5f, 12.5f, 9.5f, 12.5f, p);
                    fill(); c.drawCircle(16, 11, 1.2f, p); c.drawCircle(18.5f, 13.5f, 1.2f, p);
                    break;
                case "ev_icon_eye":
                    stroke();
                    path.reset(); path.moveTo(2, 12); path.quadTo(12, 3, 22, 12); path.quadTo(12, 21, 2, 12); path.close();
                    c.drawPath(path, p);
                    fill(); c.drawCircle(12, 12, 3, p);
                    break;
                case "ev_icon_grid":
                    fill();
                    r.set(3, 3, 11, 11); c.drawRoundRect(r, 1.5f, 1.5f, p);
                    r.set(13, 3, 21, 11); c.drawRoundRect(r, 1.5f, 1.5f, p);
                    r.set(3, 13, 11, 21); c.drawRoundRect(r, 1.5f, 1.5f, p);
                    r.set(13, 13, 21, 21); c.drawRoundRect(r, 1.5f, 1.5f, p);
                    break;
                case "ev_icon_minus":
                    p.setColor(GOLD);
                    stroke();
                    r.set(2, 2, 22, 22); c.drawRoundRect(r, 5, 5, p);
                    c.drawLine(8, 12, 16, 12, p);
                    break;
                case "ev_icon_ev": {
                    p.setShader(new android.graphics.RadialGradient(12, 12, 11,
                            0xFFFFB300, 0xFFFF4D1F, android.graphics.Shader.TileMode.CLAMP));
                    fill(); c.drawCircle(12, 12, 11, p);
                    p.setShader(null);
                    p.setColor(0xFFFFFFFF);
                    p.setTextAlign(android.graphics.Paint.Align.CENTER);
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    p.setTextSize(7.5f);
                    c.drawText("MAZ", 12, 14.6f, p);
                    break;
                }
                default: // gear and anything unknown
                    stroke(); c.drawCircle(12, 12, 4, p);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        c.drawLine(12 + (float) Math.cos(a) * 7, 12 + (float) Math.sin(a) * 7,
                                12 + (float) Math.cos(a) * 9.5f, 12 + (float) Math.sin(a) * 9.5f, p);
                    }
                    c.drawCircle(12, 12, 7, p);
            }
            c.restore();
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { p.setColorFilter(f); invalidateSelf(); }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    static Drawable evIcon(Context ctx, String name, int tint) {
        Drawable d = evIconRaw(ctx, name);
        if (d != null && tint != 0) {
            d = d.mutate();
            d.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
        }
        return d;
    }

    static String rowIconName(String featName) {
        if (featName == null) return "ev_icon_gear";
        String low = featName.toLowerCase(Locale.US);
        if (low.contains("auto") && low.contains("queue")) return "ev_icon_layers";
        if (low.contains("colour") || low.contains("color")) return "ev_icon_palette";
        if (low.contains("aim") || low.contains("crosshair")) return "ev_icon_crosshair";
        if (low.contains("autoplay") || low.contains("auto play")) return "ev_icon_play";
        if (low.contains("clean")) return "ev_icon_coins";
        if (low.contains("scanner") || low.contains("depth")) return "ev_icon_search";
        if (low.contains("force") || low.contains("power")) return "ev_icon_bolt";
        if (low.contains("cushion")) return "ev_icon_gear";
        if (low.contains("prediction")) return "ev_icon_dots";
        if (low.contains("pocket") || low.contains("highlight")) return "ev_icon_target";
        if (low.contains("freeze") || low.contains("line")) return "ev_icon_percent";
        if (low.contains("price") || low.contains("table")) return "ev_icon_coins";
        if (low.contains("game") || low.contains("mode")) return "ev_icon_gamepad";
        return "ev_icon_gear";
    }

    static String tabIconName(String title) {
        if (title == null) return "ev_icon_grid";
        String low = title.toLowerCase(Locale.US);
        if (low.contains("visual") || low.contains("vision")) return "ev_icon_eye";
        if (low.contains("play")) return "ev_icon_gamepad";
        if (low.contains("queue")) return "ev_icon_queue";
        if (low.contains("setting")) return "ev_icon_gear";
        if (low.contains("custom")) return "ev_icon_gear";
        if (low.contains("effect")) return "ev_icon_layers";
        return "ev_icon_grid";
    }

    static void applyRowIcon(Context ctx, TextView view, String featName) {
        Drawable d = evIcon(ctx, rowIconName(featName), GOLD);
        if (d != null) {
            view.setCompoundDrawablesWithIntrinsicBounds(d, null, null, null);
            view.setCompoundDrawablePadding(dp(ctx, 10));
        }
    }

    static LinearLayout createHeader(Context ctx, String iconB64, ImageView[] outLogo, TextView[] outExpiry) {
        return createHeader(ctx, iconB64, "MAZ_MODZ", outLogo, outExpiry);
    }

    static LinearLayout createHeader(Context ctx, String iconB64, String modTitle, ImageView[] outLogo, TextView[] outExpiry) {
        final String displayTitle = (modTitle != null && !modTitle.trim().isEmpty()) ? modTitle.trim() : "MAZ_MODZ";
        LinearLayout headerWrap = new LinearLayout(ctx);
        headerWrap.setOrientation(LinearLayout.VERTICAL);

        RelativeLayout titleBar = new RelativeLayout(ctx);
        titleBar.setPadding(dp(ctx, 16), dp(ctx, 6), dp(ctx, 12), dp(ctx, 2));
        titleBar.setVerticalGravity(Gravity.CENTER_VERTICAL);

        LinearLayout centerGroup = new LinearLayout(ctx);
        centerGroup.setOrientation(LinearLayout.VERTICAL);
        centerGroup.setGravity(Gravity.CENTER);
        RelativeLayout.LayoutParams centerLp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        centerLp.addRule(RelativeLayout.CENTER_IN_PARENT);
        centerGroup.setLayoutParams(centerLp);

        ImageView logo = new ImageView(ctx);
        boolean logoSet = false;
        if (iconB64 != null && !iconB64.isEmpty()) {
            try {
                byte[] decoded = Base64.decode(iconB64, Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
                if (bmp != null) {
                    logo.setImageBitmap(bmp);
                    logoSet = true;
                }
            } catch (Exception ignored) { }
        }
        if (!logoSet) {
            Drawable evDrawable = evIcon(ctx, "ev_icon_ev", 0);
            if (evDrawable != null) {
                logo.setImageDrawable(evDrawable);
            }
        }
        logo.setAdjustViewBounds(true);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription(displayTitle + " logo. Drag to move.");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(ctx, 52), dp(ctx, 52));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        centerGroup.addView(logo, logoLp);
        if (outLogo != null && outLogo.length > 0) outLogo[0] = logo;

        TextView brand = new TextView(ctx);
        brand.setText(displayTitle);
        brand.setTextColor(GOLD);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.0f);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        brand.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            brand.setLetterSpacing(0.06f);
        }
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        centerGroup.addView(brand, brandLp);

        titleBar.addView(centerGroup);
        headerWrap.addView(titleBar);

        // Big key time left (below the logo / name), plus "get a new key" contact options.
        final TextView caption = new TextView(ctx);
        caption.setText("KEY TIME LEFT");
        caption.setTextColor(TEXT_MUTED);
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
        caption.setGravity(Gravity.CENTER);
        caption.setVisibility(View.GONE);

        final TextView hint = new TextView(ctx);
        hint.setText("Key about to get over ?? No worry click here to get one");
        hint.setTextColor(TEXT_WHITE);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.0f);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(ctx, 8), dp(ctx, 2), dp(ctx, 8), dp(ctx, 2));
        hint.setPaintFlags(hint.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        hint.setVisibility(View.GONE);

        final LinearLayout options = new LinearLayout(ctx);
        options.setOrientation(LinearLayout.HORIZONTAL);
        options.setGravity(Gravity.CENTER);
        options.setPadding(dp(ctx, 8), dp(ctx, 2), dp(ctx, 8), dp(ctx, 4));
        options.setVisibility(View.GONE);
        options.addView(createTelegramOption(ctx, "@mazmodz", "https://t.me/mazmodz"));
        options.addView(createTelegramOption(ctx, "@mazmodz", "https://t.me/mazmodz"));

        hint.setOnClickListener(v ->
                options.setVisibility(options.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));

        KeyTimeView expiry = new KeyTimeView(ctx, caption, hint, options);
        expiry.setText("");
        expiry.setTextColor(GOLD);
        expiry.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22.0f);
        expiry.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        expiry.setGravity(Gravity.CENTER);
        expiry.setPadding(0, dp(ctx, 2), 0, dp(ctx, 2));
        expiry.setShadowLayer(6.0f, 0, 0, GOLD);
        expiry.setVisibility(View.GONE);
        headerWrap.addView(caption);
        headerWrap.addView(expiry);
        headerWrap.addView(hint);
        headerWrap.addView(options);
        if (outExpiry != null && outExpiry.length > 0) outExpiry[0] = expiry;

        return headerWrap;
    }

    /** Key-time TextView whose visibility also drives the caption / hint / contact options under it. */
    static final class KeyTimeView extends TextView {
        private final View caption, hint, options;

        KeyTimeView(Context ctx, View caption, View hint, View options) {
            super(ctx);
            this.caption = caption;
            this.hint = hint;
            this.options = options;
        }

        @Override public void setVisibility(int visibility) {
            super.setVisibility(visibility);
            if (caption != null) caption.setVisibility(visibility);
            if (hint != null) hint.setVisibility(visibility);
            if (visibility != View.VISIBLE && options != null) options.setVisibility(View.GONE);
        }
    }

    static void openLink(Context ctx, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(ctx, "Cannot open Telegram link", Toast.LENGTH_SHORT).show();
        }
    }

    static final int TELEGRAM_BLUE = 0xFF2AABEE;

    static View createTelegramOption(Context ctx, String label, String url) {
        TextView option = new TextView(ctx);
        option.setText(label);
        option.setTextColor(TEXT_WHITE);
        option.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.0f);
        option.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        option.setGravity(Gravity.CENTER_VERTICAL);
        option.setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        option.setBackground(cardBackground(ctx, SURFACE, BORDER_GOLD, 8f, 1));
        Drawable tg = evIcon(ctx, "ev_icon_telegram", TELEGRAM_BLUE);
        if (tg != null) {
            tg.setBounds(0, 0, dp(ctx, 16), dp(ctx, 16));
            option.setCompoundDrawables(tg, null, null, null);
            option.setCompoundDrawablePadding(dp(ctx, 6));
        }
        option.setContentDescription("Open Telegram " + label);
        option.setOnClickListener(v -> openLink(v.getContext(), url));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(ctx, 4), 0, dp(ctx, 4), 0);
        option.setLayoutParams(lp);
        return option;
    }

    /** Telegram logo button that sits in the tab column (Visual / Play / ... / Settings). */
    static View createTelegramTab(Context ctx) {
        ImageView tab = new ImageView(ctx);
        tab.setScaleType(ImageView.ScaleType.FIT_CENTER);
        tab.setPadding(dp(ctx, 9), dp(ctx, 9), dp(ctx, 9), dp(ctx, 9));
        tab.setBackground(cardBackground(ctx, SURFACE, BORDER_GOLD, 6f, 1));
        Drawable tg = evIcon(ctx, "ev_icon_telegram", TELEGRAM_BLUE);
        if (tg != null) tab.setImageDrawable(tg);
        tab.setContentDescription("Telegram t.me/mazmodz");
        tab.setClickable(true);
        tab.setOnClickListener(v -> openLink(v.getContext(), "https://t.me/mazmodz"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44));
        lp.setMargins(0, dp(ctx, 3), 0, dp(ctx, 3));
        tab.setLayoutParams(lp);
        return tab;
    }

    /** Shrinks the tab buttons (only if needed) so every option fits in the column with no scrolling. */
    static void fitTabsToHeight(Context ctx, LinearLayout tabs) {
        if (tabs == null) return;
        int count = tabs.getChildCount();
        int available = tabs.getHeight() - tabs.getPaddingTop() - tabs.getPaddingBottom();
        if (count <= 0 || available <= 0) return;
        int margins = dp(ctx, 6);
        int h = Math.max(dp(ctx, 30), Math.min(dp(ctx, 44), available / count - margins));
        for (int i = 0; i < count; ++i) {
            View child = tabs.getChildAt(i);
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp != null && lp.height != h) {
                lp.height = h;
                child.setLayoutParams(lp);
            }
        }
    }

    /**
     * Reads the countdown the MAZ key system shows at the bottom of the screen ("TIME LEFT 03d 23h 59m 49s")
     * and returns only the time part, or null when that overlay is not on screen. Main thread only.
     */
    // our own overlay window - never worth scanning
    static volatile View sSkipRoot;
    private static java.lang.ref.WeakReference<View> sChipRef;
    private static java.lang.reflect.Field sActivitiesF, sActivityRecF, sViewsF;
    private static Object sThread, sWmgInstance;

    private static String chipTime(View v) {
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim();
                if (s.length() > 9 && s.regionMatches(true, 0, "TIME LEFT", 0, 9)) {
                    String rest = s.substring(9).trim();
                    if (!rest.isEmpty()) return rest;
                }
            }
        }
        return null;
    }

    static String readKeyOverlayTime() {
        ensureChipLoop();
        // fast path: the capsule we already found (no tree walk)
        View cached = sChipRef == null ? null : sChipRef.get();
        if (cached != null && cached.isAttachedToWindow()) {
            String r = chipTime(cached);
            if (r != null) return r;
        }
        sChipRef = null;
        try {
            if (sActivitiesF == null) {
                Class<?> at = Class.forName("android.app.ActivityThread");
                sThread = at.getMethod("currentActivityThread").invoke(null);
                sActivitiesF = at.getDeclaredField("mActivities");
                sActivitiesF.setAccessible(true);
            }
            Object map = sActivitiesF.get(sThread);
            if (map instanceof java.util.Map) {
                for (Object rec : ((java.util.Map<?, ?>) map).values()) {
                    if (sActivityRecF == null) {
                        sActivityRecF = rec.getClass().getDeclaredField("activity");
                        sActivityRecF.setAccessible(true);
                    }
                    Object act = sActivityRecF.get(rec);
                    if (act instanceof android.app.Activity) {
                        android.view.Window w = ((android.app.Activity) act).getWindow();
                        String r = w == null ? null : scanKeyTime(w.getDecorView());
                        if (r != null) return r;
                    }
                }
            }
        } catch (Throwable ignored) {}
        try {
            if (sViewsF == null) {
                Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
                sWmgInstance = wmg.getMethod("getInstance").invoke(null);
                sViewsF = wmg.getDeclaredField("mViews");
                sViewsF.setAccessible(true);
            }
            Object views = sViewsF.get(sWmgInstance);
            if (views instanceof java.util.List) {
                for (Object v : new java.util.ArrayList<Object>((java.util.List<?>) views)) {
                    if (v instanceof View && v != sSkipRoot) {
                        String r = scanKeyTime((View) v);
                        if (r != null) return r;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static final java.util.WeakHashMap<View, Boolean> HIDDEN_CHIPS = new java.util.WeakHashMap<>();
    private static boolean sChipLoopStarted = false;

    /** Hides the bottom "TIME LEFT" capsule (and its single-child wrapper views) but keeps it alive so its text can still be read. */
    private static void hideKeyChip(View textView) {
        View cur = textView;
        for (int depth = 0; depth < 4 && cur != null; ++depth) {
            hideOneChipView(cur);
            android.view.ViewParent p = cur.getParent();
            if (!(p instanceof ViewGroup)) break;
            ViewGroup g = (ViewGroup) p;
            if (g.getChildCount() != 1 || g.getId() == android.R.id.content || g.getParent() == null) break;
            cur = g;
        }
    }

    private static void hideOneChipView(final View v) {
        v.setAlpha(0f);
        v.setClickable(false);
        v.setFocusable(false);
        if (HIDDEN_CHIPS.put(v, Boolean.TRUE) == null) {
            v.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    if (v.getAlpha() != 0f) v.setAlpha(0f);
                    return true;
                }
            });
        }
    }

    /** Keeps the capsule hidden: a cheap check once it is known, a (slower) search while it is not on screen. */
    private static void ensureChipLoop() {
        if (sChipLoopStarted) return;
        sChipLoopStarted = true;
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        h.post(new Runnable() {
            @Override public void run() {
                try { readKeyOverlayTime(); } catch (Throwable ignored) {}
                View c = sChipRef == null ? null : sChipRef.get();
                h.postDelayed(this, (c != null && c.isAttachedToWindow()) ? 1000 : 600);
            }
        });
    }

    /** Starts the background check that keeps the bottom "TIME LEFT" capsule hidden. */
    static void startKeyChipHider() { ensureChipLoop(); }

    /** Same text format the key system uses, e.g. "02d 05h 41m 09s". */
    static String formatLeftMs(long ms) {
        long s = ms / 1000;
        long d = s / 86400; s %= 86400;
        long h = s / 3600;  s %= 3600;
        long m = s / 60;    s %= 60;
        if (d > 0) return String.format(Locale.US, "%02dd %02dh %02dm %02ds", d, h, m, s);
        return String.format(Locale.US, "%02dh %02dm %02ds", h, m, s);
    }

    /**
     * Asks the MAZ key system how much time the verified key has left.
     * Returns -1 when the key system is not present at all, 0 when no key has been accepted (yet / any more),
     * and the milliseconds left (> 0) while a key is accepted.
     */
    private static java.lang.reflect.Field sMazInstF, sMazVerF;
    private static java.lang.reflect.Method sMazLeftM;

    static long mazMillisLeft(ClassLoader nativeLoader) {
        try {
            if (sMazInstF == null || sMazVerF == null) {
                Class<?> boot = null;
                if (nativeLoader != null) {
                    try { boot = nativeLoader.loadClass("com.maz.keyauth.MazBoot"); } catch (Throwable ignored) {}
                }
                if (boot == null) {
                    try { boot = Class.forName("com.maz.keyauth.MazBoot"); } catch (Throwable ignored) {}
                }
                if (boot == null) return -1;
                java.lang.reflect.Field i = boot.getDeclaredField("instance");
                i.setAccessible(true);
                java.lang.reflect.Field v = boot.getDeclaredField("verified");
                v.setAccessible(true);
                sMazInstF = i;
                sMazVerF = v;
            }
            Object inst = sMazInstF.get(null);
            if (inst == null) return 0;
            Object info = sMazVerF.get(inst);
            if (info == null) return 0;
            if (sMazLeftM == null) sMazLeftM = info.getClass().getMethod("millisLeft");
            Object left = sMazLeftM.invoke(info);
            long ms = (left instanceof Long) ? (Long) left : 0L;
            return ms > 0 ? ms : 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String scanKeyTime(View v) {
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim();
                if (s.length() > 9 && s.regionMatches(true, 0, "TIME LEFT", 0, 9)) {
                    String rest = s.substring(9).trim();
                    if (!rest.isEmpty()) {
                        sChipRef = new java.lang.ref.WeakReference<View>(v);
                        hideKeyChip(v);
                        return rest;
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); ++i) {
                String r = scanKeyTime(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    static FrameLayout createMinimizeFooter(
            Context ctx, View.OnClickListener onMinimize, View.OnLongClickListener onHide) {
        FrameLayout footer = new FrameLayout(ctx);
        footer.setPadding(10, 3, 10, dp(ctx, 6));

        FrameLayout.LayoutParams btnLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL);

        Button minBtn = new Button(ctx);
        minBtn.setLayoutParams(btnLp);
        minBtn.setBackground(null);
        minBtn.setText("");
        minBtn.setAllCaps(false);
        minBtn.setMinWidth(0);
        minBtn.setMinimumWidth(0);
        minBtn.setPadding(0, 0, 0, 0);
        Drawable minus = evIcon(ctx, "ev_icon_minus", 0);
        if (minus != null) {
            minus.setBounds(0, 0, dp(ctx, 34), dp(ctx, 34));
            minBtn.setCompoundDrawables(null, minus, null, null);
        }
        minBtn.setMinHeight(dp(ctx, 40));
        minBtn.setContentDescription("Minimize menu. Hold to hide icon.");
        if (onMinimize != null) minBtn.setOnClickListener(onMinimize);
        if (onHide != null) minBtn.setOnLongClickListener(onHide);

        footer.addView(minBtn);
        return footer;
    }

    static void applyQueueButtonStyle(Context context, Button button, boolean queueOn) {
        if (button == null || context == null) return;
        button.setBackground(new SlotDrawable(0, queueOn));
        button.setContentDescription(queueOn ? "Auto Queue on" : "Auto Queue off");
    }

    static void applyAutoplayButtonStyle(Context context, Button button, boolean autoplayOn) {
        if (button == null || context == null) return;
        button.setBackground(new SlotDrawable(1, autoplayOn));
        button.setContentDescription(autoplayOn ? "Stop Auto Play" : "Auto Play");
    }

    /** Dark rounded slot. kind 0 = switch (red off / green on), kind 1 = open outline: play triangle when off, pause bars when on. */
    static final class SlotDrawable extends Drawable {
        private final int kind;
        private final boolean on;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path tri = new android.graphics.Path();
        private final android.graphics.RectF r = new android.graphics.RectF();
        SlotDrawable(int kind, boolean on) { this.kind = kind; this.on = on; }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            float w = b.width(), h = b.height(), cx = b.exactCenterX(), cy = b.exactCenterY();
            r.set(b.left + 1, b.top + 1, b.right - 1, b.bottom - 1);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(0xFF1C0805);
            c.drawRoundRect(r, w * 0.3f, w * 0.3f, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setColor(0xFF3A120B);
            c.drawRoundRect(r, w * 0.3f, w * 0.3f, p);
            int main = on ? 0xFF1FC85A : 0xFFE5251B;
            if (kind == 0) {
                float tw = w * 0.56f, th = h * 0.28f;
                r.set(cx - tw / 2, cy - th / 2, cx + tw / 2, cy + th / 2);
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor((main & 0x00FFFFFF) | 0x77000000);
                c.drawRoundRect(r, th / 2, th / 2, p);
                float kr = th * 0.5f;
                float kx = on ? r.right - kr : r.left + kr;
                p.setColor(main);
                c.drawCircle(kx, cy, kr * 1.15f, p);
            } else {
                float s = w * 0.2f;
                tri.reset();
                tri.moveTo(cx - s * 0.6f, cy - s);
                tri.lineTo(cx + s, cy);
                tri.lineTo(cx - s * 0.6f, cy + s);
                tri.close();
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(2f, w * 0.045f));
                p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                p.setColor(0xFFFFFFFF);
                if (on) {
                    // Auto Play running: open pause bars
                    r.set(cx - s * 0.95f, cy - s, cx - s * 0.2f, cy + s);
                    c.drawRoundRect(r, 3f, 3f, p);
                    r.set(cx + s * 0.2f, cy - s, cx + s * 0.95f, cy + s);
                    c.drawRoundRect(r, 3f, 3f, p);
                } else {
                    c.drawPath(tri, p);
                }
            }
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** Menu panel with animated fire glow, pulsing border and rising sparks. */
    static final class FirePanel extends LinearLayout {
        private static final int N = 34;
        private final float[] px = new float[N], py = new float[N], psz = new float[N],
                pspd = new float[N], pph = new float[N];
        private final android.graphics.Paint glowPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint sparkPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint borderPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path clip = new android.graphics.Path();
        private final android.graphics.RectF rect = new android.graphics.RectF();
        private final java.util.Random rnd = new java.util.Random();
        private final float density, radius;
        private long last;
        private float t;

        FirePanel(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
            density = ctx.getResources().getDisplayMetrics().density;
            radius = 16f * density;
            borderPaint.setStyle(android.graphics.Paint.Style.STROKE);
            borderPaint.setStrokeWidth(2f * density);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            rect.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW);
            glowPaint.setShader(new android.graphics.LinearGradient(0, h, 0, h * 0.35f,
                    new int[]{0xFFFF5A00, 0x88FF2A00, 0x00FF2A00}, null, android.graphics.Shader.TileMode.CLAMP));
            for (int i = 0; i < N; i++) respawn(i, true);
        }

        private void respawn(int i, boolean anywhere) {
            int w = Math.max(1, getWidth()), h = Math.max(1, getHeight());
            px[i] = rnd.nextFloat() * w;
            py[i] = anywhere ? rnd.nextFloat() * h : h + rnd.nextFloat() * 10f * density;
            psz[i] = (0.9f + rnd.nextFloat() * 1.9f) * density;
            pspd[i] = (18f + rnd.nextFloat() * 46f) * density;
            pph[i] = rnd.nextFloat() * 6.28f;
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            c.save();
            c.clipPath(clip);
            glowPaint.setAlpha((int) (255 * (0.42f + 0.22f * Math.sin(t * 2.3f))));
            c.drawRect(0, h * 0.35f, w, h, glowPaint);
            c.restore();
        }

        @Override protected void dispatchDraw(android.graphics.Canvas c) {
            super.dispatchDraw(c);
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            long now = android.os.SystemClock.uptimeMillis();
            float dt = last == 0 ? 0.033f : Math.min(0.06f, (now - last) / 1000f);
            last = now;
            t += dt;

            c.save();
            c.clipPath(clip);
            sparkPaint.setStyle(android.graphics.Paint.Style.FILL);
            for (int i = 0; i < N; i++) {
                py[i] -= pspd[i] * dt;
                px[i] += (float) Math.sin(t * 2f + pph[i]) * 8f * density * dt;
                if (py[i] < -4f * density) respawn(i, false);
                float life = Math.max(0f, Math.min(1f, py[i] / h));
                float tw = 0.55f + 0.45f * (float) Math.sin(t * 7f + pph[i]);
                int a = (int) (255 * life * tw);
                float sz = psz[i] * (0.6f + 0.6f * life);
                sparkPaint.setColor(((a / 3) << 24) | 0x00FF5A00);
                c.drawCircle(px[i], py[i], sz * 2.4f, sparkPaint);
                sparkPaint.setColor((a << 24) | (life > 0.5f ? 0x00FFC24A : 0x00FF7A1A));
                c.drawCircle(px[i], py[i], sz, sparkPaint);
            }
            c.restore();

            float k = 0.5f + 0.5f * (float) Math.sin(t * 3f);
            borderPaint.setColor(blend(0xFFFF2A00, 0xFFFFB300, k));
            float inset = borderPaint.getStrokeWidth() / 2f;
            rect.set(inset, inset, w - inset, h - inset);
            c.drawRoundRect(rect, radius, radius, borderPaint);
            rect.set(0, 0, w, h);

            if (isShown()) postInvalidateDelayed(50);
        }

        @Override protected void onVisibilityChanged(View v, int vis) {
            super.onVisibilityChanged(v, vis);
            last = 0;
            if (vis == VISIBLE) postInvalidateOnAnimation();
        }

        private static int blend(int a, int b, float k) {
            int r = (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * k);
            int g = (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * k);
            int bl = (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k);
            return Color.rgb(r, g, bl);
        }
    }

    static Button createTabButton(Context ctx, String title, boolean selected) {
        Button tab = new Button(ctx);
        tab.setText(title);
        tab.setContentDescription(title + " features");
        tab.setTextSize(11.0f);
        tab.setAllCaps(false);
        tab.setMinWidth(0);
        tab.setMinimumWidth(0);
        tab.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44));
        lp.setMargins(0, dp(ctx, 3), 0, dp(ctx, 3));
        tab.setLayoutParams(lp);
        tab.setTag(tabIconName(title));
        styleTabButton(ctx, tab, selected);
        return tab;
    }

    static void styleTabButton(Context ctx, Button tab, boolean selected) {
        if (tab == null) return;
        tab.setTextColor(selected ? TEXT_ON_GOLD : GOLD);
        tab.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        tab.setBackground(selected
                ? cardBackground(ctx, GOLD, GOLD, 6f, 1)
                : cardBackground(ctx, SURFACE, BORDER_GOLD, 6f, 1));
        Object tag = tab.getTag();
        if (tag instanceof String) {
            Drawable icon = evIcon(ctx, (String) tag, selected ? TEXT_ON_GOLD : GOLD);
            if (icon != null) {
                tab.setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null);
                tab.setCompoundDrawablePadding(dp(ctx, 4));
            }
        }
        tab.setSelected(selected);
    }

    static void styleFeatureCard(Context ctx, View card, int minHeightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(ctx, 4), 0, dp(ctx, 4));
        card.setLayoutParams(lp);
        card.setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6));
        card.setBackground(cardBackground(ctx, SURFACE, BORDER_GOLD, 5f, 1));
        card.setMinimumHeight(dp(ctx, minHeightDp > 0 ? minHeightDp : 52));
    }

    static void styleSwitchCard(Context ctx, Switch toggle, String featName) {
        styleFeatureCard(ctx, toggle, 52);
        toggle.setTextSize(12.0f);
        toggle.setMinHeight(dp(ctx, 34));
        toggle.setSwitchPadding(dp(ctx, 12));
        toggle.setContentDescription(featName);
        applyRowIcon(ctx, toggle, featName);

        ColorStateList switchColors = new ColorStateList(
                new int[][]{
                        new int[]{-android.R.attr.state_enabled},
                        new int[]{android.R.attr.state_checked},
                        new int[]{}
                },
                new int[]{SWITCH_OFF_THUMB, GOLD, SWITCH_OFF_THUMB});
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            if (toggle.getThumbDrawable() != null) toggle.getThumbDrawable().setTintList(switchColors);
            if (toggle.getTrackDrawable() != null) toggle.getTrackDrawable().setTintList(switchColors);
        }
        toggle.setText(featName);
        toggle.setTextColor(GOLD);
    }

    static void styleStatusCard(Context ctx, TextView status) {
        status.setTextColor(TEXT_MUTED);
        status.setTextSize(12.0f);
        status.setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12));
        status.setBackground(cardBackground(ctx, SURFACE, BORDER_GOLD, 5f, 1));
    }

    static void styleRichHint(Context ctx, TextView label) {
        label.setTextColor(TEXT_MUTED);
        label.setTextSize(12.0f);
        label.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 12));
    }

    static Button createChoiceButton(Context ctx) {
        Button button = new Button(ctx);
        button.setAllCaps(false);
        button.setTextSize(11.0f);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3));
        button.setMinHeight(dp(ctx, 28));
        button.setMinimumHeight(dp(ctx, 28));
        return button;
    }

    static LinearLayout.LayoutParams createChoiceButtonParams(Context ctx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(ctx, 28), 1.0f);
        lp.setMargins(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 2));
        return lp;
    }

    static void styleChoiceButton(Context ctx, Button button, boolean active, int customAccent,
                                  String itemText, String accessiblePrefix) {
        int accent = customAccent != 0 ? customAccent : GOLD;
        int border = customAccent != 0 ? customAccent : BORDER_GOLD;
        int unselectedText = customAccent != 0 ? customAccent : GOLD;
        button.setSelected(active);
        button.setText((active ? "\u2713  " : "") + itemText);
        button.setTextColor(active ? BG_DARK : unselectedText);
        button.setBackground(cardBackground(ctx, active ? accent : BG_DARK, active ? accent : border, 5f, 1));
        button.setContentDescription(accessiblePrefix + ": " + itemText + (active ? ", selected" : ", not selected"));
    }

    static ArrayAdapter<String> createSpinnerAdapter(final Context ctx, final List<String> items) {
        return new ArrayAdapter<String>(ctx, android.R.layout.simple_spinner_item, items) {
            private View buildRow(int position, boolean dropdown) {
                TextView text = new TextView(ctx);
                text.setText(getItem(position));
                text.setTextColor(GOLD);
                text.setTextSize(12.0f);
                text.setGravity(Gravity.CENTER_VERTICAL);
                text.setMinHeight(dp(ctx, 30));
                text.setPadding(dp(ctx, 4), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
                if (dropdown) {
                    text.setBackgroundColor(SURFACE);
                }
                return text;
            }

            @Override public View getView(int p, View v, ViewGroup parent) { return buildRow(p, false); }
            @Override public View getDropDownView(int p, View v, ViewGroup parent) { return buildRow(p, true); }
        };
    }

    static void attachSpinner(Context ctx, LinearLayout card, Spinner spinner) {
        spinner.setMinimumHeight(dp(ctx, 30));
        spinner.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (spinner.getBackground() != null) {
            spinner.getBackground().setColorFilter(TEXT_MUTED, PorterDuff.Mode.SRC_ATOP);
        }
        spinner.setPopupBackgroundDrawable(cardBackground(ctx, SURFACE, BORDER_GOLD, 5f, 1));
        card.addView(spinner);
    }

    static void styleSeekBar(Context context, SeekBar seekBar) {
        if (seekBar == null) return;
        seekBar.setMinimumHeight(dp(context, 34));
        int p = dp(context, 8);
        seekBar.setPadding(p, p, p, p);
        if (seekBar.getThumb() != null) {
            seekBar.getThumb().setColorFilter(GOLD, PorterDuff.Mode.SRC_ATOP);
        }
        if (seekBar.getProgressDrawable() != null) {
            seekBar.getProgressDrawable().setColorFilter(GOLD, PorterDuff.Mode.SRC_ATOP);
        }
    }

    static String formatSeekBarLabel(String featName, int value, int defaultVal) {
        String formatted;
        String suffix = "";
        if (featName.contains("Speed Scale")) {
            formatted = String.format(Locale.US, "%.1fx", value / 10.0f);
        } else if (featName.contains("Float Brake Button Size")) {
            formatted = String.valueOf(value);
            suffix = " dp";
        } else if (featName.contains("Camera FOV")) {
            formatted = String.valueOf(value);
            suffix = "\u00B0";
        } else if (featName.contains("Table Position") || featName.contains("Table Left-Right")
                || featName.contains("Table Up-Down") || featName.contains("Table Vertical Position")) {
            int offset = (int) ((value - 50) * 2.5f);
            formatted = offset > 0 ? "+" + offset : String.valueOf(offset);
            suffix = " px";
        } else if (featName.contains("Table Size") || featName.contains("Bada - Chota")
                || featName.contains("Table Scale Zoom") || featName.contains("Table Width Stretch")) {
            formatted = String.valueOf(value);
            suffix = "%";
        } else if (featName.contains("Line Thickness")) {
            formatted = String.valueOf(value);
        } else if (featName.contains("Goti Circle Size")) {
            formatted = String.valueOf(value);
            suffix = " px";
        } else if (featName.contains("Speed Limit")) {
            formatted = String.valueOf(value);
        } else {
            formatted = String.valueOf(value);
        }
        return featName + ": " + formatted + suffix + (value == defaultVal ? " (Default)" : "");
    }

    static void applyButtonTouchEffect(View view) {
        if (view == null) return;
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start();
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(160)
                        .setInterpolator(new OvershootInterpolator(2.2f)).start();
            }
            return false;
        });
    }

    static void openExternalUrl(Context ctx, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(ctx, "Cannot open Telegram link", Toast.LENGTH_SHORT).show();
        }
    }

    static Button createLoginActionButton(Context ctx, String text, boolean filledGold) {
        Button btn = new Button(ctx);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, filledGold ? 11.5f : (text.equals("PASTE") ? 11.0f : 10.5f));
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(filledGold ? TEXT_WHITE : GOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(ctx, 3));
        bg.setColor(filledGold ? GOLD : SURFACE);
        bg.setStroke(dp(ctx, 2), GOLD);
        btn.setBackground(bg);
        applyButtonTouchEffect(btn);
        return btn;
    }

    static LinearLayout createLoginContainer(
            Context ctx,
            String initialStatus,
            EditText[] outKeyInput,
            Button[] outPasteBtn,
            Button[] outLoginBtn,
            TextView[] outStatus) {
        return createLoginContainer(
                ctx,
                initialStatus,
                "SERVER ONLINE  \u2022  CARROM POOL",
                "CAME BACK",
                "CARROM POOL MOD MENU",
                "https://t.me/mazmodz",
                "https://t.me/mazmodz",
                "https://t.me/mazmodz",
                outKeyInput,
                outPasteBtn,
                outLoginBtn,
                outStatus);
    }

    static LinearLayout createLoginContainer(
            Context ctx,
            String initialStatus,
            String badgeText,
            String loginTitleText,
            String loginBannerText,
            String buyKeyUrl,
            String freeKeyUrl,
            String telegramUrl,
            EditText[] outKeyInput,
            Button[] outPasteBtn,
            Button[] outLoginBtn,
            TextView[] outStatus) {
        final String safeBadge = (badgeText != null && !badgeText.trim().isEmpty()) ? badgeText : "SERVER ONLINE  \u2022  CARROM POOL";
        final String safeTitle = (loginTitleText != null && !loginTitleText.trim().isEmpty()) ? loginTitleText : "CAME BACK";
        final String safeBanner = (loginBannerText != null && !loginBannerText.trim().isEmpty()) ? loginBannerText : "CARROM POOL MOD MENU";
        final String safeBuyUrl = (buyKeyUrl != null && !buyKeyUrl.trim().isEmpty()) ? buyKeyUrl : "https://t.me/mazmodz";
        final String safeFreeUrl = (freeKeyUrl != null && !freeKeyUrl.trim().isEmpty()) ? freeKeyUrl : "https://t.me/mazmodz";
        final String safeTgUrl = (telegramUrl != null && !telegramUrl.trim().isEmpty()) ? telegramUrl : "https://t.me/mazmodz";
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 10), dp(ctx, 8), dp(ctx, 10), dp(ctx, 8));

        final GradientDrawable cardBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{BG_DARK, BG_DARK_2});
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setCornerRadius(dp(ctx, 12));
        final int strokeW = dp(ctx, 2);
        cardBg.setStroke(strokeW, BORDER_GOLD);
        card.setBackground(cardBg);

        final ValueAnimator borderAnim = ValueAnimator.ofArgb(
                0x33FF3D2E, 0x88FF3D2E, 0x88FF3D2E, 0x33FF3D2E);
        borderAnim.setDuration(3500);
        borderAnim.setRepeatCount(ValueAnimator.INFINITE);
        borderAnim.addUpdateListener(anim -> cardBg.setStroke(strokeW, (int) anim.getAnimatedValue()));

        final TextView serverPill = new TextView(ctx);
        serverPill.setText(safeBadge);
        serverPill.setTextColor(GOLD);
        serverPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.0f);
        serverPill.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            serverPill.setLetterSpacing(0.06f);
        }
        serverPill.setGravity(Gravity.CENTER);
        serverPill.setPadding(dp(ctx, 8), dp(ctx, 2), dp(ctx, 8), dp(ctx, 2));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(ctx, 4));
        pillBg.setColor(0x1AFF3D2E);
        pillBg.setStroke(dp(ctx, 2), 0x33FF3D2E);
        serverPill.setBackground(pillBg);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.gravity = Gravity.CENTER_HORIZONTAL;
        pillLp.bottomMargin = dp(ctx, 4);
        serverPill.setLayoutParams(pillLp);
        card.addView(serverPill);

        final ValueAnimator pulseAnim = ValueAnimator.ofFloat(1.0f, 0.55f, 1.0f);
        pulseAnim.setDuration(2200);
        pulseAnim.setRepeatCount(ValueAnimator.INFINITE);
        pulseAnim.addUpdateListener(anim -> serverPill.setAlpha((float) anim.getAnimatedValue()));

        final TextView authHeader = new TextView(ctx);
        authHeader.setText(safeTitle);
        authHeader.setTextColor(GOLD);
        authHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        authHeader.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            authHeader.setLetterSpacing(0.1f);
        }
        authHeader.setGravity(Gravity.CENTER);
        authHeader.setPadding(0, 0, 0, dp(ctx, 2));
        card.addView(authHeader);

        final ValueAnimator glowAnim = ValueAnimator.ofArgb(GOLD, 0xFFFF8A65, GOLD);
        glowAnim.setDuration(3000);
        glowAnim.setRepeatCount(ValueAnimator.INFINITE);
        glowAnim.addUpdateListener(anim -> {
            int col = (int) anim.getAnimatedValue();
            authHeader.setTextColor(col);
            authHeader.setShadowLayer(8.0f, 0, 0, col);
        });

        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                borderAnim.start();
                pulseAnim.start();
                glowAnim.start();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                borderAnim.cancel();
                pulseAnim.cancel();
                glowAnim.cancel();
            }
        });
        borderAnim.start();
        pulseAnim.start();
        glowAnim.start();

        TextView subTitle = new TextView(ctx);
        subTitle.setText(safeBanner);
        subTitle.setTextColor(GOLD);
        subTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        subTitle.setTypeface(Typeface.DEFAULT_BOLD);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            subTitle.setLetterSpacing(0.06f);
        }
        subTitle.setGravity(Gravity.CENTER);
        subTitle.setPadding(0, 0, 0, dp(ctx, 6));
        card.addView(subTitle);

        EditText keyInput = new EditText(ctx);
        keyInput.setHint("Enter License Key...");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        keyInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
        keyInput.setHintTextColor(TEXT_MUTED);
        keyInput.setTextColor(TEXT_WHITE);
        keyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        keyInput.setSingleLine(true);
        keyInput.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        keyInput.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        final GradientDrawable inputBg = new GradientDrawable();
        inputBg.setShape(GradientDrawable.RECTANGLE);
        inputBg.setCornerRadius(dp(ctx, 4));
        inputBg.setColor(SURFACE);
        inputBg.setStroke(strokeW, BORDER_GOLD);
        keyInput.setBackground(inputBg);
        keyInput.setOnFocusChangeListener((v, hasFocus) ->
                inputBg.setStroke(strokeW, hasFocus ? GOLD : BORDER_GOLD));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp.bottomMargin = dp(ctx, 8);
        keyInput.setLayoutParams(inputLp);
        card.addView(keyInput);
        if (outKeyInput != null && outKeyInput.length > 0) outKeyInput[0] = keyInput;

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER);

        Button pasteBtn = createLoginActionButton(ctx, "PASTE", false);
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(0, dp(ctx, 34), 1.0f);
        pasteLp.rightMargin = dp(ctx, 4);
        pasteBtn.setLayoutParams(pasteLp);
        pasteBtn.setOnClickListener(v -> {
            try {
                ClipboardManager clipboard = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null && clipboard.hasPrimaryClip() && clipboard.getPrimaryClip().getItemCount() > 0) {
                    CharSequence pasteData = clipboard.getPrimaryClip().getItemAt(0).getText();
                    if (pasteData != null) {
                        keyInput.setText(pasteData.toString().trim());
                        Toast.makeText(ctx, "Key pasted from clipboard", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(ctx, "Could not access clipboard", Toast.LENGTH_SHORT).show();
            }
        });
        btnRow.addView(pasteBtn);
        if (outPasteBtn != null && outPasteBtn.length > 0) outPasteBtn[0] = pasteBtn;

        Button loginBtn = createLoginActionButton(ctx, "LOGIN", true);
        LinearLayout.LayoutParams loginLp = new LinearLayout.LayoutParams(0, dp(ctx, 34), 1.0f);
        loginLp.leftMargin = dp(ctx, 4);
        loginBtn.setLayoutParams(loginLp);
        btnRow.addView(loginBtn);
        if (outLoginBtn != null && outLoginBtn.length > 0) outLoginBtn[0] = loginBtn;
        card.addView(btnRow);

        Button buyBtn = createLoginActionButton(ctx, "BUY LICENCE KEY", false);
        LinearLayout.LayoutParams buyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 32));
        buyLp.topMargin = dp(ctx, 6);
        buyBtn.setLayoutParams(buyLp);
        buyBtn.setOnClickListener(v -> openExternalUrl(ctx, safeBuyUrl));
        card.addView(buyBtn);

        Button freeBtn = createLoginActionButton(ctx, "GET FREE KEY", false);
        LinearLayout.LayoutParams freeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 32));
        freeLp.topMargin = dp(ctx, 4);
        freeBtn.setLayoutParams(freeLp);
        freeBtn.setOnClickListener(v -> openExternalUrl(ctx, safeFreeUrl));
        card.addView(freeBtn);

        Button tgBtn = createLoginActionButton(ctx, "JOIN TELEGRAM", false);
        LinearLayout.LayoutParams tgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 32));
        tgLp.topMargin = dp(ctx, 4);
        tgBtn.setLayoutParams(tgLp);
        tgBtn.setOnClickListener(v -> openExternalUrl(ctx, safeTgUrl));
        card.addView(tgBtn);

        TextView status = new TextView(ctx);
        status.setText(initialStatus);
        status.setTextColor(TEXT_MUTED);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        status.setTypeface(Typeface.MONOSPACE);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(ctx, 4), 0, 0);
        if (outStatus != null && outStatus.length > 0) outStatus[0] = status;
        card.addView(status);

        // Credit line (@mazmodz)
        TextView creditLine = new TextView(ctx);
        creditLine.setText("Created By @mazmodz");
        creditLine.setTextColor(0x99FF3D2E);
        creditLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
        creditLine.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        creditLine.setGravity(Gravity.CENTER);
        creditLine.setPadding(0, dp(ctx, 4), 0, dp(ctx, 2));
        card.addView(creditLine);

        return card;
    }

    static String formatExpiryLabel(String rawExp, boolean[] outExpired) {
        if (outExpired != null && outExpired.length > 0) outExpired[0] = false;
        if (rawExp == null || rawExp.trim().isEmpty()) {
            return "Active";
        }
        String trimmed = rawExp.trim();
        if (trimmed.equalsIgnoreCase("Lifetime")) {
            return "Lifetime";
        }
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            Date target = sdf.parse(trimmed);
            if (target != null) {
                long diff = target.getTime() - System.currentTimeMillis();
                if (diff <= 0) {
                    if (outExpired != null && outExpired.length > 0) outExpired[0] = true;
                    return "Expired";
                }
                long sec = (diff / 1000) % 60;
                long min = (diff / (1000 * 60)) % 60;
                long hrs = (diff / (1000 * 60 * 60)) % 24;
                long days = diff / (1000 * 60 * 60 * 24);
                if (days > 0) {
                    return String.format(Locale.US, "%dd %02dh %02dm %02ds", days, hrs, min, sec);
                }
                return String.format(Locale.US, "%02dh %02dm %02ds", hrs, min, sec);
            }
        } catch (Exception ignored) { }
        return trimmed;
    }
}
