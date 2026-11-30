package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.DashPilotStateHolder

object GateCrudManager {
    fun editGate(
        context: Context,
        index: Int,
        address: String,
        code: String,
        lat: String,
        lng: String,
        note: String
    ) {
        try {
            val method = DashPilotStateHolder::class.java.declaredMethods.firstOrNull {
                it.name in listOf("updateGateEntryByIndex", "updateGate", "editGate")
            }
            if (method != null) {
                method.isAccessible = true
                when (method.parameterCount) {
                    7 -> method.invoke(DashPilotStateHolder, context, index, address.trim(), code.trim(), lat.trim(), lng.trim(), note.trim())
                    5 -> method.invoke(DashPilotStateHolder, context, index, address.trim(), code.trim(), note.trim())
                }
            }
        } catch (_: Exception) {}
    }

    fun deleteGate(context: Context, index: Int) {
        try {
            val method = DashPilotStateHolder::class.java.declaredMethods.firstOrNull {
                it.name in listOf("deleteGateEntryByIndex", "deleteGate", "removeGate")
            }
            if (method != null) {
                method.isAccessible = true
                method.invoke(DashPilotStateHolder, context, index)
            }
        } catch (_: Exception) {}
    }
}

@Composable
fun GateEditDeleteActionsRow(
    onEditClick: (Context) -> Unit,
    onDeleteClick: (Context) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { onEditClick(ctx) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "Editar portón",
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Editar",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }

        Button(
            onClick = { onDeleteClick(ctx) },
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Eliminar portón",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Eliminar",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
