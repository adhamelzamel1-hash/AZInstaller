package org.adham.azautomgr;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

public final class ApkProvider extends ContentProvider {
    static final String MIME_TYPE = ShizukuInstallPolicy.APK_MIME;

    static Uri updateUri(Context context, AppSpec spec, File file) {
        File expected = updateDirectory(context, spec);
        if (!expected.equals(file.getParentFile())
                || !file.getName().matches("[A-Za-z0-9][A-Za-z0-9._-]*\\.apk")) {
            throw new IllegalArgumentException("Invalid AZ app update APK");
        }
        return new Uri.Builder()
                .scheme("content")
                .authority(context.getPackageName() + ".downloads")
                .appendPath("update")
                .appendPath(spec.key)
                .appendPath(file.getName())
                .build();
    }

    static Uri repairUri(Context context, AppSpec spec, File file) {
        File expected = repairDirectory(context);
        if (!expected.equals(file.getParentFile())
                || !file.getName().matches(java.util.regex.Pattern.quote(spec.packageName)
                + "-\\d+\\.apk")) {
            throw new IllegalArgumentException("Invalid AZ app repair APK");
        }
        return new Uri.Builder()
                .scheme("content")
                .authority(context.getPackageName() + ".downloads")
                .appendPath("repair")
                .appendPath(file.getName())
                .build();
    }

    static File updateDirectory(Context context, AppSpec spec) {
        return new File(new File(context.getCacheDir(), "updates"), spec.key);
    }

    static File repairDirectory(Context context) {
        return new File(context.getCacheDir(), "repairs");
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return apk(uri) == null ? null : MIME_TYPE;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = apk(uri);
        if (!"r".equals(mode) || file == null || !file.isFile()) {
            throw new FileNotFoundException();
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        File file = apk(uri);
        if (file == null || !file.isFile()) {
            return null;
        }
        String[] columns = projection == null
                ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}
                : projection;
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        Object[] values = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) {
                values[i] = file.getName();
            } else if (OpenableColumns.SIZE.equals(columns[i])) {
                values[i] = file.length();
            }
        }
        cursor.addRow(values);
        return cursor;
    }

    private File apk(Uri uri) {
        Context context = getContext();
        if (context == null || uri == null) {
            return null;
        }
        List<String> segments = uri.getPathSegments();
        if (segments.size() == 3 && "update".equals(segments.get(0))) {
            AppSpec spec = spec(segments.get(1));
            String name = segments.get(2);
            if (spec == null || !name.matches("[A-Za-z0-9][A-Za-z0-9._-]*\\.apk")) {
                return null;
            }
            return new File(updateDirectory(context, spec), name);
        }
        if (segments.size() == 2 && "repair".equals(segments.get(0))) {
            String name = segments.get(1);
            if (!name.matches("[A-Za-z][A-Za-z0-9._]*-\\d+\\.apk")) {
                return null;
            }
            return new File(repairDirectory(context), name);
        }
        return null;
    }

    private static AppSpec spec(String key) {
        for (AppSpec spec : Catalog.apps()) {
            if (spec.key.equals(key)) {
                return spec;
            }
        }
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
