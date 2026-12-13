package com.ramora.browser;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.util.*;

final class TransferStore {
    record Entry(String id, String name, String mime, String category, String status, long bytes, long total, long time, String error) {}
    private static final Object LOCK = new Object();
    private static boolean recovered;
    private final SharedPreferences preferences;
    private final File directory;
    TransferStore(Context context) {
        preferences = context.getSharedPreferences("transfers", Context.MODE_PRIVATE);
        directory = new File(context.getFilesDir(), "transfers");
        directory.mkdirs();
        synchronized (LOCK) {
            if (!recovered) {
                recovered = true;
                for (Entry entry : entries()) if (entry.status().equals("running")) {
                    file(entry.id(), true).delete();
                    update(entry.id(), "interrupted", entry.bytes(), "Прервано перезапуском приложения");
                }
            }
        }
    }
    File file(String id, boolean partial) {
        if (!TransferFiles.validId(id)) throw new IllegalArgumentException("Invalid transfer id");
        return new File(directory, id + (partial ? ".part" : ".data"));
    }
    List<Entry> entries() {
        synchronized (LOCK) {
            List<Entry> result = new ArrayList<>();
            try {
                JSONArray data = new JSONArray(preferences.getString("entries", "[]"));
                for (int i = 0; i < data.length(); i++) {
                    JSONObject row = data.getJSONObject(i);
                    if (TransferFiles.validId(row.optString("id"))) result.add(new Entry(row.getString("id"), row.getString("name"), row.getString("mime"), row.getString("category"), row.getString("status"), row.optLong("bytes"), row.optLong("total", -1), row.optLong("time"), row.optString("error")));
                }
            } catch (JSONException ignored) {}
            return result;
        }
    }
    Entry get(String id) { for (Entry entry : entries()) if (entry.id().equals(id)) return entry; return null; }
    String create(String name, String mime, String category, long total) {
        synchronized (LOCK) {
            String id = UUID.randomUUID().toString();
            List<Entry> data = entries();
            data.add(0, new Entry(id, TransferFiles.safeName(name), TransferFiles.mime(mime), category, "running", 0, total, System.currentTimeMillis(), ""));
            save(data); return id;
        }
    }
    void update(String id, String status, long bytes, String error) {
        synchronized (LOCK) {
            List<Entry> data = entries();
            for (int i = 0; i < data.size(); i++) {
                Entry old = data.get(i);
                if (old.id().equals(id)) data.set(i, new Entry(id, old.name(), old.mime(), old.category(), status, bytes, old.total(), old.time(), error));
            }
            save(data);
        }
    }
    void delete(String id) {
        synchronized (LOCK) {
            Entry entry = get(id);
            if (entry == null || entry.status().equals("running")) return;
            file(id, false).delete(); file(id, true).delete();
            List<Entry> data = entries(); data.removeIf(row -> row.id().equals(id)); save(data);
        }
    }
    private void save(List<Entry> data) {
        JSONArray rows = new JSONArray();
        for (Entry entry : data) try {
            rows.put(new JSONObject().put("id", entry.id()).put("name", entry.name()).put("mime", entry.mime()).put("category", entry.category()).put("status", entry.status()).put("bytes", entry.bytes()).put("total", entry.total()).put("time", entry.time()).put("error", entry.error()));
        } catch (JSONException ignored) {}
        preferences.edit().putString("entries", rows.toString()).commit();
    }
}
