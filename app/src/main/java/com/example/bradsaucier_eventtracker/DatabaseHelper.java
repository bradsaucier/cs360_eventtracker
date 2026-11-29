package com.example.bradsaucier_eventtracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Base64;
import android.util.Log;

import androidx.annotation.StringRes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Centralizes the persistent SQLite schema and all account and event operations.
 * Keeping SQL here prevents screen classes from mixing UI work with storage details.
 */
public final class DatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "event_tracker.db";
    private static final int DATABASE_VERSION = 2;

    private static final String TABLE_USERS = "users";
    private static final String TABLE_EVENTS = EventsSchema.TABLE;

    private static final String COLUMN_ID = "_id";
    private static final String COLUMN_USERNAME = "username";
    private static final String COLUMN_PASSWORD_HASH = "password_hash";
    private static final String COLUMN_PASSWORD_SALT = "password_salt";

    private static final String COLUMN_USER_ID = "user_id";
    private static final String COLUMN_TITLE = "title";
    private static final String COLUMN_EVENT_DATE = "event_date";
    private static final String COLUMN_EVENT_TIME = "event_time";
    private static final String COLUMN_NOTES = "notes";
    private static final String COLUMN_REMINDER_ENABLED = "reminder_enabled";
    private static final String COLUMN_PHONE_NUMBER = "phone_number";

    private static volatile DatabaseHelper instance;
    private final Runnable beforeUpgradeCommit;

    public enum CreateUserResult {
        CREATED,
        USERNAME_TAKEN,
        ERROR
    }

    private DatabaseHelper(Context context) {
        this(context, DATABASE_NAME, () -> {});
    }

    DatabaseHelper(Context context, String databaseName, Runnable beforeUpgradeCommit) {
        super(context, databaseName, null, DATABASE_VERSION);
        this.beforeUpgradeCommit = beforeUpgradeCommit;
    }

    public static DatabaseHelper getInstance(Context context) {
        if (instance == null) {
            synchronized (DatabaseHelper.class) {
                if (instance == null) {
                    instance = new DatabaseHelper(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    @Override
    public void onConfigure(SQLiteDatabase database) {
        super.onConfigure(database);
        database.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE " + TABLE_USERS + " ("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COLUMN_USERNAME + " TEXT NOT NULL UNIQUE, "
                + COLUMN_PASSWORD_HASH + " TEXT NOT NULL, "
                + COLUMN_PASSWORD_SALT + " TEXT NOT NULL)");

        database.execSQL(EventsSchema.createTable(TABLE_EVENTS));
        database.execSQL(EventsSchema.CREATE_INDEX);
    }

    @Override
    public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        if (oldVersion != 1 || newVersion != 2) {
            throw new SQLiteException("No migration for this database version");
        }
        EventMigration.upgrade(database);
        // The test can fail here after the schema swap, while rollback is still possible.
        beforeUpgradeCommit.run();
    }

    @StringRes
    static int errorMessage(SQLiteException error) {
        return error instanceof EventMigration.Blocked
                ? R.string.database_upgrade_blocked
                : R.string.database_unavailable;
    }

    private SQLiteDatabase openDatabase(boolean forWrite) {
        try {
            return forWrite ? getWritableDatabase() : getReadableDatabase();
        } catch (EventMigration.Blocked blocked) {
            Log.w("EventTrackerDB", blocked.getMessage());
            throw blocked;
        }
    }

    public CreateUserResult createUser(String username, String password) {
        SQLiteDatabase database = openDatabase(true);
        if (userExists(database, username)) {
            return CreateUserResult.USERNAME_TAKEN;
        }

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        ContentValues values = new ContentValues();
        values.put(COLUMN_USERNAME, username);
        values.put(COLUMN_PASSWORD_SALT, encode(salt));
        values.put(COLUMN_PASSWORD_HASH, hashPassword(password, salt));
        try {
            database.insertOrThrow(TABLE_USERS, null, values);
            return CreateUserResult.CREATED;
        } catch (SQLiteConstraintException rejected) {
            return userExists(database, username)
                    ? CreateUserResult.USERNAME_TAKEN
                    : CreateUserResult.ERROR;
        }
    }

    public User authenticate(String username, String password) {
        SQLiteDatabase database = openDatabase(false);
        Cursor cursor = database.query(
                TABLE_USERS,
                new String[]{COLUMN_ID, COLUMN_USERNAME, COLUMN_PASSWORD_HASH, COLUMN_PASSWORD_SALT},
                COLUMN_USERNAME + "=?",
                new String[]{username},
                null,
                null,
                null
        );

        try {
            if (!cursor.moveToFirst()) {
                return null;
            }
            byte[] salt = decode(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PASSWORD_SALT)));
            String storedHash = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PASSWORD_HASH));
            String enteredHash = hashPassword(password, salt);
            if (!MessageDigest.isEqual(
                    storedHash.getBytes(StandardCharsets.UTF_8),
                    enteredHash.getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            return new User(
                    cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                    cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_USERNAME))
            );
        } finally {
            cursor.close();
        }
    }

    public long insertEvent(EventItem eventItem) {
        SQLiteDatabase database = openDatabase(true);
        try {
            // insert() logs ContentValues on failure, including private notes and destinations.
            return database.insertOrThrow(TABLE_EVENTS, null, eventValues(eventItem));
        } catch (SQLiteConstraintException rejected) {
            return -1L;
        }
    }

    public boolean updateEvent(EventItem eventItem) {
        SQLiteDatabase database = openDatabase(true);
        try {
            return database.update(
                    TABLE_EVENTS,
                    eventValues(eventItem),
                    COLUMN_ID + "=? AND " + COLUMN_USER_ID + "=?",
                    new String[]{String.valueOf(eventItem.getId()), String.valueOf(eventItem.getUserId())}
            ) == 1;
        } catch (SQLiteConstraintException rejected) {
            return false;
        }
    }

    public boolean deleteEvent(long eventId, long userId) {
        return openDatabase(true).delete(
                TABLE_EVENTS,
                COLUMN_ID + "=? AND " + COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(eventId), String.valueOf(userId)}
        ) == 1;
    }

    public EventItem getEvent(long eventId, long userId) {
        Cursor cursor = openDatabase(false).query(
                TABLE_EVENTS,
                null,
                COLUMN_ID + "=? AND " + COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(eventId), String.valueOf(userId)},
                null,
                null,
                null
        );
        try {
            return cursor.moveToFirst() ? eventFromCursor(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public EventItem getEventById(long eventId) {
        // The non-exported reminder receiver has an event ID, independent of sign-in.
        Cursor cursor = openDatabase(false).query(
                TABLE_EVENTS,
                null,
                COLUMN_ID + "=?",
                new String[]{String.valueOf(eventId)},
                null,
                null,
                null
        );
        try {
            return cursor.moveToFirst() ? eventFromCursor(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public List<EventItem> getEventsForUser(long userId) {
        List<EventItem> events = new ArrayList<>();
        Cursor cursor = openDatabase(false).query(
                TABLE_EVENTS,
                null,
                COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(userId)},
                null,
                null,
                EventsSchema.ORDER_BY
        );
        try {
            while (cursor.moveToNext()) {
                events.add(eventFromCursor(cursor));
            }
        } finally {
            cursor.close();
        }
        return events;
    }

    private boolean userExists(SQLiteDatabase database, String username) {
        Cursor cursor = database.query(
                TABLE_USERS,
                new String[]{COLUMN_ID},
                COLUMN_USERNAME + "=?",
                new String[]{username},
                null,
                null,
                null
        );
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    private ContentValues eventValues(EventItem eventItem) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_USER_ID, eventItem.getUserId());
        values.put(COLUMN_TITLE, eventItem.getTitle());
        values.put(COLUMN_EVENT_DATE, eventItem.getDate());
        values.put(COLUMN_EVENT_TIME, eventItem.getTime());
        values.put(COLUMN_NOTES, eventItem.getNotes());
        values.put(COLUMN_REMINDER_ENABLED, eventItem.isReminderEnabled() ? 1 : 0);
        values.put(COLUMN_PHONE_NUMBER, eventItem.getPhoneNumber());
        return values;
    }

    private EventItem eventFromCursor(Cursor cursor) {
        return new EventItem(
                cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_USER_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TITLE)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EVENT_DATE)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_EVENT_TIME)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NOTES)),
                cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_REMINDER_ENABLED)) == 1,
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHONE_NUMBER))
        );
    }

    private String hashPassword(String password, byte[] salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return encode(digest.digest(password.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available on this device.", exception);
        }
    }

    private String encode(byte[] value) {
        return Base64.encodeToString(value, Base64.NO_WRAP);
    }

    private byte[] decode(String value) {
        return Base64.decode(value, Base64.NO_WRAP);
    }
}
