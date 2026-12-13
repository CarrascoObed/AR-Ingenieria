package com.aring.service;

import com.aring.dto.FilaValorizacionDto;
import com.aring.dto.CorreccionTextoInformeDto;
import com.aring.dto.GuardarRevisionInformeRequest;
import com.aring.dto.RevisionInformeDto;
import com.aring.dto.ResumenTareaInformeDto;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.io.ByteArrayOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class RevisionInformeService {

    private static final TypeReference<List<FilaValorizacionDto>> FILAS_TYPE = new TypeReference<>() { };
    private static final TypeReference<List<CorreccionTextoInformeDto>> CORRECCIONES_TYPE = new TypeReference<>() { };
    private static final ZoneId ZONA_CHILE = ZoneId.of("America/Santiago");
    private static final DateTimeFormatter NOMBRE_MES = DateTimeFormatter.ofPattern("MMMM", new Locale("es", "CL"));

    private final RevisionInformeRepository revisionRepository;
    private final TareaRepository tareaRepository;
    private final InformeTableroRepository informeRepository;
    private final DocumentoService documentoService;
    private final ObjectMapper objectMapper;
    private final Path directorioInformes;

    public RevisionInformeService(RevisionInformeRepository revisionRepository, TareaRepository tareaRepository,
                                  InformeTableroRepository informeRepository, DocumentoService documentoService,
                                  ObjectMapper objectMapper,
                                  @Value("${REPORTS_STORAGE_PATH:/var/lib/aring/informes-ar-ingenieria}") String rutaInformes) {
        this.revisionRepository = revisionRepository;
        this.tareaRepository = tareaRepository;
        this.informeRepository = informeRepository;
        this.documentoService = documentoService;
        this.objectMapper = objectMapper;
        this.directorioInformes = Path.of(rutaInformes).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public RevisionInformeDto obtener(Long tareaId) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElse(null);
        List<FilaValorizacionDto> filas = revision == null ? filasIniciales(tareaId) : leerFilas(revision);
        return new RevisionInformeDto(tareaId,
                revision == null ? RevisionInforme.Estado.PENDIENTE.name() : revision.getEstado().name(),
                revision != null && revision.getEstado() == RevisionInforme.Estado.FINALIZADO, filas,
                revision == null ? "" : texto(revision.getInformacionAdicional()),
                revision == null ? List.of() : leerCorrecciones(revision));
    }

    @Transactional(readOnly = true)
    public List<ResumenTareaInformeDto> tareasPendientesDeInforme() {
        return listarTareasInforme().stream()
                .filter(tarea -> tarea.estadoRevision() != RevisionInforme.Estado.FINALIZADO)
                .map(TareaInformeEstado::resumen)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ResumenTareaInformeDto> informesDefinitivos() {
        return listarTareasInforme().stream()
                .filter(tarea -> tarea.estadoRevision() == RevisionInforme.Estado.FINALIZADO)
                .map(TareaInformeEstado::resumen)
                .toList();
    }

    private List<TareaInformeEstado> listarTareasInforme() {
        List<Tarea> tareas = tareaRepository.findAll(
                com.aring.spec.TareaSpecifications.documentosFinalizados(null, null, null, null, null),
                Sort.by(Sort.Direction.DESC, "fechaFin").and(Sort.by(Sort.Direction.DESC, "id")));
        if (tareas.isEmpty()) return List.of();

        Map<Long, RevisionInforme.Estado> estados = revisionRepository.findAllByTarea_IdIn(
                        tareas.stream().map(Tarea::getId).toList()).stream()
                .collect(java.util.stream.Collectors.toMap(
                        revision -> revision.getTarea().getId(), RevisionInforme::getEstado));

        return tareas.stream().map(tarea -> {
            String nombreTecnico = tarea.getTecnicoCabecera() == null ? "Sin técnico asignado"
                    : tarea.getTecnicoCabecera().getNombre() + " " + tarea.getTecnicoCabecera().getApellido();
            ResumenTareaInformeDto resumen = new ResumenTareaInformeDto(tarea.getId(), tarea.getCodigo(),
                    tarea.getTipo() == null ? "No especificado" : tarea.getTipo().getEtiqueta(),
                    tarea.getDireccion(), tarea.getNombreRecinto(), nombreTecnico,
                    tarea.getFechaInicio(), tarea.getFechaFin(), informeRepository.existsByTarea_Id(tarea.getId()));
            return new TareaInformeEstado(resumen, estados.get(tarea.getId()));
        }).toList();
    }

    private record TareaInformeEstado(ResumenTareaInformeDto resumen, RevisionInforme.Estado estadoRevision) {
    }

    @Transactional
    public RevisionInformeDto guardar(Long tareaId, GuardarRevisionInformeRequest request) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId).orElseGet(() -> {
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
        String informacionAdicional = request.informacionAdicional() == null
                ? texto(revision.getInformacionAdicional()) : request.informacionAdicional().trim();
        if (informacionAdicional.length() > 5000) {
            throw new ApiException("La información adicional no puede superar 5000 caracteres.",
                    HttpStatus.BAD_REQUEST);
        }
        revision.setInformacionAdicional(informacionAdicional);
        List<CorreccionTextoInformeDto> correcciones = request.correcciones() == null
                ? leerCorrecciones(revision) : normalizarCorrecciones(request.correcciones());
        revision.setCorreccionesJson(escribirCorrecciones(correcciones));
        revision.setActualizadoEn(Instant.now());
        revisionRepository.save(revision);
        return new RevisionInformeDto(tareaId, revision.getEstado().name(), false, filasGuardadas,
                informacionAdicional, correcciones);
    }

    @Transactional
    public RevisionInformeDto finalizar(Long tareaId) {
        buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("Guarda la valorización antes de generar el informe.",
                        HttpStatus.CONFLICT));
        if (revision.getEstado() == RevisionInforme.Estado.FINALIZADO
                && (revision.getRutaArchivo() != null || revision.getInformeFinal() != null)) {
            return new RevisionInformeDto(tareaId, revision.getEstado().name(), true, leerFilas(revision),
                    texto(revision.getInformacionAdicional()), leerCorrecciones(revision));
        }
        if (revision.getEstado() != RevisionInforme.Estado.VALORIZACION_GUARDADA) {
            throw new ApiException("Guarda la valorización antes de generar el informe.", HttpStatus.CONFLICT);
        }
        byte[] informe = documentoService.informeTareaWord(tareaId, leerFilas(revision),
                texto(revision.getInformacionAdicional()), leerCorrecciones(revision)).bytes();
        revision.setRutaArchivo(guardarArchivoDefinitivo(buscarTarea(tareaId), informe));
        revision.setInformeFinal(null);
        revision.setEstado(RevisionInforme.Estado.FINALIZADO);
        revision.setActualizadoEn(Instant.now());
        revision.setFinalizadoEn(Instant.now());
        revisionRepository.save(revision);
        return new RevisionInformeDto(tareaId, revision.getEstado().name(), true, leerFilas(revision),
                texto(revision.getInformacionAdicional()), leerCorrecciones(revision));
    }

    @Transactional
    public byte[] vistaPreviaPdf(Long tareaId) {
        buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElse(null);
        byte[] word;
        if (revision != null && revision.getEstado() == RevisionInforme.Estado.FINALIZADO
                && (revision.getRutaArchivo() != null || revision.getInformeFinal() != null)) {
            word = leerInformeFinal(revision);
        } else if (revision != null && revision.getEstado() == RevisionInforme.Estado.VALORIZACION_GUARDADA) {
            word = documentoService.informeTareaWord(tareaId, leerFilas(revision),
                    texto(revision.getInformacionAdicional()), leerCorrecciones(revision)).bytes();
        } else {
            word = documentoService.informeTareaWord(tareaId).bytes();
        }
        return documentoService.convertirDocxAPdf(word);
    }

    @Transactional
    public byte[] informeFinal(Long tareaId) {
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId)
                .orElseThrow(() -> new ApiException("El informe aún no se ha generado.", HttpStatus.NOT_FOUND));
        if (revision.getEstado() != RevisionInforme.Estado.FINALIZADO
                || (revision.getRutaArchivo() == null && revision.getInformeFinal() == null)) {
            throw new ApiException("El informe aún no se ha generado.", HttpStatus.NOT_FOUND);
        }
        return leerInformeFinal(revision);
    }

    @Transactional
    public byte[] documentosFinalesZip(Long tareaId) {
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId)
                .orElseThrow(() -> new ApiException("El informe aún no se ha generado.", HttpStatus.NOT_FOUND));
        if (revision.getEstado() != RevisionInforme.Estado.FINALIZADO
                || (revision.getRutaArchivo() == null && revision.getInformeFinal() == null)) {
            throw new ApiException("El informe aún no se ha generado.", HttpStatus.NOT_FOUND);
        }

        byte[] word = leerInformeFinal(revision);
        byte[] excel = documentoService.valorizacionExcel(leerFilas(revision),
                texto(revision.getInformacionAdicional()));
        Tarea tarea = revision.getTarea();
        Instant fecha = tarea.getFechaFin() != null ? tarea.getFechaFin()
                : tarea.getFechaInicio() != null ? tarea.getFechaInicio() : tarea.getFechaCreacion();
        String fechaNombre = (fecha == null ? Instant.now() : fecha).atZone(ZONA_CHILE)
                .toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE);
        String base = limpiarNombreArchivo(texto(tarea.getCodigo())) + "-"
                + limpiarNombreArchivo(texto(tarea.getNombreRecinto())) + "-" + fechaNombre;

        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(base + ".docx"));
            zip.write(word);
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(base + "-Valorizacion.xlsx"));
            zip.write(excel);
            zip.closeEntry();
            zip.finish();
            return bytes.toByteArray();
        } catch (Exception e) {
            throw new ApiException("No se pudieron empaquetar el Word y el Excel de valorización.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String guardarArchivoDefinitivo(Tarea tarea, byte[] contenido) {
        Instant fecha = tarea.getFechaFin() != null ? tarea.getFechaFin()
                : tarea.getFechaInicio() != null ? tarea.getFechaInicio() : tarea.getFechaCreacion();
        var fechaLocal = (fecha == null ? Instant.now() : fecha).atZone(ZONA_CHILE);
        String mes = NOMBRE_MES.format(fechaLocal);
        mes = mes.substring(0, 1).toUpperCase(Locale.forLanguageTag("es-CL")) + mes.substring(1);
        String fechaArchivo = DateTimeFormatter.ofPattern("dd-MM-yyyy").format(fechaLocal);
        String base = limpiarNombreArchivo(texto(tarea.getCodigo())) + "-"
                + limpiarNombreArchivo(texto(tarea.getNombreRecinto())) + "-" + fechaArchivo;
        Path carpeta = directorioInformes.resolve(Integer.toString(fechaLocal.getYear())).resolve(mes).normalize();
        Path destino = carpeta.resolve(base + ".docx").normalize();
        if (!carpeta.startsWith(directorioInformes) || !destino.startsWith(directorioInformes)) {
            throw new ApiException("La ruta configurada para informes no es válida.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        Path temporal = carpeta.resolve(base + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.createDirectories(carpeta);
            Files.write(temporal, contenido);
            try {
                Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
            }
            return directorioInformes.relativize(destino).toString().replace('\\', '/');
        } catch (Exception e) {
            try { Files.deleteIfExists(temporal); } catch (Exception ignorada) { }
            throw new ApiException("No se pudo guardar el informe definitivo en el servidor: " + e.getMessage(),
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private byte[] leerInformeFinal(RevisionInforme revision) {
        if (revision.getRutaArchivo() == null || revision.getRutaArchivo().isBlank()) {
            byte[] anterior = revision.getInformeFinal();
            if (anterior == null) {
                throw new ApiException("No se encontró el archivo del informe definitivo.", HttpStatus.NOT_FOUND);
            }
            String ruta = guardarArchivoDefinitivo(revision.getTarea(), anterior);
            revision.setRutaArchivo(ruta);
            revision.setInformeFinal(null);
            revision.setActualizadoEn(Instant.now());
            revisionRepository.save(revision);
            return anterior;
        }
        Path archivo = directorioInformes.resolve(revision.getRutaArchivo()).normalize();
        if (!archivo.startsWith(directorioInformes) || !Files.isRegularFile(archivo)) {
            throw new ApiException("El archivo del informe definitivo no está disponible en el servidor.",
                    HttpStatus.NOT_FOUND);
        }
        try {
            return Files.readAllBytes(archivo);
        } catch (Exception e) {
            throw new ApiException("No se pudo leer el informe definitivo del servidor.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private String limpiarNombreArchivo(String valor) {
        String limpio = valor.trim().replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "-")
                .replaceAll("\\s+", " ").replaceAll("[. ]+$", "");
        return limpio.isBlank() ? "Tarea" : limpio;
    }

    private Tarea buscarTarea(Long tareaId) {
        Tarea tarea = tareaRepository.findById(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.", HttpStatus.NOT_FOUND));
        if (tarea.getEstado() != EstadoTarea.FINALIZADA) {
            throw new ApiException("Solo se pueden revisar tareas finalizadas.", HttpStatus.CONFLICT);
        }
        if (informeRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tareaId).isEmpty()) {
            throw new ApiException("La tarea no tiene tableros inspeccionados para generar el informe.",
                    HttpStatus.NOT_FOUND);
        }
        return tarea;
    }

    private List<FilaValorizacionDto> filasIniciales(Long tareaId) {
        List<FilaValorizacionDto> filas = new ArrayList<>();
        for (InformeTablero informe : informeRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tareaId).stream()
                .sorted(OrdenTablerosPorPiso.ascendente()).toList()) {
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
            return monto.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString();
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

    private List<CorreccionTextoInformeDto> leerCorrecciones(RevisionInforme revision) {
        try {
            String json = revision.getCorreccionesJson();
            return json == null || json.isBlank() ? List.of() : objectMapper.readValue(json, CORRECCIONES_TYPE);
        } catch (Exception e) {
            throw new ApiException("No se pudieron leer las correcciones del informe.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private List<CorreccionTextoInformeDto> normalizarCorrecciones(List<CorreccionTextoInformeDto> recibidas) {
        if (recibidas == null || recibidas.size() > 50) {
            throw new ApiException("El informe admite hasta 50 correcciones de texto.", HttpStatus.BAD_REQUEST);
        }
        List<CorreccionTextoInformeDto> resultado = new ArrayList<>();
        Set<String> textosBuscados = new HashSet<>();
        for (CorreccionTextoInformeDto correccion : recibidas) {
            if (correccion == null || correccion.textoBuscar() == null || correccion.textoCorregido() == null) {
                throw new ApiException("Completa el texto original y su corrección.", HttpStatus.BAD_REQUEST);
            }
            String original = correccion.textoBuscar().trim();
            String corregido = correccion.textoCorregido().trim();
            if (original.isBlank() || corregido.isBlank() || original.length() > 500 || corregido.length() > 500
                    || original.equals(corregido) || !textosBuscados.add(original)) {
                throw new ApiException("Cada corrección debe tener dos textos distintos, de hasta 500 caracteres, "
                        + "y un texto original único.", HttpStatus.BAD_REQUEST);
            }
            resultado.add(new CorreccionTextoInformeDto(original, corregido));
        }
        return resultado;
    }

    private String escribirCorrecciones(List<CorreccionTextoInformeDto> correcciones) {
        try {
            return objectMapper.writeValueAsString(correcciones);
        } catch (Exception e) {
            throw new ApiException("No se pudieron guardar las correcciones del informe.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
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
