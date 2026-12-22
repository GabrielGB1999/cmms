package com.grash.repository;

import com.grash.model.Location;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface LocationRepository extends JpaRepository<Location, Long>, JpaSpecificationExecutor<Location> {
    Collection<Location> findByCompany_Id(Long id);

    Slice<Location> findByCompany_Id(Long id, Pageable pageable);

    @EntityGraph(attributePaths = "image")
    List<Location> findByCompany_Id(Long id, Sort sort);

    @EntityGraph(attributePaths = "image")
    List<Location> findByParentLocation_Id(Long id, Sort sort);

    List<Location> findByNameIgnoreCaseAndCompany_Id(String locationName, Long companyId);

    Optional<Location> findByIdAndCompany_Id(Long id, Long companyId);

    // UNION (not UNION ALL) drops already-visited rows, so a parent cycle in bad data still terminates.
    @Query(value = "WITH RECURSIVE location_subtree AS (" +
            "SELECT id FROM location WHERE id IN (:locationIds) AND company_id = :companyId " +
            "UNION " +
            "SELECT l.id FROM location l INNER JOIN location_subtree ls ON l.parent_location_id = ls.id " +
            "WHERE l.company_id = :companyId" +
            ") SELECT id FROM location_subtree", nativeQuery = true)
    List<Long> findSubtreeIds(@Param("locationIds") Collection<Long> locationIds, @Param("companyId") Long companyId);

    int countByParentLocation_Id(Long locationId);

    @Query("SELECT DISTINCT l.parentLocation.id FROM Location l WHERE l.parentLocation.id IN :ids")
    Set<Long> findParentIdsWithChildren(@Param("ids") Collection<Long> ids);

    void deleteByCompany_IdAndIsDemoTrue(Long companyId);

}
