package com.dashpilotauto.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.dashpilotauto.app.data.AppPrefs
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TaxCsvExporterCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val history by AppPrefs.historyRecords.collectAsState()
    val manualExpenses by AppPrefs.manualExpensesAndWearFlow.collectAsState()

    val accepted = remember(history) { history.filter { it.accepted } }
    val grossIncome = remember(accepted) { accepted.sumOf { it.payout } }
    val totalMiles = remember(accepted) { accepted.sumOf { it.miles } }
    val irsRatePerMile = 0.70
    val irsDeduction = totalMiles * irsRatePerMile
    val estimatedTaxable = (grossIncome - maxOf(irsDeduction, manualExpenses)).coerceAtLeast(0.0)

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Exportador Fiscal CSV (IRS / Impuestos)",
                color = textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                "Resumen listo para tu contador con ingresos, millas y deducción estándar IRS ($0.70/mi).",
                color = textSecondary,
                fontSize = 12.sp
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Ingresos Brutos", color = textSecondary, fontSize = 11.sp)
                    Text("$${"%.2f".format(grossIncome)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Millas (${accepted.size} ord)", color = textSecondary, fontSize = 11.sp)
                    Text("${"%.1f".format(totalMiles)} mi", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Deducción IRS", color = textSecondary, fontSize = 11.sp)
                    Text("-$${"%.2f".format(irsDeduction)}", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            Text(
                "Gastos manuales: $${"%.2f".format(manualExpenses)}  •  Base gravable estimada: $${"%.2f".format(estimatedTaxable)}",
                color = textSecondary,
                fontSize = 11.sp
            )

            Button(
                onClick = {
                    runCatching {
                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                        val fileTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        val sb = StringBuilder()
                        sb.appendLine("Fecha,Plataforma,Restaurante,Pago_USD,Millas,Minutos,Base_Pay,Propina,Estado")
                        accepted.forEach { r ->
                            val cleanMerch = r.merchant.replace(",", " ").replace("\n", " ").replace("\r", " ")
                            sb.appendLine(
                                "${sdf.format(Date(r.timestampMs))},${r.platformApp},$cleanMerch,${"%.2f".format(r.payout)},${"%.2f".format(r.miles)},${r.minutes},${"%.2f".format(r.basePay ?: 0.0)},${"%.2f".format(r.tipAmount ?: 0.0)},ACEPTADA"
                            )
                        }
                        sb.appendLine("")
                        sb.appendLine("RESUMEN FISCAL,Ingresos_Brutos,Millas_Totales,Deduccion_IRS_0.70,Gastos_Manuales,Base_Gravable_Est")
                        sb.appendLine("TOTAL,${"%.2f".format(grossIncome)},${"%.2f".format(totalMiles)},${"%.2f".format(irsDeduction)},${"%.2f".format(manualExpenses)},${"%.2f".format(estimatedTaxable)}")

                        val csvFile = File(context.cacheDir, "DashPilot_Fiscal_$fileTag.csv")
                        csvFile.writeText(sb.toString(), Charsets.UTF_8)

                        val uri = runCatching {
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)
                        }.getOrNull()

                        val shareIntent = if (uri != null) {
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "Reporte Fiscal DashPilotAuto ($fileTag)")
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        } else {
                            Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Reporte Fiscal DashPilotAuto ($fileTag)")
                                putExtra(Intent.EXTRA_TEXT, sb.toString())
                            }
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Exportar Reporte Fiscal CSV"))
                    }.onFailure {
                        Toast.makeText(context, "No se pudo exportar CSV: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Exportar y Compartir Reporte CSV", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
