package com.example.bradsaucier_eventtracker;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

@RunWith(AndroidJUnit4.class)
public class EventConstraintTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void freshAndMigratedTablesEnforceTheSameRules() {
        checkRules(false);
        checkRules(true);
    }

    private void checkRules(boolean migrate) {
        String name = "constraints-" + UUID.randomUUID() + ".db";
        try (DatabaseHelper helper = new DatabaseHelper(context, name, () -> {})) {
            if (migrate) {
                try (SQLiteDatabase legacy = TestDatabases.createV1(context, name)) {
                    TestDatabases.insertUser(legacy, 1L, "test-user");
                }
            }
            SQLiteDatabase database = helper.getWritableDatabase();
            if (!migrate) {
                TestDatabases.insertUser(database, 1L, "test-user");
            }
            TestDatabases.reportRuntime(database);
            ContentValues original = TestDatabases.event(1L);
            long id = database.insertOrThrow("events", null, original);

            reject(database, id, "blank title", values -> values.put("title", " \t\r\n"));
            reject(database, id, "NULL title", values -> values.putNull("title"));
            reject(database, id, "BLOB title", values -> values.put("title", new byte[]{65}));
            reject(database, id, "unpadded date", values -> values.put("event_date", "2026-6-15"));
            reject(database, id, "date with whitespace",
                    values -> values.put("event_date", " 2026-06-15"));
            reject(database, id, "day overflow", values -> values.put("event_date", "2026-02-30"));
            reject(database, id, "non-leap year", values -> values.put("event_date", "2025-02-29"));
            reject(database, id, "non-leap century",
                    values -> values.put("event_date", "1900-02-29"));
            reject(database, id, "month overflow", values -> values.put("event_date", "2026-13-01"));
            reject(database, id, "zero year", values -> values.put("event_date", "0000-01-01"));
            reject(database, id, "NULL date", values -> values.putNull("event_date"));
            reject(database, id, "24:00", values -> values.put("event_time", "24:00"));
            reject(database, id, "99:99", values -> values.put("event_time", "99:99"));
            reject(database, id, "time with seconds", values -> values.put("event_time", "12:30:00"));
            reject(database, id, "time with NUL", values -> values.put("event_time", "12:30\0later"));
            reject(database, id, "NULL time", values -> values.putNull("event_time"));
            reject(database, id, "invalid flag", values -> values.put("reminder_enabled", 2));
            reject(database, id, "text flag", values -> values.put("reminder_enabled", "yes"));
            reject(database, id, "fractional flag", values -> values.put("reminder_enabled", 0.5));
            reject(database, id, "BLOB flag",
                    values -> values.put("reminder_enabled", new byte[]{49}));
            reject(database, id, "NULL flag", values -> values.putNull("reminder_enabled"));
            reject(database, id, "NULL reminder destination", values -> {
                values.put("reminder_enabled", 1);
                values.putNull("phone_number");
            });
            reject(database, id, "empty reminder destination", values -> {
                values.put("reminder_enabled", 1);
                values.put("phone_number", "");
            });
            reject(database, id, "short reminder destination", values -> {
                values.put("reminder_enabled", 1);
                values.put("phone_number", " \t1234\r");
            });
            reject(database, id, "orphan", values -> values.put("user_id", 99L));

            assertEquals(1, TestDatabases.rows(database, "SELECT _id FROM events").size());
            ContentValues leapDay = TestDatabases.event(1L);
            leapDay.put("event_date", "2000-02-29");
            leapDay.put("event_time", "23:59");
            leapDay.putNull("phone_number");
            leapDay.put("notes", "");
            database.insertOrThrow("events", null, leapDay);

            ContentValues looseDestination = TestDatabases.event(1L);
            looseDestination.put("event_date", "2024-02-29");
            looseDestination.put("event_time", "00:00");
            looseDestination.put("reminder_enabled", "1");
            looseDestination.put("phone_number", "abcde");
            long saved = database.insertOrThrow("events", null, looseDestination);
            assertEquals("integer", TestDatabases.value(database,
                    "SELECT typeof(reminder_enabled) FROM events WHERE _id = " + saved));
            assertEquals(1, database.update("events", leapDay, "_id = ?",
                    new String[]{String.valueOf(id)}));
            assertTrue(helper.getEvent(saved, 1L).isReminderEnabled());
            assertFalse(SmsHelper.isValidDestination(helper.getEvent(saved, 1L).getPhoneNumber()));
        } finally {
            context.deleteDatabase(name);
        }
    }

    @Test
    public void rejectedWritesPreserveRecordsAndAccessRemainsUserScoped() {
        String name = "ownership-" + UUID.randomUUID() + ".db";
        try (DatabaseHelper helper = new DatabaseHelper(context, name, () -> {})) {
            SQLiteDatabase database = helper.getWritableDatabase();
            TestDatabases.insertUser(database, 1L, "first");
            TestDatabases.insertUser(database, 2L, "second");
            long id = helper.insertEvent(event(-1L, 2L, "Stored title"));
            assertTrue(id > 0L);

            assertEquals(-1L, helper.insertEvent(event(-1L, 2L, "\t")));
            assertFalse(helper.updateEvent(event(id, 2L, "\t")));
            assertNull(helper.getEvent(id, 1L));
            assertTrue(helper.getEventsForUser(1L).isEmpty());
            assertFalse(helper.updateEvent(event(id, 1L, "Wrong owner")));
            assertFalse(helper.deleteEvent(id, 1L));
            assertEquals("Stored title", helper.getEvent(id, 2L).getTitle());
            assertEquals(2L, helper.getEventById(id).getUserId());
            assertEquals(1, helper.getEventsForUser(2L).size());
            assertTrue(helper.deleteEvent(id, 2L));
            assertNull(helper.getEventById(id));
            assertNotNull(helper.authenticate("first", TestDatabases.PASSWORD));
        } finally {
            context.deleteDatabase(name);
        }
    }

    private static void reject(SQLiteDatabase database, long id, String caseName,
                               Consumer<ContentValues> change) {
        List<List<String>> before = TestDatabases.rows(database, "SELECT * FROM events");
        ContentValues invalid = TestDatabases.event(1L);
        change.accept(invalid);
        assertThrows(caseName + " on insert", SQLiteConstraintException.class,
                () -> database.insertOrThrow("events", null, invalid));
        assertThrows(caseName + " on update", SQLiteConstraintException.class,
                () -> database.update("events", invalid, "_id = ?", new String[]{String.valueOf(id)}));
        assertEquals(caseName, before, TestDatabases.rows(database, "SELECT * FROM events"));
    }

    private static EventItem event(long id, long owner, String title) {
        return new EventItem(id, owner, title, "2026-06-15", "12:30", null, false, null);
    }
}
