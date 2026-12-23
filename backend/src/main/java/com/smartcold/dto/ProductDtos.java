package com.smartcold.dto;

import java.math.BigDecimal;

import com.smartcold.entity.Product;
import jakarta.validation.constraints.*;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull Product.Category category,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal minTempC,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal maxTempC,
            @NotNull @Digits(integer = 3, fraction = 2) BigDecimal targetTempC,
            @NotNull @DecimalMin("0") @Digits(integer = 2, fraction = 2) BigDecimal warningMarginC,
            @DecimalMin("0") @DecimalMax("100") BigDecimal minHumidityPct,
            @DecimalMin("0") @DecimalMax("100") BigDecimal maxHumidityPct,
            @NotBlank(message = "say where these limits come from") @Size(max = 500) String limitSource,
            Boolean active) {
    }

    public record ProductResponse(Long id, String name, Product.Category category, BigDecimal minTempC,
                                  BigDecimal maxTempC, BigDecimal targetTempC, BigDecimal warningMarginC,
                                  BigDecimal minHumidityPct, BigDecimal maxHumidityPct, String limitSource,
                                  boolean active) {
        public static ProductResponse from(Product p) {
            return new ProductResponse(p.getId(), p.getName(), p.getCategory(), p.getMinTempC(), p.getMaxTempC(),
                    p.getTargetTempC(), p.getWarningMarginC(), p.getMinHumidityPct(), p.getMaxHumidityPct(),
                    p.getLimitSource(), p.isActive());
        }
    }
}
