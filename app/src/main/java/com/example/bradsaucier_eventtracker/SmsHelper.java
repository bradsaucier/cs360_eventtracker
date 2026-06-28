package com.example.bradsaucier_eventtracker;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.telephony.SmsManager;

import androidx.core.content.ContextCompat;

/** Contains the permission gate and one narrow SMS sending operation. */
final class SmsHelper {
    private SmsHelper() {
    }

    static boolean hasSendPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static boolean isValidDestination(String phoneNumber) {
        if (phoneNumber == null) {
            return false;
        }
        String normalized = phoneNumber.trim();
        if (!normalized.matches("^[0-9+() .-]+$")) {
            return false;
        }
        int digits = 0;
        for (int index = 0; index < normalized.length(); index++) {
            if (Character.isDigit(normalized.charAt(index))) {
                digits++;
            }
        }
        return digits >= 5;
    }

    static boolean sendEventReminder(Context context, EventItem eventItem) {
        if (!hasSendPermission(context) || !isValidDestination(eventItem.getPhoneNumber())) {
            return false;
        }
        try {
            SmsManager smsManager = context.getSystemService(SmsManager.class);
            if (smsManager == null) {
                return false;
            }
            String message = context.getString(
                    R.string.sms_reminder_message,
                    eventItem.getTitle(),
                    eventItem.getDate(),
                    eventItem.getTime()
            );
            smsManager.sendTextMessage(eventItem.getPhoneNumber(), null, message, null, null);
            return true;
        } catch (SecurityException exception) {
            return false;
        }
    }
}
