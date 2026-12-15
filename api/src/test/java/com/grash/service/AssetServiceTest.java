package com.grash.service;

import com.grash.exception.CustomException;
import com.grash.model.Asset;
import com.grash.model.Company;
import com.grash.model.Location;
import com.grash.model.OwnUser;
import com.grash.repository.AssetRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Ported from grashjs/cmms AssetServiceTest (50db0808): a new child asset without a location takes its parent's.
 * The ASSET_HIERARCHY license stubs are dropped, this fork doesn't enforce them.
 */
@ExtendWith(MockitoExtension.class)
class AssetServiceTest {
    @InjectMocks
    private AssetService assetService;
    @Mock
    private AssetRepository assetRepository;
    @Mock
    private CustomSequenceService customSequenceService;
    @Mock
    private EntityManager em;

    private OwnUser user;

    @BeforeEach
    void setUp() {
        user = new OwnUser();
        user.setCompany(new Company());
        when(assetRepository.saveAndFlush(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static Asset asset(Long id) {
        Asset asset = new Asset();
        asset.setId(id);
        asset.setName("Asset " + id);
        return asset;
    }

    private static Location location(Long id) {
        Location location = new Location();
        location.setId(id);
        return location;
    }

    @Test
    void withParentAndNullLocation_copiesLocationFromParent() {
        Asset parent = asset(2L);
        Location parentLocation = location(10L);
        parent.setLocation(parentLocation);
        Asset child = asset(1L);
        child.setParentAsset(parent);
        when(assetRepository.findById(2L)).thenReturn(Optional.of(parent));

        Asset result = assetService.create(child, user);

        assertSame(parentLocation, result.getLocation());
        verify(assetRepository).findById(2L);
    }

    @Test
    void withParentAndExistingLocation_doesNotOverwriteLocation() {
        Asset parent = asset(2L);
        parent.setLocation(location(30L));
        Location existing = location(20L);
        Asset child = asset(1L);
        child.setParentAsset(parent);
        child.setLocation(existing);

        Asset result = assetService.create(child, user);

        assertSame(existing, result.getLocation());
        verify(assetRepository, never()).findById(any());
    }

    @Test
    void withoutParent_leavesLocationEmpty() {
        Asset result = assetService.create(asset(1L), user);

        assertNull(result.getLocation());
        verify(assetRepository, never()).findById(any());
    }

    @Test
    void withParentNotFoundInRepository_throwsNotFound() {
        reset(assetRepository);
        Asset child = asset(1L);
        child.setParentAsset(asset(2L));
        when(assetRepository.findById(2L)).thenReturn(Optional.empty());

        CustomException ex = assertThrows(CustomException.class, () -> assetService.create(child, user));

        assertEquals(HttpStatus.NOT_FOUND, ex.getHttpStatus());
        verify(assetRepository, never()).saveAndFlush(any());
    }
}
