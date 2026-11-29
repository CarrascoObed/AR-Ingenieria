package com.aring.movil.data.panel

/**
 * Validaciones EXCLUSIVAS del flujo trifásico.
 */
object TrifasicoValidation {

    fun validate(state: TrifasicoState, phase: Int): ValidationResult = when (phase) {
        1 -> validateRegistro(state)
        2 -> validateEvidenciasPrevias(state)
        3 -> validateVariables(state)
        4 -> validateChecklist(state)
        else -> ValidationResult.ok()
    }

    private fun validateRegistro(state: TrifasicoState): ValidationResult {
        val r = state.registration
        if (r.descripcion.isBlank()) return ValidationResult.fail("Complete el campo Descripción")
        if (r.ubicacion.isBlank()) return ValidationResult.fail("Complete el campo Ubicación")
        if (r.nivel.isBlank()) return ValidationResult.fail("Complete el campo Piso")
        if (r.tamanioTablero.isBlank()) {
            return ValidationResult.fail("Seleccione el Tamaño de tablero")
        }
        return ValidationResult.ok()
    }

    private fun validateEvidenciasPrevias(state: TrifasicoState): ValidationResult {
        if (state.previousPhotos.none { it.path != null }) {
            return ValidationResult.fail("Debe tomar al menos una evidencia previa")
        }
        return ValidationResult.ok()
    }

    private fun validateVariables(state: TrifasicoState): ValidationResult {
        state.measurements.forEach { m ->
            val group = TrifasicoMeasurementGroups.groupFor(m.variableId)
            val mode = group?.let { state.measurementGroupModes[it.id] ?: state.measurementEvidenceMode }
            val hasGroupPhoto = mode == MeasurementEvidenceMode.GRUPAL &&
                group?.let { state.measurementGroupPhotos[it.id] != null } == true
            if (!hasGroupPhoto && m.photoPath == null) {
                return ValidationResult.fail("Debe tomar la fotografía de ${m.label}")
            }
            if (requiereValorNumerico(m.unit) && !esValorNumerico(m.value)) {
                return ValidationResult.fail("Ingrese un valor numérico para ${m.label}")
            }
        }
        if (state.reaprietePhoto == null) {
            return ValidationResult.fail("Debe tomar la fotografía de Reapriete")
        }
        if (state.aseoPhoto == null) {
            return ValidationResult.fail("Debe tomar la fotografía de Aseo")
        }
        return ValidationResult.ok()
    }

    private fun validateChecklist(state: TrifasicoState): ValidationResult {
        state.checklist.forEach { item ->
            if (item.status == null) {
                return ValidationResult.fail("Seleccione estado para: ${item.label}")
            }
            if (item.status == ChecklistStatus.CR && item.photoPath == null) {
                return ValidationResult.fail("Evidencia fotográfica requerida para: ${item.label}")
            }
        }
        return ValidationResult.ok()
    }

}
