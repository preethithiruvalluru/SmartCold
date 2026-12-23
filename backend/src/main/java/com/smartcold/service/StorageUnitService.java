package com.smartcold.service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.smartcold.dto.UnitDtos.*;
import com.smartcold.entity.ControlMode;
import com.smartcold.entity.StorageUnit;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.StorageUnitRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Storage units and their temperature control settings. */
@Service
@RequiredArgsConstructor
@Transactional
public class StorageUnitService {

    private final StorageUnitRepository units;
    private final UnitStatusService unitStatus;
    private final AccessService access;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public List<UnitStatus> list() {
        Set<Long> allowed = access.unitIds();
        return units.findAllById(allowed).stream().sorted(Comparator.comparing(StorageUnit::getId))
                .map(unitStatus::statusOf).toList();
    }

    @Transactional(readOnly = true)
    public UnitStatus get(Long id) {
        return unitStatus.statusOf(access.requireUnit(id));
    }

    public UnitResponse create(UnitRequest request) {
        if (units.existsByCodeIgnoreCase(request.code().trim())) {
            throw ApiException.conflict("A storage unit with this code already exists");
        }
        StorageUnit unit = new StorageUnit();
        apply(unit, request);
        return UnitResponse.from(units.save(unit));
    }

    /** Changes the settings. The device receives them over MQTT and confirms the new version. */
    public UnitResponse update(Long id, UnitRequest request) {
        StorageUnit unit = access.requireUnit(id);
        apply(unit, request);
        unit.setConfigVersion(unit.getConfigVersion() + 1);
        events.publishEvent(new UnitSettingsChanged(id, false));
        return UnitResponse.from(unit);
    }

    public UnitResponse setControlMode(Long id, ControlModeRequest request) {
        StorageUnit unit = access.requireUnit(id);
        if (request.mode() == ControlMode.SAFE) {
            throw ApiException.badRequest("SAFE mode is chosen by the device itself. Use AUTO or MANUAL.");
        }
        if (unit.getControlMode() != request.mode()) {
            unit.setControlMode(request.mode());
            unit.setConfigVersion(unit.getConfigVersion() + 1);
            events.publishEvent(new UnitSettingsChanged(id, false));
        }
        return UnitResponse.from(unit);
    }

    private void apply(StorageUnit unit, UnitRequest r) {
        LimitRules.checkRange(r.minTempC(), r.targetTempC(), r.maxTempC(), r.warningMarginC());
        LimitRules.checkControlBand(r.minTempC(), r.coolOffTempC(), r.targetTempC(), r.coolOnTempC(), r.maxTempC());
        LimitRules.checkHumidity(r.minHumidityPct(), r.maxHumidityPct());
        unit.setCode(r.code().trim());
        unit.setName(r.name().trim());
        unit.setUnitType(r.unitType());
        unit.setLocationText(r.locationText());
        unit.setMinTempC(r.minTempC());
        unit.setMaxTempC(r.maxTempC());
        unit.setTargetTempC(r.targetTempC());
        unit.setCoolOnTempC(r.coolOnTempC());
        unit.setCoolOffTempC(r.coolOffTempC());
        unit.setWarningMarginC(r.warningMarginC());
        unit.setMinHumidityPct(r.minHumidityPct());
        unit.setMaxHumidityPct(r.maxHumidityPct());
        unit.setMinOnSeconds(r.minOnSeconds());
        unit.setMinOffSeconds(r.minOffSeconds());
        unit.setRecoveryTimeoutSeconds(r.recoveryTimeoutSeconds());
        unit.setDoorOpenAlertSeconds(r.doorOpenAlertSeconds());
        unit.setActive(r.active() == null || r.active());
    }
}
