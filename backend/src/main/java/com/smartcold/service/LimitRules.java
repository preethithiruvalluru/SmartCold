package com.smartcold.service;

import java.math.BigDecimal;

import com.smartcold.exception.ApiException;

/** Safety checks for temperature and humidity settings. The database checks them again. */
final class LimitRules {

    private LimitRules() {
    }

    static void checkRange(BigDecimal min, BigDecimal target, BigDecimal max, BigDecimal margin) {
        if (!(less(min, target) && less(target, max))) {
            throw ApiException.badRequest("The target temperature must be between the minimum and the maximum");
        }
        if (!less(margin.multiply(BigDecimal.valueOf(2)), max.subtract(min))) {
            throw ApiException.badRequest("The warning margin is too large for this temperature range");
        }
    }

    /** Cooling must switch ON and OFF inside the allowed range, with a gap between the two. */
    static void checkControlBand(BigDecimal min, BigDecimal coolOff, BigDecimal target, BigDecimal coolOn,
                                 BigDecimal max) {
        if (!(less(min, coolOff) && less(coolOff, coolOn) && less(coolOn, max))) {
            throw ApiException.badRequest("Use: minimum < cooling OFF point < cooling ON point < maximum");
        }
        if (less(target, coolOff) || less(coolOn, target)) {
            throw ApiException.badRequest("The target must lie between the cooling OFF and ON points");
        }
    }

    static void checkHumidity(BigDecimal min, BigDecimal max) {
        if (min != null && max != null && !less(min, max)) {
            throw ApiException.badRequest("Minimum humidity must be below maximum humidity");
        }
    }

    /** 8.00 becomes "8 °C". */
    static String celsius(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString() + " °C";
    }

    private static boolean less(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) < 0;
    }
}
