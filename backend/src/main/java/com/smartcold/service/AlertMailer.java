package com.smartcold.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import com.smartcold.config.SmartColdProperties;
import com.smartcold.entity.*;
import com.smartcold.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends one email for each new alert to the people who look after that unit.
 * New alerts of the same unit are put into one email.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AlertMailer {

    /** Endings reserved for examples. Mail to them can never arrive. */
    private static final List<String> NOT_REAL = List.of(".example", ".test", ".invalid", ".localhost",
            "@example.com", "@example.org", "@example.net");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH);

    private final AlertRepository alerts;
    private final UserRepository users;
    private final UserAssignmentRepository assignments;
    private final ShipmentRepository shipments;
    private final DeviceRepository devices;
    private final JavaMailSender mail;
    private final SmartColdProperties properties;

    @Value("${spring.mail.username}")
    private String from;
    @Value("${spring.mail.password}")
    private String password;
    @Value("${smartcold.report.zone}")
    private ZoneId zone;

    private Long lastOldAlert;
    private Instant waitUntil = Instant.MIN;
    private boolean startLogged;

    @Scheduled(initialDelay = 5000, fixedDelayString = "${smartcold.mail.check-interval-ms}")
    void sendNewAlerts() {
        if (from.isBlank() || password.isBlank()) {
            if (!startLogged) {
                log.info("Alert emails are off. documentation/phase5-iot.md explains how to switch them on.");
                startLogged = true;
            }
            return;
        }
        if (lastOldAlert == null) {
            lastOldAlert = alerts.lastIdBefore(Instant.now().minus(Duration.ofHours(1)));   // not for old alerts
        }
        if (Instant.now().isBefore(waitUntil)) {
            return;
        }
        Instant repeatAfter = Instant.now().minus(Duration.ofMinutes(properties.mail().repeatAfterMinutes()));
        Map<Long, List<Alert>> byUnit = alerts.findByStatusAndEmailSentAtIsNullAndIdGreaterThanAndSeverityInOrderById(
                        Alert.Status.OPEN, lastOldAlert, List.of(Alert.Severity.WARNING, Alert.Severity.CRITICAL))
                .stream()
                .filter(a -> !alerts.existsByAlertTypeAndStorageUnitIdAndEmailSentAtAfter(
                        a.getAlertType(), a.getStorageUnit().getId(), repeatAfter))
                .collect(Collectors.groupingBy(a -> a.getStorageUnit().getId(), LinkedHashMap::new,
                        Collectors.toList()));
        for (List<Alert> group : byUnit.values()) {
            if (!send(group)) {
                return;
            }
        }
    }

    private boolean send(List<Alert> group) {
        StorageUnit unit = group.getFirst().getStorageUnit();
        Set<String> people = recipients(unit.getId());
        if (people.isEmpty()) {
            log.warn("Nobody to mail for {}. Users with a real address or SMARTCOLD_ALERT_EMAILS are needed.",
                    unit.getCode());
            waitUntil = Instant.now().plusSeconds(300);
            return false;
        }
        boolean simulated = devices.findByStorageUnitId(unit.getId())
                .map(d -> d.getSourceType() != ReadingSource.HARDWARE).orElse(true);
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(from);
        message.setBcc(people.toArray(String[]::new));      // people do not see each other's address
        message.setSubject(subject(unit, group));
        message.setText(text(unit, group, simulated, zone, properties.mail().websiteUrl()));
        try {
            mail.send(message);
        } catch (MailException e) {
            log.warn("The alert email could not be sent. Trying again in 1 minute. {}",
                    String.valueOf(e.getMessage()).lines().findFirst().orElse(""));
            waitUntil = Instant.now().plusSeconds(60);
            return false;
        }
        alerts.markEmailed(group.stream().map(Alert::getId).toList(), Instant.now());
        log.info("Sent an alert email about {} to {} people", unit.getCode(), people.size());
        return true;
    }

    /** Admins, and managers of this unit or of a shipment that is in it now. */
    private Set<String> recipients(Long unitId) {
        Set<Long> shipmentIds = shipments.findFirstByStorageUnitIdAndStatusIn(unitId,
                        List.of(Shipment.Status.IN_TRANSIT, Shipment.Status.IN_STORAGE))
                .map(s -> Set.of(s.getId())).orElse(Set.of());
        Set<Long> managers = assignments.findAll().stream()
                .filter(a -> unitId.equals(a.getStorageUnitId())
                        || a.getShipmentId() != null && shipmentIds.contains(a.getShipmentId()))
                .map(UserAssignment::getUserId).collect(Collectors.toSet());
        Set<String> found = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        users.findAll().stream()
                .filter(u -> u.getStatus() == User.Status.ACTIVE)
                .filter(u -> u.getRole() == User.Role.ADMIN || managers.contains(u.getId()))
                .map(User::getEmail).filter(AlertMailer::canReceive).forEach(found::add);
        properties.mail().extraRecipients().stream().map(String::trim).filter(AlertMailer::canReceive)
                .forEach(found::add);
        return found;
    }

    static boolean canReceive(String address) {
        String lower = address.toLowerCase(Locale.ROOT);
        return lower.contains("@") && NOT_REAL.stream().noneMatch(lower::endsWith);
    }

    static String subject(StorageUnit unit, List<Alert> group) {
        Alert worst = group.stream().max(Comparator.comparing(Alert::getSeverity)).orElseThrow();
        String more = group.size() > 1 ? " and " + (group.size() - 1) + " more" : "";
        return "[SmartCold] " + worst.getSeverity() + ": " + name(worst) + " at " + unit.getCode() + more;
    }

    static String text(StorageUnit unit, List<Alert> group, boolean simulated, ZoneId zone, String websiteUrl) {
        StringBuilder text = new StringBuilder();
        text.append(unit.getName()).append(" (").append(unit.getCode()).append(")\n");
        if (simulated) {
            text.append("This unit has a SIMULATED device. The values are not real measurements.\n");
        }
        for (Alert alert : group) {
            text.append("\n").append(alert.getSeverity()).append(": ").append(name(alert)).append("\n")
                    .append("Time: ").append(TIME.format(alert.getOpenedAt().atZone(zone))).append("\n");
            if (alert.getShipment() != null) {
                text.append("Shipment: ").append(alert.getShipment().getShipmentCode()).append("\n");
            }
            text.append("What happened: ").append(alert.getDescription()).append("\n");
            if (alert.getTriggerValue() != null) {
                text.append("Value: ").append(alert.getTriggerValue().stripTrailingZeros().toPlainString())
                        .append(", limit: ").append(alert.getLimitValue().stripTrailingZeros().toPlainString())
                        .append("\n");
            }
            text.append("What to do: ").append(alert.getRecommendedAction()).append("\n");
        }
        return text.append("\nOpen the alerts: ").append(websiteUrl).append("/alerts\n").toString();
    }

    /** HIGH_TEMPERATURE becomes "High temperature". */
    private static String name(Alert alert) {
        String words = alert.getAlertType().name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
