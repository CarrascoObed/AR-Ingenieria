package com.aring.controller;

import com.aring.dto.InformeTableroDto;
import com.aring.dto.TableroNombreDto;
import com.aring.dto.TableroRequest;
import com.aring.dto.TableroResumenDto;
import com.aring.security.JwtUtil;
import com.aring.service.TableroService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tareas/{tareaId}/tableros")
public class TableroController {

    private final TableroService tableroService;
    private final JwtUtil jwtUtil;

    public TableroController(TableroService tableroService, JwtUtil jwtUtil) {
        this.tableroService = tableroService;
        this.jwtUtil = jwtUtil;
    }

    @PostMapping
    public InformeTableroDto crear(@PathVariable Long tareaId,
                                   @RequestHeader(value = "Authorization", required = false) String authorization,
                                   @Valid @RequestBody TableroRequest request) {
        return tableroService.crear(tareaId, request, tecnicoIdDeToken(authorization));
    }

    @PutMapping("/{operationId}")
    public InformeTableroDto actualizar(@PathVariable Long tareaId,
                                        @PathVariable String operationId,
                                        @RequestHeader(value = "Authorization", required = false) String authorization,
                                        @Valid @RequestBody TableroRequest request) {
        return tableroService.actualizar(tareaId, operationId, request, tecnicoIdDeToken(authorization));
    }

    @GetMapping
    public List<TableroResumenDto> listar(@PathVariable Long tareaId,
                                         @RequestHeader(value = "Authorization", required = false) String authorization) {
        return tableroService.listarPorTarea(tareaId, tecnicoIdDeToken(authorization));
    }

    @GetMapping("/{informeId}")
    public InformeTableroDto obtener(@PathVariable Long tareaId,
                                     @PathVariable Long informeId,
                                     @RequestHeader(value = "Authorization", required = false) String authorization) {
        return tableroService.obtener(tareaId, informeId, tecnicoIdDeToken(authorization));
    }

    @DeleteMapping("/{informeId}")
    public void eliminar(@PathVariable Long tareaId,
                         @PathVariable Long informeId,
                         @RequestHeader(value = "Authorization", required = false) String authorization) {
        tableroService.eliminar(tareaId, informeId, tecnicoIdDeToken(authorization));
    }

    @GetMapping("/nombres")
    public List<TableroNombreDto> listarNombres(@PathVariable Long tareaId,
                                                @RequestHeader(value = "Authorization", required = false) String authorization) {
        return tableroService.listarNombresPorTarea(tareaId, tecnicoIdDeToken(authorization));
    }

    private Long tecnicoIdDeToken(String authorization) {
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            if (jwtUtil.isValid(token)) {
                return jwtUtil.extractTecnicoId(token);
            }
        }
        return null;
    }
}
