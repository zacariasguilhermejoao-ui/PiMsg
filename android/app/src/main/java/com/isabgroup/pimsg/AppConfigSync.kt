package com.isabgroup.pimsg

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Obtém configurações públicas e não sensíveis do servidor.
 * O conteúdo é guardado em cache; não executa nem descarrega código.
 */
object AppConfigSync {
    private const val TAG = "PiMsgAppConfig"
    private const val CONFIG_URL = "https://pimsg.tchilopop.com/app-config"
    private const val PREFS = "pimsg_remote_config"
    private const val KEY_JSON = "config_json"
    private const val KEY_REVISION = "revision"
    private const val KEY_FETCHED_AT = "fetched_at"
    private const val REFRESH_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val MAX_RESPONSE_BYTES = 64 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _config = MutableStateFlow<JSONObject?>(null)
    val config = _config.asStateFlow()

    fun refresh(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            _config.value = cached(appContext)
            val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastFetch = prefs.getLong(KEY_FETCHED_AT, 0L)
            if (System.currentTimeMillis() - lastFetch < REFRESH_INTERVAL_MS) return@launch

            var connection: HttpURLConnection? = null
            try {
                connection = (URL(CONFIG_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    useCaches = true
                    setRequestProperty("Accept", "application/json")
                }
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@launch

                val bytes = connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_RESPONSE_BYTES) { "Resposta de configuração demasiado grande" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                val raw = bytes.toString(Charsets.UTF_8)
                val config = JSONObject(raw)
                val revision = config.optLong("revision", -1L)
                if (revision < 1L) return@launch
                val currentRevision = prefs.getLong(KEY_REVISION, 0L)
                if (revision < currentRevision) return@launch

                // Aceita apenas JSON de configuração. Nunca interpreta scripts ou código remoto.
                prefs.edit()
                    .putString(KEY_JSON, config.toString())
                    .putLong(KEY_REVISION, revision)
                    .putLong(KEY_FETCHED_AT, System.currentTimeMillis())
                    .apply()
                _config.value = config
            } catch (error: Exception) {
                Log.w(TAG, "Não foi possível actualizar a configuração remota; mantém-se o cache local.", error)
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun cached(context: Context): JSONObject? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }
}
