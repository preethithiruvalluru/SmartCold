package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "spoilage_predictions")
@Getter
@Setter
public class SpoilagePrediction {

    public enum RiskLevel { LOW, MEDIUM, HIGH }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id")
    private Shipment shipment;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private RiskLevel riskLevel;

    private BigDecimal riskScore;
    private String explanation;

    @JdbcTypeCode(SqlTypes.JSON)
    private String inputFeatures;

    private String modelVersion;

    @Column(name = "is_demo")
    private boolean demo = true;

    private Instant predictedAt;
}
