package com.dashpilotauto.app.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class ShiftFilterPreset(
    val id: String,
    val label: String,
    val emoji: String,
    val minPay: Double,
    val minDpm: Double,
    val maxMiles: Double
)

data class MasterConfigState(
    val activePresetId: String = "PEAK",
    val presets: List<ShiftFilterPreset> = listOf(
        ShiftFilterPreset("MORNING", "Mañana", "☀️", 6.00, 1.60, 7.0),
        ShiftFilterPreset("PEAK", "Hora Pico", "🔥", 8.50, 2.10, 6.0),
        ShiftFilterPreset("RAIN", "Lluvia/Noche", "🌧️", 10.00, 2.50, 5.5)
    ),
    val carBluetoothAutoEnabled: Boolean = false,
    val carBluetoothName: String = "Toyota Corolla",
    val carAudioConnectedNow: Boolean = false,
    val lastBackupStatus: String = "Listo para exportar o restaurar todo tu progreso"
) {
    val activePreset: ShiftFilterPreset
        get() = presets.firstOrNull { it.id == activePresetId } ?: presets.first()
}

object MasterConfigAndBackupEngine {
    private const val PREFS_NAME = "dashpilot_master_cfg_v1"
    private val BACKUP_PREF_FILES = listOf(
        "dashpilot_gamification_v2",
        "dashpilot_promos_v1",
        "dashpilot_shift_motivation_v1",
        "dashpilot_order_intel_v1",
        "dashpilot_protection_v1",
        "dashpilot_autoclick_power_v1",
        PREFS_NAME
    )

    private val _state = MutableStateFlow(MasterConfigState())
    val state: StateFlow<MasterConfigState> = _state.asStateFlow()
    @Volatile private var initialized = false

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _state.value = _state.value.copy(
            activePresetId = p.getString("active_preset_id", "PEAK") ?: "PEAK",
            carBluetoothAutoEnabled = p.getBoolean("car_bt_auto", false),
            carBluetoothName = p.getString("car_bt_name", "Toyota Corolla") ?: "Toyota Corolla",
            carAudioConnectedNow = isCarBluetoothAudioConnected(context)
        )
        initialized = true
    }

    @Synchronized
    fun selectPreset(context: Context, presetId: String) {
        init(context)
        val cur = _state.value
        val target = cur.presets.firstOrNull { it.id == presetId } ?: return
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString("active_preset_id", target.id).apply()
        com.dashpilotauto.app.data.AppPrefs.applyShiftPresetFilters(
            context, target.minPay, target.minDpm, target.maxMiles
        )
        _state.value = cur.copy(
            activePresetId = target.id,
            lastBackupStatus = "Preset activo: ${target.emoji} ${target.label} ($${target.minPay} · $${target.minDpm}/mi)"
        )
    }

    @Synchronized
    fun updateCarBluetooth(context: Context, enabled: Boolean, carName: String) {
        init(context)
        val clean = carName.trim().ifBlank { "Mi Auto" }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("car_bt_auto", enabled)
            .putString("car_bt_name", clean)
            .apply()
        _state.value = _state.value.copy(
            carBluetoothAutoEnabled = enabled,
            carBluetoothName = clean,
            carAudioConnectedNow = isCarBluetoothAudioConnected(context)
        )
    }

    fun isCarBluetoothAudioConnected(context: Context): Boolean {
        return runCatching {
            val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
            } else {
                @Suppress("DEPRECATION")
                am.isBluetoothA2dpOn || am.isBluetoothScoOn
            }
        }.getOrDefault(false)
    }

    fun exportAllToJson(context: Context): String {
        init(context)
        val rootJson = JSONObject()
        rootJson.put("version", 1)
        rootJson.put("exportedAtMs", System.currentTimeMillis())
        val storesObj = JSONObject()
        BACKUP_PREF_FILES.forEach { prefName ->
            val p = context.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val entryObj = JSONObject()
            p.all.forEach { (k, v) ->
                if (v != null) {
                    val typed = JSONObject()
                    when (v) {
                        is Boolean -> { typed.put("t", "B"); typed.put("v", v) }
                        is Int -> { typed.put("t", "I"); typed.put("v", v) }
                        is Long -> { typed.put("t", "L"); typed.put("v", v) }
                        is Float -> { typed.put("t", "F"); typed.put("v", v.toDouble()) }
                        is String -> { typed.put("t", "S"); typed.put("v", v) }
                    }
                    if (typed.has("t")) entryObj.put(k, typed)
                }
            }
            storesObj.put(prefName, entryObj)
        }
        rootJson.put("stores", storesObj)
        val out = rootJson.toString()
        runCatching {
            val cm = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilotAuto Backup", out))
        }
        _state.value = _state.value.copy(
            lastBackupStatus = "✅ Respaldo maestro copiado al portapapeles (${out.length} caracteres)"
        )
        return out
    }

    fun importAllFromJson(context: Context, rawJson: String): Boolean {
        init(context)
        return runCatching {
            val rootJson = JSONObject(rawJson.trim())
            val storesObj = rootJson.getJSONObject("stores")
            val keys = storesObj.keys()
            var restoredStores = 0
            while (keys.hasNext()) {
                val prefName = keys.next()
                if (prefName !in BACKUP_PREF_FILES) continue
                val entryObj = storesObj.getJSONObject(prefName)
                val editor = context.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
                val eKeys = entryObj.keys()
                while (eKeys.hasNext()) {
                    val k = eKeys.next()
                    val typed = entryObj.optJSONObject(k) ?: continue
                    when (typed.optString("t")) {
                        "B" -> editor.putBoolean(k, typed.optBoolean("v"))
                        "I" -> editor.putInt(k, typed.optInt("v"))
                        "L" -> editor.putLong(k, typed.optLong("v"))
                        "F" -> editor.putFloat(k, typed.optDouble("v").toFloat())
                        "S" -> editor.putString(k, typed.optString("v"))
                    }
                }
                editor.apply()
                restoredStores++
            }
            _state.value = _state.value.copy(
                lastBackupStatus = "✅ Restaurados $restoredStores módulos. Reinicia la app para ver todos los datos."
            )
            restoredStores > 0
        }.getOrElse {
            _state.value = _state.value.copy(lastBackupStatus = "❌ JSON inválido: verifica que copiaste el respaldo completo")
            false
        }
    }
}
