package com.example.nbnfiberchecker

import com.example.nbnfiberchecker.data.AddressDetail
import com.example.nbnfiberchecker.data.AddressSnapshot
import com.example.nbnfiberchecker.data.NbnChangeDetector
import com.example.nbnfiberchecker.worker.DailyCheckScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class DailyCheckLogicTest {

    @Test
    fun detectChange_returnsNull_whenStatusAndDateUnchanged() {
        val snapshot = AddressSnapshot(
            id = "LOC000029214177",
            formattedAddress = "124 George St, Sydney NSW 2000",
            techType = "FTTN",
            techChangeStatus = "PLANNED",
            reasonCode = "FTTN_PLANNED",
            targetEligibilityQuarter = "Dec 2026",
            techFlip = "Ineligible"
        )
        val detail = AddressDetail(
            id = "LOC000029214177",
            formattedAddress = "124 George St, Sydney NSW 2000",
            techType = "fttn",
            techChangeStatus = " planned ",
            reasonCode = "FTTN_PLANNED",
            targetEligibilityQuarter = "DEC 2026",
            techFlip = "Ineligible"
        )

        val change = NbnChangeDetector.detectChange(snapshot, detail)
        assertNull(change)
    }

    @Test
    fun detectChange_detectsStatusChange_toEligible() {
        val snapshot = AddressSnapshot(
            id = "LOC000029214177",
            formattedAddress = "124 George St, Sydney NSW 2000",
            techType = "FTTN",
            techChangeStatus = "PLANNED",
            targetEligibilityQuarter = "Dec 2026"
        )
        val detail = AddressDetail(
            id = "LOC000029214177",
            formattedAddress = "124 George St, Sydney NSW 2000",
            techType = "FTTN",
            techChangeStatus = "ELIGIBLE",
            targetEligibilityQuarter = "Dec 2026"
        )

        val fixedTime = 1732956000000L
        val change = NbnChangeDetector.detectChange(snapshot, detail, timestamp = fixedTime)
        assertNotNull(change)
        assertTrue(change!!.statusChanged)
        assertFalse(change.dateChanged)
        assertEquals("Planned Upgrade", change.previousStatus)
        assertEquals("Upgrade Available (Eligible)", change.newStatus)
        assertEquals(fixedTime, change.timestamp)
        assertTrue(change.formatSummary().contains("Status:"))
    }

    @Test
    fun detectChange_detectsDateChangeOnly() {
        val snapshot = AddressSnapshot(
            id = "LOC000048192034",
            formattedAddress = "85 Queen St, Brisbane QLD 4000",
            techType = "FTTN",
            techChangeStatus = "PLANNED",
            targetEligibilityQuarter = "Sep 2026"
        )
        val detail = AddressDetail(
            id = "LOC000048192034",
            formattedAddress = "85 Queen St, Brisbane QLD 4000",
            techType = "FTTN",
            techChangeStatus = "PLANNED",
            targetEligibilityQuarter = "Dec 2026"
        )

        val change = NbnChangeDetector.detectChange(snapshot, detail)
        assertNotNull(change)
        assertFalse(change!!.statusChanged)
        assertTrue(change.dateChanged)
        assertEquals("Sep 2026", change.previousDate)
        assertEquals("Dec 2026", change.newDate)
        assertEquals("Target date: Sep 2026 \u2192 Dec 2026", change.formatSummary())
    }

    @Test
    fun detectChange_detectsBothStatusAndDateChanges() {
        val snapshot = AddressSnapshot(
            id = "LOC000048192034",
            formattedAddress = "85 Queen St, Brisbane QLD 4000",
            techType = "FTTN",
            techChangeStatus = "PLANNED",
            targetEligibilityQuarter = "Sep 2026"
        )
        val detail = AddressDetail(
            id = "LOC000048192034",
            formattedAddress = "85 Queen St, Brisbane QLD 4000",
            techType = "FTTP",
            techChangeStatus = "ELIGIBLE",
            targetEligibilityQuarter = null
        )

        val change = NbnChangeDetector.detectChange(snapshot, detail)
        assertNotNull(change)
        assertTrue(change!!.statusChanged)
        assertTrue(change.dateChanged)
        assertEquals("Sep 2026", change.previousDate)
        assertEquals("None", change.newDate)
        assertTrue(change.formatSummary().contains("Status:"))
        assertTrue(change.formatSummary().contains("Target date:"))
    }

    @Test
    fun calculateInitialDelayMillis_schedulesLaterToday() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 23, 8, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val delayMs = DailyCheckScheduler.calculateInitialDelayMillis(
            hour = 9,
            minute = 0,
            nowMillis = now.timeInMillis,
            timeZone = utc
        )

        assertEquals(TimeUnit.MINUTES.toMillis(45), delayMs)
    }

    @Test
    fun calculateInitialDelayMillis_schedulesTomorrowWhenTimePassed() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 23, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val delayMs = DailyCheckScheduler.calculateInitialDelayMillis(
            hour = 9,
            minute = 0,
            nowMillis = now.timeInMillis,
            timeZone = utc
        )

        val expectedMs = TimeUnit.HOURS.toMillis(18) + TimeUnit.MINUTES.toMillis(30)
        assertEquals(expectedMs, delayMs)
    }

    @Test
    fun calculateInitialDelayMillis_wrapsAroundMidnight() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.NOVEMBER, 23, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val delayMs = DailyCheckScheduler.calculateInitialDelayMillis(
            hour = 0,
            minute = 15,
            nowMillis = now.timeInMillis,
            timeZone = utc
        )

        assertEquals(TimeUnit.MINUTES.toMillis(45), delayMs)
    }
}
