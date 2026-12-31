package com.dashpilotauto.app.ui

import androidx.compose.runtime.*
import com.dashpilotauto.app.data.OrderHistoryRecord
import kotlinx.coroutines.delay

/** Recalculate on a ledger change immediately; refresh date/time while screen stays mounted. */
@Composable
fun rememberHistorySummaryNow(records: List<OrderHistoryRecord>): Long {
    var now by remember(records) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(records) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    return now
}
