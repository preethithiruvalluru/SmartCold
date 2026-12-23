package com.smartcold.entity;

import java.math.BigDecimal;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "products")
@Getter
@Setter
public class Product {

    public enum Category { VACCINE_MEDICINE, DAIRY, FRUIT_VEGETABLE, FISH_MEAT, FROZEN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Category category;

    @Column(name = "min_temp_c")
    private BigDecimal minTempC;
    @Column(name = "max_temp_c")
    private BigDecimal maxTempC;
    @Column(name = "target_temp_c")
    private BigDecimal targetTempC;
    @Column(name = "warning_margin_c")
    private BigDecimal warningMarginC;

    private BigDecimal minHumidityPct;
    private BigDecimal maxHumidityPct;
    private String limitSource;
    private boolean active = true;
}
