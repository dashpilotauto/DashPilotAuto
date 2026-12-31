package com.dashpilotauto.app
import com.dashpilotauto.app.data.OrderHistoryRecord
import com.dashpilotauto.app.engine.PanelPeriod
import java.time.*
import org.junit.Test
import org.junit.Assert.*

class PanelPeriodTest {
    @Test fun resetRetainsLedgerAndRollsAtMidnight() {
        val z=ZoneId.of("America/Chicago")
        val t=Instant.parse("2026-12-31T05:59:59Z").toEpochMilli()
        fun row(dt:Long,yes:Boolean)=OrderHistoryRecord(t+dt,t+dt,"","",5.0,1.0,10,yes,"")
        val rows=listOf(row(-1,true),row(0,false),row(1,true),row(2,false),row(1000,true))
        val original=rows.toList()
        fun read(dt:Long,cut:Long)=PanelPeriod.summary(rows,t+dt,z,cut)
        assertEquals(0,read(0,t).acceptedCount)
        assertEquals(0,read(0,t).rejectedCount)
        assertEquals(1,read(2,t).acceptedCount)
        assertEquals(5.0,read(2,t).rejectedPayout,0.0)
        assertEquals(0,read(2,t+2).acceptedCount)
        assertEquals(10.0,read(2,0L).acceptedPayout,0.0)
        assertEquals(1,read(1000,t).acceptedCount)
        assertEquals(0,read(1000,t).rejectedCount)
        assertEquals(original,rows)
    }
}
