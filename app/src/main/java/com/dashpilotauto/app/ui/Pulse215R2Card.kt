package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.billing.Community212Client
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun Pulse215R2Card(surface: Color, textColor: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn || auth.sessionToken.isBlank()) return
    key(auth.email,auth.sessionToken) { PulseBody215R2(auth,surface,textColor) }
}
@Composable
private fun PulseBody215R2(auth: AuthUiState,surface: Color,textColor: Color) {
    val scope=rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("") }
    var level by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    fun load(body:JSONObject?=null) {
        if(busy)return
        busy=true;error=""
        scope.launch {
            try { data=Community212Client.call(auth,"/community/pulse-215r2",body) }
            catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.message ?: "Servicio no disponible"}
            finally{busy=false}
        }
    }
    fun options(name:String):List<String> {
        val a=data?.optJSONArray(name) ?: return emptyList()
        return List(a.length()){a.optString(it)}.filter{it.isNotBlank()}
    }
    Card(colors=CardDefaults.cardColors(containerColor=surface,contentColor=textColor)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text("Pulso comunitario",style=MaterialTheme.typography.titleLarge)
            Text("Observaciones voluntarias por región y plataforma. No son datos de demanda verificada. Sin GPS, direcciones, ni identidad pública.")
            OutlinedButton(onClick={open=!open;if(open)load()}){Text(if(open)"Cerrar" else "Consultar")}
            if(open){
                OutlinedButton(enabled=!busy,onClick={load()}){Text("Actualizar")}
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(error.isNotBlank())Text(error)
                if(data!=null){
                    PulseSelect215R2("Región",area,options("areas")){area=it}
                    PulseSelect215R2("Plataforma",platform,options("platforms")){platform=it}
                    PulseSelect215R2("Actividad observada",level,options("levels")){level=it}
                    Button(enabled=!busy&&area.isNotBlank()&&platform.isNotBlank()&&level.isNotBlank(),onClick={confirm=true}){Text("Compartir observación")}
                    val rows=data?.optJSONArray("rows")
                    if(rows==null || rows.length()==0)Text("No hay grupos con al menos tres cuentas participantes esta hora.")
                    else for(i in 0 until rows.length()){
                        val row=rows.optJSONObject(i)?:continue
                        val signal=when(row.optString("signal")){"high"->"Alta";"low"->"Baja";else->"Mixta"}
                        Text(row.optString("area")+" · "+row.optString("platform")+" · "+signal+" · "+row.optInt("reports")+" reportes")
                    }
                }
            }
        }
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Compartir observación")},text={Text("Se guardará la región aproximada y plataforma por cuenta para evitar duplicados. No publiques datos personales. Hazlo cuando estés estacionado.")},confirmButton={TextButton(onClick={confirm=false;load(JSONObject().put("area",area).put("platform",platform).put("level",level).put("confirm",true))}){Text("Confirmar")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancelar")}})
}
@Composable
private fun PulseSelect215R2(label:String,value:String,options:List<String>,choose:(String)->Unit){
    var expanded by remember { mutableStateOf(false) }
    Box{
        OutlinedButton(onClick={expanded=true}){Text(label+": "+when(value){"low"->"Baja";"medium"->"Media";"high"->"Alta";""->"Seleccionar";else->value})}
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
            options.forEach{v->DropdownMenuItem(text={Text(when(v){"low"->"Baja";"medium"->"Media";"high"->"Alta";else->v})},onClick={expanded=false;choose(v)})}
        }
    }
}
