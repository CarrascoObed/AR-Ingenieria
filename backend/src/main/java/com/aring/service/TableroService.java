package com.aring.service;

import com.aring.dto.InformeTableroDto;
import com.aring.dto.TableroNombreDto;
import com.aring.dto.TableroRequest;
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

        validarTecnicoCabecera(tarea, tecnicoIdToken);

        if (request.getClientOperationId() != null && !request.getClientOperationId().isBlank()) {
            var existente = informeTableroRepository.findByClientOperationId(request.getClientOperationId());
            if (existente.isPresent()) {
                if (!existente.get().getTarea().getId().equals(tareaId)) {
                    throw new ApiException("La clave de operación ya fue usada por otra tarea.", HttpStatus.CONFLICT);
                }
                return InformeTableroDto.from(existente.get());
            }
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

        tecnicoRepository.findById(tecnicoIdToken).ifPresent(informe::setTecnico);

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

    /** Actualiza un informe existente en su mismo registro, conservando su fecha y orden original. */
    @Transactional
    public InformeTableroDto actualizar(Long tareaId, String operationId, TableroRequest request, Long tecnicoIdToken) {
        if (operationId == null || operationId.isBlank()
                || (request.getClientOperationId() != null && !operationId.equals(request.getClientOperationId()))) {
            throw new ApiException("La clave del tablero no coincide con la solicitud.", HttpStatus.BAD_REQUEST);
        }
        Tarea tarea = tareaRepository.findByIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        validarTecnicoCabecera(tarea, tecnicoIdToken);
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

    @Transactional(readOnly = true)
    public List<InformeTableroDto> listarPorTarea(Long tareaId) {
        return informeTableroRepository.findAllByTareaIdOrderByIdAsc(tareaId).stream()
                .map(InformeTableroDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<TableroNombreDto> listarNombresPorTarea(Long tareaId) {
        return informeTableroRepository.listarNombresPorTarea(tareaId);
    }

    private void validarTecnicoCabecera(Tarea tarea, Long tecnicoIdToken) {
        if (tecnicoIdToken == null || tarea.getTecnicoCabecera() == null
                || !tarea.getTecnicoCabecera().getId().equals(tecnicoIdToken)) {
            throw new ApiException("Solo el técnico de cabecera puede registrar o editar los tableros.",
                    HttpStatus.FORBIDDEN);
        }
    }

}
