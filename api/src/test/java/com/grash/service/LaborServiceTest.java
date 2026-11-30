package com.grash.service;

import com.grash.model.Labor;
import com.grash.model.enums.TimeStatus;
import com.grash.repository.LaborRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Covers grashjs/cmms dc2d650b: stopping an already stopped labor entry is a no-op. */
@ExtendWith(MockitoExtension.class)
class LaborServiceTest {
    @InjectMocks
    private LaborService laborService;
    @Mock
    private LaborRepository laborRepository;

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
}
