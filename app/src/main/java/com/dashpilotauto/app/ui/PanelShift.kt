package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.RealOperationSettings
import com.dashpilotauto.app.engine.CommandCenterSummaryEngine
import com.dashpilotauto.app.engine.PanelPeriod
import java.time.ZoneId
import java.util.Locale

private object ShiftPrefs {
    var revision by mutableIntStateOf(0)
    fun storage(ctx:Context) = ctx.applicationContext.getSharedPreferences("dp_panel_shift_2128",Context.MODE_PRIVATE)
    fun key(sim:Boolean):String {
        val a=AuthManager.state.value
        val owner = if(a.isLoggedIn) a.email.trim().lowercase(Locale.ROOT).ifEmpty { a.username } else "guest"
        return (if(sim) "sim." else "real.") + java.util.UUID.nameUUIDFromBytes(owner.toByteArray()).toString()
    }
    fun update(ctx:Context,k:String,sim:Boolean,value:Long) {
        if(k!=key(sim) || sim!=RealOperationSettings.state.value.simulatorEnabled) return
        val edit=storage(ctx).edit()
        if(value==0L) edit.remove(k) else edit.putLong(k,value)
        edit.apply()
        revision++
    }
}

@Composable
private fun shiftKey(sim:Boolean):String {
    val a by AuthManager.state.collectAsState()
    return remember(a.isLoggedIn,a.email,a.username,sim) { ShiftPrefs.key(sim) }
}

@Composable
internal fun panelCutoff(sim:Boolean): Long {
    val context=LocalContext.current
    val k=shiftKey(sim)
    return remember(context,k,ShiftPrefs.revision) { ShiftPrefs.storage(context).getLong(k,0L) }
}

@Composable
internal fun PanelResetCard(theme:AppThemeStyle) {
    val context=LocalContext.current
    val op by RealOperationSettings.state.collectAsState()
    val sim=op.simulatorEnabled
    val k=shiftKey(sim)
    val history by (if(sim) AppPrefs.simHistoryRecords else AppPrefs.historyRecords).collectAsState()
    val now=rememberHistorySummaryNow(history)
    val zone=ZoneId.systemDefault()
    val cut=panelCutoff(sim)
    val active=cut>=CommandCenterSummaryEngine.startOfPeriod(now,zone)
    val total=remember(history,now,zone,cut) { PanelPeriod.summary(history,now,zone,cut) }
    var confirm by remember(k,cut) { mutableStateOf(false) }
    val scope=if(sim) "Simulador" else "Órdenes reales"
    val since=if(active) "Desde "+android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(cut)) else "Desde medianoche"
    Card(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(theme.cardCornerDp.dp),
        colors=CardDefaults.cardColors(containerColor=theme.cardSurface,contentColor=theme.textPrimary)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Contadores del panel expandido",fontWeight=FontWeight.Black)
            Text("$scope · $since",color=theme.textSecondary)
            Text(String.format(Locale.US,"Aceptadas  %d   ·   $%.2f",total.acceptedCount,total.acceptedPayout),fontWeight=FontWeight.Bold)
            Text(String.format(Locale.US,"Rechazadas  %d   ·   $%.2f",total.rejectedCount,total.rejectedPayout),fontWeight=FontWeight.Bold)
            Text("Solo cambia las dos tarjetas. El historial, las ganancias del día y AR100 se conservan. El día cambia a medianoche.",color=theme.textSecondary)
            Button(onClick={confirm=true},modifier=Modifier.fillMaxWidth()) { Text("Reiniciar las dos tarjetas") }
            if(active) OutlinedButton(onClick={ShiftPrefs.update(context,k,sim,0L)},modifier=Modifier.fillMaxWidth()) {
                Text("Volver al total de hoy",color=theme.textPrimary)
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false}, title={ Text("¿Empezar de cero?") },
        text={Text("$scope. Se mostrarán solo las órdenes posteriores a este momento. Puedes volver al total del día.")},
        confirmButton={TextButton(onClick={
            confirm=false
            ShiftPrefs.update(context,k,sim,System.currentTimeMillis())
        }) {Text("Reiniciar")}},
        dismissButton={TextButton(onClick={confirm=false}) {Text("Cancelar")}})
}
