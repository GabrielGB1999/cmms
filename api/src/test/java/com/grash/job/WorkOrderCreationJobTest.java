package com.grash.job;

import com.grash.exception.CustomException;
import com.grash.model.Company;
import com.grash.model.PreventiveMaintenance;
import com.grash.model.Schedule;
import com.grash.model.WorkOrder;
import com.grash.repository.ScheduleRepository;
import com.grash.service.ScheduleService;
import com.grash.service.TaskService;
import com.grash.service.WorkOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.springframework.http.HttpStatus;

import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkOrderCreationJobTest {

    @Mock
    private ScheduleRepository scheduleRepository;
    @Mock
    private ScheduleService scheduleService;
    @Mock
    private WorkOrderService workOrderService;
    @Mock
    private TaskService taskService;

    @InjectMocks
    private WorkOrderCreationJob workOrderCreationJob;

    private Schedule schedule;
    private Company company;

    @BeforeEach
    void setUp() {
        company = new Company();
        PreventiveMaintenance preventiveMaintenance = new PreventiveMaintenance();
        preventiveMaintenance.setId(1L);
        preventiveMaintenance.setCompany(company);
        schedule = new Schedule(preventiveMaintenance);
        schedule.setId(1L);
        schedule.setDisabled(false);
    }

    private JobExecutionContext contextWithScheduleId(long scheduleId) {
        JobDataMap jobDataMap = new JobDataMap();
        jobDataMap.put("scheduleId", scheduleId);
        JobExecutionContext context = mock(JobExecutionContext.class);
        when(context.getMergedJobDataMap()).thenReturn(jobDataMap);
        return context;
    }

    private void validSchedule() {
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));
        when(scheduleService.checkIfWeeklyShouldRun(schedule, 0)).thenReturn(true);
        when(workOrderService.getWorkOrderFromWorkOrderBase(schedule.getPreventiveMaintenance()))
                .thenReturn(new WorkOrder());
        when(taskService.findByPreventiveMaintenance(1L)).thenReturn(Collections.emptyList());
    }

    @Test
    void scheduleNotFound_returnsWithoutCreatingWorkOrder() {
        when(scheduleRepository.findById(1L)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> workOrderCreationJob.executeInternal(contextWithScheduleId(1L)));

        verify(scheduleService, never()).checkIfWeeklyShouldRun(any(), anyInt());
        verify(workOrderService, never()).create(any(), any());
    }

    @Test
    void disabledSchedule_returnsWithoutCreatingWorkOrder() {
        schedule.setDisabled(true);
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));

        assertDoesNotThrow(() -> workOrderCreationJob.executeInternal(contextWithScheduleId(1L)));

        verify(scheduleService, never()).checkIfWeeklyShouldRun(any(), anyInt());
        verify(workOrderService, never()).create(any(), any());
    }

    @Test
    void weeklyShouldNotRun_returnsWithoutCreatingWorkOrder() {
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));
        when(scheduleService.checkIfWeeklyShouldRun(schedule, 0)).thenReturn(false);

        assertDoesNotThrow(() -> workOrderCreationJob.executeInternal(contextWithScheduleId(1L)));

        verify(workOrderService, never()).create(any(), any());
    }

    @Test
    void validSchedule_createsWorkOrderFromPreventiveMaintenance() {
        validSchedule();
        WorkOrder saved = new WorkOrder();
        saved.setCustomId("WO000042");
        when(workOrderService.create(any(), eq(company))).thenReturn(saved);

        assertDoesNotThrow(() -> workOrderCreationJob.executeInternal(contextWithScheduleId(1L)));

        verify(workOrderService).create(argThat(wo ->
                wo.getParentPreventiveMaintenance() == schedule.getPreventiveMaintenance()), eq(company));
    }

    @Test
    void workOrderCreationFails_rethrowsSoTheTransactionIsRolledBack() {
        validSchedule();
        when(workOrderService.create(any(), any()))
                .thenThrow(new CustomException("Boom", HttpStatus.INTERNAL_SERVER_ERROR));

        assertThrows(CustomException.class, () -> workOrderCreationJob.executeInternal(contextWithScheduleId(1L)));

        verify(taskService, never()).create(any());
    }

    @Test
    void contextWithoutScheduleId_propagatesError() {
        JobDataMap jobDataMap = new JobDataMap();
        JobExecutionContext context = mock(JobExecutionContext.class);
        when(context.getMergedJobDataMap()).thenReturn(jobDataMap);

        assertThrows(ClassCastException.class, () -> workOrderCreationJob.executeInternal(context));

        verify(scheduleRepository, never()).findById(anyLong());
        verify(workOrderService, never()).create(any(), any());
    }
}
