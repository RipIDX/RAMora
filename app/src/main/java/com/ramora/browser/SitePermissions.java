package com.ramora.browser;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import org.mozilla.geckoview.*;
import java.util.*;
import java.util.function.Consumer;

final class SitePermissions {
    static final int REQUEST = 611;
    static final int ASK = 0, ALLOW = 1, BLOCK = 2;
    static final String[] TYPES = {"location", "camera", "microphone", "notifications"};
    private final Activity activity;
    private final BrowserAppearance.Theme theme;
    private final SharedPreferences preferences;
    private final Map<String, Integer> privateChoices = new HashMap<>();
    private Consumer<Boolean> androidCallback;
    private String[] requested = {};
    SitePermissions(Activity activity, BrowserAppearance.Theme theme) {
        this.activity = activity; this.theme = theme;
        preferences = activity.getSharedPreferences("sitePermissions", Context.MODE_PRIVATE);
    }
    static String origin(String address) {
        if (!BrowserEngine.isWebUrl(address)) return "";
        Uri uri = Uri.parse(address);
        int port = uri.getPort();
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT), host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.contains(":") && !host.startsWith("[")) host = "[" + host + "]";
        boolean defaultPort = port < 0 || scheme.equals("https") && port == 443 || scheme.equals("http") && port == 80;
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }
    static String title(String type) {
        return AppLanguage.text(switch (type) { case "location" -> "Местоположение"; case "camera" -> "Камера"; case "microphone" -> "Микрофон"; case "notifications" -> "Уведомления"; default -> "Разрешение сайта"; });
    }
    private String key(String origin, String type) { return origin + "|" + type; }
    int get(String origin, String type, boolean privateMode) {
        if (privateMode) return privateChoices.getOrDefault(key(origin, type), ASK);
        int value = preferences.getInt(key(origin, type), ASK);
        return value >= ASK && value <= BLOCK ? value : ASK;
    }
    void set(String origin, String type, int choice, boolean privateMode) {
        if (origin.isEmpty()) return;
        if (privateMode) privateChoices.put(key(origin, type), choice);
        else preferences.edit().putInt(key(origin, type), choice).apply();
    }
    private void decide(String origin, String type, boolean privateMode, Consumer<Boolean> answer) {
        if (origin.isEmpty() || activity.isFinishing() || activity.isDestroyed()) { answer.accept(false); return; }
        int value = get(origin, type, privateMode);
        if (value != ASK) { answer.accept(value == ALLOW); return; }
        java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean();
        new RamoraDialog(activity, theme).setTitle(title(type))
                .setMessage(origin + "\n" + AppLanguage.text("Сайт запрашивает доступ. Выбор можно изменить в меню разрешений этого сайта."))
                .setNegativeButton(AppLanguage.text("Блокировать"), (dialog, which) -> { if (completed.compareAndSet(false, true)) { set(origin, type, BLOCK, privateMode); answer.accept(false); } })
                .setPositiveButton(AppLanguage.text("Разрешить"), (dialog, which) -> { if (completed.compareAndSet(false, true)) { set(origin, type, ALLOW, privateMode); answer.accept(true); } })
                .setOnCancelListener(dialog -> { if (completed.compareAndSet(false, true)) answer.accept(false); }).show();
    }
    void androidPermissions(String[] permissions, Consumer<Boolean> callback) {
        if (androidCallback != null) { callback.accept(false); return; }
        if (permissions == null) { callback.accept(true); return; }
        List<String> missing = new ArrayList<>();
        for (String permission : permissions) {
            if (!Arrays.asList(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS).contains(permission)) { callback.accept(false); return; }
            if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) missing.add(permission);
        }
        if (missing.isEmpty()) { callback.accept(true); return; }
        if (missing.contains(Manifest.permission.ACCESS_FINE_LOCATION) && !missing.contains(Manifest.permission.ACCESS_COARSE_LOCATION)) missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        androidCallback = callback; requested = missing.toArray(new String[0]);
        try { activity.requestPermissions(requested, REQUEST); }
        catch (RuntimeException error) { androidCallback = null; callback.accept(false); }
    }
    void onResult() {
        Consumer<Boolean> callback = androidCallback; androidCallback = null;
        if (callback == null) return;
        boolean granted = true;
        for (String permission : requested) {
            if (Manifest.permission.ACCESS_FINE_LOCATION.equals(permission)) {
                granted &= activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
            } else granted &= activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
        }
        callback.accept(granted);
    }
    void close() { if (androidCallback != null) { Consumer<Boolean> callback = androidCallback; androidCallback = null; callback.accept(false); } privateChoices.clear(); }
    static String contentType(int permission) {
        return permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION ? "location"
                : permission == GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION ? "notifications" : null;
    }
    GeckoSession.PermissionDelegate delegate(BrowserEngine.Tab tab) {
        return new GeckoSession.PermissionDelegate() {
            @Override public void onAndroidPermissionsRequest(GeckoSession session, String[] permissions, Callback callback) {
                if (permissions != null) for (String permission : permissions) {
                    String type = permission.equals(Manifest.permission.CAMERA) ? "camera" : permission.equals(Manifest.permission.RECORD_AUDIO) ? "microphone"
                            : permission.equals(Manifest.permission.ACCESS_FINE_LOCATION) || permission.equals(Manifest.permission.ACCESS_COARSE_LOCATION) ? "location" : "notifications";
                    if (get(origin(tab.url), type, tab.privateMode) == BLOCK) { callback.reject(); return; }
                }
                androidPermissions(permissions, result -> { if (result) callback.grant(); else callback.reject(); });
            }
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession session, ContentPermission permission) {
                String type = contentType(permission.permission);
                if (type == null) return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
                GeckoResult<Integer> result = new GeckoResult<>();
                decide(origin(permission.uri), type, tab.privateMode, allowed -> {
                    if (!allowed) { result.complete(ContentPermission.VALUE_DENY); return; }
                    String[] nativePermissions = type.equals("location") ? new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}
                            : android.os.Build.VERSION.SDK_INT >= 33 ? new String[]{Manifest.permission.POST_NOTIFICATIONS} : new String[0];
                    androidPermissions(nativePermissions, granted -> result.complete(granted ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY));
                });
                return result;
            }
            @Override public void onMediaPermissionRequest(GeckoSession session, String uri, MediaSource[] video, MediaSource[] audio, MediaCallback callback) {
                boolean camera = video != null && video.length > 0, microphone = audio != null && audio.length > 0;
                if (!camera && !microphone) { callback.reject(); return; }
                if (camera && video[0].source != MediaSource.SOURCE_CAMERA || microphone && audio[0].source != MediaSource.SOURCE_MICROPHONE) { callback.reject(); return; }
                Consumer<Boolean> finish = granted -> {
                    if (!granted) { callback.reject(); return; }
                    List<String> nativePermissions = new ArrayList<>();
                    if (camera) nativePermissions.add(Manifest.permission.CAMERA);
                    if (microphone) nativePermissions.add(Manifest.permission.RECORD_AUDIO);
                    androidPermissions(nativePermissions.toArray(new String[0]), allowed -> {
                        if (allowed) callback.grant(camera ? video[0] : null, microphone ? audio[0] : null); else callback.reject();
                    });
                };
                Consumer<Boolean> askMicrophone = allowed -> {
                    if (!allowed) { callback.reject(); return; }
                    if (microphone) decide(origin(uri), "microphone", tab.privateMode, finish); else finish.accept(true);
                };
                if (camera) decide(origin(uri), "camera", tab.privateMode, askMicrophone); else askMicrophone.accept(true);
            }
        };
    }
}
