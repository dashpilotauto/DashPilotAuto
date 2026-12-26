package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.MessageStage
import com.dashpilotauto.app.data.ProfessionalMessageLibrary
import com.dashpilotauto.app.data.QuickMessageTemplate
import com.dashpilotauto.app.data.StudioLanguage
import com.dashpilotauto.app.engine.MessageStudioEngine

@Composable
fun MessageStudioProCard(
    initiallyExpanded: Boolean = true
) {

    val context = LocalContext.current

    val library = ProfessionalMessageLibrary.messages
    val saved by AppPrefs.messageTemplates.collectAsState()

    var expanded by rememberSaveable {
        mutableStateOf(initiallyExpanded)
    }

    var languageName by rememberSaveable {
        mutableStateOf(StudioLanguage.ENGLISH.name)
    }

    val language = StudioLanguage.valueOf(languageName)

    var index by rememberSaveable {
        mutableIntStateOf(0)
    }

    val current = library[
        index.coerceIn(0, library.lastIndex)
    ]

    var title by rememberSaveable {
        mutableStateOf("EN - " + library.first().title)
    }

    var body by rememberSaveable {
        mutableStateOf(library.first().english)
    }

    var status by remember {
        mutableStateOf("")
    }

    var menuOpen by remember {
        mutableStateOf(false)
    }

    fun load(
        itemIndex: Int,
        selectedLanguage: StudioLanguage
    ) {

        val selected = library[
            itemIndex.coerceIn(0, library.lastIndex)
        ]

        index = itemIndex
        languageName = selectedLanguage.name

        val prefix = if (
            selectedLanguage == StudioLanguage.ENGLISH
        ) "EN - " else "ES - "

        title = prefix + selected.title
        body = selected.body(selectedLanguage)
        status = ""
    }

    val validation = remember(title, body) {
        MessageStudioEngine.validate(title, body)
    }

    val preview = remember(body) {
        MessageStudioEngine.preview(body)
    }

    val duplicate = remember(saved, title, body) {
        MessageStudioEngine.isDuplicate(
            title,
            body,
            saved.map { it.title to it.body }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {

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
                        "Message Studio PRO",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text(
                        "${library.size * 2} plantillas bilingües",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    StudioLanguage.values().forEach { lang ->

                        FilterChip(
                            selected = language == lang,
                            onClick = {
                                if (language != lang) {
                                    languageName = lang.name
                                    status =
                                        "Idioma seleccionado. Pulsa " +
                                        "Cargar plantilla para reemplazar " +
                                        "el texto actual."
                                }
                            },
                            label = { Text(lang.label) }
                        )
                    }
                }

                Text(
                    "Situación",
                    style = MaterialTheme.typography.titleSmall
                )

                Box {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { menuOpen = true }
                    ) {
                        Text(current.title)
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {

                        library.forEachIndexed { i, item ->

                            DropdownMenuItem(
                                text = { Text(item.title) },
                                onClick = {
                                    index = i
                                    menuOpen = false
                                    status =
                                        "Pulsa Cargar plantilla " +
                                        "para aplicar la selección."
                                }
                            )
                        }
                    }
                }

                Text(
                    current.instruction,
                    style = MaterialTheme.typography.bodySmall
                )

                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { load(index, language) }
                ) {
                    Text("Cargar plantilla")
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        status = ""
                    },
                    label = { Text("Título") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = body,
                    onValueChange = {
                        body = it
                        status = ""
                    },
                    label = { Text("Mensaje") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    "${body.length}/${MessageStudioEngine.MAX_BODY}",
                    style = MaterialTheme.typography.labelSmall
                )

                Row(
                    horizontalArrangement =
                        Arrangement.spacedBy(8.dp)
                ) {

                    OutlinedButton(
                        onClick = {
                            body += " {cliente}"
                            status = ""
                        }
                    ) {
                        Text("+ Cliente")
                    }

                    OutlinedButton(
                        onClick = {
                            body += " {tienda}"
                            status = ""
                        }
                    ) {
                        Text("+ Tienda")
                    }
                }

                Text(
                    "Coloca las variables en la posición adecuada " +
                        "dentro del mensaje.",
                    style = MaterialTheme.typography.bodySmall
                )

                HorizontalDivider()

                Text(
                    "Vista previa con datos ficticios",
                    style = MaterialTheme.typography.titleSmall
                )

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        preview.ifBlank {
                            "El mensaje aparecerá aquí."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        color =
                            MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                validation.errors.forEach { error ->
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (duplicate) {
                    Text(
                        "Ya existe un mensaje con este título " +
                            "o contenido.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = validation.valid &&
                        !validation.hasVariables,
                    onClick = {
                        status = runCatching {

                            val clipboard =
                                context.getSystemService(
                                    Context.CLIPBOARD_SERVICE
                                ) as ClipboardManager

                            clipboard.setPrimaryClip(
                                ClipData.newPlainText(
                                    "DashPilot Mensaje",
                                    body.trim()
                                )
                            )

                            "Texto copiado. No se ha enviado."

                        }.getOrElse {
                            "No se pudo copiar el texto."
                        }
                    }
                ) {
                    Text("Copiar solamente")
                }

                if (validation.hasVariables) {
                    Text(
                        "Los mensajes con variables se guardan " +
                            "como plantillas. La copia de la vista " +
                            "previa está desactivada para evitar " +
                            "copiar nombres ficticios.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = validation.valid && !duplicate,
                    onClick = {

                        val result = runCatching {

                            AppPrefs.init(context)

                            val existing =
                                AppPrefs.messageTemplates.value

                            val repeated =
                                MessageStudioEngine.isDuplicate(
                                    title,
                                    body,
                                    existing.map {
                                        it.title to it.body
                                    }
                                )

                            if (repeated) {

                                "La plantilla ya existe."

                            } else {

                                val ids = existing
                                    .map { it.id }
                                    .toSet()

                                var id =
                                    System.currentTimeMillis()

                                while (id in ids) {
                                    id++
                                }

                                AppPrefs.upsertMessageTemplate(
                                    context,
                                    QuickMessageTemplate(
                                        id = id,
                                        title = title.trim(),
                                        body = body.trim(),
                                        stage = MessageStage.QUICK_ONLY,
                                        enabled = true
                                    )
                                )

                                "Guardado como texto rápido. " +
                                    "No se ha enviado."
                            }

                        }.getOrElse {
                            "No se pudo guardar el mensaje."
                        }

                        status = result
                    }
                ) {
                    Text("Guardar en mensajes rápidos")
                }

                if (status.isNotBlank()) {
                    Text(
                        status,
                        color =
                            MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Text(
                    "Biblioteca compartida: ${saved.size} mensajes guardados.",
                    style = MaterialTheme.typography.bodySmall
                )

                Text(
                    "Guardar una plantilla no ejecuta un envío. " +
                        "Podrás utilizarla posteriormente desde " +
                        "los controles de mensajes existentes. " +
                        "Verifica la situación real antes de utilizarla.",
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
