package com.aring.movil.data.panel

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale

object TableroDraftStore {
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("aring_tableros", Context.MODE_PRIVATE)
    }

    /** Conserva los borradores válidos para poder retomarlos tras cerrar la app. */
    fun limpiarIncompletos(tareaId: Int? = null) {
        val prefijoTarea = tareaId?.let { "_${it}_" }
        val editor = prefs.edit()
        prefs.all.entries.forEach { (key, raw) ->
            if (!key.startsWith("draft_")) return@forEach
            if (prefijoTarea != null && !Regex("draft_\\d+${Regex.escape(prefijoTarea)}").containsMatchIn(key)) return@forEach
            val jsonValido = raw is String && runCatching { JSONObject(raw) }.isSuccess
            if (!jsonValido) {
                editor.remove(key)
            }
        }
        editor.apply()
    }

    /**
     * Clave del borrador por técnico: draft_{tecnicoId}_{tareaId}_{tipo}.
     * Así el ayudante nunca retoma el borrador que dejó el técnico de cabecera
     * cuando ambas cuentas se usan en el mismo dispositivo; cada técnico abre
     * siempre su propio tablero dentro de la tarea.
     */
    private fun key(tareaId: Int, tipo: String, inspectionId: String = "legacy", tecnicoIdOverride: Int? = null): String {
        val tecnicoId = tecnicoIdOverride ?: runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        if (inspectionId == "legacy") return "draft_${tecnicoId}_${tareaId}_$tipo"
        return "draft_${tecnicoId}_${tareaId}_${tipo}_$inspectionId"
    }

    private fun sessionKey(tareaId: Int, tecnicoId: Int) = "task_session_${tecnicoId}_${tareaId}"
    private fun sessionStartKey(tareaId: Int, tecnicoId: Int) = "task_session_start_${tecnicoId}_${tareaId}"
    private fun phaseKey(tareaId: Int, tipo: String, inspectionId: String, tecnicoId: Int) =
        "phase_${tecnicoId}_${tareaId}_${tipo}_$inspectionId"

    fun guardarEtapa(tareaId: Int, tipo: String, inspectionId: String, etapa: Int) {
        val tecnicoId = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        prefs.edit().putInt(phaseKey(tareaId, tipo, inspectionId, tecnicoId), etapa.coerceIn(1, 6)).apply()
    }

    fun cargarEtapa(tareaId: Int, tipo: String, inspectionId: String): Int {
        val tecnicoId = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        val raw = prefs.getString(key(tareaId, tipo, inspectionId, tecnicoId), null)
        if (raw != null && runCatching { JSONObject(raw).optBoolean("finished") }.getOrDefault(false)) return 1
        return prefs.getInt(phaseKey(tareaId, tipo, inspectionId, tecnicoId), 1).coerceIn(1, 6)
    }

    fun activarSesion(tareaId: Int, tecnicoId: Int, codigoTarea: String, fechaInicio: String?) {
        val codigo = codigoTarea.trim().uppercase(Locale.ROOT)
        val identidadAnterior = prefs.getString(sessionKey(tareaId, tecnicoId), null)
        val inicioAnterior = prefs.getLong(sessionStartKey(tareaId, tecnicoId), 0L)
        val fechaMillis = fechaInicio?.let(::fechaAepochMillis)
            ?: inicioAnterior.takeIf { it > 0L && identidadAnterior?.startsWith("$tareaId|$codigo|") == true }
            ?: 0L
        val identidad = "$tareaId|$codigo|${fechaMillis.takeIf { it > 0 } ?: fechaInicio.orEmpty().trim()}"
        prefs.edit()
            .putString(sessionKey(tareaId, tecnicoId), identidad)
            .putLong(sessionStartKey(tareaId, tecnicoId), fechaMillis)
            .apply()
    }

    private fun fechaAepochMillis(fecha: String): Long? =
        runCatching { Instant.parse(fecha).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(fecha).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(fecha).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()

    data class Borrador(
        val id: String,
        val tipo: String,
        val descripcion: String,
        val ubicacion: String,
        val terminado: Boolean,
        val fechaFinalizacion: Long = 0L,
        val nivel: String = "",
        val tamanioTablero: String = "",
        val fechaCreacion: Long = 0L,
        val duplicado: Boolean = false
    )

    fun listar(
        tareaId: Int,
        tecnicoIdOverride: Int? = null,
        codigoTarea: String? = null,
        fechaInicio: String? = null
    ): List<Borrador> {
        limpiarIncompletos(tareaId)
        val tecnicoId = tecnicoIdOverride ?: runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        if (codigoTarea != null) activarSesion(tareaId, tecnicoId, codigoTarea, fechaInicio)
        val identidadSesion = prefs.getString(sessionKey(tareaId, tecnicoId), null)
        val inicioSesion = prefs.getLong(sessionStartKey(tareaId, tecnicoId), 0L)
        if (identidadSesion == null) return emptyList()
        val prefix = "draft_${tecnicoId}_${tareaId}_"
        val guardados = prefs.all.entries.mapNotNull { (k, raw) ->
            if (!k.startsWith(prefix) || raw !is String) return@mapNotNull null
            runCatching {
                val p = k.removePrefix(prefix).split('_', limit = 2)
                val json = JSONObject(raw)
                val sesionGuardada = json.optString("taskSession")
                if (sesionGuardada.isNotBlank() && sesionGuardada != identidadSesion) return@mapNotNull null
                if (sesionGuardada.isBlank()) {
                    val creada = json.optLong("createdAt")
                    // Importa datos de versiones anteriores solo si nacieron durante
                    // esta ejecución. Lo anterior queda archivado en preferencias.
                    if (inicioSesion <= 0L || creada < inicioSesion - 60_000L) return@mapNotNull null
                    json.put("taskSession", identidadSesion)
                    prefs.edit().putString(k, json.toString()).apply()
                }
                val tipo = p[0]
                if (!json.optBoolean("started") && !json.optBoolean("finished")) return@mapNotNull null
                Borrador(
                    id = p.getOrElse(1) { "legacy" },
                    tipo = tipo,
                    descripcion = json.optString("descripcion"),
                    ubicacion = json.optString("ubicacion"),
                    terminado = json.optBoolean("finished"),
                    fechaFinalizacion = json.optLong("finishedAt"),
                    nivel = json.optString("nivel"),
                    tamanioTablero = json.optString("tamanioTablero"),
                    fechaCreacion = json.optLong("createdAt"),
                    duplicado = json.optBoolean("duplicateConfirmed")
                )
            }.getOrNull()
        }
        // Los tableros iniciados aparecen aunque aún no tengan descripción.
        // Los registros antiguos no iniciados permanecen ocultos por compatibilidad.
        val orden = compareBy<Borrador>(
            { it.fechaCreacion.takeIf { fecha -> fecha > 0 } ?: it.fechaFinalizacion.takeIf { fecha -> fecha > 0 } ?: Long.MAX_VALUE },
            { it.id }
        )
        val registrosInvalidos = guardados.filter { it.descripcion.isBlank() && it.terminado }
        if (registrosInvalidos.isNotEmpty()) {
            val editor = prefs.edit()
            registrosInvalidos.forEach { registro ->
                editor.remove(key(tareaId, registro.tipo, registro.id, tecnicoId))
            }
            editor.apply()
        }
        val ordenados = guardados.sortedWith(orden)
        val idsDuplicados = ordenados.groupBy(::firmaRegistro).values.flatMap { grupo ->
            grupo.drop(1).map { it.id }
        }.toSet()
        return ordenados.map { it.copy(duplicado = it.duplicado || it.id in idsDuplicados) }
    }

    fun hayTableroDuplicado(
        tareaId: Int,
        inspectionId: String,
        tipo: String,
        descripcion: String,
        ubicacion: String,
        nivel: String,
        tamanioTablero: String,
        tablerosServidor: List<com.aring.movil.data.TableroExistente>
    ): Boolean {
        if (descripcion.isBlank() || ubicacion.isBlank() || nivel.isBlank()) return false
        val firma = firmaRegistro(tipo, descripcion, ubicacion, nivel, tamanioTablero)
        val tecnicoId = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        val prefix = "draft_${tecnicoId}_${tareaId}_"
        val sesionActual = prefs.getString(sessionKey(tareaId, tecnicoId), null)
        val repetidoLocal = prefs.all.entries.any { (key, raw) ->
            if (!key.startsWith(prefix) || raw !is String) return@any false
            runCatching {
                JSONObject(raw).let { json ->
                    if (sesionActual == null || json.optString("taskSession") != sesionActual) return@let false
                    if (!json.optBoolean("started") && !json.optBoolean("finished")) return@let false
                    val id = key.removePrefix(prefix).split('_', limit = 2).getOrElse(1) { "legacy" }
                    if (id == inspectionId) return@let false
                    firmaRegistro(
                        key.removePrefix(prefix).substringBefore('_'),
                        json.optString("descripcion"),
                        json.optString("ubicacion"),
                        json.optString("nivel"),
                        json.optString("tamanioTablero")
                    ) == firma
                }
            }
                .getOrDefault(false)
        }
        val repetidoServidor = tablerosServidor.any { tablero ->
            tablero.clientOperationId != inspectionId && firmaRegistro(
                tablero.tipoTablero,
                tablero.descripcion,
                tablero.ubicacion,
                tablero.nivel,
                tablero.tamanioTablero.orEmpty()
            ) == firma
        }
        return repetidoLocal || repetidoServidor
    }

    fun hayDescripcionDuplicada(tareaId: Int, tipo: String, inspectionId: String, descripcion: String): Boolean {
        if (descripcion.isBlank()) return false
        val nombre = normalizarDescripcion(descripcion)
        return listar(tareaId).any { tablero ->
            !(tablero.tipo == tipo && tablero.id == inspectionId) &&
                normalizarDescripcion(tablero.descripcion) == nombre
        }
    }

    private fun firmaRegistro(borrador: Borrador): String = firmaRegistro(
        borrador.tipo, borrador.descripcion, borrador.ubicacion, borrador.nivel, borrador.tamanioTablero
    )

    private fun firmaRegistro(tipo: String, descripcion: String, ubicacion: String, nivel: String, tamanio: String): String =
        listOf(tipo, descripcion, ubicacion, nivel, tamanio).joinToString("|") { normalizarDescripcion(it) }

    fun marcarDuplicado(tareaId: Int, tipo: String, inspectionId: String, descripcion: String) {
        val storageKey = key(tareaId, tipo, inspectionId)
        val json = prefs.getString(storageKey, null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
        prefs.edit().putString(storageKey, json
            .put("duplicateConfirmed", true)
            .put("duplicateConfirmedName", normalizarDescripcion(descripcion))
            .toString()).apply()
    }

    fun duplicadoConfirmadoParaNombre(tareaId: Int, tipo: String, inspectionId: String, descripcion: String): Boolean {
        val raw = prefs.getString(key(tareaId, tipo, inspectionId), null) ?: return false
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        return json.optBoolean("duplicateConfirmed") &&
            json.optString("duplicateConfirmedName") == normalizarDescripcion(descripcion)
    }

    fun marcarSincronizado(tareaId: Int, tecnicoId: Int, tipo: String, inspectionId: String) {
        val storageKey = key(tareaId, tipo, inspectionId, tecnicoId)
        val json = prefs.getString(storageKey, null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return
        prefs.edit().putString(storageKey, json.put("serverSynced", true).toString()).apply()
    }

    fun estaSincronizadoServidor(tareaId: Int, tecnicoId: Int, tipo: String, inspectionId: String): Boolean {
        val raw = prefs.getString(key(tareaId, tipo, inspectionId, tecnicoId), null) ?: return false
        return runCatching { JSONObject(raw).optBoolean("serverSynced") }.getOrDefault(false)
    }

    private fun normalizarDescripcion(descripcion: String): String =
        Normalizer.normalize(descripcion.trim(), Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .replace("\\s+".toRegex(), " ")

    fun nombresIguales(primero: String, segundo: String): Boolean =
        primero.isNotBlank() && segundo.isNotBlank() && normalizarDescripcion(primero) == normalizarDescripcion(segundo)

    fun limpiar(tareaId: Int, tipo: String, inspectionId: String) {
        val tecnicoId = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        prefs.edit()
            .remove(key(tareaId, tipo, inspectionId, tecnicoId))
            .remove(phaseKey(tareaId, tipo, inspectionId, tecnicoId))
            .apply()
    }

    fun fechaCreacion(tareaId: Int, tipo: String, inspectionId: String, tecnicoIdOverride: Int? = null): Long {
        val tecnicoId = tecnicoIdOverride ?: runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        val raw = prefs.getString(key(tareaId, tipo, inspectionId, tecnicoId), null) ?: return 0L
        return runCatching { JSONObject(raw).optLong("createdAt") }.getOrDefault(0L)
    }

    fun limpiarTarea(tareaId: Int, tecnicoId: Int = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0) {
        val prefix = "draft_${tecnicoId}_${tareaId}_"
        val phasePrefix = "phase_${tecnicoId}_${tareaId}_"
        prefs.edit().also { editor ->
            prefs.all.keys.filter { it.startsWith(prefix) || it.startsWith(phasePrefix) }.forEach(editor::remove)
            editor.remove(sessionKey(tareaId, tecnicoId)).remove(sessionStartKey(tareaId, tecnicoId))
        }.apply()
    }

    private fun siguienteOrdenCreacion(tareaId: Int, tecnicoId: Int): Long {
        val prefix = "draft_${tecnicoId}_${tareaId}_"
        val ultimoOrden = prefs.all.entries.asSequence()
            .filter { (storageKey, raw) -> storageKey.startsWith(prefix) && raw is String }
            .mapNotNull { (_, raw) ->
                runCatching {
                    JSONObject(raw as String)
                        .takeIf { it.optBoolean("started") || it.optBoolean("finished") }
                        ?.optLong("createdAt")
                }.getOrNull()
            }
            .maxOrNull() ?: 0L
        return maxOf(System.currentTimeMillis(), ultimoOrden + 1L)
    }

    fun guardarTrifasico(tareaId: Int, st: TrifasicoState, inspectionId: String = st.inspectionId) {
        val tecnicoId = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        val storageKey = key(tareaId, TYPE_TRIFASICO, inspectionId, tecnicoId)
        val anterior = prefs.getString(storageKey, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val yaTerminado = anterior?.optBoolean("finished") == true
        val fechaFinalizacion = anterior?.optLong("finishedAt")?.takeIf { yaTerminado && it > 0 }
            ?: if (st.finished && !yaTerminado) System.currentTimeMillis() else null
        val json = jsonTrifasico(st)
            .put("started", true)
            .put("finished", st.finished || yaTerminado)
            .put("createdAt", anterior?.optLong("createdAt")?.takeIf { it > 0 } ?: siguienteOrdenCreacion(tareaId, tecnicoId))
            .put("duplicateConfirmed", anterior?.optBoolean("duplicateConfirmed") == true)
            .put("duplicateConfirmedName", anterior?.optString("duplicateConfirmedName").orEmpty())
            .put("serverSynced", anterior?.optBoolean("serverSynced") == true)
        prefs.getString(sessionKey(tareaId, tecnicoId), null)?.let { json.put("taskSession", it) }
        if (fechaFinalizacion != null) json.put("finishedAt", fechaFinalizacion)
        prefs.edit().putString(storageKey, json.toString()).apply()
    }

    fun cargarTrifasico(tareaId: Int, inspectionId: String = "legacy", tecnicoIdOverride: Int? = null): TrifasicoState? {
        val raw = prefs.getString(key(tareaId, TYPE_TRIFASICO, inspectionId, tecnicoIdOverride), null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val tecnicoId = tecnicoIdOverride ?: runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
            val sesionActual = prefs.getString(sessionKey(tareaId, tecnicoId), null)
            if (sesionActual != null && json.optString("taskSession") != sesionActual) return null
            trifasicoDesdeJson(json).copy(inspectionId = inspectionId, finished = json.optBoolean("finished"))
        }.getOrNull()
    }

    fun guardarMonofasico(tareaId: Int, st: MonofasicoState, inspectionId: String = st.inspectionId) {
        val tecnicoId = runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
        val storageKey = key(tareaId, TYPE_MONOFASICO, inspectionId, tecnicoId)
        val anterior = prefs.getString(storageKey, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val yaTerminado = anterior?.optBoolean("finished") == true
        val fechaFinalizacion = anterior?.optLong("finishedAt")?.takeIf { yaTerminado && it > 0 }
            ?: if (st.finished && !yaTerminado) System.currentTimeMillis() else null
        val json = jsonMonofasico(st)
            .put("started", true)
            .put("finished", st.finished || yaTerminado)
            .put("createdAt", anterior?.optLong("createdAt")?.takeIf { it > 0 } ?: siguienteOrdenCreacion(tareaId, tecnicoId))
            .put("duplicateConfirmed", anterior?.optBoolean("duplicateConfirmed") == true)
            .put("duplicateConfirmedName", anterior?.optString("duplicateConfirmedName").orEmpty())
            .put("serverSynced", anterior?.optBoolean("serverSynced") == true)
        prefs.getString(sessionKey(tareaId, tecnicoId), null)?.let { json.put("taskSession", it) }
        if (fechaFinalizacion != null) json.put("finishedAt", fechaFinalizacion)
        prefs.edit().putString(storageKey, json.toString()).apply()
    }

    fun cargarMonofasico(tareaId: Int, inspectionId: String = "legacy", tecnicoIdOverride: Int? = null): MonofasicoState? {
        val raw = prefs.getString(key(tareaId, TYPE_MONOFASICO, inspectionId, tecnicoIdOverride), null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val tecnicoId = tecnicoIdOverride ?: runCatching { com.aring.movil.data.Prefs.leerTecnico()?.id }.getOrNull() ?: 0
            val sesionActual = prefs.getString(sessionKey(tareaId, tecnicoId), null)
            if (sesionActual != null && json.optString("taskSession") != sesionActual) return null
            monofasicoDesdeJson(json).copy(inspectionId = inspectionId, finished = json.optBoolean("finished"))
        }.getOrNull()
    }

    private fun fotosJson(fotos: List<PhotoSlot>): JSONArray = JSONArray().apply {
        fotos.forEach { put(JSONObject().put("i", it.index).put("p", it.path ?: "")) }
    }

    private fun fotosDesdeJson(arr: JSONArray?, mantenerAlMenos: Int = 1): List<PhotoSlot> {
        val mapa = mutableMapOf<Int, String?>()
        arr?.let { a ->
            for (j in 0 until a.length()) {
                val o = a.getJSONObject(j)
                mapa[o.getInt("i")] = o.optString("p").ifEmpty { null }
            }
        }
        val fotosGuardadas = mapa.map { (indice, ruta) -> PhotoSlot(indice, ruta) }.sortedBy { it.index }
        val conFotoBase = if (fotosGuardadas.none { it.index == 1 }) listOf(PhotoSlot(1)) + fotosGuardadas else fotosGuardadas
        return if (conFotoBase.size >= mantenerAlMenos) conFotoBase else (1..mantenerAlMenos).map { indice ->
            conFotoBase.firstOrNull { it.index == indice } ?: PhotoSlot(indice)
        }
    }

    private data class MeasurementDraft(val id: String, val value: String, val path: String?, val unit: String?)

    private fun medicionesJson(items: List<MeasurementDraft>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            put(JSONObject()
                .put("id", item.id)
                .put("v", item.value)
                .put("p", item.path ?: "")
                .put("u", item.unit ?: ""))
        }
    }

    private data class ChecklistDraft(val id: String, val status: ChecklistStatus?, val photoPaths: List<String>, val observation: String)

    private fun checklistJson(items: List<ChecklistDraft>): JSONArray = JSONArray().apply {
        items.forEach { item ->
            put(JSONObject()
                .put("id", item.id)
                .put("s", item.status?.name)
                // "p" conserva la primera foto para leer borradores de versiones anteriores.
                .put("p", item.photoPaths.firstOrNull().orEmpty())
                .put("ps", JSONArray(item.photoPaths))
                .put("o", item.observation))
        }
    }

    private fun observacionesJson(obs: List<String>): JSONArray = JSONArray().apply {
        obs.forEach { put(it) }
    }

    private fun observacionesDesdeJson(o: JSONObject): List<String> {
        val arr = o.optJSONArray("observations") ?: return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }
    }

    private fun jsonTrifasico(st: TrifasicoState): JSONObject {
        val o = JSONObject()
        o.put("descripcion", st.registration.descripcion)
        o.put("ubicacion", st.registration.ubicacion)
        o.put("nivel", st.registration.nivel)
        o.put("tamanioTablero", st.registration.tamanioTablero)
        o.put("observations", observacionesJson(st.observations))
        o.put("reaprieteFoto", st.reaprietePhoto.orEmpty())
        o.put("aseoFoto", st.aseoPhoto.orEmpty())
        o.put("previousPhotos", fotosJson(st.previousPhotos))
        o.put("mediciones", medicionesJson(st.measurements.map { MeasurementDraft(it.variableId, it.value, it.photoPath, it.unit) }))
        o.put("measurementEvidenceMode", st.measurementEvidenceMode.name)
        o.put("measurementGroupModes", JSONObject(st.measurementGroupModes.mapValues { it.value.name }))
        o.put("measurementGroupPhotos", JSONObject(st.measurementGroupPhotos))
        o.put("checklistSchemaVersion", 3)
        o.put("checklist", checklistJson(st.checklist.map { ChecklistDraft(it.itemId, it.status, it.photoPaths, it.observation) }))
        return o
    }

    private fun jsonMonofasico(st: MonofasicoState): JSONObject {
        val o = JSONObject()
        o.put("descripcion", st.registration.descripcion)
        o.put("ubicacion", st.registration.ubicacion)
        o.put("nivel", st.registration.nivel)
        o.put("observations", observacionesJson(st.observations))
        o.put("reaprieteFoto", st.reaprietePhoto.orEmpty())
        o.put("aseoFoto", st.aseoPhoto.orEmpty())
        o.put("previousPhotos", fotosJson(st.previousPhotos))
        o.put("mediciones", medicionesJson(st.measurements.map { MeasurementDraft(it.variableId, it.value, it.photoPath, it.unit) }))
        o.put("checklistSchemaVersion", 3)
        o.put("checklist", checklistJson(st.checklist.map { ChecklistDraft(it.itemId, it.status, it.photoPaths, it.observation) }))
        return o
    }

    private fun medicionesDesdeJson(arr: JSONArray?, base: Map<String, MeasurementDraft>): Map<String, MeasurementDraft> {
        val mapa = base.toMutableMap()
        arr?.let { a ->
            for (j in 0 until a.length()) {
                val e = a.getJSONObject(j)
                val id = e.getString("id")
                mapa[id] = MeasurementDraft(
                    id = id,
                    value = e.optString("v"),
                    path = e.optString("p").ifEmpty { null },
                    unit = e.optString("u").ifEmpty { null }
                )
            }
        }
        return mapa
    }

    private fun checklistDesdeJson(arr: JSONArray?): Map<String, ChecklistDraft> {
        val mapa = mutableMapOf<String, ChecklistDraft>()
        arr?.let { a ->
            for (j in 0 until a.length()) {
                val e = a.getJSONObject(j)
                val fotos = e.optJSONArray("ps")?.let { lista ->
                    (0 until lista.length()).map { lista.optString(it) }.filter(String::isNotBlank)
                } ?: listOfNotNull(e.optString("p").ifEmpty { null })
                val id = e.getString("id")
                mapa[id] = ChecklistDraft(
                    id = id,
                    status = runCatching { ChecklistStatus.valueOf(e.optString("s")) }.getOrNull(),
                    photoPaths = fotos,
                    observation = e.optString("o")
                )
            }
        }
        return mapa
    }

    private val idsChecklistTrifasicoAnterior = mapOf(
        "tri_c1" to "tri_c2", "tri_c2" to "tri_c1", "tri_c3" to "tri_c21",
        "tri_c4" to "tri_c4", "tri_c5" to "tri_c12", "tri_c6" to "tri_c13",
        "tri_c7" to "tri_c14", "tri_c8" to "tri_c15", "tri_c9" to "tri_c16",
        "tri_c10" to "tri_c3", "tri_c11" to "tri_c20", "tri_c12" to "tri_c17",
        "tri_c13" to "tri_c8", "tri_c14" to "tri_c6", "tri_c15" to "tri_c22",
        "tri_c16" to "tri_c23", "tri_c17" to "tri_c5", "tri_c18" to "tri_c24",
        "tri_c19" to "tri_c25", "tri_c20" to "tri_c26", "tri_c21" to "tri_c27"
    )

    private val idsChecklistMonofasicoAnterior = mapOf(
        "mono_c1" to "mono_c1", "mono_c2" to "mono_c15", "mono_c3" to "mono_c6",
        "mono_c4" to "mono_c7", "mono_c5" to "mono_c9", "mono_c6" to "mono_c10",
        "mono_c7" to "mono_c14", "mono_c8" to "mono_c11", "mono_c9" to "mono_c16"
    )

    private fun trifasicoDesdeJson(o: JSONObject): TrifasicoState {
        val base = TrifasicoState()
        val mediciones = medicionesDesdeJson(o.optJSONArray("mediciones"), emptyMap())
        val checklistGuardado = checklistDesdeJson(o.optJSONArray("checklist"))
        val checklist = if (o.optInt("checklistSchemaVersion", 1) < 2) {
            checklistGuardado.values.associate { old ->
                (idsChecklistTrifasicoAnterior[old.id] ?: old.id) to old
            }
        } else checklistGuardado
        val modoAnterior = runCatching {
            MeasurementEvidenceMode.valueOf(o.optString("measurementEvidenceMode", MeasurementEvidenceMode.INDIVIDUAL.name))
        }.getOrDefault(MeasurementEvidenceMode.INDIVIDUAL)
        val modosGuardados = o.optJSONObject("measurementGroupModes")
        val modosPorGrupo = TrifasicoMeasurementGroups.all.associate { group ->
            val guardado = modosGuardados?.optString(group.id).orEmpty()
            group.id to (runCatching { MeasurementEvidenceMode.valueOf(guardado) }.getOrNull() ?: modoAnterior)
        }
        return base.copy(
            registration = base.registration.copy(
                descripcion = o.optString("descripcion"),
                ubicacion = o.optString("ubicacion"),
                nivel = o.optString("nivel"),
                tamanioTablero = o.optString("tamanioTablero"),
            ),
            previousPhotos = fotosDesdeJson(o.optJSONArray("previousPhotos")),
            measurements = base.measurements.map { m ->
                val d = mediciones[m.variableId]
                m.copy(value = d?.value ?: "", photoPath = d?.path, unit = d?.unit ?: m.unit)
            },
            measurementEvidenceMode = modoAnterior,
            measurementGroupModes = modosPorGrupo,
            measurementGroupPhotos = o.optJSONObject("measurementGroupPhotos")?.let { fotos ->
                TrifasicoMeasurementGroups.all.mapNotNull { group ->
                    fotos.optString(group.id).takeIf { it.isNotBlank() }?.let { group.id to it }
                }.toMap()
            }.orEmpty(),
            reaprietePhoto = o.optString("reaprieteFoto").ifEmpty { null },
            aseoPhoto = o.optString("aseoFoto").ifEmpty { null },
            checklist = base.checklist.map { c ->
                val d = checklist[c.itemId]
                c.copy(status = d?.status, photoPaths = d?.photoPaths.orEmpty(), observation = d?.observation.orEmpty())
            },
            observations = observacionesDesdeJson(o),
        )
    }

    private fun monofasicoDesdeJson(o: JSONObject): MonofasicoState {
        val base = MonofasicoState()
        val mediciones = medicionesDesdeJson(o.optJSONArray("mediciones"), emptyMap())
        val checklistGuardado = checklistDesdeJson(o.optJSONArray("checklist"))
        val checklist = if (o.optInt("checklistSchemaVersion", 1) < 3) {
            checklistGuardado.values.associate { old ->
                (idsChecklistMonofasicoAnterior[old.id] ?: old.id) to old
            }
        } else checklistGuardado
        return base.copy(
            registration = base.registration.copy(
                descripcion = o.optString("descripcion"),
                ubicacion = o.optString("ubicacion"),
                nivel = o.optString("nivel"),
            ),
            previousPhotos = fotosDesdeJson(o.optJSONArray("previousPhotos")),
            measurements = base.measurements.map { m ->
                val d = mediciones[m.variableId]
                m.copy(value = d?.value ?: "", photoPath = d?.path, unit = d?.unit ?: m.unit)
            },
            reaprietePhoto = o.optString("reaprieteFoto").ifEmpty { null },
            aseoPhoto = o.optString("aseoFoto").ifEmpty { null },
            checklist = base.checklist.map { c ->
                val d = checklist[c.itemId]
                c.copy(status = d?.status, photoPaths = d?.photoPaths.orEmpty(), observation = d?.observation.orEmpty())
            },
            observations = observacionesDesdeJson(o),
        )
    }
}
