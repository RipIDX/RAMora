package com.ramora.browser;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class BrowserShelf {
    record Visit(String url, String title, long time) {}
    record Note(String id, String text, long time) {}

    private static final int MAX_VISITS = 300;
    private final SharedPreferences preferences;

    BrowserShelf(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    List<Visit> visits() {
        List<Visit> visits = new ArrayList<>();
        JSONArray entries = read("visits");
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null || !BrowserEngine.isWebUrl(entry.optString("url"))) continue;
            visits.add(new Visit(entry.optString("url"), entry.optString("title"), entry.optLong("time")));
        }
        return visits;
    }

    void visit(String url, String title) {
        if (!BrowserEngine.isWebUrl(url)) return;
        List<Visit> visits = visits();
        if (!visits.isEmpty() && visits.get(0).url().equals(url)) visits.remove(0);
        visits.add(0, new Visit(url, title, System.currentTimeMillis()));
        if (visits.size() > MAX_VISITS) visits.subList(MAX_VISITS, visits.size()).clear();
        saveVisits(visits);
    }

    void updateTitle(String url, String title) {
        List<Visit> visits = visits();
        for (int i = 0; i < visits.size(); i++) {
            Visit visit = visits.get(i);
            if (!visit.url().equals(url)) continue;
            if (!title.equals(visit.title())) {
                visits.set(i, new Visit(url, title, visit.time()));
                saveVisits(visits);
            }
            return;
        }
    }

    void removeVisit(Visit visit) {
        List<Visit> visits = visits();
        visits.remove(visit);
        saveVisits(visits);
    }

    void clearVisits() {
        preferences.edit().remove("visits").remove("searches").apply();
    }

    List<Visit> searches() {
        List<Visit> result = new ArrayList<>();
        JSONArray entries = read("searches");
        for (int i = 0; i < entries.length(); i++) {
            JSONObject item = entries.optJSONObject(i);
            if (item != null && BrowserEngine.isWebUrl(item.optString("url")))
                result.add(new Visit(item.optString("url"), item.optString("title"), item.optLong("time")));
        }
        return result;
    }

    void search(String query, String url) {
        List<Visit> entries = searches();
        entries.add(0, new Visit(url, query, System.currentTimeMillis()));
        saveSearches(entries.subList(0, Math.min(MAX_VISITS, entries.size())));
    }

    void removeSearch(Visit visit) { List<Visit> entries = searches(); entries.remove(visit); saveSearches(entries); }
    private void saveSearches(List<Visit> visits) {
        JSONArray entries = new JSONArray();
        for (Visit visit : visits) entries.put(entry("url", visit.url(), "title", visit.title(), visit.time()));
        preferences.edit().putString("searches", entries.toString()).apply();
    }

    List<Note> notes() {
        List<Note> notes = new ArrayList<>();
        JSONArray entries = read("notes");
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null || entry.optString("id").isEmpty()) continue;
            notes.add(new Note(entry.optString("id"), entry.optString("text"), entry.optLong("time")));
        }
        return notes;
    }

    void saveNote(Note existing, String text) {
        List<Note> notes = notes();
        String id = existing == null ? UUID.randomUUID().toString() : existing.id();
        notes.removeIf(note -> note.id().equals(id));
        notes.add(0, new Note(id, text, System.currentTimeMillis()));
        saveNotes(notes);
    }

    void removeNote(Note existing) {
        List<Note> notes = notes();
        notes.removeIf(note -> note.id().equals(existing.id()));
        saveNotes(notes);
    }

    private JSONArray read(String key) {
        try {
            return new JSONArray(preferences.getString(key, "[]"));
        } catch (JSONException invalid) {
            return new JSONArray();
        }
    }

    private void saveVisits(List<Visit> visits) {
        JSONArray entries = new JSONArray();
        for (Visit visit : visits) {
            entries.put(entry("url", visit.url(), "title", visit.title(), visit.time()));
        }
        preferences.edit().putString("visits", entries.toString()).apply();
    }

    private void saveNotes(List<Note> notes) {
        JSONArray entries = new JSONArray();
        for (Note note : notes) {
            entries.put(entry("id", note.id(), "text", note.text(), note.time()));
        }
        preferences.edit().putString("notes", entries.toString()).apply();
    }

    private static JSONObject entry(String key, String value, String detailKey, String detail, long time) {
        try {
            return new JSONObject().put(key, value).put(detailKey, detail).put("time", time);
        } catch (JSONException unexpected) {
            throw new IllegalStateException(unexpected);
        }
    }
}
