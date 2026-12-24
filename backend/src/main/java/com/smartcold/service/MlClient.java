package com.smartcold.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import com.smartcold.config.SmartColdProperties;
import com.smartcold.dto.MlDtos.MlAnswer;
import com.smartcold.dto.MlDtos.MlRequest;
import com.smartcold.exception.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Talks to the Python prediction service. */
@Component
@Slf4j
public class MlClient {

    private static final String NOT_RUNNING =
            "The prediction service does not answer. Online it may be starting: try again in a minute. "
            + "On your own computer, check that ml-model\\run_ml.cmd is running.";

    private final RestClient http;
    private volatile String state = "UNKNOWN";

    public MlClient(SmartColdProperties properties) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(properties.ml().timeoutSeconds()));
        RestClient.Builder builder = RestClient.builder().baseUrl(properties.ml().url()).requestFactory(factory);
        String key = properties.ml().key();
        if (key != null && !key.isBlank()) {
            builder.defaultHeader("X-SmartCold-Key", key);
        }
        this.http = builder.build();
    }

    /** UP, DOWN, or UNKNOWN before the first request. */
    public String state() {
        return state;
    }

    public MlAnswer predict(MlRequest request) {
        return call(() -> http.post().uri("/predict").contentType(MediaType.APPLICATION_JSON).body(request)
                .retrieve().body(MlAnswer.class));
    }

    /** How the model was tested. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> modelInfo() {
        return call(() -> (Map<String, Object>) http.get().uri("/model").retrieve().body(Map.class));
    }

    private <T> T call(java.util.function.Supplier<T> request) {
        try {
            T answer = request.get();
            if (answer == null) {
                throw new RestClientException("empty answer");
            }
            state = "UP";
            return answer;
        } catch (RestClientException | IllegalArgumentException e) { // the second one: the address in the settings is wrong
            if (!"DOWN".equals(state)) {
                log.warn("Prediction service: {}", String.valueOf(e.getMessage()).lines().findFirst().orElse(""));
            }
            state = "DOWN";
            throw ApiException.unavailable(NOT_RUNNING);
        }
    }
}
