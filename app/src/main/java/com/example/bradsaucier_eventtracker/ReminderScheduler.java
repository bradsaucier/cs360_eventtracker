package com.example.bradsaucier_eventtracker;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Schedules one inexact day-of alarm per event and replaces older alarms on update. */
final class ReminderScheduler {
    private static final String ACTION_EVENT_REMINDER =
            "com.example.bradsaucier_eventtracker.ACTION_EVENT_REMINDER";
    private static final String EXTRA_EVENT_ID = "extra_event_id";

    private final Context context;

    ReminderScheduler(Context context) {
        this.context = context.getApplicationContext();
    }

    void scheduleReminder(EventItem eventItem) {
        cancelReminder(eventItem.getId());
        long triggerTime = parseTriggerTime(eventItem.getDate(), eventItem.getTime());
        if (!eventItem.isReminderEnabled() || triggerTime <= System.currentTimeMillis()) {
            return;
        }

        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return;
        }
        // Inexact alarms do not require special exact-alarm access and fit this course app.
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime,
                reminderIntent(eventItem.getId()));
    }

    void cancelReminder(long eventId) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager != null) {
            alarmManager.cancel(reminderIntent(eventId));
        }
    }

    private PendingIntent reminderIntent(long eventId) {
        Intent intent = new Intent(context, EventReminderReceiver.class)
                .setAction(ACTION_EVENT_REMINDER)
                .putExtra(EXTRA_EVENT_ID, eventId);
        return PendingIntent.getBroadcast(
                context,
                (int) eventId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private long parseTriggerTime(String date, String time) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
            format.setLenient(false);
            Date parsed = format.parse(date + " " + time);
            return parsed == null ? -1L : parsed.getTime();
        } catch (ParseException exception) {
            return -1L;
        }
    }
}
