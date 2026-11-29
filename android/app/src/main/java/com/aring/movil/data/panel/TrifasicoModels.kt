package com.aring.movil.data.panel

data class TrifasicoRegistration(
    val descripcion: String = "",
    val ubicacion: String = "",
    val nivel: String = "",
    val tamanioTablero: String = ""
)

data class TrifasicoMeasurement(
    val variableId: String,
    val label: String,
    val unit: String,
    val value: String = "",
    val photoPath: String? = null
)

enum class MeasurementEvidenceMode { INDIVIDUAL, GRUPAL }

data class MeasurementEvidenceGroup(
    val id: String,
    val title: String,
    val measurementIds: List<String>
)

object TrifasicoMeasurementGroups {
    val all = listOf(
        MeasurementEvidenceGroup("corrientes", "Corrientes (I1, I2 e I3)", listOf("tri_corriente1", "tri_corriente2", "tri_corriente3")),
        MeasurementEvidenceGroup("voltajes_trifasicos", "Voltajes trifásicos (F1-F2, F1-F3 y F2-F3)", listOf("tri_vf1f2", "tri_vf1f3", "tri_vf2f3")),
        MeasurementEvidenceGroup("voltajes_monofasicos", "Voltajes monofásicos (F1-N, F2-N y F3-N)", listOf("tri_vf1n", "tri_vf2n", "tri_vf3n"))
    )

    fun groupFor(measurementId: String): MeasurementEvidenceGroup? =
        all.firstOrNull { measurementId in it.measurementIds }
}

data class TrifasicoChecklistItem(
    val itemId: String,
    val label: String,
    val status: ChecklistStatus? = null,
    val photoPaths: List<String> = emptyList(),
    val observation: String = ""
) {
    /** Primera evidencia para mantener compatibilidad con los flujos anteriores. */
    val photoPath: String? get() = photoPaths.firstOrNull()
}

data class TrifasicoState(
    val inspectionId: String = newId(),
    val registration: TrifasicoRegistration = TrifasicoRegistration(),
    val previousPhotos: List<PhotoSlot> = listOf(PhotoSlot(1)),
    val measurements: List<TrifasicoMeasurement> = TrifasicoConfig.variables
        .map { TrifasicoMeasurement(it.id, it.label, it.unit) },
    val measurementEvidenceMode: MeasurementEvidenceMode = MeasurementEvidenceMode.INDIVIDUAL,
    val measurementGroupModes: Map<String, MeasurementEvidenceMode> = TrifasicoMeasurementGroups.all
        .associate { it.id to MeasurementEvidenceMode.INDIVIDUAL },
    val measurementGroupPhotos: Map<String, String> = emptyMap(),
    val reaprietePhoto: String? = null,
    val aseoPhoto: String? = null,
    val checklist: List<TrifasicoChecklistItem> = TrifasicoConfig.checklist
        .map { TrifasicoChecklistItem(it.id, it.label) },
    val observations: List<String> = emptyList(),
    val isSaving: Boolean = false,
    val finished: Boolean = false
)
