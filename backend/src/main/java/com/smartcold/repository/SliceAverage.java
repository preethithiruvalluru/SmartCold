package com.smartcold.repository;

import java.math.BigDecimal;

/** The average value of one short time slice. */
public interface SliceAverage {

    Long getStartSecond();

    BigDecimal getAverage();
}
