package com.dashpilotauto.app.engine

import com.dashpilotauto.app.data.OrderHistoryRecord
import java.time.ZoneId

object PanelPeriod {
    fun summary(rows:List<OrderHistoryRecord>, now:Long, zone:ZoneId, cutoff:Long):CommandCenterSummary {
        val start=CommandCenterSummaryEngine.startOfPeriod(now,zone)
        val visible=if(cutoff<start) rows else rows.filter { it.timestampMs>cutoff }
        return CommandCenterSummaryEngine.calculate(visible,now,zone)
    }
}
