package com.dashpilotauto.app.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Exporta e importa configuración, gate codes, lista negra y millas IRS en formato .json.
 */
object BackupRestoreManager {

    fun exportToJson(
        irsMilesTotal: Double = 0.0,
        extraSettings: Map<String, Any> = emptyMap()
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("irsMilesTotal", irsMilesTotal)

        GateCodeGeoEngine.getHomeLocation()?.let { home ->
            root.put("home", JSONObject().put("lat", home.lat).put("lng", home.lng))
        }

        val gatesArr = JSONArray()
        GateCodeGeoEngine.getAllGateCodes().forEach { g ->
            gatesArr.put(
                JSONObject()
                    .put("label", g.label)
                    .put("code", g.code)
                    .put("lat", g.lat)
                    .put("lng", g.lng)
                    .put("notes", g.notes)
            )
        }
        root.put("gateCodes", gatesArr)

        val blackArr = JSONArray()
        GateCodeGeoEngine.getBlacklistedAddresses().forEach { blackArr.put(it) }
        root.put("blacklistedAddresses", blackArr)

        val settingsObj = JSONObject()
        extraSettings.forEach { (k, v) -> settingsObj.put(k, v) }
        root.put("settings", settingsObj)

        return root.toString(2)
    }

    data class RestoreResult(
        val ok: Boolean,
        val irsMilesTotal: Double = 0.0,
        val restoredGateCodes: Int = 0,
        val restoredBlacklist: Int = 0,
        val error: String? = null
    )

    fun importFromJson(jsonString: String): RestoreResult {
        return try {
            val root = JSONObject(jsonString)
            root.optJSONObject("home")?.let { h ->
                GateCodeGeoEngine.setHomeLocation(h.getDouble("lat"), h.getDouble("lng"))
            }

            var gatesCount = 0
            val gatesArr = root.optJSONArray("gateCodes")
            if (gatesArr != null) {
                for (i in 0 until gatesArr.length()) {
                    val o = gatesArr.getJSONObject(i)
                    GateCodeGeoEngine.saveGateCode(
                        GateCodeGeoEngine.SavedGateCode(
                            label = o.optString("label", ""),
                            code = o.optString("code", ""),
                            lat = o.optDouble("lat", 0.0),
                            lng = o.optDouble("lng", 0.0),
                            notes = o.optString("notes", "")
                        )
                    )
                    gatesCount++
                }
            }

            var blackCount = 0
            val blackArr = root.optJSONArray("blacklistedAddresses")
            if (blackArr != null) {
                for (i in 0 until blackArr.length()) {
                    val addr = blackArr.optString(i, "")
                    if (addr.isNotBlank()) {
                        GateCodeGeoEngine.addBlacklistedAddress(addr)
                        blackCount++
                    }
                }
            }

            RestoreResult(
                ok = true,
                irsMilesTotal = root.optDouble("irsMilesTotal", 0.0),
                restoredGateCodes = gatesCount,
                restoredBlacklist = blackCount
            )
        } catch (e: Exception) {
            RestoreResult(ok = false, error = e.message ?: "JSON inválido")
        }
    }
}
