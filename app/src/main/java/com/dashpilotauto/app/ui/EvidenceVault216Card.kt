package com.dashpilotauto.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import com.dashpilotauto.app.data.EvidenceVault216
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EvidenceVault216Card(surface:Color,textColor:Color){
    val auth by AuthManager.state.collectAsState()
    if(!auth.isLoggedIn||auth.sessionToken.isBlank())return
    key(auth.email,auth.sessionToken){EvidenceVaultContent216(auth,surface,textColor)}
}
@Composable
private fun EvidenceVaultContent216(auth:AuthUiState,surface:Color,textColor:Color){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var open by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    var rows by remember{mutableStateOf<List<EvidenceVault216.Entry>>(emptyList())}
    var message by remember{mutableStateOf("")}
    var selected by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf("")}
    var action by remember{mutableStateOf("")}
    fun task(block:()->List<EvidenceVault216.Entry>){
        if(busy)return
        busy=true;message=""
        scope.launch{
            try{rows=withContext(Dispatchers.IO){block()};message="Operación completada."}
            catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.message?:"No se pudo completar."}
            finally{busy=false}
        }
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)task{EvidenceVault216.add(context,auth,uri)}
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        val name=selected;selected=""
        if(uri!=null&&name.isNotBlank())task{EvidenceVault216.export(context,auth,name,uri);EvidenceVault216.list(context,auth)}
    }
    Card(colors=CardDefaults.cardColors(containerColor=surface,contentColor=textColor)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Bóveda local de evidencias",style=MaterialTheme.typography.titleLarge)
            Text("PDF, JPG y PNG cifrados con Android Keystore. Hasta 12 archivos de 5 MB. No se suben al servidor ni se analizan con OCR.")
            OutlinedButton(enabled=!busy,onClick={open=!open;if(open)task{EvidenceVault216.list(context,auth)}}){Text(if(open)"Cerrar" else "Abrir")}
            if(open){
                Button(enabled=!busy&&rows.size<12,onClick={pick.launch(arrayOf("application/pdf","image/jpeg","image/png"))}){Text("Importar documento o foto")}
                if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(message.isNotBlank())Text(message)
                rows.forEachIndexed{i,r->
                    Text("Evidencia "+(i+1)+" · "+r.name.substringAfterLast(".").uppercase()+" · "+(r.bytes/1024)+" KB cifrados")
                    Row{
                        TextButton(enabled=!busy,onClick={confirm=r.name;action="export"}){Text("Exportar")}
                        TextButton(enabled=!busy,onClick={confirm=r.name;action="delete"}){Text("Eliminar")}
                    }
                }
                Text("Desinstalar o borrar los datos puede destruir la clave; conserva tus originales.")
            }
        }
    }
    if(confirm.isNotBlank())AlertDialog(onDismissRequest={confirm=""},title={Text("Confirmar")},text={Text(if(action=="export")"Se guardará una copia descifrada en el destino elegido; evita carpetas públicas." else "Eliminar permanentemente esta copia local.")},confirmButton={TextButton(onClick={
        val name=confirm;confirm=""
        if(action=="export"){selected=name;save.launch("evidencia-"+name)}else task{EvidenceVault216.remove(context,auth,name)}
    }){Text("Confirmar")}},dismissButton={TextButton(onClick={confirm=""}){Text("Cancelar")}})
}
