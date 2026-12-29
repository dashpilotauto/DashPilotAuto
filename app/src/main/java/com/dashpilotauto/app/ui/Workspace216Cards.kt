package com.dashpilotauto.app.ui

import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.billing.Community212Client
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun array216(d:JSONObject?,key:String):List<JSONObject>{
    val a=d?.optJSONArray(key) ?: return emptyList()
    return List(a.length()){a.optJSONObject(it)}.filterNotNull()
}
private fun strings216(d:JSONObject?,key:String):List<String>{
    val a=d?.optJSONArray(key) ?: return emptyList()
    return List(a.length()){a.optString(it)}.filter{it.isNotBlank()}
}
private fun label216(v:String)=when(v){
    "city"->"Ciudad";"long_distance"->"Distancia larga";"shopping"->"Compras";"balanced"->"Equilibrado"
    "car"->"Automóvil";"hybrid"->"Híbrido";"ev"->"Eléctrico";"motorcycle"->"Motocicleta";"bicycle"->"Bicicleta";"van"->"Furgoneta"
    else->v
}
@Composable
private fun Picker216(title:String,value:String,options:List<String>,onChoose:(String)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Box{
        OutlinedButton(onClick={expanded=true}){Text(title+": "+if(value.isBlank())"Seleccionar" else label216(value))}
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
            options.forEach{v->DropdownMenuItem(text={Text(label216(v))},onClick={onChoose(v);expanded=false})}
        }
    }
}
@Composable
fun Workspace216Card(surface:Color,textColor:Color,kind:String){
    val auth by AuthManager.state.collectAsState()
    if(!auth.isLoggedIn||auth.sessionToken.isBlank())return
    key(auth.email,auth.sessionToken,kind){Workspace216Content(auth,surface,textColor,kind)}
}
@Composable
private fun Workspace216Content(auth:AuthUiState,surface:Color,textColor:Color,kind:String){
    val scope=rememberCoroutineScope()
    val path=when(kind){"filters"->"/community/filters-216";"challenge"->"/community/challenge-216";"fleet"->"/user/fleet-216";else->"/user/entitlements-216"}
    var open by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var data by remember{mutableStateOf<JSONObject?>(null)}
    var error by remember{mutableStateOf("")}
    var pending by remember{mutableStateOf<JSONObject?>(null)}
    var profile by remember{mutableStateOf("")}
    var pay by remember{mutableStateOf("")}
    var mile by remember{mutableStateOf("")}
    var distance by remember{mutableStateOf("")}
    var slot by remember{mutableStateOf("1")}
    var vehicle by remember{mutableStateOf("")}
    var odometer by remember{mutableStateOf("")}
    var maintenance by remember{mutableStateOf("")}
    fun load(body:JSONObject?=null,after:String?=null){
        if(busy)return
        busy=true;error=""
        scope.launch{
            try{
                if(body!=null)Community212Client.call(auth,path,body.put("confirm",true))
                data=Community212Client.call(auth,path+(if(after==null)"" else "?after="+after))
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=e.message?:"Operación no disponible"}
            finally{busy=false}
        }
    }
    val title=when(kind){"filters"->"Intercambio de filtros";"challenge"->"Reto semanal del clan";"fleet"->"Inventario de vehículos";else->"Derechos de acceso"}
    Card(colors=CardDefaults.cardColors(containerColor=surface,contentColor=textColor)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(title,style=MaterialTheme.typography.titleLarge)
            Text(when(kind){"filters"->"Comparte umbrales numéricos. No modifica tus filtros ni activa autoclick.";"challenge"->"Reconocimiento simbólico por entrenamiento; no cambia XP, dinero ni clasificación.";"fleet"->"Hasta ocho vehículos privados de esta cuenta, sin matrículas ni datos de conductores.";else->"Estado de membresía y funciones de esta edición. No efectúa cargos."})
            OutlinedButton(enabled=!busy,onClick={open=!open;if(open)load()}){Text(if(open)"Cerrar" else "Abrir")}
            if(open){
                OutlinedButton(enabled=!busy,onClick={load()}){Text("Actualizar")}
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(error.isNotBlank())Text(error)
                if(data!=null)when(kind){
                    "filters"->{
                        Text("Publicar perfil",style=MaterialTheme.typography.titleMedium)
                        Picker216("Perfil",profile,strings216(data,"profiles")){profile=it}
                        OutlinedTextField(value=pay,onValueChange={pay=it.take(5)},label={Text("Pago mínimo en centavos (ej. 700 = 7 USD)")},modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(value=mile,onValueChange={mile=it.take(4)},label={Text("Centavos mínimos por milla")},modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(value=distance,onValueChange={distance=it.take(3)},label={Text("Millas máximas")},modifier=Modifier.fillMaxWidth())
                        val p=pay.toIntOrNull();val m=mile.toIntOrNull();val d=distance.toIntOrNull()
                        Button(enabled=!busy&&profile.isNotBlank()&&p!=null&&p in 0..10000&&m!=null&&m in 0..2000&&d!=null&&d in 1..100,onClick={
                            pending=JSONObject().put("action","publish").put("profile",profile).put("minPayCents",p).put("minMileCents",m).put("maxMiles",d)
                        }){Text("Publicar o actualizar perfil")}
                        Text("Mis publicaciones")
                        array216(data,"own").forEach{r->
                            Text(label216(r.optString("profile"))+" · "+r.optString("state"))
                            if(r.optString("state")=="active")TextButton(enabled=!busy,onClick={pending=JSONObject().put("action","archive").put("id",r.getLong("id")).put("revision",r.getInt("revision"))}){Text("Archivar")}
                        }
                        HorizontalDivider()
                        Text("Perfiles de la comunidad")
                        array216(data,"rows").forEach{r->
                            Text(label216(r.optString("profile"))+" · "+r.optInt("min_pay_cents")+" ¢ mínimos · "+r.optInt("min_mile_cents")+" ¢/mi · "+r.optInt("max_miles")+" mi")
                        }
                        val cursor=data?.optLong("next",0L)?:0L
                        if(cursor>0)OutlinedButton(enabled=!busy,onClick={load(after=cursor.toString())}){Text("Siguiente página")}
                    }
                    "challenge"->{
                        if(data?.optBoolean("completed")==true)Text("Reto semanal completado.")
                        else{
                            Text(data?.optString("question").orEmpty())
                            listOf("verify_before_action" to "Verificar antes de actuar","guess" to "Adivinar los datos","repeat_click" to "Pulsar repetidamente").forEach{(v,t)->
                                OutlinedButton(enabled=!busy,onClick={pending=JSONObject().put("answer",v)}){Text(t)}
                            }
                        }
                        val participants=data?.optInt("clanCompleted",-1)?:-1
                        Text(if(participants>=3)"Participantes de tu clan: "+participants else "Sin agregado disponible (mínimo tres).")
                    }
                    "fleet"->{
                        Picker216("Vehículo",slot,(1..8).map{it.toString()}){slot=it}
                        Picker216("Tipo",vehicle,strings216(data,"types")){vehicle=it}
                        OutlinedTextField(value=odometer,onValueChange={odometer=it.take(7)},label={Text("Odómetro (millas)")},modifier=Modifier.fillMaxWidth())
                        OutlinedTextField(value=maintenance,onValueChange={maintenance=it.take(7)},label={Text("Próximo servicio (millas)")},modifier=Modifier.fillMaxWidth())
                        val o=odometer.toIntOrNull();val m=maintenance.toIntOrNull()
                        Button(enabled=!busy&&vehicle.isNotBlank()&&o!=null&&o in 0..1000000&&m!=null&&m in 0..1000000,onClick={pending=JSONObject().put("action","save").put("slot",slot.toInt()).put("type",vehicle).put("odometer",o).put("maintenanceAt",m)}){Text("Guardar vehículo")}
                        array216(data,"vehicles").forEach{r->
                            val next=r.optInt("maintenance_at");val current=r.optInt("odometer")
                            Text("#"+r.optInt("slot")+" · "+label216(r.optString("type"))+" · "+current+" mi")
                            Text(if(next<=0)"Servicio sin programar" else if(next<=current)"Servicio pendiente" else "Servicio en "+(next-current)+" mi")
                            TextButton(enabled=!busy,onClick={pending=JSONObject().put("action","delete").put("slot",r.optInt("slot"))}){Text("Eliminar vehículo")}
                        }
                    }
                    else->{
                        val membership=data?.optJSONObject("membership")
                        Text("Plan: "+(membership?.optString("tier")?:"none"))
                        Text(if(membership?.optBoolean("active")==true)"Membresía activa" else "Sin membresía activa")
                        Text("Diario cifrado, intercambio de filtros, entrenamiento e inventario: disponibles con sesión.")
                        Text("Compras, créditos y transferencias nuevas: no disponibles.")
                    }
                }
            }
        }
    }
    pending?.let{b->AlertDialog(onDismissRequest={pending=null},title={Text("Confirmar")},text={Text(if(kind=="filters")"Esta acción cambia la visibilidad de un perfil, no tus filtros activos." else if(kind=="challenge")"Registrar la respuesta del reto." else "Modificar únicamente el vehículo de tu cuenta.")},confirmButton={TextButton(onClick={pending=null;load(b)}){Text("Confirmar")}},dismissButton={TextButton(onClick={pending=null}){Text("Cancelar")}})}
}

@Composable
fun Thermal216Card(surface:Color,textColor:Color){
    val context=LocalContext.current
    var status by remember{mutableStateOf<Int?>(null)}
    var sampled by remember{mutableStateOf(false)}
    Card(colors=CardDefaults.cardColors(containerColor=surface,contentColor=textColor)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Estado térmico del teléfono",style=MaterialTheme.typography.titleLarge)
            Text("Consulta manual de Android; sin sondeo en segundo plano ni modificaciones automáticas.")
            OutlinedButton(onClick={
                status=if(Build.VERSION.SDK_INT>=29)runCatching{context.getSystemService(PowerManager::class.java)?.currentThermalStatus}.getOrNull() else null
                sampled=true
            }){Text("Consultar temperatura")}
            if(sampled)Text(when(status){
                0->"Normal";1->"Leve";2->"Moderado";3->"Severo: reduce la carga cuando sea seguro";4,5,6->"Crítico: pausa el trabajo de la app cuando sea seguro";else->"Estado no disponible"
            })
        }
    }
}
