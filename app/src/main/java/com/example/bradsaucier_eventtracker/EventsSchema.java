package com.example.bradsaucier_eventtracker;

import java.util.StringJoiner;

final class EventsSchema {
    static final String TABLE = "events";
    static final String COLUMNS =
            "_id, user_id, title, event_date, event_time, notes, reminder_enabled, phone_number";
    static final String ORDER_BY = "event_date ASC, event_time ASC, _id ASC";
    static final String INDEX_NAME = "idx_events_user_date_time";
    static final String CREATE_INDEX =
            "CREATE INDEX " + INDEX_NAME + " ON events (user_id, event_date, event_time)";

    private static final String WHITESPACE = "' ' || char(9, 10, 11, 12, 13)";
    private static final Rule[] RULES = {
            new Rule("title_blank", "typeof(title) = 'text'"
                    + " AND length(trim(title, " + WHITESPACE + ")) > 0"),
            new Rule("date_shape", "typeof(event_date) = 'text'"
                    + " AND event_date GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'"),
            // '+0 days' rolls February 30 into March. IS also rejects an unparseable date.
            new Rule("date_calendar", "substr(event_date, 1, 4) <> '0000'"
                    + " AND date(event_date, '+0 days') IS event_date"),
            // GLOB stops at a NUL, so check for trailing data separately.
            new Rule("time_format", "typeof(event_time) = 'text'"
                    + " AND event_time GLOB '[0-2][0-9]:[0-5][0-9]'"
                    + " AND instr(event_time, char(0)) = 0"
                    + " AND CAST(substr(event_time, 1, 2) AS INTEGER) <= 23"),
            // A typeof guard rejected a bound "1" on SQLite 3.9 and accepted it on 3.44.
            new Rule("reminder_flag", "reminder_enabled IN (0, 1)"),
            // SmsHelper also checks the character set and counts digits before sending.
            new Rule("destination_short", "reminder_enabled = 0 OR (phone_number IS NOT NULL"
                    + " AND typeof(phone_number) = 'text'"
                    + " AND length(trim(phone_number, " + WHITESPACE + ")) >= 5)")
    };

    private EventsSchema() {
    }

    static String createTable(String table) {
        StringJoiner constraints = new StringJoiner(", ");
        for (Rule rule : RULES) {
            constraints.add("CONSTRAINT ck_evt_" + rule.name + " CHECK (" + rule.sql + ")");
        }
        return "CREATE TABLE " + table + " ("
                + "_id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id INTEGER NOT NULL, "
                + "title TEXT NOT NULL, "
                + "event_date TEXT NOT NULL, "
                + "event_time TEXT NOT NULL, "
                + "notes TEXT, "
                + "reminder_enabled INTEGER NOT NULL DEFAULT 0, "
                + "phone_number TEXT, "
                + "FOREIGN KEY(user_id) REFERENCES users(_id) ON DELETE CASCADE, "
                + constraints + ")";
    }

    static String invalidLegacyRows() {
        // Use the same predicates here and in CREATE TABLE so the checks stay in sync.
        StringBuilder reason = new StringBuilder("CASE ");
        for (Rule rule : RULES) {
            reason.append("WHEN NOT (").append(rule.sql).append(") THEN '")
                    .append(rule.name).append("' ");
        }
        return "SELECT _id, reason FROM (SELECT _id, " + reason + "END AS reason FROM events)"
                + " WHERE reason IS NOT NULL ORDER BY _id";
    }

    private static final class Rule {
        private final String name;
        private final String sql;

        private Rule(String name, String sql) {
            this.name = name;
            this.sql = sql;
        }
    }
}
