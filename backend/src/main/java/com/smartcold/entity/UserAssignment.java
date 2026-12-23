package com.smartcold.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Links a manager to a storage unit OR a shipment. */
@Entity
@Table(name = "user_assignments")
@Getter
@Setter
public class UserAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private Long storageUnitId;
    private Long shipmentId;
}
