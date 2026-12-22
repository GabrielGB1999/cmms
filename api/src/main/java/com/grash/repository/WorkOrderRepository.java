package com.grash.repository;

import com.grash.dto.analytics.workOrders.WOCosts;
import com.grash.model.WorkOrder;
import com.grash.model.enums.Priority;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long>, JpaSpecificationExecutor<WorkOrder> {
    // only to-one associations: fetching a collection would make Hibernate paginate in memory
    @Override
    @EntityGraph(attributePaths = {"asset", "location", "category", "primaryUser", "team", "image", "signature",
            "completedBy", "parentPreventiveMaintenance", "parentRequest"})
    Page<WorkOrder> findAll(Specification<WorkOrder> spec, Pageable pageable);

    Collection<WorkOrder> findByCompany_Id(Long id);

    Slice<WorkOrder> findByCompany_Id(Long id, Pageable pageable);

    Collection<WorkOrder> findByAsset_Id(Long id);

    Collection<WorkOrder> findByLocation_Id(Long id);

    List<WorkOrder> findByParentPreventiveMaintenance_Id(Long id, Pageable pageable);

    Collection<WorkOrder> findByPrimaryUser_Id(Long id);

    Collection<WorkOrder> findByCompletedBy_Id(Long id);

    Collection<WorkOrder> findByPriorityAndCompany_Id(Priority priority, Long companyId);

    Collection<WorkOrder> findByCategory_Id(Long id);

    Collection<WorkOrder> findByCompletedOnBetweenAndCompany_Id(Date date1, Date date2, Long id);

    Collection<WorkOrder> findByCreatedBy(Long id);


    Optional<WorkOrder> findByIdAndCompany_Id(Long id, Long companyId);

    Collection<WorkOrder> findByCreatedByAndCreatedAtBetween(Long id, Date date1, Date date2);

    Collection<WorkOrder> findByCompletedBy_IdAndCreatedAtBetween(Long id, Date date1, Date date2);

    @Query("SELECT DISTINCT wo FROM WorkOrder wo " +
            "LEFT JOIN wo.assignedTo assigned " +
            "LEFT JOIN wo.team team " +
            "WHERE wo.primaryUser.id = :id " +
            "OR assigned.id = :id " +
            "OR :id IN (SELECT user.id FROM team.users user)")
    Collection<WorkOrder> findByAssignedToUser(@Param("id") Long id);

    @Query("SELECT DISTINCT wo FROM WorkOrder wo " +
            "LEFT JOIN wo.assignedTo assigned " +
            "LEFT JOIN wo.team team " +
            "WHERE (wo.primaryUser.id = :id " +
            "OR assigned.id = :id " +
            "OR :id IN (SELECT user.id FROM team.users user)) AND wo.createdAt between :start and :end")
    Collection<WorkOrder> findByAssignedToUserAndCreatedAtBetween(@Param("id") Long id, @Param("start") Date start,
                                                                  @Param("end") Date end);

    Collection<WorkOrder> findByAsset_IdAndCreatedAtBetween(Long id, Date start, Date end);

    Collection<WorkOrder> findByCompany_IdAndCreatedAtBetween(Long id, Date start, Date end);

    Collection<WorkOrder> findByPriorityAndCompany_IdAndCreatedAtBetween(Priority priority, Long companyId,
                                                                         Date start, Date end);

    Collection<WorkOrder> findByCategory_IdAndCreatedAtBetween(Long id, Date start, Date end);

    void deleteByCompany_IdAndIsDemoTrue(Long companyId);

    @Query("SELECT w FROM WorkOrder w WHERE w.company.id = :companyId " +
            "AND (EXISTS (SELECT l.id FROM Labor l WHERE l.workOrder = w) " +
            "OR EXISTS (SELECT c.id FROM AdditionalCost c WHERE c.workOrder = w))")
    Slice<WorkOrder> findWithTimeOrCostByCompany_Id(@Param("companyId") Long companyId, Pageable pageable);

    // status 3 is COMPLETE
    String COMPLETE_WO_COSTS = """
            SELECT w.asset_id AS "assetId", w.completed_on AS "completedOn",
              (SELECT CAST(COALESCE(SUM(l.duration), 0) AS bigint) FROM labor l
               WHERE l.work_order_id = w.id) AS "laborTime",
              (SELECT CAST(COALESCE(SUM(l.hourly_rate * l.duration / 3600), 0) AS bigint) FROM labor l
               WHERE l.work_order_id = w.id) AS "laborCost",
              ARRAY(SELECT p.cost * pq.quantity FROM part_quantity pq JOIN part p ON p.id = pq.part_id
                    WHERE pq.work_order_id = w.id) AS "partCosts",
              ARRAY(SELECT c.cost FROM additional_cost c WHERE c.work_order_id = w.id) AS "additionalCosts"
            FROM work_order w
            WHERE w.company_id = :companyId AND w.status = 3
            """;

    @Query(value = COMPLETE_WO_COSTS + "AND w.asset_id IS NOT NULL AND w.created_at BETWEEN :start AND :end",
            nativeQuery = true)
    List<WOCosts> findCompleteAssetWOCostsByCreatedAt(@Param("companyId") Long companyId, @Param("start") Date start,
                                                      @Param("end") Date end);

    @Query(value = COMPLETE_WO_COSTS + "AND w.completed_on BETWEEN :start AND :end", nativeQuery = true)
    List<WOCosts> findCompleteWOCostsByCompletedOn(@Param("companyId") Long companyId, @Param("start") Date start,
                                                   @Param("end") Date end);

    /** Rows of (asset id, work order creation date). */
    @Query("SELECT w.asset.id, w.createdAt FROM WorkOrder w WHERE w.company.id = :companyId " +
            "AND w.asset IS NOT NULL AND w.status <> com.grash.model.enums.Status.COMPLETE " +
            "AND w.createdAt BETWEEN :start AND :end")
    List<Object[]> findIncompleteAssetWOCreationDates(@Param("companyId") Long companyId, @Param("start") Date start,
                                                      @Param("end") Date end);
}
