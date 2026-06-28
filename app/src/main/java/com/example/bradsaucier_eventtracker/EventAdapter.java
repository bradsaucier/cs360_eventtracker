package com.example.bradsaucier_eventtracker;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.bradsaucier_eventtracker.databinding.ItemEventBinding;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

class EventAdapter extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    interface OnEventClickListener {
        void onEventClick(EventItem eventItem);
    }

    interface OnDeleteClickListener {
        void onDeleteClick(EventItem eventItem);
    }

    private final List<EventItem> events;
    private final OnEventClickListener eventClickListener;
    private final OnDeleteClickListener deleteClickListener;

    EventAdapter(List<EventItem> events, OnEventClickListener eventClickListener,
                 OnDeleteClickListener deleteClickListener) {
        this.events = events;
        this.eventClickListener = eventClickListener;
        this.deleteClickListener = deleteClickListener;
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemEventBinding binding = ItemEventBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new EventViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull EventViewHolder holder, int position) {
        EventItem eventItem = events.get(position);
        holder.binding.eventTitleText.setText(eventItem.getTitle());
        holder.binding.eventDateText.setText(formatDate(eventItem.getDate()));
        holder.binding.eventTimeText.setText(formatTime(eventItem.getTime()));
        holder.binding.eventReminderStatusText.setText(eventItem.isReminderEnabled()
                ? R.string.sms_scheduled
                : R.string.sms_off_label);
        holder.binding.eventCard.setOnClickListener(v -> eventClickListener.onEventClick(eventItem));
        holder.binding.eventDeleteButton.setOnClickListener(v ->
                deleteClickListener.onDeleteClick(eventItem)
        );
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    private String formatDate(String storedDate) {
        try {
            SimpleDateFormat input = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            input.setLenient(false);
            Date date = input.parse(storedDate);
            return new SimpleDateFormat("MMM d, yyyy", Locale.US).format(date);
        } catch (ParseException exception) {
            return storedDate;
        }
    }

    private String formatTime(String storedTime) {
        try {
            SimpleDateFormat input = new SimpleDateFormat("HH:mm", Locale.US);
            input.setLenient(false);
            Date time = input.parse(storedTime);
            return new SimpleDateFormat("h:mm a", Locale.US).format(time);
        } catch (ParseException exception) {
            return storedTime;
        }
    }

    static class EventViewHolder extends RecyclerView.ViewHolder {
        final ItemEventBinding binding;

        EventViewHolder(ItemEventBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
