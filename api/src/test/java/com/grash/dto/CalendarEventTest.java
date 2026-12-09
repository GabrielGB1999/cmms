package com.grash.dto;

import com.grash.model.WorkOrder;
import com.grash.service.WorkOrderService;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalendarEventTest {
    private static final long HOUR = 3_600_000L;
    private final Date date = new Date(1_800_000_000_000L);

    @Test
    void nullOrZeroEstimatedDurationDefaultsToOneHour() {
        assertEquals(HOUR, CalendarEvent.durationMillis(null));
        assertEquals(HOUR, CalendarEvent.durationMillis(0d));
        CalendarEvent<String> event = CalendarEvent.startingAt("WORK_ORDER", "wo", date, null);
        assertEquals(date, event.getDate());
        assertEquals(new Date(date.getTime() + HOUR), event.getEndDate());
    }

    @Test
    void endIsStartPlusEstimatedDuration() {
        CalendarEvent<String> event = CalendarEvent.startingAt("WORK_ORDER", "wo", date, 2.5);
        assertEquals(new Date(date.getTime() + (long) (2.5 * HOUR)), event.getEndDate());
    }

    @Test
    void endingAtCountsBackFromEnd() {
        CalendarEvent<String> event = CalendarEvent.endingAt("PREVENTIVE_MAINTENANCE", "pm", date, null);
        assertEquals(new Date(date.getTime() - HOUR), event.getDate());
        assertEquals(date, event.getEndDate());
    }

    @Test
    void workOrderUsesEstimatedStartElseEndsAtDueDate() {
        WorkOrder workOrder = new WorkOrder();
        workOrder.setDueDate(date);
        workOrder.setEstimatedDuration(3);
        CalendarEvent<WorkOrderBaseMiniDTO> byDueDate = WorkOrderService.toCalendarEvent(workOrder, null);
        assertEquals(new Date(date.getTime() - 3 * HOUR), byDueDate.getDate());
        assertEquals(date, byDueDate.getEndDate());

        Date start = new Date(date.getTime() - 48 * HOUR);
        workOrder.setEstimatedStartDate(start);
        CalendarEvent<WorkOrderBaseMiniDTO> byStart = WorkOrderService.toCalendarEvent(workOrder, null);
        assertEquals(start, byStart.getDate());
        assertEquals(new Date(start.getTime() + 3 * HOUR), byStart.getEndDate());
    }
}
