package com.aring.dto;

import java.time.Instant;

public record ResumenTareaInformeDto(
        Long id,
        String codigo,
        String tipoTarea,
        String direccion,
        String nombreRecinto,
        String nombreTecnico,
        Instant fechaInicio,
        Instant fechaFin,
        boolean tieneTableros,
        String estadoRevision,
        boolean wordDesactualizado,
        boolean wordEdicionAbierta,
        boolean wordRevisado) {
}
