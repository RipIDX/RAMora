package com.ramora.browser;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;

final class BrowserAppearance {
    record Theme(String name, String alias, int icon, int accent, int base, int panel, int tile, int stroke) {}

    static final Theme[] THEMES = {
        new Theme("Изумрудный", "LauncherGreen", R.drawable.ramora_icon, 0xff67f7a9,
                0xff07150f, 0xff0d2118, 0xff132b20, 0xff26543d),
        new Theme("Голубой", "LauncherBlue", R.drawable.ramora_icon_blue, 0xff8ad9ff,
                0xff091621, 0xff102332, 0xff172d3e, 0xff31536b),
        new Theme("Лавандовый", "LauncherLavender", R.drawable.ramora_icon_lavender, 0xffc7adff,
                0xff150f22, 0xff211831, 0xff2b2240, 0xff514271),
        new Theme("Янтарный", "LauncherAmber", R.drawable.ramora_icon_amber, 0xffffce77,
                0xff1a130a, 0xff271d11, 0xff33271a, 0xff5d4931),
        new Theme("Красный", "LauncherRed", R.drawable.ramora_icon_red, 0xffff7783,
                0xff1d0b0e, 0xff301419, 0xff402027, 0xff743743),
        new Theme("Оранжевый", "LauncherOrange", R.drawable.ramora_icon_orange, 0xffffac70,
                0xff201008, 0xff321c10, 0xff43291b, 0xff79513a),
        new Theme("Жёлтый", "LauncherYellow", R.drawable.ramora_icon_yellow, 0xffffe376,
                0xff1c1909, 0xff2d2812, 0xff3b351b, 0xff6c6234),
        new Theme("Индиго", "LauncherIndigo", R.drawable.ramora_icon_indigo, 0xffa3aaff,
                0xff101126, 0xff1a1d38, 0xff26294b, 0xff464c82)
    };

    private static final String SHORTCUT_ID = "ramora_custom";
    static Theme customTheme(int color) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(color, hsv);
        int accent = android.graphics.Color.HSVToColor(hsv);
        float hue = hsv[0], saturation = hsv[1];
        return new Theme("Свой цвет", "LauncherGreen", R.drawable.ramora_icon, accent,
                android.graphics.Color.HSVToColor(new float[]{hue, saturation * .65f, .085f}),
                android.graphics.Color.HSVToColor(new float[]{hue, saturation * .6f, .14f}),
                android.graphics.Color.HSVToColor(new float[]{hue, saturation * .5f, .20f}),
                android.graphics.Color.HSVToColor(new float[]{hue, saturation * .6f, .34f}));
    }
    private final Context context;
    private final AtomicFile iconFile;

    BrowserAppearance(Context context) {
        this.context = context;
        iconFile = new AtomicFile(new File(context.getFilesDir(), "launcher-icon.png"));
    }

    Bitmap customIcon() {
        try (FileInputStream input = iconFile.openRead()) {
            return BitmapFactory.decodeStream(input);
        } catch (IOException ignored) {
            return null;
        }
    }

    Bitmap importIcon(Uri uri) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new FileNotFoundException();
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Image has no dimensions");

        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 512) {
            options.inSampleSize *= 2;
        }
        Bitmap decoded;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new FileNotFoundException();
            decoded = BitmapFactory.decodeStream(input, null, options);
        }
        if (decoded == null) throw new IOException("Image could not be decoded");

        int side = Math.min(decoded.getWidth(), decoded.getHeight());
        Bitmap crop = Bitmap.createBitmap(decoded, (decoded.getWidth() - side) / 2,
                (decoded.getHeight() - side) / 2, side, side);
        Bitmap scaled = Bitmap.createScaledBitmap(crop, 192, 192, true);
        FileOutputStream output = iconFile.startWrite();
        try {
            if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("Could not encode icon");
            iconFile.finishWrite(output);
        } catch (IOException | RuntimeException error) {
            iconFile.failWrite(output);
            throw error;
        }
        return scaled;
    }

    void selectLauncherTheme(Theme selected) {
        PackageManager manager = context.getPackageManager();
        setAlias(manager, selected, PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
        for (Theme theme : THEMES) {
            if (!theme.alias().equals(selected.alias())) setAlias(manager, theme, PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
        }
        if (customIcon() == null) updatePinnedIcon(Icon.createWithResource(context, selected.icon()));
    }

    boolean pinCustomIcon(Bitmap bitmap) {
        if (bitmap == null) return false;
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null || !manager.isRequestPinShortcutSupported()) return false;
        ShortcutInfo shortcut = shortcut(Icon.createWithBitmap(bitmap));
        manager.enableShortcuts(Collections.singletonList(SHORTCUT_ID));
        for (ShortcutInfo pinned : manager.getPinnedShortcuts()) {
            if (SHORTCUT_ID.equals(pinned.getId())) {
                boolean updated = manager.updateShortcuts(Collections.singletonList(shortcut));
                return updated;
            }
        }
        Intent callback = new Intent(context, ShortcutPinnedReceiver.class);
        PendingIntent confirmed = PendingIntent.getBroadcast(context, 0, callback,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return manager.requestPinShortcut(shortcut, confirmed.getIntentSender());
    }

    void resetCustomIcon(Theme theme) {
        iconFile.delete();
        selectLauncherTheme(theme);
        ShortcutManager shortcuts = context.getSystemService(ShortcutManager.class);
        if (shortcuts != null) shortcuts.disableShortcuts(Collections.singletonList(SHORTCUT_ID));
    }

    void ensureLauncherAvailable() {
        PackageManager manager = context.getPackageManager();
        for (Theme theme : THEMES) {
            int state = manager.getComponentEnabledSetting(new ComponentName(context.getPackageName(), context.getPackageName() + "." + theme.alias()));
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && theme == THEMES[0])) { disableRecovery(manager); return; }
        }
        int index = context.getSharedPreferences("browser", Context.MODE_PRIVATE).getInt("theme", 0);
        Theme selected = THEMES[Math.max(0, Math.min(index, THEMES.length - 1))];
        setAlias(manager, selected, PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
        disableRecovery(manager);
    }

    private void disableRecovery(PackageManager manager) {
        ComponentName recovery = new ComponentName(context.getPackageName(), context.getPackageName() + ".LauncherRecovery");
        manager.setComponentEnabledSetting(recovery, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
    }

    private void updatePinnedIcon(Icon icon) {
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null) return;
        for (ShortcutInfo pinned : manager.getPinnedShortcuts()) {
            if (SHORTCUT_ID.equals(pinned.getId())) {
                manager.updateShortcuts(Collections.singletonList(shortcut(icon)));
                return;
            }
        }
    }

    private ShortcutInfo shortcut(Icon icon) {
        return new ShortcutInfo.Builder(context, SHORTCUT_ID)
                .setShortLabel("RAMora")
                .setIcon(icon)
                .setIntent(new Intent(context, BrowserActivity.class).setAction(Intent.ACTION_MAIN))
                .build();
    }

    private void setAlias(PackageManager manager, Theme theme, int state) {
        ComponentName alias = new ComponentName(context.getPackageName(), context.getPackageName() + "." + theme.alias());
        if (manager.getComponentEnabledSetting(alias) != state) {
            manager.setComponentEnabledSetting(alias, state, PackageManager.DONT_KILL_APP);
        }
    }
}
