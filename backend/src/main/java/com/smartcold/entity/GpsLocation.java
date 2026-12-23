package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "gps_locations")
@Getter
@Setter
public class GpsLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String messageId;
    private Long sensorId;
    private Long storageUnitId;
    private Long shipmentId;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private BigDecimal speedKmph;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ReadingSource source;

    private Instant recordedAt;
}
