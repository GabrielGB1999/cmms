package com.grash.service;

import com.grash.model.Labor;
import com.grash.model.OwnUser;
import com.grash.model.enums.TimeStatus;
import com.grash.repository.LaborRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Covers grashjs/cmms dc2d650b (stopping a stopped labor is a no-op) and cb88c829 (rate defaults to the assignee's). */
@ExtendWith(MockitoExtension.class)
class LaborServiceTest {
    @InjectMocks
    private LaborService laborService;
    @Mock
    private LaborRepository laborRepository;
    @Mock
    private UserService userService;

    private static Labor labor(TimeStatus status, long duration, long startedSecondsAgo) {
        Labor labor = new Labor();
        labor.setStatus(status);
        labor.setDuration(duration);
        labor.setStartedAt(new Date(System.currentTimeMillis() - startedSecondsAgo * 1000));
        return labor;
    }

    @Test
    void stop_runningLabor_addsElapsedTimeAndStops() {
        when(laborRepository.save(any(Labor.class))).thenAnswer(inv -> inv.getArgument(0));
        Labor labor = labor(TimeStatus.RUNNING, 100, 60);

        Labor result = laborService.stop(labor);

        assertEquals(TimeStatus.STOPPED, result.getStatus());
        assertTrue(result.getDuration() >= 159 && result.getDuration() <= 162, "duration " + result.getDuration());
    }

    @Test
    void stop_alreadyStoppedLabor_keepsDurationAndDoesNotSave() {
        Labor labor = labor(TimeStatus.STOPPED, 100, 3600);

        Labor result = laborService.stop(labor);

        assertSame(labor, result);
        assertEquals(100, result.getDuration());
        verify(laborRepository, never()).save(any());
    }

    private static Labor assignedLabor(long hourlyRate) {
        OwnUser user = new OwnUser();
        user.setId(7L);
        Labor labor = new Labor();
        labor.setAssignedTo(user);
        labor.setHourlyRate(hourlyRate);
        return labor;
    }

    private static OwnUser userWithRate(long rate) {
        OwnUser user = new OwnUser();
        user.setRate(rate);
        return user;
    }

    @Test
    void hourlyRate_missing_takesAssigneeRateFromSameCompany() {
        when(userService.findByIdAndCompany(7L, 1L)).thenReturn(Optional.of(userWithRate(40)));
        Labor labor = assignedLabor(0);

        laborService.updateHourlyRateIfNeeded(labor, 1L);

        assertEquals(40, labor.getHourlyRate());
    }

    @Test
    void hourlyRate_given_isKept() {
        Labor labor = assignedLabor(25);

        laborService.updateHourlyRateIfNeeded(labor, 1L);

        assertEquals(25, labor.getHourlyRate());
        verifyNoInteractions(userService);
    }

    @Test
    void hourlyRate_assigneeInOtherCompany_staysZero() {
        when(userService.findByIdAndCompany(7L, 1L)).thenReturn(Optional.empty());
        Labor labor = assignedLabor(0);

        laborService.updateHourlyRateIfNeeded(labor, 1L);

        assertEquals(0, labor.getHourlyRate());
    }

    @Test
    void hourlyRate_noAssignee_staysZero() {
        Labor labor = new Labor();

        laborService.updateHourlyRateIfNeeded(labor, 1L);

        assertEquals(0, labor.getHourlyRate());
        verifyNoInteractions(userService);
    }
}
