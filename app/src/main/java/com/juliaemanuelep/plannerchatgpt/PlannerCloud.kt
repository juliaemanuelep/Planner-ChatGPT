package com.juliaemanuelep.plannerchatgpt

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val SUPABASE_URL = "https://dzjkjsxqeteksicoicyu.supabase.co"
private const val SUPABASE_KEY = "sb_publishable_fwjWjZes-3YxswMloWxmlw_ggnPTmUq"
private const val PREFS = "planner_supabase_session"

data class PlannerCloudSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String
)

object PlannerCloud {
    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun session(context: Context): PlannerCloudSession? {
        val p = prefs(context)
        val access = p.getString("access", null) ?: return null
        val refresh = p.getString("refresh", null) ?: return null
        val user = p.getString("user", null) ?: return null
        return PlannerCloudSession(access, refresh, user, p.getString("email", "") ?: "")
    }

    private fun saveSession(context: Context, json: JSONObject): PlannerCloudSession {
        val user = json.getJSONObject("user")
        val value = PlannerCloudSession(
            json.getString("access_token"),
            json.getString("refresh_token"),
            user.getString("id"),
            user.optString("email")
        )
        prefs(context).edit()
            .putString("access", value.accessToken)
            .putString("refresh", value.refreshToken)
            .putString("user", value.userId)
            .putString("email", value.email)
            .apply()
        return value
    }

    fun signOut(context: Context) {
        prefs(context).edit().clear().apply()
    }

    suspend fun completeEmailConfirmation(context: Context, callback: Uri): PlannerCloudSession =
        withContext(Dispatchers.IO) {
            val fragment = callback.fragment ?: error("O link não trouxe os dados de confirmação.")
            val values = Uri.parse("https://callback.local/?$fragment")
            val access = values.getQueryParameter("access_token")
                ?: error("Token de confirmação não encontrado no link.")
            val refresh = values.getQueryParameter("refresh_token")
                ?: error("Token de renovação não encontrado no link.")
            val userJson = request("GET", "/auth/v1/user", null, access)
            val sessionJson = JSONObject()
                .put("access_token", access)
                .put("refresh_token", refresh)
                .put("user", JSONObject(userJson))
            saveSession(context, sessionJson)
        }

    suspend fun signUp(context: Context, email: String, password: String): String =
        withContext(Dispatchers.IO) {
            val response = request(
                "POST", "/auth/v1/signup?redirect_to=" + Uri.encode("meuplanner://auth/callback"),
                JSONObject().put("email", email).put("password", password).toString()
            )
            val json = JSONObject(response)
            if (json.has("access_token")) {
                saveSession(context, json)
                "Conta criada e sessão iniciada."
            } else {
                "Cadastro enviado. Confirme seu e-mail e depois entre no aplicativo."
            }
        }

    suspend fun signIn(context: Context, email: String, password: String): PlannerCloudSession =
        withContext(Dispatchers.IO) {
            val response = request(
                "POST", "/auth/v1/token?grant_type=password",
                JSONObject().put("email", email).put("password", password).toString()
            )
            saveSession(context, JSONObject(response))
        }

    private suspend fun validSession(context: Context): PlannerCloudSession = withContext(Dispatchers.IO) {
        val current = session(context) ?: error("Entre na sua conta antes de sincronizar.")
        val refreshed = request(
            "POST", "/auth/v1/token?grant_type=refresh_token",
            JSONObject().put("refresh_token", current.refreshToken).toString()
        )
        saveSession(context, JSONObject(refreshed))
    }

    suspend fun upload(context: Context, backupJson: String) = withContext(Dispatchers.IO) {
        val session = validSession(context)
        val row = JSONObject()
            .put("user_id", session.userId)
            .put("payload", JSONObject(backupJson))
            .put("updated_at", java.time.Instant.now().toString())
        request(
            "POST", "/rest/v1/planner_backups?on_conflict=user_id",
            JSONArray().put(row).toString(),
            session.accessToken,
            "resolution=merge-duplicates,return=minimal"
        )
    }

    suspend fun download(context: Context): String = withContext(Dispatchers.IO) {
        val session = validSession(context)
        val path = "/rest/v1/planner_backups?select=payload&user_id=eq.${session.userId}"
        val result = request("GET", path, null, session.accessToken)
        val rows = JSONArray(result)
        if (rows.length() == 0) error("Ainda não existe backup na nuvem para esta conta.")
        rows.getJSONObject(0).getJSONObject("payload").toString()
    }


    private fun syncPrefs(context: Context) =
        context.getSharedPreferences("planner_cloud_sync", Context.MODE_PRIVATE)

    private fun canonical(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().toList().sorted()
            .joinToString(prefix = "{", postfix = "}") { key ->
                JSONObject.quote(key) + ":" + canonical(value.get(key))
            }
        is JSONArray -> (0 until value.length()).map { canonical(value.get(it)) }.sorted()
            .joinToString(prefix = "[", postfix = "]")
        JSONObject.NULL -> "null"
        null -> "null"
        is String -> JSONObject.quote(value)
        else -> value.toString()
    }

    fun fingerprint(json: String): String {
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(canonical(JSONObject(json)).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun lastSyncedFingerprint(context: Context): String? {
        val user = session(context)?.userId ?: return null
        return syncPrefs(context).getString("baseline_$user", null)
    }

    fun rememberSynced(context: Context, json: String) {
        val user = session(context)?.userId ?: return
        syncPrefs(context).edit().putString("baseline_$user", fingerprint(json)).apply()
    }

    suspend fun inspectRemote(context: Context): String? = withContext(Dispatchers.IO) {
        val current = validSession(context)
        val path = "/rest/v1/planner_backups?select=payload&user_id=eq.${current.userId}"
        val result = request("GET", path, null, current.accessToken)
        val rows = JSONArray(result)
        if (rows.length() == 0) null else rows.getJSONObject(0).getJSONObject("payload").toString()
    }

    suspend fun syncSafely(context: Context, database: PlannerDatabase): String =
        withContext(Dispatchers.IO) {
            val local = PlannerBackup.export(database)
            val localHash = fingerprint(local)
            val remote = inspectRemote(context)
            val baseline = lastSyncedFingerprint(context)
            if (remote == null) {
                if (baseline != null) return@withContext "CONFLICT"
                upload(context, local)
                rememberSynced(context, local)
                return@withContext "UPLOADED"
            }
            val remoteHash = fingerprint(remote)
            if (localHash == remoteHash) {
                rememberSynced(context, local)
                return@withContext "OK"
            }
            if (baseline == null) return@withContext "CONFLICT"
            val localChanged = localHash != baseline
            val remoteChanged = remoteHash != baseline
            when {
                localChanged && remoteChanged -> "CONFLICT"
                localChanged -> {
                    upload(context, local)
                    rememberSynced(context, local)
                    "UPLOADED"
                }
                remoteChanged -> {
                    PlannerBackup.restore(database, remote)
                    rememberSynced(context, remote)
                    "DOWNLOADED"
                }
                else -> "OK"
            }
        }

    suspend fun chooseLocal(context: Context, database: PlannerDatabase) {
        val local = PlannerBackup.export(database)
        upload(context, local)
        rememberSynced(context, local)
    }

    suspend fun chooseRemote(context: Context, database: PlannerDatabase): BackupRestoreSummary {
        val remote = inspectRemote(context) ?: error("Ainda não existe backup na nuvem para esta conta.")
        val summary = PlannerBackup.restore(database, remote)
        rememberSynced(context, remote)
        return summary
    }

    private fun request(
        method: String,
        path: String,
        body: String?,
        accessToken: String? = null,
        prefer: String? = null
    ): String {
        val connection = (URL(SUPABASE_URL + path).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = 20000
            connection.readTimeout = 20000
            connection.setRequestProperty("apikey", SUPABASE_KEY)
            connection.setRequestProperty("Authorization", "Bearer ${accessToken ?: SUPABASE_KEY}")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            if (prefer != null) connection.setRequestProperty("Prefer", prefer)
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val detail = runCatching { JSONObject(response).optString("message").ifBlank { response } }.getOrDefault(response)
                error("Supabase ($status): ${detail.take(240)}")
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}
