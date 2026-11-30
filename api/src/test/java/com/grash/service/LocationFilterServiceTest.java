package com.grash.service;

import com.grash.advancedsearch.FilterField;
import com.grash.advancedsearch.SearchCriteria;
import com.grash.model.Location;
import com.grash.repository.LocationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocationFilterServiceTest {
    private static final Long COMPANY_ID = 7L;

    @InjectMocks
    private LocationFilterService locationFilterService;

    @Mock
    private LocationRepository locationRepository;

    private SearchCriteria searchCriteria;

    @BeforeEach
    void setUp() {
        searchCriteria = new SearchCriteria();
        searchCriteria.setFilterFields(new ArrayList<>());
    }

    @Test
    void expandLocationFilters_eqFilter_includesDescendantLocations() {
        FilterField filterField = FilterField.builder()
                .field("location")
                .operation("eq")
                .value(1L)
                .build();
        searchCriteria.getFilterFields().add(filterField);
        when(locationRepository.findSubtreeIds(any(), eq(COMPANY_ID))).thenReturn(Arrays.asList(1L, 2L, 3L));

        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        assertEquals("in", filterField.getOperation());
        assertEquals(Arrays.asList(1L, 2L, 3L), filterField.getValues());
    }

    @Test
    void expandLocationFilters_inFilter_includesDescendantsOfEverySelectedLocation() {
        FilterField filterField = FilterField.builder()
                .field("location")
                .operation("in")
                .value("")
                .values(new ArrayList<>(Arrays.asList(1L, 4L)))
                .build();
        searchCriteria.getFilterFields().add(filterField);
        when(locationRepository.findSubtreeIds(any(), eq(COMPANY_ID))).thenReturn(Arrays.asList(1L, 2L, 3L, 4L, 5L));

        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        assertEquals("in", filterField.getOperation());
        assertEquals(Arrays.asList(1L, 2L, 3L, 4L, 5L), filterField.getValues());
    }

    @Test
    void expandLocationFilters_nonLocationFilter_isUntouched() {
        FilterField filterField = FilterField.builder()
                .field("asset")
                .operation("in")
                .values(new ArrayList<>(Collections.singletonList(1L)))
                .build();
        searchCriteria.getFilterFields().add(filterField);

        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        assertEquals("in", filterField.getOperation());
        assertEquals(Collections.singletonList(1L), filterField.getValues());
        verify(locationRepository, never()).findSubtreeIds(any(), any());
    }

    @Test
    void expandLocationFilters_unsupportedOperation_isUntouched() {
        FilterField filterField = FilterField.builder()
                .field("location")
                .operation("ne")
                .value(1L)
                .build();
        searchCriteria.getFilterFields().add(filterField);

        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        assertEquals("ne", filterField.getOperation());
        assertEquals(1L, filterField.getValue());
        verify(locationRepository, never()).findSubtreeIds(any(), any());
    }

    @Test
    void expandLocationFilters_emptySubtree_keepsFilterUnchanged() {
        FilterField filterField = FilterField.builder()
                .field("location")
                .operation("eq")
                .value(1L)
                .build();
        searchCriteria.getFilterFields().add(filterField);
        when(locationRepository.findSubtreeIds(any(), eq(COMPANY_ID))).thenReturn(Collections.emptyList());

        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        assertEquals("eq", filterField.getOperation());
        assertEquals(1L, filterField.getValue());
    }

    @Test
    void expandLocationFilters_nullSearchCriteria_doesNothing() {
        locationFilterService.expandLocationFilters(null, COMPANY_ID);

        verify(locationRepository, never()).findSubtreeIds(any(), any());
    }

    @Test
    void expandLocationFilters_noFilters_doesNothing() {
        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        verify(locationRepository, never()).findSubtreeIds(any(), any());
    }

    @Test
    void expandLocationFilters_queriesTheCallersCompanyOnly() {
        FilterField filterField = FilterField.builder()
                .field("location")
                .operation("in")
                .value("")
                .values(new ArrayList<>(Arrays.asList(Map.of("id", 1), "4")))
                .build();
        searchCriteria.getFilterFields().add(filterField);
        when(locationRepository.findSubtreeIds(any(), eq(COMPANY_ID))).thenReturn(List.of(1L, 4L));

        locationFilterService.expandLocationFilters(searchCriteria, COMPANY_ID);

        verify(locationRepository).findSubtreeIds(eq(new java.util.LinkedHashSet<>(List.of(1L, 4L))), eq(COMPANY_ID));
    }

    @Test
    void isSameOrDescendant_sameLocation_skipsTheQuery() {
        assertTrue(locationFilterService.isSameOrDescendant(location(3L), location(3L), COMPANY_ID));
        verify(locationRepository, never()).findSubtreeIds(any(), any());
    }

    @Test
    void isSameOrDescendant_usesTheCompanyScopedSubtree() {
        when(locationRepository.findSubtreeIds(List.of(1L), COMPANY_ID)).thenReturn(List.of(1L, 2L, 3L));

        assertTrue(locationFilterService.isSameOrDescendant(location(3L), location(1L), COMPANY_ID));
        assertFalse(locationFilterService.isSameOrDescendant(location(4L), location(1L), COMPANY_ID));
    }

    @Test
    void isSameOrDescendant_missingLocation_isFalse() {
        assertFalse(locationFilterService.isSameOrDescendant(null, location(1L), COMPANY_ID));
        assertFalse(locationFilterService.isSameOrDescendant(location(1L), null, COMPANY_ID));
    }

    private Location location(Long id) {
        Location location = new Location();
        location.setId(id);
        return location;
    }
}
