package com.aring.dto;

public record FilaValorizacionDto(
        String id,
        String piso,
        String ubicacion,
        String descripcion,
        String tipoTablero,
        String tamanioTablero,
        String observacion,
        String criticidad,
        String valorReparacion) {
}
