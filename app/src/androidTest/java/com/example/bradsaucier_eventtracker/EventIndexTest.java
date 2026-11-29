package com.example.bradsaucier_eventtracker;

import static org.junit.Assert.assertEquals;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

@LargeTest
@RunWith(AndroidJUnit4.class)
public class EventIndexTest {
    // EXPLAIN uses the SQL from getEventsForUser. The timed reads call the method itself.
    private static final String LIST_SQL = "SELECT * FROM events WHERE user_id = ? ORDER BY "
            + EventsSchema.ORDER_BY;
    private static final int[] USER_IDS = {3, 9, 14, 22, 27, 35, 41, 48, 51, 999};
    private static final int WRITES_PER_SAMPLE = 2_000;
    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void compareIdenticalDataWithAndWithoutListIndex() {
        String indexedName = "indexed-" + UUID.randomUUID() + ".db";
        String plainName = "plain-" + UUID.randomUUID() + ".db";
        try (DatabaseHelper indexed = new DatabaseHelper(context, indexedName, () -> {});
             DatabaseHelper plain = new DatabaseHelper(context, plainName, () -> {})) {
            SQLiteDatabase withIndex = indexed.getWritableDatabase();
            SQLiteDatabase withoutIndex = plain.getWritableDatabase();
            populate(withIndex, true);
            populate(withoutIndex, false);
            TestDatabases.reportRuntime(withIndex);
            report("Rows per database", TestDatabases.value(withIndex, "SELECT COUNT(*) FROM events"));
            describeDatabase("Indexed", withIndex);
            describeDatabase("Unindexed", withoutIndex);

            report("Indexed query plan", TestDatabases.rows(
                    withIndex, "EXPLAIN QUERY PLAN " + LIST_SQL, "9"));
            report("Unindexed query plan", TestDatabases.rows(
                    withoutIndex, "EXPLAIN QUERY PLAN " + LIST_SQL, "9"));
            for (int userId : USER_IDS) {
                String parameter = String.valueOf(userId);
                assertEquals(TestDatabases.rows(withoutIndex, LIST_SQL, parameter),
                        TestDatabases.rows(withIndex, LIST_SQL, parameter));
                measureReads(indexed, plain, userId);
            }
            report("Ordered results match", USER_IDS.length + " of " + USER_IDS.length + " users");

            long[] indexedWrites = new long[5];
            long[] plainWrites = new long[5];
            for (int run = 0; run < indexedWrites.length; run++) {
                if (run % 2 == 0) {
                    plainWrites[run] = recordWrites(withoutIndex, run);
                    indexedWrites[run] = recordWrites(withIndex, run);
                } else {
                    indexedWrites[run] = recordWrites(withIndex, run);
                    plainWrites[run] = recordWrites(withoutIndex, run);
                }
            }
            assertEquals(TestDatabases.value(withIndex, "SELECT COUNT(*) FROM events"),
                    TestDatabases.value(withoutIndex, "SELECT COUNT(*) FROM events"));
            report("Write workload 2000 inserts and 2000 indexed-column updates", "one transaction");
            report("Indexed write samples", summarize(indexedWrites));
            report("Unindexed write samples", summarize(plainWrites));
        } finally {
            context.deleteDatabase(indexedName);
            context.deleteDatabase(plainName);
        }
    }

    private static void populate(SQLiteDatabase database, boolean indexed) {
        database.execSQL("DROP INDEX " + EventsSchema.INDEX_NAME);
        Random random = new Random(20261129L);
        database.beginTransaction();
        try {
            for (int userId = 1; userId <= 51; userId++) {
                TestDatabases.insertUser(database, userId, "user-" + userId);
                int total = userId == 51 ? 5_000 : 400;
                for (int event = 0; event < total; event++) {
                    ContentValues values = TestDatabases.event(userId);
                    values.put("title", "Event " + event);
                    // The first ten rows per user deliberately have the same sort keys.
                    values.put("event_date", event < 10 ? "2026-06-15"
                            : String.format(Locale.US, "%04d-%02d-%02d", 2026 + random.nextInt(2),
                                    1 + random.nextInt(12), 1 + random.nextInt(28)));
                    int slot = random.nextInt(96);
                    values.put("event_time", event < 10 ? "12:30"
                            : String.format(Locale.US, "%02d:%02d", slot / 4, slot % 4 * 15));
                    int noteKind = random.nextInt(10);
                    if (noteKind >= 3) {
                        values.put("notes", noteKind < 5 ? "" : "A synthetic note for event " + event);
                    }
                    if (random.nextInt(4) == 0) {
                        values.put("reminder_enabled", 1);
                    } else if (random.nextBoolean()) {
                        values.putNull("phone_number");
                    }
                    database.insertOrThrow("events", null, values);
                }
            }
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
        if (indexed) {
            database.execSQL(EventsSchema.CREATE_INDEX);
        }
    }

    private static void measureReads(DatabaseHelper indexed, DatabaseHelper plain, int userId) {
        for (int run = 0; run < 10; run++) {
            indexed.getEventsForUser(userId);
            plain.getEventsForUser(userId);
        }
        long[] indexedReads = new long[50];
        long[] plainReads = new long[50];
        for (int run = 0; run < indexedReads.length; run += 2) {
            indexedReads[run] = read(indexed, userId);
            plainReads[run] = read(plain, userId);
            plainReads[run + 1] = read(plain, userId);
            indexedReads[run + 1] = read(indexed, userId);
        }
        report("Read samples user=" + userId, "indexed " + summarize(indexedReads)
                + " unindexed " + summarize(plainReads));
    }

    private static long read(DatabaseHelper helper, long userId) {
        long start = SystemClock.elapsedRealtimeNanos();
        helper.getEventsForUser(userId);
        return SystemClock.elapsedRealtimeNanos() - start;
    }

    private static long recordWrites(SQLiteDatabase database, int run) {
        ContentValues event = TestDatabases.event(51L);
        ContentValues moved = new ContentValues();
        moved.put("event_date", run % 2 == 0 ? "2027-01-01" : "2027-01-02");
        long start = SystemClock.elapsedRealtimeNanos();
        database.beginTransaction();
        try {
            for (int row = 0; row < WRITES_PER_SAMPLE; row++) {
                database.insertOrThrow("events", null, event);
            }
            assertEquals(WRITES_PER_SAMPLE, database.update(
                    "events", moved, "_id <= ?", new String[]{String.valueOf(WRITES_PER_SAMPLE)}));
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
        return SystemClock.elapsedRealtimeNanos() - start;
    }

    private static void describeDatabase(String label, SQLiteDatabase database) {
        String pageCount = TestDatabases.value(database, "PRAGMA page_count");
        String pageSize = TestDatabases.value(database, "PRAGMA page_size");
        long logicalBytes = Long.parseLong(pageCount) * Long.parseLong(pageSize);
        report(label + " storage", "pages=" + pageCount + " pageSize=" + pageSize
                + " logicalBytes=" + logicalBytes
                + " dbBytes=" + new File(database.getPath()).length()
                + " walBytes=" + new File(database.getPath() + "-wal").length()
                + " journal=" + TestDatabases.value(database, "PRAGMA journal_mode")
                + " synchronous=" + TestDatabases.value(database, "PRAGMA synchronous")
                + " cacheSize=" + TestDatabases.value(database, "PRAGMA cache_size"));
    }

    private static String summarize(long[] values) {
        Arrays.sort(values);
        double median = (values[(values.length - 1) / 2] + values[values.length / 2]) / 2.0;
        long p90 = values[(int) Math.ceil(values.length * 0.90) - 1];
        return String.format(Locale.US, "n=%d median=%.3fms p90=%.3fms min=%.3fms max=%.3fms",
                values.length, median / 1e6, p90 / 1e6, values[0] / 1e6,
                values[values.length - 1] / 1e6);
    }

    private static void report(String label, Object result) {
        Log.i(TestDatabases.EVIDENCE_TAG, label + " " + result);
    }
}
