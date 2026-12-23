package io.github.hsdcy.gpsspeed;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;

/** 极简文件分享 Provider：把 App 内可访问文件映射为 content:// 供系统分享/其他应用打开 */
public class FileShareProvider extends ContentProvider {
    public static final String AUTHORITY = "io.github.hsdcy.gpsspeed.files";

    private File fileFromUri(Uri uri) {
        try {
            String p = uri.getLastPathSegment();
            if (p == null || p.isEmpty()) return null;
            File f = new File(p);
            if (!f.exists() || !f.isFile()) return null;
            String canon = f.getCanonicalPath();
            Context ctx = getContext();
            if (ctx == null) return null;
            java.util.ArrayList<File> roots = new java.util.ArrayList<>();
            roots.add(Environment.getExternalStorageDirectory());
            File[] dirs = ctx.getExternalFilesDirs(null);
            if (dirs != null) for (File d : dirs) if (d != null) roots.add(d);
            File ext = ctx.getExternalFilesDir(null);
            if (ext != null) roots.add(ext);
            roots.add(ctx.getFilesDir());
            for (File r : roots) {
                if (r == null) continue;
                String rp = r.getCanonicalPath();
                if (canon.equals(rp) || canon.startsWith(rp + File.separator)) return new File(canon);
            }
            return null;
        } catch (Throwable e) { return null; }
    }

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = fileFromUri(uri);
        String[] cols = projection != null ? projection : new String[]{MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols);
        if (f != null && f.exists()) {
            Object[] row = new Object[cols.length];
            for (int i = 0; i < cols.length; i++) {
                if (MediaStore.MediaColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
                else if (MediaStore.MediaColumns.SIZE.equals(cols[i])) row[i] = f.length();
                else row[i] = null;
            }
            c.addRow(row);
        }
        return c;
    }

    @Override public String getType(Uri uri) {
        File f = fileFromUri(uri);
        if (f == null) return "*/*";
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase() : "";
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime != null ? mime : "*/*";
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFromUri(uri);
        if (f == null || !f.exists() || !f.isFile()) throw new FileNotFoundException(String.valueOf(uri));
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
