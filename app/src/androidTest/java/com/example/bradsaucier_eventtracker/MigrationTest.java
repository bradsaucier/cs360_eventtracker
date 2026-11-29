package com.example.bradsaucier_eventtracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(AndroidJUnit4.class)
public class MigrationTest {
    private static final String EVENTS = "SELECT * FROM events ORDER BY _id";
    private static final String USERS = "SELECT * FROM users ORDER BY _id";
    private static final String SCHEMA = "SELECT name, sql FROM sqlite_master"
            + " WHERE name IN ('events', 'events_v2', 'users', 'idx_events_user_date_time')"
            + " ORDER BY name";
    private static final String SEQUENCES = "SELECT name, seq FROM sqlite_sequence ORDER BY name";

    private final Context context = ApplicationProvider.getApplicationContext();
    private final String name = "migration-" + UUID.randomUUID() + ".db";
    private DatabaseHelper helper;

    @After
    public void closeDatabase() {
        if (helper != null) {
            helper.close();
        }
        context.deleteDatabase(name);
    }

    @Test
    public void upgradePreservesEventsAccountsAndDeletedIdHistory() {
        List<List<String>> eventsBefore;
        List<List<String>> accountsBefore;
        List<List<String>> sequenceBefore;
        try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
            seedEvents(legacy);
            eventsBefore = TestDatabases.rows(legacy, EVENTS);
            accountsBefore = TestDatabases.rows(legacy, USERS);
            sequenceBefore = TestDatabases.rows(legacy, SEQUENCES);
        }

        helper = new DatabaseHelper(context, name, () -> {});
        SQLiteDatabase database = helper.getWritableDatabase();
        TestDatabases.reportRuntime(database);
        assertEquals(2, database.getVersion());
        assertEquals(eventsBefore, TestDatabases.rows(database, EVENTS));
        assertEquals(accountsBefore, TestDatabases.rows(database, USERS));
        assertEquals(sequenceBefore, TestDatabases.rows(database, SEQUENCES));
        assertEquals("1", TestDatabases.value(database, "PRAGMA foreign_keys"));
        assertTrue(TestDatabases.rows(database, "PRAGMA foreign_key_check").isEmpty());
        assertEquals(3, TestDatabases.rows(database, SCHEMA).size());
        assertNotNull(helper.authenticate("first", TestDatabases.PASSWORD));
        assertNotNull(helper.authenticate("second", TestDatabases.PASSWORD));
        assertNull(helper.authenticate("first", "wrong-fixture-password"));

        assertEquals(1, database.delete("users", "_id = ?", new String[]{"1"}));
        assertNull(helper.getEventById(5L));
        assertNotNull(helper.getEvent(6L, 2L));
        assertNull(helper.getEventById(90L));
        assertEquals(91L, database.insertOrThrow("events", null, TestDatabases.event(2L)));
    }

    @Test
    public void lateFailureRollsBackDdlRowsAndVersionBeforeRetry() {
        List<List<String>> eventsBefore;
        List<List<String>> usersBefore;
        List<List<String>> schemaBefore;
        List<List<String>> sequencesBefore;
        try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
            seedEvents(legacy);
            eventsBefore = TestDatabases.rows(legacy, EVENTS);
            usersBefore = TestDatabases.rows(legacy, USERS);
            schemaBefore = TestDatabases.rows(legacy, SCHEMA);
            sequencesBefore = TestDatabases.rows(legacy, SEQUENCES);
        }

        AtomicInteger attempts = new AtomicInteger();
        helper = new DatabaseHelper(context, name, () -> {
            if (attempts.getAndIncrement() == 0) {
                throw new IllegalStateException("Injected failure after rebuilding events");
            }
        });
        assertThrows(IllegalStateException.class, helper::getWritableDatabase);

        try (SQLiteDatabase reopened = TestDatabases.openRaw(context, name)) {
            TestDatabases.reportRuntime(reopened);
            assertEquals(1, reopened.getVersion());
            assertEquals(eventsBefore, TestDatabases.rows(reopened, EVENTS));
            assertEquals(usersBefore, TestDatabases.rows(reopened, USERS));
            assertEquals(schemaBefore, TestDatabases.rows(reopened, SCHEMA));
            assertEquals(sequencesBefore, TestDatabases.rows(reopened, SEQUENCES));
        }

        SQLiteDatabase retried = helper.getWritableDatabase();
        assertEquals(2, attempts.get());
        assertEquals(2, retried.getVersion());
        assertEquals(eventsBefore, TestDatabases.rows(retried, EVENTS));
        assertEquals(sequencesBefore, TestDatabases.rows(retried, SEQUENCES));
        assertEquals(91L, retried.insertOrThrow("events", null, TestDatabases.event(2L)));
    }

    @Test
    public void badLegacyDateBlocksOpenAndCanBeRepairedOnV1() {
        List<List<String>> schemaBefore;
        List<List<String>> eventsBefore;
        List<List<String>> sequenceBefore;
        try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
            TestDatabases.insertUser(legacy, 1L, "test-account");
            ContentValues badDate = TestDatabases.event(1L);
            badDate.put("title", "Private test title");
            badDate.put("notes", "Private test notes");
            badDate.put("event_date", "2026-02-30");
            legacy.insertOrThrow("events", null, badDate);
            schemaBefore = TestDatabases.rows(legacy, SCHEMA);
            eventsBefore = TestDatabases.rows(legacy, EVENTS);
            sequenceBefore = TestDatabases.rows(legacy, SEQUENCES);
        }

        helper = new DatabaseHelper(context, name, () -> {});
        EventMigration.Blocked blocked = assertThrows(EventMigration.Blocked.class,
                () -> helper.getEventsForUser(1L));
        assertEquals(R.string.database_upgrade_blocked, DatabaseHelper.errorMessage(blocked));
        assertTrue(blocked.getMessage().contains("1:date_calendar"));
        assertFalse(blocked.getMessage().contains("Private"));
        assertFalse(blocked.getMessage().contains("2025550100"));
        assertFalse(blocked.getMessage().contains("test-account"));
        try (SQLiteDatabase legacy = TestDatabases.openRaw(context, name)) {
            assertEquals(1, legacy.getVersion());
            assertEquals(schemaBefore, TestDatabases.rows(legacy, SCHEMA));
            assertEquals(eventsBefore, TestDatabases.rows(legacy, EVENTS));
            assertEquals(sequenceBefore, TestDatabases.rows(legacy, SEQUENCES));
            legacy.execSQL("UPDATE events SET event_date = ? WHERE _id = ?",
                    new Object[]{"2026-02-28", 1L});
        }
        assertEquals("2026-02-28", helper.getEvent(1L, 1L).getDate());
        assertEquals(2, helper.getReadableDatabase().getVersion());
    }

    @Test
    public void orphanIsReportedBeforeCopy() {
        try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
            legacy.setForeignKeyConstraintsEnabled(false);
            legacy.insertOrThrow("events", null, TestDatabases.event(99L));
        }
        helper = new DatabaseHelper(context, name, () -> {});
        EventMigration.Blocked blocked = assertThrows(
                EventMigration.Blocked.class, helper::getWritableDatabase);
        assertTrue(blocked.getMessage().contains("1:foreign_key"));
        try (SQLiteDatabase legacy = TestDatabases.openRaw(context, name)) {
            assertEquals(1, legacy.getVersion());
            assertEquals("99", TestDatabases.value(legacy, "SELECT user_id FROM events"));
            assertEquals(2, TestDatabases.rows(legacy, SCHEMA).size());
        }
    }

    @Test
    public void emptyTableKeepsPriorSequenceWhenAllEventsWereDeleted() {
        try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
            TestDatabases.insertUser(legacy, 1L, "first");
            ContentValues event = TestDatabases.event(1L);
            event.put("_id", 90L);
            legacy.insertOrThrow("events", null, event);
            legacy.delete("events", null, null);
        }
        helper = new DatabaseHelper(context, name, () -> {});
        SQLiteDatabase database = helper.getWritableDatabase();
        assertEquals("0", TestDatabases.value(database, "SELECT COUNT(*) FROM events"));
        assertEquals(91L, database.insertOrThrow("events", null, TestDatabases.event(1L)));
    }

    @Test
    public void neverUsedEventTableStartsAtFirstIdAfterUpgrade() {
        try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
            TestDatabases.insertUser(legacy, 1L, "first");
        }
        helper = new DatabaseHelper(context, name, () -> {});
        SQLiteDatabase database = helper.getWritableDatabase();
        assertTrue(TestDatabases.rows(database,
                "SELECT seq FROM sqlite_sequence WHERE name = 'events'").isEmpty());
        assertEquals(1L, database.insertOrThrow("events", null, TestDatabases.event(1L)));
    }

    private static void seedEvents(SQLiteDatabase database) {
        TestDatabases.insertUser(database, 1L, "first");
        TestDatabases.insertUser(database, 2L, "second");
        ContentValues first = TestDatabases.event(1L);
        first.put("_id", 5L);
        first.put("title", "First owner's event");
        first.putNull("notes");
        first.putNull("phone_number");
        database.insertOrThrow("events", null, first);

        ContentValues second = TestDatabases.event(2L);
        second.put("_id", 6L);
        second.put("title", "Second owner's event");
        second.put("notes", "");
        second.put("phone_number", "");
        database.insertOrThrow("events", null, second);

        ContentValues withReminder = TestDatabases.event(2L);
        withReminder.put("_id", 7L);
        withReminder.put("notes", "Leave this text as stored.");
        withReminder.put("reminder_enabled", 1);
        database.insertOrThrow("events", null, withReminder);

        ContentValues deleted = TestDatabases.event(1L);
        deleted.put("_id", 90L);
        database.insertOrThrow("events", null, deleted);
        database.delete("events", "_id = ?", new String[]{"90"});
    }
}
