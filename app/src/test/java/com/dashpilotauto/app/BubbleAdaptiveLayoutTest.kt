package com.dashpilotauto.app

import com.dashpilotauto.app.engine.BubbleAdaptiveLayout
import org.junit.Assert.*
import org.junit.Test

class BubbleAdaptiveLayoutTest {

    @Test
    fun normalScreenUsesAvailableHorizontalSpace() {

        val result = BubbleAdaptiveLayout.calculate(
            screenWidthDp = 412,
            screenHeightDp = 915,
            bubbleSizeDp = 80,
            preferredPanelWidthDp = 320,
            preferVertical = false
        )

        assertFalse(result.vertical)
        assertTrue(
            result.panelWidthDp <= 286
        )
    }

    @Test
    fun narrowScreenFallsBackToVertical() {

        val result = BubbleAdaptiveLayout.calculate(
            screenWidthDp = 320,
            screenHeightDp = 700,
            bubbleSizeDp = 92,
            preferredPanelWidthDp = 320,
            preferVertical = false
        )

        assertTrue(result.vertical)
        assertTrue(
            result.panelWidthDp <= 296
        )
    }

    @Test
    fun verticalPreferenceIsRespected() {

        val result = BubbleAdaptiveLayout.calculate(
            screenWidthDp = 430,
            screenHeightDp = 900,
            bubbleSizeDp = 64,
            preferredPanelWidthDp = 320,
            preferVertical = true
        )

        assertTrue(result.vertical)
        assertEquals(
            320,
            result.panelWidthDp
        )
    }

    @Test
    fun panelHeightFitsNormalLandscape() {

        val result = BubbleAdaptiveLayout.calculate(
            screenWidthDp = 800,
            screenHeightDp = 380,
            bubbleSizeDp = 64,
            preferredPanelWidthDp = 340,
            preferVertical = false
        )

        assertFalse(result.vertical)
        assertEquals(
            340,
            result.panelHeightDp
        )
    }

    @Test
    fun dimensionsRemainBounded() {

        val result = BubbleAdaptiveLayout.calculate(
            screenWidthDp = 900,
            screenHeightDp = 1200,
            bubbleSizeDp = 100,
            preferredPanelWidthDp = 1000,
            preferVertical = false
        )

        assertTrue(
            result.panelWidthDp <= 380
        )

        assertTrue(
            result.panelHeightDp <= 520
        )
    }
}
