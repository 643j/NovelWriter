package com.mojian.writer.data.storage;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/**
 * Central migration pipeline for persisted JSON documents.
 *
 * <p>Each migration is a small, ordered step. New schema versions must add a
 * step here and a legacy fixture under {@code tests/fixtures/}.</p>
 */
public final class SchemaMigrator {
    private SchemaMigrator() {
    }

    /** Upgrades a library document in place to the current schema version. */
    public static JSONObject migrateLibrary(JSONObject root) throws IOException {
        if (root == null) throw new IOException("作品库数据为空");
        int version = readVersion(root, StorageSchema.KEY_SCHEMA_VERSION,
                StorageSchema.LEGACY_SCHEMA_VERSION, "作品库");
        if (version < StorageSchema.LEGACY_SCHEMA_VERSION
                || version > StorageSchema.LIBRARY_SCHEMA_VERSION) {
            throw new IOException("作品库版本不受支持：" + version);
        }
        if (version < StorageSchema.LIBRARY_SCHEMA_VERSION) {
            migrateLibraryV1ToV2(root);
            version = 2;
        }
        try {
            root.put(StorageSchema.KEY_SCHEMA_VERSION, version);
        } catch (JSONException e) {
            throw new IOException("无法写入作品库版本", e);
        }
        return root;
    }

    /** Upgrades a backup document in place to the current backup format version. */
    public static JSONObject migrateBackup(JSONObject root) throws IOException {
        if (root == null) throw new IOException("备份文件为空");
        int version = readVersion(root, StorageSchema.KEY_VERSION,
                StorageSchema.LEGACY_BACKUP_VERSION, "备份");
        if (version < StorageSchema.LEGACY_BACKUP_VERSION
                || version > StorageSchema.BACKUP_VERSION) {
            throw new IOException("备份版本不受支持：" + version);
        }
        if (version < StorageSchema.BACKUP_VERSION) {
            migrateBackupV1ToV2(root);
            version = StorageSchema.BACKUP_VERSION;
        }
        int librarySchema = readVersion(root, StorageSchema.KEY_SCHEMA_VERSION,
                StorageSchema.LIBRARY_SCHEMA_VERSION, "备份中的作品库");
        if (librarySchema > StorageSchema.LIBRARY_SCHEMA_VERSION) {
            throw new IOException("备份中的作品库版本不受支持：" + librarySchema);
        }
        try {
            root.put(StorageSchema.KEY_VERSION, version);
            root.put(StorageSchema.KEY_SCHEMA_VERSION, StorageSchema.LIBRARY_SCHEMA_VERSION);
            root.put(StorageSchema.KEY_STATS_SCHEMA_VERSION, StorageSchema.STATS_SCHEMA_VERSION);
        } catch (JSONException e) {
            throw new IOException("无法写入备份版本", e);
        }
        return root;
    }

    private static int readVersion(JSONObject root, String key, int fallback, String label)
            throws IOException {
        if (!root.has(key)) return fallback;
        Object raw = root.opt(key);
        if (raw instanceof Number) return ((Number) raw).intValue();
        try {
            return Integer.parseInt(String.valueOf(raw).trim());
        } catch (Exception e) {
            throw new IOException(label + "版本号无效");
        }
    }

    /**
     * v1 is the original unversioned library payload. Its book/chapter/outline/
     * setting/version field names are identical to v2, so the migration stamps
     * the envelope without rewriting user data; the codec's per-field defaults
     * remain responsible for filling optional legacy fields.
     */
    private static void migrateLibraryV1ToV2(JSONObject root) throws IOException {
        try {
            root.put(StorageSchema.KEY_SCHEMA_VERSION, StorageSchema.LIBRARY_SCHEMA_VERSION);
        } catch (JSONException e) {
            throw new IOException("作品库迁移失败", e);
        }
    }

    /**
     * Backup v1 kept books/stats/settings directly at the root. v2 preserves
     * that layout and adds explicit schema metadata, so both versions are
     * readable by the same codec and new backups remain importable by older
     * readers that ignore unknown keys.
     */
    private static void migrateBackupV1ToV2(JSONObject root) throws IOException {
        try {
            root.put(StorageSchema.KEY_SCHEMA_VERSION, StorageSchema.LIBRARY_SCHEMA_VERSION);
            root.put(StorageSchema.KEY_STATS_SCHEMA_VERSION, StorageSchema.STATS_SCHEMA_VERSION);
        } catch (JSONException e) {
            throw new IOException("备份迁移失败", e);
        }
    }
}
