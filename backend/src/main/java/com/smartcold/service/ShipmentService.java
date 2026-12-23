package com.smartcold.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import com.smartcold.dto.ReadingDtos.PredictionResponse;
import com.smartcold.dto.ShipmentDtos.*;
import com.smartcold.entity.*;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.AlertRepository;
import com.smartcold.repository.GpsLocationRepository;
import com.smartcold.repository.ProductRepository;
import com.smartcold.repository.ShipmentRepository;
import com.smartcold.repository.SpoilagePredictionRepository;
import com.smartcold.repository.StorageUnitRepository;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Shipments and their life cycle: PLANNED, then IN_TRANSIT or IN_STORAGE, then DELIVERED or CANCELLED. */
@Service
@RequiredArgsConstructor
@Transactional
public class ShipmentService {

    private final ShipmentRepository shipments;
    private final ProductRepository products;
    private final StorageUnitRepository units;
    private final SpoilagePredictionRepository predictions;
    private final GpsLocationRepository gpsLocations;
    private final AlertRepository alerts;
    private final AccessService access;

    @Transactional(readOnly = true)
    public List<ShipmentResponse> list(Shipment.Status status) {
        return access.shipments().stream()
                .filter(s -> status == null || s.getStatus() == status)
                .sorted(Comparator.comparing(Shipment::getId))
                .map(ShipmentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ShipmentResponse get(Long id) {
        return ShipmentResponse.from(access.requireShipment(id));
    }

    @Transactional(readOnly = true)
    public List<ShipmentLocation> locations() {
        return access.shipments().stream()
                .filter(s -> s.getStatus().isActive())
                .sorted(Comparator.comparing(Shipment::getId))
                .map(this::toLocation).toList();
    }

    /** Warehouse Managers can add shipments only to units assigned to them. */
    public ShipmentResponse create(ShipmentRequest request) {
        if (shipments.existsByShipmentCodeIgnoreCase(request.shipmentCode().trim())) {
            throw ApiException.conflict("A shipment with this code already exists");
        }
        access.requireUnit(request.storageUnitId());
        Shipment shipment = new Shipment();
        apply(shipment, request);
        return ShipmentResponse.from(shipments.save(shipment));
    }

    public ShipmentResponse update(Long id, ShipmentRequest request) {
        Shipment shipment = access.requireShipment(id);
        access.requireUnit(request.storageUnitId());
        if (shipment.getStatus() != Shipment.Status.PLANNED) {
            boolean movedOrChanged = !shipment.getProduct().getId().equals(request.productId())
                    || !shipment.getStorageUnit().getId().equals(request.storageUnitId());
            if (movedOrChanged) {
                throw ApiException.conflict("The product and unit cannot change after a shipment has started");
            }
        }
        apply(shipment, request);
        return ShipmentResponse.from(shipment);
    }

    public ShipmentResponse changeStatus(Long id, Shipment.Status next) {
        Shipment shipment = access.requireShipment(id);
        Shipment.Status current = shipment.getStatus();
        if (current == next) {
            return ShipmentResponse.from(shipment);
        }
        if (current.isFinished()) {
            throw ApiException.conflict("This shipment is already " + current + " and cannot change");
        }
        if (next == Shipment.Status.PLANNED) {
            throw ApiException.conflict("A started shipment cannot go back to PLANNED");
        }
        if (next == Shipment.Status.DELIVERED && !current.isActive()) {
            throw ApiException.conflict("A shipment must be started before it can be delivered");
        }
        if (next.isActive() && !current.isActive()) {
            checkCanStart(shipment);
            shipment.setStartedAt(Instant.now());
        }
        if (next.isFinished()) {
            shipment.setEndedAt(Instant.now());
        }
        shipment.setStatus(next);
        return ShipmentResponse.from(shipment);
    }

    /** The newest 50. */
    @Transactional(readOnly = true)
    public List<PredictionResponse> predictions(Long id) {
        access.requireShipment(id);
        return predictions.findByShipmentIdOrderByPredictedAtDesc(id, Limit.of(50)).stream().map(PredictionResponse::from).toList();
    }

    /** A unit holds one active shipment, and its thermostat must suit the product. */
    private void checkCanStart(Shipment shipment) {
        StorageUnit unit = shipment.getStorageUnit();
        Product product = shipment.getProduct();
        if (!unit.isActive() || !product.isActive()) {
            throw ApiException.conflict("The storage unit or product is switched off");
        }
        shipments.findFirstByStorageUnitIdAndStatusIn(unit.getId(),
                        List.of(Shipment.Status.IN_TRANSIT, Shipment.Status.IN_STORAGE))
                .ifPresent(other -> {
                    throw ApiException.conflict("Unit " + unit.getCode() + " is already holding "
                            + other.getShipmentCode());
                });
        if (unit.getCoolOffTempC().compareTo(product.getMinTempC()) < 0
                || unit.getCoolOnTempC().compareTo(product.getMaxTempC()) > 0) {
            throw ApiException.conflict("Unit " + unit.getCode() + " cools between "
                    + LimitRules.celsius(unit.getCoolOffTempC()) + " and " + LimitRules.celsius(unit.getCoolOnTempC())
                    + ", which does not suit " + product.getName() + " (" + LimitRules.celsius(product.getMinTempC())
                    + " to " + LimitRules.celsius(product.getMaxTempC()) + "). Change the unit settings first.");
        }
    }

    private ShipmentLocation toLocation(Shipment s) {
        GpsLocation last = gpsLocations.findFirstByShipmentIdOrderByRecordedAtDesc(s.getId()).orElse(null);
        boolean violation = alerts.findByStatusAndShipmentId(Alert.Status.OPEN, s.getId()).stream()
                .anyMatch(a -> a.getAlertType() == Alert.Type.SHIPMENT_VIOLATION
                        || a.getAlertType() == Alert.Type.HIGH_TEMPERATURE
                        || a.getAlertType() == Alert.Type.LOW_TEMPERATURE);
        return new ShipmentLocation(s.getId(), s.getShipmentCode(), s.getProduct().getName(), s.getStatus(),
                s.getStorageUnit().getId(), s.getStorageUnit().getCode(), s.getOrigin(), s.getDestination(),
                s.getDestinationLat(), s.getDestinationLng(),
                last == null ? null : last.getLatitude(), last == null ? null : last.getLongitude(),
                last == null ? null : last.getSpeedKmph(), last == null ? null : last.getRecordedAt(),
                last == null ? null : last.getSource(), violation);
    }

    private void apply(Shipment shipment, ShipmentRequest r) {
        shipment.setShipmentCode(r.shipmentCode().trim());
        shipment.setProduct(products.findById(r.productId())
                .orElseThrow(() -> ApiException.badRequest("The product does not exist")));
        shipment.setStorageUnit(units.findById(r.storageUnitId())
                .orElseThrow(() -> ApiException.badRequest("The storage unit does not exist")));
        shipment.setQuantity(r.quantity());
        shipment.setQuantityUnit(r.quantityUnit());
        shipment.setOrigin(r.origin());
        shipment.setDestination(r.destination());
        shipment.setDestinationLat(r.destinationLat());
        shipment.setDestinationLng(r.destinationLng());
        shipment.setExpectedEndAt(r.expectedEndAt());
    }
}
