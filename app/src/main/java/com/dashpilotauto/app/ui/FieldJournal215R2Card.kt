package com.dashpilotauto.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.data.FieldJournal215R2
import com.dashpilotauto.app.engine.FieldMath215R2
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FieldJournal215R2Card(surface: Color, textColor: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn || auth.sessionToken.isBlank()) return
    key(auth.email,auth.sessionToken) { FieldJournalContent215R2(auth,surface,textColor) }
}
@Composable
private fun FieldJournalContent215R2(auth: AuthUiState, surface: Color, textColor: Color) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val kinds=remember { linkedMapOf("wait" to "Espera en restaurante","earnings" to "Pago final y propina","odometer" to "Odómetro","maintenance" to "Mantenimiento","shift" to "Plan de turno","zone" to "Nota de zona","receipt" to "Recibo manual","return" to "Costo de retorno") }
    var expanded by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("wait") }
    var note by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var started by remember { mutableLongStateOf(0L) }
    var seconds by remember { mutableLongStateOf(0L) }
    var rows by remember { mutableStateOf<List<FieldJournal215R2.Row>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var remove by remember { mutableStateOf<String?>(null) }
    fun operation(action: () -> List<FieldJournal215R2.Row>) {
        if (busy) return
        busy=true; message=""
        scope.launch {
            try { rows=withContext(Dispatchers.IO){action()} }
            catch(e: CancellationException){throw e}
            catch(e: Exception){message=e.message ?: "No se pudo acceder al registro."}
            finally {busy=false}
        }
    }
    LaunchedEffect(started) {
        while(started>0L){
            seconds=(SystemClock.elapsedRealtime()-started).coerceAtLeast(0L)/1000
            delay(1000)
        }
    }
    fun num(v:String,max:Double=1000000.0)=FieldMath215R2.number(v,0.0,max)
    fun fmt(v:Double)=String.format(Locale.US,"%.2f",v)
    fun value():String?=when(kind){
        "wait" -> num(a,1440.0)?.let { fmt(it)+" min" }
        "earnings" -> { val expected=num(a); val final=num(b); val tip=num(c)
            if(expected==null||final==null||tip==null||tip>final) null else "Oferta $"+fmt(expected)+" · final $"+fmt(final)+" · propina $"+fmt(tip)+" · diferencia $"+fmt(final-expected) }
        "odometer" -> { val first=num(a); val last=num(b); if(first==null||last==null)null else FieldMath215R2.mileage(first,last)?.let { fmt(it)+" mi ("+fmt(first)+" → "+fmt(last)+")" } }
        "return" -> {val miles=num(a,2000.0);val cost=num(b,10.0);val toll=num(c,10000.0); if(miles==null||cost==null||toll==null)null else "Estimación $"+fmt(FieldMath215R2.returnCost(miles,cost,toll))+" · "+fmt(miles)+" mi" }
        "shift" -> {val hours=num(a,24.0);val target=num(b,10000.0); if(hours==null||hours<=0||target==null)null else fmt(hours)+" h · meta $"+fmt(target)+" · $"+fmt(target/hours)+"/h" }
        "receipt","maintenance" -> num(a,100000.0)?.let { "$"+fmt(it) }
        else -> a.trim().takeIf { it.length in 1..120 }
    }
    Card(colors=CardDefaults.cardColors(containerColor=surface,contentColor=textColor)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text("Diario de jornada PRO",style=MaterialTheme.typography.titleLarge)
            Text("Registros privados y manuales en este teléfono. No modifican el historial de ofertas ni las decisiones automáticas.")
            OutlinedButton(onClick={expanded=!expanded;if(expanded)operation{FieldJournal215R2.read(context,auth)}}){Text(if(expanded)"Cerrar" else "Abrir diario")}
            if(expanded){
                Box{
                    OutlinedButton(enabled=started==0L,onClick={menu=true}){Text(kinds[kind] ?: kind)}
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                        kinds.forEach { (key,label)->DropdownMenuItem(text={Text(label)},onClick={kind=key;a="";b="";c="";menu=false}) }
                    }
                }
                OutlinedTextField(value=note,onValueChange={note=it.take(120)},label={Text("Etiqueta privada (sin datos de clientes)")},modifier=Modifier.fillMaxWidth())
                if(kind=="wait"){
                    Text("Cronómetro: "+(seconds/60)+" min "+(seconds%60)+" s")
                    OutlinedButton(onClick={
                        if(started==0L){seconds=0L;started=SystemClock.elapsedRealtime()}
                        else {seconds=(SystemClock.elapsedRealtime()-started).coerceAtLeast(0L)/1000;started=0L;a=fmt(seconds/60.0)}
                    }){Text(if(started==0L)"Comenzar espera" else "Detener y usar tiempo")}
                    Text("Cronómetro de la pantalla; si se cierra, introduce el tiempo manual.")
                }
                val labels=when(kind){
                    "wait"->listOf("Minutos")
                    "earnings"->listOf("Oferta anunciada ($)","Pago final total ($)","Propina incluida ($)")
                    "odometer"->listOf("Odómetro inicial (mi)","Odómetro final (mi)")
                    "return"->listOf("Millas restantes","Costo por milla ($)","Peajes estimados ($)")
                    "shift"->listOf("Horas planeadas","Meta de ingresos ($)")
                    "zone"->listOf("Nota general de la zona")
                    else->listOf("Monto ($)")
                }
                OutlinedTextField(value=a,onValueChange={a=it.take(120)},label={Text(labels[0])},modifier=Modifier.fillMaxWidth())
                if(labels.size>1)OutlinedTextField(value=b,onValueChange={b=it.take(32)},label={Text(labels[1])},modifier=Modifier.fillMaxWidth())
                if(labels.size>2)OutlinedTextField(value=c,onValueChange={c=it.take(32)},label={Text(labels[2])},modifier=Modifier.fillMaxWidth())
                val result=value()
                if(result!=null)Text(result,style=MaterialTheme.typography.titleMedium)
                Button(enabled=!busy&&started==0L&&note.isNotBlank()&&result!=null&&result.length<=120,onClick={
                    val v=result?:return@Button; val n=note;val k=kind
                    operation{FieldJournal215R2.add(context,auth,k,n,v)}
                }){Text("Guardar registro")}
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(message.isNotBlank())Text(message)
                HorizontalDivider()
                Text("Registros: "+rows.size+" / 300")
                rows.take(30).forEach{r->
                    Text(kinds[r.kind].orEmpty()+" · "+r.note,style=MaterialTheme.typography.titleSmall)
                    Text(r.value)
                    Text(DateFormat.getDateTimeInstance().format(Date(r.timestamp)),style=MaterialTheme.typography.bodySmall)
                    TextButton(onClick={remove=r.id},enabled=!busy){Text("Eliminar")}
                    HorizontalDivider()
                }
                if(rows.size>30)Text("Se muestran los 30 más recientes.")
            }
        }
    }
    remove?.let {id->AlertDialog(onDismissRequest={remove=null},title={Text("Eliminar registro local")},text={Text("Esta acción solo afecta este diario privado.")},confirmButton={TextButton(onClick={remove=null;operation{FieldJournal215R2.remove(context,auth,id)}}){Text("Eliminar")}},dismissButton={TextButton(onClick={remove=null}){Text("Cancelar")}})}
}
