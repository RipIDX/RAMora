package com.ramora.browser;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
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
                0xff1a130a, 0xff271d11, 0xff33271a, 0xff5d4931)
    };

    private static final String SHORTCUT_ID = "ramora_custom";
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
            if (theme != selected) setAlias(manager, theme, PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
        }
        if (customIcon() == null) updatePinnedIcon(Icon.createWithResource(context, selected.icon()));
    }

    boolean pinCustomIcon(Bitmap bitmap) {
        if (bitmap == null) return false;
        ShortcutManager manager = context.getSystemService(ShortcutManager.class);
        if (manager == null || !manager.isRequestPinShortcutSupported()) return false;
        ShortcutInfo shortcut = shortcut(Icon.createWithBitmap(bitmap));
        for (ShortcutInfo pinned : manager.getPinnedShortcuts()) {
            if (SHORTCUT_ID.equals(pinned.getId())) return manager.updateShortcuts(Collections.singletonList(shortcut));
        }
        return manager.requestPinShortcut(shortcut, null);
    }

    void resetCustomIcon(Theme theme) {
        iconFile.delete();
        updatePinnedIcon(Icon.createWithResource(context, theme.icon()));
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
