package com.ramora.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.SeekBar;
import android.widget.VideoView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.Autocomplete;
import org.mozilla.geckoview.ContentBlocking.CookieBehavior;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSession.PromptDelegate;

public final class BrowserActivity extends Activity implements BrowserEngine.Listener {
    private static final int PAPER = 0xffecf8f0;
    private static final int MUTED = 0xffa0b9ac;
    private static final int VIDEO_PICKER = 41;
    private static final int WEB_PICKER = 42;
    private static final int ICON_PICKER = 43;
    private static final int FONT_PICKER = 44;
    private static final int EXPORT_TRANSFER = 612;
    private static final int MAX_TABS = 40;

    private record Provider(String name, String info, String mark, int color, String url) {}
    private static final Provider[] PROVIDERS = {
        new Provider("DeepSeek", AppLanguage.text("Код, математика и анализ"), "DS", 0xffb1c5ff, "https://chat.deepseek.com/"),
        new Provider("ChatGPT", AppLanguage.text("Тексты, идеи и вопросы"), "G", 0xff67f7a9, "https://chatgpt.com/"),
        new Provider("Claude", AppLanguage.text("Письмо и работа с текстом"), "C", 0xffffc1a4, "https://claude.ai/"),
        new Provider("Gemini", AppLanguage.text("Помощник Google"), "✦", 0xffbdcaff, "https://gemini.google.com/"),
        new Provider("Perplexity", AppLanguage.text("Поиск с источниками"), "P", 0xff7bece2, "https://www.perplexity.ai/"),
        new Provider("Kimi", AppLanguage.text("Длинный контекст и анализ"), "K", 0xffe1c5ff, "https://kimi.moonshot.cn/")
    };

    private final ArrayList<BrowserEngine.Tab> tabs = new ArrayList<>();
    private final LinkedHashMap<Integer, BrowserEngine.Tab> aiTabs = new LinkedHashMap<>(8, .75f, true);
    private final ArrayList<BrowserEngine.Tab> recent = new ArrayList<>();
    private final BroadcastReceiver powerChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { updateVideo(); }
    };
    private SharedPreferences preferences;
    private BrowserEngine engine;
    private SiteAccounts siteAccounts;
    private SitePermissions sitePermissions;
    private TransferStore transferStore;
    private LinearLayout transferList;
    private String transferCategory, exportTransfer;
    private boolean savingPdf;
    private final Runnable refreshTransfers = new Runnable() {
        @Override public void run() {
            if (transferList == null || transferList.getParent() == null || overlay.getVisibility() != View.VISIBLE) return;
            renderTransfers(); root.postDelayed(this, 1000);
        }
    };
    private BrowserShelf shelf;
    private BrowserAppearance appearance;
    private BrowserAppearance.Theme theme;
    private Bitmap customIcon;
    private boolean reopenCustomization;
    private boolean libraryOpen;
    private String historyQuery = "";
    private int cookieBehavior;
    private boolean clearingSiteData;
    private boolean showAurora;
    private BrowserEngine.Tab selected;
    private BrowserEngine.Tab current;
    private FrameLayout root, home, webHost, overlay, brandSlot;
    private LinearLayout toolbar, aiHeader, navigation, homeTabs;
    private LinearLayout homeNews;
    private WeatherWidget weather;
    private int newsRequest;
    private String lastNewsStatus = AppLanguage.text("Проверка лент ещё не завершена");
    private String lastDiagnostics = AppLanguage.text("Диагностика ещё не запускалась");
    private boolean diagnosticsRunning;
    private ImageView wallpaperPhoto;
    private EditText homeAddress, webAddress;
    private ProgressBar loading;
    private TextView tabNavLabel, aiTitle, webError;
    private VideoWallpaper video;
    private View refresh;
    private Uri videoUri;
    private boolean economy, resumed, lowMemoryVideo, fullScreen;
    private boolean showHome = true;
    private boolean aiHistoryOpen;
    private Runnable suggestionsTask;
    private CropEditor cropEditor;
    private final ArrayList<View> dockViews = new ArrayList<>();
    private int activeDock;
    private int selectedAi;
    private String selectedModel = AppLanguage.text("Авто");
    private String aiDraft = "";
    private String notesQuery = "";
    private boolean historySearchOpen;
    private final java.util.Set<String> expandedHistory = new java.util.HashSet<>();
    private Runnable overlayBack;
    private int aiCompanyFilter = -1;
    private String appliedLanguage;
    private boolean reopenLanguage;
    private final BroadcastReceiver simChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { if (resumed) checkSimLanguage(); }
    };
    private PromptDelegate.FilePrompt filePrompt;
    private GeckoResult<PromptDelegate.PromptResponse> fileResult;

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(AppLanguage.wrap(base)); }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("browser", MODE_PRIVATE);
        appliedLanguage = AppLanguage.current();
        if (state != null) exportTransfer = state.getString("exportTransfer");
        selectedAi = Math.max(0, Math.min(PROVIDERS.length - 1, preferences.getInt("selectedAi", 0)));
        selectedModel = preferences.getString("selectedModel", AppLanguage.text("Авто"));
        shelf = new BrowserShelf(getSharedPreferences("library", MODE_PRIVATE));
        appearance = new BrowserAppearance(this);
        appearance.ensureLauncherAvailable();
        int themeIndex = preferences.getInt("theme", 0);
        theme = BrowserAppearance.THEMES[Math.max(0, Math.min(themeIndex, BrowserAppearance.THEMES.length - 1))];
        if (preferences.contains("customColor")) theme = BrowserAppearance.customTheme(preferences.getInt("customColor", theme.accent()));
        customIcon = appearance.customIcon();
        getWindow().setStatusBarColor(theme.base());
        getWindow().setNavigationBarColor(theme.base());
        economy = preferences.getBoolean("economy", true);
        String savedVideo = preferences.getString("wallpaper", null);
        videoUri = savedVideo == null ? null : Uri.parse(savedVideo);
        showAurora = true;
        cookieBehavior = preferences.getInt("cookieBehavior", CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS);
        restoreTabs();
        siteAccounts = new SiteAccounts(getApplicationContext());
        sitePermissions = new SitePermissions(this, theme);
        transferStore = new TransferStore(this);
        engine = new BrowserEngine(this, this, new BrowserPrompts(), siteAccounts, cookieBehavior, sitePermissions);
        engine.pageFonts().setSystemTypeface(new TextView(this).getTypeface());
        buildInterface();
        video.setCrop(preferences.getFloat("videoX", 0), preferences.getFloat("videoY", 0), preferences.getFloat("videoZoom", 1));
        registerReceiver(powerChanges, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(simChanges, new IntentFilter("android.intent.action.SIM_STATE_CHANGED"), Context.RECEIVER_EXPORTED);
        else registerReceiver(simChanges, new IntentFilter("android.intent.action.SIM_STATE_CHANGED"));
        if (state == null) handleIntent(getIntent());
        else if (state.getBoolean("reopenLanguage")) showLanguageSettings();
        else if (state.getBoolean("reopenCustomization")) showCustomization();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("reopenCustomization", reopenCustomization);
        state.putBoolean("reopenLanguage", reopenLanguage);
        state.putString("exportTransfer", exportTransfer);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if ("com.ramora.OFFLINE".equals(intent.getAction())) { showTransfers("offline"); return; }
        if ("com.ramora.DOWNLOADS".equals(intent.getAction())) { showTransfers("download"); return; }
        if ("com.ramora.NOTES".equals(intent.getAction())) { showLibrary(true); return; }
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && BrowserEngine.isWebUrl(intent.getDataString())) {
            openSite(intent.getDataString(), true);
        }
    }

    private void buildInterface() {
        root = new FrameLayout(this);
        root.setBackgroundColor(theme.base());
        root.setFocusableInTouchMode(true);
        LinearLayout layout = column();
        root.addView(layout, frame(-1, -1, Gravity.TOP));

        aiHeader = row();
        aiHeader.setPadding(dp(8), 0, dp(8), 0);
        aiHeader.setBackgroundColor(theme.tile());
        aiHeader.addView(iconButton("back", AppLanguage.text("Вернуться к странице"), theme.accent(), this::returnFromAi), linear(48, 48));
        aiTitle = label("", 15, PAPER, true);
        aiHeader.addView(aiTitle, new LinearLayout.LayoutParams(0, -2, 1));
        aiHeader.addView(iconButton("ai", AppLanguage.text("Выбрать ИИ-помощника"), theme.accent(), this::showAiDrawer), linear(48, 48));
        aiHeader.setVisibility(View.GONE);
        layout.addView(aiHeader, linear(-1, 48));

        toolbar = row();
        toolbar.setPadding(dp(8), dp(5), dp(8), dp(5));
        toolbar.setBackgroundColor(theme.base());
        toolbar.addView(iconButton("back", AppLanguage.text("Назад"), PAPER, this::back), linear(44, 48));
        LinearLayout addressContainer = row();
        addressContainer.setBackground(shape(theme.tile(), 15, theme.stroke()));
        addressContainer.addView(new LineIcon(this, "globe", MUTED, 17), linear(32, 44));
        webAddress = address(AppLanguage.text("Адрес или поиск"), 14);
        addressContainer.addView(webAddress, new LinearLayout.LayoutParams(0, dp(44), 1));
        refresh = iconButton("refresh", AppLanguage.text("Обновить страницу"), theme.accent(), this::reload);
        addressContainer.addView(refresh, linear(44, 44));
        toolbar.addView(addressContainer, new LinearLayout.LayoutParams(0, dp(46), 1));
        toolbar.addView(iconButton("menu", AppLanguage.text("Меню страницы"), PAPER, this::showPageMenu), linear(44, 48));
        toolbar.setVisibility(View.GONE);

        loading = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        loading.setProgressTintList(ColorStateList.valueOf(theme.accent()));
        loading.setProgressBackgroundTintList(ColorStateList.valueOf(theme.tile()));
        loading.setVisibility(View.GONE);
        layout.addView(loading, linear(-1, 3));

        FrameLayout body = new FrameLayout(this);
        layout.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        webHost = new FrameLayout(this);
        webHost.setVisibility(View.GONE);
        body.addView(webHost, frame(-1, -1, Gravity.TOP));
        webError = label("", 15, PAPER, false);
        webError.setGravity(Gravity.CENTER);
        webError.setBackgroundColor(theme.base());
        webError.setPadding(dp(24), dp(20), dp(24), dp(20));
        webError.setVisibility(View.GONE);
        webHost.addView(webError, frame(-1, -1, Gravity.CENTER));
        home = new FrameLayout(this);
        body.addView(home, frame(-1, -1, Gravity.TOP));
        buildHome();
        layout.addView(toolbar, linear(-1, 58));

        navigation = row();
        navigation.setPadding(dp(9), dp(5), dp(9), dp(5));
        navigation.setBackgroundColor(theme.base());
        addNav("home", AppLanguage.text("Главная"), this::goHome, false);
        tabNavLabel = addNav("tools", AppLanguage.text("Сервисы"), this::showTools, false);
        addNav("ai", AppLanguage.text("ИИ"), this::showAiDrawer, true);
        addNav("history", AppLanguage.text("История"), () -> showLibrary(false), false);
        addNav("profile", AppLanguage.text("Профиль"), this::showProfile, false);
        layout.addView(navigation, linear(-1, 66));

        overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        root.addView(overlay, frame(-1, -1, Gravity.TOP));
        setContentView(root);
        updateControls();
    }

    private void buildHome() {
        wallpaperPhoto = new ImageView(this);
        wallpaperPhoto.setImageDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{theme.base(), theme.stroke(), theme.panel()}));
        wallpaperPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaperPhoto.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        wallpaperPhoto.setVisibility(showAurora ? View.VISIBLE : View.INVISIBLE);
        home.setBackgroundColor(theme.base());
        home.addView(wallpaperPhoto, frame(-1, -1, Gravity.TOP));
        video = new VideoWallpaper(this, () -> {
            lowMemoryVideo = true;
            toast(AppLanguage.text("Не удалось воспроизвести это видео"));
        });
        home.addView(video, frame(-1, -1, Gravity.TOP));
        View tint = new View(this);
        tint.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xd0000000 | (theme.base() & 0x00ffffff), 0x76000000 | (theme.base() & 0x00ffffff), 0x14000000 | (theme.base() & 0x00ffffff), 0x99000000 | (theme.base() & 0x00ffffff)}));
        home.addView(tint, frame(-1, -1, Gravity.TOP));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        home.addView(scroll, frame(-1, -1, Gravity.TOP));
        LinearLayout content = column();
        content.setPadding(dp(18), dp(14), dp(18), dp(18));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout top = row();
        top.addView(brandIcon(), linear(34, 34));
        TextView wordmark = label("RAMora", 21, PAPER, true);
        SpannableString title = new SpannableString("RAMora");
        title.setSpan(new ForegroundColorSpan(theme.accent()), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        wordmark.setText(title);
        LinearLayout.LayoutParams brandSize = new LinearLayout.LayoutParams(0, -2, 1);
        brandSize.leftMargin = dp(9);
        top.addView(wordmark, brandSize);
        content.addView(top, linear(-1, 40));
        addSpace(content, 15);

        LinearLayout search = row();
        search.setBackground(shape(theme.tile(), 19, theme.stroke()));
        search.addView(new LineIcon(this, "search", theme.accent(), 22), linear(44, 54));
        homeAddress = address(BrowserSearch.selected(preferences).name() + AppLanguage.text(" · поиск или адрес"), 15);
        search.addView(homeAddress, new LinearLayout.LayoutParams(0, dp(54), 1));
        FrameLayout go = iconButton("arrow", AppLanguage.text("Перейти"), theme.base(), () -> submit(homeAddress));
        go.setBackground(clickBackground(theme.accent(), 13, 0));
        LinearLayout.LayoutParams goSize = linear(40, 40);
        goSize.rightMargin = dp(7);
        search.addView(go, goSize);
        content.addView(search, linear(-1, 57));
        LinearLayout suggestions = column();
        content.addView(suggestions, linear(-1, -2));
        homeAddress.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (suggestionsTask != null) homeAddress.removeCallbacks(suggestionsTask);
                suggestions.removeAllViews();
                String query = s.toString().trim().toLowerCase(Locale.ROOT);
                if (query.length() < 2) return;
                int found = 0;
                for (BrowserShelf.Visit visit : shelf.visits()) {
                    if (!(visit.title() + " " + visit.url()).toLowerCase(Locale.ROOT).contains(query)) continue;
                    String url = visit.url();
                    addAction(suggestions, "history", visit.title().isEmpty() ? url : visit.title(), () -> openSite(url, true));
                    if (++found == 4) break;
                }
                addAction(suggestions, "search", AppLanguage.text("Искать: ") + s, () -> submit(homeAddress));
                suggestionsTask = () -> loadSearchSuggestions(query, suggestions);
                homeAddress.postDelayed(suggestionsTask, 350);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        addSpace(content, 24);

        weather = new WeatherWidget(this, theme);
        weather.onCountryChanged(() -> { if (homeNews != null) loadNews(homeNews); });
        weather.setTextColor(PAPER); weather.setBackground(shape(theme.tile(), 16, theme.stroke()));
        content.addView(weather, linear(-1, -2));
        addSpace(content, 16);
        weather.refresh();
        content.addView(label(AppLanguage.text("Новости"), 24, PAPER, true), linear(-1, 38));
        content.addView(label(AppLanguage.text("Наука, технологии и культура"), 13, MUTED, false), linear(-1, 25));
        addSpace(content, 10);
        LinearLayout newsList = column();
        homeNews = newsList;
        newsList.setVisibility(preferences.getBoolean("newsEnabled", true) ? View.VISIBLE : View.GONE);
        content.addView(newsList, linear(-1, -2));
        addNewsCards(newsList);
        loadNews(newsList);
        homeTabs = column(); // вкладки доступны только в отдельном разделе
    }

    private void loadSearchSuggestions(String query, LinearLayout list) {
        if (selected != null && selected.privateMode) return;
        if (!preferences.getBoolean("suggestions", true)) return;
        if (!BrowserSearch.selected(preferences).name().equals("Google")) return;
        new Thread(() -> {
            try {
                String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
                HttpURLConnection connection = (HttpURLConnection) new URL("https://suggestqueries.google.com/complete/search?client=firefox&q=" + encoded).openConnection();
                connection.setConnectTimeout(3500);
                connection.setReadTimeout(3500);
                String data;
                try (java.io.InputStream stream = connection.getInputStream(); java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                    byte[] buffer = new byte[1024]; int count;
                    while (bytes.size() < 8192 && (count = stream.read(buffer, 0, Math.min(buffer.length, 8192 - bytes.size()))) != -1) bytes.write(buffer, 0, count);
                    data = bytes.toString("UTF-8");
                } finally { connection.disconnect(); }
                JSONArray matches = new JSONArray(data).getJSONArray(1);
                runOnUiThread(() -> {
                    if (!homeAddress.getText().toString().trim().equalsIgnoreCase(query)) return;
                    for (int i = 0; i < Math.min(4, matches.length()); i++) {
                        String suggestion = matches.optString(i);
                        if (!suggestion.isEmpty()) addAction(list, "search", suggestion, () -> { homeAddress.setText(suggestion); submit(homeAddress); });
                    }
                });
            } catch (Exception ignored) {
                // Local history suggestions remain available without network access.
            }
        }, "RAMora suggestions").start();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == SitePermissions.REQUEST && sitePermissions != null) { sitePermissions.onResult(); return; }
        if (requestCode == 88 && weather != null) {
            if (checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) weather.refresh();
            else weather.setText(AppLanguage.text("Погода · геолокация не разрешена"));
        }
    }

    private void addNewsCards(LinearLayout content) {
        renderNews(content, NewsService.country(this), new ArrayList<>());
    }

    private void renderNews(LinearLayout list, String country, java.util.List<NewsService.Article> articles) {
        list.removeAllViews();
        for (boolean local : new boolean[]{true, false}) {
            addSpace(list, 10);
            list.addView(label(local ? NewsService.label(country) : AppLanguage.text("Мировые новости"), 22, PAPER, true), linear(-1, 44));
            int shown = 0;
            for (NewsService.Article item : articles) {
                if (item.local() != local) continue;
                LinearLayout card = column(); card.setPadding(dp(14), dp(12), dp(14), dp(12));
                card.setBackground(clickBackground(theme.panel(), 16, theme.stroke()));
                card.addView(label(item.source(), 12, theme.accent(), true)); addSpace(card, 5);
                card.addView(label(item.title(), 16, PAPER, true));
                makeButton(card, item.title(), () -> openSite(item.url(), true));
                list.addView(card, linear(-1, -2)); addSpace(list, 8); shown++;
            }
            if (shown == 0) {
                list.addView(label(AppLanguage.text("Лента загружается или недоступна. Можно открыть СМИ:"), 12, MUTED, false));
                for (NewsService.Source source : NewsService.sources(country)) if (source.local() == local)
                    addAction(list, "globe", source.name(), () -> openSite(source.home(), true));
            }
        }
    }

    private void loadNews(LinearLayout list) {
        if (!preferences.getBoolean("newsEnabled", true)) return;
        String country = NewsService.country(this);
        int request = ++newsRequest;
        ArrayList<NewsService.Article> cached = new ArrayList<>();
        try {
            JSONArray entries = new JSONArray(preferences.getString("newsCache_" + country, "[]"));
            for (int i = 0; i < entries.length(); i++) {
                JSONObject item = entries.getJSONObject(i);
                if (BrowserEngine.isWebUrl(item.optString("url"))) cached.add(new NewsService.Article(item.getString("source"), item.getString("title"), item.getString("url"), item.getBoolean("local")));
            }
        } catch (JSONException ignored) {}
        renderNews(list, country, cached);
        new Thread(() -> {
            java.util.Map<NewsService.Source, NewsService.Feed> feeds = NewsService.fetch(country);
            ArrayList<NewsService.Article> fresh = new ArrayList<>();
            StringBuilder status = new StringBuilder(AppLanguage.text("Регион: ") + country + "\n");
            for (java.util.Map.Entry<NewsService.Source, NewsService.Feed> entry : feeds.entrySet()) {
                fresh.addAll(entry.getValue().articles());
                status.append(entry.getKey().name()).append(": ").append(entry.getValue().status()).append("\n");
                if (entry.getValue().articles().isEmpty()) for (NewsService.Article article : cached)
                    if (article.source().equals(entry.getKey().name())) fresh.add(article);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || request != newsRequest) return;
                lastNewsStatus = status.toString();
                renderNews(list, country, fresh);
                JSONArray entries = new JSONArray();
                for (NewsService.Article article : fresh) {
                    try { entries.put(new JSONObject().put("source", article.source()).put("title", article.title()).put("url", article.url()).put("local", article.local())); }
                    catch (JSONException ignored) {}
                }
                preferences.edit().putString("newsCache_" + country, entries.toString()).apply();
            });
        }, "RAMora regional news").start();
    }

    private TextView addNav(String icon, String caption, Runnable action, boolean accent) {
        int index = dockViews.size();
        TextView label = addDockItem(navigation, icon, caption, () -> { selectDock(index); action.run(); }, false);
        dockViews.add(navigation.getChildAt(index));
        selectDock(activeDock);
        return label;
    }

    private void selectDock(int index) {
        activeDock = index;
        for (int i = 0; i < dockViews.size(); i++) {
            LinearLayout item = (LinearLayout) dockViews.get(i);
            item.setBackground(clickBackground(Color.TRANSPARENT, 14, 0));
            item.getChildAt(0).setBackground(shape(i == index ? theme.tile() : Color.TRANSPARENT, 14, i == index ? theme.stroke() : 0));
            ((TextView) item.getChildAt(1)).setTextColor(i == index ? theme.accent() : MUTED);
        }
    }

    private TextView addDockItem(LinearLayout dock, String icon, String caption,
            Runnable action, boolean accent) {
        LinearLayout item = column();
        item.setGravity(Gravity.CENTER);
        item.setBackground(clickBackground(Color.TRANSPARENT, 14, 0));
        LineIcon glyph = new LineIcon(this, icon, PAPER, 22);
        glyph.setBackground(shape(accent ? theme.tile() : Color.TRANSPARENT, 14, accent ? theme.stroke() : 0));
        item.addView(glyph, linear(46, 34));
        TextView text = label(caption, 10, accent ? theme.accent() : MUTED, accent);
        item.addView(text, linear(-2, -2));
        makeButton(item, caption, action);
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(0, -1, 1);
        position.setMargins(dp(2), 0, dp(2), 0);
        dock.addView(item, position);
        return text;
    }

    private void addMainDock(LinearLayout dock) {
        dock.setPadding(dp(9), dp(5), dp(9), dp(5));
        dock.setBackgroundColor(theme.base());
        addDockItem(dock, "home", AppLanguage.text("Главная"), this::goHome, activeDock == 0);
        addDockItem(dock, "tools", AppLanguage.text("Сервисы"), this::showTools, activeDock == 1);
        addDockItem(dock, "ai", AppLanguage.text("ИИ"), this::showAiScreen, activeDock == 2);
        addDockItem(dock, "history", AppLanguage.text("История"), () -> { selectDock(3); showLibrary(false); }, activeDock == 3);
        addDockItem(dock, "profile", AppLanguage.text("Профиль"), this::showProfile, activeDock == 4);
    }

    private void renderHomeTabs() {
        homeTabs.removeAllViews();
        if (tabs.isEmpty()) {
            LinearLayout empty = column();
            empty.setPadding(dp(14), dp(15), dp(14), dp(15));
            empty.setBackground(shape(theme.panel(), 17, theme.stroke()));
            empty.addView(label(AppLanguage.text("Здесь будут ваши вкладки"), 16, PAPER, true));
            addSpace(empty, 7);
            empty.addView(label(AppLanguage.text("Откройте сайт через поиск или добавьте вкладку."), 13, MUTED, false));
            addSpace(empty, 14);
            empty.addView(chip("globe", AppLanguage.text("Википедия"), () -> openSite("https://ru.wikipedia.org/", true)), linear(-2, 38));
            homeTabs.addView(empty, linear(-1, -2));
            return;
        }
        for (int i = tabs.size() - 1; i >= 0; i--) {
            addTabRow(homeTabs, tabs.get(i), false);
        }
    }

    private void startNewTab() {
        if (tabs.size() >= MAX_TABS) {
            toast(AppLanguage.text("Закройте одну из вкладок"));
            return;
        }
        selected = null;
        goHome();
        homeAddress.requestFocus();
        getSystemService(InputMethodManager.class).showSoftInput(homeAddress, InputMethodManager.SHOW_IMPLICIT);
    }

    private void updateControls() {
        tabNavLabel.setText(AppLanguage.text("Сервисы"));
        if (current != null && !showHome) {
            boolean inProgress = current.progress < 100;
            loading.setVisibility(inProgress && !fullScreen ? View.VISIBLE : View.GONE);
            loading.setProgress(current.progress);
            refresh.setContentDescription(inProgress ? AppLanguage.text("Остановить загрузку") : AppLanguage.text("Обновить страницу"));
            if (!webAddress.hasFocus()) webAddress.setText(current.url);
        }
    }

    private void submit(EditText field) {
        String input = field.getText().toString().trim();
        if (input.isEmpty()) return;
        String lower = input.toLowerCase(Locale.ROOT);
        String url;
        if (BrowserEngine.isWebUrl(input)) {
            url = input;
        } else if (lower.matches("^https?://.*")) {
            toast(AppLanguage.text("Проверьте адрес сайта"));
            return;
        } else if (!input.matches(".*\\s.*") &&
                (input.contains(".") || input.matches("(?i)^localhost(?::[0-9]+)?(?:/.*)?$"))
                && BrowserEngine.isWebUrl("https://" + input)) {
            url = "https://" + input;
        } else {
            url = BrowserSearch.url(preferences, input);
            if (preferences.getBoolean("saveHistory", true) && (selected == null || !selected.privateMode)) shelf.search(input, url);
        }
        clearFocus();
        if (field == homeAddress) {
            field.setText("");
            openSite(url, true);
        } else if (current != null && current.provider >= 0) {
            if (!addTab(url)) return;
            display(selected, true);
        } else {
            openSite(url, false);
        }
    }

    private void openSite(String url, boolean fresh) {
        if (clearingSiteData) return;
        if (preferences.getBoolean("httpsOnly", false) && url.startsWith("http://")) url = "https://" + url.substring(7);
        if ((fresh || selected == null) && !addTab(url)) return;
        selected.url = url;
        selected.title = "";
        display(selected, true);
    }

    private boolean addTab(String url) {
        return addTab(url, selected != null && selected.privateMode);
    }

    private boolean addTab(String url, boolean privateMode) {
        if (tabs.size() >= MAX_TABS) {
            toast(AppLanguage.text("Закройте одну из вкладок"));
            return false;
        }
        selected = new BrowserEngine.Tab(url, -1);
        selected.privateMode = privateMode;
        tabs.add(selected);
        return true;
    }

    private void openAi(int provider) {
        if (clearingSiteData) return;
        if (!preferences.getBoolean("ai_signed_in_" + provider, false)) {
            new RamoraDialog(this, theme).setTitle(AppLanguage.text("Вход в ") + PROVIDERS[provider].name())
                    .setMessage(AppLanguage.text("Чтобы пользоваться этим ИИ, войдите в аккаунт сервиса. RAMora откроет официальный сайт, пароль останется у выбранного сервиса."))
                    .setNegativeButton(AppLanguage.text("Позже"), null)
                    .setPositiveButton(AppLanguage.text("Войти"), (dialog, which) -> displayProvider(provider))
                    .show();
            return;
        }
        displayProvider(provider);
    }

    private void displayProvider(int provider) {
        BrowserEngine.Tab tab = aiTabs.get(provider);
        if (tab == null) {
            tab = new BrowserEngine.Tab(PROVIDERS[provider].url(), provider);
            aiTabs.put(provider, tab);
        }
        display(tab, false);
    }

    private void display(BrowserEngine.Tab tab, boolean navigate) {
        if (clearingSiteData) return;
        closeOverlay();
        clearFocus();
        showHome = false;
        current = tab;
        updateVideo();
        home.setVisibility(View.GONE);
        toolbar.setVisibility(View.VISIBLE);
        aiHeader.setVisibility(tab.provider < 0 ? View.GONE : View.VISIBLE);
        if (tab.provider >= 0) aiTitle.setText(PROVIDERS[tab.provider].name());
        webError.setVisibility(View.GONE);
        webHost.setVisibility(View.VISIBLE);
        View gecko = engine.view();
        if (gecko.getParent() == null) webHost.addView(gecko, 0, frame(-1, -1, Gravity.TOP));
        tab.progress = navigate || tab.session == null ? 4 : tab.progress;
        engine.show(tab, economy, navigate);
        recent.remove(tab);
        recent.add(tab);
        trimSessions(economy ? 1 : 3);
        updateControls();
        persistTabs();
    }

    private void goHome() {
        selectDock(0);
        closeOverlay();
        clearFocus();
        if (fullScreen) fullScreen(false);
        engine.hide(economy);
        current = null;
        showHome = true;
        toolbar.setVisibility(View.GONE);
        aiHeader.setVisibility(View.GONE);
        loading.setVisibility(View.GONE);
        webHost.setVisibility(View.GONE);
        home.setVisibility(View.VISIBLE);
        home.animate().cancel();
        home.setAlpha(0f);
        home.setTranslationY(dp(12));
        home.animate().alpha(1f).translationY(0).setDuration(preferences.getBoolean("animations", true) ? 220 : 0).start();
        if (homeTabs.getParent() != null) renderHomeTabs();
        updateControls();
        updateVideo();
    }

    private void returnFromAi() {
        if (selected == null) goHome();
        else display(selected, false);
    }

    private void reload() {
        if (current == null) return;
        if (current.session == null) {
            display(current, false);
        } else if (current.progress < 100 && webError.getVisibility() != View.VISIBLE) {
            current.session.stop();
            current.progress = 100;
            updateControls();
        } else {
            webError.setVisibility(View.GONE);
            current.session.reload();
        }
    }

    @Override
    public void changed(BrowserEngine.Tab tab) {
        if (tab == current) updateControls();
        if (tab.provider == -1 && !tab.privateMode && tab.progress == 100) {
            persistTabs();
            if (tab.url.equals(tab.lastVisitedUrl) && !tab.title.isEmpty()) {
                shelf.updateTitle(tab.url, tab.title);
            }
        }
    }

    @Override
    public void pageLoaded(BrowserEngine.Tab tab) {
        if (tab.provider >= 0 || tab.privateMode || !preferences.getBoolean("saveHistory", true)) return;
        tab.lastVisitedUrl = tab.url;
        shelf.visit(tab.url, tab.title);
    }

    @Override
    public void openPopup(BrowserEngine.Tab parent, String location) {
        if (parent == current && addTab(location, parent.privateMode)) display(selected, true);
    }

    @Override
    public void fullScreen(boolean enabled) {
        fullScreen = enabled;
        toolbar.setVisibility(enabled || showHome ? View.GONE : View.VISIBLE);
        aiHeader.setVisibility(enabled || current == null || current.provider < 0 ? View.GONE : View.VISIBLE);
        navigation.setVisibility(enabled ? View.GONE : View.VISIBLE);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                if (enabled) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.systemBars());
                } else controller.show(WindowInsets.Type.systemBars());
            }
        }
        updateControls();
    }

    @Override
    public void error(BrowserEngine.Tab tab, String message) {
        tab.progress = 100;
        webError.setText(message);
        webError.setVisibility(View.VISIBLE);
        updateControls();
    }

    private void showAiDrawer() {
        showAiScreen();
    }

    private void showAiScreen() {
        closeOverlay(); clearFocus(); selectDock(2);
        overlayBack = this::goHome;
        overlay.setVisibility(View.VISIBLE); overlay.setBackgroundColor(theme.base()); overlay.setOnClickListener(null);
        LinearLayout screen = column(); screen.setPadding(dp(18), dp(12), dp(18), dp(12));
        overlay.addView(screen, frame(-1, -1, Gravity.TOP));
        LinearLayout header = row();
        header.addView(iconButton("menu", AppLanguage.text("Меню чатов"), theme.accent(), this::showAiHistory), linear(48, 48));
        TextView chatHeading = label(AppLanguage.text("Чат"), 18, PAPER, true);
        chatHeading.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(chatHeading, new LinearLayout.LayoutParams(0, dp(48), 1));
        header.addView(iconButton("home", AppLanguage.text("Главная"), theme.accent(), this::goHome), linear(48, 48));
        screen.addView(header, linear(-1, 50));
        View spacer = new View(this); screen.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        screen.addView(label(AppLanguage.text("Привет!\nЧем помочь сегодня?"), 30, PAPER, false), linear(-1, -2));
        addSpace(screen, 22);
        screen.addView(chip("note", AppLanguage.text("Помоги составить план на неделю"), () -> openAi(selectedAi)), linear(-1, 48));
        addSpace(screen, 10);
        screen.addView(chip("ai", AppLanguage.text("Объясни сложную тему простыми словами"), () -> openAi(selectedAi)), linear(-1, 48));
        screen.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout composer = column(); composer.setPadding(dp(12), dp(12), dp(12), dp(12));
        composer.setBackground(shape(theme.tile(), 24, theme.stroke()));
        EditText message = address(AppLanguage.text("Спросите о чём угодно"), 16);
        message.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        message.setMaxLines(5); message.setText(aiDraft);
        message.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { aiDraft = s.toString(); }
            public void afterTextChanged(Editable value) {}
        });
        composer.addView(message, linear(-1, -2));
        addSpace(composer, 12);
        LinearLayout composerActions = row();
        composerActions.addView(chip("ai", AppLanguage.text(selectedModel) + " · " + PROVIDERS[selectedAi].name(), this::showAiProviders), new LinearLayout.LayoutParams(0, dp(42), 1));
        composerActions.addView(iconButton("arrow", AppLanguage.text("Отправить сообщение"), theme.accent(), () -> {
            if (aiDraft.trim().isEmpty()) { message.setError(AppLanguage.text("Введите сообщение")); return; }
            saveAiQuery(aiDraft.trim());
            new RamoraDialog(this, theme).setTitle(AppLanguage.text("Войти в ") + PROVIDERS[selectedAi].name())
                    .setMessage(AppLanguage.text("Для отправки откройте чат сервиса и войдите в аккаунт, если вход ещё не выполнен. Запрос будет скопирован — вставьте его в чат."))
                    .setNegativeButton(AppLanguage.text("Отмена"), null).setPositiveButton(AppLanguage.text("Открыть чат"), (dialog, which) -> {
                        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(AppLanguage.text("Запрос"), aiDraft.trim()));
                        displayProvider(selectedAi);
                    }).show();
        }), linear(44, 44));
        composer.addView(composerActions, linear(-1, 46));
        screen.addView(composer, linear(-1, -2));
        LinearLayout dock = row();
        addMainDock(dock);
        screen.addView(dock, linear(-1, 66));
        animateIn(overlay);
    }

    private void showAiProviders() {
        LinearLayout panel = showPanel(AppLanguage.text("Выбор модели"), false, this::showAiScreen);
        panel.addView(label(AppLanguage.text("Сервис и модель"), 13, MUTED, false));
        addSpace(panel, 12);
        for (int i = 0; i < PROVIDERS.length; i++) {
            final int index = i;
            Provider provider = PROVIDERS[i];
            LinearLayout item = row();
            item.setPadding(dp(15), dp(12), dp(12), dp(12));
            item.setBackground(clickBackground(theme.tile(), 18, selectedAi == i ? theme.accent() : theme.stroke()));
            LinearLayout words = column();
            words.addView(label(provider.name(), 19, PAPER, true));
            addSpace(words, 6);
            words.addView(label(AppLanguage.text(provider.info()), 13, MUTED, false));
            item.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
            item.addView(label(selectedAi == i ? "✓" : "›", 24, theme.accent(), true), linear(28, 40));
            makeButton(item, provider.name(), () -> {
                showCompanyModels(index);
            });
            panel.addView(item, linear(-1, -2));
            addSpace(panel, 3);
        }
        addSpace(panel, 14);
        panel.addView(label(AppLanguage.text("Конкретные модели, подписка, режим рассуждения и остаток лимита доступны после входа в официальный чат выбранного сервиса."), 13, MUTED, false));
        addAction(panel, "profile", AppLanguage.text("Модели моего аккаунта · ") + PROVIDERS[selectedAi].name(), () -> openAi(selectedAi));
        addAction(panel, "back", AppLanguage.text("Вернуться в чат"), this::showAiScreen);
    }

    private void showCompanyModels(int company) {
        LinearLayout panel = showPanel(PROVIDERS[company].name() + AppLanguage.text(" · модели"), false, this::showAiProviders);
        String[][] families = {
            {AppLanguage.text("Авто"), "DeepSeek Chat", AppLanguage.text("DeepSeek · рассуждение")},
            {AppLanguage.text("Авто"), AppLanguage.text("ChatGPT · быстрый ответ"), AppLanguage.text("ChatGPT · рассуждение")},
            {AppLanguage.text("Авто"), "Claude Sonnet", "Claude Opus", "Claude Haiku"},
            {AppLanguage.text("Авто"), "Gemini Flash", "Gemini Pro"},
            {AppLanguage.text("Авто"), AppLanguage.text("Perplexity · поиск"), AppLanguage.text("Perplexity · исследование")},
            {AppLanguage.text("Авто"), AppLanguage.text("Kimi · чат"), AppLanguage.text("Kimi · рассуждение")}
        };
        panel.addView(label(AppLanguage.text("Семейства и режимы. Актуальный список доступных вашему аккаунту моделей подтверждается в чате сервиса после входа."), 12, MUTED, false));
        addSpace(panel, 8);
        for (String model : families[company]) {
            addAction(panel, "ai", model + (selectedAi == company && AppLanguage.source(selectedModel).equals(AppLanguage.source(model)) ? "  ✓" : ""), () -> {
                selectedAi = company; selectedModel = AppLanguage.source(model);
                preferences.edit().putInt("selectedAi", company).putString("selectedModel", selectedModel).apply();
                showAiScreen();
            });
        }
        addAction(panel, "profile", AppLanguage.text("Проверить доступные модели в аккаунте"), () -> openAi(company));
    }

    private void showProviderFeatures(int index) {
        String[] descriptions = {AppLanguage.text("Разбор задач, код и пошаговый анализ."), AppLanguage.text("Голос, изображения и инструменты зависят от аккаунта."), AppLanguage.text("Проекты и артефакты доступны на сайте Claude."), AppLanguage.text("Интеграция сервисов Google и работа с файлами."), AppLanguage.text("Поиск в сети и ответы со ссылками."), AppLanguage.text("Длинный контекст и инструменты Kimi.")};
        new RamoraDialog(this, theme).setTitle(PROVIDERS[index].name()).setMessage(descriptions[index]).setPositiveButton(AppLanguage.text("Понятно"), null).show();
    }

    private void showAiHistory() {
        LinearLayout panel = fullScreenPanel("RAMora AI", this::showAiScreen);
        LinearLayout switcher = row();
        switcher.addView(chip("ai", AppLanguage.text("Чат"), this::showAiScreen), new LinearLayout.LayoutParams(0, dp(44), 1));
        switcher.addView(chip("tools", AppLanguage.text("Инструменты"), this::showTools), new LinearLayout.LayoutParams(0, dp(44), 1));
        panel.addView(switcher, linear(-1, 48));
        addSpace(panel, 15);
        addAction(panel, "plus", AppLanguage.text("Новый чат"), () -> {
            BrowserEngine.Tab old = aiTabs.remove(selectedAi);
            if (old != null) { recent.remove(old); engine.close(old); }
            showAiScreen();
        });
        addAction(panel, "ai", AppLanguage.text("Выбор модели"), this::showAiProviders);
        addAction(panel, "note", AppLanguage.text("Для учёбы"), () -> openSite("https://scholar.google.com/", true));
        addSpace(panel, 25);
        panel.addView(label(AppLanguage.text("Недавние"), 13, MUTED, false));
        addSpace(panel, 12);
        try {
            JSONArray entries = new JSONArray(preferences.getString("ai_queries", "[]"));
            for (int i = entries.length() - 1; i >= 0; i--) {
                String query = entries.getString(i);
                addAction(panel, "ai", query, () -> {
                    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(AppLanguage.text("Запрос"), query));
                    openAi(selectedAi);
                });
            }
        } catch (JSONException ignored) {}
        for (int i = 0; i < PROVIDERS.length; i++) {
            BrowserEngine.Tab tab = aiTabs.get(i);
            int index = i;
            if (tab != null) addAction(panel, "ai", PROVIDERS[i].name() + " · " + (tab.title.isEmpty() ? AppLanguage.text("Чат") : tab.title), () -> displayProvider(index));
        }
        if (aiTabs.isEmpty()) panel.addView(label(AppLanguage.text("Чаты появятся после открытия сервиса"), 14, MUTED, false));
        addSpace(panel, 30);
        addAction(panel, "profile", AppLanguage.text("Аккаунты и настройки"), this::showProfile);
    }

    private void saveAiQuery(String query) {
        try {
            JSONArray old = new JSONArray(preferences.getString("ai_queries", "[]"));
            JSONArray next = new JSONArray();
            for (int i = Math.max(0, old.length() - 49); i < old.length(); i++) next.put(old.getString(i));
            next.put(query);
            preferences.edit().putString("ai_queries", next.toString()).apply();
        } catch (JSONException ignored) {}
    }

    private void animateIn(View view) {
        if (view == overlay) {
            overlay.setAlpha(1f); overlay.setScaleX(1f); overlay.setScaleY(1f);
            if (overlay.getChildCount() == 0) return;
            view = overlay.getChildAt(0);
        }
        if (!preferences.getBoolean("animations", true)) return;
        view.setAlpha(0f); view.setScaleX(.98f); view.setScaleY(.98f);
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start();
    }

    private void showLibrary(boolean notes) {
        clearFocus();
        closeOverlay();
        libraryOpen = true;
        updateVideo();
        root.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        overlay.setBackgroundColor(theme.base());
        overlay.setOnClickListener(null);
        overlay.setVisibility(View.VISIBLE);

        LinearLayout screen = column();
        overlay.addView(screen, frame(-1, -1, Gravity.TOP));
        LinearLayout header = row();
        header.setPadding(dp(18), dp(7), dp(12), dp(3));
        if (!notes) header.addView(iconButton("back", AppLanguage.text("Назад"), PAPER, this::goHome), linear(44, 48));
        TextView heading = label(notes ? AppLanguage.text("Заметки") : AppLanguage.text("История"), notes ? 29 : 21, PAPER, true);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        if (!notes) {
            header.addView(iconButton("search", AppLanguage.text("Поиск по истории"), PAPER, () -> { historySearchOpen = !historySearchOpen; showLibrary(false); }), linear(44, 48));
            header.addView(iconButton("trash", AppLanguage.text("Очистить историю"), PAPER, this::confirmHistoryClear), linear(44, 48));
        }
        screen.addView(header, linear(-1, 62));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = column();
        list.setPadding(dp(17), dp(9), dp(17), dp(14));
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));

        if (!notes) {
            LinearLayout search = row();
            search.setBackground(shape(theme.tile(), 15, theme.stroke()));
            search.addView(new LineIcon(this, "search", theme.accent(), 18), linear(40, 46));
            EditText field = address(AppLanguage.text("Поиск по истории"), 15);
            field.setInputType(InputType.TYPE_CLASS_TEXT);
            field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            field.setOnEditorActionListener((view, action, event) -> {
                if (action != EditorInfo.IME_ACTION_SEARCH) return false;
                clearFocus();
                return true;
            });
            field.setText(historyQuery);
            search.addView(field, new LinearLayout.LayoutParams(0, dp(46), 1));
            LinearLayout.LayoutParams placement = linear(-1, 48);
            placement.setMargins(dp(17), 0, dp(17), dp(4));
            screen.addView(search, placement);
            search.setVisibility(historySearchOpen ? View.VISIBLE : View.GONE);
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                    historyQuery = value.toString();
                    renderHistory(list);
                }
                @Override public void afterTextChanged(Editable value) {}
            });
            renderHistory(list);
        } else {
            EditText searchNotes = address(AppLanguage.text("Поиск по заметкам"), 15);
            searchNotes.setText(notesQuery);
            searchNotes.setBackground(shape(theme.tile(), 15, theme.stroke()));
            screen.addView(searchNotes, linear(-1, 48));
            searchNotes.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                public void onTextChanged(CharSequence s, int start, int before, int count) { notesQuery = s.toString(); renderNotes(list); }
                public void afterTextChanged(Editable text) {}
            });
            renderNotes(list);
        }

        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout dock = row();
        dock.setBackgroundColor(theme.panel());
        dock.setPadding(dp(8), dp(4), dp(8), dp(4));
        addDockItem(dock, "home", AppLanguage.text("В меню"), this::goHome, false);
        addDockItem(dock, "history", AppLanguage.text("История"), () -> showLibrary(false), !notes);
        addDockItem(dock, "plus", AppLanguage.text("Добавить"), this::startNewTab, false);
        addDockItem(dock, "note", AppLanguage.text("Заметки"), () -> showLibrary(true), notes);
        screen.addView(dock, linear(-1, 66));
    }

    private String historyDay(long time) {
        java.util.Calendar today = java.util.Calendar.getInstance();
        today.set(java.util.Calendar.HOUR_OF_DAY, 0); today.set(java.util.Calendar.MINUTE, 0);
        today.set(java.util.Calendar.SECOND, 0); today.set(java.util.Calendar.MILLISECOND, 0);
        if (time >= today.getTimeInMillis()) return AppLanguage.text("Сегодня");
        today.add(java.util.Calendar.DAY_OF_YEAR, -1);
        if (time >= today.getTimeInMillis()) return AppLanguage.text("Вчера");
        return android.text.format.DateFormat.getMediumDateFormat(this).format(new Date(time));
    }

    private void renderHistory(LinearLayout list) {
        list.removeAllViews();
        TextView searches = label(AppLanguage.text("История поиска                         ›"), 16, PAPER, true);
        searches.setPadding(dp(4), dp(14), dp(4), dp(18));
        makeButton(searches, AppLanguage.text("История поиска"), this::showSearchHistory);
        list.addView(searches, linear(-1, -2));
        String query = historyQuery.trim().toLowerCase(Locale.ROOT);
        ArrayList<ArrayList<BrowserShelf.Visit>> groups = new ArrayList<>();
        for (BrowserShelf.Visit visit : shelf.visits()) {
            if (!(visit.title() + " " + visit.url()).toLowerCase(Locale.ROOT).contains(query)) continue;
            String host = Uri.parse(visit.url()).getHost();
            ArrayList<BrowserShelf.Visit> previous = groups.isEmpty() ? null : groups.get(groups.size() - 1);
            if (previous == null || !host.equals(Uri.parse(previous.get(0).url()).getHost())
                    || !historyDay(visit.time()).equals(historyDay(previous.get(0).time()))) {
                previous = new ArrayList<>(); groups.add(previous);
            }
            previous.add(visit);
        }
        String previousDay = "";
        for (ArrayList<BrowserShelf.Visit> group : groups) {
            BrowserShelf.Visit first = group.get(0);
            String day = historyDay(first.time());
            if (!day.equals(previousDay)) {
                previousDay = day; addSpace(list, 16);
                list.addView(label(day, 16, MUTED, true), linear(-1, 32));
            }
            String host = Uri.parse(first.url()).getHost();
            String key = host + first.time();
            boolean expanded = expandedHistory.contains(key);
            String title = group.size() > 1 ? host : first.title().isEmpty() ? host : first.title();
            String detail = group.size() > 1 ? "" : host;
            String trailing = group.size() > 1 ? group.size() + (expanded ? " ▴" : " ▾")
                    : android.text.format.DateFormat.getTimeFormat(this).format(new Date(first.time()));
            addHistoryLine(list, title, detail, first.url(), trailing, () -> {
                if (group.size() == 1) openSite(first.url(), true);
                else { if (!expandedHistory.add(key)) expandedHistory.remove(key); renderHistory(list); }
            }, () -> { for (BrowserShelf.Visit visit : group) shelf.removeVisit(visit); renderHistory(list); });
            if (expanded) for (BrowserShelf.Visit visit : group) {
                addHistoryLine(list, visit.title().isEmpty() ? host : visit.title(), host, visit.url(),
                        android.text.format.DateFormat.getTimeFormat(this).format(new Date(visit.time())),
                        () -> openSite(visit.url(), true), () -> { shelf.removeVisit(visit); renderHistory(list); });
            }
        }
        if (groups.isEmpty()) list.addView(label(query.isEmpty() ? AppLanguage.text("Здесь появятся посещённые сайты") : AppLanguage.text("Совпадений нет"), 15, MUTED, false));
    }

    private void addHistoryLine(LinearLayout list, String title, String subtitle, String url, String trailing, Runnable action, Runnable remove) {
        LinearLayout line = row();
        line.setPadding(0, dp(6), 0, dp(6));
        SiteIcon icon = new SiteIcon(this, url);
        icon.setBackground(shape(theme.tile(), 22, 0));
        line.addView(icon, linear(38, 38));
        LinearLayout words = column(); words.setPadding(dp(12), 0, dp(8), 0);
        TextView heading = label(title, 16, PAPER, true); heading.setSingleLine(); heading.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(heading);
        if (!subtitle.isEmpty()) {
            TextView detail = label(subtitle, 12, MUTED, false); detail.setSingleLine(); detail.setEllipsize(TextUtils.TruncateAt.END); words.addView(detail);
        }
        line.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        TextView time = label(trailing, 12, MUTED, false); line.addView(time, linear(-2, -2));
        line.addView(iconButton("close", AppLanguage.text("Удалить запись"), MUTED, remove), linear(36, 44));
        makeButton(words, title, action); makeButton(icon, title, action); makeButton(time, trailing, action);
        list.addView(line, linear(-1, 70));
    }

    private void showSearchHistory() {
        LinearLayout panel = fullScreenPanel(AppLanguage.text("История поиска"), () -> showLibrary(false));
        String previousDay = "";
        for (BrowserShelf.Visit visit : shelf.searches()) {
            String day = historyDay(visit.time());
            if (!day.equals(previousDay)) { previousDay = day; addSpace(panel, 12); panel.addView(label(day, 16, MUTED, true), linear(-1, 32)); }
            addHistoryLine(panel, visit.title(), Uri.parse(visit.url()).getHost(), visit.url(),
                    android.text.format.DateFormat.getTimeFormat(this).format(new Date(visit.time())),
                    () -> openSite(visit.url(), true), () -> { shelf.removeSearch(visit); showSearchHistory(); });
        }
        if (shelf.searches().isEmpty()) panel.addView(label(AppLanguage.text("Здесь появятся поисковые запросы"), 15, MUTED, false));
    }

    private void confirmHistoryClear() {
        if (shelf.visits().isEmpty() && shelf.searches().isEmpty()) return;
        new RamoraDialog(this, theme).setTitle(AppLanguage.text("Очистить историю?"))
                .setNegativeButton(AppLanguage.text("Отмена"), null)
                .setPositiveButton(AppLanguage.text("Очистить"), (dialog, which) -> {
                    shelf.clearVisits();
                    historyQuery = "";
                    showLibrary(false);
                }).show();
    }

    private void renderNotes(LinearLayout list) {
        list.removeAllViews();
        for (BrowserShelf.Note note : shelf.notes()) {
            if (!note.text().toLowerCase(Locale.ROOT).contains(notesQuery.trim().toLowerCase(Locale.ROOT))) continue;
            String[] lines = note.text().split("\n", 2);
            String title = lines[0];
            String detail = lines.length > 1 ? lines[1] : android.text.format.DateFormat
                    .getMediumDateFormat(this).format(new Date(note.time()));
            addLibraryRow(list, "note", title, detail, () -> editNote(note), AppLanguage.text("Удалить заметку ") + title,
                    () -> new RamoraDialog(this, theme).setTitle(AppLanguage.text("Удалить заметку?"))
                            .setNegativeButton(AppLanguage.text("Отмена"), null)
                            .setPositiveButton(AppLanguage.text("Удалить"), (dialog, which) -> {
                                shelf.removeNote(note);
                                showLibrary(true);
                            }).show());
        }
        if (list.getChildCount() == 0) {
            list.addView(label(notesQuery.isEmpty() ? AppLanguage.text("Здесь будут ваши заметки") : AppLanguage.text("Заметки не найдены"), 15, MUTED, false), linear(-1, -2));
            addSpace(list, 12);
        }
        addAction(list, "plus", AppLanguage.text("Создать заметку"), () -> editNote(null));
    }

    private void addLibraryRow(LinearLayout list, String glyph, String title, String detail,
            Runnable open, String deleteLabel, Runnable delete) {
        LinearLayout item = row();
        item.setPadding(dp(10), 0, dp(4), 0);
        item.setBackground(clickBackground(theme.tile(), 16, theme.stroke()));
        LineIcon badge = new LineIcon(this, glyph, theme.accent(), 23);
        badge.setBackground(shape(theme.panel(), 12, 0));
        item.addView(badge, linear(47, 47));
        LinearLayout words = column();
        words.setPadding(dp(10), 0, dp(4), 0);
        TextView name = label(title, 15, PAPER, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(name, linear(-1, -2));
        addSpace(words, 5);
        TextView subtitle = label(detail, 12, MUTED, false);
        subtitle.setMaxLines(1);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(subtitle, linear(-1, -2));
        item.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        item.addView(iconButton("close", deleteLabel, MUTED, delete), linear(42, 48));
        makeButton(item, title, open);
        list.addView(item, linear(-1, 76));
        addSpace(list, 8);
    }

    private void editNote(BrowserShelf.Note note) {
        if (note == null) {
            LinearLayout panel = showPanel(AppLanguage.text("Новая заметка"), false, () -> showLibrary(true));
            panel.addView(label(AppLanguage.text("Дайте заметке короткое название"), 14, MUTED, false));
            addSpace(panel, 18);
            EditText title = address(AppLanguage.text("Например, идеи на выходные"), 18);
            title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            title.setPadding(dp(16), dp(12), dp(16), dp(12));
            title.setBackground(shape(theme.tile(), 16, theme.stroke()));
            panel.addView(title, linear(-1, 58));
            addSpace(panel, 18);
            addAction(panel, "arrow", AppLanguage.text("Открыть редактор"), () -> {
                String value = title.getText().toString().trim();
                if (value.isEmpty()) { title.setError(AppLanguage.text("Введите название")); return; }
                editNamedNote(null, value);
            });
            addAction(panel, "back", AppLanguage.text("Отмена"), () -> showLibrary(true));
            return;
        }
        editNamedNote(note, note.text().split("\n", 2)[0]);
    }

    private void editNamedNote(BrowserShelf.Note note, String noteTitle) {
        clearFocus();
        closeOverlay();
        overlay.setBackgroundColor(theme.base());
        overlay.setOnClickListener(null);
        overlay.setVisibility(View.VISIBLE);
        LinearLayout editor = column();
        editor.setPadding(dp(20), dp(12), dp(20), dp(18));
        overlay.addView(editor, frame(-1, -1, Gravity.TOP));
        LinearLayout header = row();
        header.addView(iconButton("back", AppLanguage.text("К заметкам"), theme.accent(), () -> showLibrary(true)), linear(48, 48));
        TextView noteHeading = label(noteTitle, 20, PAPER, true);
        noteHeading.setGravity(Gravity.CENTER_VERTICAL); noteHeading.setMaxLines(1); noteHeading.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(noteHeading, new LinearLayout.LayoutParams(0, dp(48), 1));
        editor.addView(header, linear(-1, 52));
        addSpace(editor, 18);
        EditText text = new EditText(this);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setGravity(Gravity.TOP | Gravity.START);
        text.setTextColor(PAPER);
        text.setHintTextColor(MUTED);
        text.setTextSize(17);
        text.setPadding(dp(18), dp(18), dp(18), dp(18));
        text.setBackground(shape(theme.panel(), 20, theme.stroke()));
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(12000)});
        text.setHint(AppLanguage.text("Текст заметки"));
        if (note != null) { String[] parts = note.text().split("\n", 2); if (parts.length > 1) text.setText(parts[1]); }
        editor.addView(text, new LinearLayout.LayoutParams(-1, 0, 1));
        addSpace(editor, 14);
        final long[] reminder = {0};
        addAction(editor, "history", AppLanguage.text("Напомнить в определённое время"), () -> {
            new RamoraDialog(this, theme).setTitle(AppLanguage.text("Формат времени"))
                    .setItems(new String[]{AppLanguage.text("24 часа"), AppLanguage.text("12 часов · AM / PM")}, (dialog, format) -> {
                        java.util.Calendar calendar = java.util.Calendar.getInstance();
                        new android.app.DatePickerDialog(this, R.style.RamoraDialogTheme, (picker, year, month, day) -> {
                            calendar.set(year, month, day);
                            new android.app.TimePickerDialog(this, R.style.RamoraDialogTheme, (clock, hour, minute) -> {
                                calendar.set(java.util.Calendar.HOUR_OF_DAY, hour); calendar.set(java.util.Calendar.MINUTE, minute);
                                calendar.set(java.util.Calendar.SECOND, 0);
                                if (calendar.getTimeInMillis() <= System.currentTimeMillis()) { toast(AppLanguage.text("Выберите время в будущем")); return; }
                                reminder[0] = calendar.getTimeInMillis();
                                if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 77);
                                toast(AppLanguage.text("Напоминание будет добавлено при сохранении"));
                            }, calendar.get(java.util.Calendar.HOUR_OF_DAY), calendar.get(java.util.Calendar.MINUTE), format == 0).show();
                        }, calendar.get(java.util.Calendar.YEAR), calendar.get(java.util.Calendar.MONTH), calendar.get(java.util.Calendar.DAY_OF_MONTH)).show();
                    }).show();
        });
        addAction(editor, "note", AppLanguage.text("Сохранить заметку"), () -> {
                    String value = text.getText().toString().trim();
                    shelf.saveNote(note, noteTitle + "\n" + value);
                    if (reminder[0] > 0) NoteReminder.schedule(this, noteTitle, reminder[0]);
                    showLibrary(true);
                });
    }

    private void showTools() {
        selectDock(1);
        LinearLayout panel = fullScreenPanel(AppLanguage.text("Инструменты"), this::goHome);
        addServiceRow(panel, AppLanguage.text("Переводчик Google"), AppLanguage.text("Перевод текста и сайтов"), "https://translate.google.com/");
        addServiceRow(panel, AppLanguage.text("Читалка · Google Books"), AppLanguage.text("Книги и личная библиотека"), "https://books.google.com/");
        addServiceRow(panel, AppLanguage.text("Умная камера · Google Lens"), AppLanguage.text("Поиск по изображению"), "https://lens.google/");
        addAction(panel, "convert", AppLanguage.text("Конвертер величин"), () -> showNumberTool(true));
        addAction(panel, "note", AppLanguage.text("Заметки"), () -> showLibrary(true));
        addAction(panel, "tabs", AppLanguage.text("Вкладки браузера"), this::showTabs);
        addSpace(panel, 22);
        addSpace(panel, 4);
        String[][] services = {
            {"Gmail", "https://mail.google.com/"}, {"YouTube", "https://www.youtube.com/"},
            {AppLanguage.text("Диск"), "https://drive.google.com/"}, {AppLanguage.text("Карты"), "https://maps.google.com/"},
            {AppLanguage.text("Фото"), "https://photos.google.com/"}, {AppLanguage.text("Календарь"), "https://calendar.google.com/"},
            {"Keep", "https://keep.google.com/"}, {AppLanguage.text("Переводчик"), "https://translate.google.com/"},
            {AppLanguage.text("Музыка"), "https://music.youtube.com/"}, {AppLanguage.text("Книги"), "https://books.google.com/"},
            {AppLanguage.text("Авиабилеты"), "https://www.google.com/travel/flights"}, {AppLanguage.text("Путешествия"), "https://www.google.com/travel/"},
            {AppLanguage.text("Покупки"), "https://shopping.google.com/"}, {"Meet", "https://meet.google.com/"},
            {AppLanguage.text("Поиск"), "https://www.google.com/"}, {AppLanguage.text("Академия"), "https://scholar.google.com/"},
            {AppLanguage.text("Яндекс Афиша"), "https://afisha.yandex.ru/"}, {AppLanguage.text("Яндекс Диск"), "https://disk.yandex.ru/"},
            {AppLanguage.text("Доставка"), "https://dostavka.yandex.ru/"}, {AppLanguage.text("Яндекс Маркет"), "https://market.yandex.ru/"},
            {AppLanguage.text("Кинопоиск"), "https://www.kinopoisk.ru/"}, {AppLanguage.text("Яндекс Карты"), "https://yandex.ru/maps/"},
            {AppLanguage.text("Яндекс Музыка"), "https://music.yandex.ru/"}, {AppLanguage.text("Недвижимость"), "https://realty.yandex.ru/"},
            {AppLanguage.text("Помощь рядом"), "https://help.yandex.ru/"}, {AppLanguage.text("Яндекс Почта"), "https://mail.yandex.ru/"},
            {AppLanguage.text("Практикум"), "https://practicum.yandex.ru/"}, {AppLanguage.text("Путешествия"), "https://travel.yandex.ru/"},
            {AppLanguage.text("Такси"), "https://taxi.yandex.ru/"}, {AppLanguage.text("Телепрограмма"), "https://tv.yandex.ru/"},
            {AppLanguage.text("Исполнители"), "https://uslugi.yandex.ru/"}
        };
        java.util.Set<String> hidden = preferences.getStringSet("hiddenServices", java.util.Collections.emptySet());
        services = java.util.Arrays.stream(services).filter(service -> !hidden.contains(service[1])).toArray(String[][]::new);
        panel.addView(label(AppLanguage.text("Удерживайте значок, чтобы удалить сервис"), 12, MUTED, false));
        addSpace(panel, 8);
        for (int i = 0; i < services.length; i += 4) {
            LinearLayout line = row();
            for (int j = i; j < Math.min(i + 4, services.length); j++) {
                String name = services[j][0], url = services[j][1];
                LinearLayout cell = column(); cell.setGravity(Gravity.CENTER);
                SiteIcon badge = new SiteIcon(this, url);
                badge.setBackground(shape(theme.tile(), 28, theme.stroke()));
                cell.addView(badge, linear(56, 56)); addSpace(cell, 4);
                TextView caption = label(name, 11, PAPER, false); caption.setGravity(Gravity.CENTER);
                cell.addView(caption, linear(-1, 30));
                makeButton(cell, name, () -> openSite(url, true));
                cell.setOnLongClickListener(view -> {
                    new RamoraDialog(this, theme).setTitle(AppLanguage.text("Удалить «") + name + "»?")
                            .setMessage(AppLanguage.text("Сервис исчезнет из меню браузера.")).setNegativeButton(AppLanguage.text("Отмена"), null)
                            .setPositiveButton(AppLanguage.text("Удалить"), (dialog, which) -> {
                                java.util.Set<String> removed = new java.util.HashSet<>(preferences.getStringSet("hiddenServices", java.util.Collections.emptySet()));
                                removed.add(url); preferences.edit().putStringSet("hiddenServices", removed).apply(); showTools();
                            }).show();
                    return true;
                });
                line.addView(cell, new LinearLayout.LayoutParams(0, dp(98), 1));
            }
            panel.addView(line, linear(-1, 98));
        }
        try {
            JSONArray custom = new JSONArray(preferences.getString("customServices", "[]"));
            for (int i = 0; i < custom.length(); i++) {
                JSONObject entry = custom.getJSONObject(i);
                addServiceRow(panel, entry.getString("name"), Uri.parse(entry.getString("url")).getHost(), entry.getString("url"));
            }
        } catch (JSONException ignored) {}
        addAction(panel, "plus", AppLanguage.text("Добавить свой сервис"), this::addCustomService);
        if (!hidden.isEmpty()) addAction(panel, "refresh", AppLanguage.text("Восстановить удалённые сервисы"), () -> {
            preferences.edit().remove("hiddenServices").apply(); showTools();
        });
    }

    private void addCustomService() {
        LinearLayout form = column(); form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = new EditText(this); name.setHint(AppLanguage.text("Название сервиса"));
        EditText url = new EditText(this); url.setHint("https://example.com"); url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(name); form.addView(url);
        AlertDialog dialog = new RamoraDialog(this, theme).setTitle(AppLanguage.text("Свой сервис")).setView(form)
                .setNegativeButton(AppLanguage.text("Отмена"), null).setPositiveButton(AppLanguage.text("Добавить"), null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String address = url.getText().toString().trim();
            if (!address.contains("://")) address = "https://" + address;
            if (!BrowserEngine.isWebUrl(address) || Uri.parse(address).getHost() == null) { url.setError(AppLanguage.text("Введите адрес сайта")); return; }
            String title = name.getText().toString().trim();
            if (title.isEmpty()) title = Uri.parse(address).getHost();
            try {
                JSONArray entries = new JSONArray(preferences.getString("customServices", "[]"));
                entries.put(new JSONObject().put("name", title).put("url", address));
                preferences.edit().putString("customServices", entries.toString()).apply();
                dialog.dismiss(); showTools();
            } catch (JSONException ignoredError) { toast(AppLanguage.text("Не удалось сохранить сервис")); }
        })); dialog.show();
    }

    private void addServiceRow(LinearLayout panel, String title, String subtitle, String url) {
        LinearLayout card = row(); card.setPadding(dp(8), dp(8), dp(8), dp(8));
        SiteIcon badge = new SiteIcon(this, url);
        badge.setBackground(shape(theme.tile(), 26, theme.stroke()));
        card.addView(badge, linear(52, 52));
        LinearLayout words = column(); words.setPadding(dp(14), 0, 0, 0);
        words.addView(label(title, 18, PAPER, true)); addSpace(words, 5);
        words.addView(label(subtitle, 13, MUTED, false));
        card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        makeButton(card, title, () -> openSite(url, true));
        panel.addView(card, linear(-1, -2)); addSpace(panel, 3);
    }

    private LinearLayout fullScreenPanel(String title, Runnable backAction) {
        clearFocus(); closeOverlay();
        overlayBack = backAction;
        overlay.setBackgroundColor(theme.base()); overlay.setOnClickListener(null); overlay.setVisibility(View.VISIBLE);
        LinearLayout screen = column(); overlay.addView(screen, frame(-1,
                AppLanguage.text("Профиль").equals(title) ? Math.round(getResources().getConfiguration().screenHeightDp * .9f) : -1, Gravity.BOTTOM));
        LinearLayout header = row(); header.setPadding(dp(12), dp(4), dp(10), dp(4));
        header.addView(label(title, 24, PAPER, true), new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(iconButton("close", AppLanguage.text("Закрыть"), theme.accent(), backAction), linear(48, 48));
        screen.addView(header, linear(-1, 56));
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout content = column(); content.setPadding(dp(12), dp(6), dp(12), dp(10));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout dock = row();
        addMainDock(dock);
        screen.addView(dock, linear(-1, 66));
        animateIn(overlay);
        return content;
    }

    private void showNumberTool(boolean converter) {
        LinearLayout panel = showPanel(converter ? AppLanguage.text("Конвертер величин") : AppLanguage.text("Калькулятор"), false);
        EditText first = numberField(converter ? AppLanguage.text("Значение") : AppLanguage.text("Первое число"));
        panel.addView(first, linear(-1, 48));
        Spinner operations = new Spinner(this);
        String[] choices = converter
                ? new String[]{AppLanguage.text("Километры → мили"), AppLanguage.text("Мили → километры"), AppLanguage.text("Килограммы → фунты"),
                        AppLanguage.text("Фунты → килограммы"), AppLanguage.text("Цельсий → Фаренгейт"), AppLanguage.text("Фаренгейт → Цельсий")}
                : new String[]{AppLanguage.text("Сложить"), AppLanguage.text("Вычесть"), AppLanguage.text("Умножить"), AppLanguage.text("Разделить")};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        operations.setAdapter(adapter);
        operations.setContentDescription(converter ? AppLanguage.text("Единицы измерения") : AppLanguage.text("Операция"));
        panel.addView(operations, linear(-1, 47));
        EditText second = numberField(AppLanguage.text("Второе число"));
        if (!converter) panel.addView(second, linear(-1, 48));
        TextView result = label("", 17, theme.accent(), true);
        addSpace(panel, 9);
        addAction(panel, "tools", AppLanguage.text("Рассчитать"), () -> {
            try {
                BigDecimal left = readNumber(first);
                int operation = operations.getSelectedItemPosition();
                BigDecimal answer = converter ? convert(left, operation) : calculate(left, readNumber(second), operation);
                result.setText(answer.stripTrailingZeros().toPlainString());
            } catch (NumberFormatException error) {
                result.setText(AppLanguage.text("Введите число"));
            } catch (ArithmeticException error) {
                result.setText(AppLanguage.text("На ноль делить нельзя"));
            }
        });
        panel.addView(result, linear(-1, -2));
        addSpace(panel, 6);
        addAction(panel, "back", AppLanguage.text("Утилиты"), this::showTools);
    }

    private EditText numberField(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        return field;
    }

    private static BigDecimal readNumber(EditText field) {
        return new BigDecimal(field.getText().toString().trim().replace(',', '.'));
    }

    private static BigDecimal calculate(BigDecimal left, BigDecimal right, int operation) {
        return switch (operation) {
            case 1 -> left.subtract(right);
            case 2 -> left.multiply(right);
            case 3 -> left.divide(right, MathContext.DECIMAL64);
            default -> left.add(right);
        };
    }

    private static BigDecimal convert(BigDecimal value, int operation) {
        BigDecimal miles = new BigDecimal("1.609344");
        BigDecimal pounds = new BigDecimal("0.45359237");
        BigDecimal temperatureScale = new BigDecimal("1.8");
        BigDecimal offset = new BigDecimal("32");
        return switch (operation) {
            case 1 -> value.multiply(miles);
            case 2 -> value.divide(pounds, MathContext.DECIMAL64);
            case 3 -> value.multiply(pounds);
            case 4 -> value.multiply(temperatureScale).add(offset);
            case 5 -> value.subtract(offset).divide(temperatureScale, MathContext.DECIMAL64);
            default -> value.divide(miles, MathContext.DECIMAL64);
        };
    }

    private void showTabs() {
        LinearLayout panel = showPanel(AppLanguage.text("Вкладки"), false);
        addAction(panel, "plus", AppLanguage.text("Новая вкладка"), () -> { selected = null; startNewTab(); });
        addAction(panel, "shield", AppLanguage.text("Новая приватная вкладка"), () -> {
            if (addTab("about:blank", true)) { goHome(); homeAddress.requestFocus(); toast(AppLanguage.text("Приватная вкладка: история и вкладка не сохраняются")); }
        });
        addAction(panel, "tools", AppLanguage.text("Утилиты"), this::showTools);
        if (tabs.isEmpty()) panel.addView(label(AppLanguage.text("Открытых вкладок пока нет"), 14, MUTED, false));
        for (int i = tabs.size() - 1; i >= 0; i--) {
            addTabRow(panel, tabs.get(i), true);
        }
    }

    private void addTabRow(LinearLayout list, BrowserEngine.Tab tab, boolean inPanel) {
        LinearLayout item = row();
        item.setBackground(shape(theme.tile(), 15, tab == selected ? theme.accent() : theme.stroke()));
        item.addView(new LineIcon(this, "globe", theme.accent(), 19), linear(43, 58));

        String host = Uri.parse(tab.url).getHost();
        String caption = tab.title.isEmpty() ? host : tab.title;
        LinearLayout words = column();
        TextView name = label((tab.privateMode ? AppLanguage.text("◈ Приватная · ") : "") + caption, 15, PAPER, true);
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(name, linear(-1, -2));
        addSpace(words, 4);
        TextView address = label(host, 12, MUTED, false);
        address.setSingleLine();
        address.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(address, linear(-1, -2));
        item.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        makeButton(item, caption, () -> {
            selected = tab;
            display(tab, false);
        });
        item.addView(iconButton("close", AppLanguage.text("Закрыть вкладку ") + caption, MUTED,
                () -> closeTab(tab, inPanel)), linear(47, 52));
        list.addView(item, linear(-1, 62));
        addSpace(list, 8);
    }

    private void closeTab(BrowserEngine.Tab tab, boolean inPanel) {
        int at = tabs.indexOf(tab);
        if (at < 0) return;
        tabs.remove(at);
        recent.remove(tab);
        engine.close(tab);
        if (selected == tab) selected = tabs.isEmpty() ? null : tabs.get(Math.min(at, tabs.size() - 1));
        if (current == tab) {
            if (selected == null) goHome();
            else display(selected, false);
        }
        if (showHome) renderHomeTabs();
        persistTabs();
        updateControls();
        if (inPanel) showTabs();
    }

    private void showProfile() {
        selectDock(4);
        LinearLayout panel = fullScreenPanel(AppLanguage.text("Профиль"), this::goHome);
        LinearLayout identity = column(); identity.setGravity(Gravity.CENTER); identity.setPadding(dp(12), dp(10), dp(12), dp(12));
        identity.setBackground(shape(theme.panel(), 28, theme.stroke()));
        identity.addView(label("Google", 26, PAPER, true), linear(-2, -2));
        addSpace(identity, 8);
        TextView avatar = label("G", 42, theme.accent(), true); avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(theme.tile(), 48, theme.accent()));
        identity.addView(avatar, linear(64, 64)); addSpace(identity, 8);
        identity.addView(label(AppLanguage.text("Аккаунт Google"), 22, PAPER, true)); addSpace(identity, 6);
        identity.addView(label(AppLanguage.text("Вход и управление на accounts.google.com"), 12, MUTED, false));
        makeButton(identity, AppLanguage.text("Открыть аккаунт Google"), () -> openSite("https://myaccount.google.com/", true));
        panel.addView(identity, linear(-1, -2)); addSpace(panel, 8);
        LinearLayout quick = row();
        addDockItem(quick, "globe", AppLanguage.text("Платежи"), () -> openSite("https://payments.google.com/", true), false);
        addDockItem(quick, "shield", AppLanguage.text("Ключи"), () -> openSite("https://myaccount.google.com/signinoptions/passkeys", true), false);
        addDockItem(quick, "profile", AppLanguage.text("Пароли"), () -> openSite("https://passwords.google.com/", true), false);
        addDockItem(quick, "globe", AppLanguage.text("Карты"), () -> openSite("https://wallet.google.com/", true), false);
        panel.addView(quick, linear(-1, 66));
        addSpace(panel, 8);
        addServiceRow(panel, "Gmail", AppLanguage.text("Открыть почту Google"), "https://mail.google.com/");
        addServiceRow(panel, "Google One", AppLanguage.text("Подписка и хранилище"), "https://one.google.com/");
        addSpace(panel, 18);
        addAction(panel, "tools", AppLanguage.text("Настройки приложения"), this::showSettings);
        addAction(panel, "profile", AppLanguage.text("Сохранённые входы на сайтах"), this::showSiteAccounts);
        addAction(panel, "globe", AppLanguage.text("О RAMora и исходный код"), this::showAbout);
        addAction(panel, "note", AppLanguage.text("Обратная связь · @sc3n3cor"), () -> openSite("https://t.me/sc3n3cor", true));
        addSpace(panel, 20);
        TextView switchAccount = label(AppLanguage.text("Сменить аккаунт Google  ›"), 16, theme.accent(), true);
        switchAccount.setPadding(dp(14), dp(14), dp(14), dp(14));
        switchAccount.setBackground(clickBackground(theme.tile(), 16, theme.stroke()));
        makeButton(switchAccount, AppLanguage.text("Сменить аккаунт Google"), () -> openSite("https://accounts.google.com/AccountChooser", true));
        panel.addView(switchAccount, linear(-1, -2));
    }

    private void showAbout() {
        new RamoraDialog(this, theme).setTitle("RAMora 1.1")
                .setMessage(AppLanguage.text("Android-браузер на движке Mozilla GeckoView. Интерфейс, видеофон, заметки, настройки и выбор ИИ-сервисов разработаны для RAMora. Сервисы Google и ИИ открываются на официальных сайтах; вход выполняется в них."))
                .setNegativeButton(AppLanguage.text("Закрыть"), null)
                .setPositiveButton(AppLanguage.text("Исходный код"), (dialog, which) -> openSite("https://github.com/RipIDX/RAMora", true)).show();
    }

    private void showSettings() {
        LinearLayout panel = showPanel(AppLanguage.text("Настройки"), false);
        addAction(panel, "globe", AppLanguage.text("Язык") + " · " + ("en".equals(appliedLanguage) ? "English" : "Русский"), this::showLanguageSettings);
        addAction(panel, "tools", AppLanguage.text("Глубокие настройки"), this::showAdvancedSettings);
        addAction(panel, "search", AppLanguage.text("Поисковик · ") + BrowserSearch.selected(preferences).name(), this::showSearchSettings);
        addAction(panel, "shield", AppLanguage.text("Cookie и данные сайтов"), this::showCookieSettings);
        addAction(panel, "video", AppLanguage.text("Кастомизация"), this::showCustomization);
    }

    private void showLanguageSettings() {
        LinearLayout panel = showPanel(AppLanguage.text("Язык интерфейса"), false, this::showSettings);
        panel.addView(label(AppLanguage.text("Авто: только страна SIM. Для России, Беларуси, Казахстана и Кыргызстана — русский; для остальных стран — английский. Если SIM нет, используется русский. GPS, сеть и язык Android не участвуют."), 13, MUTED, false));
        String[][] choices = {{AppLanguage.text("Автоматически · только SIM"), "auto"}, {"Русский", "ru"}, {"English", "en"}};
        String selected = preferences.getString("language", "auto");
        for (String[] choice : choices) addAction(panel, "globe", choice[0] + (selected.equals(choice[1]) ? "  ✓" : ""), () -> {
            preferences.edit().putString("language", choice[1]).apply();
            if (appliedLanguage.equals(AppLanguage.resolve(this))) { showLanguageSettings(); return; }
            reopenLanguage = true; recreate();
        });
        addSpace(panel, 12);
        panel.addView(label(AppLanguage.text("Язык изменится сразу. Ручной выбор не меняется при замене SIM."), 13, MUTED, false));
    }

    private void checkSimLanguage() {
        if (!isFinishing() && !appliedLanguage.equals(AppLanguage.resolve(this))) recreate();
    }

    private void showAdvancedSettings() {
        LinearLayout panel = fullScreenPanel(AppLanguage.text("Глубокие настройки"), this::showSettings);
        LinearLayout developerActions = column();
        addSettingSwitch(panel, AppLanguage.text("Режим разработчика"), AppLanguage.text("Показывать диагностику и технические инструменты"), "developerMode", false, () -> {
            developerActions.setVisibility(preferences.getBoolean("developerMode", false) ? View.VISIBLE : View.GONE);
        });
        addAction(developerActions, "tools", AppLanguage.text("Инструменты разработчика"), this::showDeveloperTools);
        developerActions.setVisibility(preferences.getBoolean("developerMode", false) ? View.VISIBLE : View.GONE);
        panel.addView(developerActions, linear(-1, -2));
        addAction(panel, "globe", AppLanguage.text("Регион новостей · ") + new Locale("", NewsService.country(this)).getDisplayCountry(), this::chooseNewsCountry);
        panel.addView(label(AppLanguage.text("Сайты и приватность"), 19, PAPER, true));
        addSpace(panel, 10);
        addSettingSwitch(panel, AppLanguage.text("JavaScript на сайтах"), AppLanguage.text("Отключение может нарушить работу чатов и других сайтов"), "javascript", true, () -> engine.setJavaScriptEnabled(preferences.getBoolean("javascript", true)));
        addSettingSwitch(panel, AppLanguage.text("Предпочитать HTTPS"), AppLanguage.text("Введённые HTTP-адреса открываются через HTTPS"), "httpsOnly", false, () -> {});
        addSettingSwitch(panel, AppLanguage.text("Сохранять историю"), AppLanguage.text("Новые посещения обычных вкладок записываются в историю"), "saveHistory", true, () -> {});
        addAction(panel, "shield", AppLanguage.text("Cookie и данные сайтов"), this::showCookieSettings);
        addSpace(panel, 18);
        panel.addView(label(AppLanguage.text("Вкладки"), 19, PAPER, true));
        addSettingSwitch(panel, AppLanguage.text("Восстанавливать вкладки"), AppLanguage.text("Обычные вкладки открываются после перезапуска"), "restoreTabs", true, () -> {});
        addSettingSwitch(panel, AppLanguage.text("Выгружать неактивные вкладки"), AppLanguage.text("Страницы перезагружаются при возвращении"), "economy", true, () -> {
            economy = preferences.getBoolean("economy", true); trimSessions(economy ? 1 : 3);
        });
        addSpace(panel, 18);
        panel.addView(label(AppLanguage.text("Главная страница"), 19, PAPER, true));
        addSettingSwitch(panel, AppLanguage.text("Новости на главной"), AppLanguage.text("Показывать ленты и ссылки на источники"), "newsEnabled", true, () -> {
            boolean enabled = preferences.getBoolean("newsEnabled", true);
            homeNews.setVisibility(enabled ? View.VISIBLE : View.GONE);
            if (enabled) loadNews(homeNews);
        });
        addSettingSwitch(panel, AppLanguage.text("Автовоспроизведение видеофона"), AppLanguage.text("Проигрывать выбранное видео на главной"), "videoAutoplay", true, this::updateVideo);
    }

    private void chooseNewsCountry() {
        LinearLayout panel = showPanel(AppLanguage.text("Страна новостей"), false, this::showAdvancedSettings);
        panel.addView(label(AppLanguage.text("Автоматически: геолокация, затем мобильная сеть/SIM и регион Android. Можно выбрать страну вручную."), 13, MUTED, false));
        String[][] regions = {{AppLanguage.text("Автоматически"), ""}, {AppLanguage.text("Россия"), "RU"}, {AppLanguage.text("Франция"), "FR"}, {AppLanguage.text("Германия"), "DE"}, {AppLanguage.text("Великобритания"), "GB"}, {AppLanguage.text("США"), "US"}, {AppLanguage.text("Испания"), "ES"}, {AppLanguage.text("Италия"), "IT"}, {AppLanguage.text("Япония"), "JP"}, {AppLanguage.text("Бразилия"), "BR"}};
        for (String[] region : regions) addAction(panel, "globe", region[0], () -> {
            preferences.edit().putString("newsCountry", region[1]).apply(); loadNews(homeNews); showAdvancedSettings();
        });
    }

    private void showDeveloperTools() {
        if (!preferences.getBoolean("developerMode", false)) return;
        LinearLayout panel = fullScreenPanel(AppLanguage.text("Инструменты разработчика"), this::showAdvancedSettings);
        panel.addView(label(AppLanguage.text("Диагностика проверяет конкретные узлы и доступность сервисов. Она не гарантирует отсутствие всех ошибок интерфейса и сайтов."), 13, MUTED, false));
        addSpace(panel, 12);
        TextView report = label(lastDiagnostics, 13, PAPER, false); report.setTextIsSelectable(true);
        addAction(panel, "shield", diagnosticsRunning ? AppLanguage.text("Проверка выполняется…") : AppLanguage.text("Проверить браузер на ошибки"), () -> runDiagnostics(report));
        addAction(panel, "copy", AppLanguage.text("Скопировать отчёт"), () -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("RAMora diagnostics", lastDiagnostics)); toast(AppLanguage.text("Отчёт скопирован"));
        });
        addAction(panel, "refresh", AppLanguage.text("Перезагрузить ленты новостей"), () -> { loadNews(homeNews); toast(AppLanguage.text("Запущено обновление лент")); });
        addAction(panel, "globe", AppLanguage.text("Состояние источников новостей"), () -> new RamoraDialog(this, theme).setTitle(AppLanguage.text("RSS-источники")).setMessage(lastNewsStatus).setPositiveButton(AppLanguage.text("Закрыть"), null).show());
        addAction(panel, "video", AppLanguage.text("Повторить определение погоды"), () -> { weather.refresh(); toast(AppLanguage.text("Запрошено местоположение")); });
        addAction(panel, "tools", AppLanguage.text("Открыть сведения о приложении Android"), () -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        addSpace(panel, 12); panel.addView(report, linear(-1, -2));
    }

    private void runDiagnostics(TextView output) {
        if (diagnosticsRunning) return;
        diagnosticsRunning = true;
        output.setText(AppLanguage.text("Проверяем настройки, хранилище, разрешения, RSS и погодный API…"));
        String country = NewsService.country(this);
        String weatherStatus = weather.getText().toString();
        String layoutStatus = root.getWidth() > 0 && root.getHeight() > 0 ? "OK" : AppLanguage.text("Не измерен");
        new Thread(() -> {
            StringBuilder report = new StringBuilder(AppLanguage.text("RAMora · диагностика\nAndroid API ") + android.os.Build.VERSION.SDK_INT + AppLanguage.text("\nРазметка корневого экрана: ") + layoutStatus + "\n");
            try {
                for (String key : new String[]{"tabs", "customServices"}) new JSONArray(preferences.getString(key, "[]"));
                SharedPreferences library = getSharedPreferences("library", MODE_PRIVATE);
                for (String key : new String[]{"notes", "visits", "searches"}) new JSONArray(library.getString(key, "[]"));
                report.append(AppLanguage.text("OK · JSON настроек и библиотеки\n"));
            } catch (Exception error) { report.append(AppLanguage.text("ОШИБКА · JSON: ")).append(error.getClass().getSimpleName()).append("\n"); }
            String template = BrowserSearch.selected(preferences).template();
            report.append(BrowserSearch.valid(template) ? AppLanguage.text("OK · Шаблон поисковика\n") : AppLanguage.text("ОШИБКА · Шаблон поисковика\n"));
            java.io.File temporary = null;
            try {
                temporary = java.io.File.createTempFile("ramora-diag-", ".tmp", getCacheDir());
                try (java.io.FileOutputStream stream = new java.io.FileOutputStream(temporary)) { stream.write(42); }
                try (java.io.FileInputStream stream = new java.io.FileInputStream(temporary)) { if (stream.read() != 42) throw new IOException(); }
                report.append(AppLanguage.text("OK · Запись и чтение кэша\n"));
            } catch (Exception error) { report.append(AppLanguage.text("ОШИБКА · Хранилище: ")).append(error.getClass().getSimpleName()).append("\n"); }
            finally { if (temporary != null) temporary.delete(); }
            for (String asset : new String[]{"page-fonts/manifest.json", "page-fonts/page-fonts.js", "page-fonts/ad-block.js"}) {
                try (java.io.InputStream input = getAssets().open(asset)) {
                    report.append(input.read() >= 0 ? "OK · " : AppLanguage.text("ОШИБКА · Пустой ")).append(asset).append("\n");
                } catch (Exception error) { report.append(AppLanguage.text("ОШИБКА · ")).append(asset).append("\n"); }
            }
            boolean locationAllowed = checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
            report.append(AppLanguage.text("Геолокация: ")).append(locationAllowed ? AppLanguage.text("разрешена") : AppLanguage.text("не разрешена")).append("\n");
            try { report.append(AppLanguage.text("Провайдеры местоположения: ")).append(getSystemService(android.location.LocationManager.class).getProviders(true)).append("\n"); }
            catch (Exception error) { report.append(AppLanguage.text("Провайдеры местоположения недоступны\n")); }
            report.append(AppLanguage.text("Погода на экране: ")).append(weatherStatus).append(AppLanguage.text("\nРегион СМИ: ")).append(country).append("\n");
            try {
                java.util.Map<NewsService.Source, NewsService.Feed> feeds = NewsService.fetch(country);
                for (java.util.Map.Entry<NewsService.Source, NewsService.Feed> entry : feeds.entrySet())
                    report.append(entry.getKey().name()).append(": ").append(entry.getValue().status()).append("\n");
            } catch (Exception error) { report.append(AppLanguage.text("ОШИБКА · Новости: ")).append(error.getClass().getSimpleName()).append("\n"); }
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL("https://api.open-meteo.com/v1/forecast?latitude=48.86&longitude=2.35&current=temperature_2m,weather_code").openConnection();
                connection.setConnectTimeout(4500); connection.setReadTimeout(4500);
                try (java.io.InputStream input = connection.getInputStream(); java.io.ByteArrayOutputStream data = new java.io.ByteArrayOutputStream()) {
                    byte[] buffer = new byte[2048]; int count;
                    while ((count = input.read(buffer)) != -1) { if (data.size() + count > 65536) throw new IOException(); data.write(buffer, 0, count); }
                    JSONObject current = new JSONObject(data.toString("UTF-8")).getJSONObject("current");
                    current.getDouble("temperature_2m"); current.getInt("weather_code");
                    report.append(AppLanguage.text("OK · API погоды (тестовый город Париж, без геолокации)\n"));
                }
            } catch (Exception error) { report.append(AppLanguage.text("ОШИБКА · API погоды: ")).append(error.getClass().getSimpleName()).append("\n"); }
            finally { if (connection != null) connection.disconnect(); }
            report.append(AppLanguage.text("Завершено. Проверки не охватывают все ошибки. Проверка разрешения не подтверждает получение координат; наличие скрипта не подтверждает блокировку рекламы."));
            runOnUiThread(() -> { diagnosticsRunning = false; lastDiagnostics = report.toString(); if (!isDestroyed()) output.setText(lastDiagnostics); });
        }, "RAMora diagnostics").start();
    }

    private void addSettingSwitch(LinearLayout panel, String title, String description, String key, boolean fallback, Runnable changed) {
        LinearLayout card = column(); card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(shape(theme.tile(), 16, theme.stroke()));
        android.widget.Switch control = new android.widget.Switch(this);
        control.setText(title); control.setTextColor(PAPER); control.setTextSize(15);
        control.setChecked(preferences.getBoolean(key, fallback));
        control.setThumbTintList(ColorStateList.valueOf(theme.accent()));
        card.addView(control, linear(-1, 46));
        card.addView(label(description, 12, MUTED, false));
        control.setOnCheckedChangeListener((button, checked) -> {
            preferences.edit().putBoolean(key, checked).apply(); changed.run();
        });
        panel.addView(card, linear(-1, -2)); addSpace(panel, 8);
    }

    private void showSearchSettings() {
        LinearLayout panel = showPanel(AppLanguage.text("Поисковая система"), false, this::showSettings);
        BrowserSearch.Engine selectedEngine = BrowserSearch.selected(preferences);
        for (int i = 0; i < BrowserSearch.ENGINES.length; i++) {
            int index = i;
            BrowserSearch.Engine engine = BrowserSearch.ENGINES[i];
            addAction(panel, "search", engine.name() + (engine.template().equals(selectedEngine.template()) ? "  ✓" : ""), () -> {
                preferences.edit().putInt("searchEngine", index).remove("searchCustomTemplate").remove("searchCustomName").apply();
                homeAddress.setHint(engine.name() + AppLanguage.text(" · поиск или адрес"));
                showSearchSettings();
            });
        }
        addAction(panel, "plus", AppLanguage.text("Свой поисковик"), this::editSearchEngine);
    }

    private void editSearchEngine() {
        LinearLayout panel = showPanel(AppLanguage.text("Свой поисковик"), false, this::showSearchSettings);
        panel.addView(label(AppLanguage.text("Укажите HTTPS-адрес поиска. Вместо запроса поставьте {query}. Например: https://example.com/search?q={query}"), 14, MUTED, false));
        addSpace(panel, 14);
        EditText name = address(AppLanguage.text("Название поисковика"), 16);
        name.setText(preferences.getString("searchCustomName", ""));
        panel.addView(name, linear(-1, 52));
        EditText template = address("https://example.com/search?q={query}", 14);
        template.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        template.setText(preferences.getString("searchCustomTemplate", ""));
        panel.addView(template, linear(-1, 58));
        addSpace(panel, 12);
        addAction(panel, "search", AppLanguage.text("Сохранить и использовать"), () -> {
            String title = name.getText().toString().trim();
            String url = template.getText().toString().trim();
            if (title.isEmpty()) { name.setError(AppLanguage.text("Введите название")); return; }
            if (!BrowserSearch.valid(url)) { template.setError(AppLanguage.text("Нужен HTTPS-адрес с {query}")); return; }
            preferences.edit().putString("searchCustomName", title).putString("searchCustomTemplate", url).apply();
            homeAddress.setHint(title + AppLanguage.text(" · поиск или адрес"));
            showSearchSettings();
        });
    }

    private void showSiteAccounts() {
        LinearLayout panel = showPanel(AppLanguage.text("Входы на сайтах"), false);
        panel.addView(label(AppLanguage.text("Здесь сохраняются сайты и имена аккаунтов, которые вы решили запомнить. Текущий статус входа виден на самом сайте."),
                13, MUTED, false), linear(-1, -2));
        addSpace(panel, 13);
        if (current != null) {
            addAction(panel, "plus", AppLanguage.text("Запомнить вход на этом сайте"), this::rememberCurrentSite);
        }
        for (SiteAccounts.Account account : siteAccounts.entries()) {
            String title = account.username().isEmpty() ? account.host()
                    : account.host() + " · " + account.username();
            addAction(panel, "profile", title, () -> showAccount(account));
        }
        addAction(panel, "back", AppLanguage.text("Профиль"), this::showProfile);
    }

    private void showAccount(SiteAccounts.Account account) {
        new RamoraDialog(this, theme).setTitle(account.host())
                .setItems(new String[]{AppLanguage.text("Открыть сайт"), AppLanguage.text("Очистить данные сайта"), AppLanguage.text("Удалить запись о входе")},
                        (dialog, choice) -> {
                            if (choice == 0) openSite(account.origin(), true);
                            if (choice == 1) confirmStorageClear(account.host(), true);
                            if (choice == 2) {
                                siteAccounts.remove(account);
                                showSiteAccounts();
                            }
                        }).show();
    }

    private void rememberCurrentSite() {
        if (current == null) return;
        String url = current.url;
        EditText username = new EditText(this);
        username.setSingleLine(true);
        username.setHint(AppLanguage.text("Имя аккаунта"));
        username.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout field = column();
        field.setPadding(dp(22), dp(8), dp(22), 0);
        field.addView(username, linear(-1, -2));
        new RamoraDialog(this, theme).setTitle(Uri.parse(url).getHost())
                .setView(field)
                .setNegativeButton(AppLanguage.text("Отмена"), null)
                .setPositiveButton(AppLanguage.text("Запомнить"), (dialog, which) -> {
                    siteAccounts.remember(url, username.getText().toString());
                    showSiteAccounts();
                }).show();
    }

    private void showCookieSettings() {
        LinearLayout panel = showPanel(AppLanguage.text("Cookie и данные сайтов"), false);
        addAction(panel, "shield", AppLanguage.text("Режим · ") + cookieBehaviorLabel(cookieBehavior), this::chooseCookieBehavior);
        addAction(panel, "close", AppLanguage.text("Очистить cookie"), () -> confirmStorageClear(null, false));
        addAction(panel, "close", AppLanguage.text("Очистить данные всех сайтов"), () -> confirmStorageClear(null, true));
        if (current != null) {
            String host = Uri.parse(current.url).getHost();
            addAction(panel, "globe", AppLanguage.text("Очистить данные ") + host, () -> confirmStorageClear(host, true));
        }
        addAction(panel, "back", AppLanguage.text("Профиль"), this::showProfile);
    }

    private void chooseCookieBehavior() {
        int[] modes = {CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS,
                CookieBehavior.ACCEPT_FIRST_PARTY, CookieBehavior.ACCEPT_NONE, CookieBehavior.ACCEPT_ALL};
        String[] labels = new String[modes.length];
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            labels[i] = cookieBehaviorLabel(modes[i]);
            if (modes[i] == cookieBehavior) checked = i;
        }
        new RamoraDialog(this, theme).setTitle(AppLanguage.text("Режим cookie"))
                .setSingleChoiceItems(labels, checked, (dialog, choice) -> {
                    cookieBehavior = modes[choice];
                    engine.setCookieBehavior(cookieBehavior);
                    preferences.edit().putInt("cookieBehavior", cookieBehavior).apply();
                    dialog.dismiss();
                    showCookieSettings();
                }).setNegativeButton(AppLanguage.text("Отмена"), null).show();
    }

    private static String cookieBehaviorLabel(int mode) {
        return switch (mode) {
            case CookieBehavior.ACCEPT_FIRST_PARTY -> AppLanguage.text("Только cookie сайтов");
            case CookieBehavior.ACCEPT_NONE -> AppLanguage.text("Блокировать все");
            case CookieBehavior.ACCEPT_ALL -> AppLanguage.text("Разрешить все");
            default -> AppLanguage.text("Изолировать сторонние");
        };
    }

    private void confirmStorageClear(String host, boolean allSiteData) {
        String title = host == null
                ? (allSiteData ? AppLanguage.text("Очистить данные всех сайтов?") : AppLanguage.text("Очистить cookie?"))
                : AppLanguage.text("Очистить данные ") + host + "?";
        new RamoraDialog(this, theme).setTitle(title)
                .setMessage(AppLanguage.text("После очистки на затронутых сайтах может потребоваться войти заново."))
                .setNegativeButton(AppLanguage.text("Отмена"), null)
                .setPositiveButton(AppLanguage.text("Очистить"), (dialog, which) -> clearStorage(host, allSiteData))
                .show();
    }

    private void clearStorage(String host, boolean allSiteData) {
        if (clearingSiteData) return;
        clearingSiteData = true;
        goHome();
        for (BrowserEngine.Tab tab : recent) {
            engine.close(tab);
            tab.state = null;
            tab.canGoBack = false;
            tab.canGoForward = false;
        }
        long flags = allSiteData
                ? StorageController.ClearFlags.SITE_DATA | StorageController.ClearFlags.AUTH_SESSIONS
                : StorageController.ClearFlags.COOKIES;
        AlertDialog status = new RamoraDialog(this, theme)
                .setMessage(AppLanguage.text("Очистка данных…")).setCancelable(false).show();
        engine.clearSiteData(host, flags).accept(
                ignored -> finishStorageClear(status, AppLanguage.text("Готово")),
                error -> finishStorageClear(status, AppLanguage.text("Не удалось очистить данные")));
    }

    private void finishStorageClear(AlertDialog status, String message) {
        clearingSiteData = false;
        if (isFinishing() || isDestroyed()) return;
        status.dismiss();
        toast(message);
        showCookieSettings();
    }

    private void showCustomization() {
        LinearLayout panel = showPanel(AppLanguage.text("Кастомизация"), false);
        addAction(panel, "convert", AppLanguage.text("Цвет · ") + AppLanguage.text(theme.name()), this::chooseTheme);
        addAction(panel, "profile", AppLanguage.text("Значок приложения"), this::showIconSettings);
        addAction(panel, "tools", AppLanguage.text("Шрифты"), this::showFonts);
        addAction(panel, "video", AppLanguage.text("Видеофон из файлов"), this::showWallpaperSettings);
        addAction(panel, "back", AppLanguage.text("Профиль"), this::showProfile);
    }

    private void showFonts() {
        LinearLayout panel = showPanel(AppLanguage.text("Шрифты"), false);
        panel.addView(label(AppLanguage.text("Интерфейс использует шрифт Android. Ниже можно задать шрифт текста на сайтах."),
                13, MUTED, false), linear(-1, -2));
        addSpace(panel, 10);
        int mode = preferences.getInt(BrowserPageFonts.MODE_KEY, BrowserPageFonts.SITE);
        addAction(panel, "globe", mode == BrowserPageFonts.SITE ? AppLanguage.text("Шрифты сайтов · выбрано") : AppLanguage.text("Шрифты сайтов"),
                () -> setPageFont(BrowserPageFonts.SITE));
        addAction(panel, "profile", mode == BrowserPageFonts.SYSTEM ? AppLanguage.text("Системный шрифт · выбран") : AppLanguage.text("Системный шрифт"),
                () -> setPageFont(BrowserPageFonts.SYSTEM));
        if (engine.pageFonts().hasImportedFont()) {
            addAction(panel, "note", mode == BrowserPageFonts.IMPORTED ? AppLanguage.text("Шрифт из файла · выбран") : AppLanguage.text("Шрифт из файла"),
                    () -> setPageFont(BrowserPageFonts.IMPORTED));
        }
        addAction(panel, "plus", AppLanguage.text("Выбрать файл TTF или OTF"), this::pickPageFont);
        addAction(panel, "back", AppLanguage.text("Кастомизация"), this::showCustomization);
    }

    private void setPageFont(int mode) {
        preferences.edit().putInt(BrowserPageFonts.MODE_KEY, mode).apply();
        engine.refreshPageFonts();
        showFonts();
    }

    private void pickPageFont() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            startActivityForResult(pick, FONT_PICKER);
        } catch (ActivityNotFoundException error) {
            toast(AppLanguage.text("На устройстве нет приложения для выбора файлов"));
        }
    }

    private View brandIcon() {
        brandSlot = new FrameLayout(this);
        applyBrandIcon();
        return brandSlot;
    }

    private void applyBrandIcon() {
        brandSlot.removeAllViews();
        LineIcon icon = new LineIcon(this, "logo", theme.base(), 20);
        icon.setBackground(shape(theme.accent(), 11, 0));
        brandSlot.addView(icon, frame(-1, -1, Gravity.CENTER));
    }

    private ImageView iconPreview() {
        ImageView preview = new ImageView(this);
        if (customIcon == null) preview.setImageResource(theme.icon());
        else preview.setImageBitmap(customIcon);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(shape(theme.tile(), 12, 0));
        preview.setClipToOutline(true);
        preview.setContentDescription(AppLanguage.text("Значок RAMora"));
        return preview;
    }

    private void chooseTheme() {
        LinearLayout panel = showPanel(AppLanguage.text("Свой цвет"), false);
        float[] hsv = new float[3];
        Color.colorToHSV(theme.accent(), hsv);
        View sample = new View(this);
        sample.setBackgroundColor(theme.accent());
        panel.addView(sample, linear(-1, 90));
        SeekBar hue = cropSlider(panel, AppLanguage.text("Цвет"), Math.round(hsv[0] / 3.6f));
        SeekBar saturation = cropSlider(panel, AppLanguage.text("Насыщенность"), Math.round(hsv[1] * 100));
        SeekBar brightness = cropSlider(panel, AppLanguage.text("Яркость"), Math.round(hsv[2] * 100));
        SeekBar.OnSeekBarChangeListener changed = new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                sample.setBackgroundColor(Color.HSVToColor(new float[]{hue.getProgress() * 3.6f, saturation.getProgress() / 100f, brightness.getProgress() / 100f}));
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        };
        hue.setOnSeekBarChangeListener(changed); saturation.setOnSeekBarChangeListener(changed); brightness.setOnSeekBarChangeListener(changed);
        addAction(panel, "convert", AppLanguage.text("Применить цвет"), () -> {
            int color = Color.HSVToColor(new float[]{hue.getProgress() * 3.6f, saturation.getProgress() / 100f, Math.max(.25f, brightness.getProgress() / 100f)});
            preferences.edit().putInt("customColor", color).putBoolean("aurora", true).apply();
            reopenCustomization = true; recreate();
        });
        addAction(panel, "convert", AppLanguage.text("Готовые цвета"), this::choosePresetTheme);
    }

    private void choosePresetTheme() {
        String[] names = new String[BrowserAppearance.THEMES.length];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            BrowserAppearance.Theme item = BrowserAppearance.THEMES[i];
            names[i] = AppLanguage.text(item.name());
            if (item == theme) checked = i;
        }
        new RamoraDialog(this, theme).setTitle(AppLanguage.text("Цвет оформления"))
                .setSingleChoiceItems(names, checked, (dialog, choice) -> {
                    dialog.dismiss();
                    BrowserAppearance.Theme selectedTheme = BrowserAppearance.THEMES[choice];
                    if (theme == selectedTheme) return;
                    appearance.selectLauncherTheme(selectedTheme);
                    preferences.edit().remove("customColor").putInt("theme", choice).apply();
                    reopenCustomization = true;
                    recreate();
                }).setNegativeButton(AppLanguage.text("Отмена"), null).show();
    }

    private void showIconSettings() {
        LinearLayout panel = showPanel(AppLanguage.text("Значок RAMora"), false);
        LinearLayout preview = row();
        preview.addView(iconPreview(), linear(54, 54));
        TextView detail = label(customIcon == null ? AppLanguage.text("Стандартный значок меняется вместе с цветом.")
                : AppLanguage.text("Ваша картинка для ярлыка на главном экране Android."), 13, MUTED, false);
        detail.setPadding(dp(13), 0, 0, 0);
        preview.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(preview, linear(-1, 62));
        addSpace(panel, 9);
        addAction(panel, "plus", customIcon == null ? AppLanguage.text("Выбрать картинку") : AppLanguage.text("Заменить картинку"), () -> {
            Intent picker = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(picker, ICON_PICKER);
            } catch (ActivityNotFoundException error) {
                toast(AppLanguage.text("На устройстве нет приложения для выбора картинок"));
            }
        });
        if (customIcon != null) {
            addAction(panel, "home", AppLanguage.text("Добавить ярлык на главный экран"), this::pinCustomIcon);
            addAction(panel, "close", AppLanguage.text("Вернуть стандартный значок"), () -> {
                appearance.resetCustomIcon(theme);
                customIcon = null;
                applyBrandIcon();
                showIconSettings();
            });
        }
        addAction(panel, "back", AppLanguage.text("Кастомизация"), this::showCustomization);
    }

    private void selectCustomIcon(Uri uri) {
        new Thread(() -> {
            try {
                Bitmap bitmap = appearance.importIcon(uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    customIcon = bitmap;
                    showIconSettings();
                    pinCustomIcon();
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) toast(AppLanguage.text("Не удалось загрузить картинку"));
                });
            }
        }, "RAMora icon import").start();
    }

    private void pinCustomIcon() {
        if (!appearance.pinCustomIcon(customIcon)) toast(AppLanguage.text("Лаунчер не смог добавить ярлык"));
    }

    private void showWallpaperSettings() {
        LinearLayout panel = showPanel(AppLanguage.text("Видеофон"), false);
        panel.addView(label(AppLanguage.text("Выберите видео из файлов телефона. Перед установкой настройте положение кадра; на главной видео заполняет весь экран без звука."), 14, MUTED, false));
        addSpace(panel, 15);
        addAction(panel, "video", videoUri == null ? AppLanguage.text("Выбрать видео") : AppLanguage.text("Заменить видео"), () -> {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*")
                    .addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(pick, VIDEO_PICKER);
            } catch (ActivityNotFoundException exception) {
                toast(AppLanguage.text("На устройстве нет приложения для выбора файлов"));
            }
        });
        if (videoUri != null) {
            addAction(panel, "video", AppLanguage.text("Изменить кадрирование"), () -> showVideoCrop(videoUri));
            addAction(panel, "close", AppLanguage.text("Убрать видеофон"), () -> {
                saveVideo(null);
                showWallpaperSettings();
            });
        }
        addAction(panel, "back", AppLanguage.text("Кастомизация"), this::showCustomization);
    }

    private LinearLayout showPanel(String title, boolean side) {
        return showPanel(title, side, this::closeOverlay);
    }

    private LinearLayout showPanel(String title, boolean side, Runnable dismiss) {
        clearFocus();
        closeOverlay();
        overlayBack = dismiss;
        overlay.removeAllViews();
        overlay.setBackgroundColor(theme.base());
        overlay.setOnClickListener(view -> dismiss.run());
        overlay.setVisibility(View.VISIBLE);
        overlay.setAlpha(1f); overlay.setScaleX(1f); overlay.setScaleY(1f);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(side);
        scroll.setBackground(shape(theme.panel(), 24, theme.stroke()));
        scroll.setOnClickListener(view -> {});
        int width = Math.min(side ? 338 : 480, getResources().getConfiguration().screenWidthDp - (side ? 26 : 16));
        FrameLayout.LayoutParams placement = frame(width, -2, side ? Gravity.END | Gravity.CENTER_VERTICAL
                : Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        placement.setMargins(dp(8), dp(10), dp(8), dp(side ? 10 : 9));
        overlay.addView(scroll, placement);
        LinearLayout inner = column();
        inner.setPadding(dp(15), dp(10), dp(15), dp(14));
        scroll.addView(inner, new ScrollView.LayoutParams(-1, -2));
        LinearLayout heading = row();
        TextView header = label(title, 23, PAPER, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) header.setAccessibilityHeading(true);
        heading.addView(header, new LinearLayout.LayoutParams(0, -2, 1));
        heading.addView(iconButton("close", AppLanguage.text("Закрыть панель"), theme.accent(), dismiss), linear(44, 45));
        inner.addView(heading, linear(-1, 53));
        addSpace(inner, 4);
        return inner;
    }

    private void closeOverlay() {
        root.removeCallbacks(refreshTransfers); transferList = null;
        overlayBack = null;
        if (overlay.getVisibility() != View.VISIBLE) return;
        overlay.animate().cancel();
        overlay.setVisibility(View.GONE);
        overlay.removeAllViews();
        if (libraryOpen) {
            libraryOpen = false;
            root.getChildAt(0).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            updateVideo();
        }
    }

    private void addAction(LinearLayout section, String glyph, String caption, Runnable action) {
        LinearLayout button = row();
        button.setBackground(clickBackground(theme.tile(), 13, theme.stroke()));
        button.addView(new LineIcon(this, glyph, theme.accent(), 20), linear(44, 46));
        TextView text = label(caption, 14, PAPER, true);
        text.setPadding(0, 0, dp(8), 0);
        button.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        makeButton(button, caption, action);
        section.addView(button, linear(-1, 50));
        addSpace(section, 8);
    }

    @Override public void download(BrowserEngine.Tab tab, org.mozilla.geckoview.WebResponse response) {
        if (response.body == null) { toast(AppLanguage.text("Этот файл нельзя сохранить из ответа сайта")); return; }
        if (!resumed || isFinishing()) { try { response.body.close(); } catch (IOException ignored) {} return; }
        String mime = TransferFiles.mime(responseHeader(response, "Content-Type"));
        String name = android.webkit.URLUtil.guessFileName(response.uri, responseHeader(response, "Content-Disposition"), mime);
        EditText field = address(AppLanguage.text("Имя файла"), 16); field.setText(TransferFiles.safeName(name));
        LinearLayout form = column(); form.setPadding(dp(20), dp(10), dp(20), 0); form.addView(field, linear(-1, 54));
        form.addView(label(AppLanguage.text("Файл сохранится на устройстве, в том числе из приватной вкладки. Его можно экспортировать в выбранную папку."), 13, MUTED, false));
        java.util.concurrent.atomic.AtomicBoolean handedOff = new java.util.concurrent.atomic.AtomicBoolean();
        AlertDialog dialog = new RamoraDialog(this, theme).setTitle(AppLanguage.text("Скачать файл")).setView(form)
                .setNegativeButton(AppLanguage.text("Отмена"), null).setPositiveButton(AppLanguage.text("Скачать"), (choice, which) -> {
                    handedOff.set(true); response.setReadTimeoutMillis(30000);
                    long total = -1;
                    String encoding = responseHeader(response, "Content-Encoding");
                    if (encoding.isEmpty() || encoding.equalsIgnoreCase("identity")) try { total = Long.parseLong(responseHeader(response, "Content-Length")); } catch (Exception ignored) {}
                    TransferService.start(this, response.body, field.getText().toString(), mime, "download", total);
                    showTransfers("download");
                }).create();
        dialog.setOnDismissListener(ignored -> { if (!handedOff.get()) try { response.body.close(); } catch (IOException ignoredError) {} });
        dialog.show();
    }

    private static String responseHeader(org.mozilla.geckoview.WebResponse response, String key) {
        for (java.util.Map.Entry<String, String> entry : response.headers.entrySet()) if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
        return "";
    }

    private void showTransfers(String category) {
        LinearLayout panel = fullScreenPanel(AppLanguage.text(category.equals("offline") ? "Офлайн-страницы" : "Загрузки"), this::closeOverlay);
        transferCategory = category;
        panel.addView(label(AppLanguage.text(category.equals("offline") ? "Офлайн-копии сохраняются как PDF. Формы, видео и действия сайта в копии не работают." : "Файлы хранятся внутри RAMora. Экспортируйте нужные файлы в папку, чтобы сохранить их независимо от приложения."), 13, MUTED, false));
        if (category.equals("offline")) addAction(panel, "plus", AppLanguage.text("Сохранить текущую страницу (PDF)"), this::saveOfflinePage);
        transferList = column(); panel.addView(transferList, linear(-1, -2));
        renderTransfers(); root.postDelayed(refreshTransfers, 1000);
    }

    private void renderTransfers() {
        if (transferList == null) return;
        transferList.removeAllViews(); int shown = 0;
        for (TransferStore.Entry entry : transferStore.entries()) {
            if (!entry.category().equals(transferCategory)) continue;
            shown++;
            LinearLayout card = column(); card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackground(shape(theme.tile(), 16, theme.stroke()));
            TextView name = label(entry.name(), 16, PAPER, true); name.setMaxLines(2); card.addView(name);
            String state = AppLanguage.text(switch (entry.status()) {
                case "running" -> "Загружается"; case "complete" -> "Сохранено"; case "cancelled" -> "Отменено";
                case "interrupted" -> "Прервано перезапуском приложения"; default -> "Ошибка загрузки";
            });
            card.addView(label(state + " · " + android.text.format.Formatter.formatShortFileSize(this, entry.bytes()), 13, MUTED, false));
            if (!entry.error().isEmpty()) card.addView(label(AppLanguage.text(entry.error()), 12, MUTED, false));
            if (entry.status().equals("running")) {
                ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                progress.setIndeterminate(entry.total() <= 0);
                if (entry.total() > 0) progress.setProgress((int) Math.min(100, (entry.bytes() * 100.0) / entry.total()));
                card.addView(progress, linear(-1, 8));
                addAction(card, "close", AppLanguage.text("Отменить загрузку"), () -> TransferService.cancel(entry.id()));
            } else {
                if (entry.status().equals("complete")) {
                    addAction(card, "globe", AppLanguage.text("Открыть"), () -> openTransfer(entry));
                    addAction(card, "copy", AppLanguage.text("Экспортировать в папку"), () -> {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(entry.mime()).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, entry.name());
                        exportTransfer = entry.id();
                        try { startActivityForResult(intent, EXPORT_TRANSFER); } catch (ActivityNotFoundException error) { exportTransfer = null; toast(AppLanguage.text("На устройстве нет приложения для выбора файлов")); }
                    });
                }
                addAction(card, "trash", AppLanguage.text("Удалить файл"), () -> new RamoraDialog(this, theme).setTitle(AppLanguage.text("Удалить файл с устройства?"))
                        .setMessage(entry.name()).setNegativeButton(AppLanguage.text("Отмена"), null)
                        .setPositiveButton(AppLanguage.text("Удалить"), (dialog, which) -> { transferStore.delete(entry.id()); renderTransfers(); }).show());
            }
            transferList.addView(card, linear(-1, -2)); addSpace(transferList, 8);
        }
        if (shown == 0) transferList.addView(label(AppLanguage.text("Сохранённых файлов пока нет"), 15, MUTED, false));
    }

    private void openTransfer(TransferStore.Entry entry) {
        if (entry.category().equals("offline")) { startActivity(new Intent(this, OfflineViewerActivity.class).putExtra("id", entry.id())); return; }
        Uri uri = Uri.parse("content://" + getPackageName() + ".files/" + entry.id());
        Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, entry.mime()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("download", uri));
        try { startActivity(intent); } catch (ActivityNotFoundException error) { toast(AppLanguage.text("Нет приложения для этого формата. Экспортируйте файл в папку.")); }
    }

    private void exportTransfer(String id, Uri destination) {
        new Thread(() -> {
            try (java.io.InputStream input = new java.io.FileInputStream(transferStore.file(id, false)); java.io.OutputStream output = getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IOException();
                byte[] buffer = new byte[32768]; int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                runOnUiThread(() -> toast(AppLanguage.text("Файл экспортирован")));
            } catch (Exception error) { runOnUiThread(() -> toast(AppLanguage.text("Не удалось экспортировать файл"))); }
        }, "RAMora export").start();
    }

    private void saveOfflinePage() {
        BrowserEngine.Tab tab = current;
        if (savingPdf || tab == null || tab.session == null || tab.progress < 100) { toast(AppLanguage.text("Дождитесь загрузки страницы")); return; }
        new RamoraDialog(this, theme).setTitle(AppLanguage.text("Сохранить офлайн-копию?"))
                .setMessage(AppLanguage.text("PDF сохранится на устройстве, в том числе из приватной вкладки. Он не будет интерактивной копией сайта."))
                .setNegativeButton(AppLanguage.text("Отмена"), null).setPositiveButton(AppLanguage.text("Сохранить"), (dialog, which) -> {
                    if (savingPdf || tab.session == null) return;
                    savingPdf = true;
                    toast(AppLanguage.text("Создаём PDF-копию…"));
                    String title = tab.title.isEmpty() ? "page" : tab.title;
                    tab.session.saveAsPdf().accept(input -> {
                        savingPdf = false;
                        if (input == null) { toast(AppLanguage.text("Не удалось сохранить PDF")); return; }
                        TransferService.start(this, input, title + ".pdf", "application/pdf", "offline", -1);
                        if (resumed) showTransfers("offline");
                    }, error -> { savingPdf = false; toast(AppLanguage.text("Не удалось сохранить PDF")); });
                }).show();
    }

    private void showSitePermissions() {
        BrowserEngine.Tab tab = current;
        if (tab == null) return;
        String origin = SitePermissions.origin(tab.url);
        if (origin.isEmpty()) { toast(AppLanguage.text("Разрешения доступны только для HTTP/HTTPS-сайтов")); return; }
        LinearLayout panel = fullScreenPanel(AppLanguage.text("Разрешения этого сайта"), this::closeOverlay);
        panel.addView(label(origin, 17, theme.accent(), true));
        panel.addView(label(AppLanguage.text("Разрешение сайта не заменяет системное разрешение Android. Изменения перезагружают страницу и останавливают её камеру и микрофон."), 13, MUTED, false));
        if (tab.privateMode) panel.addView(label(AppLanguage.text("Выбор для приватного режима не записывается на диск."), 13, MUTED, false));
        String[] choices = {AppLanguage.text("Спрашивать"), AppLanguage.text("Разрешить"), AppLanguage.text("Блокировать")};
        for (String type : SitePermissions.TYPES) addAction(panel, "shield", SitePermissions.title(type) + " · " + choices[sitePermissions.get(origin, type, tab.privateMode)], () ->
                new RamoraDialog(this, theme).setTitle(SitePermissions.title(type)).setSingleChoiceItems(choices, sitePermissions.get(origin, type, tab.privateMode), (dialog, choice) -> {
                    sitePermissions.set(origin, type, choice, tab.privateMode); dialog.dismiss();
                    engine.updateSitePermission(tab, origin, type, choice).accept(ignored -> showSitePermissions(), error -> toast(AppLanguage.text("Не удалось обновить разрешение")));
                }).setNegativeButton(AppLanguage.text("Отмена"), null).show());
        addAction(panel, "tools", AppLanguage.text("Разрешения RAMora в Android"), () -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }

    private void showPageMenu() {
        PopupMenu menu = new PopupMenu(this, toolbar.getChildAt(toolbar.getChildCount() - 1));
        menu.getMenu().add(0, 1, 0, AppLanguage.text("Вперёд")).setEnabled(current != null && current.canGoForward);
        menu.getMenu().add(0, 2, 1, AppLanguage.text("Поделиться ссылкой"));
        menu.getMenu().add(0, 4, 2, AppLanguage.text("Запомнить вход на сайте"));
        menu.getMenu().add(0, 5, 3, AppLanguage.text("Загрузки"));
        menu.getMenu().add(0, 6, 4, AppLanguage.text("Разрешения этого сайта"));
        menu.getMenu().add(0, 7, 5, AppLanguage.text("Офлайн-страницы"));
        if (current != null && current.provider >= 0) {
            menu.getMenu().add(0, 3, 2, AppLanguage.text("Открыть как обычную вкладку"));
        }
        menu.setOnMenuItemClickListener(item -> {
            if (current == null) return false;
            switch (item.getItemId()) {
                case 1 -> {
                    if (current.session != null) current.session.goForward(true);
                }
                case 2 -> {
                    Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, current.url);
                    startActivity(Intent.createChooser(share, AppLanguage.text("Поделиться ссылкой")));
                }
                case 3 -> openSite(current.url, true);
                case 4 -> rememberCurrentSite();
                case 5 -> showTransfers("download");
                case 6 -> showSitePermissions();
                case 7 -> showTransfers("offline");
                default -> { return false; }
            }
            return true;
        });
        menu.show();
    }

    @Override
    public void onBackPressed() {
        if (!back()) super.onBackPressed();
    }

    private boolean back() {
        if (overlay.getVisibility() == View.VISIBLE) {
            Runnable action = overlayBack;
            if (action == null) closeOverlay(); else action.run();
        } else if (fullScreen && current != null && current.session != null) {
            current.session.exitFullScreen();
        } else if (current != null && current.canGoBack && current.session != null) {
            current.session.goBack(true);
        } else if (current != null && current.provider >= 0) {
            returnFromAi();
        } else if (!showHome) {
            goHome();
        } else {
            return false;
        }
        return true;
    }

    private void restoreTabs() {
        if (!preferences.getBoolean("restoreTabs", true)) return;
        try {
            JSONArray storage = new JSONArray(preferences.getString("tabs", "[]"));
            for (int i = 0; i < Math.min(MAX_TABS, storage.length()); i++) {
                JSONObject entry = storage.getJSONObject(i);
                String url = entry.getString("url");
                if (!BrowserEngine.isWebUrl(url)) continue;
                BrowserEngine.Tab tab = new BrowserEngine.Tab(url, -1);
                tab.title = entry.optString("title");
                tabs.add(tab);
            }
        } catch (JSONException ignored) {
            // Earlier valid entries can still be opened.
        }
        int initial = preferences.getInt("selected", -1);
        if (initial >= 0 && initial < tabs.size()) selected = tabs.get(initial);
    }

    private void persistTabs() {
        JSONArray storage = new JSONArray();
        for (BrowserEngine.Tab tab : tabs) {
            if (tab.privateMode) continue;
            JSONObject entry = new JSONObject();
            try {
                entry.put("url", tab.url);
                entry.put("title", tab.title);
            } catch (JSONException unexpected) {
                throw new IllegalStateException(unexpected);
            }
            storage.put(entry);
        }
        int selectedIndex = -1, regularIndex = 0;
        for (BrowserEngine.Tab tab : tabs) {
            if (tab.privateMode) continue;
            if (tab == selected) selectedIndex = regularIndex;
            regularIndex++;
        }
        preferences.edit().putString("tabs", storage.toString()).putInt("selected", selectedIndex).apply();
    }

    private void trimSessions(int keep) {
        int remaining = keep;
        if (current != null && current.session != null) remaining = Math.max(0, keep - 1);
        for (int i = recent.size() - 1; i >= 0; i--) {
            BrowserEngine.Tab tab = recent.get(i);
            if (tab == current || tab.session == null) continue;
            if (remaining == 0) engine.close(tab);
            else remaining--;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!appliedLanguage.equals(AppLanguage.resolve(this))) { recreate(); return; }
        resumed = true;
        lowMemoryVideo = false;
        engine.active(true);
        updateVideo();
    }

    @Override
    protected void onPause() {
        resumed = false;
        updateVideo();
        engine.active(false);
        super.onPause();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            lowMemoryVideo = true;
            trimSessions(current == null ? 0 : 1);
            updateVideo();
        }
    }

    @Override
    protected void onDestroy() {
        root.removeCallbacks(refreshTransfers);
        if (sitePermissions != null) sitePermissions.close();
        unregisterReceiver(powerChanges);
        unregisterReceiver(simChanges);
        video.dispose();
        for (BrowserEngine.Tab tab : recent) engine.close(tab);
        super.onDestroy();
    }

    private void updateVideo() {
        boolean powerSaver = getSystemService(PowerManager.class).isPowerSaveMode();
        video.play(preferences.getBoolean("videoAutoplay", true) && showHome && !libraryOpen && resumed && !lowMemoryVideo && !powerSaver ? videoUri : null);
    }

    private void saveVideo(Uri replacement) {
        Uri previous = videoUri;
        videoUri = replacement;
        preferences.edit().putString("wallpaper", replacement == null ? null : replacement.toString()).apply();
        lowMemoryVideo = false;
        updateVideo();
        if (previous != null && !previous.equals(replacement)) {
            try {
                getContentResolver().releasePersistableUriPermission(previous, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // The system can revoke access when the document is removed.
            }
        }
        updateControls();
    }

    private void showVideoCrop(Uri uri) {
        closeOverlay();
        overlay.setBackgroundColor(theme.base()); overlay.setOnClickListener(null); overlay.setVisibility(View.VISIBLE);
        LinearLayout panel = column(); overlay.addView(panel, frame(-1, -1, Gravity.TOP));
        panel.addView(label(AppLanguage.text("Обрезка · двигайте и увеличивайте двумя пальцами"), 15, PAPER, true), linear(-1, 55));
        CropEditor preview = new CropEditor(this, uri);
        cropEditor = preview;
        panel.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        addAction(panel, "video", AppLanguage.text("Применить видеофон"), () -> {
            preferences.edit().putFloat("videoX", preview.x)
                    .putFloat("videoY", preview.y)
                    .putFloat("videoZoom", preview.zoom).apply();
            video.setCrop(preferences.getFloat("videoX", 0), preferences.getFloat("videoY", 0), preferences.getFloat("videoZoom", 1));
            saveVideo(uri);
            goHome();
        });
        addAction(panel, "back", AppLanguage.text("Отмена"), this::showWallpaperSettings);
    }

    private SeekBar cropSlider(LinearLayout panel, String title, int value) {
        panel.addView(label(title, 13, MUTED, false));
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(value);
        panel.addView(bar, linear(-1, 42));
        return bar;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == EXPORT_TRANSFER) {
            String id = exportTransfer; exportTransfer = null;
            if (result == RESULT_OK && data != null && data.getData() != null && id != null) exportTransfer(id, data.getData());
            return;
        }
        if (request == FONT_PICKER && result == RESULT_OK && data != null && data.getData() != null) {
            engine.pageFonts().importFont(data.getData()).accept(ignored -> {
                if (!isFinishing() && !isDestroyed()) setPageFont(BrowserPageFonts.IMPORTED);
            }, error -> {
                if (!isFinishing() && !isDestroyed()) toast(AppLanguage.text("Выберите шрифт TTF или OTF размером до 4 МБ"));
            });
        } else if (request == ICON_PICKER && result == RESULT_OK && data != null && data.getData() != null) {
            selectCustomIcon(data.getData());
        } else if (request == WEB_PICKER) {
            finishWebPicker(result == RESULT_OK ? data : null);
        } else if (request == VIDEO_PICKER && result == RESULT_OK && data != null && data.getData() != null) {
            try {
                getContentResolver().takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                showVideoCrop(data.getData());
            } catch (SecurityException exception) {
                toast(AppLanguage.text("Не удалось сохранить доступ к видео"));
            }
        }
    }

    private void finishWebPicker(Intent data) {
        PromptDelegate.FilePrompt prompt = filePrompt;
        GeckoResult<PromptDelegate.PromptResponse> result = fileResult;
        filePrompt = null;
        fileResult = null;
        if (prompt == null || prompt.isComplete()) return;
        ArrayList<Uri> files = new ArrayList<>();
        if (data != null) {
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    Uri uri = data.getClipData().getItemAt(i).getUri();
                    if (uri != null) files.add(uri);
                }
            } else if (data.getData() != null) files.add(data.getData());
        }
        try {
            result.complete(files.isEmpty() ? prompt.dismiss() : prompt.confirm(this, files.toArray(new Uri[0])));
        } catch (IllegalArgumentException | SecurityException exception) {
            if (!prompt.isComplete()) result.complete(prompt.dismiss());
        }
    }

    private final class BrowserPrompts implements PromptDelegate {
        @Override
        public GeckoResult<PromptResponse> onFilePrompt(GeckoSession session, FilePrompt prompt) {
            if (filePrompt != null || prompt.type == FilePrompt.Type.FOLDER) {
                return GeckoResult.fromValue(prompt.dismiss());
            }
            Intent files = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
            files.setType("*/*");
            if (prompt.mimeTypes != null && prompt.mimeTypes.length > 0) {
                files.putExtra(Intent.EXTRA_MIME_TYPES, prompt.mimeTypes);
            }
            files.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, prompt.type == FilePrompt.Type.MULTIPLE);
            GeckoResult<PromptResponse> result = new GeckoResult<>();
            filePrompt = prompt;
            fileResult = result;
            try {
                startActivityForResult(files, WEB_PICKER);
            } catch (ActivityNotFoundException exception) {
                finishWebPicker(null);
            }
            return result;
        }

        @Override
        public GeckoResult<PromptResponse> onLoginSave(GeckoSession session,
                AutocompleteRequest<Autocomplete.LoginSaveOption> request) {
            if (current == null || current.session != session || !resumed || request.options.length == 0) {
                return GeckoResult.fromValue(request.dismiss());
            }
            Autocomplete.LoginSaveOption option = request.options[0];
            String host = Uri.parse(option.value.origin).getHost();
            if (host == null || option.value.username.trim().isEmpty()) {
                return GeckoResult.fromValue(request.dismiss());
            }
            GeckoResult<PromptResponse> result = new GeckoResult<>();
            new RamoraDialog(BrowserActivity.this, theme)
                    .setTitle(AppLanguage.text("Запомнить вход на ") + host + "?")
                    .setMessage(option.value.username + AppLanguage.text("\nВ профиле сохраняется только имя аккаунта."))
                    .setNegativeButton(AppLanguage.text("Пропустить"), (dialog, which) -> {
                        if (!request.isComplete()) result.complete(request.dismiss());
                    })
                    .setPositiveButton(AppLanguage.text("Запомнить"), (dialog, which) -> {
                        if (!request.isComplete()) result.complete(request.confirm(option));
                    })
                    .setOnCancelListener(dialog -> {
                        if (!request.isComplete()) result.complete(request.dismiss());
                    }).show();
            return result;
        }

        @Override
        public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession session, PopupPrompt prompt) {
            return GeckoResult.fromValue(prompt.confirm(org.mozilla.geckoview.AllowOrDeny.DENY));
        }
    }

    private EditText address(String hint, int size) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setTextSize(size);
        field.setTextColor(PAPER);
        field.setHintTextColor(MUTED);
        field.setBackgroundColor(Color.TRANSPARENT);
        field.setPadding(0, 0, 0, 0);
        field.setHint(hint);
        field.setContentDescription(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setSelectAllOnFocus(true);
        field.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_GO || (event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                submit(field);
                return true;
            }
            return false;
        });
        return field;
    }

    private void clearFocus() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
        root.requestFocus();
    }

    private FrameLayout iconButton(String glyph, String caption, int color, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        button.addView(new LineIcon(this, glyph, color, 22), frame(-1, -1, Gravity.CENTER));
        button.setBackground(clickBackground(Color.TRANSPARENT, 12, 0));
        makeButton(button, caption, action);
        return button;
    }

    private LinearLayout chip(String icon, String caption, Runnable action) {
        LinearLayout chip = row();
        chip.setBackground(clickBackground(theme.tile(), 20, theme.stroke()));
        chip.setPadding(dp(8), 0, dp(10), 0);
        chip.addView(new LineIcon(this, icon, theme.accent(), 16), linear(21, 28));
        TextView text = label(caption, 12, PAPER, true);
        text.setPadding(dp(4), 0, 0, 0);
        chip.addView(text, linear(-2, -2));
        makeButton(chip, caption, action);
        return chip;
    }

    private void makeButton(View view, String caption, Runnable action) {
        view.setOnClickListener(clicked -> action.run());
        view.setFocusable(true);
        view.setContentDescription(caption);
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }

    private TextView label(String text, float size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setIncludeFontPadding(false);
        if (bold) {
            Typeface system = label.getTypeface();
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                label.setTypeface(Typeface.create(system, 500, false));
            } else {
                label.setTypeface(system, Typeface.BOLD);
            }
        }
        return label;
    }

    private GradientDrawable shape(int fill, int radius, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private RippleDrawable clickBackground(int fill, int radius, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x49000000 | (theme.accent() & 0x00ffffff)),
                shape(fill, radius, stroke), shape(Color.WHITE, radius, 0));
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void addSpace(LinearLayout layout, int height) {
        layout.addView(new View(this), linear(1, height));
    }

    private LinearLayout.LayoutParams linear(int width, int height) {
        return new LinearLayout.LayoutParams(dp(width), dp(height));
    }

    private FrameLayout.LayoutParams frame(int width, int height, int gravity) {
        return new FrameLayout.LayoutParams(dp(width), dp(height), gravity);
    }

    private int dp(int size) {
        return size < 0 ? size : Math.round(size * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
