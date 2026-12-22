package com.grash.repository;

import com.grash.model.Meter;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;

public interface MeterRepository extends JpaRepository<Meter, Long>, JpaSpecificationExecutor<Meter> {
    Collection<Meter> findByCompany_Id(Long id);

    Slice<Meter> findByCompany_Id(Long id, Pageable pageable);

    Collection<Meter> findByAsset_Id(Long id);

    Optional<Meter> findByIdAndCompany_Id(Long id, Long companyId);

    void deleteByCompany_IdAndIsDemoTrue(Long companyId);

}
