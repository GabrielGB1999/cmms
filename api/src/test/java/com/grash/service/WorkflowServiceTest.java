package com.grash.service;

import com.grash.dto.RequestApproveDTO;
import com.grash.mapper.WorkflowMapper;
import com.grash.model.*;
import com.grash.model.enums.AssetStatus;
import com.grash.model.enums.workflow.RequestAction;
import com.grash.model.enums.workflow.RequestCondition;
import com.grash.repository.WorkflowRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Ported from grashjs/cmms WorkflowServiceTest (9db9e9f3) and the approve cases of RequestServiceTest (7593f747).
 * In this fork the approval core lives in RequestService.approve(Request, ...), which never runs workflows.
 */
@ExtendWith(MockitoExtension.class)
class WorkflowServiceTest {
    private static final Long COMPANY_ID = 1L;

    @InjectMocks
    private WorkflowService workflowService;

    @Mock
    private WorkflowRepository workflowRepository;
    @Mock
    private WorkflowMapper workflowMapper;
    @Mock
    private WorkOrderService workOrderService;
    @Mock
    private RequestService requestService;
    @Mock
    private AssetService assetService;
    @Mock
    private PurchaseOrderService purchaseOrderService;
    @Mock
    private UserService userService;
    @Mock
    private LocationFilterService locationFilterService;

    private Company company;
    private OwnUser owner;

    @BeforeEach
    void setUp() {
        company = new Company();
        company.setId(COMPANY_ID);
        owner = new OwnUser();
        owner.setId(2L);
        owner.setCompany(company);
        owner.setOwnsCompany(true);
    }

    private Location location(Long id) {
        Location location = new Location();
        location.setId(id);
        return location;
    }

    private Request request(Location location) {
        Request request = new Request();
        request.setId(10L);
        request.setLocation(location);
        return request;
    }

    private Workflow approveWorkflow(Location conditionLocation) {
        WorkflowCondition condition = WorkflowCondition.builder()
                .requestCondition(RequestCondition.LOCATION_IS)
                .location(conditionLocation)
                .build();
        Workflow workflow = new Workflow();
        workflow.setCompany(company);
        workflow.setSecondaryConditions(new ArrayList<>(List.of(condition)));
        workflow.setAction(WorkflowAction.builder().requestAction(RequestAction.APPROVE).build());
        workflow.setEnabled(true);
        return workflow;
    }

    @Test
    void runRequest_locationConditionOnParent_approvesRequestInChildLocation() {
        Location campus = location(1L);
        Location room = location(3L);
        Request request = request(room);
        when(locationFilterService.isSameOrDescendant(room, campus, COMPANY_ID)).thenReturn(true);
        when(userService.findByCompany(COMPANY_ID)).thenReturn(List.of(owner));

        workflowService.runRequest(approveWorkflow(campus), request);

        ArgumentCaptor<RequestApproveDTO> dto = ArgumentCaptor.forClass(RequestApproveDTO.class);
        verify(requestService).approve(eq(request), dto.capture(), eq(owner));
        assertEquals(AssetStatus.DOWN, dto.getValue().getAssetStatus());
    }

    @Test
    void runRequest_locationConditionOnUnrelatedLocation_doesNotApprove() {
        Location campus = location(1L);
        Location unrelated = location(4L);
        when(locationFilterService.isSameOrDescendant(unrelated, campus, COMPANY_ID)).thenReturn(false);

        workflowService.runRequest(approveWorkflow(campus), request(unrelated));

        verify(requestService, never()).approve(any(), any(), any());
    }

    @Test
    void runRequest_approve_prefersTheWorkflowCreator() {
        Location room = location(3L);
        Request request = request(room);
        when(locationFilterService.isSameOrDescendant(room, room, COMPANY_ID)).thenReturn(true);
        OwnUser creator = new OwnUser();
        creator.setId(5L);
        creator.setCompany(company);
        when(userService.findById(5L)).thenReturn(Optional.of(creator));
        Workflow workflow = approveWorkflow(room);
        workflow.setCreatedBy(5L);

        workflowService.runRequest(workflow, request);

        verify(requestService).approve(eq(request), any(), eq(creator));
    }

    @Test
    void runRequest_approve_missingCreator_fallsBackToCompanyOwner() {
        Location room = location(3L);
        Request request = request(room);
        when(locationFilterService.isSameOrDescendant(room, room, COMPANY_ID)).thenReturn(true);
        when(userService.findById(5L)).thenReturn(Optional.empty());
        when(userService.findByCompany(COMPANY_ID)).thenReturn(List.of(owner));
        Workflow workflow = approveWorkflow(room);
        workflow.setCreatedBy(5L);

        workflowService.runRequest(workflow, request);

        verify(requestService).approve(eq(request), any(), eq(owner));
    }

    @Test
    void runRequest_approve_noCreatorNoOwner_skipsWithoutCrashing() {
        Location room = location(3L);
        when(locationFilterService.isSameOrDescendant(room, room, COMPANY_ID)).thenReturn(true);
        when(userService.findByCompany(COMPANY_ID)).thenReturn(List.of());

        workflowService.runRequest(approveWorkflow(room), request(room));

        verify(requestService, never()).approve(any(), any(), any());
    }

    @Test
    void runRequest_approve_alreadyApproved_doesNotCreateAnotherWorkOrder() {
        Location room = location(3L);
        Request request = request(room);
        request.setWorkOrder(new WorkOrder());
        when(locationFilterService.isSameOrDescendant(room, room, COMPANY_ID)).thenReturn(true);

        workflowService.runRequest(approveWorkflow(room), request);

        verify(requestService, never()).approve(any(), any(), any());
    }

    @Test
    void runRequest_approve_neverRunsWorkflowsAgain() {
        Location room = location(3L);
        when(locationFilterService.isSameOrDescendant(room, room, COMPANY_ID)).thenReturn(true);
        when(userService.findByCompany(COMPANY_ID)).thenReturn(List.of(owner));

        workflowService.runRequest(approveWorkflow(room), request(room));

        verifyNoInteractions(workflowRepository);
    }
}
