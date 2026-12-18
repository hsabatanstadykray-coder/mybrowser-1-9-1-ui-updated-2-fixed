package com.es.browser.extension;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Holds the installed extensions and the settings that belong to them.
 *
 * <p>Built-in extensions are always present; the user can enable them, bind
 * them to a site and add their own scripts. Everything is stored as one JSON
 * blob so a change is a single preferences write.
 */
public final class ExtensionStore {

    private static final String KEY = "extensions";

    private final SharedPreferences preferences;
    private final List<Extension> extensions = new ArrayList<Extension>();

    public ExtensionStore(SharedPreferences preferences) {
        this.preferences = preferences;
        load();
    }

    /** Every extension, built-in ones first. */
    public List<Extension> all() {
        synchronized (extensions) {
            return new ArrayList<Extension>(extensions);
        }
    }

    /** The extensions that should run on the given host. */
    public List<Extension> forHost(String host) {
        List<Extension> result = new ArrayList<Extension>();
        synchronized (extensions) {
            for (int i = 0; i < extensions.size(); i++) {
                Extension extension = extensions.get(i);
                if (extension.appliesTo(host)) result.add(extension);
            }
        }
        return result;
    }

    public Extension byId(String id) {
        synchronized (extensions) {
            for (int i = 0; i < extensions.size(); i++) {
                if (extensions.get(i).id.equals(id)) return extensions.get(i);
            }
        }
        return null;
    }

    /** Installs a user extension. Returns false when the id already exists. */
    public boolean install(Extension extension) {
        synchronized (extensions) {
            for (int i = 0; i < extensions.size(); i++) {
                if (extensions.get(i).id.equals(extension.id)) return false;
            }
            extensions.add(extension);
        }
        persist();
        return true;
    }

    /** Removes a user extension. Built-in ones cannot be removed. */
    public boolean remove(String id) {
        boolean removed = false;
        synchronized (extensions) {
            for (int i = extensions.size() - 1; i >= 0; i--) {
                Extension extension = extensions.get(i);
                if (extension.builtIn) continue;
                if (extension.id.equals(id)) {
                    extensions.remove(i);
                    removed = true;
                }
            }
        }
        if (removed) persist();
        return removed;
    }

    public void setEnabled(String id, boolean enabled) {
        synchronized (extensions) {
            Extension extension = byId(id);
            if (extension != null) extension.enabled = enabled;
        }
        persist();
    }

    public void setMatch(String id, String match) {
        synchronized (extensions) {
            Extension extension = byId(id);
            if (extension != null) {
                extension.match = TextUtils.isEmpty(match) ? Extension.ANY_SITE : match.trim();
            }
        }
        persist();
    }

    /** Restores the shipped extensions and drops every user extension. */
    public void reset() {
        synchronized (extensions) {
            extensions.clear();
            extensions.addAll(BuiltInExtensions.create());
        }
        persist();
    }

    private void load() {
        List<Extension> builtIns = BuiltInExtensions.create();
        List<Extension> users = new ArrayList<Extension>();
        String raw = preferences.getString(KEY, "[]");
        try {
            JSONArray array = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String id = item.optString("id", "");
                if (id.length() == 0) continue;
                String match = item.optString("match", Extension.ANY_SITE);
                boolean enabled = item.optBoolean("enabled", true);
                boolean stylesheet = item.optBoolean("css", false);
                boolean isBuiltIn = false;
                for (int j = 0; j < builtIns.size(); j++) {
                    Extension builtIn = builtIns.get(j);
                    if (builtIn.id.equals(id)) {
                        builtIn.enabled = enabled;
                        builtIn.match = match;
                        isBuiltIn = true;
                        break;
                    }
                }
                if (isBuiltIn) continue;
                users.add(new Extension(id, item.optString("name", "إضافة"),
                        item.optString("description", ""), item.optString("code", ""),
                        stylesheet, false, match, enabled));
            }
        } catch (JSONException ignored) { }
        synchronized (extensions) {
            extensions.clear();
            extensions.addAll(builtIns);
            extensions.addAll(users);
        }
    }

    /** Writes only the user extensions and the built-in settings. */
    private void persist() {
        JSONArray array = new JSONArray();
        synchronized (extensions) {
            for (int i = 0; i < extensions.size(); i++) {
                Extension extension = extensions.get(i);
                if (!extension.builtIn) {
                    JSONObject item = new JSONObject();
                    try {
                        item.put("id", extension.id);
                        item.put("name", extension.name);
                        item.put("description", extension.description);
                        item.put("code", extension.code);
                        item.put("css", extension.stylesheet);
                        item.put("match", extension.match);
                        item.put("enabled", extension.enabled);
                        array.put(item);
                    } catch (JSONException ignored) { }
                } else {
                    JSONObject item = new JSONObject();
                    try {
                        item.put("id", extension.id);
                        item.put("match", extension.match);
                        item.put("enabled", extension.enabled);
                        array.put(item);
                    } catch (JSONException ignored) { }
                }
            }
        }
        preferences.edit().putString(KEY, array.toString()).apply();
    }
}
