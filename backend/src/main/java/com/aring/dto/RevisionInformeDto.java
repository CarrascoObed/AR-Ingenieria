package com.aring.dto;

import java.util.List;

public record RevisionInformeDto(
        Long tareaId,
        String estado,
        boolean informeFinalizado,
        List<FilaValorizacionDto> filas,
        String informacionAdicional,
        List<CorreccionTextoInformeDto> correcciones) {
}
