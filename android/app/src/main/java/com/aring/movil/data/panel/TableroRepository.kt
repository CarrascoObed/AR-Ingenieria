package com.aring.movil.data.panel

import com.aring.movil.data.ApiService
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

object TableroRepository {

    fun buildTrifasico(tareaId: Int, tecnicoId: Int, st: TrifasicoState): JSONObject {
        val root = base(tareaId, tecnicoId, TYPE_TRIFASICO, st.registration.descripcion, st.registration.ubicacion, st.registration.nivel)
        root.put("clientOperationId", st.inspectionId)
        root.put("duplicateNameConfirmed", TableroDraftStore.duplicadoConfirmadoParaNombre(
            tareaId, TYPE_TRIFASICO, st.inspectionId, st.registration.descripcion
        ))
        val creadoEn = TableroDraftStore.fechaCreacion(tareaId, TYPE_TRIFASICO, st.inspectionId, tecnicoId)
        root.put("fechaRealizacion", if (creadoEn > 0L) Instant.ofEpochMilli(creadoEn).toString() else Instant.now().toString())
        root.put("tamanioTablero", st.registration.tamanioTablero)
        root.put("mediciones", medicionesTrifasicas(st))
        root.put("checklist", checklistTrifasico(st.checklist))
        root.put("imagenes", imagenes(
            st.previousPhotos,
            st.reaprietePhoto,
            st.aseoPhoto,
            st.checklist.map { it.itemId to it.photoPaths }
        ))
        root.put("observaciones", observacionesFinales(st.observations, st.checklist.map { Triple(it.label, it.status, it.observation) }))
        return root
    }

    fun buildMonofasico(tareaId: Int, tecnicoId: Int, st: MonofasicoState): JSONObject {
        val root = base(tareaId, tecnicoId, TYPE_MONOFASICO, st.registration.descripcion, st.registration.ubicacion, st.registration.nivel)
        root.put("clientOperationId", st.inspectionId)
        root.put("duplicateNameConfirmed", TableroDraftStore.duplicadoConfirmadoParaNombre(
            tareaId, TYPE_MONOFASICO, st.inspectionId, st.registration.descripcion
        ))
        val creadoEn = TableroDraftStore.fechaCreacion(tareaId, TYPE_MONOFASICO, st.inspectionId, tecnicoId)
        root.put("fechaRealizacion", if (creadoEn > 0L) Instant.ofEpochMilli(creadoEn).toString() else Instant.now().toString())
        root.put("mediciones", medicionesMonofasicas(st.measurements))
        root.put("checklist", checklistMonofasico(st.checklist))
        root.put("imagenes", imagenes(
            st.previousPhotos,
            st.reaprietePhoto,
            st.aseoPhoto,
            st.checklist.map { it.itemId to it.photoPaths }
        ))
        root.put("observaciones", observacionesFinales(st.observations, st.checklist.map { Triple(it.label, it.status, it.observation) }))
        return root
    }

    private fun base(
        tareaId: Int,
        tecnicoId: Int,
        tipo: String,
        descripcion: String,
        ubicacion: String,
        nivel: String
    ): JSONObject {
        val root = JSONObject()
        root.put("tareaId", tareaId)
        root.put("tipoTablero", tipo)
        root.put("descripcion", descripcion)
        root.put("ubicacion", ubicacion)
        root.put("nivel", nivel)
        root.put("tecnicoId", tecnicoId)
        return root
    }

    private fun medicionesTrifasicas(state: TrifasicoState): JSONArray {
        val arr = JSONArray()
        state.measurements.forEach { m ->
            val o = JSONObject()
            o.put("variableId", m.variableId)
            o.put("label", m.label)
            o.put("unit", m.unit)
            o.put("valor", m.value)
            val group = TrifasicoMeasurementGroups.groupFor(m.variableId)
            val mode = group?.let { state.measurementGroupModes[it.id] ?: state.measurementEvidenceMode }
            val path = if (mode == MeasurementEvidenceMode.GRUPAL && group != null) {
                state.measurementGroupPhotos[group.id]
            } else m.photoPath
            ApiService.fotoBase64(path)?.let { o.put("fotoBase64", it) }
            arr.put(o)
        }
        return arr
    }

    private fun medicionesMonofasicas(items: List<MonofasicoMeasurement>): JSONArray {
        val arr = JSONArray()
        items.forEach { m ->
            val o = JSONObject()
            o.put("variableId", m.variableId)
            o.put("label", m.label)
            o.put("unit", m.unit)
            o.put("valor", m.value)
            ApiService.fotoBase64(m.photoPath)?.let { o.put("fotoBase64", it) }
            arr.put(o)
        }
        return arr
    }

    private fun checklistTrifasico(items: List<TrifasicoChecklistItem>): JSONArray {
        val arr = JSONArray()
        items.forEach { c ->
            val o = JSONObject()
            o.put("itemId", c.itemId)
            o.put("label", c.label)
            c.status?.let { o.put("status", it.name) }
            ApiService.fotoBase64(c.photoPath)?.let { o.put("fotoBase64", it) }
            arr.put(o)
        }
        return arr
    }

    private fun checklistMonofasico(items: List<MonofasicoChecklistItem>): JSONArray {
        val arr = JSONArray()
        items.forEach { c ->
            val o = JSONObject()
            o.put("itemId", c.itemId)
            o.put("label", c.label)
            c.status?.let { o.put("status", it.name) }
            ApiService.fotoBase64(c.photoPath)?.let { o.put("fotoBase64", it) }
            arr.put(o)
        }
        return arr
    }

    private fun imagenes(
        previas: List<PhotoSlot>,
        reapriete: String?,
        aseo: String?,
        checklist: List<Pair<String, List<String>>> = emptyList()
    ): JSONArray {
        val arr = JSONArray()
        previas.forEach { slot ->
            ApiService.fotoBase64(slot.path)?.let { base64 ->
                arr.put(JSONObject()
                    .put("categoria", "PREVIA")
                    .put("indice", slot.index)
                    .put("base64", base64))
            }
        }
        ApiService.fotoBase64(reapriete)?.let { base64 ->
            arr.put(JSONObject()
                .put("categoria", "REAPRIETE")
                .put("indice", 1)
                .put("base64", base64))
        }
        ApiService.fotoBase64(aseo)?.let { base64 ->
            arr.put(JSONObject()
                .put("categoria", "ASEO")
                .put("indice", 1)
                .put("base64", base64))
        }
        checklist.forEach { (itemId, paths) ->
            paths.drop(1).forEachIndexed { indice, path ->
                ApiService.fotoBase64(path)?.let { base64 ->
                    arr.put(JSONObject()
                        .put("categoria", "CHECKLIST:$itemId")
                        .put("indice", indice + 2)
                        .put("base64", base64))
                }
            }
        }
        return arr
    }

    private fun observacionesFinales(
        observaciones: List<String>,
        checklist: List<Triple<String, ChecklistStatus?, String>>
    ): JSONArray = JSONArray().apply {
        observaciones.forEach { put(it) }
        checklist.filter { it.second == ChecklistStatus.CR }
            .forEach { (label, _, observation) ->
                observation.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { comentario -> put("$label: $comentario") }
            }
    }
}
