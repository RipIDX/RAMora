/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package com.ramora.browser;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;
import java.util.List;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebRequestError;

final class BrowserEngine {
    interface Listener {
        void changed(Tab tab);
        void pageLoaded(Tab tab);
        void openPopup(Tab parent, String location);
        void fullScreen(boolean enabled);
        void error(Tab tab, String message);
        void download(Tab tab, org.mozilla.geckoview.WebResponse response);
    }

    static final class Tab {
        String url;
        String title = "";
        String lastVisitedUrl;
        final int provider;
        boolean privateMode;
        GeckoSession session;
        GeckoSession.SessionState state;
        boolean canGoBack;
        boolean canGoForward;
        int progress = 100;
        int fontRevision;
        long navigationRequest;

        Tab(String url, int provider) {
            this.url = url;
            this.provider = provider;
        }
    }

    private static GeckoRuntime runtime;
    private static BrowserPageFonts pageFonts;
    private static GeckoResult<Void> fontsReady;
    private final Context context;
    private final Listener listener;
    private final GeckoSession.PromptDelegate prompts;
    private final SiteAccounts siteAccounts;
    private final SitePermissions sitePermissions;
    private int cookieBehavior;
    private GeckoView view;
    private Tab current;
    private int fontRevision;

    BrowserEngine(Context context, Listener listener, GeckoSession.PromptDelegate prompts,
            SiteAccounts siteAccounts, int cookieBehavior, SitePermissions sitePermissions) {
        this.context = context;
        this.listener = listener;
        this.prompts = prompts;
        this.siteAccounts = siteAccounts;
        this.cookieBehavior = cookieBehavior;
        this.sitePermissions = sitePermissions;
    }

    GeckoResult<Void> updateSitePermission(Tab tab, String origin, String type, int value) {
        StorageController storage = runtime().getStorageController();
        return storage.getPermissions(origin, tab.privateMode).accept(permissions -> {
            for (GeckoSession.PermissionDelegate.ContentPermission permission : permissions)
                if (type.equals(SitePermissions.contentType(permission.permission)))
                    storage.setPermission(permission, value == SitePermissions.ALLOW ? GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            : value == SitePermissions.BLOCK ? GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY : GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT);
            if (tab.session != null) tab.session.reload();
        });
    }

    void setCookieBehavior(int behavior) {
        cookieBehavior = behavior;
        if (runtime != null) runtime.getSettings().getContentBlocking().setCookieBehavior(behavior);
    }

    void setJavaScriptEnabled(boolean enabled) {
        runtime().getSettings().setJavaScriptEnabled(enabled);
        if (current != null && current.session != null) current.session.reload();
    }

    GeckoResult<Void> clearSiteData(String host, long flags) {
        StorageController storage = runtime().getStorageController();
        return host == null ? storage.clearData(flags) : storage.clearDataFromHost(host, flags);
    }

    GeckoView view() {
        if (view == null) view = new GeckoView(context);
        return view;
    }

    void show(Tab next, boolean economy, boolean navigate) {
        if (current != next) {
            Tab previous = current;
            detach();
            current = next;
            if (economy) close(previous);
        }
        boolean isNew = next.session == null;
        if (isNew) open(next);
        if (view().getSession() != next.session) view.setSession(next.session);
        next.session.setActive(true);
        if (navigate || isNew || next.fontRevision != fontRevision) {
            next.fontRevision = fontRevision;
            GeckoSession session = next.session;
            long request = ++next.navigationRequest;
            if (navigate) next.state = null;
            withPageFonts(() -> {
                if (next.session != session || request != next.navigationRequest) return;
                if (navigate) {
                    session.loadUri(next.url);
                } else if (!isNew) {
                    session.reload();
                } else if (next.state != null && stateMatchesUrl(next.state, next.url)) {
                    session.restoreState(next.state);
                } else {
                    session.loadUri(next.url);
                }
            });
        }
    }

    BrowserPageFonts pageFonts() {
        if (pageFonts == null) pageFonts = new BrowserPageFonts(context);
        return pageFonts;
    }

    void refreshPageFonts() {
        pageFonts().clearCache();
        fontRevision++;
        if (current == null || current.session == null) return;
        current.fontRevision = fontRevision;
        Tab tab = current;
        GeckoSession session = tab.session;
        withPageFonts(() -> {
            if (tab.session == session) session.reload();
        });
    }

    private void withPageFonts(Runnable action) {
        int mode = context.getSharedPreferences("browser", Context.MODE_PRIVATE)
                .getInt(BrowserPageFonts.MODE_KEY, BrowserPageFonts.SITE);
        if (fontsReady == null) action.run();
        else fontsReady.accept(ignored -> action.run(), error -> action.run());
    }

    void hide(boolean economy) {
        Tab previous = current;
        detach();
        current = null;
        if (economy) close(previous);
    }

    void active(boolean active) {
        if (current != null && current.session != null) current.session.setActive(active);
    }

    private void detach() {
        if (view != null && view.getSession() != null) {
            view.releaseSession().setActive(false);
        }
    }

    void close(Tab tab) {
        if (tab == null || tab.session == null) return;
        if (tab == current) {
            detach();
            current = null;
        }
        GeckoSession closing = tab.session;
        tab.session = null;
        closing.close();
        tab.progress = 100;
    }

    private GeckoRuntime runtime() {
        if (runtime == null) {
            ContentBlocking.Settings contentBlocking = new ContentBlocking.Settings.Builder()
                    .cookieBehavior(cookieBehavior)
                    .build();
            GeckoRuntimeSettings settings = new GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(context.getSharedPreferences("browser", Context.MODE_PRIVATE).getBoolean("javascript", true))
                    .remoteDebuggingEnabled(false)
                    .aboutConfigEnabled(false)
                    .loginAutofillEnabled(false)
                    .automaticFontSizeAdjustment(true)
                    .contentBlocking(contentBlocking)
                    .build();
            runtime = GeckoRuntime.create(context.getApplicationContext(), settings);
            runtime.setAutocompleteStorageDelegate(siteAccounts);
            fontsReady = pageFonts().connect(runtime.getWebExtensionController());
        }
        return runtime;
    }

    private void open(Tab tab) {
        GeckoRuntime geckoRuntime = runtime();
        GeckoSession session = new GeckoSession(new GeckoSessionSettings.Builder()
                .usePrivateMode(tab.privateMode)
                .useTrackingProtection(true)
                .build());
        tab.session = session;
        session.setPermissionDelegate(sitePermissions.delegate(tab));
        session.setPromptDelegate(prompts);
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override
            public void onLocationChange(GeckoSession source, String url,
                    List<GeckoSession.PermissionDelegate.ContentPermission> perms,
                    Boolean hasUserGesture) {
                if (tab.session != source || !isWebUrl(url)) return;
                tab.url = url;
                listener.changed(tab);
            }

            @Override
            public void onCanGoBack(GeckoSession source, boolean value) {
                if (tab.session == source) tab.canGoBack = value;
            }

            @Override
            public void onCanGoForward(GeckoSession source, boolean value) {
                if (tab.session == source) tab.canGoForward = value;
            }

            @Override
            public GeckoResult<org.mozilla.geckoview.AllowOrDeny> onLoadRequest(
                    GeckoSession source, LoadRequest request) {
                if (isWebUrl(request.uri) || "about:blank".equals(request.uri)) return null;
                return GeckoResult.deny();
            }

            @Override
            public GeckoResult<GeckoSession> onNewSession(GeckoSession source, String url) {
                if (isWebUrl(url)) view().post(() -> {
                    if (current == tab && tab.session == source) listener.openPopup(tab, url);
                });
                return null;
            }

            @Override
            public GeckoResult<String> onLoadError(GeckoSession source, String uri,
                    WebRequestError error) {
                if (current == tab && tab.session == source) {
                    listener.error(tab, AppLanguage.text("Страница не загрузилась. Проверьте адрес и подключение."));
                }
                return null;
            }
        });
        session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override
            public void onPageStart(GeckoSession source, String url) {
                if (tab.session != source) return;
                tab.progress = 4;
                tab.lastVisitedUrl = null;
                listener.changed(tab);
            }

            @Override
            public void onProgressChange(GeckoSession source, int progress) {
                if (tab.session != source) return;
                tab.progress = progress;
                listener.changed(tab);
            }

            @Override
            public void onPageStop(GeckoSession source, boolean success) {
                if (tab.session != source) return;
                tab.progress = 100;
                if (success) listener.pageLoaded(tab);
                listener.changed(tab);
            }

            @Override
            public void onSessionStateChange(GeckoSession source, GeckoSession.SessionState state) {
                if (tab.session == source && stateMatchesUrl(state, tab.url)) {
                    tab.state = state;
                }
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onExternalResponse(GeckoSession source, org.mozilla.geckoview.WebResponse response) {
                if (current == tab && tab.session == source) listener.download(tab, response);
                else if (response.body != null) try { response.body.close(); } catch (java.io.IOException ignored) {}
            }
            @Override
            public void onTitleChange(GeckoSession source, String title) {
                if (tab.session != source || TextUtils.isEmpty(title)) return;
                tab.title = title;
                listener.changed(tab);
            }

            @Override
            public void onFullScreen(GeckoSession source, boolean enabled) {
                if (current == tab && tab.session == source) listener.fullScreen(enabled);
            }

            @Override
            public void onCrash(GeckoSession source) {
                if (tab.session != source) return;
                boolean visible = current == tab;
                close(tab);
                if (visible) listener.error(tab, AppLanguage.text("Процесс страницы остановился. Нажмите обновить."));
            }
        });
        session.open(geckoRuntime);
    }

    private static boolean stateMatchesUrl(GeckoSession.SessionState state, String url) {
        int size = state.size();
        if (size == 0) return false;
        int index = state.getCurrentIndex();
        return index >= 0 && index < size && url.equals(state.get(index).getUri());
    }

    static boolean isWebUrl(String url) {
        if (url == null) return false;
        Uri uri = Uri.parse(url);
        return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                && !TextUtils.isEmpty(uri.getHost());
    }
}
