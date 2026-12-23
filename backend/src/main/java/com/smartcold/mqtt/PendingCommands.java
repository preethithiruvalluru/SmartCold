package com.smartcold.mqtt;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import com.smartcold.dto.MqttDtos.CommandResultMessage;
import org.springframework.stereotype.Component;

/** Remembers which user asked for what, until the device answers. */
@Component
public class PendingCommands {

    private record Pending(String deviceUid, Long userId, Instant sentAt,
                           CompletableFuture<CommandResultMessage> answer) {
    }

    private final Map<String, Pending> commands = new ConcurrentHashMap<>();

    public CompletableFuture<CommandResultMessage> add(String requestId, String deviceUid, Long userId) {
        commands.values().removeIf(p -> p.sentAt().isBefore(Instant.now().minusSeconds(600)));
        CompletableFuture<CommandResultMessage> answer = new CompletableFuture<>();
        commands.put(requestId, new Pending(deviceUid, userId, Instant.now(), answer));
        return answer;
    }

    public void answered(String deviceUid, CommandResultMessage result) {
        Pending pending = commands.get(result.requestId());
        if (pending != null && pending.deviceUid().equals(deviceUid)) {
            pending.answer().complete(result);
        }
    }

    /** The user behind a request, or null when it is not known. */
    public Long userOf(String deviceUid, String requestId) {
        Pending pending = requestId == null ? null : commands.get(requestId);
        return pending != null && pending.deviceUid().equals(deviceUid) ? pending.userId() : null;
    }
}
