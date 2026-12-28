package com.dashpilotauto.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.dashpilotauto.app.data.AppPrefs
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAX_PREFS = "dp_tax_exporter_prefs"
private const val KEY_IRS_RATE = "irs_rate_per_mile"
private const val KEY_EXTRA_MILES = "extra_business_miles"

private enum class TaxDateRange(val label: String) {
    MONTH("Este mes"),
    YEAR("Este año"),
    ALL("Todo")
}

@Composable
fun TaxCsvExporterCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(TAX_PREFS, Context.MODE_PRIVATE) }
    val history by AppPrefs.historyRecords.collectAsState()
    val savedExpenses by AppPrefs.dailyExpensesFlow.collectAsState()

    var selectedRange by remember { mutableStateOf(TaxDateRange.MONTH) }
    var irsRateText by remember {
        val saved = prefs.getFloat(KEY_IRS_RATE, 0.70f).toDouble()
        mutableStateOf(String.format(Locale.US, "%.2f", saved))
    }
    var extraMilesText by remember {
        val saved = prefs.getFloat(KEY_EXTRA_MILES, 0f).toDouble()
        mutableStateOf(if (saved > 0.0) String.format(Locale.US, "%.1f", saved) else "")
    }

    val irsRatePerMile = irsRateText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 5.0) ?: 0.70
    val extraMiles = extraMilesText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 100_000.0) ?: 0.0

    val rangeStartMs = remember(selectedRange) {
        when (selectedRange) {
            TaxDateRange.ALL -> 0L
            TaxDateRange.MONTH -> Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            TaxDateRange.YEAR -> Calendar.getInstance().apply {
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
    }

    val manualExpenses = remember(savedExpenses, rangeStartMs) { savedExpenses.filter { it.dateMillis >= rangeStartMs }.sumOf { it.totalAmount } }
    val accepted = remember(history, rangeStartMs) {
        history.filter { it.accepted && it.timestampMs >= rangeStartMs }
    }
    val grossIncome = remember(accepted) { accepted.sumOf { it.payout } }
    val orderMiles = remember(accepted) { accepted.sumOf { it.miles } }
    val totalMiles = orderMiles + extraMiles
    val irsDeduction = totalMiles * irsRatePerMile
    val estimatedTaxable = (grossIncome - manualExpenses)

    fun saveRate(raw: String) {
        irsRateText = raw
        raw.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 5.0)?.let { v ->
            prefs.edit().putFloat(KEY_IRS_RATE, v.toFloat()).apply()
        }
    }

    fun saveExtraMiles(raw: String) {
        extraMilesText = raw
        val v = raw.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 100_000.0) ?: 0.0
        prefs.edit().putFloat(KEY_EXTRA_MILES, v.toFloat()).apply()
    }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Exportador histórico PDF / CSV",
                color = textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                "Ofertas aceptadas (no ingresos cobrados), millas estimadas y tarifa de escenario configurable ($${String.format(Locale.US, "%.2f", irsRatePerMile)}/mi).",
                color = textSecondary,
                fontSize = 12.sp
            )

            // Selector de rango de fechas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaxDateRange.values().forEach { range ->
                    val active = selectedRange == range
                    OutlinedButton(
                        onClick = { selectedRange = range },
                        modifier = Modifier.weight(1f).height(34.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (active) primaryAccent else textSecondary.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (active) primaryAccent.copy(alpha = 0.18f) else Color.Transparent
                        )
                    ) {
                        Text(
                            range.label,
                            color = if (active) textPrimary else textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Tarifa IRS dinámica + Millas extra / en vacío
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = irsRateText,
                    onValueChange = { saveRate(it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6)) },
                    label = { Text("Tarifa de escenario $/mi", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = extraMilesText,
                    onValueChange = { saveExtraMiles(it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(8)) },
                    label = { Text("Millas extra/vacío", fontSize = 11.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            // Accesos rápidos de tarifa IRS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ejemplos:", color = textSecondary, fontSize = 11.sp)
                listOf("0.67", "0.70", "0.72").forEach { preset ->
                    TextButton(
                        onClick = { saveRate(preset) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("$$preset/mi", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Valor anunciado", color = textSecondary, fontSize = 11.sp)
                    Text("$${String.format(Locale.US, "%.2f", grossIncome)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Millas (${accepted.size} ord)", color = textSecondary, fontSize = 11.sp)
                    Text("${String.format(Locale.US, "%.1f", totalMiles)} mi", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Millaje × tarifa", color = textSecondary, fontSize = 11.sp)
                    Text("$${String.format(Locale.US, "%.2f", irsDeduction)}", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Text(
                "Millas órdenes: ${String.format(Locale.US, "%.1f", orderMiles)} mi • Extra: ${String.format(Locale.US, "%.1f", extraMiles)} mi • Gastos registrados: $${String.format(Locale.US, "%.2f", manualExpenses)} • Saldo simulado tras gastos: $${String.format(Locale.US, "%.2f", estimatedTaxable)}",
                color = textSecondary,
                fontSize = 11.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        runCatching {
                            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                            val fileTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            val sb = StringBuilder()
                            sb.appendLine("Fecha,Plataforma,Restaurante,Pago_Anunciado_USD,Millas,Minutos,Base_Pay,Propina,Estado")
                            accepted.forEach { r ->
                                val cleanMerch = safeHistoryCsv211(r.merchant)
                                sb.appendLine(
                                    "${sdf.format(Date(r.timestampMs))},${safeHistoryCsv211(r.platformApp)},$cleanMerch,${String.format(Locale.US, "%.2f", r.payout)},${String.format(Locale.US, "%.2f", r.miles)},${r.minutes},${r.basePay?.let { String.format(Locale.US, "%.2f", it) } ?: ""},${r.tipAmount?.let { String.format(Locale.US, "%.2f", it) } ?: ""},ACEPTADA"
                                )
                            }
                            sb.appendLine("")
                            sb.appendLine("RESUMEN_OPERATIVO,Rango,Valor_Anunciado,Millas_Ordenes,Millas_Extra,Millas_Totales,Tarifa_Escenario,Millas_x_Tarifa,Gastos_Registrados,Saldo_Simulado")
                            sb.appendLine(
                                "TOTAL,${selectedRange.label},${String.format(Locale.US, "%.2f", grossIncome)},${String.format(Locale.US, "%.2f", orderMiles)},${String.format(Locale.US, "%.2f", extraMiles)},${String.format(Locale.US, "%.2f", totalMiles)},${String.format(Locale.US, "%.3f", irsRatePerMile)},${String.format(Locale.US, "%.2f", irsDeduction)},${String.format(Locale.US, "%.2f", manualExpenses)},${String.format(Locale.US, "%.2f", estimatedTaxable)}"
                            )

                            val csvFile = File(context.cacheDir, "DashPilot_Historico_${fileTag}.csv")
                            csvFile.writeText(sb.toString(), Charsets.UTF_8)
                            shareTaxFile(context, csvFile, "text/csv", "Reporte histórico CSV DashPilotAuto ($fileTag)", sb.toString())
                        }.onFailure {
                            Toast.makeText(context, "No se pudo exportar CSV: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Exportar CSV", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = {
                        runCatching {
                            val fileTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            val pdfFile = File(context.cacheDir, "DashPilot_Historico_${fileTag}.pdf")
                            generateTaxPdfReport(
                                outFile = pdfFile,
                                rangeLabel = selectedRange.label,
                                grossIncome = grossIncome,
                                orderMiles = orderMiles,
                                extraMiles = extraMiles,
                                totalMiles = totalMiles,
                                irsRate = irsRatePerMile,
                                irsDeduction = irsDeduction,
                                manualExpenses = manualExpenses,
                                estimatedTaxable = estimatedTaxable,
                                rows = accepted.map { r ->
                                    TaxPdfRow(
                                        timestampMs = r.timestampMs,
                                        platform = r.platformApp,
                                        merchant = r.merchant,
                                        payout = r.payout,
                                        miles = r.miles,
                                        minutes = r.minutes
                                    )
                                }
                            )
                            shareTaxFile(context, pdfFile, "application/pdf", "Reporte histórico PDF DashPilotAuto ($fileTag)", null)
                        }.onFailure {
                            Toast.makeText(context, "No se pudo exportar PDF: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Exportar PDF", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

private data class TaxPdfRow(
    val timestampMs: Long,
    val platform: String,
    val merchant: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int
)

private fun shareTaxFile(
    context: Context,
    file: File,
    mimeType: String,
    subject: String,
    fallbackText: String?
) {
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()

    val shareIntent = if (uri != null) {
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } else if (fallbackText != null) {
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, fallbackText)
        }
    } else {
        throw IllegalStateException("FileProvider no disponible para compartir PDF.")
    }
    context.startActivity(Intent.createChooser(shareIntent, subject))
}

private fun generateTaxPdfReport(
    outFile: File,
    rangeLabel: String,
    grossIncome: Double,
    orderMiles: Double,
    extraMiles: Double,
    totalMiles: Double,
    irsRate: Double,
    irsDeduction: Double,
    manualExpenses: Double,
    estimatedTaxable: Double,
    rows: List<TaxPdfRow>
) {
    val pageWidth = 612
    val pageHeight = 792
    val margin = 36f
    val sdfDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    val generatedStr = sdfDate.format(Date())

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(15, 23, 42)
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(71, 85, 105)
        textSize = 10f
    }
    val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(2, 132, 199)
        textSize = 12f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(15, 23, 42)
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(30, 41, 59)
        textSize = 9.5f
    }
    val linePaint = Paint().apply {
        color = AndroidColor.rgb(203, 213, 225)
        strokeWidth = 1f
    }
    val boxPaint = Paint().apply {
        color = AndroidColor.rgb(241, 245, 249)
        style = Paint.Style.FILL
    }

    val pdf = PdfDocument()
    try {
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 44f

        // Encabezado
        canvas.drawText("DashPilotAuto — Reporte histórico de ofertas", margin, y, titlePaint)
        y += 16f
        canvas.drawText("Período: $rangeLabel  |  Generado: $generatedStr  |  Órdenes aceptadas: ${rows.size}", margin, y, subPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        // Caja de resumen fiscal
        canvas.drawRect(margin, y, pageWidth - margin, y + 106f, boxPaint)
        var sy = y + 18f
        canvas.drawText("RESUMEN DE OFERTAS (NO INGRESOS REALES)", margin + 10f, sy, sectionPaint)
        sy += 18f
        canvas.drawText("Valor anunciado: $${String.format(Locale.US, "%.2f", grossIncome)}", margin + 10f, sy, headerPaint)
        canvas.drawText("Tarifa de escenario: $${String.format(Locale.US, "%.2f", irsRate)}/mi", 320f, sy, headerPaint)
        sy += 16f
        canvas.drawText(
            "Millas Órdenes: ${String.format(Locale.US, "%.1f", orderMiles)} mi  +  Extra: ${String.format(Locale.US, "%.1f", extraMiles)} mi  =  ${String.format(Locale.US, "%.1f", totalMiles)} mi",
            margin + 10f,
            sy,
            bodyPaint
        )
        sy += 16f
        canvas.drawText("Millaje x tarifa: $${String.format(Locale.US, "%.2f", irsDeduction)}", margin + 10f, sy, bodyPaint)
        canvas.drawText("Gastos registrados: $${String.format(Locale.US, "%.2f", manualExpenses)}", 320f, sy, bodyPaint)
        sy += 18f
        canvas.drawText("Saldo simulado tras gastos: $${String.format(Locale.US, "%.2f", estimatedTaxable)}", margin + 10f, sy, headerPaint)
        y += 124f

        fun drawTableHeader() {
            canvas.drawText("DETALLE DE ÓRDENES ACEPTADAS (Página $pageNum)", margin, y, sectionPaint)
            y += 16f
            canvas.drawText("Fecha", margin, y, headerPaint)
            canvas.drawText("App", 136f, y, headerPaint)
            canvas.drawText("Tienda / Restaurante", 215f, y, headerPaint)
            canvas.drawText("Pago", 430f, y, headerPaint)
            canvas.drawText("Millas", 488f, y, headerPaint)
            canvas.drawText("Min", 542f, y, headerPaint)
            y += 6f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 14f
        }

        drawTableHeader()

        if (rows.isEmpty()) {
            canvas.drawText("No hay órdenes aceptadas registradas en el período seleccionado.", margin, y, bodyPaint)
        } else {
            for (row in rows) {
                if (y > pageHeight - 48f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 44f
                    drawTableHeader()
                }
                val dateTxt = sdfDate.format(Date(row.timestampMs))
                val appTxt = row.platform.ifBlank { "Delivery" }.take(12)
                val merchTxt = row.merchant.replace("\n", " ").trim().ifBlank { "Tienda" }.take(34)
                canvas.drawText(dateTxt, margin, y, bodyPaint)
                canvas.drawText(appTxt, 136f, y, bodyPaint)
                canvas.drawText(merchTxt, 215f, y, bodyPaint)
                canvas.drawText("$${String.format(Locale.US, "%.2f", row.payout)}", 430f, y, bodyPaint)
                canvas.drawText(String.format(Locale.US, "%.1f", row.miles), 488f, y, bodyPaint)
                canvas.drawText("${row.minutes}", 542f, y, bodyPaint)
                y += 15f
            }
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
    } finally {
        pdf.close()
    }
}

private fun safeHistoryCsv211(raw: String): String {
    val clean = raw.replace("\r", " ").replace("\n", " ").replace("\t", " ").trim()
    val value = if (clean.firstOrNull() in listOf('=', '+', '-', '@')) "'" + clean else clean
    return "\"" + value.replace("\"", "\"\"") + "\""
}
