package com.smartcold.entity;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A cold room, truck container or box, with the settings currently in force on its device. */
@Entity
@Table(name = "storage_units")
@Getter
@Setter
@DynamicUpdate   // writes only changed columns, so two changes at the same moment do not undo each other
public class StorageUnit {

    public enum Type { COLD_ROOM, VEHICLE, BOX }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String code;
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Type unitType;

    private String locationText;

    @Column(name = "min_temp_c")
    private BigDecimal minTempC;
    @Column(name = "max_temp_c")
    private BigDecimal maxTempC;
    @Column(name = "target_temp_c")
    private BigDecimal targetTempC;
    @Column(name = "cool_on_temp_c")
    private BigDecimal coolOnTempC;
    @Column(name = "cool_off_temp_c")
    private BigDecimal coolOffTempC;
    @Column(name = "warning_margin_c")
    private BigDecimal warningMarginC;

    private BigDecimal minHumidityPct;
    private BigDecimal maxHumidityPct;
    private int minOnSeconds = 60;
    private int minOffSeconds = 180;
    private int recoveryTimeoutSeconds = 600;
    private int doorOpenAlertSeconds = 120;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ControlMode controlMode = ControlMode.AUTO;

    /** Goes up on every settings change, so we can see whether the device has applied it. */
    private int configVersion = 1;
    private boolean active = true;

    /** MySQL changes it whenever the settings change. */
    @Column(insertable = false, updatable = false)
    private Instant updatedAt;
}
