package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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

    fun deleteSelectedGates(context: Context, indices: Set<Int>) {
        if (indices.isEmpty()) return
        for (idx in indices.sortedDescending()) {
            deleteGate(context, idx)
        }
    }

    fun deleteAllGates(context: Context, totalCount: Int) {
        if (totalCount <= 0) return
        try {
            val clearMethod = DashPilotStateHolder::class.java.declaredMethods.firstOrNull {
                it.name in listOf("clearAllGates", "deleteAllGates", "clearGates")
            }
            if (clearMethod != null) {
                clearMethod.isAccessible = true
                if (clearMethod.parameterCount == 1) {
                    clearMethod.invoke(DashPilotStateHolder, context)
                    return
                }
            }
        } catch (_: Exception) {}

        for (idx in (totalCount - 1) downTo 0) {
            deleteGate(context, idx)
        }
    }
}

@Composable
fun GateBulkSelectionBar(
    selectedCount: Int,
    totalCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onDeleteSelected: (Context) -> Unit,
    onDeleteAll: (Context) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalCount <= 0) return
    val ctx = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onToggleSelectAll,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = if (allSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = "Seleccionar todos",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (allSelected) "Deseleccionar todos" else "Seleccionar todos",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Text(
                text = "Seleccionados: $selectedCount / $totalCount",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF4B5563)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onDeleteSelected(ctx) },
                enabled = selectedCount > 0,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Eliminar seleccionados",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (selectedCount > 0) "Borrar ($selectedCount)" else "Borrar seleccionados",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            OutlinedButton(
                onClick = { onDeleteAll(ctx) },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF453A)),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = "Borrar todos los códigos",
                    tint = Color(0xFFFF453A),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Borrar todos",
                    color = Color(0xFFFF453A),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun GateEditDeleteActionsRow(
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onEditClick: (Context) -> Unit,
    onDeleteClick: (Context) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onToggleSelect,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = if (selected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                contentDescription = "Seleccionar código",
                tint = if (selected) Color(0xFF0A84FF) else Color(0xFF4B5563),
                modifier = Modifier.size(20.dp)
            )
        }

        OutlinedButton(
            onClick = { onEditClick(ctx) },
            shape = RoundedCornerShape(999.dp),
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
            shape = RoundedCornerShape(999.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A)),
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
