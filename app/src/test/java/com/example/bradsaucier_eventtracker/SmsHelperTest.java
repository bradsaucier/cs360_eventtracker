package com.example.bradsaucier_eventtracker;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmsHelperTest {
    @Test
    public void isValidDestinationAcceptsCommonPhoneFormats() {
        assertTrue(SmsHelper.isValidDestination("+1 555 123 4567"));
        assertTrue(SmsHelper.isValidDestination("555-123-4567"));
        assertTrue(SmsHelper.isValidDestination("(555) 123-4567"));
    }

    @Test
    public void isValidDestinationRejectsUnsafeOrIncompleteValues() {
        assertFalse(SmsHelper.isValidDestination(null));
        assertFalse(SmsHelper.isValidDestination(""));
        assertFalse(SmsHelper.isValidDestination("abc-555-1212"));
        assertFalse(SmsHelper.isValidDestination("1234"));
    }
}
