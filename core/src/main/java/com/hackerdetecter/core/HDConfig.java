package com.hackerdetecter.core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * Simple properties-file config. Every key has a default registered in code, so a
 * missing or partial file is always fine; missing keys are written back on load.
 */
public final class HDConfig {
    private final Map<String, String> defaults = new LinkedHashMap<String, String>();
    private final Map<String, String> comments = new LinkedHashMap<String, String>();
    private final Properties values = new Properties();
    private Set<String> ignored = new HashSet<String>();

    public HDConfig() {
        define("alerts.enabled", "true", "Master switch for chat alerts.");
        define("alerts.cooldownSeconds", "3", "Minimum seconds between two alerts for the same player and check.");
        define("alerts.debug", "false", "Show every single flag in chat, even below the alert threshold (shown as [HD?]). Noisy; for tuning.");
        define("ignore.players", "", "Comma separated player names that are never checked (e.g. friends with /fly).");
        define("debug.showHits", "true", "With alerts.debug on, also show every melee hit the mod detects (attacker, distance, angle), even legit ones.");
        define("movement.onlyInCombatWorlds", "false", "true = run Speed/Fly/NoSlow/Sprint/FakeLag only once someone has taken damage in the current world (keeps lobbies, where flying is allowed, quiet). false = flag from the moment you join.");
    }

    /** Registers a key with a default. Safe to call multiple times. */
    public void define(String key, String def, String comment) {
        if (!defaults.containsKey(key)) {
            defaults.put(key, def);
            if (comment != null) comments.put(key, comment);
        }
    }

    public String get(String key) {
        String v = values.getProperty(key);
        if (v == null) v = defaults.get(key);
        return v == null ? "" : v.trim();
    }

    public void set(String key, String value) {
        values.setProperty(key, value);
        if (key.equals("ignore.players")) rebuildIgnored();
    }

    public boolean getBool(String key) {
        return Boolean.parseBoolean(get(key));
    }

    public double getDouble(String key) {
        try {
            return Double.parseDouble(get(key));
        } catch (NumberFormatException e) {
            String def = defaults.get(key);
            return def == null ? 0 : Double.parseDouble(def);
        }
    }

    public int getInt(String key) {
        return (int) Math.round(getDouble(key));
    }

    public boolean isIgnored(String playerName) {
        return ignored.contains(playerName.toLowerCase(Locale.ROOT));
    }

    private void rebuildIgnored() {
        Set<String> s = new HashSet<String>();
        for (String n : get("ignore.players").split(",")) {
            n = n.trim();
            if (!n.isEmpty()) s.add(n.toLowerCase(Locale.ROOT));
        }
        ignored = s;
    }

    /** Loads the file (if present) and writes it back including any new default keys. */
    public void load(File file) {
        values.clear();
        if (file.isFile()) {
            InputStream in = null;
            try {
                in = new FileInputStream(file);
                values.load(in);
            } catch (IOException ignored) {
                // fall back to defaults
            } finally {
                closeQuietly(in);
            }
        }
        rebuildIgnored();
        save(file);
    }

    public void save(File file) {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        StringBuilder sb = new StringBuilder();
        sb.append("# HackerDetecter config. Reloaded when you join a world.\n");
        sb.append("# Every check has <check>.enabled, <check>.threshold (VL needed to alert) and <check>.decay (VL lost per second).\n\n");
        for (Map.Entry<String, String> e : defaults.entrySet()) {
            String c = comments.get(e.getKey());
            if (c != null) sb.append("# ").append(c).append('\n');
            sb.append(escape(e.getKey())).append('=').append(escape(get(e.getKey()))).append("\n\n");
        }
        OutputStream out = null;
        try {
            out = new FileOutputStream(file);
            out.write(sb.toString().getBytes("UTF-8"));
        } catch (IOException ignored) {
            // read-only config dir; keep running on defaults
        } finally {
            closeQuietly(out);
        }
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\n", "\\n");
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
    }
}
