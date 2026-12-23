package com.smartcold.controller;

import java.util.Map;

import com.smartcold.service.MlClient;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Information about the prediction model. The predictions themselves belong to a shipment. */
@RestController
@RequiredArgsConstructor
public class PredictionController {

    private final MlClient ml;

    /** How the model was trained and tested. */
    @GetMapping("/api/predictions/model")
    public Map<String, Object> model() {
        return ml.modelInfo();
    }
}
