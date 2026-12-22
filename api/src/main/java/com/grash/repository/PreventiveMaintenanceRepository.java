package com.grash.repository;

import com.grash.model.PreventiveMaintenance;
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

public interface PreventiveMaintenanceRepository extends JpaRepository<PreventiveMaintenance, Long>,
        JpaSpecificationExecutor<PreventiveMaintenance> {
    // only to-one associations: fetching a collection would make Hibernate paginate in memory
    @Override
    @EntityGraph(attributePaths = {"asset", "location", "category", "primaryUser", "team", "image", "schedule"})
    Page<PreventiveMaintenance> findAll(Specification<PreventiveMaintenance> spec, Pageable pageable);

    Slice<PreventiveMaintenance> findByCompany_Id(Long id, Pageable pageable);


    void deleteByCompany_IdAndIsDemoTrue(Long companyId);

    Optional<PreventiveMaintenance> findByIdAndCompany_Id(Long id, Long companyId);

}
