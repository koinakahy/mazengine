package com.maz.keyauth;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * MAZ_MODZ key system core. Talks to Firebase Realtime Database over REST.
 *
 * Database layout (matches your rules):
 *   keys/<KEY>/activatedAt : long (ms)   - written once, server timestamp
 *   keys/<KEY>/days        : number
 *   keys/<KEY>/maxDevices  : number (1..5)
 *   keys/<KEY>/devices/s1..s5 : 32 char device id
 *   keys/<KEY>/banned/<deviceId> : true  - set by the admin panel; blocks that device from THIS key and frees its slot
 *   bannedDevices/<deviceId> : true       - set by the admin panel; blocks that device from EVERY key, present and future
 */
public final class MazKeyAuth {

    // ---- CONFIG ---------------------------------------------------------
    public static final String DB_URL = "https://mazlauncher-default-rtdb.firebaseio.com";
    public static final String TELEGRAM_URL = "https://t.me/mazmodz";
    public static final String VERIFIED_BY = "@maz_modz";
    // ---------------------------------------------------------------------

    private static final String PREFS = "maz_key_prefs";
    private static final String PREF_KEY = "saved_key";
    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{4,64}$");
    private static final long DAY_MS = 86_400_000L;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private MazKeyAuth() {}

    /** Result of a successful verification. */
    public static final class KeyInfo {
        public final String key;
        public final long activatedAt;   // ms epoch
        public final long expiresAt;     // ms epoch
        public final long serverOffset;  // serverTime - deviceTime, use to build a tamper-resistant clock

        KeyInfo(String key, long activatedAt, long expiresAt, long serverOffset) {
            this.key = key;
            this.activatedAt = activatedAt;
            this.expiresAt = expiresAt;
            this.serverOffset = serverOffset;
        }

        /** Current time according to the server clock. */
        public long now() { return System.currentTimeMillis() + serverOffset; }

        public long millisLeft() { return Math.max(0, expiresAt - now()); }
    }

    public interface Callback {
        void onSuccess(KeyInfo info);
        void onError(String message);
    }

    // ---- public API -----------------------------------------------------

    /** Verifies a key (activates it on first use and binds this device). Callbacks run on the main thread. */
    public static void verify(final Context ctx, final String rawKey, final Callback cb) {
        final Context app = ctx.getApplicationContext();
        IO.execute(new Runnable() {
            @Override public void run() {
                try {
                    final KeyInfo info = verifyBlocking(app, rawKey);
                    saveKey(app, info.key);
                    saveInfo(app, info);
                    MAIN.post(new Runnable() { @Override public void run() { cb.onSuccess(info); } });
                } catch (final KeyException e) {
                    MAIN.post(new Runnable() { @Override public void run() { cb.onError(e.getMessage()); } });
                } catch (final Exception e) {
                    MAIN.post(new Runnable() { @Override public void run() {
                        cb.onError("Network error. Check your internet and try again.");
                    } });
                }
            }
        });
    }

    private static void saveInfo(Context c, KeyInfo i) {
        prefs(c).edit().putLong("ci_act", i.activatedAt).putLong("ci_exp", i.expiresAt)
            .putLong("ci_off", i.serverOffset).putString("ci_key", i.key).apply();
    }

    /** Last successfully verified key, if it has not run out yet (works offline / when the server is slow). */
    static KeyInfo getCachedInfo(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String k = p.getString("ci_key", null);
        if (k == null || !k.equals(p.getString(PREF_KEY, ""))) return null;
        KeyInfo i = new KeyInfo(k, p.getLong("ci_act", 0), p.getLong("ci_exp", 0), p.getLong("ci_off", 0));
        return i.millisLeft() > 0 ? i : null;
    }

    public static String getSavedKey(Context ctx) {
        return prefs(ctx).getString(PREF_KEY, "");
    }

    public static void logout(Context ctx) {
        prefs(ctx).edit().remove(PREF_KEY).remove("ci_key").apply();
    }

    // ---- internals ------------------------------------------------------

    private static final class KeyException extends Exception {
        KeyException(String m) { super(m); }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void saveKey(Context c, String key) {
        prefs(c).edit().putString(PREF_KEY, key).apply();
    }

    private static KeyInfo verifyBlocking(Context ctx, String rawKey) throws Exception {
        String key = rawKey == null ? "" : rawKey.trim().toUpperCase();
        if (!KEY_PATTERN.matcher(key).matches()) throw new KeyException("Invalid key format.");

        long[] serverOffset = new long[1];
        String deviceId = deviceId(ctx);

        // 0) global device ban: blocks this device from every key, present and future, until unbanned
        if (isDeviceBanned(deviceId, serverOffset)) throw new KeyException("This device has been banned.");

        JSONObject data = getKey(key, serverOffset);
        if (data == null || !data.has("days")) throw new KeyException("Invalid key.");

        double days = data.optDouble("days", 0);
        if (days <= 0) throw new KeyException("Invalid key.");

        // 1) first use -> write server timestamp once (rules allow it only if it doesn't exist yet)
        long activatedAt = data.optLong("activatedAt", 0);
        if (activatedAt <= 0) {
            httpPut(keyUrl(key, "activatedAt"), "{\".sv\":\"timestamp\"}", serverOffset);
            // re-read: either our write won, or another device activated at the same moment
            data = getKey(key, serverOffset);
            if (data == null) throw new KeyException("Invalid key.");
            activatedAt = data.optLong("activatedAt", 0);
            if (activatedAt <= 0) throw new KeyException("Could not activate key. Try again.");
        }

        // 2) expiry (server clock, not phone clock)
        long expiresAt = activatedAt + (long) (days * DAY_MS);
        long serverNow = System.currentTimeMillis() + serverOffset[0];
        if (serverNow >= expiresAt) throw new KeyException("This key has expired.");

        // 3) per-key banned device check (admin bans a device for just this one key from the panel;
        //    banning also frees that device's slot there, so this check is independent of slot state)
        JSONObject banned = data.optJSONObject("banned");
        if (banned != null && banned.has(deviceId)) throw new KeyException("This device has been banned.");

        // 4) device binding
        int maxDevices = Math.min(5, Math.max(1, data.optInt("maxDevices", 1)));
        JSONObject devices = data.optJSONObject("devices");

        boolean bound = false;
        if (devices != null) {
            for (int i = 1; i <= 5; i++) {
                if (deviceId.equals(devices.optString("s" + i, ""))) { bound = true; break; }
            }
        }
        if (!bound) {
            for (int i = 1; i <= maxDevices && !bound; i++) {
                String slot = "s" + i;
                if (devices != null && devices.has(slot)) continue; // taken
                // rules: write only if slot empty -> a race simply returns 401 and we try the next slot
                if (httpPut(keyUrl(key, "devices/" + slot), "\"" + deviceId + "\"", serverOffset)) bound = true;
            }
            if (!bound) throw new KeyException("Device limit reached for this key.");
        }

        return new KeyInfo(key, activatedAt, expiresAt, serverOffset[0]);
    }

    /** 32 hex chars, stable per device+app install (rules require exactly 32 chars). */
    private static String deviceId(Context ctx) throws Exception {
        String aid = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ANDROID_ID);
        String raw = "MAZ|" + aid + "|" + ctx.getPackageName();
        byte[] h = MessageDigest.getInstance("SHA-256").digest(raw.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte b : h) sb.append(String.format("%02x", b));
        return sb.substring(0, 32);
    }

    private static String keyUrl(String key, String child) throws Exception {
        String k = URLEncoder.encode(key, "UTF-8");
        return DB_URL + "/keys/" + k + (child == null ? "" : "/" + child) + ".json";
    }

    private static boolean isDeviceBanned(String deviceId, long[] serverOffset) throws Exception {
        HttpURLConnection c = open(DB_URL + "/bannedDevices/" + deviceId + ".json");
        c.setRequestMethod("GET");
        try {
            int code = c.getResponseCode();
            captureOffset(c, serverOffset);
            if (code != 200) throw new KeyException("Server error (" + code + ").");
            String body = read(c.getInputStream()).trim();
            return !(body.isEmpty() || body.equals("null"));
        } finally {
            c.disconnect();
        }
    }

    private static JSONObject getKey(String key, long[] serverOffset) throws Exception {
        HttpURLConnection c = open(keyUrl(key, null));
        c.setRequestMethod("GET");
        try {
            int code = c.getResponseCode();
            captureOffset(c, serverOffset);
            if (code != 200) throw new KeyException("Server error (" + code + ").");
            String body = read(c.getInputStream()).trim();
            if (body.isEmpty() || body.equals("null")) return null;
            return new JSONObject(body);
        } finally {
            c.disconnect();
        }
    }

    /** @return true if Firebase accepted the write. */
    private static boolean httpPut(String url, String json, long[] serverOffset) throws Exception {
        HttpURLConnection c = open(url);
        c.setRequestMethod("PUT");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try {
            OutputStream os = c.getOutputStream();
            os.write(json.getBytes("UTF-8"));
            os.close();
            int code = c.getResponseCode();
            captureOffset(c, serverOffset);
            return code == 200;
        } finally {
            c.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(10_000);
        return c;
    }

    private static void captureOffset(HttpURLConnection c, long[] out) {
        long serverDate = c.getHeaderFieldDate("Date", 0);
        if (serverDate > 0) out[0] = serverDate - System.currentTimeMillis();
    }

    private static String read(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        return sb.toString();
    }
}
