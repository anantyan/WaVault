package com.anantyan.wavault.core.ui.motion

import androidx.compose.animation.core.Spring
import com.anantyan.wavault.core.ui.theme.TabularFiguresSetting
import com.anantyan.wavault.core.ui.theme.WaVaultTypography
import com.anantyan.wavault.core.ui.theme.tabular
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WaVaultMotionTest {

    @Test
    fun standardSpring_usesNoBouncyMediumLowPhysics() {
        val spec = WaVaultMotion.standardSpring<Float>()
        assertEquals(Spring.DampingRatioNoBouncy, spec.dampingRatio)
        assertEquals(Spring.StiffnessMediumLow, spec.stiffness)
    }

    @Test
    fun zeroFlickerMotionSpecs_constructCleanTransitions() {
        assertEquals(260, WaVaultMotion.ScreenSlideDurationMs)
        assertEquals(80, WaVaultMotion.ScreenExitFadeDelayMs)
        assertNotNull(WaVaultMotion.screenEnterTransition())
        assertNotNull(WaVaultMotion.screenExitTransition())
        assertNotNull(WaVaultMotion.screenPopEnterTransition())
        assertNotNull(WaVaultMotion.screenPopExitTransition())
        assertNotNull(WaVaultMotion.paneEnterTransition())
        assertNotNull(WaVaultMotion.paneExitTransition())
        assertNotNull(WaVaultMotion.overlayEnterTransition())
        assertNotNull(WaVaultMotion.overlayExitTransition())
        assertNotNull(WaVaultMotion.tabTransitionSpec(isForward = true))
        assertNotNull(WaVaultMotion.tabTransitionSpec(isForward = false))
        assertNotNull(WaVaultMotion.bannerTransitionSpec())
    }

    @Test
    fun tabularExtension_appliesTnumFeatureSetting() {
        assertNull(WaVaultTypography.bodyLarge.fontFeatureSettings)
        assertEquals(TabularFiguresSetting, WaVaultTypography.bodyLarge.tabular.fontFeatureSettings)
        assertEquals(TabularFiguresSetting, WaVaultTypography.labelSmall.fontFeatureSettings)
        assertEquals(TabularFiguresSetting, WaVaultTypography.labelMedium.fontFeatureSettings)
    }
}
