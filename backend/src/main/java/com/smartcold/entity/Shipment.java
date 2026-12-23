package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "shipments")
@Getter
@Setter
public class Shipment {

    public enum Status {
        PLANNED, IN_TRANSIT, IN_STORAGE, DELIVERED, CANCELLED;

        public boolean isActive() {
            return this == IN_TRANSIT || this == IN_STORAGE;
        }

        public boolean isFinished() {
            return this == DELIVERED || this == CANCELLED;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String shipmentCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "storage_unit_id")
    private StorageUnit storageUnit;

    private Integer quantity;
    private String quantityUnit;
    private String origin;
    private String destination;
    private BigDecimal destinationLat;
    private BigDecimal destinationLng;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Status status = Status.PLANNED;

    private Instant startedAt;
    private Instant expectedEndAt;
    private Instant endedAt;
}
