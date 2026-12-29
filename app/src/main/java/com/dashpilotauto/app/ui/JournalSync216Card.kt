package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.billing.Community212Client
import com.dashpilotauto.app.data.FieldJournal215R2
import com.dashpilotauto.app.engine.PrivateBackup216
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun JournalSync216Card(surface:Color,textColor:Color){
    val auth by AuthManager.state.collectAsState()
    if(!auth.isLoggedIn||auth.sessionToken.isBlank())return
    key(auth.email,auth.sessionToken){JournalSyncContent216(auth,surface,textColor)}
}
@Composable
private fun JournalSyncContent216(auth:AuthUiState,surface:Color,textColor:Color){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var open by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var password by remember{mutableStateOf("")}
    var remote by remember{mutableStateOf<JSONObject?>(null)}
    var pending by remember{mutableStateOf("")}
    val route="/user/journal-sync-216"
    fun run(action:String){
        if(busy)return
        val pass=password.toCharArray()
        password="";busy=true;message=""
        scope.launch {
            try{
                if(action=="refresh"){
                    remote=Community212Client.call(auth,route)
                    message="Copia consultada."
                }else{
                    val current=checkNotNull(remote){"Consulta primero la copia."}
                    val expected=if(current.isNull("revision"))JSONObject.NULL else current.getString("revision")
                    if(action=="save"){
                        val envelope=withContext(Dispatchers.IO){
                            val a=JSONArray()
                            FieldJournal215R2.read(context,auth).forEach{r->a.put(JSONObject().put("id",r.id).put("kind",r.kind).put("note",r.note).put("value",r.value).put("time",r.timestamp))}
                            val bytes=a.toString().toByteArray(Charsets.UTF_8)
                            try { PrivateBackup216.encrypt(bytes,pass,auth.email) } finally { bytes.fill(0) }
                        }
                        Community212Client.call(auth,route,JSONObject().put("action","save").put("expectedRevision",expected).put("confirm",true).put("envelope",JSONObject().put("v",1).put("kdf",PrivateBackup216.KDF).put("salt",envelope.salt).put("iv",envelope.iv).put("data",envelope.data)))
                        remote=Community212Client.call(auth,route)
                        message="Copia cifrada guardada."
                    }else if(action=="restore"){
                        val e=current.getJSONObject("envelope")
                        require(e.getInt("v")==1 && e.getString("kdf")==PrivateBackup216.KDF)
                        val count=withContext(Dispatchers.IO){
                            val raw=PrivateBackup216.decrypt(PrivateBackup216.Envelope(e.getString("salt"),e.getString("iv"),e.getString("data")),pass,auth.email)
                            try {
                                val a=JSONArray(raw.toString(Charsets.UTF_8));require(a.length()<=300)
                                val incoming=List(a.length()){i->val o=a.getJSONObject(i);FieldJournal215R2.Row(o.getString("id"),o.getString("kind"),o.getString("note"),o.getString("value"),o.getLong("time"))}
                                FieldJournal215R2.mergeEncryptedBackup(context,auth,incoming).size
                            }finally{raw.fill(0)}
                        }
                        message="Diario combinado: "+count+" registros. Vuelve a abrir el diario."
                    }else if(action=="delete"){
                        Community212Client.call(auth,route,JSONObject().put("action","delete").put("expectedRevision",expected).put("confirm",true))
                        remote=Community212Client.call(auth,route)
                        message="Copia remota eliminada; diario local intacto."
                    }
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){message=if(action=="restore")"No se pudo descifrar o combinar. Comprueba la frase y los registros; no se borró el diario." else (e.message?:"No se pudo completar.");if(action!="restore")remote=null}
            finally{pass.fill('\u0000');busy=false}
        }
    }
    Card(colors=CardDefaults.cardColors(containerColor=surface,contentColor=textColor)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text("Copia privada del diario",style=MaterialTheme.typography.titleLarge)
            Text("Cifrado AES-GCM antes de enviar. Usa una frase distinta de tu contraseña; no se puede recuperar si la olvidas.")
            OutlinedButton(enabled=!busy,onClick={open=!open;if(open)run("refresh")}){Text(if(open)"Cerrar" else "Abrir sincronización")}
            if(open){
                val ready=remote!=null
                val exists=remote?.optJSONObject("envelope")!=null
                Text(if(!ready)"Copia sin consultar" else if(exists)"Copia cifrada disponible" else "Sin copia remota")
                OutlinedButton(enabled=!busy,onClick={run("refresh")}){Text("Consultar estado")}
                OutlinedTextField(value=password,onValueChange={password=it.take(128)},label={Text("Frase de cifrado (12 o más caracteres)")},visualTransformation=PasswordVisualTransformation(),singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                Button(enabled=ready&&!busy&&password.length>=12,onClick={pending="save"}){Text("Guardar copia del diario")}
                OutlinedButton(enabled=ready&&exists&&!busy&&password.length>=12,onClick={pending="restore"}){Text("Descifrar y combinar")}
                TextButton(enabled=ready&&exists&&!busy,onClick={pending="delete"}){Text("Eliminar copia remota")}
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(message.isNotBlank())Text(message)
                Text("Solo incluye el diario manual. No transfiere contraseñas, licencias, fotos, historial automático ni ajustes de autoclick.")
            }
        }
    }
    if(pending.isNotBlank())AlertDialog(onDismissRequest={pending=""},title={Text("Confirmar operación")},text={Text(when(pending){"save"->"Reemplazar la copia remota por una copia del diario actual. Combina primero si hay datos de otro dispositivo.";"restore"->"Agregar registros sin duplicarlos ni sobrescribir los existentes." ;else->"Eliminar la copia remota. Los respaldos históricos del servidor pueden persistir durante su retención."})},confirmButton={TextButton(onClick={val p=pending;pending="";run(p)}){Text("Confirmar")}},dismissButton={TextButton(onClick={pending=""}){Text("Cancelar")}})
}
