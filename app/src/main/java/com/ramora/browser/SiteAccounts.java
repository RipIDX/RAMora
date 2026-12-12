package com.ramora.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.Autocomplete;

final class SiteAccounts implements Autocomplete.StorageDelegate {
    record Account(String origin, String username) {
        String host() {
            return Uri.parse(origin).getHost();
        }
    }

    private final SharedPreferences preferences;

    SiteAccounts(Context context) {
        preferences = context.getSharedPreferences("site_accounts", Context.MODE_PRIVATE);
    }

    List<Account> entries() {
        List<Account> accounts = new ArrayList<>();
        try {
            JSONArray entries = new JSONArray(preferences.getString("entries", "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.optJSONObject(i);
                if (entry == null) continue;
                String origin = origin(entry.optString("origin"));
                if (origin != null) accounts.add(new Account(origin, entry.optString("username")));
            }
        } catch (JSONException ignored) {
            // An unreadable preference can be replaced when a new entry is saved.
        }
        return accounts;
    }

    void remember(String url, String username) {
        String origin = origin(url);
        if (origin == null) return;
        Account account = new Account(origin, username.trim());
        List<Account> accounts = entries();
        accounts.remove(account);
        accounts.add(0, account);
        write(accounts);
    }

    void remove(Account account) {
        List<Account> accounts = entries();
        accounts.remove(account);
        write(accounts);
    }

    @Override
    public void onLoginSave(Autocomplete.LoginEntry login) {
        remember(login.origin, login.username);
    }

    private void write(List<Account> accounts) {
        JSONArray entries = new JSONArray();
        for (Account account : accounts) {
            try {
                JSONObject entry = new JSONObject();
                entry.put("origin", account.origin());
                entry.put("username", account.username());
                entries.put(entry);
            } catch (JSONException unexpected) {
                throw new IllegalStateException(unexpected);
            }
        }
        preferences.edit().putString("entries", entries.toString()).apply();
    }

    private static String origin(String url) {
        if (!BrowserEngine.isWebUrl(url)) return null;
        Uri uri = Uri.parse(url);
        if (uri.getUserInfo() != null) return null;
        return new Uri.Builder().scheme(uri.getScheme()).encodedAuthority(uri.getEncodedAuthority()).build().toString();
    }
}
