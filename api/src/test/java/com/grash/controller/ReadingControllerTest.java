package com.grash.controller;

import com.grash.dto.ReadingPatchDTO;
import com.grash.exception.CustomException;
import com.grash.model.*;
import com.grash.model.enums.PermissionEntity;
import com.grash.service.*;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Readings do not extend CompanyAudit, so the controller checks the owning meter's company and
 * whether the caller may edit that meter before editing or deleting a reading.
 */
class ReadingControllerTest {

    private final ReadingService readingService = mock(ReadingService.class);
    private final UserService userService = mock(UserService.class);
    private final WorkOrderService workOrderService = mock(WorkOrderService.class);
    private final WorkOrderMeterTriggerService triggerService = mock(WorkOrderMeterTriggerService.class);
    private final ReadingController controller = new ReadingController(mock(MeterService.class), readingService,
            userService, triggerService, mock(NotificationService.class), workOrderService,
            mock(MessageSource.class));
    private final HttpServletRequest req = mock(HttpServletRequest.class);

    private static Company company(long id) {
        Company company = new Company();
        company.setId(id);
        return company;
    }

    /** A reading on a meter of company 1 created by user 10, called by user 20 of the given company. */
    private OwnUser givenReading(long callerCompanyId, boolean canEditOthers) {
        Meter meter = new Meter();
        meter.setCompany(company(1));
        meter.setCreatedBy(10L);
        Reading reading = new Reading();
        reading.setId(7L);
        reading.setValue(5);
        reading.setMeter(meter);
        when(readingService.findById(7L)).thenReturn(Optional.of(reading));

        Role role = new Role();
        if (canEditOthers) role.getEditOtherPermissions().add(PermissionEntity.METERS);
        OwnUser caller = new OwnUser();
        caller.setId(20L);
        caller.setRole(role);
        caller.setCompany(company(callerCompanyId));
        when(userService.whoami(any())).thenReturn(caller);
        return caller;
    }

    private static ReadingPatchDTO value(double value) {
        ReadingPatchDTO dto = new ReadingPatchDTO();
        dto.setValue(value);
        return dto;
    }

    @Test
    void anotherCompanysReadingIsNotFound() {
        givenReading(2, true);
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(CustomException.class, () -> controller.patch(value(1), 7L, req)).getHttpStatus());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(CustomException.class, () -> controller.delete(7L, req)).getHttpStatus());
        verify(readingService, never()).update(any(), any());
        verify(readingService, never()).delete(any());
    }

    @Test
    void userWhoCannotEditTheMeterCannotEditOrDeleteItsReadings() {
        givenReading(1, false);
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(CustomException.class, () -> controller.patch(value(1), 7L, req)).getHttpStatus());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(CustomException.class, () -> controller.delete(7L, req)).getHttpStatus());
        verify(readingService, never()).update(any(), any());
        verify(readingService, never()).delete(any());
    }

    @Test
    void meterCreatorCanEditAndDelete() {
        OwnUser caller = givenReading(1, false);
        caller.setId(10L);
        ReadingPatchDTO dto = value(2.5);
        controller.patch(dto, 7L, req);
        verify(readingService).update(7L, dto);
        controller.delete(7L, req);
        verify(readingService).delete(7L);
    }

    @Test
    void editingAReadingDoesNotReEvaluateTriggers() {
        givenReading(1, true);
        controller.patch(value(1_000_000), 7L, req);
        verifyNoInteractions(triggerService, workOrderService);
    }

    @Test
    void valueIsRequired() {
        givenReading(1, true);
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(CustomException.class, () -> controller.patch(new ReadingPatchDTO(), 7L, req))
                        .getHttpStatus());
    }
}
