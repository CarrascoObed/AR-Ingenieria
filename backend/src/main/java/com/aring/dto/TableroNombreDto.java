package com.aring.dto;

public record TableroNombreDto(
        String descripcion,
        String ubicacion,
        String nivel,
        com.aring.model.TipoTablero tipoTablero,
        String tamanioTablero,
        String clientOperationId) {
}
