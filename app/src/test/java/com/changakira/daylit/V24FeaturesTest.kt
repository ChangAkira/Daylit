package com.changakira.daylit

import com.changakira.daylit.data.repository.DeleteEffect
import com.changakira.daylit.data.repository.PreferencesRepository
import com.changakira.daylit.ui.floating.computeDragDismissDurationMs
import com.changakira.daylit.ui.floating.generateDustParticles
import com.changakira.daylit.ui.gallery.computeRowStaggerDelayMs
import com.changakira.daylit.ui.trigger.TriggerSessionActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V24FeaturesTest {

    @Test
    fun deleteEffectOrderAndDefaultMatchSpec() {
        assertEquals(
            listOf(DeleteEffect.DUST, DeleteEffect.FADE, DeleteEffect.FOLD, DeleteEffect.NONE),
            DeleteEffect.ordered
        )
        assertEquals(DeleteEffect.DUST, DeleteEffect.default)
        assertEquals(DeleteEffect.DUST, PreferencesRepository.DEFAULT_DELETE_EFFECT)
        assertEquals(DeleteEffect.FADE, DeleteEffect.fromId("fade"))
        assertEquals(DeleteEffect.FOLD, DeleteEffect.fromId("fold"))
        assertEquals(DeleteEffect.NONE, DeleteEffect.fromId("none"))
        assertEquals(DeleteEffect.DUST, DeleteEffect.fromId(null))
        assertEquals(DeleteEffect.DUST, DeleteEffect.fromId("unknown"))
    }

    @Test
    fun liquidGlassDefaultsToEnabled() {
        assertTrue(PreferencesRepository.DEFAULT_LIQUID_GLASS_ENABLED)
    }

    @Test
    fun standardTriggerActionConstantIsExposed() {
        assertEquals(
            "com.changakira.daylit.action.START_SESSION",
            TriggerSessionActivity.ACTION_START_SESSION
        )
    }

    @Test
    fun dustParticlesAreDeterministicAndWithinSafeBounds() {
        val a = generateDustParticles(seed = 12345, count = 52)
        val b = generateDustParticles(seed = 12345, count = 52)
        assertEquals(52, a.size)
        assertEquals(a, b)
        a.forEach { p ->
            assertTrue(p.x in 0f..1f)
            assertTrue(p.y in 0f..1f)
            assertTrue(p.wakeAt in 0f..0.6f)
            assertTrue(p.driftYRatio < 0f)
        }
    }

    @Test
    fun dragDismissDurationScalesSmoothlyWithVelocityAndClamps() {
        val slow = computeDragDismissDurationMs(
            currentOffsetPx = 100f,
            targetOffsetPx = 1000f,
            velocityYPx = 500f,
            minSpeedPxPerSec = 1500f
        )
        val fast = computeDragDismissDurationMs(
            currentOffsetPx = 100f,
            targetOffsetPx = 1000f,
            velocityYPx = 6000f,
            minSpeedPxPerSec = 1500f
        )
        assertTrue(slow in 145..240)
        assertTrue(fast in 145..240)
        assertTrue(fast <= slow)
    }

    @Test
    fun rowStaggerDelayIncreasesOrderlyByVisibleRowAndCaps() {
        val row0Col0 = computeRowStaggerDelayMs(itemIndex = 8, firstVisibleIndex = 8, columns = 4)
        val row0Col3 = computeRowStaggerDelayMs(itemIndex = 11, firstVisibleIndex = 8, columns = 4)
        val row1Col0 = computeRowStaggerDelayMs(itemIndex = 12, firstVisibleIndex = 8, columns = 4)
        val row2Col0 = computeRowStaggerDelayMs(itemIndex = 16, firstVisibleIndex = 8, columns = 4)
        val farRow = computeRowStaggerDelayMs(itemIndex = 200, firstVisibleIndex = 8, columns = 4)

        assertEquals(row0Col0, row0Col3)
        assertTrue(row1Col0 > row0Col0)
        assertTrue(row2Col0 > row1Col0)
        assertEquals(240L, farRow)
    }

    @Test
    fun homeServiceStatusNeverReportsRunningWhenPermissionsMissing() {
        assertEquals(
            HomeServiceStatus.MISSING_PERMISSIONS,
            resolveHomeServiceStatus(isServiceEnabled = true, hasAllCorePermissions = false)
        )
        assertEquals(
            HomeServiceStatus.MISSING_PERMISSIONS,
            resolveHomeServiceStatus(isServiceEnabled = false, hasAllCorePermissions = false)
        )
        assertEquals(
            HomeServiceStatus.RUNNING,
            resolveHomeServiceStatus(isServiceEnabled = true, hasAllCorePermissions = true)
        )
        assertEquals(
            HomeServiceStatus.STOPPED,
            resolveHomeServiceStatus(isServiceEnabled = false, hasAllCorePermissions = true)
        )
    }
}
