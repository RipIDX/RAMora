package com.ramora.browser;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class TransferFilesTest {
    public static void main(String[] args) throws Exception {
        require(!TransferFiles.validId("../secret"), "Traversal id accepted");
        require(!TransferFiles.validId(""), "Empty id accepted");
        require(TransferFiles.validId("12345678-1234-1234-1234-123456789abc"), "UUID id rejected");
        require(!TransferFiles.safeName("../../file.txt").contains("/"), "Filename traversal");
        require(TransferFiles.safeName(" ").equals("download"), "Empty filename fallback");
        require(TransferFiles.safeName("x".repeat(300)).length() == 120, "Filename length");
        require(!TransferFiles.safeName("image\u202Etxt.exe").contains("\u202E"), "Bidi filename control");
        require(TransferFiles.mime("text/plain; charset=utf-8").equals("text/plain"), "MIME parameters");
        require(TransferFiles.mime("text/plain\r\nInjected: yes").equals("application/octet-stream"), "MIME injection");
        Path temp = Files.createTempDirectory("ramora-transfers-");
        File partial = temp.resolve("copy.part").toFile(), target = temp.resolve("copy.data").toFile();
        byte[] bytes = new byte[90000]; Arrays.fill(bytes, (byte) 42); AtomicLong progress = new AtomicLong();
        long written = TransferWriter.copy(new ByteArrayInputStream(bytes), partial, target, () -> false, progress::set);
        require(written == bytes.length && progress.get() == bytes.length, "Length/progress mismatch");
        require(Arrays.equals(Files.readAllBytes(target.toPath()), bytes) && !partial.exists(), "Atomic complete file");
        try { TransferWriter.copy(new ByteArrayInputStream(bytes), partial, target, () -> false, progress::set); throw new AssertionError("Overwrote existing file"); }
        catch (IOException expected) { require(Arrays.equals(Files.readAllBytes(target.toPath()), bytes), "Existing data damaged"); }
        File cancelled = temp.resolve("cancel.data").toFile();
        try { TransferWriter.copy(new ByteArrayInputStream(bytes), partial, cancelled, () -> true, progress::set); throw new AssertionError("Cancellation ignored"); }
        catch (InterruptedIOException expected) { require(!partial.exists() && !cancelled.exists(), "Partial file leaked"); }
        InputStream failing = new InputStream() { int count; public int read() throws IOException { if (++count > 200) throw new IOException("test failure"); return 42; } };
        File failed = temp.resolve("failed.data").toFile();
        try { TransferWriter.copy(failing, partial, failed, () -> false, progress::set); throw new AssertionError("Read failure ignored"); }
        catch (IOException expected) { require(!partial.exists() && !failed.exists(), "Failed file published"); }
        try { TransferWriter.copy(new ByteArrayInputStream(new byte[4]), partial, failed, 100, () -> false, progress::set); throw new AssertionError("Truncated response accepted"); }
        catch (EOFException expected) { require(!partial.exists() && !failed.exists(), "Truncated file published"); }
        Files.delete(target.toPath()); Files.delete(temp);
        System.out.println("PASS: transfer names, MIME, ids, full copy, progress, overwrite protection, cancellation and read failure");
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
