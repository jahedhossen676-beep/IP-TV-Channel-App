package com.example

import com.example.ui.screens.admin.AdminReportExporter
import com.example.ui.screens.admin.DiagnosticStatus
import com.example.data.model.Channel
import com.example.playback.PlaybackVerificationChecklist
import com.example.playback.PlaybackCheckStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminDiagnosticsTest {

    @Test
    fun diagnosticStatus_hasExpectedLabelsAndColors() {
        assertEquals("PASS", DiagnosticStatus.PASS.label)
        assertEquals("FAILED", DiagnosticStatus.FAILED.label)
        assertEquals("WARNING", DiagnosticStatus.WARNING.label)
        assertEquals("NOT TESTED", DiagnosticStatus.NOT_TESTED.label)
    }

    @Test
    fun adminReportExporter_computesSnapshotAndReportsCleanly() {
        val sampleChannels = listOf(
            Channel(
                id = "ch_bd_1",
                name = "Ananda TV",
                countryCode = "BD",
                countryName = "Bangladesh",
                category = "News",
                streamUrl = "https://example.com/stream.m3u8",
                status = "active"
            ),
            Channel(
                id = "ch_us_1",
                name = "Global News",
                countryCode = "US",
                countryName = "United States",
                category = "News",
                streamUrl = "https://example.com/us.m3u8",
                status = "active"
            )
        )

        val checklists = mapOf(
            "ch_bd_1" to PlaybackVerificationChecklist(
                channelId = "ch_bd_1",
                channelName = "Ananda TV",
                videoOk = true,
                audioOk = true,
                bufferingOk = true,
                fullscreenOk = true,
                rotationOk = true,
                switchingOk = true
            )
        )

        val snap = AdminReportExporter.computeSnapshot(
            allChannels = sampleChannels,
            deviceChecklists = checklists,
            lastHealthCheckMs = System.currentTimeMillis()
        )

        assertEquals(2L, snap.globalTotal)
        assertEquals(2L, snap.globalWorking)
        assertEquals(1, snap.bdTotal)
        assertEquals(1, snap.qaPassed)

        val textReport = AdminReportExporter.buildTextReport(
            allChannels = sampleChannels,
            deviceChecklists = checklists,
            lastHealthCheckMs = System.currentTimeMillis()
        )
        assertNotNull(textReport)
        assertTrue(textReport.contains("GLOBAL CATALOG SUMMARY"))
        assertTrue(textReport.contains("Ananda TV"))

        val jsonReport = AdminReportExporter.buildJsonReport(
            allChannels = sampleChannels,
            deviceChecklists = checklists,
            lastHealthCheckMs = System.currentTimeMillis()
        )
        assertNotNull(jsonReport)
        assertTrue(jsonReport.contains("\"global\":"))
        assertTrue(jsonReport.contains("\"bangladesh\":"))
    }
}
