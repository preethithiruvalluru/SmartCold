package com.smartcold.service;

/**
 * Tells the MQTT part that the device of this unit needs the current settings.
 * {@code reminder} = nothing changed, but the device reported an old version.
 */
public record UnitSettingsChanged(Long unitId, boolean reminder) {
}
