package com.aring.service;

import com.aring.dto.FilaValorizacionDto;
import com.aring.dto.GuardarRevisionInformeRequest;
import com.aring.dto.RevisionInformeDto;
import com.aring.exception.ApiException;
import com.aring.model.EstadoTarea;
import com.aring.model.InformeTablero;
import com.aring.model.ObservacionTablero;
import com.aring.model.RevisionInforme;
import com.aring.model.Tarea;
import com.aring.repository.InformeTableroRepository;
import com.aring.repository.RevisionInformeRepository;
import com.aring.repository.TareaRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RevisionInformeService {

    private static final TypeReference<List<FilaValorizacionDto>> FILAS_TYPE = new TypeReference<>() { };

    private final RevisionInformeRepository revisionRepository;
    private final TareaRepository tareaRepository;
    private final InformeTableroRepository informeRepository;
    private final DocumentoService documentoService;
    private final ObjectMapper objectMapper;

    public RevisionInformeService(RevisionInformeRepository revisionRepository, TareaRepository tareaRepository,
                                  InformeTableroRepository informeRepository, DocumentoService documentoService,
                                  ObjectMapper objectMapper) {
        this.revisionRepository = revisionRepository;
        this.tareaRepository = tareaRepository;
        this.informeRepository = informeRepository;
        this.documentoService = documentoService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public RevisionInformeDto obtener(Long tareaId) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElse(null);
        List<FilaValorizacionDto> filas = revision == null ? filasIniciales(tareaId) : leerFilas(revision);
        return new RevisionInformeDto(tareaId,
                revision == null ? RevisionInforme.Estado.PENDIENTE.name() : revision.getEstado().name(),
                revision != null && revision.getEstado() == RevisionInforme.Estado.FINALIZADO, filas);
    }

    @Transactional
    public RevisionInformeDto guardar(Long tareaId, GuardarRevisionInformeRequest request) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElseGet(() -> {
            RevisionInforme nueva = new RevisionInforme();
            nueva.setTarea(tarea);
            return nueva;
        });
        exigirEditable(revision);

        List<FilaValorizacionDto> originales = filasIniciales(tareaId);
        Map<String, FilaValorizacionDto> porId = new HashMap<>();
        originales.forEach(fila -> porId.put(fila.id(), fila));
        List<FilaValorizacionDto> filasGuardadas = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        if (request.filas().size() > 500) {
            throw new ApiException("La valorización no puede contener más de 500 filas.", HttpStatus.BAD_REQUEST);
        }
        for (FilaValorizacionDto enviada : request.filas()) {
            FilaValorizacionDto original = porId.get(enviada.id());
            if (original == null || !ids.add(enviada.id())) {
                throw new ApiException("La valorización contiene una fila inválida o repetida.", HttpStatus.BAD_REQUEST);
            }
            String criticidad = normalizarCriticidad(enviada.criticidad());
            String observacion = enviada.observacion() == null ? "" : enviada.observacion().trim();
            String valorReparacion = normalizarValor(enviada.valorReparacion());
            if (observacion.isBlank() || observacion.length() > 3000) {
                throw new ApiException("Cada observación debe contener entre 1 y 3000 caracteres.",
                        HttpStatus.BAD_REQUEST);
            }
            filasGuardadas.add(new FilaValorizacionDto(original.id(), original.piso(), original.ubicacion(),
                    original.descripcion(), original.tipoTablero(), original.tamanioTablero(), observacion,
                    criticidad, valorReparacion));
        }
        revision.setEstado(RevisionInforme.Estado.VALORIZACION_GUARDADA);
        revision.setFilasJson(escribirFilas(filasGuardadas));
        revision.setActualizadoEn(Instant.now());
        revisionRepository.save(revision);
        return new RevisionInformeDto(tareaId, revision.getEstado().name(), false, filasGuardadas);
    }

    @Transactional
    public RevisionInformeDto finalizar(Long tareaId) {
        buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId)
                .orElseThrow(() -> new ApiException("Guarda la valorización antes de generar el informe.",
                        HttpStatus.CONFLICT));
        if (revision.getEstado() == RevisionInforme.Estado.FINALIZADO && revision.getInformeFinal() != null) {
            return new RevisionInformeDto(tareaId, revision.getEstado().name(), true, leerFilas(revision));
        }
        if (revision.getEstado() != RevisionInforme.Estado.VALORIZACION_GUARDADA) {
            throw new ApiException("Guarda la valorización antes de generar el informe.", HttpStatus.CONFLICT);
        }
        byte[] informe = documentoService.informeTareaWord(tareaId, leerFilas(revision)).bytes();
        revision.setInformeFinal(informe);
        revision.setEstado(RevisionInforme.Estado.FINALIZADO);
        revision.setActualizadoEn(Instant.now());
        revision.setFinalizadoEn(Instant.now());
        revisionRepository.save(revision);
        return new RevisionInformeDto(tareaId, revision.getEstado().name(), true, leerFilas(revision));
    }

    @Transactional(readOnly = true)
    public byte[] vistaPreviaPdf(Long tareaId) {
        buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElse(null);
        byte[] word;
        if (revision != null && revision.getEstado() == RevisionInforme.Estado.FINALIZADO
                && revision.getInformeFinal() != null) {
            word = revision.getInformeFinal();
        } else if (revision != null && revision.getEstado() == RevisionInforme.Estado.VALORIZACION_GUARDADA) {
            word = documentoService.informeTareaWord(tareaId, leerFilas(revision)).bytes();
        } else {
            word = documentoService.informeTareaWord(tareaId).bytes();
        }
        return documentoService.convertirDocxAPdf(word);
    }

    @Transactional(readOnly = true)
    public byte[] informeFinal(Long tareaId) {
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId)
                .orElseThrow(() -> new ApiException("El informe aún no se ha generado.", HttpStatus.NOT_FOUND));
        if (revision.getEstado() != RevisionInforme.Estado.FINALIZADO || revision.getInformeFinal() == null) {
            throw new ApiException("El informe aún no se ha generado.", HttpStatus.NOT_FOUND);
        }
        return revision.getInformeFinal();
    }

    private Tarea buscarTarea(Long tareaId) {
        Tarea tarea = tareaRepository.findById(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        if (tarea.getEstado() != EstadoTarea.FINALIZADA) {
            throw new ApiException("Solo se pueden revisar tareas finalizadas.", HttpStatus.CONFLICT);
        }
        if (informeRepository.findAllByTareaIdOrderByIdAsc(tareaId).isEmpty()) {
            throw new ApiException("La tarea no tiene tableros inspeccionados para generar el informe.",
                    HttpStatus.NOT_FOUND);
        }
        return tarea;
    }

    private List<FilaValorizacionDto> filasIniciales(Long tareaId) {
        List<FilaValorizacionDto> filas = new ArrayList<>();
        for (InformeTablero informe : informeRepository.findAllByTareaIdOrderByIdAsc(tareaId)) {
            String tipo = informe.getTipoTablero() == null || "MONOFASICO".equals(informe.getTipoTablero().name())
                    ? "Monofásico" : informe.getTipoTablero().getEtiqueta();
            String tamanio = "Monofásico".equals(tipo) || informe.getTamanio() == null
                    || informe.getTamanio().isBlank() ? "No Aplica" : informe.getTamanio();
            List<ObservacionTablero> observaciones = informe.getObservaciones().stream()
                    .filter(obs -> obs.getTexto() != null && !obs.getTexto().isBlank())
                    .sorted(java.util.Comparator.comparingInt(ObservacionTablero::getOrden)).toList();
            for (int indice = 0; indice < observaciones.size(); indice++) {
                ObservacionTablero obs = observaciones.get(indice);
                String observacionId = obs.getId() == null ? "orden-" + indice : obs.getId().toString();
                filas.add(new FilaValorizacionDto(informe.getId() + ":" + observacionId,
                        texto(informe.getNivel()), texto(informe.getUbicacion()), texto(informe.getDescripcion()),
                        tipo, tamanio, obs.getTexto().trim(), "", ""));
            }
        }
        return filas;
    }

    private String normalizarCriticidad(String criticidad) {
        if (criticidad == null || criticidad.isBlank()) return "";
        String normalizada = criticidad.trim().toUpperCase(java.util.Locale.ROOT);
        if (!Set.of("GRAVE", "MEDIA", "LEVE").contains(normalizada)) {
            throw new ApiException("Selecciona una criticidad válida.", HttpStatus.BAD_REQUEST);
        }
        return normalizada;
    }

    private String normalizarValor(String valor) {
        if (valor == null || valor.isBlank()) return "";
        try {
            BigDecimal monto = new BigDecimal(valor.trim());
            if (monto.signum() < 0 || monto.precision() > 15 || monto.scale() > 2) {
                throw new NumberFormatException("fuera de rango");
            }
            return monto.stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) {
            throw new ApiException("El valor de reparación debe ser un monto numérico no negativo.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private List<FilaValorizacionDto> leerFilas(RevisionInforme revision) {
        try {
            return objectMapper.readValue(revision.getFilasJson(), FILAS_TYPE);
        } catch (Exception e) {
            throw new ApiException("No se pudo leer el borrador de valorización.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String escribirFilas(List<FilaValorizacionDto> filas) {
        try {
            return objectMapper.writeValueAsString(filas);
        } catch (Exception e) {
            throw new ApiException("No se pudo guardar el borrador de valorización.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private void exigirEditable(RevisionInforme revision) {
        if (revision.getEstado() == RevisionInforme.Estado.FINALIZADO) {
            throw new ApiException("El informe ya fue generado y no admite más cambios.", HttpStatus.CONFLICT);
        }
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }
}
