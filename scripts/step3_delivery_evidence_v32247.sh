#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_step3_delivery_evidence() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Crear módulo independiente DeliveryEvidenceManager.kt
evidence_path = Path("app/src/main/java/com/dashpilotauto/app/service/DeliveryEvidenceManager.kt")
evidence_path.parent.mkdir(parents=True, exist_ok=True)
evidence_code = '''package com.dashpilotauto.app.service

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EvidenceRecord(
    val uriString: String,
    val timestampText: String,
    val gpsText: String,
    val labelText: String
)

object DeliveryEvidenceManager {
    @Volatile
    var lastEvidence: EvidenceRecord? = null
        private set

    @Volatile
    var capturedCount: Int = 0
        private set

    fun resolveBestGpsText(context: Context): String {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            return "GPS: Sin permiso de ubicación"
        }

        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return "GPS: No disponible"
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var best: Location? = null
            for (provider in providers) {
                @Suppress("MissingPermission")
                val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
                if (best == null || loc.time > best.time) {
                    best = loc
                }
            }
            if (best != null) {
                String.format(
                    Locale.US,
                    "GPS: %.5f, %.5f (±%.0fm)",
                    best.latitude,
                    best.longitude,
                    best.accuracy
                )
            } else {
                "GPS: Señal en espera"
            }
        } catch (_: Throwable) {
            "GPS: No disponible"
        }
    }

    fun stampAndSaveEvidence(
        context: Context,
        sourceBitmap: Bitmap,
        storeName: String = "",
        customerName: String = ""
    ): EvidenceRecord? {
        val now = Date()
        val stampFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val fileFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        val timestampText = stampFmt.format(now)
        val gpsText = resolveBestGpsText(context)

        val cleanStore = storeName.trim().takeIf { it.isNotBlank() && it != "Buscando ofertas" }
        val cleanCustomer = customerName.trim().takeIf { it.isNotBlank() && it != "Sin detectar" }
        val orderLine = listOfNotNull(
            cleanStore?.let { "Tienda: $it" },
            cleanCustomer?.let { "Cliente: $it" }
        ).joinToString(" • ").ifBlank { "Entrega verificada en ruta" }

        val mutable = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()

        val textSize = (w * 0.032f).coerceIn(22f, 54f)
        val padding = textSize * 0.75f
        val lineHeight = textSize * 1.32f
        val bannerHeight = (lineHeight * 3f) + (padding * 1.6f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 10, 15, 28)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, (h - bannerHeight).coerceAtLeast(0f), w, h, bgPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(56, 189, 248)
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize * 0.92f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val baseY = (h - bannerHeight + padding + textSize).coerceAtLeast(textSize)
        canvas.drawText("DashPilotAuto EVIDENCIA • $timestampText", padding, baseY, titlePaint)
        canvas.drawText(gpsText, padding, baseY + lineHeight, bodyPaint)
        canvas.drawText(orderLine, padding, baseY + (lineHeight * 2f), bodyPaint)

        val fileName = "DashPilot_Evidencia_${fileFmt.format(now)}.jpg"
        val savedUri = saveBitmapToGallery(context, mutable, fileName) ?: return null

        val record = EvidenceRecord(
            uriString = savedUri.toString(),
            timestampText = timestampText,
            gpsText = gpsText,
            labelText = orderLine
        )
        lastEvidence = record
        capturedCount += 1
        return record
    }

    private fun saveBitmapToGallery(context: Context, bitmap: Bitmap, fileName: String): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/DashPilotEvidence"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "DashPilotEvidence"
                )
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                Uri.fromFile(outFile)
            }
        } catch (_: Throwable) {
            null
        }
    }
}
'''
evidence_path.write_text(evidence_code, encoding="utf-8")

# 2. Agregar preferencia deliveryEvidenceAutoStamp en AppPrefs.kt
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
if prefs_path.exists():
    ptxt = prefs_path.read_text(encoding="utf-8")
    if "deliveryEvidenceAutoStamp" not in ptxt:
        if "import androidx.compose.runtime.mutableStateOf" not in ptxt:
            ptxt = ptxt.replace(
                "package com.dashpilotauto.app.data",
                "package com.dashpilotauto.app.data\n\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.setValue"
            )
        ptxt = re.sub(
            r"(object AppPrefs\s*\{)",
            r"\1\n    var deliveryEvidenceAutoStamp by mutableStateOf(true)\n",
            ptxt,
            count=1
        )
        prefs_path.write_text(ptxt, encoding="utf-8")

# 3. Agregar tarjeta DeliveryEvidenceCard() en DashPilotScreen.kt
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")
    if "DeliveryEvidenceCard" not in stxt:
        card_composable = '''
@Composable
private fun DeliveryEvidenceCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp
    val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
    val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(
                context = context,
                sourceBitmap = bitmap
            )
            if (saved != null) {
                android.widget.Toast.makeText(
                    context,
                    "Evidencia guardada (${saved.timestampText})",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else {
                android.widget.Toast.makeText(
                    context,
                    "No se pudo guardar la foto de evidencia",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Evidencia de Entrega (Foto + GPS)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Álbum: Pictures/DashPilotEvidence • Capturas: $count",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (lastEv != null) {
                    "Última: ${lastEv.timestampText} • ${lastEv.gpsText}"
                } else {
                    "Sin evidencias capturadas en esta sesión"
                },
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Activa primero el grabador de evidencia",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF38BDF8),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tomar Foto de Evidencia con Hora y GPS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
'''
        stxt = stxt.rstrip() + "\n" + card_composable + "\n"

        main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+DashPilotScreen\s*\([^)]*\)\s*\{)", stxt)
        if main_fn:
            idx = main_fn.end()
            stxt = stxt[:idx] + "\n    DeliveryEvidenceCard()" + stxt[idx:]

        screen_path.write_text(stxt, encoding="utf-8")
PYEOF
}

log_green "[ 20%] Aplicando Paso 3: Grabador de Evidencia de Entrega con Foto, Hora y GPS..."
git add -A
git commit -m "BACKUP before v3.22.47 Step 3 DeliveryEvidenceManager" || true
apply_step3_delivery_evidence

BUILD_LOG="/tmp/dashpilot_v32247_build.log"
COMPILED=0

for attempt in 1 2 3; do
  log_green "[ 50%] Compilando proyecto (intento ${attempt}/3)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  cat "$BUILD_LOG"
  log_green "Error de compilación detectado en el intento ${attempt}."
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar el Paso 3."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.47 (32247)..."
bash scripts/build_and_publish_release.sh "3.22.47" "32247" "Paso 3: Grabador de Evidencia de Entrega con sello de agua (fecha/hora exacta, coordenadas GPS y álbum DashPilotEvidence)."

log_green "[100%] Build succesfull"
