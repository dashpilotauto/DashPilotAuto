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
import com.dashpilotauto.app.engine.*

@Composable
fun AutoMessageStageConfigCard() {

    val context = LocalContext.current

    val templates by AppPrefs.messageTemplates.collectAsState()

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
        mutableStateOf(false)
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
                    if (context.packageName == "com.dashpilotauto.app.lab") "Motor de pruebas LAB" else "Configuracion PRO",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleSmall
                )

                if (context.packageName == "com.dashpilotauto.app.lab") {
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
                            if (itemRule.enabled) {
                                "Configurada"
                            } else {
                                "Desactivada"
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

                        templates.filter { it.enabled }
                            .forEach { template ->

                                DropdownMenuItem(
                                    text = { Text(template.title) },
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
