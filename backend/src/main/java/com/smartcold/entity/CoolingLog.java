package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "cooling_logs")
@Getter
@Setter
public class CoolingLog {

    public enum Action { ON, OFF }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String messageId;
    private Long deviceId;
    private Long storageUnitId;
    private Long shipmentId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Action action;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ControlMode controlMode;

    private String reason;

    @Column(name = "temperature_c")
    private BigDecimal temperatureC;

    private Long requestedByUserId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ReadingSource source;

    private Instant occurredAt;
}
