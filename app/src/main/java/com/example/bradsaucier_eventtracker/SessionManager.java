package com.example.bradsaucier_eventtracker;

import android.content.Context;
import android.content.SharedPreferences;

/** Stores only the active account identifier. Passwords are never stored in preferences. */
final class SessionManager {
    private static final String PREFERENCES_NAME = "event_tracker_session";
    private static final String KEY_USER_ID = "user_id";

    private final SharedPreferences preferences;

    SessionManager(Context context) {
        preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    void startSession(User user) {
        preferences.edit()
                .putLong(KEY_USER_ID, user.getId())
                .apply();
    }

    boolean hasActiveSession() {
        return preferences.getLong(KEY_USER_ID, -1L) > 0L;
    }

    long getUserId() {
        return preferences.getLong(KEY_USER_ID, -1L);
    }

}
