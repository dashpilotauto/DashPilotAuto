package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AutoMessageProSettings
import com.dashpilotauto.app.data.ProfessionalMessageLibrary
import com.dashpilotauto.app.data.ProfessionalMessage
import com.dashpilotauto.app.data.StudioLanguage
import com.dashpilotauto.app.data.MessageStage
import com.dashpilotauto.app.data.QuickMessageTemplate
import com.dashpilotauto.app.engine.*

@Composable
fun AutoMessageStageConfigCard() {

    val context = LocalContext.current
    val operation by com.dashpilotauto.app.data.RealOperationSettings.state.collectAsState()
    val simulatorProfile = context.packageName == "com.dashpilotauto.app.lab" ||
        (context.packageName == "com.dashpilotauto.app" && operation.simulatorEnabled)

    val templates by AppPrefs.messageTemplates.collectAsState()
    val catalog = remember {
        ProfessionalMessageLibrary.messages + ProfessionalMessage(
            "Llegada al destinatario",
            "Hi! I have arrived at your delivery location. Thank you!",
            "Hola, ya llegué a tu ubicación de entrega. ¡Gracias!",
            "Utiliza antes de completar la entrega."
        )
    }
    var importStatus by rememberSaveable { mutableStateOf("") }
    val postDeliveryBodies = remember(catalog) {
        catalog.filter { it.title == "Entrega completada" }
            .flatMap { listOf(it.english.trim(), it.spanish.trim()) }.toSet()
    }

    fun importCatalog() {
        val existing = AppPrefs.messageTemplates.value
        val ids = existing.map { it.id }.toMutableSet()
        val bodies = existing.map { it.body.trim() }.toMutableSet()
        var id = System.currentTimeMillis()
        var added = 0
        catalog.forEach { item ->
            StudioLanguage.values().forEach { language ->
                val body = item.body(language).trim()
                if (body.isNotBlank() && body !in bodies) {
                    while (id in ids) id++
                    val title = (if (language == StudioLanguage.ENGLISH) "EN - " else "ES - ") + item.title
                    AppPrefs.upsertMessageTemplate(context, QuickMessageTemplate(
                        id = id, title = title, body = body,
                        stage = MessageStage.QUICK_ONLY, enabled = true
                    ))
                    ids.add(id)
                    bodies.add(body)
                    added++
                }
            }
        }
        importStatus = if (added == 0) "La biblioteca ya está guardada."
            else "$added plantillas nuevas guardadas."
    }

    var rules by remember(context) {
        mutableStateOf(
            AutoMessageProSettings.readAll(context)
        )
    }

    var waitMinutes by remember(context) {
        mutableIntStateOf(
            AutoMessageProSettings.waitMinutes(context)
        )
    }

    var expanded by rememberSaveable {
        mutableStateOf(true)
    }

    var selectedIndex by rememberSaveable {
        mutableIntStateOf(0)
    }

    var stageMenu by remember {
        mutableStateOf(false)
    }

    var templateMenu by remember {
        mutableStateOf(false)
    }

    val stages = AutoMessageProStage.values()

    val stage = stages[
        selectedIndex.coerceIn(0, stages.lastIndex)
    ]

    val rule = rules[stage] ?: AutoMessageStageRule()

    val selectedTemplate = templates.firstOrNull {
        it.id == rule.templateId && it.enabled
    }

    fun update(value: AutoMessageStageRule) {
        AutoMessageProSettings.save(
            context, stage, value
        )

        rules = rules + (stage to value)
    }

    Card(modifier = Modifier.fillMaxWidth()) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Column(Modifier.weight(1f)) {

                    Text(
                        "Auto Messaging PRO",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "Configuracion de siete etapas",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                TextButton(
                    onClick = { expanded = !expanded }
                ) {
                    Text(if (expanded) "Ocultar" else "Ver")
                }
            }

            if (expanded) {
                Text(
                    if (simulatorProfile) "Motor de pruebas Dasher Sim Pro" else "Configuracion PRO",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleSmall
                )

                if (simulatorProfile) {
                    Text("Perfil LAB: sin plantilla asignada usa un texto de prueba en español.")
                    OutlinedButton(
                        onClick = {
                            for (item in stages) {
                                val existing = rules[item] ?: AutoMessageStageRule()
                                AutoMessageProSettings.save(context, item, existing.copy(enabled = true))
                            }
                            rules = AutoMessageProSettings.readAll(context)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Activar 7 reglas de prueba LAB")
                    }
                    Text("Activa también Mensajes automáticos y Pulsar Enviar en el menú Mensajes.")
                }

                stages.forEach { item ->

                    val itemRule =
                        rules[item] ?: AutoMessageStageRule()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Text(
                            item.label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )

                        Text(
                            when {
                                !itemRule.enabled -> "Desactivada"
                                simulatorProfile || templates.any { it.id == itemRule.templateId && it.enabled } -> "Configurada"
                                else -> "Falta plantilla"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                HorizontalDivider()

                Box {

                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { stageMenu = true }
                    ) {
                        Text(stage.label)
                    }

                    DropdownMenu(
                        expanded = stageMenu,
                        onDismissRequest = { stageMenu = false }
                    ) {

                        stages.forEachIndexed { index, item ->

                            DropdownMenuItem(
                                text = { Text(item.label) },
                                onClick = {
                                    selectedIndex = index
                                    stageMenu = false
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        "Habilitar regla PRO",
                        modifier = Modifier.weight(1f)
                    )

                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = {
                            update(rule.copy(enabled = it))
                        }
                    )
                }

                Text(
                    "Retraso: ${rule.delaySeconds} segundos"
                )

                Slider(
                    value = rule.delaySeconds.toFloat(),
                    onValueChange = {
                        update(
                            rule.copy(
                                delaySeconds = it.toInt()
                            )
                        )
                    },
                    valueRange = 0f..15f,
                    steps = 14
                )

                if (stage == AutoMessageProStage.WAITING) {

                    Text(
                        "Espera en restaurante: $waitMinutes min"
                    )

                    Slider(
                        value = waitMinutes.toFloat(),
                        onValueChange = {
                            waitMinutes = it.toInt()

                            AutoMessageProSettings.setWaitMinutes(
                                context, waitMinutes
                            )
                        },
                        valueRange = 5f..30f,
                        steps = 24
                    )
                }

                HorizontalDivider()

                Text(
                    "Plantilla seleccionada",
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    "${templates.count { it.enabled }} activas · ${catalog.size * 2} textos en la biblioteca",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = { importCatalog() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Importar biblioteca completa (EN / ES)") }
                if (importStatus.isNotBlank()) Text(importStatus, style = MaterialTheme.typography.bodySmall)
                Text(
                    "La importación agrega los textos que faltan sin borrar ni reactivar los existentes. " +
                        "Aparecerán también en la burbuja. Los textos de entrega ya completada son de uso manual.",
                    style = MaterialTheme.typography.bodySmall
                )

                Box {

                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { templateMenu = true }
                    ) {

                        Text(
                            selectedTemplate?.title
                                ?: "Seleccionar mensaje guardado"
                        )
                    }

                    DropdownMenu(
                        expanded = templateMenu,
                        onDismissRequest = {
                            templateMenu = false
                        }
                    ) {

                        DropdownMenuItem(
                            text = { Text("Sin plantilla") },
                            onClick = {
                                update(rule.copy(templateId = null))
                                templateMenu = false
                            }
                        )

                        templates
                            .forEach { template ->
                                val manualOnly = template.body.trim() in postDeliveryBodies

                                DropdownMenuItem(
                                    text = {
                                        Text(template.title + when {
                                            !template.enabled -> " (Desactivada)"
                                            manualOnly -> " (Solo manual)"
                                            else -> ""
                                        })
                                    },
                                    enabled = template.enabled && !manualOnly,
                                    onClick = {

                                        update(
                                            rule.copy(
                                                templateId =
                                                    template.id
                                            )
                                        )

                                        templateMenu = false
                                    }
                                )
                            }
                    }
                }

                selectedTemplate?.let { template ->

                    Surface(
                        color = MaterialTheme.colorScheme
                            .primaryContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {

                        Text(
                            template.body,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (
                    rule.templateId != null &&
                    selectedTemplate == null
                ) {
                    Text(
                        "Plantilla eliminada o desactivada.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text(
                    "Las reglas PRO se conservan al cerrar " +
                        "la aplicacion. Su activacion operativa " +
                        "esta pendiente de validar el chat real. " +
                        "Los ajustes anteriores no se modifican.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
