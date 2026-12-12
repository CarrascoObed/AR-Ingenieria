package com.aring.dto;

import com.aring.model.InformeTablero;

import java.time.Instant;

public record TableroResumenDto(
        Long id,
        Long tareaId,
        String clientOperationId,
        String tipoTablero,
        String tamanioTablero,
        String descripcion,
        String ubicacion,
        String nivel,
        Long tecnicoId,
        String tecnicoNombre,
        Instant fechaCreacion
) {
    public static TableroResumenDto from(InformeTablero tablero) {
        return new TableroResumenDto(
                tablero.getId(),
                tablero.getTarea().getId(),
                tablero.getClientOperationId(),
                tablero.getTipoTablero().getEtiqueta(),
                tablero.getTamanio(),
                tablero.getDescripcion(),
                tablero.getUbicacion(),
                tablero.getNivel(),
                tablero.getTecnico() == null ? null : tablero.getTecnico().getId(),
                tablero.getTecnico() == null ? "Técnico" : tablero.getTecnico().getNombre() + " " + tablero.getTecnico().getApellido(),
                tablero.getFechaCreacion()
        );
    }
}
