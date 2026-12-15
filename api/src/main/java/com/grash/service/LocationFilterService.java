package com.grash.service;

import com.grash.advancedsearch.FilterField;
import com.grash.advancedsearch.SearchCriteria;
import com.grash.model.Location;
import com.grash.repository.LocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Shared "this location or any location under it" lookup, used by search filters and workflow conditions.
 */
@Service
@RequiredArgsConstructor
public class LocationFilterService {
    private static final String LOCATION_FIELD = "location";
    private static final String EQUAL_OPERATION = "eq";
    private static final String IN_OPERATION = "in";

    private final LocationRepository locationRepository;

    /**
     * The given locations plus all their descendants, restricted to the company. Ids of other companies'
     * locations are dropped.
     */
    public List<Long> findSubtreeIds(Collection<Long> locationIds, Long companyId) {
        if (locationIds == null || locationIds.isEmpty() || companyId == null) return Collections.emptyList();
        List<Long> ids = locationRepository.findSubtreeIds(locationIds, companyId);
        return ids == null ? Collections.emptyList() : ids;
    }

    public boolean isSameOrDescendant(Location location, Location ancestor, Long companyId) {
        if (location == null || location.getId() == null || ancestor == null || ancestor.getId() == null)
            return false;
        if (location.getId().equals(ancestor.getId())) return true;
        return findSubtreeIds(Collections.singletonList(ancestor.getId()), companyId).contains(location.getId());
    }

    /**
     * Rewrites {@code location eq|in} filters so they also match descendant locations.
     */
    public void expandLocationFilters(SearchCriteria searchCriteria, Long companyId) {
        if (searchCriteria == null || searchCriteria.getFilterFields() == null) return;
        for (FilterField filterField : searchCriteria.getFilterFields()) {
            if (!LOCATION_FIELD.equals(filterField.getField())) continue;
            if (!EQUAL_OPERATION.equals(filterField.getOperation()) && !IN_OPERATION.equals(filterField.getOperation()))
                continue;
            Collection<Long> subtreeIds = findSubtreeIds(extractLocationIds(filterField), companyId);
            if (subtreeIds.isEmpty()) continue;
            filterField.setOperation(IN_OPERATION);
            filterField.setValue("");
            filterField.setValues(new ArrayList<>(subtreeIds));
        }
    }

    private Collection<Long> extractLocationIds(FilterField filterField) {
        Set<Long> ids = new LinkedHashSet<>();
        if (IN_OPERATION.equals(filterField.getOperation()) && filterField.getValues() != null) {
            filterField.getValues().forEach(value -> addLocationId(ids, value));
        } else {
            addLocationId(ids, filterField.getValue());
        }
        return ids;
    }

    private void addLocationId(Set<Long> ids, Object value) {
        if (value instanceof Number number) {
            ids.add(number.longValue());
        } else if (value instanceof Map<?, ?> map) {
            addLocationId(ids, map.get("id"));
        } else if (value instanceof String stringValue && !stringValue.isBlank()) {
            try {
                ids.add(Long.parseLong(stringValue.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
