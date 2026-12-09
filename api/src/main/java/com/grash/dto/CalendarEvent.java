package com.grash.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CalendarEvent<T> {
    private static final long DEFAULT_DURATION_MILLIS = 3_600_000L;

    private String type;
    private T event;
    private Date date;
    private Date endDate;

    // no (or a zero) estimated duration still gets a visible one-hour slot
    public static long durationMillis(Double estimatedDurationHours) {
        return estimatedDurationHours != null && estimatedDurationHours > 0
                ? (long) (estimatedDurationHours * DEFAULT_DURATION_MILLIS) : DEFAULT_DURATION_MILLIS;
    }

    public static <T> CalendarEvent<T> startingAt(String type, T event, Date start, Double estimatedDurationHours) {
        return new CalendarEvent<>(type, event, start,
                new Date(start.getTime() + durationMillis(estimatedDurationHours)));
    }

    public static <T> CalendarEvent<T> endingAt(String type, T event, Date end, Double estimatedDurationHours) {
        return new CalendarEvent<>(type, event, new Date(end.getTime() - durationMillis(estimatedDurationHours)),
                end);
    }
}
