package com.grash.controller.analytics;

import com.grash.dto.DateRange;
import com.grash.dto.analytics.assets.TimeCostByAsset;
import com.grash.dto.analytics.workOrders.IncompleteWOByAsset;
import com.grash.dto.analytics.workOrders.WOCosts;
import com.grash.dto.analytics.workOrders.WOCostsByDate;
import com.grash.model.Asset;
import com.grash.model.OwnUser;
import com.grash.service.AssetService;
import com.grash.service.WorkOrderService;
import com.grash.utils.Helper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CostAndAgeAnalyticsTest {
    private static final long COMPANY_ID = 7L;
    private static final long DAY = 24 * 3600 * 1000L;

    @Mock
    private WorkOrderService workOrderService;
    @Mock
    private AssetService assetService;
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private OwnUser user;
    @InjectMocks
    private AssetAnalyticsController assetAnalyticsController;
    @InjectMocks
    private WOAnalyticsController woAnalyticsController;

    private record Costs(Long getAssetId, Date getCompletedOn, Long getLaborTime, Long getLaborCost,
                         Double[] getPartCosts, Double[] getAdditionalCosts) implements WOCosts {
    }

    @BeforeEach
    void setUp() {
        when(user.canSeeAnalytics()).thenReturn(true);
        when(user.getCompany().getId()).thenReturn(COMPANY_ID);
        lenient().when(assetService.findByCompanyAndBefore(any(), any())).thenReturn(List.of(asset(1L), asset(2L)));
    }

    private static Asset asset(long id) {
        Asset asset = new Asset();
        asset.setId(id);
        asset.setName("Asset " + id);
        return asset;
    }

    private static DateRange range(LocalDate start, LocalDate end) {
        DateRange dateRange = new DateRange();
        dateRange.setStart(Helper.localDateToDate(start));
        dateRange.setEnd(Helper.localDateToDate(end));
        return dateRange;
    }

    private static final DateRange JUNE = range(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 3));

    @Test
    void timeCostSumsWorkOrdersPerAssetAndKeepsAssetsWithoutAny() {
        when(workOrderService.findCompleteAssetWOCostsByCreatedAt(COMPANY_ID, JUNE.getStart(), JUNE.getEnd()))
                .thenReturn(List.of(
                        new Costs(1L, null, 60L, 5L, new Double[]{0.1, 0.2, 0.3}, new Double[]{}),
                        new Costs(1L, null, 40L, 2L, new Double[]{}, new Double[]{1.0})));
        when(user.getCompany().getCompanySettings().getGeneralPreferences().isLaborCostInTotalCost()).thenReturn(true);

        List<TimeCostByAsset> result = List.copyOf(assetAnalyticsController.getTimeCostByAsset(user, JUNE).getBody());

        assertEquals(List.of(1L, 2L), result.stream().map(TimeCostByAsset::getId).toList());
        assertEquals(100, result.get(0).getTime());
        assertEquals(8.6, result.get(0).getCost());
        assertEquals(0, result.get(1).getTime());
        assertEquals(0, result.get(1).getCost());
    }

    @Test
    void incompleteAgeFloorsEachWorkOrderAndKeepsAssetsWithoutAny() {
        Date now = new Date();
        Date almostTwoDaysAgo = new Date(now.getTime() - 2 * DAY + DAY / 10);
        when(workOrderService.findIncompleteAssetWOCreationDates(COMPANY_ID, JUNE.getStart(), JUNE.getEnd()))
                .thenReturn(List.of(new Object[]{1L, almostTwoDaysAgo}, new Object[]{1L, almostTwoDaysAgo}));

        List<IncompleteWOByAsset> result =
                List.copyOf(woAnalyticsController.getIncompleteByAsset(user, JUNE).getBody());

        assertEquals(List.of(2, 0), result.stream().map(IncompleteWOByAsset::getCount).toList());
        assertEquals(List.of(1L, 0L), result.stream().map(IncompleteWOByAsset::getAverageAge).toList());
    }

    @Test
    void costsByDateCountsACompletionOnASegmentBoundaryInBothSegments() {
        Date boundary = Helper.localDateToDate(LocalDate.of(2026, 6, 2));
        when(workOrderService.findCompleteWOCostsByCompletedOn(COMPANY_ID, JUNE.getStart(), JUNE.getEnd()))
                .thenReturn(List.of(new Costs(null, boundary, 0L, 3L, new Double[]{2.5}, new Double[]{4.0})));

        List<WOCostsByDate> result = woAnalyticsController.getCompleteCostsByDate(user, JUNE).getBody();

        assertEquals(List.of(3.0, 3.0, 0.0), result.stream().map(WOCostsByDate::getLaborCost).toList());
        assertEquals(List.of(2.5, 2.5, 0.0), result.stream().map(WOCostsByDate::getPartCost).toList());
        assertEquals(List.of(4.0, 4.0, 0.0), result.stream().map(WOCostsByDate::getAdditionalCost).toList());
    }
}
