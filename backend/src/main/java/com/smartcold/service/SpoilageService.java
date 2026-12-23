package com.smartcold.service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.smartcold.dto.MlDtos.MlAnswer;
import com.smartcold.dto.MlDtos.MlRequest;
import com.smartcold.dto.ReadingDtos.PredictionResponse;
import com.smartcold.entity.Product;
import com.smartcold.entity.Shipment;
import com.smartcold.entity.SpoilagePrediction;
import com.smartcold.exception.ApiException;
import com.smartcold.repository.*;
import com.smartcold.security.AccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks the machine learning model how risky the history of each active shipment is.
 * The backend sends the readings; the Python service calculates the model's input from them.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SpoilageService {

    private static final int MOST_POINTS = 5000;

    private final ShipmentRepository shipments;
    private final TemperatureReadingRepository temperatures;
    private final HumidityReadingRepository humidities;
    private final SpoilagePredictionRepository predictions;
    private final AlertEngine alertEngine;
    private final MlClient ml;
    private final AccessService access;
    private final TransactionTemplate transaction;
    private final JsonMapper json;

    @Scheduled(initialDelayString = "${smartcold.ml.first-check-ms}", fixedDelayString = "${smartcold.ml.check-interval-ms}")
    void checkActiveShipments() {
        for (Shipment shipment : shipments.findByStatusIn(
                List.of(Shipment.Status.IN_TRANSIT, Shipment.Status.IN_STORAGE))) {
            try {
                predict(shipment);
            } catch (ApiException e) {
                if (e.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
                    return;         // the others would fail too. MlClient has written it to the log.
                }
            }
        }
    }

    /** The button "Check now". */
    public PredictionResponse predictNow(Long shipmentId) {
        Shipment shipment = access.requireShipment(shipmentId);
        if (!shipment.getStatus().isActive()) {
            throw ApiException.conflict("Only active shipments are checked");
        }
        return predict(shipments.findWithDetailsById(shipmentId).orElseThrow());
    }

    private PredictionResponse predict(Shipment shipment) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        MlAnswer answer = ml.predict(history(shipment, now));

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("features", answer.features());
        details.put("effects", answer.effects());
        details.put("knownHours", answer.knownHours());

        return transaction.execute(status -> {
            boolean wasHigh = predictions.findFirstByShipmentIdOrderByPredictedAtDesc(shipment.getId())
                    .map(p -> p.getRiskLevel() == SpoilagePrediction.RiskLevel.HIGH).orElse(false);
            SpoilagePrediction prediction = new SpoilagePrediction();
            prediction.setShipment(shipment);
            prediction.setRiskLevel(answer.riskLevel());
            prediction.setRiskScore(answer.riskScore());
            prediction.setExplanation(answer.explanation().substring(0, Math.min(1000, answer.explanation().length())));
            prediction.setInputFeatures(json.writeValueAsString(details));
            prediction.setModelVersion(answer.modelVersion());
            prediction.setDemo(answer.demo());
            prediction.setPredictedAt(now);
            predictions.save(prediction);
            alertEngine.spoilageRisk(prediction, wasHigh, now);
            return PredictionResponse.from(prediction);
        });
    }

    /** One average per minute. Very long shipments get longer slices, so there are never too many points. */
    private MlRequest history(Shipment shipment, Instant now) {
        Instant start = shipment.getStartedAt();
        long seconds = start == null ? 0 : Math.max(1, Duration.between(start, now).getSeconds());
        long slice = Math.max(60, seconds / MOST_POINTS + 1);
        List<List<Number>> temperature = start == null ? List.of()
                : points(temperatures.averages(shipment.getId(), start, slice));
        if (temperature.isEmpty()) {
            throw ApiException.conflict("There are no temperature readings for this shipment yet");
        }
        Product product = shipment.getProduct();
        return new MlRequest(product.getCategory(), product.getMinTempC(), product.getMaxTempC(),
                product.getMinHumidityPct(), product.getMaxHumidityPct(), seconds / 3600.0, slice, temperature,
                points(humidities.averages(shipment.getId(), start, slice)));
    }

    private static List<List<Number>> points(List<SliceAverage> slices) {
        return slices.stream().map(s -> List.<Number>of(s.getStartSecond(), s.getAverage())).toList();
    }
}
