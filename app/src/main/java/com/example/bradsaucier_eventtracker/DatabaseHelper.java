package com.example.bradsaucier_eventtracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Base64;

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
    private static final int DATABASE_VERSION = 1;

    private static final String TABLE_USERS = "users";
    private static final String TABLE_EVENTS = "events";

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

    public enum CreateUserResult {
        CREATED,
        USERNAME_TAKEN,
        ERROR
    }

    private DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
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

        database.execSQL("CREATE TABLE " + TABLE_EVENTS + " ("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COLUMN_USER_ID + " INTEGER NOT NULL, "
                + COLUMN_TITLE + " TEXT NOT NULL, "
                + COLUMN_EVENT_DATE + " TEXT NOT NULL, "
                + COLUMN_EVENT_TIME + " TEXT NOT NULL, "
                + COLUMN_NOTES + " TEXT, "
                + COLUMN_REMINDER_ENABLED + " INTEGER NOT NULL DEFAULT 0, "
                + COLUMN_PHONE_NUMBER + " TEXT, "
                + "FOREIGN KEY(" + COLUMN_USER_ID + ") REFERENCES "
                + TABLE_USERS + "(" + COLUMN_ID + ") ON DELETE CASCADE)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        database.execSQL("DROP TABLE IF EXISTS " + TABLE_EVENTS);
        database.execSQL("DROP TABLE IF EXISTS " + TABLE_USERS);
        onCreate(database);
    }

    public CreateUserResult createUser(String username, String password) {
        SQLiteDatabase database = getWritableDatabase();
        if (userExists(database, username)) {
            return CreateUserResult.USERNAME_TAKEN;
        }

        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        ContentValues values = new ContentValues();
        values.put(COLUMN_USERNAME, username);
        values.put(COLUMN_PASSWORD_SALT, encode(salt));
        values.put(COLUMN_PASSWORD_HASH, hashPassword(password, salt));
        return database.insert(TABLE_USERS, null, values) == -1L
                ? CreateUserResult.ERROR
                : CreateUserResult.CREATED;
    }

    public User authenticate(String username, String password) {
        SQLiteDatabase database = getReadableDatabase();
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
        return getWritableDatabase().insert(TABLE_EVENTS, null, eventValues(eventItem));
    }

    public boolean updateEvent(EventItem eventItem) {
        return getWritableDatabase().update(
                TABLE_EVENTS,
                eventValues(eventItem),
                COLUMN_ID + "=? AND " + COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(eventItem.getId()), String.valueOf(eventItem.getUserId())}
        ) == 1;
    }

    public boolean deleteEvent(long eventId, long userId) {
        return getWritableDatabase().delete(
                TABLE_EVENTS,
                COLUMN_ID + "=? AND " + COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(eventId), String.valueOf(userId)}
        ) == 1;
    }

    public EventItem getEvent(long eventId, long userId) {
        Cursor cursor = getReadableDatabase().query(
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
        Cursor cursor = getReadableDatabase().query(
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
        Cursor cursor = getReadableDatabase().query(
                TABLE_EVENTS,
                null,
                COLUMN_USER_ID + "=?",
                new String[]{String.valueOf(userId)},
                null,
                null,
                COLUMN_EVENT_DATE + " ASC, " + COLUMN_EVENT_TIME + " ASC"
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
