package com.changakira.daylit

import com.changakira.daylit.data.repository.PreferencesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 「已为您移动或删除超过 xxx 张」这条喜报的分档判断（每 50 张提醒一次）。
 */
class DeletedMilestoneTest {

    @Test
    fun `跨过每50张报对应档位`() {
        assertEquals(50, PreferencesRepository.deletedMilestone(45, 52))
        assertEquals(50, PreferencesRepository.deletedMilestone(49, 50))
        assertEquals(50, PreferencesRepository.deletedMilestone(0, 50))
        assertEquals(100, PreferencesRepository.deletedMilestone(95, 105))
        assertEquals(200, PreferencesRepository.deletedMilestone(150, 210))
    }

    /** 一次跨过多个 50 档位，只报最高的那个 */
    @Test
    fun `一次跨多个50档位只报最高的那个`() {
        assertEquals(300, PreferencesRepository.deletedMilestone(190, 305))
        assertEquals(2500, PreferencesRepository.deletedMilestone(0, 2500))
    }

    @Test
    fun `没跨过50档位不报`() {
        assertNull(PreferencesRepository.deletedMilestone(3, 40))
        assertNull(PreferencesRepository.deletedMilestone(51, 99))
        assertNull(PreferencesRepository.deletedMilestone(49, 49))
    }

    /** 计数只该往前走：删除失败回滚或未增长时不触发喜报 */
    @Test
    fun `数字没变或者变小不报`() {
        assertNull(PreferencesRepository.deletedMilestone(300, 300))
        assertNull(PreferencesRepository.deletedMilestone(300, 120))
        assertNull(PreferencesRepository.deletedMilestone(50, 0))
    }

    @Test
    fun `步长就是每50张`() {
        assertEquals(50, PreferencesRepository.DELETED_MILESTONE_STEP)
    }
}
