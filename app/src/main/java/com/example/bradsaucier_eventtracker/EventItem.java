package com.example.bradsaucier_eventtracker;

/**
 * Immutable event record used by the database layer and the RecyclerView.
 * Dates and times use sortable ISO text: yyyy-MM-dd and HH:mm.
 */
public final class EventItem {
    private final long id;
    private final long userId;
    private final String title;
    private final String date;
    private final String time;
    private final String notes;
    private final boolean reminderEnabled;
    private final String phoneNumber;

    public EventItem(long id, long userId, String title, String date, String time,
                     String notes, boolean reminderEnabled, String phoneNumber) {
        this.id = id;
        this.userId = userId;
        this.title = title;
        this.date = date;
        this.time = time;
        this.notes = notes;
        this.reminderEnabled = reminderEnabled;
        this.phoneNumber = phoneNumber;
    }

    public long getId() {
        return id;
    }

    public long getUserId() {
        return userId;
    }

    public String getTitle() {
        return title;
    }

    public String getDate() {
        return date;
    }

    public String getTime() {
        return time;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isReminderEnabled() {
        return reminderEnabled;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }
}
