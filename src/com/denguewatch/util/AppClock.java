package com.denguewatch.util;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Application clock used across the entire project so demo time can be
 * fast-forwarded without changing the system clock.
 * This is the only class allowed to call LocalDateTime.now().
 */
public class AppClock implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter DISPLAY_DATE_TIME =
            DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.ENGLISH);

    private long offsetDays;

    public AppClock() {
        this.offsetDays = 0;
    }

    /**
     * Returns the current application time, including any simulated day offset.
     */
    public LocalDateTime now() {
        return LocalDateTime.now().plusDays(offsetDays);
    }

    /**
     * Advances the demo clock forward by the given number of days.
     */
    public void advanceDays(int days) {
        if (days <= 0) {
            throw new IllegalArgumentException("Days to advance must be positive.");
        }
        this.offsetDays += days;
    }

    public long getOffsetDays() {
        return offsetDays;
    }

    /**
     * Resets simulated demo time offset back to 0 days.
     */
    public void reset() {
        this.offsetDays = 0;
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "-" : dateTime.format(DISPLAY_DATE_TIME);
    }
}
