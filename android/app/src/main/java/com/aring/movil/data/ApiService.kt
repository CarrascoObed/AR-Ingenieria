package com.aring.movil.data

import android.graphics.Bitmap
import android.util.Base64
import com.aring.movil.BuildConfig
import com.aring.movil.ui.panel.common.decodeSampledBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String, val codigo: Int? = null) : Exception(message)

object ApiService {

    /**
     * Dirección del backend, configurable al compilar mediante la propiedad Gradle API_BASE_URL.
     * El valor predeterminado usa el acceso HTTPS público de Tailscale Funnel.
     */
    const val BASE_URL = BuildConfig.API_BASE_URL

    @Volatile
    var token: String? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun login(usuario: String, password: String): JSONObject {
        val cuerpo = JSONObject()
            .put("username", usuario)
            .put("password", password)
            .toString()
        return parsearObjeto(ejecutar("POST", "/api/auth/login", cuerpo))
    }

    suspend fun loginTecnico(rut: String, password: String): String {
        val respuesta = login(rut, password)
        if (respuesta.optString("rol") != "ROLE_TECNICO") {
            throw ApiException("Esta aplicación móvil es exclusiva para técnicos.", 403)
        }
        return respuesta.optString("token")
    }

    suspend fun tareasMias(tecnicoId: Int): JSONArray =
        parsearArreglo(ejecutar("GET", "/api/tareas/mias?tecnicoId=$tecnicoId"))

    suspend fun iniciarTarea(id: Int, ayudantesIds: List<Int>): JSONObject {
        val arr = JSONArray()
        ayudantesIds.forEach { arr.put(it) }
        return parsearObjeto(
            ejecutar(
                "POST",
                "/api/tareas/$id/iniciar",
                JSONObject().put("ayudantesIds", arr).toString()
            )
        )
    }

    suspend fun actualizarAyudantes(id: Int, ayudantesIds: List<Int>): JSONObject {
        val arr = JSONArray()
        ayudantesIds.forEach { arr.put(it) }
        return parsearObjeto(
            ejecutar(
                "PUT",
                "/api/tareas/$id/ayudantes",
                JSONObject().put("ayudantesIds", arr).toString()
            )
        )
    }

    suspend fun cambiarEstadoTarea(id: Int, estado: String): JSONObject =
        parsearObjeto(
            ejecutar(
                "PUT",
                "/api/tareas/$id/estado",
                JSONObject().put("estado", estado).toString()
            )
        )

    suspend fun tecnicos(): JSONArray =
        parsearArreglo(ejecutar("GET", "/api/tecnicos"))

    suspend fun nombresTableros(tareaId: Int): List<TableroExistente> {
        val reportes = parsearArreglo(ejecutar("GET", "/api/tareas/$tareaId/tableros/nombres"))
        return (0 until reportes.length()).mapNotNull { index ->
            reportes.optJSONObject(index)?.let { objeto ->
                TableroExistente(
                    descripcion = objeto.optString("descripcion"),
                    ubicacion = objeto.optString("ubicacion"),
                    nivel = objeto.optString("nivel"),
                    tipoTablero = objeto.optString("tipoTablero"),
                    tamanioTablero = objeto.optString("tamanioTablero").takeIf { it.isNotBlank() && it != "null" },
                    clientOperationId = objeto.optString("clientOperationId").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        }
    }

    suspend fun tablerosCompartidos(tareaId: Int): List<TableroCompartido> {
        val reportes = parsearArreglo(ejecutar("GET", "/api/tareas/$tareaId/tableros"))
        return (0 until reportes.length()).mapNotNull { index ->
            reportes.optJSONObject(index)?.let { objeto ->
                TableroCompartido(
                    id = objeto.optLong("id"),
                    tareaId = objeto.optLong("tareaId"),
                    clientOperationId = objeto.optString("clientOperationId").takeIf { it.isNotBlank() && it != "null" },
                    tipoTablero = objeto.optString("tipoTablero"),
                    tamanioTablero = objeto.optString("tamanioTablero").takeIf { it.isNotBlank() && it != "null" },
                    descripcion = objeto.optString("descripcion"),
                    ubicacion = objeto.optString("ubicacion"),
                    nivel = objeto.optString("nivel"),
                    tecnicoId = objeto.optInt("tecnicoId").takeIf { !objeto.isNull("tecnicoId") && it > 0 },
                    tecnicoNombre = objeto.optString("tecnicoNombre").ifBlank { "Técnico" },
                    fechaCreacion = objeto.optString("fechaCreacion").takeIf { it.isNotBlank() && it != "null" }
                )
            }
        }
    }

    suspend fun detalleTablero(tareaId: Int, tableroId: Long): JSONObject =
        parsearObjeto(ejecutar("GET", "/api/tareas/$tareaId/tableros/$tableroId"))

    suspend fun eliminarTablero(tareaId: Int, tableroId: Long) {
        ejecutar("DELETE", "/api/tareas/$tareaId/tableros/$tableroId")
    }

    suspend fun enviarInforme(
        token: String,
        tareaId: Long,
        cuerpo: JSONObject
    ): JSONObject = enviarInformeConMetodo("POST", token, tareaId, cuerpo)

    suspend fun actualizarInforme(
        token: String,
        tareaId: Long,
        operationId: String,
        cuerpo: JSONObject
    ): JSONObject = enviarInformeConMetodo("PUT", token, tareaId, cuerpo, operationId)

    private suspend fun enviarInformeConMetodo(
        metodo: String,
        token: String,
        tareaId: Long,
        cuerpo: JSONObject,
        operationId: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val endpoint = "/api/tareas/$tareaId/tableros" + (operationId?.let { "/${java.net.URLEncoder.encode(it, "UTF-8")}" } ?: "")
        val request = Request.Builder()
            .url("$BASE_URL$endpoint")
            .addHeader("Authorization", "Bearer $token")
            .method(metodo, cuerpo.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val mensaje = runCatching {
                    JSONObject(body).optString("mensaje")
                }.getOrNull()

                throw ApiException(
                    mensaje?.takeIf { it.isNotBlank() }
                        ?: "Error del servidor al guardar el informe (${resp.code}).",
                    resp.code
                )
            }
            runCatching { JSONObject(body) }.getOrDefault(JSONObject())
        }
    }

    fun fotoBase64(path: String?): String? {
        if (path == null) return null
        return try {
            val bitmap = decodeSampledBitmap(path, maxDim = 1280) ?: return null
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            if (!bitmap.isRecycled) bitmap.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun ejecutar(
        method: String,
        path: String,
        cuerpo: String? = null,
        tokenOverride: String? = null
    ): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$BASE_URL$path")
            .apply {
                (tokenOverride ?: token)?.let { header("Authorization", "Bearer $it") }
            }
            .method(method, cuerpo?.toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val mensaje = runCatching {
                        JSONObject(body).optString("mensaje")
                    }.getOrNull()

                    throw ApiException(
                        mensaje?.takeIf { it.isNotBlank() }
                            ?: "Error del servidor (${resp.code}).",
                        resp.code
                    )
                }
                body
            }
        } catch (e: IOException) {
            val detalle = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            throw ApiException(
                "No se pudo conectar con el servidor. Detalle: $detalle",
                null
            )
        }
    }

    private fun parsearObjeto(body: String): JSONObject =
        runCatching { JSONObject(body) }.getOrDefault(JSONObject())

    private fun parsearArreglo(body: String): JSONArray =
        runCatching { JSONArray(body) }.getOrDefault(JSONArray())
}
