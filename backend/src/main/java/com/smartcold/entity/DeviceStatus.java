package com.smartcold.entity;

import java.time.Instant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "device_status")
@Getter
@Setter
@DynamicUpdate   // writes only changed columns, so two changes at the same moment do not undo each other
public class DeviceStatus {

    public enum Connectivity { ONLINE, OFFLINE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long deviceId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private Connectivity connectivity = Connectivity.OFFLINE;

    private Instant lastSeenAt;
    private Boolean mainsPower;
    private Boolean sensorOk;
    private Boolean doorOpen;
    private Boolean coolingOn;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ControlMode controlMode;

    private Integer appliedConfigVersion;
}
