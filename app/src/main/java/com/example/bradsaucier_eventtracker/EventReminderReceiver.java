package com.example.bradsaucier_eventtracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteException;

/** Receives a scheduled event alarm and sends only when SMS permission remains granted. */
public class EventReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !intent.hasExtra("extra_event_id")) {
            return;
        }
        long eventId = intent.getLongExtra("extra_event_id", -1L);
        if (eventId <= 0L) {
            return;
        }

        PendingResult pendingResult = goAsync();
        AppExecutors.runDatabaseTask(() -> {
            try {
                EventItem eventItem = DatabaseHelper.getInstance(context).getEventById(eventId);
                if (eventItem != null && eventItem.isReminderEnabled()) {
                    SmsHelper.sendEventReminder(context, eventItem);
                }
            } catch (SQLiteException unavailable) {
                // A reminder can only send after a successful lookup.
            } finally {
                pendingResult.finish();
            }
        });
    }
}
