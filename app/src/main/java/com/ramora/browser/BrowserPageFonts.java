package com.ramora.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.text.PositionedGlyphs;
import android.graphics.text.TextRunShaper;
import android.net.Uri;
import android.os.Build;
import android.util.AtomicFile;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

final class BrowserPageFonts {
    static final String MODE_KEY = "page_font_mode";
    static final int SITE = 0;
    static final int SYSTEM = 1;
    static final int IMPORTED = 2;

    private static final String EXTENSION_ID = "page-fonts@ramora.local";
    private static final String NATIVE_APP = "ramoraPageFonts";
    private static final int MAX_FONT_BYTES = 4 * 1024 * 1024;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    private final Context context;
    private final SharedPreferences preferences;
    private final AtomicFile importedFont;
    private volatile Typeface systemTypeface = Typeface.DEFAULT;
    private Typeface cachedTypeface;
    private int cachedMode = SITE;
    private String fontUrl = "";

    BrowserPageFonts(Context context) {
        this.context = context.getApplicationContext();
        preferences = this.context.getSharedPreferences("browser", Context.MODE_PRIVATE);
        importedFont = new AtomicFile(new File(this.context.getFilesDir(), "page-font.sfnt"));
    }

    void setSystemTypeface(Typeface typeface) {
        systemTypeface = typeface == null ? Typeface.DEFAULT : typeface;
    }

    GeckoResult<Void> connect(WebExtensionController extensions) {
        return extensions.ensureBuiltIn("resource://android/assets/page-fonts/", EXTENSION_ID)
                .then(extension -> extensions.setAllowedInPrivateBrowsing(extension, true))
                .accept(extension -> {
                    extension.setMessageDelegate(new WebExtension.MessageDelegate() {
                    @Override
                    public GeckoResult<Object> onMessage(String app, Object message, WebExtension.MessageSender sender) {
                        if (!NATIVE_APP.equals(app) || !"page-font".equals(message)
                                || !EXTENSION_ID.equals(sender.webExtension.id)
                                || sender.environmentType != WebExtension.MessageSender.ENV_TYPE_EXTENSION
                                || sender.session != null) {
                            return GeckoResult.fromValue(false);
                        }
                        if (preferences.getInt(MODE_KEY, SITE) == SITE) return GeckoResult.fromValue(false);
                        GeckoResult<Object> result = new GeckoResult<>();
                        WORKER.execute(() -> result.complete(currentFont()));
                        return result;
                    }
                }, NATIVE_APP);
                }, error -> android.util.Log.w("RAMora", "Could not install page fonts", error));
    }

    boolean hasImportedFont() {
        return importedFont.getBaseFile().isFile();
    }

    GeckoResult<Void> importFont(Uri uri) {
        GeckoResult<Void> result = new GeckoResult<>();
        WORKER.execute(() -> {
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                if (stream == null) throw new IOException("Font document is unavailable");
                byte[] bytes = readFont(stream);
                if (fontType(bytes) == null) throw new IOException("Expected a TTF or OTF font");
                FileOutputStream output = importedFont.startWrite();
                try {
                    output.write(bytes);
                    importedFont.finishWrite(output);
                } catch (IOException error) {
                    importedFont.failWrite(output);
                    throw error;
                }
                cachedMode = SITE;
                result.complete(null);
            } catch (IOException | RuntimeException error) {
                result.completeExceptionally(error);
            }
        });
        return result;
    }

    void clearCache() {
        WORKER.execute(() -> {
            cachedMode = SITE;
            cachedTypeface = null;
            fontUrl = "";
        });
    }

    private Object currentFont() {
        int mode = preferences.getInt(MODE_KEY, SITE);
        if (mode == SITE) return false;
        Typeface typeface = systemTypeface;
        if (mode == cachedMode && (mode != SYSTEM || typeface == cachedTypeface)) return fontUrl;
        String next = "";
        try {
            byte[] bytes;
            if (mode == IMPORTED) {
                try (InputStream stream = importedFont.openRead()) {
                    bytes = readFont(stream);
                }
            } else if (Build.VERSION.SDK_INT >= 31) {
                bytes = readSystemFont(typeface);
            } else {
                bytes = new byte[0];
            }
            String type = fontType(bytes);
            if (type != null) next = "data:font/" + type + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (IOException | RuntimeException ignored) {
            // Gecko can still use its generic system font when Android has no readable face.
        }
        cachedMode = mode;
        cachedTypeface = typeface;
        fontUrl = next;
        return fontUrl;
    }

    @android.annotation.TargetApi(31)
    private static byte[] readSystemFont(Typeface typeface) {
        Paint paint = new Paint();
        paint.setTypeface(typeface);
        paint.setTextSize(18);
        PositionedGlyphs sample = TextRunShaper.shapeTextRun("Aa", 0, 2, 0, 2, 0, 0, false, paint);
        if (sample.glyphCount() == 0) return new byte[0];
        ByteBuffer font = sample.getFont(0).getBuffer().asReadOnlyBuffer();
        font.rewind();
        if (font.remaining() > MAX_FONT_BYTES) return new byte[0];
        byte[] content = new byte[font.remaining()];
        font.get(content);
        return content;
    }

    private static byte[] readFont(InputStream stream) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] block = new byte[8192];
        int count;
        while ((count = stream.read(block)) != -1) {
            if (bytes.size() + count > MAX_FONT_BYTES) throw new IOException("Font is larger than 4 MiB");
            bytes.write(block, 0, count);
        }
        return bytes.toByteArray();
    }

    private static String fontType(byte[] bytes) {
        if (bytes.length < 12) return null;
        if (bytes[0] == 0 && bytes[1] == 1 && bytes[2] == 0 && bytes[3] == 0) return "ttf";
        if (bytes[0] == 'O' && bytes[1] == 'T' && bytes[2] == 'T' && bytes[3] == 'O') return "otf";
        return null;
    }
}
