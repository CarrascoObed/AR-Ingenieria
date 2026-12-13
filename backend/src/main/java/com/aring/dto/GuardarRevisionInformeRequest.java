package com.aring.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public record GuardarRevisionInformeRequest(
        @NotNull List<FilaValorizacionDto> filas,
        String informacionAdicional) {
}
