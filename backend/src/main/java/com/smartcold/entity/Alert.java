package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "alerts")
@Getter
@Setter
@DynamicUpdate   // writes only changed columns, so two changes at the same moment do not undo each other
public class Alert {

    public enum Type {
        HIGH_TEMPERATURE, LOW_TEMPERATURE, ABNORMAL_HUMIDITY, DOOR_OPEN, POWER_FAILURE,
        COOLING_FAILURE, SENSOR_FAILURE, DEVICE_OFFLINE, SHIPMENT_VIOLATION,
        HIGH_SPOILAGE_RISK, MAINTENANCE
    }

    public enum Severity { INFO, WARNING, CRITICAL }

    public enum Status { OPEN, RESOLVED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Type alertType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Severity severity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Status status = Status.OPEN;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "storage_unit_id")
    private StorageUnit storageUnit;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shipment_id")
    private Shipment shipment;

    private String description;
    private String recommendedAction;
    private BigDecimal triggerValue;
    private BigDecimal limitValue;
    private Instant openedAt;
    private Instant lastSeenAt;
    private Instant resolvedAt;
    private Long resolvedByUserId;
    private Instant emailSentAt;
}
