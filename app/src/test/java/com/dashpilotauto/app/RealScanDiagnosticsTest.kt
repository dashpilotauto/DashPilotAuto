package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealScanDiagnostics
import org.junit.Assert.*
import org.junit.Test

class RealScanDiagnosticsTest {
    @Test fun aggregatesAndResetsWithoutPrivateText() {
        val d = RealScanDiagnostics()
        assertNull(d.report(100))
        d.count("epoch")
        d.count("epoch")
        d.count("window")
        d.count("private customer text")
        d.timing(40, 10)
        d.timing(20, 30)
        assertNull(d.report(30099))
        val report = d.report(30100)!!
        assertTrue(report.contains("epoch=2 window=1"))
        assertTrue(report.contains("samples=2 readMaxMs=40 mainMaxMs=30"))
        assertFalse(report.contains("private"))
        assertTrue(d.report(60100)!!.contains("epoch=0 window=0"))
    }
    @Test fun actionSamplesAggregateAndReset() {
        val d = com.dashpilotauto.app.engine.RealActionDiagnostics
        d.drain()
        d.sample("click", 12, true)
        d.sample("click", 25, false)
        d.sample("voiceStale", 90, true)
        d.sample("unknown", 999, true)
        val report = d.drain()
        assertTrue(report.contains("clickCount=2 clickOk=1 clickMaxMs=25"))
        assertTrue(report.contains("voiceStaleCount=1 voiceStaleOk=1 voiceStaleMaxMs=90"))
        assertFalse(report.contains("999"))
        assertTrue(d.drain().contains("clickCount=0 clickOk=0 clickMaxMs=0"))
    }
}
