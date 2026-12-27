package com.maz.keyauth;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * MAZ_MODZ key login drawn as an overlay on top of your own activity (no separate screen).
 *
 *   MazKeyOverlay.show(this, new MazKeyOverlay.Listener() {
 *       public void onVerified(MazKeyAuth.KeyInfo info) { ... unlock your app ... }
 *       public void onExpired() { ... lock your app, the login card comes back by itself ... }
 *   });
 *
 * After a successful login the card closes by itself and a small "time left" badge
 * stays at the bottom of the screen.
 */
public final class MazKeyOverlay {

    public interface Listener {
        /** Key is valid, device is bound, and the login card has closed. */
        void onVerified(MazKeyAuth.KeyInfo info);
        /** Key ran out while the app was open. The login card is shown again automatically. */
        void onExpired();
        /** Card was closed with the X button without logging in. */
        default void onCancelled() {}
    }

    /** How long the "Verified" message + timer stay visible before the card closes. */
    private static final long CLOSE_DELAY_MS = 1800;

    public static MazKeyOverlay show(Activity activity, Listener listener) {
        MazKeyOverlay o = new MazKeyOverlay(activity, listener);
        o.start();
        return o;
    }

    /** Silent check only: no card unless showLogin() is called later (used by the launcher). */
    public static MazKeyOverlay create(Activity activity, Listener listener) {
        MazKeyOverlay o = new MazKeyOverlay(activity, listener);
        o.autoCard = false;
        o.start();
        return o;
    }

    private boolean autoCard = true;

    /** Open the login card (with a close button) if not logged in and not already open. */
    public void showLogin() {
        if (overlay != null || verified != null || chipInfo != null) return;
        showCard("", "", MUTED);
    }

    public boolean isVerified() { return chipInfo != null; }

    public long millisLeft() { return chipInfo == null ? 0 : chipInfo.millisLeft(); }


    // palette
    private static final int CARD = 0xFF000000;
    private static final int RED = 0xFFE50914;
    private static final int ORANGE = 0xFFFF7A18;
    private static final int RED_DIM = 0xFF5A1010;
    private static final int RED_HOT = 0xFFFF3B1F;
    private static final int TEXT = 0xFFF2E9E4;
    private static final int MUTED = 0xFF9A8A85;
    private static final int OK = 0xFF35F28A;
    private static final int ERR = 0xFFFF5252;

    private final Activity act;
    private final Listener listener;
    private final Handler handler = new Handler();
    private final ViewGroup content;

    // login card
    private FrameLayout overlay;
    private LinearLayout card, loginBtn, timerBox;
    private EditText input;
    private TextView loginText, status, timerValue;
    private GradientDrawable cardBg;
    private ValueAnimator borderAnim;
    private ObjectAnimator logoPulse, glowPulse;
    private boolean busy, closing;
    private MazKeyAuth.KeyInfo verified;

    // bottom badge
    private TextView chip;
    private MazKeyAuth.KeyInfo chipInfo;

    private MazKeyOverlay(Activity a, Listener l) {
        act = a;
        listener = l;
        content = (ViewGroup) a.findViewById(android.R.id.content);
    }

    // ------------------------------------------------------------ entry
    private void start() {
        act.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        final String saved = MazKeyAuth.getSavedKey(act);
        if (saved != null && saved.length() > 0) {
            // a key that was verified before and has not run out is trusted right away (no waiting, no re-login on a slow network)
            final MazKeyAuth.KeyInfo cached = MazKeyAuth.getCachedInfo(act);
            if (cached != null) afterVerified(cached);
            MazKeyAuth.verify(act, saved, new MazKeyAuth.Callback() {
                @Override public void onSuccess(MazKeyAuth.KeyInfo info) {
                    if (cached == null) afterVerified(info);
                }
                @Override public void onError(String message) {
                    boolean net = message != null && (message.startsWith("Network") || message.startsWith("Server error"));
                    if (net && cached != null) return;           // keep going on a bad connection
                    if (cached != null) { MazKeyAuth.logout(act); hideChip(); if (listener != null) listener.onExpired(); }
                    if (autoCard) showCard(saved, message, ERR); else if (cached == null && listener != null) listener.onExpired();
                }
            });
        } else if (autoCard) {
            showCard("", "", MUTED);
        }
    }

    // ------------------------------------------------------------ card UI
    private void showCard(String prefill, String msg, int msgColor) {
        if (act.isFinishing()) return;
        closing = false;
        verified = null;
        hideChip();

        overlay = new FrameLayout(act);
        overlay.setBackgroundColor(0xE6000000);
        overlay.setClickable(true);          // swallow touches meant for the app underneath
        overlay.setFocusable(true);
        overlay.setAlpha(0f);

        ScrollView scroll = new ScrollView(act);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        overlay.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout holder = new FrameLayout(act);
        holder.setPadding(dp(20), dp(20), dp(20), dp(20));
        scroll.addView(holder, new ViewGroup.LayoutParams(-1, -1));

        card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(18), dp(14), dp(18), dp(16));
        cardBg = new GradientDrawable();
        cardBg.setColor(CARD);
        cardBg.setCornerRadius(dp(22));
        cardBg.setStroke(dp(2), RED_DIM);
        card.setBackground(cardBg);
        int maxW = dp(380);
        int screenW = act.getResources().getDisplayMetrics().widthPixels - dp(40);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(Math.min(maxW, screenW), -2);
        cp.gravity = Gravity.CENTER;
        holder.addView(card, cp);

        buildCardContent(card);

        TextView closeX = text("\u2715", 20, TEXT, true);
        closeX.setGravity(Gravity.CENTER);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(0xCC1A0A0A);
        cbg.setCornerRadius(dp(20));
        cbg.setStroke(dp(1), RED_DIM);
        closeX.setBackground(cbg);
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(dp(40), dp(40));
        xp.gravity = Gravity.TOP | Gravity.END;
        xp.topMargin = dp(24);
        xp.rightMargin = dp(24);
        closeX.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismissCard(); }
        });
        overlay.addView(closeX, xp);

        content.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        input.setText(prefill);
        input.setSelection(prefill.length());
        setStatus(msg, msgColor);
        playIntro();
    }

    private void buildCardContent(LinearLayout card) {
        // logo + glow
        FrameLayout logoWrap = new FrameLayout(act);
        card.addView(logoWrap, new LinearLayout.LayoutParams(dp(170), dp(170)));

        final View glow = new View(act);
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(dp(100));
        g.setColors(new int[]{0x99FF3B1F, 0x00000000});
        glow.setBackground(g);
        logoWrap.addView(glow, new FrameLayout.LayoutParams(-1, -1));

        int logoRes = act.getResources().getIdentifier("maz_logo", "drawable", act.getPackageName());
        View logoView;
        if (logoRes != 0) {
            ImageView iv = new ImageView(act);
            iv.setImageResource(logoRes);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logoView = iv;
        } else if (MazAssets.LOGO != null) {
            // injected into another app: logo comes embedded in libmazkey.so
            ImageView iv = new ImageView(act);
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeByteArray(
                    MazAssets.LOGO, 0, MazAssets.LOGO.length);
            iv.setImageBitmap(bm);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logoView = iv;
        } else {
            TextView tv = text("MAZ_MODZ", 28, RED, true);
            tv.setGravity(Gravity.CENTER);
            logoView = tv;
        }
        logoWrap.addView(logoView, new FrameLayout.LayoutParams(-1, -1));

        logoPulse = ObjectAnimator.ofPropertyValuesHolder(logoView,
                PropertyValuesHolder.ofFloat("scaleX", 1f, 1.05f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.05f));
        logoPulse.setDuration(1800);
        logoPulse.setRepeatMode(ValueAnimator.REVERSE);
        logoPulse.setRepeatCount(ValueAnimator.INFINITE);
        logoPulse.setInterpolator(new AccelerateDecelerateInterpolator());
        glowPulse = ObjectAnimator.ofFloat(glow, "alpha", 0.35f, 1f);
        glowPulse.setDuration(1800);
        glowPulse.setRepeatMode(ValueAnimator.REVERSE);
        glowPulse.setRepeatCount(ValueAnimator.INFINITE);

        TextView title = text("KEY LOGIN", 19, TEXT, true);
        title.setLetterSpacing(0.25f);
        title.setGravity(Gravity.CENTER);
        card.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = text("Enter your license key to continue", 12.5f, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = dp(4);
        sp.bottomMargin = dp(14);
        card.addView(sub, sp);

        // input row: [ text | paste icon ]
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable rowBg = new GradientDrawable();
        rowBg.setColor(0xFF1A0C0C);
        rowBg.setCornerRadius(dp(14));
        rowBg.setStroke(dp(1), RED_DIM);
        row.setBackground(rowBg);
        card.addView(row, new LinearLayout.LayoutParams(-1, dp(54)));

        input = new EditText(act);
        input.setHint("MAZ-XXXX-XXXX-XXXX");
        input.setHintTextColor(0xFF6B5A56);
        input.setTextColor(TEXT);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64), new InputFilter.AllCaps()});
        input.setBackground(null);
        input.setPadding(dp(14), 0, dp(6), 0);
        row.addView(input, new LinearLayout.LayoutParams(0, -1, 1f));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { if (verified == null && !busy) setStatus("", MUTED); }
        });

        ImageView paste = new ImageView(act);
        paste.setImageDrawable(MazIcons.paste(ORANGE));
        paste.setPadding(dp(13), dp(13), dp(13), dp(13));
        paste.setContentDescription("Paste");
        pressable(paste);
        paste.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pasteFromClipboard(); }
        });
        row.addView(paste, new LinearLayout.LayoutParams(dp(50), dp(50)));

        status = text("", 13, MUTED, true);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(-1, -2);
        stp.topMargin = dp(12);
        card.addView(status, stp);

        loginBtn = new LinearLayout(act);
        loginBtn.setGravity(Gravity.CENTER);
        GradientDrawable bb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{RED, ORANGE});
        bb.setCornerRadius(dp(14));
        loginBtn.setBackground(bb);
        loginBtn.setElevation(dp(6));
        loginText = text("LOGIN", 16, Color.WHITE, true);
        loginText.setLetterSpacing(0.2f);
        loginBtn.addView(loginText);
        pressable(loginBtn);
        loginBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { doLogin(); }
        });
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(-1, dp(52));
        lbp.topMargin = dp(10);
        card.addView(loginBtn, lbp);

        // timer (hidden until verified)
        timerBox = new LinearLayout(act);
        timerBox.setOrientation(LinearLayout.VERTICAL);
        timerBox.setGravity(Gravity.CENTER);
        timerBox.setVisibility(View.GONE);
        TextView tl = text("TIME LEFT", 11, MUTED, true);
        tl.setLetterSpacing(0.3f);
        timerValue = text("--", 22, ORANGE, true);
        timerValue.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        timerBox.addView(tl);
        timerBox.addView(timerValue);
        LinearLayout.LayoutParams tbp = new LinearLayout.LayoutParams(-1, -2);
        tbp.topMargin = dp(16);
        card.addView(timerBox, tbp);

        // divider
        View line = new View(act);
        line.setBackgroundColor(0xFF2A1414);
        LinearLayout.LayoutParams ln = new LinearLayout.LayoutParams(-1, dp(1));
        ln.topMargin = dp(18);
        card.addView(line, ln);

        // telegram + buy text + copyright, all inside the card
        ImageView tg = new ImageView(act);
        tg.setImageDrawable(MazIcons.telegram());
        tg.setContentDescription("Telegram");
        pressable(tg);
        tg.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTelegram(); }
        });
        LinearLayout.LayoutParams tgp = new LinearLayout.LayoutParams(dp(48), dp(48));
        tgp.topMargin = dp(16);
        card.addView(tg, tgp);

        TextView buy = text("Don't have a key? Buy one from Telegram", 13, MUTED, false);
        buy.setGravity(Gravity.CENTER);
        buy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openTelegram(); }
        });
        LinearLayout.LayoutParams byp = new LinearLayout.LayoutParams(-1, -2);
        byp.topMargin = dp(8);
        card.addView(buy, byp);

        TextView copy = text("© MAZ_MODZ", 11, 0xFF6B5A56, false);
        copy.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cop = new LinearLayout.LayoutParams(-1, -2);
        cop.topMargin = dp(4);
        card.addView(copy, cop);
    }

    private void playIntro() {
        overlay.animate().alpha(1f).setDuration(250).start();
        card.setScaleX(0.85f);
        card.setScaleY(0.85f);
        card.setTranslationY(dp(40));
        card.animate().scaleX(1f).scaleY(1f).translationY(0).setDuration(550)
                .setInterpolator(new OvershootInterpolator(1.2f)).start();
        logoPulse.start();
        glowPulse.start();
        borderAnim = ValueAnimator.ofObject(new ArgbEvaluator(), RED_DIM, RED_HOT);
        borderAnim.setDuration(1400);
        borderAnim.setRepeatMode(ValueAnimator.REVERSE);
        borderAnim.setRepeatCount(ValueAnimator.INFINITE);
        borderAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                cardBg.setStroke(dp(2), (Integer) a.getAnimatedValue());
            }
        });
        borderAnim.start();
    }

    private void shake(View v) {
        ObjectAnimator.ofFloat(v, "translationX", 0, -dp(10), dp(10), -dp(8), dp(8), -dp(4), dp(4), 0)
                .setDuration(420).start();
    }

    private void pressable(View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View view, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        view.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                        break;
                }
                return false;
            }
        });
    }

    // ------------------------------------------------------------ login flow
    private void doLogin() {
        if (busy || verified != null || closing) return;
        String key = input.getText().toString().trim();
        if (key.length() == 0) {
            setStatus("Enter your key first", ERR);
            shake(card);
            return;
        }
        setBusy(true);
        setStatus("Verifying key...", ORANGE);
        MazKeyAuth.verify(act, key, new MazKeyAuth.Callback() {
            @Override public void onSuccess(MazKeyAuth.KeyInfo info) {
                if (overlay == null) return;
                setBusy(false);
                verified = info;
                input.setEnabled(false);
                loginText.setText("VERIFIED");
                setStatus("✔  Verified by " + MazKeyAuth.VERIFIED_BY, OK);
                status.setScaleX(0.6f);
                status.setScaleY(0.6f);
                status.animate().scaleX(1f).scaleY(1f).setDuration(450)
                        .setInterpolator(new OvershootInterpolator(2f)).start();
                timerBox.setVisibility(View.VISIBLE);
                timerBox.setAlpha(0f);
                timerBox.animate().alpha(1f).setDuration(500).start();
                cardTick.run();
                handler.postDelayed(new Runnable() {
                    @Override public void run() { closeCard(); }
                }, CLOSE_DELAY_MS);
            }
            @Override public void onError(String message) {
                if (overlay == null) return;
                setBusy(false);
                setStatus(message, ERR);
                shake(card);
            }
        });
    }

    private final Runnable cardTick = new Runnable() {
        @Override public void run() {
            if (verified == null || overlay == null) return;
            timerValue.setText(formatLeft(verified.millisLeft()));
            handler.postDelayed(this, 1000);
        }
    };

    /** Card fades away, the app underneath is revealed, the badge appears. */
    private void closeCard() {
        if (overlay == null || verified == null || closing) return;
        closing = true;
        final MazKeyAuth.KeyInfo info = verified;
        handler.removeCallbacks(cardTick);
        card.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).translationY(-dp(30)).setDuration(380).start();
        overlay.animate().alpha(0f).setStartDelay(150).setDuration(380).withEndAction(new Runnable() {
            @Override public void run() {
                removeCard();
                afterVerified(info);
            }
        }).start();
    }

    private void dismissCard() {
        if (overlay == null || closing) return;
        closing = true;
        handler.removeCallbacks(cardTick);
        overlay.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
            @Override public void run() {
                removeCard();
                closing = false;
                if (listener != null) listener.onCancelled();
            }
        }).start();
    }

    private void removeCard() {
        if (borderAnim != null) borderAnim.cancel();
        if (logoPulse != null) logoPulse.cancel();
        if (glowPulse != null) glowPulse.cancel();
        if (overlay != null) content.removeView(overlay);
        overlay = null;
    }

    private void afterVerified(MazKeyAuth.KeyInfo info) {
        showChip(info);
        if (listener != null) listener.onVerified(info);
    }

    // ------------------------------------------------------------ bottom badge
    private void showChip(MazKeyAuth.KeyInfo info) {
        hideChip();
        chipInfo = info;
        chip = text("", 13, ORANGE, true);
        chip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6120707);
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), RED_HOT);
        chip.setBackground(bg);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.topMargin = dp(36);
        lp.leftMargin = dp(14);
        content.addView(chip, lp);
        chip.setAlpha(0f);
        chip.setTranslationY(-dp(20));
        chip.animate().alpha(1f).translationY(0).setDuration(450).start();
        chipTick.run();
    }

    private void hideChip() {
        handler.removeCallbacks(chipTick);
        if (chip != null) content.removeView(chip);
        chip = null;
        chipInfo = null;
    }

    private final Runnable chipTick = new Runnable() {
        @Override public void run() {
            if (chip == null || chipInfo == null || act.isFinishing()) return;
            long left = chipInfo.millisLeft();
            if (left <= 0) {
                MazKeyAuth.logout(act);
                hideChip();
                showCard("", "This key has expired.", ERR);
                if (listener != null) listener.onExpired();
                return;
            }
            chip.setText("TIME LEFT  " + formatLeft(left));
            handler.postDelayed(this, 1000);
        }
    };

    // ------------------------------------------------------------ helpers
    /** e.g. "02d 05h 41m 09s" - public so your app can show the same text elsewhere. */
    public static String formatLeft(long ms) {
        long s = ms / 1000;
        long d = s / 86400; s %= 86400;
        long h = s / 3600;  s %= 3600;
        long m = s / 60;    s %= 60;
        if (d > 0) return String.format(Locale.US, "%02dd %02dh %02dm %02ds", d, h, m, s);
        return String.format(Locale.US, "%02dh %02dm %02ds", h, m, s);
    }

    private void setBusy(boolean b) {
        busy = b;
        loginBtn.setEnabled(!b);
        loginBtn.setAlpha(b ? 0.65f : 1f);
        loginText.setText(b ? "VERIFYING..." : "LOGIN");
    }

    private void setStatus(String msg, int color) {
        status.setText(msg);
        status.setTextColor(color);
    }

    private void pasteFromClipboard() {
        if (verified != null) return;
        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            ClipData.Item item = cm.getPrimaryClip().getItemAt(0);
            CharSequence t = item == null ? null : item.coerceToText(act);
            if (t != null && t.toString().trim().length() > 0) {
                input.setText(t.toString().trim().toUpperCase(Locale.US));
                input.setSelection(input.getText().length());
                return;
            }
        }
        Toast.makeText(act, "Clipboard is empty", Toast.LENGTH_SHORT).show();
    }

    private void openTelegram() {
        try {
            act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(MazKeyAuth.TELEGRAM_URL)));
        } catch (Exception e) {
            Toast.makeText(act, "Could not open Telegram", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private int dp(float v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }
}
