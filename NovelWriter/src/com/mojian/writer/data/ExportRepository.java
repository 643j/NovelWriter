package com.mojian.writer.data;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.mojian.writer.data.storage.AtomicFiles;
import com.mojian.writer.data.storage.StorageSchema;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Writes exports to Downloads (API 29+) or app documents and discovers backups. */
public final class ExportRepository {
    public static final class BackupFile {
        public final String name;
        public final long modifiedAt;
        public final long size;
        public final Uri uri;
        public final File file;

        BackupFile(String name, long modifiedAt, long size, Uri uri, File file) {
            this.name = name;
            this.modifiedAt = modifiedAt;
            this.size = size;
            this.uri = uri;
            this.file = file;
        }
    }

    private final Context context;

    public ExportRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public String exportText(String filename, String content) throws IOException {
        String name = filename;
        if (!name.toLowerCase(Locale.ROOT).endsWith(".txt")) name += ".txt";
        return exportFile(name, content, "text/plain");
    }

    public String exportJson(String filename, String content) throws IOException {
        return exportFile(filename, content, "application/json");
    }

    public List<BackupFile> listBackups() {
        List<BackupFile> result = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            String[] projection = new String[]{
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.DATE_MODIFIED,
                    MediaStore.MediaColumns.SIZE
            };
            String selection = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND "
                    + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
            String[] args = new String[]{
                    "%" + Environment.DIRECTORY_DOWNLOADS + "/墨笺%", "%.json"
            };
            try (Cursor cursor = context.getContentResolver().query(collection, projection,
                    selection, args, MediaStore.MediaColumns.DATE_MODIFIED + " DESC")) {
                if (cursor != null) {
                    int idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
                    int nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
                    int dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED);
                    int sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
                    while (cursor.moveToNext() && result.size() < 20) {
                        long id = cursor.getLong(idCol);
                        String name = cursor.getString(nameCol);
                        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".json")) continue;
                        result.add(new BackupFile(name, cursor.getLong(dateCol) * 1000L,
                                cursor.getLong(sizeCol),
                                ContentUris.withAppendedId(collection, id), null));
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            File base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (base == null) base = context.getFilesDir();
            File dir = new File(base, "墨笺");
            File[] files = dir.listFiles((d, name) ->
                    name != null && name.toLowerCase(Locale.ROOT).endsWith(".json"));
            if (files != null) {
                for (File f : files) {
                    result.add(new BackupFile(f.getName(), f.lastModified(), f.length(), null, f));
                }
            }
            Collections.sort(result, (a, b) -> Long.compare(b.modifiedAt, a.modifiedAt));
        }
        return result;
    }

    public String readBackup(BackupFile entry) throws IOException {
        if (entry == null) throw new IOException("备份不存在");
        if (entry.uri != null) {
            try (InputStream in = context.getContentResolver().openInputStream(entry.uri)) {
                if (in == null) throw new IOException("无法打开备份文件");
                return AtomicFiles.readText(in, StorageSchema.MAX_BACKUP_BYTES);
            }
        }
        if (entry.file != null) return AtomicFiles.readText(entry.file);
        throw new IOException("无法读取备份文件");
    }

    private String exportFile(String filename, String content, String mimeType) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/墨笺");
            Uri uri = context.getContentResolver().insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("无法在下载目录创建文件");
            try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("无法打开导出文件");
                out.write(content.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            return "下载/墨笺/" + filename;
        } else {
            File base = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (base == null) base = context.getFilesDir();
            File dir = new File(base, "墨笺");
            if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建导出目录");
            File target = new File(dir, filename);
            AtomicFiles.writeText(target, content);
            return target.getAbsolutePath();
        }
    }
}
