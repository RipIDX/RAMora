package com.ramora.browser;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.FileNotFoundException;

public final class TransferProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    private TransferStore.Entry entry(Uri uri) {
        if (!(getContext().getPackageName() + ".files").equals(uri.getAuthority())
                || uri.getPathSegments().size() != 1 || !TransferFiles.validId(uri.getLastPathSegment())) return null;
        TransferStore.Entry entry = new TransferStore(getContext()).get(uri.getLastPathSegment());
        return entry != null && entry.status().equals("complete") ? entry : null;
    }
    @Override public String getType(Uri uri) { TransferStore.Entry item = entry(uri); return item == null ? "application/octet-stream" : item.mime(); }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        TransferStore.Entry item = entry(uri);
        if (item == null || !"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(new TransferStore(getContext()).file(item.id(), false), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        TransferStore.Entry item = entry(uri);
        String[] columns = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        if (item != null) {
            Object[] values = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) values[i] = OpenableColumns.DISPLAY_NAME.equals(columns[i]) ? item.name() : OpenableColumns.SIZE.equals(columns[i]) ? item.bytes() : null;
            cursor.addRow(values);
        }
        return cursor;
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
