package com.example.bradsaucier_eventtracker;

import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.util.Objects;

final class EventMigration {
    private static final String REPLACEMENT = "events_v2";
    private static final String COMPARE_COLUMNS = EventsSchema.COLUMNS
            + ", typeof(user_id), typeof(notes), typeof(phone_number)";
    private static final int DIAGNOSTIC_LIMIT = 20;

    private EventMigration() {
    }

    static void upgrade(SQLiteDatabase database) {
        try (Cursor invalid = database.rawQuery(EventsSchema.invalidLegacyRows(), null)) {
            rejectLegacyRows(invalid, 0, null);
        }
        try (Cursor orphans = database.rawQuery("PRAGMA foreign_key_check(events)", null)) {
            rejectLegacyRows(orphans, 1, "foreign_key");
        }

        long eventCount = count(database, EventsSchema.TABLE);
        Long previousEventSequence = sequence(database, EventsSchema.TABLE);
        Long previousUserSequence = sequence(database, "users");
        // The helper owns the transaction. Only the child table is replaced, with FK checks on.
        database.execSQL(EventsSchema.createTable(REPLACEMENT));
        database.execSQL("INSERT INTO " + REPLACEMENT + " (" + EventsSchema.COLUMNS + ")"
                + " SELECT " + EventsSchema.COLUMNS + " FROM " + EventsSchema.TABLE);

        if (count(database, REPLACEMENT) != eventCount
                || hasDifference(database, EventsSchema.TABLE, REPLACEMENT)
                || hasDifference(database, REPLACEMENT, EventsSchema.TABLE)) {
            throw new SQLiteException("Event copy verification failed");
        }

        database.execSQL("DROP TABLE " + EventsSchema.TABLE);
        database.execSQL("ALTER TABLE " + REPLACEMENT + " RENAME TO " + EventsSchema.TABLE);
        restoreSequence(database, previousEventSequence);
        database.execSQL(EventsSchema.CREATE_INDEX);

        try (Cursor violations = database.rawQuery("PRAGMA foreign_key_check", null)) {
            if (violations.moveToFirst()) {
                throw new SQLiteException("Event foreign key verification failed");
            }
        }
        if (count(database, EventsSchema.TABLE) != eventCount
                || !Objects.equals(previousUserSequence, sequence(database, "users"))) {
            throw new SQLiteException("Event migration verification failed");
        }
    }

    private static void rejectLegacyRows(Cursor rows, int idColumn, String fixedReason) {
        long count = 0;
        StringBuilder sample = new StringBuilder();
        while (rows.moveToNext()) {
            if (count < DIAGNOSTIC_LIMIT) {
                if (count > 0) {
                    sample.append(", ");
                }
                sample.append(rows.getLong(idColumn)).append(':')
                        .append(fixedReason == null ? rows.getString(1) : fixedReason);
            }
            count++;
        }
        if (count > 0) {
            throw new Blocked("Event upgrade blocked. Rows=" + count + " Sample=[" + sample + "]");
        }
    }

    private static long count(SQLiteDatabase database, String table) {
        return DatabaseUtils.longForQuery(database, "SELECT COUNT(*) FROM " + table, null);
    }

    private static boolean hasDifference(SQLiteDatabase database, String left, String right) {
        // EXCEPT treats matching NULLs as equal and the primary key makes each row distinct.
        String sql = "SELECT " + COMPARE_COLUMNS + " FROM " + left
                + " EXCEPT SELECT " + COMPARE_COLUMNS + " FROM " + right + " LIMIT 1";
        try (Cursor difference = database.rawQuery(sql, null)) {
            return difference.moveToFirst();
        }
    }

    private static Long sequence(SQLiteDatabase database, String table) {
        try (Cursor entry = database.rawQuery(
                "SELECT seq FROM sqlite_sequence WHERE name = ?", new String[]{table})) {
            if (!entry.moveToFirst()) {
                return null;
            }
            if (entry.getType(0) != Cursor.FIELD_TYPE_INTEGER) {
                throw new SQLiteException("Invalid AUTOINCREMENT sequence");
            }
            long value = entry.getLong(0);
            if (entry.moveToNext()) {
                throw new SQLiteException("Duplicate AUTOINCREMENT sequence");
            }
            return value;
        }
    }

    private static void restoreSequence(SQLiteDatabase database, Long previousSequence) {
        Long maxId = null;
        try (Cursor rows = database.rawQuery("SELECT MAX(_id) FROM events", null)) {
            if (rows.moveToFirst() && !rows.isNull(0)) {
                maxId = rows.getLong(0);
            }
        }
        // A deleted event may still have an alarm. Its ID must stay retired.
        database.execSQL("DELETE FROM sqlite_sequence WHERE name IN (?, ?)",
                new Object[]{EventsSchema.TABLE, REPLACEMENT});
        Long target = null;
        if (previousSequence != null || maxId != null) {
            target = Math.max(0L, Math.max(
                    previousSequence == null ? 0L : previousSequence,
                    maxId == null ? 0L : maxId));
            database.execSQL("INSERT INTO sqlite_sequence (name, seq) VALUES (?, ?)",
                    new Object[]{EventsSchema.TABLE, target});
        }
        if (!Objects.equals(target, sequence(database, EventsSchema.TABLE))) {
            throw new SQLiteException("Event AUTOINCREMENT sequence verification failed");
        }
    }

    static final class Blocked extends SQLiteException {
        Blocked(String details) {
            super(details);
        }
    }
}
