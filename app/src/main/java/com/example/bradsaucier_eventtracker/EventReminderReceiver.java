package com.example.bradsaucier_eventtracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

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
            } finally {
                pendingResult.finish();
            }
        });
    }
}
