package com.dashpilotauto.app.service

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
