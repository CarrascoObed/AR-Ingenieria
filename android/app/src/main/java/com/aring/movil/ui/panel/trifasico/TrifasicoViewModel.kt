package com.aring.movil.ui.panel.trifasico

import com.aring.movil.data.panel.ChecklistStatus
import com.aring.movil.data.panel.TableroDraftStore
import com.aring.movil.data.panel.PhotoSlot
import com.aring.movil.data.panel.TrifasicoState
import com.aring.movil.data.panel.MeasurementEvidenceMode
import com.aring.movil.data.panel.TrifasicoMeasurementGroups
import com.aring.movil.data.panel.TrifasicoValidation
import com.aring.movil.data.panel.ValidationResult
import com.aring.movil.data.TableroExistente
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class TrifasicoViewModel(private val tareaId: Int, private val inspectionId: String) {

    private val borradorInicial = TableroDraftStore.cargarTrifasico(tareaId, inspectionId)
    private val _state = MutableStateFlow(
        borradorInicial ?: TrifasicoState(inspectionId = inspectionId)
    )
    val state: StateFlow<TrifasicoState> = _state.asStateFlow()
    private val _changeVersion = MutableStateFlow(0)
    val changeVersion: StateFlow<Int> = _changeVersion.asStateFlow()

    init {
        if (borradorInicial?.finished == true) {
            _state.value = _state.value.copy(finished = false)
            TableroDraftStore.guardarTrifasico(tareaId, _state.value, inspectionId)
        }
    }

    private fun cambiar(transformar: (TrifasicoState) -> TrifasicoState) {
        _state.update(transformar)
        _changeVersion.update { it + 1 }
        TableroDraftStore.guardarTrifasico(tareaId, _state.value, inspectionId)
    }

    fun startNewInspection() {
        val nuevo = TrifasicoState(inspectionId = inspectionId)
        _state.value = nuevo
        TableroDraftStore.guardarTrifasico(tareaId, nuevo, inspectionId)
    }

    fun setDescripcion(value: String) =
        cambiar { it.copy(registration = it.registration.copy(descripcion = value)) }

    fun tableroDuplicado(tablerosServidor: List<TableroExistente>): Boolean =
        TableroDraftStore.hayTableroDuplicado(
            tareaId = tareaId,
            inspectionId = inspectionId,
            tipo = com.aring.movil.data.panel.TYPE_TRIFASICO,
            descripcion = state.value.registration.descripcion,
            ubicacion = state.value.registration.ubicacion,
            nivel = state.value.registration.nivel,
            tamanioTablero = state.value.registration.tamanioTablero,
            tablerosServidor = tablerosServidor
        )

    fun descripcionDuplicada(): Boolean = TableroDraftStore.hayDescripcionDuplicada(
        tareaId = tareaId,
        tipo = com.aring.movil.data.panel.TYPE_TRIFASICO,
        inspectionId = inspectionId,
        descripcion = state.value.registration.descripcion
    )

    fun marcarDuplicado() = TableroDraftStore.marcarDuplicado(tareaId, com.aring.movil.data.panel.TYPE_TRIFASICO, inspectionId)

    fun setUbicacion(value: String) =
        cambiar { it.copy(registration = it.registration.copy(ubicacion = value)) }

    fun setNivel(value: String) =
        cambiar { it.copy(registration = it.registration.copy(nivel = value)) }

    fun setTamanioTablero(value: String) =
        cambiar { it.copy(registration = it.registration.copy(tamanioTablero = value)) }

    fun setPreviousPhoto(index: Int, path: String?) =
        cambiar { st ->
            val existentes = st.previousPhotos.any { it.index == index }
            val actualizadas = when {
                existentes && index == 1 -> st.previousPhotos.map { if (it.index == index) it.copy(path = path) else it }
                existentes && path == null -> st.previousPhotos.filterNot { it.index == index }
                existentes -> st.previousPhotos.map { if (it.index == index) it.copy(path = path) else it }
            path != null -> st.previousPhotos + PhotoSlot(index, path)
                else -> st.previousPhotos
            }.sortedBy { it.index }
            st.copy(previousPhotos = actualizadas.ifEmpty { listOf(PhotoSlot(1)) })
        }

    fun setMeasurementValue(variableId: String, value: String) =
        cambiar { st ->
            st.copy(
                measurements = st.measurements.map {
                    if (it.variableId == variableId) it.copy(value = value) else it
                }
            )
        }

    fun setMeasurementUnit(variableId: String, unit: String) =
        cambiar { st ->
            st.copy(measurements = st.measurements.map {
                if (it.variableId == variableId) it.copy(unit = unit) else it
            })
        }

    fun setMeasurementPhoto(variableId: String, path: String?) =
        cambiar { st ->
            st.copy(
                measurements = st.measurements.map {
                    if (it.variableId == variableId) it.copy(photoPath = path) else it
                }
            )
        }

    fun setMeasurementEvidenceMode(mode: MeasurementEvidenceMode) =
        cambiar { st ->
            st.copy(
                measurementEvidenceMode = mode,
                measurementGroupModes = TrifasicoMeasurementGroups.all.associate { it.id to mode }
            )
        }

    fun setMeasurementGroupMode(groupId: String, mode: MeasurementEvidenceMode) =
        cambiar { st -> st.copy(measurementGroupModes = st.measurementGroupModes + (groupId to mode)) }

    fun setMeasurementGroupPhoto(groupId: String, path: String?) =
        cambiar { st ->
            st.copy(measurementGroupPhotos = st.measurementGroupPhotos.toMutableMap().apply {
                if (path == null) remove(groupId) else put(groupId, path)
            })
        }

    fun setReaprietePhoto(path: String?) = cambiar { it.copy(reaprietePhoto = path) }

    fun setAseoPhoto(path: String?) = cambiar { it.copy(aseoPhoto = path) }

    fun setChecklistStatus(itemId: String, status: ChecklistStatus) =
        cambiar { st ->
            st.copy(
                checklist = st.checklist.map {
                    if (it.itemId == itemId) it.copy(status = status) else it
                }
            )
        }

    fun setChecklistPhoto(itemId: String, path: String?) =
        cambiar { st ->
            st.copy(
                checklist = st.checklist.map {
                    if (it.itemId == itemId) {
                        it.copy(photoPaths = if (path == null) emptyList() else listOf(path))
                    } else it
                }
            )
        }

    fun addChecklistPhoto(itemId: String, path: String) =
        cambiar { st ->
            st.copy(checklist = st.checklist.map {
                if (it.itemId == itemId) it.copy(photoPaths = it.photoPaths + path) else it
            })
        }

    fun replaceChecklistPhoto(itemId: String, index: Int, path: String) =
        cambiar { st ->
            st.copy(checklist = st.checklist.map { item ->
                if (item.itemId == itemId && index in item.photoPaths.indices) {
                    item.copy(photoPaths = item.photoPaths.toMutableList().also { it[index] = path })
                } else item
            })
        }

    fun removeChecklistPhoto(itemId: String, index: Int) =
        cambiar { st ->
            st.copy(checklist = st.checklist.map { item ->
                if (item.itemId == itemId) {
                    item.copy(photoPaths = item.photoPaths.filterIndexed { photoIndex, _ -> photoIndex != index })
                } else item
            })
        }

    fun setChecklistObservation(itemId: String, value: String) =
        cambiar { st ->
            st.copy(checklist = st.checklist.map { if (it.itemId == itemId) it.copy(observation = value) else it })
        }

    fun setObservation(index: Int, value: String) =
        cambiar { st ->
            val lista = st.observations.toMutableList()
            while (lista.size <= index) lista.add("")
            lista[index] = value
            st.copy(observations = lista)
        }

    fun addObservation() = cambiar { st -> st.copy(observations = st.observations + "") }

    fun removeObservation(index: Int) =
        cambiar { st ->
            st.copy(observations = st.observations.filterIndexed { i, _ -> i != index })
        }

    fun validate(phase: Int): ValidationResult = TrifasicoValidation.validate(_state.value, phase)

    fun finalize() {
        cambiar { it.copy(finished = true) }
    }
}
