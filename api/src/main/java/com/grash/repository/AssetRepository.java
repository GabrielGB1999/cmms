package com.grash.repository;

import com.grash.model.Asset;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.security.core.parameters.P;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface AssetRepository extends JpaRepository<Asset, Long>, JpaSpecificationExecutor<Asset> {
    // only to-one associations: fetching a collection would make Hibernate paginate in memory. Deprecation is left out
    // because it is serialized as an entity, and fetching it changes the JSON.
    @Override
    @EntityGraph(attributePaths = {"parentAsset", "location", "category", "primaryUser", "image"})
    Page<Asset> findAll(Specification<Asset> spec, Pageable pageable);

    List<Asset> findByCompany_Id(Long id);

    Slice<Asset> findByCompany_Id(Long id, Pageable pageable);

    List<Asset> findByCompany_Id(Long id, Sort sort);

    @EntityGraph(attributePaths = {"parentAsset", "location", "category", "primaryUser", "image"})
    List<Asset> findByCompany_IdAndParentAssetIsNull(Long id, Pageable pageable);

    @EntityGraph(attributePaths = {"parentAsset", "location", "category", "primaryUser", "image"})
    List<Asset> findByParentAsset_Id(Long id, Sort sort);

    Integer countByParentAsset_Id(Long id);

    @Query("SELECT DISTINCT a.parentAsset.id FROM Asset a WHERE a.parentAsset.id IN :ids")
    Set<Long> findParentIdsWithChildren(@Param("ids") Collection<Long> ids);

    List<Asset> findByLocation_Id(Long id);

    List<Asset> findByNameIgnoreCaseAndCompany_Id(String assetName, Long companyId);

    Optional<Asset> findByIdAndCompany_Id(Long id, Long companyId);

    Optional<Asset> findByNfcIdAndCompany_Id(String nfcId, Long companyId);

    Optional<Asset> findByBarCodeAndCompany_Id(String data, Long id);

    List<Asset> findByCompany_IdAndCreatedAtBefore(Long id, Date date);

    void deleteByCompany_IdAndIsDemoTrue(Long companyId);


}

