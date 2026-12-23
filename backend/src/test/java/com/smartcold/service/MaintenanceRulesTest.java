package com.smartcold.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.smartcold.entity.ControlMode;
import com.smartcold.entity.CoolingLog;
import com.smartcold.service.MaintenanceRules.State;
import org.junit.jupiter.api.Test;

/** A normal cycle here: 3 minutes ON from 6.5 to 4.5 C, then 7 minutes OFF. */
class MaintenanceRulesTest {

    private final List<CoolingLog> logs = new ArrayList<>();
    private Instant time = Instant.parse("2026-12-24T00:00:00Z");

    @Test
    void steadyCoolingIsGood() {
        run(12, 180, 420);
        assertThat(judge(0, 0).state()).isEqualTo(State.GOOD);
        assertThat(judge(0, 0).findings()).isEmpty();
    }

    @Test
    void fewCyclesMeanStillLearning() {
        run(10, 180, 420);
        assertThat(judge(0, 0).state()).isEqualTo(State.LEARNING);
    }

    @Test
    void slowerCoolingIsReported() {
        run(10, 180, 420);
        run(3, 400, 420);
        assertThat(judge(0, 0).findings()).singleElement().asString().contains("more slowly than usual");
    }

    @Test
    void oneStrangeCycleIsIgnored() {
        run(10, 180, 420);
        run(1, 900, 420);
        run(2, 180, 420);
        assertThat(judge(0, 0).state()).isEqualTo(State.GOOD);
    }

    @Test
    void startingTooOftenIsReported() {
        run(10, 180, 420);
        run(4, 180, 60);
        assertThat(judge(0, 0).findings()).singleElement().asString().contains("starts more often");
    }

    @Test
    void repeatedProblemsCountEvenWithoutCycles() {
        assertThat(judge(3, 0).state()).isEqualTo(State.CHECK);
        assertThat(judge(2, 0).state()).isEqualTo(State.LEARNING);
        assertThat(judge(0, 1).state()).isEqualTo(State.CHECK);
    }

    @Test
    void manualAndIncompleteCyclesDoNotCount() {
        add(CoolingLog.Action.ON, ControlMode.MANUAL, "6.5", 180);
        add(CoolingLog.Action.OFF, ControlMode.AUTO, "4.5", 420);
        add(CoolingLog.Action.ON, ControlMode.AUTO, "6.5", 180);
        add(CoolingLog.Action.OFF, ControlMode.AUTO, null, 420);
        add(CoolingLog.Action.OFF, ControlMode.AUTO, "4.5", 420);
        assertThat(MaintenanceRules.cycles(logs)).isEmpty();
    }

    private MaintenanceRules.Health judge(int outside, int failures) {
        return MaintenanceRules.judge(MaintenanceRules.cycles(logs), outside, failures);
    }

    private void run(int cycles, int onSeconds, int offSeconds) {
        for (int i = 0; i < cycles; i++) {
            add(CoolingLog.Action.ON, ControlMode.AUTO, "6.5", onSeconds);
            add(CoolingLog.Action.OFF, ControlMode.AUTO, "4.5", offSeconds);
        }
    }

    private void add(CoolingLog.Action action, ControlMode mode, String temperature, int secondsUntilNext) {
        CoolingLog log = new CoolingLog();
        log.setAction(action);
        log.setControlMode(mode);
        log.setTemperatureC(temperature == null ? null : new BigDecimal(temperature));
        log.setOccurredAt(time);
        logs.add(log);
        time = time.plusSeconds(secondsUntilNext);
    }
}
