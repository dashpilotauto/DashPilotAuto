package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class BasicFilterSnapshotTest {

    private val base = FilterProfile(
        id = "test",
        name = "Test"
    )

    @Test
    fun disabledFiltersRemainDisabled() {
        val profile = BasicFilterSnapshot().applyTo(base)

        assertFalse(profile.minPayoutEnabled)
        assertFalse(profile.minDollarsPerMileEnabled)
        assertFalse(profile.minDollarsPerHourEnabled)
        assertFalse(profile.milesRangeEnabled)
        assertFalse(profile.minutesRangeEnabled)
    }

    @Test
    fun savedThresholdsArePreserved() {
        val snapshot = BasicFilterSnapshot(
            minimumPayout = 8.0,
            minimumDpm = 2.0,
            maximumMiles = 10.0,
            maximumMinutes = 35
        )

        val profile = snapshot.applyTo(base)

        assertTrue(profile.minPayoutEnabled)
        assertTrue(profile.minDollarsPerMileEnabled)
        assertTrue(profile.milesRangeEnabled)
        assertTrue(profile.minutesRangeEnabled)

        assertEquals(8.0, profile.minPayoutDollars, 0.001)
        assertEquals(2.0, profile.minDollarsPerMile, 0.001)
        assertEquals(10.0, profile.maxMiles, 0.001)
        assertEquals(35, profile.maxMinutes)
    }

    @Test
    fun paceFilterIsEnabledWhenConfigured() {
        val snapshot = BasicFilterSnapshot(
            maximumMinutesPerMile = 5.0
        )

        val profile = snapshot.applyTo(base)

        val toggles = snapshot.applyTo(
            IndependentFeatureToggles()
        )

        assertEquals(5.0, profile.maxMinutesPerMile, 0.001)
        assertTrue(toggles.bottleneckDetectorEnabled)
        assertTrue(toggles.bottleneckMaxMinPerMileEnabled)
        assertEquals("", profile.bottleneckCorridors)
    }

    @Test
    fun disabledPaceFilterStaysDisabled() {
        val toggles = BasicFilterSnapshot().applyTo(
            IndependentFeatureToggles()
        )

        assertFalse(toggles.bottleneckDetectorEnabled)
        assertFalse(toggles.bottleneckMaxMinPerMileEnabled)
    }

    @Test
    fun rescueRulesCannotOverrideBasicFilters() {
        val toggles = BasicFilterSnapshot().applyTo(
            IndependentFeatureToggles()
        )

        assertFalse(toggles.highValueOrderRescueEnabled)
        assertFalse(toggles.instantUnicornEnabled)
        assertFalse(toggles.hiddenTipDetectorEnabled)
        assertFalse(toggles.homeReturnRescueEnabled)
    }
}
