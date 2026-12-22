package com.grash.dto.analytics.workOrders;

import java.util.Arrays;
import java.util.Date;

/**
 * What one work order cost, read without loading the work order and everything it references.
 */
public interface WOCosts {
    Long getAssetId();

    Date getCompletedOn();

    Long getLaborTime();

    Long getLaborCost();

    // one entry per line: SQL's SUM accumulates rounding errors that DoubleStream.sum compensates for
    Double[] getPartCosts();

    Double[] getAdditionalCosts();

    default double getPartCost() {
        return Arrays.stream(getPartCosts()).mapToDouble(Double::doubleValue).sum();
    }

    default double getAdditionalCost() {
        return Arrays.stream(getAdditionalCosts()).mapToDouble(Double::doubleValue).sum();
    }
}
