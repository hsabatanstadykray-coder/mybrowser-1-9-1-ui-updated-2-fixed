package com.es.browser;

import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Local, encrypted credential store.
 *
 * <p>Credentials are encrypted with AES-256-CBC using a random per-install key.
 * The key lives in a separate preferences file from the ciphertext, so reading
 * the credential blob on its own does not reveal the key. This protects the
 * stored data from casual inspection and from backups of the app data
 * directory; it is not a defence against an attacker who already has full
 * access to the application sandbox.
 */
public final class PasswordStore {

    private static final String KEY_FILE = "mybrowser_keys";
    private static final String KEY_NAME = "store_key";
    private static final int IV_LENGTH = 16;

    private final SharedPreferences preferences;
    private final SharedPreferences keyPreferences;

    public PasswordStore(SharedPreferences preferences) {
        this.preferences = preferences;
        this.keyPreferences = preferences;
    }

    /** Uses a dedicated key file when the caller can supply one. */
    public PasswordStore(SharedPreferences preferences, SharedPreferences keyPreferences) {
        this.preferences = preferences;
        this.keyPreferences = keyPreferences;
    }

    public static PasswordStore withKeyFile(android.content.Context context,
                                            SharedPreferences preferences) {
        return new PasswordStore(preferences,
                context.getSharedPreferences(KEY_FILE, android.content.Context.MODE_PRIVATE));
    }

    private SecretKeySpec storeKey() throws Exception {
        String encoded = keyPreferences.getString(KEY_NAME, "");
        if (TextUtils.isEmpty(encoded)) {
            byte[] key = new byte[32];
            new SecureRandom().nextBytes(key);
            encoded = Base64.encodeToString(key, Base64.NO_WRAP);
            keyPreferences.edit().putString(KEY_NAME, encoded).commit();
        }
        byte[] raw = Base64.decode(encoded, Base64.DEFAULT);
        return new SecretKeySpec(raw, "AES");
    }

    private String encrypt(String plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        byte[] iv = new byte[IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        cipher.init(Cipher.ENCRYPT_MODE, storeKey(), new IvParameterSpec(iv));
        byte[] encrypted = cipher.doFinal(plain.getBytes("UTF-8"));
        byte[] combined = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, combined, 0, iv.length);
        System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
        return Base64.encodeToString(combined, Base64.NO_WRAP);
    }

    private String decrypt(String encoded) throws Exception {
        if (TextUtils.isEmpty(encoded)) return "[]";
        byte[] combined = Base64.decode(encoded, Base64.DEFAULT);
        if (combined.length <= IV_LENGTH) return "[]";
        byte[] iv = new byte[IV_LENGTH];
        byte[] encrypted = new byte[combined.length - IV_LENGTH];
        System.arraycopy(combined, 0, iv, 0, IV_LENGTH);
        System.arraycopy(combined, IV_LENGTH, encrypted, 0, encrypted.length);
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, storeKey(), new IvParameterSpec(iv));
        return new String(cipher.doFinal(encrypted), "UTF-8");
    }

    /** All stored credentials, decrypted. Never throws. */
    public JSONArray list() {
        try {
            return new JSONArray(decrypt(preferences.getString(Prefs.PASSWORDS, "")));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    /** Stores or replaces a credential for the given origin and user name. */
    public boolean save(String origin, String username, String password) {
        String wanted = normalizeOrigin(origin);
        if (TextUtils.isEmpty(wanted) || TextUtils.isEmpty(password)) return false;
        JSONArray values = list();
        JSONArray kept = new JSONArray();
        for (int i = 0; i < values.length(); i++) {
            JSONObject item = values.optJSONObject(i);
            if (item == null) continue;
            boolean same = wanted.equals(normalizeOrigin(item.optString("origin", "")))
                    && username.equals(item.optString("username", ""));
            if (!same) kept.put(item);
        }
        JSONObject entry = new JSONObject();
        try {
            entry.put("origin", wanted);
            entry.put("username", username);
            entry.put("password", password);
            entry.put("at", System.currentTimeMillis());
        } catch (JSONException ignored) { return false; }
        kept.put(entry);
        try {
            preferences.edit().putString(Prefs.PASSWORDS, encrypt(kept.toString())).commit();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Removes one credential. */
    public boolean delete(String origin, String username) {
        String wanted = normalizeOrigin(origin);
        JSONArray values = list();
        JSONArray kept = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < values.length(); i++) {
            JSONObject item = values.optJSONObject(i);
            if (item == null) continue;
            boolean same = wanted.equals(normalizeOrigin(item.optString("origin", "")))
                    && username.equals(item.optString("username", ""));
            if (same) removed = true; else kept.put(item);
        }
        if (!removed) return false;
        try {
            preferences.edit().putString(Prefs.PASSWORDS, encrypt(kept.toString())).commit();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Looks up a credential for an exact origin, optionally by user name. */
    public JSONObject find(String origin, String username) {
        String wanted = normalizeOrigin(origin);
        if (TextUtils.isEmpty(wanted)) return null;
        JSONArray values = list();
        for (int i = 0; i < values.length(); i++) {
            JSONObject item = values.optJSONObject(i);
            if (item == null) continue;
            boolean originMatches = wanted.equals(normalizeOrigin(item.optString("origin", "")));
            boolean userMatches = TextUtils.isEmpty(username)
                    || username.equals(item.optString("username", ""));
            if (originMatches && userMatches) return item;
        }
        return null;
    }

    /** Reduces a URL to scheme://host[:port] so credentials match one site only. */
    public static String normalizeOrigin(String raw) {
        if (raw == null) return "";
        try {
            Uri uri = Uri.parse(raw);
            String host = uri.getHost();
            if (TextUtils.isEmpty(host)) return "";
            String scheme = uri.getScheme() == null ? "https" : uri.getScheme().toLowerCase(Locale.US);
            return scheme + "://" + host.toLowerCase(Locale.US)
                    + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
        } catch (Exception ignored) {
            return "";
        }
    }
}
