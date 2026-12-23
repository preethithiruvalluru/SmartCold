package com.smartcold.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

import com.smartcold.entity.ControlMode;
import com.smartcold.entity.CoolingLog;

/**
 * Predictive maintenance with clear rules: the newest cooling cycles are compared with the usual ones
 * of the same unit. No database code here, so the rules can be unit tested.
 */
public final class MaintenanceRules {

    static final int RECENT = 3;
    static final int LEAST_USUAL = 8;

    public enum State { GOOD, CHECK, LEARNING }

    /** One cooling cycle: switched ON, later switched OFF. */
    record Cycle(Instant on, Instant off, BigDecimal warm, BigDecimal cold) {

        double onMinutes() {
            return Duration.between(on, off).toMillis() / 60000.0;
        }

        /** How fast it cools, in degrees per minute. */
        double speed() {
            return warm.subtract(cold).doubleValue() / onMinutes();
        }
    }

    /** "Usual" and "recent" are empty while there are not enough cycles. */
    public record Health(State state, List<String> findings, int cycles, Double usualOnMinutes,
                         Double recentOnMinutes, Double usualSpeed, Double recentSpeed) {
    }

    private MaintenanceRules() {
    }

    /** Only complete cycles of the automatic control count. {@code logs}: oldest first. */
    static List<Cycle> cycles(List<CoolingLog> logs) {
        List<Cycle> cycles = new ArrayList<>();
        CoolingLog on = null;
        for (CoolingLog log : logs) {
            boolean usable = log.getControlMode() == ControlMode.AUTO && log.getTemperatureC() != null;
            if (log.getAction() == CoolingLog.Action.ON) {
                on = usable ? log : null;
            } else {
                if (on != null && usable && log.getOccurredAt().isAfter(on.getOccurredAt())) {
                    cycles.add(new Cycle(on.getOccurredAt(), log.getOccurredAt(), on.getTemperatureC(),
                            log.getTemperatureC()));
                }
                on = null;
            }
        }
        return cycles;
    }

    /** {@code timesOutside}: how often the temperature left its limits in the last 24 hours. */
    static Health judge(List<Cycle> cycles, int timesOutside, int coolingFailures) {
        List<String> findings = new ArrayList<>();
        if (coolingFailures > 0) {
            findings.add("In the last 24 hours the cooling ran but could not bring the temperature down.");
        }
        if (timesOutside >= 3) {
            findings.add("The temperature left its limits " + timesOutside + " times in the last 24 hours.");
        }
        if (cycles.size() < RECENT + LEAST_USUAL) {
            return new Health(findings.isEmpty() ? State.LEARNING : State.CHECK, findings, cycles.size(),
                    null, null, null, null);
        }
        List<Cycle> recent = cycles.subList(cycles.size() - RECENT, cycles.size());
        List<Cycle> usual = cycles.subList(0, cycles.size() - RECENT);
        double usualSpeed = median(usual, Cycle::speed);
        double recentSpeed = median(recent, Cycle::speed);
        double usualOn = median(usual, Cycle::onMinutes);
        double recentOn = median(recent, Cycle::onMinutes);

        if (usualSpeed > 0 && recentSpeed <= 0.6 * usualSpeed) {
            findings.add(String.format(Locale.ROOT,
                    "It cools more slowly than usual: %.2f instead of %.2f °C per minute.", recentSpeed, usualSpeed));
        } else if (recentOn >= 1.8 * usualOn && recentOn - usualOn >= 0.5) {
            findings.add(String.format(Locale.ROOT,
                    "The cooling runs longer than usual: %.1f instead of %.1f minutes.", recentOn, usualOn));
        }
        double usualGap = gapMinutes(usual);
        double recentGap = gapMinutes(recent);
        if (recentGap <= 0.5 * usualGap) {
            findings.add(String.format(Locale.ROOT,
                    "The cooling starts more often than usual: every %.1f instead of every %.1f minutes.",
                    recentGap, usualGap));
        }
        return new Health(findings.isEmpty() ? State.GOOD : State.CHECK, findings, cycles.size(),
                usualOn, recentOn, usualSpeed, recentSpeed);
    }

    /** The usual time from one start to the next. */
    private static double gapMinutes(List<Cycle> cycles) {
        List<Double> gaps = new ArrayList<>();
        for (int i = 1; i < cycles.size(); i++) {
            gaps.add(Duration.between(cycles.get(i - 1).on(), cycles.get(i).on()).toMillis() / 60000.0);
        }
        return median(gaps, Double::doubleValue);
    }

    /** The middle value. One strange cycle, for example with an open door, hardly changes it. */
    private static <T> double median(List<T> list, ToDoubleFunction<T> value) {
        double[] sorted = list.stream().mapToDouble(value).sorted().toArray();
        int middle = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
    }
}
