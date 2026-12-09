package com.aring.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record GuardarRevisionInformeRequest(
        @NotNull List<@Valid FilaValorizacionDto> filas,
        String informacionAdicional,
        List<@Valid CorreccionTextoInformeDto> correcciones) {
}
