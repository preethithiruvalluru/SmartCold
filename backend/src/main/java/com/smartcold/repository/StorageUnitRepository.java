package com.smartcold.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StorageUnitRepository extends JpaRepository<StorageUnit, Long> {

    boolean existsByCodeIgnoreCase(String code);

    /** Changes the mode only if nobody changed the settings in the meantime. Returns 1 if it was changed. */
    @Modifying
    @Query("""
            update StorageUnit u set u.controlMode = :mode, u.configVersion = u.configVersion + 1
            where u.id = :id and u.configVersion = :version and u.controlMode <> :mode
            """)
    int followDeviceMode(@Param("id") Long id, @Param("version") int version, @Param("mode") ControlMode mode);
}
