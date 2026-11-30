package com.grash.service;

import com.grash.dto.RequestApproveDTO;
import com.grash.dto.WorkflowPatchDTO;
import com.grash.exception.CustomException;
import com.grash.mapper.WorkflowMapper;
import com.grash.model.*;
import com.grash.model.enums.ApprovalStatus;
import com.grash.model.enums.AssetStatus;
import com.grash.model.enums.workflow.WFMainCondition;
import com.grash.repository.WorkflowRepository;
import com.grash.utils.AuditComparator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Collections;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkflowService {
    private final WorkflowRepository workflowRepository;
    private final WorkflowMapper workflowMapper;
    private final WorkOrderService workOrderService;
    private final RequestService requestService;
    private final AssetService assetService;
    private final PurchaseOrderService purchaseOrderService;
    private final UserService userService;
    private final LocationFilterService locationFilterService;

    public Workflow create(Workflow Workflow) {
        return workflowRepository.save(Workflow);
    }

    public Workflow update(Long id, WorkflowPatchDTO workflowsPatchDTO) {
        if (workflowRepository.existsById(id)) {
            Workflow savedWorkflow = workflowRepository.findById(id).get();
            return workflowRepository.save(workflowMapper.updateWorkflow(savedWorkflow, workflowsPatchDTO));
        } else throw new CustomException("Not found", HttpStatus.NOT_FOUND);
    }

    public Collection<Workflow> getAll() {
        return workflowRepository.findAll();
    }

    public void delete(Long id) {
        workflowRepository.deleteById(id);
    }

    public Optional<Workflow> findById(Long id) {
        return workflowRepository.findById(id);
    }

    public Collection<Workflow> findByMainConditionAndCompany(WFMainCondition mainCondition, Long id) {
        return workflowRepository.findByMainConditionAndCompany_Id(mainCondition, id);
    }

    public Collection<Workflow> findByCompany(Long id) {
        return workflowRepository.findByCompany_Id(id);
    }

    public void runWorkOrder(Workflow workflow, WorkOrder workOrder) {
        if (workflow.getSecondaryConditions().stream().allMatch(workflowCondition -> workflowCondition.isMetForWorkOrder(workOrder, isSameOrDescendant(workflow)))) {
            WorkflowAction action = workflow.getAction();
            switch (action.getWorkOrderAction()) {
                case ADD_CHECKLIST:
                    //TODO
                    return;
                case SEND_REMINDER_EMAIL:
                    //TODO
                    return;
                case ASSIGN_TEAM:
                    workOrder.setTeam(action.getTeam());
                    break;
                case ASSIGN_USER:
                    workOrder.setPrimaryUser(action.getUser());
                    break;
                case ASSIGN_ASSET:
                    workOrder.setAsset(action.getAsset());
                    break;
                case ASSIGN_CATEGORY:
                    workOrder.setCategory(action.getWorkOrderCategory());
                    break;
                case ASSIGN_LOCATION:
                    workOrder.setLocation(action.getLocation());
                    break;
                case ASSIGN_PRIORITY:
                    workOrder.setPriority(action.getPriority());
                    break;
                default:
                    break;
            }
            workOrderService.save(workOrder);
        }
    }

    public void runRequest(Workflow workflow, Request request) {
        if (workflow.getSecondaryConditions().stream().allMatch(workflowCondition -> workflowCondition.isMetForRequest(request, isSameOrDescendant(workflow)))) {
            WorkflowAction action = workflow.getAction();
            switch (action.getRequestAction()) {
                case ADD_CHECKLIST:
                    //TODO
                    return;
                case SEND_REMINDER_EMAIL:
                    //TODO
                    return;
                case ASSIGN_TEAM:
                    request.setTeam(action.getTeam());
                    break;
                case ASSIGN_USER:
                    request.setPrimaryUser(action.getUser());
                    break;
                case ASSIGN_ASSET:
                    request.setAsset(action.getAsset());
                    break;
                case ASSIGN_CATEGORY:
                    request.setCategory(action.getWorkOrderCategory());
                    break;
                case ASSIGN_LOCATION:
                    request.setLocation(action.getLocation());
                    break;
                case ASSIGN_PRIORITY:
                    request.setPriority(action.getPriority());
                    break;
                case APPROVE:
                    approve(workflow, request);
                    break;
                default:
                    break;
            }
            requestService.save(request);
        }
    }

    private BiPredicate<Location, Location> isSameOrDescendant(Workflow workflow) {
        Long companyId = workflow.getCompany().getId();
        return (location, ancestor) -> locationFilterService.isSameOrDescendant(location, ancestor, companyId);
    }

    /**
     * Approves without running REQUEST_APPROVED workflows (requestService.approve never does), so an APPROVE action
     * cannot re-trigger itself. Acts as the workflow's creator, or the company owner if the creator is gone.
     */
    private void approve(Workflow workflow, Request request) {
        if (request.getWorkOrder() != null || request.isCancelled()) return;
        Long companyId = workflow.getCompany().getId();
        Optional<OwnUser> approver = Optional.ofNullable(workflow.getCreatedBy())
                .flatMap(userService::findById)
                .filter(user -> user.getCompany().getId().equals(companyId))
                .or(() -> userService.findByCompany(companyId).stream().filter(OwnUser::isOwnsCompany).findFirst());
        if (approver.isEmpty()) {
            log.warn("Workflow {} cannot approve request {}: no creator or company owner", workflow.getId(),
                    request.getId());
            return;
        }
        RequestApproveDTO approveDTO = new RequestApproveDTO();
        approveDTO.setAssetStatus(AssetStatus.DOWN);
        requestService.approve(request, approveDTO, approver.get());
    }

    public void runPurchaseOrder(Workflow workflow, PurchaseOrder purchaseOrder) {
        if (workflow.getSecondaryConditions().stream().allMatch(workflowCondition -> workflowCondition.isMetForPurchaseOrder(purchaseOrder))) {
            WorkflowAction action = workflow.getAction();
            switch (action.getPurchaseOrderAction()) {
                case APPROVE:
                    purchaseOrder.setStatus(ApprovalStatus.APPROVED);
                    break;
                case REJECT:
                    purchaseOrder.setStatus(ApprovalStatus.REJECTED);
                    break;
                case ASSIGN_VENDOR:
                    purchaseOrder.setVendor(action.getVendor());
                    break;
                case SEND_REMINDER_EMAIL:
//                    TODO
                    return;
                default:
                    break;
            }
            purchaseOrderService.save(purchaseOrder);
        }
    }

    public void runPart(Workflow workflow, Part part) {
        if (workflow.getSecondaryConditions().stream().allMatch(workflowCondition -> workflowCondition.isMetForPart(part))) {
            WorkflowAction action = workflow.getAction();
            switch (action.getPartAction()) {
                case CREATE_PURCHASE_ORDER:
                    //TODO
                    break;
                default:
                    break;
            }
        }
    }

    public void runTask(Workflow workflow, Task task) {
        if (workflow.getSecondaryConditions().stream().allMatch(workflowCondition -> workflowCondition.isMetForTask(task))) {
            WorkflowAction action = workflow.getAction();
            switch (action.getTaskAction()) {
                case CREATE_REQUEST:
                case CREATE_WORK_ORDER:
//                   TODO
                    break;
                case SET_ASSET_STATUS:
                    Asset asset = task.getWorkOrder().getAsset();
                    if (asset != null) {
                        asset.setStatus(action.getAssetStatus());
                        assetService.save(asset);
                    }
                    break;
                default:
                    break;
            }
        }
    }

    public void disableWorkflows(Long companyId) {
        Collection<Workflow> workflows = findByCompany(companyId);
        if (workflows.size() > 0) {
            Workflow firstWorkflow = Collections.min(workflows, new AuditComparator());
            Collection<Workflow> workflowsToDisable = workflows.stream().filter(workflow -> !workflow.getId().equals(firstWorkflow.getId())).collect(Collectors.toList());
            workflowsToDisable.forEach(workflow -> workflow.setEnabled(false));
            workflowRepository.saveAll(workflowsToDisable);
        }
    }

    public void enableWorkflows(Long companyId) {
        Collection<Workflow> workflows = findByCompany(companyId);
        workflows.forEach(workflow -> workflow.setEnabled(true));
        workflowRepository.saveAll(workflows);
    }
}
