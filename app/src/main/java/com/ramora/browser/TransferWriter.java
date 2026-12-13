package com.ramora.browser;

import java.io.*;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

final class TransferWriter {
    static long copy(InputStream source, File partial, File complete, BooleanSupplier cancelled, LongConsumer progress) throws IOException {
        return copy(source, partial, complete, -1, cancelled, progress);
    }
    static long copy(InputStream source, File partial, File complete, long expected, BooleanSupplier cancelled, LongConsumer progress) throws IOException {
        long bytes = 0;
        try {
            if (complete.exists()) { source.close(); throw new IOException("Target exists"); }
            try (InputStream input = source; FileOutputStream output = new FileOutputStream(partial)) {
                byte[] buffer = new byte[32768]; int count;
                while ((count = input.read(buffer)) != -1) {
                    if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    output.write(buffer, 0, count); bytes += count; progress.accept(bytes);
                }
                if (cancelled.getAsBoolean()) throw new InterruptedIOException();
                if (expected >= 0 && bytes != expected) throw new EOFException("Incomplete response");
                output.getFD().sync();
            }
            if (cancelled.getAsBoolean()) throw new InterruptedIOException();
            if (!partial.renameTo(complete)) throw new IOException("Could not finalize file");
            return bytes;
        } catch (IOException | RuntimeException error) {
            partial.delete(); throw error;
        }
    }
}
