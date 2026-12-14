package com.aring.movil.data

import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

object Repositorio {

    val tecnicos = mutableStateListOf<Tecnico>()
    val tareas = mutableStateListOf<Tarea>()

    suspend fun login(username: String, password: String): Tecnico {
        val json = ApiService.login(username.trim(), password)
        if (json.optString("rol") != "ROLE_TECNICO") {
            throw ApiException("Esta aplicación móvil es exclusiva para técnicos.", 403)
        }
        ApiService.token = json.getString("token")
        val tecnicoId = json.optInt("tecnicoId", -1)
        val lista = runCatching { ApiService.tecnicos().let(::tecnicosDesdeJson) }.getOrDefault(emptyList())
        tecnicos.clear()
        tecnicos.addAll(lista)
        val base = lista.firstOrNull { it.id == tecnicoId } ?: Tecnico(
            id = tecnicoId,
            nombre = json.optString("nombre"),
            apellido = json.optString("apellido"),
            rut = json.optString("username"),
            password = password,
            contactoNombre = "",
            contactoApellido = "",
            contactoTelefono = "",
        )
        return base.copy(password = password)
    }

    /** Aplica los cierres e inicios pendientes sin anticipar el estado final del servidor. */
    private fun conEstadoLocal(t: Tarea): Tarea {
        val pendientes = runCatching { OfflineSync.informes(t.id).size }.getOrDefault(0)
        return when {
            OfflineSync.pendiente(t.id) ->
                t.copy(estado = "En proceso", sincronizacionPendiente = true, tablerosRealizados = t.tablerosRealizados + pendientes)
            runCatching { OfflineSync.pendienteInicio(t.id) }.getOrDefault(false) ->
                t.copy(estado = "En proceso", sincronizacionPendiente = true, tablerosRealizados = t.tablerosRealizados + pendientes)
            pendientes > 0 -> t.copy(tablerosRealizados = t.tablerosRealizados + pendientes)
            else -> t
        }
    }

    /** Carga la última lista persistida para mostrarla sin esperar una respuesta de red. */
    fun cargarCacheLocal(tecnicoId: Int) {
        val cache = OfflineTaskCache.load(tecnicoId) ?: return
        val locales = tareasDesdeJson(cache).map(::conEstadoLocal)
        tareas.clear()
        tareas.addAll(locales)
    }

    suspend fun cargarTecnico(tecnicoId: Int) {
        // La pantalla carga la caché antes de llamar aquí. Si falla la API, se propaga
        // el error para no presentar una caché vacía como si el servidor no tuviera tareas.
        val respuesta = ApiService.tareasMias(tecnicoId)
        reconciliarConServidor(tecnicoId, tareasDesdeJson(respuesta))
        val tecs = runCatching { ApiService.tecnicos().let(::tecnicosDesdeJson) }.getOrDefault(emptyList())
        tecnicos.clear()
        tecnicos.addAll(tecs)
    }

    /** Actualiza estados y datos del servidor, conserva tareas locales pendientes de sincronización. */
    suspend fun consultarNuevasTareasAsignadas(tecnicoId: Int): Int {
        val respuesta = ApiService.tareasMias(tecnicoId)
        return reconciliarConServidor(tecnicoId, tareasDesdeJson(respuesta))
    }

    /** El servidor manda sobre la asignación; solo sobreviven locales con trabajo offline pendiente. */
    private fun reconciliarConServidor(tecnicoId: Int, tareasServidor: List<Tarea>): Int {
        val locales = tareas.toList()
        val idsLocales = locales.mapTo(mutableSetOf()) { it.id }
        val delServidor = tareasServidor
            .filter { it.esDeTecnico(tecnicoId) }
            .map(::conEstadoLocal)
        val idsServidor = delServidor.mapTo(mutableSetOf()) { it.id }
        val pendientesLocales = locales
            .filter {
                it.esDeTecnico(tecnicoId) && it.id !in idsServidor &&
                    OfflineSync.tieneOperacionPendiente(it.id)
            }
            .map(::conEstadoLocal)

        val reconciliadas = delServidor + pendientesLocales
        tareas.clear()
        tareas.addAll(reconciliadas)
        OfflineTaskCache.save(tecnicoId, tareas.toList())
        return delServidor.count { it.id !in idsLocales }
    }

    suspend fun recargarTecnicos() {
        val actualizados = tecnicosDesdeJson(ApiService.tecnicos())
        tecnicos.clear()
        tecnicos.addAll(actualizados)
    }

    suspend fun cambiarEstadoTarea(id: Int, nuevoEstado: String) {
        reemplazarTarea(tareaDesdeJson(ApiService.cambiarEstadoTarea(id, estadoApiDesdeEtiqueta(nuevoEstado))))
    }

    fun tareasDeTecnico(tecnicoId: Int): List<Tarea> =
        tareas
            .filter {
                it.esDeTecnico(tecnicoId) &&
                    (it.estado.equals("No iniciada", ignoreCase = true)
                        || it.estado.equals("En proceso", ignoreCase = true))
            }
            .sortedBy { it.id }

    /** Tareas finalizadas confirmadas en el servidor; histórico de solo lectura del técnico. */
    fun finalizadasDeTecnico(tecnicoId: Int): List<Tarea> =
        tareas
            .filter { it.esDeTecnico(tecnicoId) && it.estado == "Finalizada" && !it.sincronizacionPendiente }
            .sortedByDescending { it.id }

    fun registrarTableroEnDispositivo(tareaId: Int) {
        val index = tareas.indexOfFirst { it.id == tareaId }
        if (index >= 0) reemplazarTarea(tareas[index].copy(tablerosRealizados = tareas[index].tablerosRealizados + 1))
    }

    suspend fun iniciarTarea(id: Int, ayudantesIds: List<Int>) {
        reemplazarTarea(tareaDesdeJson(ApiService.iniciarTarea(id, ayudantesIds)))
    }

    suspend fun actualizarAyudantes(id: Int, ayudantesIds: List<Int>): Tarea {
        val tarea = tareaDesdeJson(ApiService.actualizarAyudantes(id, ayudantesIds))
        reemplazarTarea(tarea)
        Prefs.leerTecnico()?.id?.let { tecnicoId -> OfflineTaskCache.save(tecnicoId, tareas.toList()) }
        return tarea
    }

    fun formatearFecha(iso: String): String {
        if (iso.isBlank()) return ""
        return try {
            val zoned = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault())
            SimpleDateFormat("dd MMM, HH:mm", Locale("es", "CL"))
                .format(Date.from(zoned.toInstant()))
        } catch (_: Exception) {
            try {
                val d = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).parse(iso)
                SimpleDateFormat("dd MMM, HH:mm", Locale("es", "CL")).format(d)
            } catch (_: Exception) {
                iso
            }
        }
    }

    private fun reemplazarTarea(tarea: Tarea) {
        val i = tareas.indexOfFirst { it.id == tarea.id }
        if (i >= 0) tareas[i] = tarea else tareas.add(0, tarea)
        val tecnicoId = Prefs.leerTecnico()?.id
        if (tecnicoId != null) OfflineTaskCache.save(tecnicoId, tareas.toList())
    }

    private fun estadoApiDesdeEtiqueta(etiqueta: String): String = when (etiqueta) {
        "En proceso" -> "EN_PROCESO"
        "Finalizada" -> "FINALIZADA"
        else -> "NO_INICIADA"
    }

    private fun estadoDesdeJson(estado: String): String = when (
        estado.trim().uppercase(Locale.ROOT).replace(' ', '_')
    ) {
        "NO_INICIADA" -> "No iniciada"
        "EN_PROCESO" -> "En proceso"
        "FINALIZADA" -> "Finalizada"
        else -> estado.trim()
    }

    private fun tipoDesdeEtiqueta(etiqueta: String): String = when (etiqueta.lowercase()) {
        "mantenimiento" -> "MANTENIMIENTO"
        "reparación", "reparacion" -> "REPARACION"
        "cotización", "cotizacion" -> "COTIZACION"
        else -> etiqueta.uppercase(Locale.ROOT)
    }

    private fun tareaDesdeJson(o: JSONObject): Tarea = Tarea(
        id = o.getInt("id"),
        codigo = o.optString("codigo"),
        tipo = tipoDesdeEtiqueta(o.optString("tipo")),
        estado = estadoDesdeJson(o.optString("estado")),
        nombreRecinto = o.optString("nombreRecinto"),
        direccion = o.optString("direccion"),
        descripcion = o.optString("descripcion"),
        tecnicoCabeceraId = o.optJSONObject("tecnicoCabecera")?.optInt("id") ?: o.optInt("tecnicoCabeceraId"),
        tecnicoAyudantesIds = (o.optJSONArray("tecnicoAyudantesIds") ?: JSONArray()).let { arr ->
            (0 until arr.length()).map { arr.optInt(it) }
        },
        fechaInicio = o.optString("fechaInicio").ifEmpty { null },
        tablerosRealizados = o.optInt("tablerosRealizados"),
    )

    private fun tecnicoDesdeJson(o: JSONObject): Tecnico = Tecnico(
        id = o.getInt("id"),
        nombre = o.optString("nombre"),
        apellido = o.optString("apellido"),
        rut = o.optString("rut"),
        password = "",
        contactoNombre = o.optString("contactoNombre"),
        contactoApellido = o.optString("contactoApellido"),
        contactoTelefono = o.optString("contactoTelefono"),
    )

    private fun tareasDesdeJson(arr: JSONArray): List<Tarea> =
        (0 until arr.length()).map { tareaDesdeJson(arr.getJSONObject(it)) }

    private fun tecnicosDesdeJson(arr: JSONArray): List<Tecnico> =
        (0 until arr.length()).map { tecnicoDesdeJson(arr.getJSONObject(it)) }

}
