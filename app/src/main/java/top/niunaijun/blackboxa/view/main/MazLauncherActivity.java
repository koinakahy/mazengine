package top.niunaijun.blackboxa.view.main;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Html;
import android.widget.ScrollView;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.maz.keyauth.MazAssets;
import com.maz.keyauth.MazKeyAuth;
import com.maz.keyauth.MazKeyOverlay;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.env.BEnvironment;
import top.niunaijun.blackbox.entity.pm.InstallResult;

/** MAZ Carrom launcher: key login, then runs Carrom inside the virtual space with the MAZ libs. */
public class MazLauncherActivity extends Activity {
    private static final String REAL_PKG = "com.miniclip.carrom";
    private static final String PLAY_URL = "https://play.google.com/store/apps/details?id=" + REAL_PKG;
    private static final String RELEASE_API = "https://api.github.com/repos/koinakahy/Pichkari-wabaa/releases/tags/Carrom";
    private static final int USER = 0;
    private static final String EIGHT_PKG = "com.miniclip.eightballpool";
    private String expectSha = null;
    private String assetId = "";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status;
    private ProgressBar bar;
    private volatile boolean verified = false;
    private volatile boolean busy = false;

    private TextView[] stats = new TextView[2];
    private View[] dots = new View[2];
    private SlideButton[] slides = new SlideButton[2];
    private MazKeyOverlay keys;
    private int pendingGame = -1;
    private View gate;

    private File marker() { return new File(getFilesDir(), "maz_ok"); }
    private void setMarker(boolean on) {
        try { if (on) marker().createNewFile(); else marker().delete(); } catch (Exception ignored) {}
    }

    private GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(r));
        return g;
    }
    /** glass card with a thin fire border */
    private GradientDrawable glass(int r) {
        GradientDrawable g = round(0xB3200906, r);
        g.setStroke(dp(1), 0x66FF5A1F);
        return g;
    }

    /** drag the thumb to the end to launch */
    private final class SlideButton extends FrameLayout {
        private final View thumb;
        private final TextView label;
        private Runnable onDone;
        private float downX, startTx;
        private boolean on = true;
        SlideButton(android.content.Context c) {
            super(c);
            GradientDrawable tr = round(0x44FF4D1A, 30);
            tr.setStroke(dp(1), 0x88FF7A18);
            setBackground(tr);
            label = new TextView(c);
            label.setText("Slide to launch  \u203a\u203a\u203a");
            label.setTextColor(0xFFFFD9C7); label.setTextSize(15);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setGravity(Gravity.CENTER);
            addView(label, new FrameLayout.LayoutParams(-1, -1));
            thumb = new TextView(c);
            ((TextView) thumb).setText("\u279C");
            ((TextView) thumb).setTextColor(Color.WHITE);
            ((TextView) thumb).setTextSize(22);
            ((TextView) thumb).setGravity(Gravity.CENTER);
            GradientDrawable th = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFFB000, 0xFFFF3B1F, 0xFFB3120C});
            th.setShape(GradientDrawable.OVAL);
            thumb.setBackground(th);
            FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(dp(52), dp(52));
            tp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
            tp.leftMargin = dp(4);
            addView(thumb, tp);
            thumb.setOnTouchListener((v, e) -> {
                if (!on) return true;
                float max = getWidth() - dp(60);
                switch (e.getAction()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); startTx = thumb.getTranslationX();
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        float tx = Math.max(0, Math.min(max, startTx + e.getRawX() - downX));
                        thumb.setTranslationX(tx);
                        label.setAlpha(1f - tx / max);
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        boolean done = thumb.getTranslationX() > max * 0.8f;
                        thumb.animate().translationX(0).setDuration(220).start();
                        label.animate().alpha(1f).setDuration(220).start();
                        if (done && onDone != null) onDone.run();
                        return true;
                }
                return false;
            });
        }
        void setOnDone(Runnable r) { onDone = r; }
        void enable(boolean e) { on = e; setAlpha(e ? 1f : 0.5f); }
    }

    private View gameCard(final int idx, String name, String pkg, String sub) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(glass(24));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView gi = new ImageView(this);
        boolean set = false;
        try { gi.setImageDrawable(getPackageManager().getApplicationIcon(pkg)); set = true; } catch (Exception ignored) {}
        if (!set) { Bitmap bm = asset(idx == 1 ? "ball8.png" : "maz_logo.jpg"); if (bm != null) gi.setImageBitmap(bm); }
        row.addView(gi, new LinearLayout.LayoutParams(dp(66), dp(66)));
        LinearLayout nc = new LinearLayout(this);
        nc.setOrientation(LinearLayout.VERTICAL);
        nc.setPadding(dp(14), 0, 0, 0);
        nc.addView(tv(name, 21, Color.WHITE, true));
        LinearLayout sr = new LinearLayout(this);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        dots[idx] = new View(this);
        sr.addView(dots[idx], new LinearLayout.LayoutParams(dp(9), dp(9)));
        stats[idx] = tv("", 15, 0xFFE8D2C8, false);
        stats[idx].setPadding(dp(8), 0, 0, 0);
        sr.addView(stats[idx]);
        nc.addView(sr);
        nc.addView(tv(sub, 12, 0xFF9A8A85, false));
        row.addView(nc, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row);
        if (idx == 0) {
            status = tv("", 13, 0xFFB9A39A, false);
            status.setPadding(0, dp(12), 0, 0);
            card.addView(status);
            bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            bar.setVisibility(View.GONE);
            LinearLayout.LayoutParams bpr = new LinearLayout.LayoutParams(-1, dp(6));
            bpr.topMargin = dp(8);
            card.addView(bar, bpr);
        }
        slides[idx] = new SlideButton(this);
        slides[idx].setOnDone(() -> onLaunch(idx));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(60));
        lp.topMargin = dp(16);
        card.addView(slides[idx], lp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = dp(18);
        card.setLayoutParams(cp);
        return card;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        byte[] logo = null;
        try (InputStream in = getAssets().open("maz_logo.jpg")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            copy(in, bo);
            logo = bo.toByteArray();
        } catch (Exception ignored) {}
        MazAssets.LOGO = logo;
        setMarker(false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF050101);
        root.addView(new FireView(this), new FrameLayout.LayoutParams(-1, -1));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(78), dp(18), dp(120));
        sv.addView(col, new ViewGroup.LayoutParams(-1, -2));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        if (logo != null) iv.setImageBitmap(BitmapFactory.decodeByteArray(logo, 0, logo.length));
        head.addView(iv, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.setPadding(dp(12), 0, 0, 0);
        TextView title = new TextView(this);
        title.setText(Html.fromHtml("MAZ<font color='#FF7A18'>.MODZ</font>"));
        title.setTextColor(Color.WHITE); title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        tc.addView(title);
        tc.addView(tv("Engine v1.0.0", 14, 0xFFB9A39A, false));
        head.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(head);

        LinearLayout ban = new LinearLayout(this);
        ban.setOrientation(LinearLayout.VERTICAL);
        ban.setPadding(dp(22), dp(24), dp(22), dp(24));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF2A0606, 0xFF8A1608, 0xFFFF6A00});
        bg.setCornerRadius(dp(24));
        ban.setBackground(bg);
        ban.addView(tv("Play like a pro", 26, Color.WHITE, true));
        ban.addView(tv("Pocket effects, menus and more", 14, 0xFFFFE2D6, false));
        LinearLayout.LayoutParams bpp = new LinearLayout.LayoutParams(-1, -2);
        bpp.topMargin = dp(18);
        col.addView(ban, bpp);

        col.addView(gameCard(0, "Carrom Pool", REAL_PKG, "Runs in MAZ space with the mod menu"));
        col.addView(gameCard(1, "8 Ball Pool", EIGHT_PKG, "Pool game"));

        pages = new View[]{sv, buildKeyPage(), buildSellerPage(), buildMorePage()};
        for (View pg : pages) root.addView(pg, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable nb = round(0xE61A0805, 36);
        nb.setStroke(dp(1), 0x66FF5A1F);
        nav.setBackground(nb);
        String[] names = {"Home", "Key", "Seller", "More"};
        String[] glyph = {"\u2302", "\u26BF", "\u263A", "\u22EF"};
        navItems = new TextView[4];
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(glyph[i] + "\n" + names[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(12);
            t.setPadding(dp(8), dp(6), dp(8), dp(6));
            t.setOnClickListener(v -> showPage(idx));
            navItems[i] = t;
            nav.addView(t, new LinearLayout.LayoutParams(dp(78), -2));
        }
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-2, -2);
        np.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        np.bottomMargin = dp(18);
        root.addView(nav, np);
        showPage(0);
        ui.post(tickKey);

        // the app stays locked until the overlay permission is given
        gate = buildGate(logo);
        root.addView(gate, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        refreshStatus();

        keys = MazKeyOverlay.create(this, new MazKeyOverlay.Listener() {
            @Override public void onVerified(MazKeyAuth.KeyInfo info) {
                verified = true;
                setMarker(true);
                if (pendingGame >= 0) { int g = pendingGame; pendingGame = -1; onLaunch(g); }
            }
            @Override public void onExpired() {
                verified = false;
                setMarker(false);
                pendingGame = -1;
            }
            @Override public void onCancelled() { pendingGame = -1; }
        });
    }

    private View buildGate(byte[] logo) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setGravity(Gravity.CENTER);
        g.setBackgroundColor(0xFF080202);
        g.setPadding(dp(28), dp(28), dp(28), dp(28));
        ImageView iv = new ImageView(this);
        if (logo != null) iv.setImageBitmap(BitmapFactory.decodeByteArray(logo, 0, logo.length));
        g.addView(iv, new LinearLayout.LayoutParams(dp(120), dp(120)));
        TextView t = tv("Permission needed", 24, Color.WHITE, true);
        t.setPadding(0, dp(14), 0, dp(8));
        g.addView(t);
        TextView d = tv("MAZ MODZ needs \"Display over other apps\" to show the mod menu on top of the game. The app stays locked until you allow it.", 14, 0xFFC9B3A8, false);
        d.setGravity(Gravity.CENTER);
        g.addView(d);
        Button bt = redBtn("Grant permission");
        bt.setOnClickListener(v -> openOverlaySettings());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(240), dp(52));
        bp.topMargin = dp(22);
        g.addView(bt, bp);
        g.setClickable(true);
        return g;
    }

    @Override protected void onResume() { super.onResume(); if (gate != null) refreshStatus(); }

    private void refreshStatus() {
        if (gate != null) gate.setVisibility(canOverlay() ? View.GONE : View.VISIBLE);
        String[] pk = {REAL_PKG, EIGHT_PKG};
        for (int i = 0; i < 2; i++) {
            String v = null;
            try { v = getPackageManager().getPackageInfo(pk[i], 0).versionName; } catch (Exception ignored) {}
            boolean ok = v != null;
            if (stats[i] != null) stats[i].setText(ok ? "Installed \u00b7 " + v : "Not installed");
            if (dots[i] != null) dots[i].setBackground(round(ok ? 0xFFFF7A18 : 0xFF777777, 5));
        }
        if (!busy && status != null) status.setText(carromInstalled() ? "Ready" : "Install Carrom Pool from the Play Store first");
    }

    private View[] pages;
    private TextView[] navItems;
    private TextView keyTimer, keyState;
    private TextView gmsStat;

    private void showPage(int i) {
        for (int k = 0; k < pages.length; k++) {
            pages[k].setVisibility(k == i ? View.VISIBLE : View.GONE);
            navItems[k].setTextColor(k == i ? 0xFFFF3B1F : 0xFF8A7A75);
            navItems[k].setBackground(k == i ? round(0xFF3A0E0A, 26) : null);
        }
    }

    private final Runnable tickKey = new Runnable() {
        @Override public void run() {
            if (keyTimer != null && keys != null) {
                long ms = keys.millisLeft();
                if (ms > 0) {
                    keyTimer.setText(MazKeyOverlay.formatLeft(ms));
                    keyState.setText("Key active");
                } else {
                    keyTimer.setText("--");
                    keyState.setText("No active key. Tap Launch to log in.");
                }
            }
            ui.postDelayed(this, 1000);
        }
    };

    private LinearLayout pageBase(String heading) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(78), dp(18), dp(120));
        TextView h = new TextView(this);
        h.setText(heading);
        h.setTextColor(Color.WHITE); h.setTextSize(26); h.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(h);
        return col;
    }
    private ScrollView wrap(LinearLayout col) {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackgroundColor(0);
        sv.addView(col, new ViewGroup.LayoutParams(-1, -2));
        return sv;
    }
    private LinearLayout cardBox() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(20), dp(20), dp(20));
        c.setBackground(glass(24));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        c.setLayoutParams(lp);
        return c;
    }
    private TextView tv(String t, int size, int color, boolean bold) {
        TextView x = new TextView(this);
        x.setText(t); x.setTextSize(size); x.setTextColor(color);
        if (bold) x.setTypeface(Typeface.DEFAULT_BOLD);
        return x;
    }
    private Bitmap asset(String n) {
        try (InputStream in = getAssets().open(n)) { return BitmapFactory.decodeStream(in); } catch (Exception e) { return null; }
    }
    private Button redBtn(String t) {
        Button b = new Button(this);
        b.setText(t); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(round(0xFFB3120C, 22));
        return b;
    }
    private void open(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { say("Could not open link"); }
    }

    private View buildKeyPage() {
        LinearLayout col = pageBase("Key");
        LinearLayout c = cardBox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView vip = tv("VIP MEMBERSHIP", 22, 0xFFFFC94D, true);
        vip.setLetterSpacing(0.15f);
        c.addView(vip);
        keyState = tv("No active key", 13, 0xFF9A8A85, false);
        keyState.setPadding(0, dp(6), 0, dp(14));
        c.addView(keyState);
        keyTimer = tv("--", 30, 0xFFFF7A18, true);
        keyTimer.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        c.addView(keyTimer);
        TextView sold = tv("Sold to you by @mazmodz", 14, 0xFFF2E9E4, false);
        sold.setPadding(0, dp(18), 0, 0);
        c.addView(sold);
        col.addView(c);
        return wrap(col);
    }

    private View buildSellerPage() {
        LinearLayout col = pageBox("Seller");
        return wrap(col);
    }
    private LinearLayout pageBox(String heading) {
        LinearLayout col = pageBase(heading);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setBackground(glass(24));
        ImageView lg = new ImageView(this);
        if (MazAssets.LOGO != null) lg.setImageBitmap(BitmapFactory.decodeByteArray(MazAssets.LOGO, 0, MazAssets.LOGO.length));
        row.addView(lg, new LinearLayout.LayoutParams(dp(56), dp(56)));
        View sp = new View(this);
        row.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(tv("MAZ MODZ", 20, Color.WHITE, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        col.addView(row, lp);
        row.setOnClickListener(v -> showSellerDialog());
        return col;
    }

    private void contactRow(LinearLayout parent, String icon, String text, String url) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(this);
        ic.setImageBitmap(asset(icon));
        r.addView(ic, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView t = tv(text, 16, Color.WHITE, false);
        t.setPadding(dp(12), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        Button b = redBtn("Open");
        b.setOnClickListener(v -> open(url));
        r.addView(b, new LinearLayout.LayoutParams(dp(84), dp(42)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(18);
        parent.addView(r, lp);
    }

    private void showSellerDialog() {
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        FrameLayout fl = new FrameLayout(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(22), dp(26), dp(22), dp(24));
        c.setBackground(glass(24));
        ImageView lg = new ImageView(this);
        if (MazAssets.LOGO != null) lg.setImageBitmap(BitmapFactory.decodeByteArray(MazAssets.LOGO, 0, MazAssets.LOGO.length));
        c.addView(lg, new LinearLayout.LayoutParams(dp(110), dp(110)));
        TextView nm = tv("MAZ MODZ", 22, Color.WHITE, true);
        nm.setPadding(0, dp(8), 0, dp(4));
        c.addView(nm);
        contactRow(c, "ic_telegram.png", "@gojo308", "https://t.me/gojo308");
        contactRow(c, "ic_whatsapp.png", "+91 7275800939", "https://wa.me/917275800939");
        fl.addView(c, new FrameLayout.LayoutParams(dp(320), -2));
        TextView x = tv("\u2715", 20, Color.WHITE, true);
        x.setGravity(Gravity.CENTER);
        x.setBackground(round(0xFF2A1210, 20));
        x.setOnClickListener(v -> dlg.dismiss());
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(dp(40), dp(40));
        xp.gravity = Gravity.TOP | Gravity.END;
        xp.topMargin = dp(10); xp.rightMargin = dp(10);
        fl.addView(x, xp);
        dlg.setContentView(fl);
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dlg.show();
    }

    private View buildMorePage() {
        LinearLayout col = pageBase("More");
        LinearLayout c = cardBox();
        TextView t = tv("Telegram channel", 18, Color.WHITE, true);
        c.addView(t);
        TextView l = tv("t.me/mazmodz", 14, 0xFF9A8A85, false);
        l.setPadding(0, dp(4), 0, dp(12));
        c.addView(l);
        Button join = redBtn("Join");
        join.setOnClickListener(v -> open("https://t.me/mazmodz"));
        c.addView(join, new LinearLayout.LayoutParams(-1, dp(48)));
        col.addView(c);

        LinearLayout g = cardBox();
        g.addView(tv("Google services", 18, Color.WHITE, true));
        TextView gd = tv("Lets you sign in with Google inside the game.", 14, 0xFF9A8A85, false);
        gd.setPadding(0, dp(4), 0, dp(8));
        g.addView(gd);
        gmsStat = tv("", 13, 0xFFFF7A18, false);
        gmsStat.setPadding(0, 0, 0, dp(10));
        g.addView(gmsStat);
        Button gb = redBtn("Install Google services");
        gb.setOnClickListener(v -> installGms());
        g.addView(gb, new LinearLayout.LayoutParams(-1, dp(48)));
        Button gs = redBtn("Open Google settings (sign in)");
        gs.setOnClickListener(v -> {
            try {
                if (!BlackBoxCore.get().isInstalled("com.google.android.gms", USER)) { gmsStat.setText("Install Google services first"); return; }
                if (!BlackBoxCore.get().launchApk("com.google.android.gms", USER)) gmsStat.setText("Could not open Google settings");
            } catch (Throwable ex) { gmsStat.setText("Error: " + ex.getMessage()); }
        });
        LinearLayout.LayoutParams gsp = new LinearLayout.LayoutParams(-1, dp(48));
        gsp.topMargin = dp(10);
        g.addView(gs, gsp);
        col.addView(g);
        return wrap(col);
    }

    // microG (open source Google services) installed into the virtual space; credit: WhySoXlox
    private static final String[][] MICROG = {
        {"https://github.com/microg/GmsCore/releases/download/v0.3.18.252432/com.google.android.gms-252432036.apk", "com.google.android.gms", "108520063", "1094fa60ace2367ac52bd08d1bd4f33fa8144ba930e355121b28234b8ebbf382"},
        {"https://github.com/microg/GsfProxy/releases/download/v0.1.0/GsfProxy.apk", "com.google.android.gsf", "21872", "86891b174301f06a1c84187b545a0a2a57044c6b768f3e84e865908743349692"},
        {"https://github.com/microg/GmsCore/releases/download/v0.3.18.252432/com.android.vending-84022636.apk", "com.android.vending", "4212484", "3f1bde2f72bca746fbb53b61a32c2a85fcb026f886ee96d6fe9a05de9a6c6d5b"},
    };

    private void installGms() {
        gmsStat.setText("Installing... please wait");
        new Thread(() -> {
            String msg;
            try {
                for (int i = 0; i < MICROG.length; i++) {
                    String[] m = MICROG[i];
                    final int n = i + 1;
                    ui.post(() -> gmsStat.setText("Downloading Google services " + n + "/3..."));
                    File f = new File(getCacheDir(), "microg-" + m[1] + ".apk");
                    boolean good = f.exists() && f.length() == Long.parseLong(m[2]) && m[3].equalsIgnoreCase(sha256(f));
                    if (!good) {
                        expectSha = null;           // hash is checked right below
                        download(m[0], f);
                        if (f.length() != Long.parseLong(m[2]) || !m[3].equalsIgnoreCase(sha256(f))) {
                            f.delete();
                            throw new Exception("download corrupt, try again");
                        }
                    }
                    ui.post(() -> gmsStat.setText("Installing " + n + "/3..."));
                    if (BlackBoxCore.get().isInstalled(m[1], USER)) BlackBoxCore.get().uninstallPackageAsUser(m[1], USER);
                    InstallResult r = BlackBoxCore.get().installPackageAsUser(f, USER);
                    if (!r.success) throw new Exception(m[1] + ": " + r.msg);
                }
                msg = "microG installed. Now tap Open Google settings, sign in to your Google account and turn on device registration, then restart the game.";
            } catch (Throwable t) { msg = "Failed: " + t.getMessage(); }
            final String mm = msg;
            ui.post(() -> gmsStat.setText(mm));
        }).start();
    }

    private static String sha256(File f) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            try (InputStream in = new java.io.FileInputStream(f)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            StringBuilder hx = new StringBuilder();
            for (byte x : md.digest()) hx.append(String.format("%02x", x));
            return hx.toString();
        } catch (Exception e) { return null; }
    }

    private boolean canOverlay() { return android.provider.Settings.canDrawOverlays(this); }
    private void openOverlaySettings() {
        Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
        startActivity(i);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private void say(String s) { ui.post(() -> status.setText(s)); }
    private void prog(int v) { ui.post(() -> { bar.setVisibility(View.VISIBLE); bar.setProgress(v); }); }

    private boolean carromInstalled() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(REAL_PKG, 0);
            return pi != null;
        } catch (Exception e) { return false; }
    }

    private void storeDialog(String name, String pkg) {
        new AlertDialog.Builder(this)
            .setTitle(name + " not found")
            .setMessage("Please download " + name + " from the Play Store first, then come back and launch.")
            .setPositiveButton("Open Play Store", (d, w) -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))); }
                catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg))); }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void onLaunch(int game) {
        if (busy) return;
        if (!canOverlay()) { refreshStatus(); return; }
        if (!verified) { pendingGame = game; keys.showLogin(); return; }
        if (game == 1) {
            Intent li = getPackageManager().getLaunchIntentForPackage(EIGHT_PKG);
            if (li == null) { storeDialog("8 Ball Pool", EIGHT_PKG); return; }
            li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(li);
            return;
        }
        if (!carromInstalled()) { storeDialog("Carrom Pool", REAL_PKG); return; }
        busy = true;
        slides[0].enable(false);
        new Thread(() -> {
            try {
                final String pkg = prepareAndInstall();
                setMarker(true);
                say("Starting Carrom...");
                // a leftover game process from the last run makes the next launch hang on the splash: clear it first
                try {
                    BlackBoxCore.get().stopPackage(pkg, USER);
                    Thread.sleep(900);
                } catch (Throwable ignored) {}
                ui.post(() -> {
                    try {
                        boolean ok = BlackBoxCore.get().launchApk(pkg, USER);
                        if (!ok) say("Could not start Carrom. Try again.");
                        else { bar.setVisibility(View.GONE); say("Ready"); }
                    } catch (Throwable t) { say("Launch error: " + t); }
                });
            } catch (Throwable t) {
                say("Error: " + t.getMessage()); Log.e("MazLauncher", "fail", t);
            } finally {
                busy = false;
                ui.post(() -> slides[0].enable(true));
            }
        }).start();
    }

    /** copies the freshly built mod libs (built from the carrom source in this repo) into the virtual Carrom */
    private void applyLibs(String pkg) {
        try {
            File libDir = BEnvironment.getAppLibDir(pkg);
            libDir.mkdirs();
            String[] names = getAssets().list("libs");
            if (names == null) return;
            for (String n : names) {
                if (!n.endsWith(".so")) continue;
                try (InputStream in = getAssets().open("libs/" + n); OutputStream os = new FileOutputStream(new File(libDir, n))) {
                    copy(in, os);
                }
            }
        } catch (Throwable t) { Log.e("MazLauncher", "applyLibs", t); }
    }

    // ---- payload: downloaded once from the GitHub release, then reused ----
    private String prepareAndInstall() throws Exception {
        File dir = new File(getFilesDir(), "payload");
        dir.mkdirs();
        File apk = new File(dir, "carrom.apk");
        File extra = new File(dir, "extra");
        SharedPreferences sp = getSharedPreferences("maz", MODE_PRIVATE);
        String known = sp.getString("pkg", null);
        String url = null;
        try { url = findAssetUrl(); } catch (Exception e) { if (known == null) throw e; }
        boolean fresh = url != null && !assetId.equals(sp.getString("asset", ""));
        if (known != null && !fresh && !apk.exists() && BlackBoxCore.get().isInstalled(known, USER)) {
            applyLibs(known);
            return known;
        }
        if (fresh) { apk.delete(); }

        if (!apk.exists()) {
            if (url == null) throw new Exception("No internet / release not reachable");
            say("Downloading Carrom files...");
            File dl = new File(dir, "download.tmp");
            download(url, dl);
            say("Preparing...");
            deleteRec(extra);
            extra.mkdirs();
            if (isZip(dl)) {
                File best = null;
                try (ZipFile zf = new ZipFile(dl)) {
                    Enumeration<? extends ZipEntry> en = zf.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (e.isDirectory()) continue;
                        String name = new File(e.getName()).getName();
                        String low = name.toLowerCase();
                        File out = null;
                        if (low.endsWith(".apk")) out = new File(dir, "cand_" + name);
                        
                        if (out == null) continue;
                        try (InputStream in = zf.getInputStream(e); OutputStream os = new FileOutputStream(out)) {
                            copy(in, os);
                        }
                        if (low.endsWith(".apk") && (best == null || out.length() > best.length())) best = out;
                    }
                }
                if (best == null) { dl.delete(); throw new Exception("No APK found inside the downloaded zip"); }
                if (!best.renameTo(apk)) throw new Exception("Could not store APK");
                File[] all = dir.listFiles();
                if (all != null) for (File f : all) if (f.getName().startsWith("cand_")) f.delete();
                dl.delete();
            } else {
                if (!dl.renameTo(apk)) throw new Exception("Could not store APK");
            }
            sp.edit().putBoolean("needInstall", true).apply();
        }

        PackageInfo pi = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        if (pi == null) { apk.delete(); throw new Exception("Downloaded APK is invalid, tap Launch again"); }
        String pkg = pi.packageName;

        boolean installed = BlackBoxCore.get().isInstalled(pkg, USER);
        if (!installed || sp.getBoolean("needInstall", false)) {
            say("Installing into MAZ space...");
            if (installed) BlackBoxCore.get().uninstallPackageAsUser(pkg, USER);
            InstallResult r = BlackBoxCore.get().installPackageAsUser(apk, USER);
            if (!r.success) throw new Exception("Install failed: " + r.msg);
            sp.edit().putBoolean("needInstall", false).apply();
        }

        sp.edit().putString("pkg", pkg).putString("asset", assetId).apply();
        applyLibs(pkg);
        apk.delete();   // the virtual space keeps its own copy: don't store the game twice
        return pkg;
    }

    private String findAssetUrl() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(RELEASE_API).openConnection();
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "MazCarrom");
        c.setConnectTimeout(15000); c.setReadTimeout(20000);
        if (c.getResponseCode() != 200) throw new Exception("Release not reachable (" + c.getResponseCode() + ")");
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) { copy(in, bo); }
        JSONArray assets = new JSONObject(bo.toString("UTF-8")).getJSONArray("assets");
        JSONObject pick = null, zipA = null, anyA = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            String n = a.getString("name").toLowerCase();
            if (n.endsWith(".apk")) { pick = a; break; }
            if (n.endsWith(".zip") && zipA == null && !n.startsWith("source")) zipA = a;
            if (anyA == null) anyA = a;
        }
        if (pick == null) pick = zipA != null ? zipA : anyA;
        if (pick != null) {
            assetId = pick.optString("id") + ":" + pick.optString("updated_at") + ":" + pick.optString("size");
            String dg = pick.optString("digest", "");
            expectSha = dg.startsWith("sha256:") ? dg.substring(7) : null;
            return pick.getString("browser_download_url");
        }
        throw new Exception("No file found in the Carrom release");
    }

    private void download(String url, File out) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "MazCarrom");
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        if (c.getResponseCode() != 200) throw new Exception("Download failed (" + c.getResponseCode() + ")");
        long total = c.getContentLengthLong();
        long got = 0; int last = -1;
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n); md.update(buf, 0, n); got += n;
                if (total > 0) {
                    int pc = (int) (got * 100 / total);
                    if (pc != last) { last = pc; prog(pc); say("Downloading... " + pc + "%"); }
                }
            }
        }
        StringBuilder hx = new StringBuilder();
        for (byte x : md.digest()) hx.append(String.format("%02x", x));
        if (expectSha != null && !hx.toString().equalsIgnoreCase(expectSha)) { out.delete(); throw new Exception("Downloaded file does not match (sha256)"); }
    }

    private static boolean isZip(File f) throws Exception {
        try (InputStream in = new java.io.FileInputStream(f)) { if (!(in.read() == 'P' && in.read() == 'K')) return false; }
        // an APK is a zip too: only treat it as a wrapper zip when it has no AndroidManifest.xml
        try (ZipFile zf = new ZipFile(f)) { return zf.getEntry("AndroidManifest.xml") == null; }
    }
    private static void copy(InputStream in, OutputStream os) throws Exception {
        byte[] buf = new byte[65536]; int n;
        while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
    }
    private static void deleteRec(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File c : k) deleteRec(c);
        f.delete();
    }
}
