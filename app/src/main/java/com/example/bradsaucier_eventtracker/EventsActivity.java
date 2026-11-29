package com.example.bradsaucier_eventtracker;

import android.content.Intent;
import android.database.sqlite.SQLiteException;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;

import com.example.bradsaucier_eventtracker.databinding.ActivityEventsBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;

public class EventsActivity extends AppCompatActivity {

    private ActivityEventsBinding binding;
    private EventAdapter adapter;
    private final List<EventItem> events = new ArrayList<>();
    private DatabaseHelper databaseHelper;
    private SessionManager sessionManager;
    private ReminderScheduler reminderScheduler;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEventsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        databaseHelper = DatabaseHelper.getInstance(this);
        sessionManager = new SessionManager(this);
        reminderScheduler = new ReminderScheduler(this);

        if (!sessionManager.hasActiveSession()) {
            returnToLogin();
            return;
        }

        adapter = new EventAdapter(events, this::openEvent, this::confirmDelete);
        binding.eventsRecycler.setLayoutManager(new GridLayoutManager(this, calculateSpanCount()));
        binding.eventsRecycler.setAdapter(adapter);
        binding.eventsToolbar.setTitle(R.string.events_title);
        binding.eventsToolbar.setTitleTextColor(ContextCompat.getColor(this, R.color.on_primary));

        binding.eventsAddButton.setOnClickListener(v ->
                startActivity(new Intent(this, EventDetailActivity.class))
        );
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null && sessionManager.hasActiveSession()) {
            loadEvents();
        }
    }

    private void loadEvents() {
        long userId = sessionManager.getUserId();
        AppExecutors.runDatabaseTask(() -> {
            List<EventItem> loadedEvents;
            try {
                loadedEvents = databaseHelper.getEventsForUser(userId);
            } catch (SQLiteException failure) {
                showDatabaseError(failure, true);
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                int oldCount = events.size();
                events.clear();
                if (oldCount > 0) {
                    adapter.notifyItemRangeRemoved(0, oldCount);
                }
                events.addAll(loadedEvents);
                if (!events.isEmpty()) {
                    adapter.notifyItemRangeInserted(0, events.size());
                }
                updateEmptyState();
            });
        });
    }

    private void openEvent(EventItem eventItem) {
        Intent intent = new Intent(this, EventDetailActivity.class);
        intent.putExtra(EventDetailActivity.EXTRA_EVENT_ID, eventItem.getId());
        startActivity(intent);
    }

    private void confirmDelete(EventItem eventItem) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_event_button)
                .setMessage(getString(R.string.delete_event_message, eventItem.getTitle()))
                .setNegativeButton(R.string.cancel_button, null)
                .setPositiveButton(R.string.delete_event_button, (dialog, which) -> {
                    AppExecutors.runDatabaseTask(() -> {
                        boolean deleted;
                        try {
                            deleted = databaseHelper.deleteEvent(
                                    eventItem.getId(), sessionManager.getUserId());
                        } catch (SQLiteException failure) {
                            showDatabaseError(failure, false);
                            return;
                        }
                        if (deleted) {
                            reminderScheduler.cancelReminder(eventItem.getId());
                        }
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (deleted) {
                                Snackbar.make(binding.eventsRoot, R.string.event_deleted,
                                        Snackbar.LENGTH_SHORT).show();
                                loadEvents();
                            } else {
                                Snackbar.make(binding.eventsRoot, R.string.event_delete_failed,
                                        Snackbar.LENGTH_SHORT).show();
                            }
                        });
                    });
                })
                .show();
    }

    private void showDatabaseError(SQLiteException failure, boolean loading) {
        int message = DatabaseHelper.errorMessage(failure);
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (loading && events.isEmpty()) {
                updateEmptyState();
                binding.eventsEmptyText.setText(message);
            } else {
                Snackbar.make(binding.eventsRoot, message, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    private void updateEmptyState() {
        boolean hasEvents = !events.isEmpty();
        binding.eventsEmptyText.setText(R.string.events_empty);
        binding.eventsRecycler.setVisibility(hasEvents ? View.VISIBLE : View.GONE);
        binding.eventsEmptyText.setVisibility(hasEvents ? View.GONE : View.VISIBLE);
    }

    private int calculateSpanCount() {
        int desiredCardWidth = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                180,
                getResources().getDisplayMetrics()
        );
        return Math.max(1, getResources().getDisplayMetrics().widthPixels / desiredCardWidth);
    }

    private void returnToLogin() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
