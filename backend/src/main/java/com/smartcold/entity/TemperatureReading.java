package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "temperature_readings")
@Getter
@Setter
public class TemperatureReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String messageId;
    private Long sensorId;
    private Long storageUnitId;
    private Long shipmentId;

    @Column(name = "temperature_c")
    private BigDecimal temperatureC;

    private boolean coolingOn;
    private boolean doorOpen;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ReadingSource source;

    private Instant recordedAt;
}
