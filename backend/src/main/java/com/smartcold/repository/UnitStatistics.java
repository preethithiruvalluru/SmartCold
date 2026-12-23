package com.smartcold.repository;

import java.math.BigDecimal;

/** Temperature numbers of one unit in a period. Lowest, highest and average are empty without readings. */
public interface UnitStatistics {

    long getReadings();

    BigDecimal getLowest();

    BigDecimal getHighest();

    Double getAverage();

    Long getOutside();
}
