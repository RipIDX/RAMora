package com.ramora.check;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.ImageView;
import org.json.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs in the target app without starting its Gecko-backed BrowserActivity. */
public final class TransferInstrumentation extends Instrumentation {
    private Context target;
    private ClassLoader loader;
    private Class<?> service;
    private final StringBuilder report = new StringBuilder();
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            target = getTargetContext(); loader = target.getClassLoader(); service = loader.loadClass("com.ramora.browser.TransferService");
            byte[] content = "RAMora Android service transfer fixture\n".getBytes(StandardCharsets.UTF_8);
            String id = start(new ByteArrayInputStream(content), "../test.txt", "text/plain", "download", content.length);
            JSONObject completed = waitFor(id, "complete");
            require(completed.getLong("bytes") == content.length, "Service byte count");
            Uri file = Uri.parse("content://com.ramora.browser.files/" + id);
            try (InputStream input = target.getContentResolver().openInputStream(file)) {
                ByteArrayOutputStream actual = new ByteArrayOutputStream(); byte[] buffer = new byte[1024]; int count;
                while ((count = input.read(buffer)) != -1) actual.write(buffer, 0, count);
                require(java.util.Arrays.equals(content, actual.toByteArray()), "Provider contents");
            }
            require("text/plain".equals(target.getContentResolver().getType(file)), "Provider MIME");
            try { target.getContentResolver().openFileDescriptor(file, "w"); throw new AssertionError("Provider allowed writes"); }
            catch (FileNotFoundException | SecurityException expected) {}
            report.append("PASS: foreground service, saved bytes, content provider read/MIME and write rejection\n");
            AtomicBoolean closed = new AtomicBoolean();
            InputStream slow = new InputStream() {
                public int read() throws IOException { if (closed.get()) throw new IOException("cancelled"); return 42; }
                public int read(byte[] b, int off, int len) throws IOException {
                    try { Thread.sleep(50); } catch (InterruptedException error) { Thread.currentThread().interrupt(); }
                    if (closed.get()) throw new IOException("cancelled"); java.util.Arrays.fill(b, off, off + len, (byte) 42); return len;
                }
                public void close() { closed.set(true); }
            };
            String cancelled = start(slow, "cancel.bin", "application/octet-stream", "download", -1);
            call(service, "cancel", new Class<?>[]{String.class}, cancelled);
            waitFor(cancelled, "cancelled");
            require(!new File(target.getFilesDir(), "transfers/" + cancelled + ".part").exists(), "Cancelled partial file");
            report.append("PASS: service cancellation and partial-file cleanup\n");
            String pdf = start(new ByteArrayInputStream(pdf()), "offline-test.pdf", "application/pdf", "offline", -1);
            waitFor(pdf, "complete");
            Intent viewerIntent = new Intent().setClassName(target, "com.ramora.browser.OfflineViewerActivity").putExtra("id", pdf).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Activity viewer = startActivitySync(viewerIntent);
            long until = System.currentTimeMillis() + 30000; boolean rendered = false;
            while (System.currentTimeMillis() < until) {
                final boolean[] state = {false}; runOnMainSync(() -> state[0] = hasImage(viewer.getWindow().getDecorView()));
                if (state[0]) { rendered = true; break; } Thread.sleep(250);
            }
            require(rendered, "Offline PDF did not render");
            report.append("PASS: offline PDF stored and rendered by native viewer\n");
            Class<?> permissions = loader.loadClass("com.ramora.browser.SitePermissions");
            Method origin = permissions.getDeclaredMethod("origin", String.class); origin.setAccessible(true);
            require("https://example.com".equals(origin.invoke(null, "https://EXAMPLE.com:443/path")), "Default-port origin");
            require("http://example.com:8080".equals(origin.invoke(null, "http://example.com:8080/path")), "Non-default-port origin");
            require("https://[::1]".equals(origin.invoke(null, "https://[::1]:443/path")), "IPv6 origin");
            require("".equals(origin.invoke(null, "file:///data/local/test")), "Non-web origin accepted");
            Class<?> appearance = loader.loadClass("com.ramora.browser.BrowserAppearance"); Field themes = appearance.getDeclaredField("THEMES"); themes.setAccessible(true);
            Object theme = ((Object[]) themes.get(null))[0];
            Constructor<?> constructor = permissions.getDeclaredConstructor(Activity.class, theme.getClass()); constructor.setAccessible(true);
            Object policy = constructor.newInstance(viewer, theme);
            Method set = permissions.getDeclaredMethod("set", String.class, String.class, int.class, boolean.class); set.setAccessible(true);
            Method get = permissions.getDeclaredMethod("get", String.class, String.class, boolean.class); get.setAccessible(true);
            set.invoke(policy, "https://permission.test", "camera", 2, false);
            require((Integer) get.invoke(policy, "https://permission.test", "camera", false) == 2, "Site block not saved");
            require((Integer) get.invoke(policy, "http://permission.test", "camera", false) == 0, "Permission leaked across scheme");
            set.invoke(policy, "https://private.test", "microphone", 1, true);
            Object fresh = constructor.newInstance(viewer, theme);
            require((Integer) get.invoke(fresh, "https://private.test", "microphone", true) == 0, "Private permission persisted");
            report.append("PASS: permission origin isolation, persistence and private-mode policy\n");
            runOnMainSync(viewer::finish);
            result.putString("stream", report.toString()); finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            StringWriter stack = new StringWriter(); error.printStackTrace(new PrintWriter(stack));
            result.putString("stream", report + "FAIL: " + stack); finish(Activity.RESULT_CANCELED, result);
        }
    }
    private String start(InputStream input, String name, String mime, String category, long total) throws Exception {
        return (String) call(service, "start", new Class<?>[]{Context.class, InputStream.class, String.class, String.class, String.class, long.class}, target, input, name, mime, category, total);
    }
    private static Object call(Class<?> owner, String name, Class<?>[] types, Object... args) throws Exception { Method method = owner.getDeclaredMethod(name, types); method.setAccessible(true); return method.invoke(null, args); }
    private JSONObject waitFor(String id, String status) throws Exception {
        long until = System.currentTimeMillis() + 45000;
        while (System.currentTimeMillis() < until) {
            JSONArray data = new JSONArray(target.getSharedPreferences("transfers", Context.MODE_PRIVATE).getString("entries", "[]"));
            for (int i = 0; i < data.length(); i++) {
                JSONObject row = data.getJSONObject(i);
                if (!id.equals(row.getString("id"))) continue;
                if (status.equals(row.getString("status"))) return row;
                if (!"running".equals(row.getString("status"))) throw new AssertionError("Unexpected transfer state: " + row);
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Timeout waiting for transfer " + status);
    }
    private static boolean hasImage(View view) {
        if (view instanceof ImageView && ((ImageView) view).getDrawable() != null) return true;
        if (view instanceof ViewGroup) { ViewGroup group = (ViewGroup) view; for (int i = 0; i < group.getChildCount(); i++) if (hasImage(group.getChildAt(i))) return true; }
        return false;
    }
    private static byte[] pdf() throws Exception {
        ByteArrayOutputStream file = new ByteArrayOutputStream(); file.write("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));
        String text = "BT /F1 18 Tf 20 350 Td (RAMora offline test) Tj ET";
        String[] objects = {"<< /Type /Catalog /Pages 2 0 R >>", "<< /Type /Pages /Kids [3 0 R] /Count 1 >>", "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 400] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>", "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>", "<< /Length " + text.length() + " >>\nstream\n" + text + "\nendstream"};
        int[] offsets = new int[objects.length];
        for (int i = 0; i < objects.length; i++) { offsets[i] = file.size(); file.write(((i + 1) + " 0 obj\n" + objects[i] + "\nendobj\n").getBytes(StandardCharsets.US_ASCII)); }
        int xref = file.size(); file.write(("xref\n0 6\n0000000000 65535 f \n").getBytes(StandardCharsets.US_ASCII));
        for (int offset : offsets) file.write(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", offset).getBytes(StandardCharsets.US_ASCII));
        file.write(("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n").getBytes(StandardCharsets.US_ASCII)); return file.toByteArray();
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
