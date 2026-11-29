package com.example.bradsaucier_eventtracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

final class TestDatabases {
    static final String PASSWORD = "fixture-pass";
    static final String EVIDENCE_TAG = "EVT_EVIDENCE";

    // Copied from DatabaseHelper in the supplied v1 snapshot.
    private static final String V1_USERS = "CREATE TABLE users ("
            + "_id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT NOT NULL UNIQUE, "
            + "password_hash TEXT NOT NULL, password_salt TEXT NOT NULL)";
    private static final String V1_EVENTS = "CREATE TABLE events ("
            + "_id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, "
            + "title TEXT NOT NULL, event_date TEXT NOT NULL, event_time TEXT NOT NULL, "
            + "notes TEXT, reminder_enabled INTEGER NOT NULL DEFAULT 0, phone_number TEXT, "
            + "FOREIGN KEY(user_id) REFERENCES users(_id) ON DELETE CASCADE)";

    private TestDatabases() {
    }

    static SQLiteDatabase createV1(Context context, String name) {
        SQLiteDatabase database = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null);
        database.setForeignKeyConstraintsEnabled(true);
        database.execSQL(V1_USERS);
        database.execSQL(V1_EVENTS);
        database.setVersion(1);
        return database;
    }

    static SQLiteDatabase openRaw(Context context, String name) {
        return SQLiteDatabase.openDatabase(context.getDatabasePath(name).getPath(), null,
                SQLiteDatabase.OPEN_READWRITE);
    }

    static void insertUser(SQLiteDatabase database, long id, String username) {
        byte[] salt = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            String hash = Base64.encodeToString(
                    digest.digest(PASSWORD.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
            database.execSQL(
                    "INSERT INTO users (_id, username, password_hash, password_salt) VALUES (?, ?, ?, ?)",
                    new Object[]{id, username, hash, Base64.encodeToString(salt, Base64.NO_WRAP)});
        } catch (NoSuchAlgorithmException failure) {
            throw new AssertionError(failure);
        }
    }

    static ContentValues event(long userId) {
        ContentValues values = new ContentValues();
        values.put("user_id", userId);
        values.put("title", "Fixture event");
        values.put("event_date", "2026-06-15");
        values.put("event_time", "12:30");
        values.put("reminder_enabled", 0);
        values.put("phone_number", "2025550100");
        return values;
    }

    static List<List<String>> rows(SQLiteDatabase database, String sql, String... arguments) {
        List<List<String>> result = new ArrayList<>();
        try (Cursor cursor = database.rawQuery(sql, arguments)) {
            while (cursor.moveToNext()) {
                List<String> row = new ArrayList<>();
                for (int column = 0; column < cursor.getColumnCount(); column++) {
                    row.add(cursor.getString(column));
                }
                result.add(row);
            }
        }
        return result;
    }

    static String value(SQLiteDatabase database, String sql) {
        return rows(database, sql).get(0).get(0);
    }

    static void reportRuntime(SQLiteDatabase database) {
        Log.i(EVIDENCE_TAG, "API=" + Build.VERSION.SDK_INT
                + " SQLite=" + value(database, "SELECT sqlite_version()")
                + " model=" + Build.MODEL);
    }
}
