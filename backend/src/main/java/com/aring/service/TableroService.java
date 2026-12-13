package com.aring.service;

import com.aring.dto.InformeTableroDto;
import com.aring.dto.TableroNombreDto;
import com.aring.dto.TableroRequest;
import com.aring.dto.TableroResumenDto;
import com.aring.exception.ApiException;
import com.aring.model.ChecklistTablero;
import com.aring.model.ImagenTablero;
import com.aring.model.InformeTablero;
import com.aring.model.MedicionTablero;
import com.aring.model.ObservacionTablero;
import com.aring.model.Tarea;
import com.aring.model.Tecnico;
import com.aring.model.TipoTablero;
import com.aring.repository.InformeTableroRepository;
import com.aring.repository.TareaRepository;
import com.aring.repository.TecnicoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class TableroService {

    private final InformeTableroRepository informeTableroRepository;
    private final TareaRepository tareaRepository;
    private final TecnicoRepository tecnicoRepository;

    public TableroService(InformeTableroRepository informeTableroRepository,
                          TareaRepository tareaRepository,
                          TecnicoRepository tecnicoRepository) {
        this.informeTableroRepository = informeTableroRepository;
        this.tareaRepository = tareaRepository;
        this.tecnicoRepository = tecnicoRepository;
    }

    @Transactional
    public InformeTableroDto crear(Long tareaId, TableroRequest request, Long tecnicoIdToken) {
        Tarea tarea = tareaRepository.findByIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));

        validarTecnicoParticipante(tarea, tecnicoIdToken);

        if (request.getClientOperationId() != null && !request.getClientOperationId().isBlank()) {
            var existente = informeTableroRepository.findByClientOperationId(request.getClientOperationId());
            if (existente.isPresent()) {
                InformeTablero guardado = existente.get();
                if (!guardado.getTarea().getId().equals(tareaId)) {
                    throw new ApiException("La clave de operación ya fue usada por otra tarea.", HttpStatus.CONFLICT);
                }
                if (guardado.getTecnico() == null || !guardado.getTecnico().getId().equals(tecnicoIdToken)) {
                    throw new ApiException("Solo el técnico que creó este tablero puede modificarlo.", HttpStatus.FORBIDDEN);
                }
                if (tarea.getEstado() == com.aring.model.EstadoTarea.EN_PROCESO) {
                    aplicarContenido(guardado, request);
                    informeTableroRepository.save(guardado);
                }
                return InformeTableroDto.from(guardado);
            }
        }

        String nombreNormalizado = normalizarDescripcion(request.getDescripcion());
        boolean nombreYaExiste = informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tareaId).stream()
                .anyMatch(tablero -> normalizarDescripcion(tablero.getDescripcion()).equals(nombreNormalizado));
        if (nombreYaExiste && !request.isDuplicateNameConfirmed()) {
            throw new ApiException(
                    "Ya existe un tablero con ese nombre en esta tarea. Confirma la creación o cambia el nombre.",
                    HttpStatus.CONFLICT);
        }

        if (tarea.getEstado() != com.aring.model.EstadoTarea.EN_PROCESO) {
            throw new ApiException("Solo se pueden guardar tableros mientras la tarea está en proceso.", HttpStatus.CONFLICT);
        }

        InformeTablero informe = new InformeTablero();
        informe.setTarea(tarea);
        informe.setClientOperationId(request.getClientOperationId());
        try {
            informe.setTipoTablero(TipoTablero.valueOf(request.getTipoTablero()));
        } catch (IllegalArgumentException e) {
            throw new ApiException("Tipo de tablero inválido: " + request.getTipoTablero(), HttpStatus.BAD_REQUEST);
        }
        informe.setDescripcion(request.getDescripcion().trim());
        informe.setUbicacion(request.getUbicacion().trim());
        informe.setNivel(request.getNivel().trim());
        informe.setReapriete(request.getReapriete());
        informe.setAseo(request.getAseo());
        informe.setTamanio(request.getTamanioTablero());
        informe.setFechaCreacion(request.getFechaRealizacion() != null
                ? request.getFechaRealizacion()
                : Instant.now());

        informe.setTecnico(tecnicoRepository.findById(tecnicoIdToken)
                .orElseThrow(() -> new ApiException("El técnico autenticado no existe.", HttpStatus.FORBIDDEN)));

        request.getMediciones().forEach(m -> {
            MedicionTablero med = new MedicionTablero();
            med.setVariableId(m.getVariableId());
            med.setLabel(m.getLabel());
            med.setUnit(m.getUnit());
            med.setValor(m.getValor());
            med.setFotoBase64(m.getFotoBase64());
            informe.getMediciones().add(med);
        });

        request.getChecklist().forEach(c -> {
            ChecklistTablero item = new ChecklistTablero();
            item.setItemId(c.getItemId());
            item.setLabel(c.getLabel());
            item.setStatus(c.getStatus());
            item.setFotoBase64(c.getFotoBase64());
            informe.getChecklist().add(item);
        });

        request.getImagenes().forEach(i -> {
            ImagenTablero img = new ImagenTablero();
            img.setCategoria(i.getCategoria());
            img.setIndice(i.getIndice());
            img.setBase64(i.getBase64());
            informe.getImagenes().add(img);
        });

        int orden = 0;
        for (String obs : request.getObservaciones()) {
            ObservacionTablero observacion = new ObservacionTablero();
            observacion.setTexto(obs);
            observacion.setOrden(orden++);
            informe.getObservaciones().add(observacion);
        }

        informeTableroRepository.save(informe);
        tarea.setTablerosRealizados(tarea.getTablerosRealizados() + 1);
        tareaRepository.save(tarea);
        return InformeTableroDto.from(informe);
    }

    private String normalizarDescripcion(String descripcion) {
        if (descripcion == null) return "";
        return java.text.Normalizer.normalize(descripcion.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("\\s+", " ")
                .toLowerCase(java.util.Locale.ROOT);
    }

    /** Actualiza un informe existente en su mismo registro, conservando su fecha y orden original. */
    @Transactional
    public InformeTableroDto actualizar(Long tareaId, String operationId, TableroRequest request, Long tecnicoIdToken) {
        if (operationId == null || operationId.isBlank()
                || (request.getClientOperationId() != null && !operationId.equals(request.getClientOperationId()))) {
            throw new ApiException("La clave del tablero no coincide con la solicitud.", HttpStatus.BAD_REQUEST);
        }
        Tarea tarea = tareaRepository.findByIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        validarTecnicoParticipante(tarea, tecnicoIdToken);
        if (tarea.getEstado() != com.aring.model.EstadoTarea.EN_PROCESO) {
            throw new ApiException("Solo se pueden editar tableros mientras la tarea está en proceso.",
                    HttpStatus.CONFLICT);
        }
        InformeTablero informe = informeTableroRepository.findByClientOperationId(operationId).orElse(null);
        if (informe == null) {
            throw new ApiException("No se encontró el informe original del tablero para actualizar.", HttpStatus.NOT_FOUND);
        }
        if (!informe.getTarea().getId().equals(tareaId)) {
            throw new ApiException("El tablero no pertenece a esta tarea.", HttpStatus.CONFLICT);
        }
        if (informe.getTecnico() == null || !informe.getTecnico().getId().equals(tecnicoIdToken)) {
            throw new ApiException("Solo el técnico que creó este tablero puede modificarlo.", HttpStatus.FORBIDDEN);
        }

        try {
            informe.setTipoTablero(TipoTablero.valueOf(request.getTipoTablero()));
        } catch (IllegalArgumentException e) {
            throw new ApiException("Tipo de tablero inválido: " + request.getTipoTablero(), HttpStatus.BAD_REQUEST);
        }
        informe.setDescripcion(request.getDescripcion().trim());
        informe.setUbicacion(request.getUbicacion().trim());
        informe.setNivel(request.getNivel().trim());
        informe.setTamanio(request.getTamanioTablero());
        informe.setReapriete(request.getReapriete());
        informe.setAseo(request.getAseo());
        // fechaCreacion, id, técnico y Tarea se conservan para no alterar el historial.

        informe.getMediciones().clear();
        request.getMediciones().forEach(m -> {
            MedicionTablero med = new MedicionTablero();
            med.setVariableId(m.getVariableId()); med.setLabel(m.getLabel()); med.setUnit(m.getUnit());
            med.setValor(m.getValor()); med.setFotoBase64(m.getFotoBase64());
            informe.getMediciones().add(med);
        });
        informe.getChecklist().clear();
        request.getChecklist().forEach(c -> {
            ChecklistTablero item = new ChecklistTablero();
            item.setItemId(c.getItemId()); item.setLabel(c.getLabel()); item.setStatus(c.getStatus());
            item.setFotoBase64(c.getFotoBase64()); informe.getChecklist().add(item);
        });
        informe.getImagenes().clear();
        request.getImagenes().forEach(i -> {
            ImagenTablero img = new ImagenTablero(); img.setCategoria(i.getCategoria());
            img.setIndice(i.getIndice()); img.setBase64(i.getBase64()); informe.getImagenes().add(img);
        });
        informe.getObservaciones().clear();
        int orden = 0;
        for (String obs : request.getObservaciones()) {
            ObservacionTablero observacion = new ObservacionTablero();
            observacion.setTexto(obs); observacion.setOrden(orden++); informe.getObservaciones().add(observacion);
        }
        return InformeTableroDto.from(informeTableroRepository.save(informe));
    }

    private void aplicarContenido(InformeTablero informe, TableroRequest request) {
        try {
            informe.setTipoTablero(TipoTablero.valueOf(request.getTipoTablero()));
        } catch (IllegalArgumentException e) {
            throw new ApiException("Tipo de tablero inválido: " + request.getTipoTablero(), HttpStatus.BAD_REQUEST);
        }
        informe.setDescripcion(request.getDescripcion().trim());
        informe.setUbicacion(request.getUbicacion().trim());
        informe.setNivel(request.getNivel().trim());
        informe.setTamanio(request.getTamanioTablero());
        informe.setReapriete(request.getReapriete());
        informe.setAseo(request.getAseo());
        informe.getMediciones().clear();
        request.getMediciones().forEach(m -> {
            MedicionTablero med = new MedicionTablero();
            med.setVariableId(m.getVariableId()); med.setLabel(m.getLabel()); med.setUnit(m.getUnit());
            med.setValor(m.getValor()); med.setFotoBase64(m.getFotoBase64()); informe.getMediciones().add(med);
        });
        informe.getChecklist().clear();
        request.getChecklist().forEach(c -> {
            ChecklistTablero item = new ChecklistTablero();
            item.setItemId(c.getItemId()); item.setLabel(c.getLabel()); item.setStatus(c.getStatus());
            item.setFotoBase64(c.getFotoBase64()); informe.getChecklist().add(item);
        });
        informe.getImagenes().clear();
        request.getImagenes().forEach(i -> {
            ImagenTablero img = new ImagenTablero(); img.setCategoria(i.getCategoria());
            img.setIndice(i.getIndice()); img.setBase64(i.getBase64()); informe.getImagenes().add(img);
        });
        informe.getObservaciones().clear();
        int orden = 0;
        for (String obs : request.getObservaciones()) {
            ObservacionTablero observacion = new ObservacionTablero();
            observacion.setTexto(obs); observacion.setOrden(orden++); informe.getObservaciones().add(observacion);
        }
    }

    @Transactional(readOnly = true)
    public List<TableroResumenDto> listarPorTarea(Long tareaId, Long tecnicoIdToken) {
        Tarea tarea = tareaRepository.findById(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        validarTecnicoParticipante(tarea, tecnicoIdToken);
        return informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tareaId).stream()
                .map(TableroResumenDto::from).toList();
    }

    @Transactional(readOnly = true)
    public InformeTableroDto obtener(Long tareaId, Long informeId, Long tecnicoIdToken) {
        Tarea tarea = tareaRepository.findById(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        validarTecnicoParticipante(tarea, tecnicoIdToken);
        InformeTablero informe = informeTableroRepository.findById(informeId)
                .orElseThrow(() -> new ApiException("El tablero no existe.", HttpStatus.NOT_FOUND));
        if (!informe.getTarea().getId().equals(tareaId)) {
            throw new ApiException("El tablero no pertenece a esta tarea.", HttpStatus.NOT_FOUND);
        }
        return InformeTableroDto.from(informe);
    }

    @Transactional
    public void eliminar(Long tareaId, Long informeId, Long tecnicoIdToken) {
        Tarea tarea = tareaRepository.findByIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        validarTecnicoParticipante(tarea, tecnicoIdToken);
        if (tarea.getEstado() != com.aring.model.EstadoTarea.EN_PROCESO) {
            throw new ApiException("Solo se pueden eliminar tableros mientras la tarea está en proceso.", HttpStatus.CONFLICT);
        }
        InformeTablero informe = informeTableroRepository.findById(informeId)
                .orElseThrow(() -> new ApiException("El tablero no existe.", HttpStatus.NOT_FOUND));
        if (!informe.getTarea().getId().equals(tareaId)) {
            throw new ApiException("El tablero no pertenece a esta tarea.", HttpStatus.NOT_FOUND);
        }
        if (informe.getTecnico() == null || !informe.getTecnico().getId().equals(tecnicoIdToken)) {
            throw new ApiException("Solo el técnico que creó este tablero puede eliminarlo.", HttpStatus.FORBIDDEN);
        }
        informeTableroRepository.delete(informe);
        tarea.setTablerosRealizados(Math.max(0, tarea.getTablerosRealizados() - 1));
        tareaRepository.save(tarea);
    }

    @Transactional(readOnly = true)
    public List<TableroNombreDto> listarNombresPorTarea(Long tareaId, Long tecnicoIdToken) {
        Tarea tarea = tareaRepository.findById(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        validarTecnicoParticipante(tarea, tecnicoIdToken);
        return informeTableroRepository.listarNombresPorTarea(tareaId);
    }

    private void validarTecnicoParticipante(Tarea tarea, Long tecnicoIdToken) {
        boolean esCabecera = tarea.getTecnicoCabecera() != null && tecnicoIdToken != null
                && tarea.getTecnicoCabecera().getId().equals(tecnicoIdToken);
        boolean esAyudante = tecnicoIdToken != null && tarea.getTecnicosInvitados().stream()
                .anyMatch(tecnico -> tecnico.getId().equals(tecnicoIdToken));
        if (!esCabecera && !esAyudante) {
            throw new ApiException("Solo los técnicos asignados a esta tarea pueden consultar o registrar tableros.",
                    HttpStatus.FORBIDDEN);
        }
    }

}
