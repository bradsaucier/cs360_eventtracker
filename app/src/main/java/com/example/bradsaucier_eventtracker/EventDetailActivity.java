package com.example.bradsaucier_eventtracker;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.bradsaucier_eventtracker.databinding.ActivityEventDetailBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Creates and updates one event while keeping validation close to the form controls. */
public class EventDetailActivity extends AppCompatActivity {
    public static final String EXTRA_EVENT_ID = "extra_event_id";

    private ActivityEventDetailBinding binding;
    private DatabaseHelper databaseHelper;
    private SessionManager sessionManager;
    private ReminderScheduler reminderScheduler;
    private ActivityResultLauncher<String> smsPermissionLauncher;
    private long eventId = -1L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEventDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        databaseHelper = DatabaseHelper.getInstance(this);
        sessionManager = new SessionManager(this);
        reminderScheduler = new ReminderScheduler(this);
        if (!sessionManager.hasActiveSession()) {
            returnToLogin();
            return;
        }

        smsPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        Toast.makeText(this, R.string.sms_permission_granted, Toast.LENGTH_SHORT).show();
                    } else {
                        binding.detailReminderSwitch.setChecked(false);
                        Toast.makeText(this, R.string.sms_permission_denied, Toast.LENGTH_SHORT).show();
                    }
                }
        );

        eventId = getIntent().getLongExtra(EXTRA_EVENT_ID, -1L);
        configureForm();
        if (eventId > 0L) {
            binding.detailTitleText.setText(R.string.edit_event_title);
            binding.detailDeleteButton.setVisibility(android.view.View.VISIBLE);
            loadEvent();
        } else {
            binding.detailTitleText.setText(R.string.add_event_title);
            binding.detailDeleteButton.setVisibility(android.view.View.GONE);
        }
    }

    private void configureForm() {
        binding.detailDateEdit.setOnClickListener(v -> showDatePicker());
        binding.detailTimeEdit.setOnClickListener(v -> showTimePicker());
        binding.detailReminderSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && !SmsHelper.hasSendPermission(this)) {
                requestSmsPermission();
            }
        });
        binding.detailSaveButton.setOnClickListener(v -> saveEvent());
        binding.detailCancelButton.setOnClickListener(v -> finish());
        binding.detailDeleteButton.setOnClickListener(v -> confirmDelete());
    }

    private void loadEvent() {
        setDataButtonsEnabled(false);
        AppExecutors.runDatabaseTask(() -> {
            EventItem eventItem;
            try {
                eventItem = databaseHelper.getEvent(eventId, sessionManager.getUserId());
            } catch (SQLiteException failure) {
                reportResult(DatabaseHelper.errorMessage(failure), true);
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (eventItem == null) {
                    Toast.makeText(this, R.string.event_not_found, Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                bindEvent(eventItem);
                setDataButtonsEnabled(true);
            });
        });
    }

    private void bindEvent(EventItem eventItem) {
        binding.detailEventTitleEdit.setText(eventItem.getTitle());
        binding.detailDateEdit.setText(eventItem.getDate());
        binding.detailTimeEdit.setText(eventItem.getTime());
        binding.detailNotesEdit.setText(eventItem.getNotes());
        binding.detailPhoneEdit.setText(eventItem.getPhoneNumber());
        binding.detailReminderSwitch.setChecked(eventItem.isReminderEnabled());
    }

    private void showDatePicker() {
        Calendar calendar = calendarFromDate(binding.detailDateEdit.getText().toString());
        new DatePickerDialog(
                this,
                (view, year, month, dayOfMonth) -> binding.detailDateEdit.setText(
                        String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                ),
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showTimePicker() {
        Calendar calendar = calendarFromTime(binding.detailTimeEdit.getText().toString());
        new TimePickerDialog(
                this,
                (view, hourOfDay, minute) -> binding.detailTimeEdit.setText(
                        String.format(Locale.US, "%02d:%02d", hourOfDay, minute)
                ),
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                false
        ).show();
    }

    private void requestSmsPermission() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.sms_permission_title)
                .setMessage(R.string.sms_permission_message)
                .setNegativeButton(R.string.not_now_button, (dialog, which) ->
                        binding.detailReminderSwitch.setChecked(false))
                .setPositiveButton(R.string.allow_sms_button, (dialog, which) ->
                        smsPermissionLauncher.launch(Manifest.permission.SEND_SMS))
                .show();
    }

    private void saveEvent() {
        EventItem eventItem = eventFromForm();
        if (eventItem == null) {
            return;
        }

        setDataButtonsEnabled(false);
        AppExecutors.runDatabaseTask(() -> {
            long savedId;
            try {
                if (eventItem.getId() > 0L) {
                    savedId = databaseHelper.updateEvent(eventItem) ? eventItem.getId() : -1L;
                } else {
                    savedId = databaseHelper.insertEvent(eventItem);
                }
            } catch (SQLiteException failure) {
                reportResult(DatabaseHelper.errorMessage(failure), false);
                return;
            }
            if (savedId <= 0L) {
                reportResult(R.string.event_save_failed, false);
                return;
            }

            if (eventItem.isReminderEnabled()) {
                reminderScheduler.scheduleReminder(new EventItem(
                        savedId, eventItem.getUserId(), eventItem.getTitle(), eventItem.getDate(),
                        eventItem.getTime(), eventItem.getNotes(), true, eventItem.getPhoneNumber()));
            } else {
                reminderScheduler.cancelReminder(savedId);
            }
            reportResult(R.string.event_saved, true);
        });
    }

    private EventItem eventFromForm() {
        String title = textValue(binding.detailEventTitleEdit.getText());
        String date = textValue(binding.detailDateEdit.getText());
        String time = textValue(binding.detailTimeEdit.getText());
        String notes = textValue(binding.detailNotesEdit.getText());
        String phoneNumber = textValue(binding.detailPhoneEdit.getText());
        boolean reminderEnabled = binding.detailReminderSwitch.isChecked();

        clearFormErrors();
        if (title.isEmpty()) {
            binding.detailEventTitleLayout.setError(getString(R.string.event_title_required));
            return null;
        }
        if (!isValidDate(date)) {
            binding.detailDateLayout.setError(getString(R.string.event_date_required));
            return null;
        }
        if (!isValidTime(time)) {
            binding.detailTimeLayout.setError(getString(R.string.event_time_required));
            return null;
        }
        if (reminderEnabled && !SmsHelper.hasSendPermission(this)) {
            binding.detailReminderSwitch.setChecked(false);
            reminderEnabled = false;
            Toast.makeText(this, R.string.sms_permission_denied, Toast.LENGTH_SHORT).show();
        }
        if (reminderEnabled && !SmsHelper.isValidDestination(phoneNumber)) {
            binding.detailPhoneLayout.setError(getString(R.string.phone_required));
            return null;
        }

        return new EventItem(
                eventId,
                sessionManager.getUserId(),
                title,
                date,
                time,
                notes,
                reminderEnabled,
                phoneNumber
        );
    }

    private void clearFormErrors() {
        binding.detailEventTitleLayout.setError(null);
        binding.detailDateLayout.setError(null);
        binding.detailTimeLayout.setError(null);
        binding.detailPhoneLayout.setError(null);
    }

    private void confirmDelete() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_event_button)
                .setMessage(R.string.delete_current_event_message)
                .setNegativeButton(R.string.cancel_button, null)
                .setPositiveButton(R.string.delete_event_button, (dialog, which) -> {
                    setDataButtonsEnabled(false);
                    AppExecutors.runDatabaseTask(() -> {
                        boolean deleted;
                        try {
                            deleted = databaseHelper.deleteEvent(eventId, sessionManager.getUserId());
                        } catch (SQLiteException failure) {
                            reportResult(DatabaseHelper.errorMessage(failure), false);
                            return;
                        }
                        if (deleted) {
                            reminderScheduler.cancelReminder(eventId);
                        }
                        reportResult(deleted ? R.string.event_deleted : R.string.event_delete_failed,
                                deleted);
                    });
                })
                .show();
    }

    private void setDataButtonsEnabled(boolean enabled) {
        binding.detailSaveButton.setEnabled(enabled);
        binding.detailDeleteButton.setEnabled(enabled);
    }

    private void reportResult(int message, boolean closeEditor) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            if (closeEditor) {
                finish();
            } else {
                setDataButtonsEnabled(true);
            }
        });
    }

    private Calendar calendarFromDate(String dateText) {
        Calendar calendar = Calendar.getInstance();
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            Date date = format.parse(dateText);
            calendar.setTime(date);
        } catch (ParseException ignored) {
            // Current date is a clear default when the form has no valid date yet.
        }
        return calendar;
    }

    private Calendar calendarFromTime(String timeText) {
        Calendar calendar = Calendar.getInstance();
        try {
            SimpleDateFormat format = new SimpleDateFormat("HH:mm", Locale.US);
            format.setLenient(false);
            Date time = format.parse(timeText);
            Calendar parsed = Calendar.getInstance();
            parsed.setTime(time);
            calendar.set(Calendar.HOUR_OF_DAY, parsed.get(Calendar.HOUR_OF_DAY));
            calendar.set(Calendar.MINUTE, parsed.get(Calendar.MINUTE));
        } catch (ParseException ignored) {
            // Current time keeps the picker useful for a new event.
        }
        return calendar;
    }

    private boolean isValidDate(String value) {
        return isValidWithFormat(value, "yyyy-MM-dd");
    }

    private boolean isValidTime(String value) {
        return isValidWithFormat(value, "HH:mm");
    }

    private boolean isValidWithFormat(String value, String pattern) {
        try {
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setLenient(false);
            format.parse(value);
            return true;
        } catch (ParseException exception) {
            return false;
        }
    }

    private String textValue(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }

    private void returnToLogin() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
