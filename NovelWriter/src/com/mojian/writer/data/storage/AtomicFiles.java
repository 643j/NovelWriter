package com.mojian.writer.data.storage;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** UTF-8 file helpers with atomic replacement and a last-known-good .bak copy. */
public final class AtomicFiles {
    private AtomicFiles() {
    }

    /**
     * Writes via a same-directory temporary file and keeps the previous version
     * as .bak. A crash mid-save therefore leaves either the old file or the new
     * one intact instead of truncating library.json.
     */
    public static void writeText(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File temp = tempOf(file);
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
            try {
                out.getFD().sync();
            } catch (IOException ignored) {
                // Some virtual filesystems do not support fsync; the rename below
                // still gives us atomic replacement.
            }
        }
        File backup = backupOf(file);
        if (file.exists()) {
            if (backup.exists()) backup.delete();
            if (!file.renameTo(backup)) backup = null;
        }
        if (!temp.renameTo(file)) {
            if (backup != null && backup.exists() && !file.exists()) backup.renameTo(file);
            temp.delete();
            throw new IOException("无法写入 " + file.getName());
        }
    }

    public static String readText(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /** Reads a stream as UTF-8 while enforcing the backup size limit. */
    public static String readText(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        long total = 0;
        while ((n = in.read(buffer)) != -1) {
            total += n;
            if (total > maxBytes) throw new IOException("备份文件超过 20 MB");
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Parser callback used by {@link #loadWithBackup(File, TextParser)}. */
    public interface TextParser<T> {
        T parse(String text) throws Exception;
    }

    /**
     * Reads and parses {@code file}, falling back to its {@code .bak} copy when
     * the primary file is unreadable or malformed. Mirrors the store's startup
     * recovery rule: a missing primary file does not resurrect a stale backup.
     */
    public static <T> T loadWithBackup(File file, TextParser<T> parser) {
        if (file == null || !file.exists()) return null;
        try {
            return parser.parse(readText(file));
        } catch (Exception e) {
            e.printStackTrace();
        }
        File backup = backupOf(file);
        if (backup.exists()) {
            try {
                return parser.parse(readText(backup));
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return null;
    }

    public static File backupOf(File file) {
        File parent = file.getParentFile();
        return parent == null ? new File(file.getName() + ".bak")
                : new File(parent, file.getName() + ".bak");
    }

    public static File tempOf(File file) {
        File parent = file.getParentFile();
        return parent == null ? new File(file.getName() + ".tmp")
                : new File(parent, file.getName() + ".tmp");
    }

    public static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
