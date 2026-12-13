package com.aring.dto;

public record RevisionInformeDto(
        Long tareaId,
        String estado,
        boolean informeFinalizado,
        boolean wordDesactualizado,
        boolean wordEdicionAbierta,
        java.util.List<FilaValorizacionDto> filas,
        String informacionAdicional) {
}
