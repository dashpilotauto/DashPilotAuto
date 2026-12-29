package com.dashpilotauto.app.data

import android.content.Context
import android.util.AtomicFile
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.AuthUiState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

object FieldJournal215R2 {
    data class Row(val id: String, val kind: String, val note: String, val value: String, val timestamp: Long)
    private val kinds = setOf("wait","earnings","odometer","maintenance","shift","zone","receipt","return")
    private fun same(auth: AuthUiState): Boolean {
        val current = AuthManager.state.value
        return current.isLoggedIn && auth.sessionToken.isNotBlank() && auth.sessionToken == current.sessionToken &&
            auth.email.equals(current.email, ignoreCase = true) && auth.email.isNotBlank()
    }
    private fun file(context: Context, auth: AuthUiState): AtomicFile {
        require(same(auth)) { "Sesión inválida" }
        val key = MessageDigest.getInstance("SHA-256").digest(auth.email.trim().lowercase(Locale.ROOT).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        val dir = File(context.noBackupFilesDir, "field_journal_215r2")
        check(dir.isDirectory || dir.mkdirs())
        return AtomicFile(File(dir, "$key.json"))
    }
    @Synchronized fun read(context: Context, auth: AuthUiState): List<Row> {
        val f = file(context, auth)
        if (!f.baseFile.exists()) return emptyList()
        val a = JSONArray(f.readFully().toString(Charsets.UTF_8))
        require(a.length() <= 300)
        val rows = List(a.length()) { i -> val o = a.getJSONObject(i)
            Row(o.getString("id"), o.getString("kind"), o.getString("note"), o.getString("value"), o.getLong("time"))
        }
        check(same(auth))
        return rows
    }
    @Synchronized fun add(context: Context, auth: AuthUiState, kind: String, note: String, value: String): List<Row> {
        require(kind in kinds && note.trim().length in 1..120 && value.length in 1..120)
        val old = read(context, auth)
        check(old.size < 300) { "Límite de 300 registros; elimina entradas antes de continuar." }
        return write(context, auth, listOf(Row(UUID.randomUUID().toString(),kind,note.trim(),value,System.currentTimeMillis()))+old)
    }
    @Synchronized fun remove(context: Context, auth: AuthUiState, id: String): List<Row> =
        write(context, auth, read(context, auth).filterNot { it.id == id })
    @Synchronized fun mergeEncryptedBackup(context: Context, auth: AuthUiState, incoming: List<Row>): List<Row> {
        require(incoming.size <= 300)
        val all = linkedMapOf<String, Row>()
        for (r in read(context, auth) + incoming) {
            require(r.kind in kinds && r.note.length in 1..120 && r.value.length in 1..120 &&
                r.timestamp > 0L && runCatching { UUID.fromString(r.id).toString() == r.id }.getOrDefault(false))
            val previous = all[r.id]
            require(previous == null || previous == r) { "Conflicto en un registro; no se modificó el diario." }
            all[r.id] = r
        }
        require(all.size <= 300) { "La combinación supera el límite del diario." }
        return write(context, auth, all.values.sortedByDescending { it.timestamp })
    }
    private fun write(context: Context, auth: AuthUiState, rows: List<Row>): List<Row> {
        val a = JSONArray()
        rows.forEach { r -> a.put(JSONObject().put("id",r.id).put("kind",r.kind).put("note",r.note).put("value",r.value).put("time",r.timestamp)) }
        val f = file(context, auth)
        val out = f.startWrite()
        try {
            out.write(a.toString().toByteArray(Charsets.UTF_8))
            check(same(auth)) { "Cambió la sesión" }
            f.finishWrite(out)
        } catch (e: Exception) { f.failWrite(out); throw e }
        return rows
    }
}
