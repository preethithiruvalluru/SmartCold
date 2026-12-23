package com.smartcold.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import com.smartcold.exception.ApiException;
import org.junit.jupiter.api.Test;

class LimitRulesTest {

    @Test
    void acceptsAGoodRangeAndControlBand() {
        assertThatCode(() -> LimitRules.checkRange(c("2"), c("5"), c("8"), c("1"))).doesNotThrowAnyException();
        assertThatCode(() -> LimitRules.checkControlBand(c("2"), c("4.5"), c("5"), c("6.5"), c("8")))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsTargetOutsideTheRange() {
        assertThatThrownBy(() -> LimitRules.checkRange(c("2"), c("9"), c("8"), c("1")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsCoolingPointsWithoutAGap() {
        assertThatThrownBy(() -> LimitRules.checkControlBand(c("2"), c("5"), c("5"), c("5"), c("8")))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsCoolingOnPointAboveTheLimit() {
        assertThatThrownBy(() -> LimitRules.checkControlBand(c("2"), c("4"), c("5"), c("8"), c("8")))
                .isInstanceOf(ApiException.class);
    }

    private static BigDecimal c(String value) {
        return new BigDecimal(value);
    }
}
