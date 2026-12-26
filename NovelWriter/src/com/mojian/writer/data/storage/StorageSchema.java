package com.mojian.writer.data.storage;

/**
 * On-disk format constants and version numbers.
 *
 * <p>Library and backup payloads evolve through explicit schema versions:
 * unversioned legacy library files are treated as schema 1; schema 2 adds the
 * explicit {@code schemaVersion} stamp without changing any existing field, so
 * older readers keep working. Backup files use the existing {@code version}
 * field (legacy version 1 -> current version 2).</p>
 *
 * <p>{@code stats.json} intentionally keeps its original flat
 * {@code {"yyyy-MM-dd": words}} shape as stats schema 1: wrapping it in an
 * envelope would break compatibility with existing files and readers. Any
 * future stats shape change must introduce an envelope plus a migration and
 * legacy fixture tests before it is written.</p>
 */
public final class StorageSchema {
    public static final int LEGACY_SCHEMA_VERSION = 1;
    public static final int LIBRARY_SCHEMA_VERSION = 2;
    public static final int STATS_SCHEMA_VERSION = 1;
    public static final int LEGACY_BACKUP_VERSION = 1;
    public static final int BACKUP_VERSION = 2;

    public static final String LIBRARY_FILE = "library.json";
    public static final String STATS_FILE = "stats.json";
    public static final String KEY_SCHEMA_VERSION = "schemaVersion";
    public static final String KEY_STATS_SCHEMA_VERSION = "statsSchemaVersion";
    public static final String KEY_VERSION = "version";
    public static final String KEY_FORMAT = "format";
    public static final String KEY_BOOKS = "books";
    public static final String KEY_STATS = "stats";
    public static final String KEY_SETTINGS = "settings";
    public static final String BACKUP_FORMAT = "mojian-backup";
    public static final long MAX_BACKUP_BYTES = 20L * 1024L * 1024L;

    private StorageSchema() {
    }
}
