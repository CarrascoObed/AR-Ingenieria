package com.aring.service;

import com.aring.dto.FilaValorizacionDto;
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
import java.time.Duration;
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
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.LinkedHashMap;
import javax.crypto.spec.SecretKeySpec;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.net.URI;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.client.RestClientException;

@Service
public class RevisionInformeService {

    private static final long VERSION_PLANTILLA_WORD = 3L;
    // Si se cierra el navegador abruptamente no hay evento fiable de cierre.
    // El heartbeat del editor mantiene el bloqueo; sin él, se libera en 2 minutos.
    private static final Duration WORD_EDICION_VIGENCIA = Duration.ofMinutes(2);
    private static final TypeReference<List<FilaValorizacionDto>> FILAS_TYPE = new TypeReference<>() { };
    private static final ZoneId ZONA_CHILE = ZoneId.of("America/Santiago");
    private static final DateTimeFormatter NOMBRE_MES = DateTimeFormatter.ofPattern("MMMM", new Locale("es", "CL"));

    private final RevisionInformeRepository revisionRepository;
    private final TareaRepository tareaRepository;
    private final InformeTableroRepository informeRepository;
    private final DocumentoService documentoService;
    private final ObjectMapper objectMapper;
    private final Path directorioInformes;
    private final String onlyOfficeSecret;

    public RevisionInformeService(RevisionInformeRepository revisionRepository, TareaRepository tareaRepository,
                                  InformeTableroRepository informeRepository, DocumentoService documentoService,
                                  ObjectMapper objectMapper,
                                  @Value("${REPORTS_STORAGE_PATH:/var/lib/aring/informes-ar-ingenieria}") String rutaInformes,
                                  @Value("${ONLYOFFICE_JWT_SECRET:}") String onlyOfficeSecret) {
        this.revisionRepository = revisionRepository;
        this.tareaRepository = tareaRepository;
        this.informeRepository = informeRepository;
        this.documentoService = documentoService;
        this.objectMapper = objectMapper;
        this.directorioInformes = Path.of(rutaInformes).toAbsolutePath().normalize();
        this.onlyOfficeSecret = onlyOfficeSecret;
    }

    @Transactional
    public Map<String, Object> configuracionEditorWord(Long tareaId, String urlBaseApi) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId).orElseGet(() -> {
            RevisionInforme nueva = new RevisionInforme();
            nueva.setTarea(tarea);
            nueva.setFilasJson(escribirFilas(filasIniciales(tareaId)));
            return revisionRepository.saveAndFlush(nueva);
        });
        if (revision.getEstado() == RevisionInforme.Estado.FINALIZADO) {
            throw new ApiException("El informe definitivo ya está cerrado.", HttpStatus.CONFLICT);
        }
        limpiarSesionEdicionExpirada(revision);
        if (wordEdicionActiva(revision)) {
            throw new ApiException("Ya existe una edición Word activa para esta tarea. Ciérrala antes de abrir otra.",
                    HttpStatus.CONFLICT);
        }
        exigirConfiguracionOffice();
        if (revision.getWordBorradorRuta() == null || revision.getWordBorradorRuta().isBlank()) {
            byte[] docx = generarWordActual(tareaId, revision);
            revision.setWordBorradorRuta(guardarBorradorWord(tarea, docx));
            revision.setWordValorizacionVersion(revision.getValorizacionVersion());
            revision.setWordPlantillaVersion(VERSION_PLANTILLA_WORD);
        }
        if (wordDesactualizado(revision)) {
            return Map.of("wordDesactualizado", true,
                    "plantillaDesactualizada", !plantillaVigente(revision),
                    "versionValorizacion", revision.getValorizacionVersion());
        }

        borrarArchivoRuta(revision.getWordEdicionRuta());
        String sesionEdicion = UUID.randomUUID().toString();
        String claveDocumento = "aring-" + tareaId + "-" + sesionEdicion;
        String rutaEdicion = guardarWordEdicion(tareaId, sesionEdicion,
                leerBorradorWord(revision.getWordBorradorRuta()));
        revision.setWordEdicionId(sesionEdicion);
        revision.setWordEdicionUltimaActividad(Instant.now());
        revision.setWordEdicionClave(claveDocumento);
        revision.setWordEdicionRuta(rutaEdicion);
        revision.setWordEdicionVersion(0L);
        revisionRepository.saveAndFlush(revision);

        long version = revision.getValorizacionVersion();
        String tokenArchivo = tokenEditor(tareaId, version, "word-edit-file", sesionEdicion);
        String tokenCallback = tokenEditor(tareaId, version, "word-edit-callback", sesionEdicion);
        Map<String, Object> documento = new LinkedHashMap<>();
        documento.put("fileType", "docx");
        documento.put("key", claveDocumento);
        documento.put("title", nombreArchivoWord(tarea));
        documento.put("url", urlBaseApi + "/tareas/" + tareaId + "/revision/word/archivo?token=" + tokenArchivo);
        Map<String, Object> editor = new LinkedHashMap<>();
        editor.put("mode", "edit");
        editor.put("lang", "es");
        editor.put("region", "es-CL");
        editor.put("callbackUrl", urlBaseApi + "/tareas/" + tareaId + "/revision/word/callback?token=" + tokenCallback);
        editor.put("user", Map.of("id", "admin", "name", "Administrador"));
        editor.put("customization", Map.of("forcesave", false, "autosave", true, "compactHeader", false,
                "zoom", -1));
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("documentType", "word");
        config.put("document", documento);
        config.put("editorConfig", editor);
        config.put("height", "100%");
        config.put("width", "100%");
        config.put("token", firmarConfiguracionOffice(config));
        config.put("versionValorizacion", version);
        config.put("wordDesactualizado", false);
        config.put("editSessionId", sesionEdicion);
        config.put("editVersion", revision.getWordEdicionVersion());
        return config;
    }

    @Transactional(readOnly = true)
    public byte[] archivoBorradorWord(Long tareaId, String token) {
        Claims claims = validarTokenEditor(token, tareaId, "word-edit-file");
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId)
                .orElseThrow(() -> new ApiException("No existe un Word en edición.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, claims);
        return leerBorradorWord(revision.getWordEdicionRuta());
    }

    @Transactional
    public Map<String, Object> callbackEditorWord(Long tareaId, String token, String authorization,
                                                   Map<String, Object> callback) {
        Claims claims = validarTokenEditor(token, tareaId, "word-edit-callback");
        validarTokenOffice(authorization);
        int status = callback.get("status") instanceof Number n ? n.intValue() : 0;
        if (status == 3 || status == 7) return Map.of("error", 1);
        if (status == 2 || status == 6) {
            RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                    .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
            if (revision.getWordEdicionId() == null
                    || !revision.getWordEdicionId().equals(claims.get("editSessionId"))) {
                // ONLYOFFICE puede enviar el callback de cierre después de que
                // la aplicación haya confirmado o cancelado esa sesión.
                return Map.of("error", 0);
            }
            long version = ((Number) claims.get("version")).longValue();
            if (version != revision.getValorizacionVersion()) {
                throw new ApiException("La valorización cambió. Actualiza el Word antes de guardarlo.", HttpStatus.CONFLICT);
            }
            Object source = callback.get("url");
            URI uri;
            try { uri = URI.create(source instanceof String url ? url : ""); }
            catch (IllegalArgumentException e) { throw new ApiException("La URL de guardado del editor no es válida.", HttpStatus.BAD_REQUEST); }
            if (!"http".equals(uri.getScheme()) || !"documentserver".equals(uri.getHost())
                    || (uri.getPort() != -1 && uri.getPort() != 80) || uri.getUserInfo() != null) {
                throw new ApiException("La URL de guardado del editor no es válida.", HttpStatus.BAD_REQUEST);
            }
            try {
                byte[] bytes = new RestTemplate().getForObject(uri, byte[].class);
                if (bytes == null || bytes.length < 100) throw new IllegalStateException("Archivo vacío");
                revision.setWordEdicionRuta(guardarWordEdicion(tareaId,
                        revision.getWordEdicionId(), bytes));
                revision.setWordEdicionVersion((revision.getWordEdicionVersion() == null
                        ? 0L : revision.getWordEdicionVersion()) + 1L);
                revisionRepository.save(revision);
            } catch (RestClientException | IllegalStateException e) {
                throw new ApiException("No se pudo guardar la última versión del informe Word.", HttpStatus.BAD_GATEWAY);
            }
        }
        return Map.of("error", 0);
    }

    @Transactional
    public Map<String, Object> solicitarGuardadoWord(Long tareaId, String editSessionId) {
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, editSessionId);
        long versionAnterior = revision.getWordEdicionVersion() == null ? 0L : revision.getWordEdicionVersion();
        String token = Jwts.builder().claim("c", "forcesave").claim("key", revision.getWordEdicionClave())
                .expiration(Date.from(Instant.now().plus(2, ChronoUnit.MINUTES))).signWith(claveOffice()).compact();
        try {
            Map<?, ?> respuesta = new RestTemplate().postForObject("http://documentserver/command",
                    Map.of("token", token), Map.class);
            int error = respuesta != null && respuesta.get("error") instanceof Number n ? n.intValue() : -1;
            if (error != 0 && error != 4) {
                throw new ApiException("ONLYOFFICE no aceptó guardar los cambios (código " + error + ").",
                        HttpStatus.BAD_GATEWAY);
            }
            return Map.of("versionAnterior", versionAnterior, "sinCambios", error == 4);
        } catch (RestClientException e) {
            throw new ApiException("No se pudo solicitar el guardado al editor Word.", HttpStatus.BAD_GATEWAY);
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> estadoGuardadoWord(Long tareaId, String editSessionId, long versionAnterior) {
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId)
                .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, editSessionId);
        long version = revision.getWordEdicionVersion() == null ? 0L : revision.getWordEdicionVersion();
        return Map.of("version", version, "guardado", version > versionAnterior);
    }

    @Transactional
    public void confirmarEdicionWord(Long tareaId, String editSessionId, long versionGuardada) {
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, editSessionId);
        exigirEditable(revision);
        long versionActual = revision.getWordEdicionVersion() == null ? 0L : revision.getWordEdicionVersion();
        if (versionActual == 0 || versionActual != versionGuardada) {
            throw new ApiException("El editor todavía no confirmó el guardado. Espera e inténtalo nuevamente.",
                    HttpStatus.CONFLICT);
        }
        if (revision.getWordValorizacionVersion() != revision.getValorizacionVersion()) {
            throw new ApiException("La valorización cambió durante la edición. Actualiza el Word antes de guardarlo.",
                    HttpStatus.CONFLICT);
        }
        String rutaTemporal = revision.getWordEdicionRuta();
        byte[] contenido = leerBorradorWord(rutaTemporal);
        revision.setWordBorradorRuta(guardarBorradorWord(revision.getTarea(), contenido));
        revision.setWordValorizacionVersion(revision.getValorizacionVersion());
        revision.setWordPlantillaVersion(VERSION_PLANTILLA_WORD);
        revision.setWordEdicionUltimaActividad(Instant.now());
        revision.setActualizadoEn(Instant.now());
        // Mantener la sesión y la instancia de ONLYOFFICE abiertas permite
        // guardar varias veces sin volver a descargar e inicializar el Word.
        revisionRepository.save(revision);
    }

    @Transactional
    public void cancelarEdicionWord(Long tareaId, String editSessionId) {
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, editSessionId);
        String rutaTemporal = revision.getWordEdicionRuta();
        limpiarSesionEdicion(revision);
        revisionRepository.save(revision);
        borrarArchivoRuta(rutaTemporal);
    }

    @Transactional
    public void renovarActividadEdicionWord(Long tareaId, String editSessionId) {
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, editSessionId);
        exigirEditable(revision);
        revision.setWordEdicionUltimaActividad(Instant.now());
        revisionRepository.save(revision);
    }

    @Transactional
    public void cerrarRevisionWord(Long tareaId, String editSessionId) {
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("No existe la revisión del informe.", HttpStatus.NOT_FOUND));
        validarSesionEdicion(revision, editSessionId);
        exigirEditable(revision);
        if (wordDesactualizado(revision)) {
            throw new ApiException("El Word está desactualizado. Actualízalo antes de cerrar la revisión.",
                    HttpStatus.CONFLICT);
        }
        String rutaTemporal = revision.getWordEdicionRuta();
        limpiarSesionEdicion(revision);
        revision.setWordRevisado(true);
        revision.setActualizadoEn(Instant.now());
        revisionRepository.save(revision);
        borrarArchivoRuta(rutaTemporal);
    }

    private void validarSesionEdicion(RevisionInforme revision, String editSessionId) {
        if (editSessionId == null || !editSessionId.equals(revision.getWordEdicionId())
                || revision.getWordEdicionRuta() == null) {
            throw new ApiException("La sesión de edición Word ya no está activa. Vuelve a entrar al informe.",
                    HttpStatus.CONFLICT);
        }
    }

    private void limpiarSesionEdicion(RevisionInforme revision) {
        revision.setWordEdicionRuta(null);
        revision.setWordEdicionId(null);
        revision.setWordEdicionUltimaActividad(null);
        revision.setWordEdicionClave(null);
        revision.setWordEdicionVersion(0L);
    }

    private boolean wordEdicionActiva(RevisionInforme revision) {
        Instant ultimaActividad = revision.getWordEdicionUltimaActividad();
        return revision.getWordEdicionId() != null && ultimaActividad != null
                && ultimaActividad.plus(WORD_EDICION_VIGENCIA).isAfter(Instant.now());
    }

    private void limpiarSesionEdicionExpirada(RevisionInforme revision) {
        if (revision.getWordEdicionId() != null && !wordEdicionActiva(revision)) {
            String rutaTemporal = revision.getWordEdicionRuta();
            limpiarSesionEdicion(revision);
            borrarArchivoRuta(rutaTemporal);
        }
    }

    private String guardarWordEdicion(Long tareaId, String editSessionId, byte[] bytes) {
        Path carpeta = directorioInformes.resolve("ediciones-word").normalize();
        Path destino = carpeta.resolve(tareaId + "-" + editSessionId + ".docx").normalize();
        if (!destino.startsWith(carpeta) || !carpeta.startsWith(directorioInformes)) {
            throw new ApiException("Ruta temporal de edición no válida.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        Path temporal = carpeta.resolve(UUID.randomUUID() + ".tmp");
        try {
            Files.createDirectories(carpeta);
            Files.write(temporal, bytes);
            try { Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (java.nio.file.AtomicMoveNotSupportedException ex) {
                Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
            }
            return directorioInformes.relativize(destino).toString().replace('\\', '/');
        } catch (Exception e) {
            throw new ApiException("No se pudo guardar la copia temporal Word.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private void borrarArchivoRuta(String ruta) {
        if (ruta == null || ruta.isBlank()) return;
        Path archivo = directorioInformes.resolve(ruta).normalize();
        if (!archivo.startsWith(directorioInformes)) return;
        try { Files.deleteIfExists(archivo); } catch (Exception ignored) { }
    }

    @Transactional
    public void regenerarBorradorWord(Long tareaId) {
        regenerarBorradorWord(tareaId, false);
    }

    @Transactional
    public void regenerarBorradorWord(Long tareaId, boolean descartarEdicionActiva) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("Guarda primero la valorización.", HttpStatus.CONFLICT));
        exigirEditable(revision);
        limpiarSesionEdicionExpirada(revision);
        if (wordEdicionActiva(revision)) {
            if (!descartarEdicionActiva) {
                throw new ApiException("Cancela o guarda la edición Word abierta antes de actualizar el informe.",
                        HttpStatus.CONFLICT);
            }
            String rutaEdicion = revision.getWordEdicionRuta();
            limpiarSesionEdicion(revision);
            borrarArchivoRuta(rutaEdicion);
        }
        revision.setWordBorradorRuta(guardarBorradorWord(tarea, generarWordActual(tareaId, revision)));
        revision.setWordValorizacionVersion(revision.getValorizacionVersion());
        revision.setWordPlantillaVersion(VERSION_PLANTILLA_WORD);
        revision.setWordRevisado(false);
        revision.setActualizadoEn(Instant.now());
        revisionRepository.save(revision);
    }

    private void exigirConfiguracionOffice() {
        if (onlyOfficeSecret == null || onlyOfficeSecret.length() < 32) {
            throw new ApiException("Falta configurar ONLYOFFICE_JWT_SECRET en el servidor.", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private javax.crypto.SecretKey claveOffice() {
        exigirConfiguracionOffice();
        return new SecretKeySpec(onlyOfficeSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256");
    }

    private String tokenEditor(Long tareaId, long version, String scope, String editSessionId) {
        return Jwts.builder().claim("taskId", tareaId).claim("version", version).claim("scope", scope)
                .claim("editSessionId", editSessionId)
                .expiration(Date.from(Instant.now().plus(8, ChronoUnit.HOURS))).signWith(claveOffice()).compact();
    }

    private String firmarConfiguracionOffice(Map<String, Object> config) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("documentType", config.get("documentType"));
        claims.put("document", config.get("document"));
        claims.put("editorConfig", config.get("editorConfig"));
        return Jwts.builder().claims(claims).expiration(Date.from(Instant.now().plus(8, ChronoUnit.HOURS)))
                .signWith(claveOffice()).compact();
    }

    private Claims validarTokenEditor(String token, Long tareaId, String scope) {
        exigirConfiguracionOffice();
        try {
            Claims claims = Jwts.parser().verifyWith(claveOffice()).build().parseSignedClaims(token).getPayload();
            if (!tareaId.equals(((Number) claims.get("taskId")).longValue()) || !scope.equals(claims.get("scope")))
                throw new IllegalArgumentException("scope");
            return claims;
        } catch (Exception e) {
            throw new ApiException("El acceso al documento expiró o no es válido. Vuelve a abrirlo.", HttpStatus.UNAUTHORIZED);
        }
    }

    private void validarSesionEdicion(RevisionInforme revision, Claims claims) {
        Object sessionId = claims.get("editSessionId");
        if (revision.getWordEdicionId() == null || !revision.getWordEdicionId().equals(sessionId)
                || revision.getWordEdicionRuta() == null) {
            throw new ApiException("La sesión de edición Word ya no está activa. Vuelve a entrar al informe.",
                    HttpStatus.CONFLICT);
        }
    }

    private void validarTokenOffice(String authorization) {
        try {
            if (authorization == null) throw new IllegalArgumentException();
            String token = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
            Jwts.parser().verifyWith(claveOffice()).build().parseSignedClaims(token);
        } catch (Exception e) {
            throw new ApiException("La firma del editor Word no es válida.", HttpStatus.UNAUTHORIZED);
        }
    }

    private byte[] generarWordActual(Long tareaId, RevisionInforme revision) {
        return revision.getEstado() == RevisionInforme.Estado.VALORIZACION_GUARDADA
                ? documentoService.informeTareaWord(tareaId, leerFilas(revision), texto(revision.getInformacionAdicional())).bytes()
                : documentoService.informeTareaWord(tareaId).bytes();
    }

    private boolean plantillaVigente(RevisionInforme revision) {
        return revision.getWordPlantillaVersion() != null
                && revision.getWordPlantillaVersion() == VERSION_PLANTILLA_WORD;
    }

    private boolean wordDesactualizado(RevisionInforme revision) {
        return revision.getWordBorradorRuta() != null
                && (!plantillaVigente(revision)
                || revision.getWordValorizacionVersion() != revision.getValorizacionVersion());
    }

    private String guardarBorradorWord(Tarea tarea, byte[] bytes) {
        Path carpeta = directorioInformes.resolve("borradores-word").normalize();
        Path destino = carpeta.resolve(tarea.getId() + "-revision.docx").normalize();
        if (!destino.startsWith(directorioInformes)) throw new ApiException("Ruta de borrador no válida.", HttpStatus.INTERNAL_SERVER_ERROR);
        try {
            Files.createDirectories(carpeta);
            Path temporal = carpeta.resolve(UUID.randomUUID() + ".tmp");
            Files.write(temporal, bytes);
            try { Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (java.nio.file.AtomicMoveNotSupportedException ex) { Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING); }
            return directorioInformes.relativize(destino).toString().replace('\\', '/');
        } catch (Exception e) { throw new ApiException("No se pudo guardar el borrador Word.", HttpStatus.INTERNAL_SERVER_ERROR); }
    }

    private byte[] leerBorradorWord(String ruta) {
        Path archivo = directorioInformes.resolve(ruta).normalize();
        try {
            if (!archivo.startsWith(directorioInformes) || !Files.isRegularFile(archivo)) throw new IllegalArgumentException();
            return Files.readAllBytes(archivo);
        } catch (Exception e) { throw new ApiException("No se encontró el borrador Word guardado.", HttpStatus.NOT_FOUND); }
    }

    private String nombreArchivoWord(Tarea tarea) {
        return limpiarNombreArchivo(texto(tarea.getCodigo())) + "-" + limpiarNombreArchivo(texto(tarea.getNombreRecinto())) + ".docx";
    }

    @Transactional(readOnly = true)
    public RevisionInformeDto obtener(Long tareaId) {
        Tarea tarea = buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElse(null);
        List<FilaValorizacionDto> filas = revision == null ? filasIniciales(tareaId) : leerFilas(revision);
        return new RevisionInformeDto(tareaId,
                revision == null ? RevisionInforme.Estado.PENDIENTE.name() : revision.getEstado().name(),
                revision != null && revision.getEstado() == RevisionInforme.Estado.FINALIZADO,
                revision != null && wordDesactualizado(revision),
                revision != null && wordEdicionActiva(revision),
                revision != null && revision.isWordRevisado(),
                filas, revision == null ? "" : texto(revision.getInformacionAdicional()));
    }

    @Transactional(readOnly = true)
    public List<ResumenTareaInformeDto> tareasPendientesDeInforme() {
        return listarTareasInforme().stream()
                .filter(tarea -> !RevisionInforme.Estado.FINALIZADO.name().equals(tarea.resumen().estadoRevision()))
                .map(TareaInformeEstado::resumen)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ResumenTareaInformeDto> informesDefinitivos() {
        return listarTareasInforme().stream()
                .filter(tarea -> RevisionInforme.Estado.FINALIZADO.name().equals(tarea.resumen().estadoRevision()))
                .map(TareaInformeEstado::resumen)
                .toList();
    }

    private List<TareaInformeEstado> listarTareasInforme() {
        List<Tarea> tareas = tareaRepository.findAll(
                com.aring.spec.TareaSpecifications.documentosFinalizados(null, null, null, null, null),
                Sort.by(Sort.Direction.DESC, "fechaFin").and(Sort.by(Sort.Direction.DESC, "id")));
        if (tareas.isEmpty()) return List.of();

        Map<Long, RevisionInforme> revisiones = revisionRepository.findAllByTarea_IdIn(
                        tareas.stream().map(Tarea::getId).toList()).stream()
                .collect(java.util.stream.Collectors.toMap(revision -> revision.getTarea().getId(), revision -> revision));

        return tareas.stream().map(tarea -> {
            String nombreTecnico = tarea.getTecnicoCabecera() == null ? "Sin técnico asignado"
                    : tarea.getTecnicoCabecera().getNombre() + " " + tarea.getTecnicoCabecera().getApellido();
            ResumenTareaInformeDto resumen = new ResumenTareaInformeDto(tarea.getId(), tarea.getCodigo(),
                    tarea.getTipo() == null ? "No especificado" : tarea.getTipo().getEtiqueta(),
                    tarea.getDireccion(), tarea.getNombreRecinto(), nombreTecnico,
                    tarea.getFechaInicio(), tarea.getFechaFin(), informeRepository.existsByTarea_Id(tarea.getId()),
                    revisiones.get(tarea.getId()) == null ? RevisionInforme.Estado.PENDIENTE.name()
                            : revisiones.get(tarea.getId()).getEstado().name(),
                    revisiones.get(tarea.getId()) != null && wordDesactualizado(revisiones.get(tarea.getId())),
                    revisiones.get(tarea.getId()) != null && wordEdicionActiva(revisiones.get(tarea.getId())),
                    revisiones.get(tarea.getId()) != null && revisiones.get(tarea.getId()).isWordRevisado());
            return new TareaInformeEstado(resumen);
        }).toList();
    }

    private record TareaInformeEstado(ResumenTareaInformeDto resumen) {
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
        limpiarSesionEdicionExpirada(revision);
        if (wordEdicionActiva(revision)) {
            throw new ApiException("Cierra la pestaña Word antes de guardar cambios en la valorización.",
                    HttpStatus.CONFLICT);
        }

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
        revision.setValorizacionVersion(revision.getValorizacionVersion() + 1);
        revision.setWordRevisado(false);
        revision.setActualizadoEn(Instant.now());
        revisionRepository.save(revision);
        return new RevisionInformeDto(tareaId, revision.getEstado().name(), false,
                wordDesactualizado(revision), wordEdicionActiva(revision),
                revision.isWordRevisado(),
                filasGuardadas, informacionAdicional);
    }

    @Transactional
    public RevisionInformeDto finalizar(Long tareaId) {
        buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaIdForUpdate(tareaId)
                .orElseThrow(() -> new ApiException("Guarda la valorización antes de generar el informe.",
                        HttpStatus.CONFLICT));
        limpiarSesionEdicionExpirada(revision);
        if (revision.getEstado() == RevisionInforme.Estado.FINALIZADO
                && (revision.getRutaArchivo() != null || revision.getInformeFinal() != null)) {
            return new RevisionInformeDto(tareaId, revision.getEstado().name(), true, false, false,
                    revision.isWordRevisado(), leerFilas(revision),
                    texto(revision.getInformacionAdicional()));
        }
        if (wordEdicionActiva(revision)) {
            throw new ApiException("Guarda o cancela la edición Word abierta antes de generar el informe definitivo.",
                    HttpStatus.CONFLICT);
        }
        if (revision.getEstado() != RevisionInforme.Estado.VALORIZACION_GUARDADA) {
            throw new ApiException("Guarda la valorización antes de generar el informe.", HttpStatus.CONFLICT);
        }
        if (wordDesactualizado(revision)) {
            throw new ApiException("El Word está desactualizado respecto de la valorización. Actualízalo y guárdalo antes de generar el definitivo.", HttpStatus.CONFLICT);
        }
        if (!revision.isWordRevisado()) {
            throw new ApiException("Abre, revisa y cierra el informe antes de terminar la tarea.", HttpStatus.CONFLICT);
        }
        byte[] informe = revision.getWordBorradorRuta() != null
                ? leerBorradorWord(revision.getWordBorradorRuta())
                : documentoService.informeTareaWord(tareaId, leerFilas(revision),
                    texto(revision.getInformacionAdicional())).bytes();
        revision.setRutaArchivo(guardarArchivoDefinitivo(buscarTarea(tareaId), informe));
        revision.setInformeFinal(null);
        revision.setEstado(RevisionInforme.Estado.FINALIZADO);
        revision.setActualizadoEn(Instant.now());
        revision.setFinalizadoEn(Instant.now());
        revisionRepository.save(revision);
        return new RevisionInformeDto(tareaId, revision.getEstado().name(), true, false, false,
                revision.isWordRevisado(), leerFilas(revision),
                texto(revision.getInformacionAdicional()));
    }

    @Transactional
    public byte[] vistaPreviaPdf(Long tareaId) {
        buscarTarea(tareaId);
        RevisionInforme revision = revisionRepository.findByTareaId(tareaId).orElse(null);
        byte[] word;
        if (revision != null && revision.getEstado() == RevisionInforme.Estado.FINALIZADO
                && (revision.getRutaArchivo() != null || revision.getInformeFinal() != null)) {
            word = leerInformeFinal(revision);
        } else if (revision != null && wordDesactualizado(revision)) {
            word = generarWordActual(tareaId, revision);
        } else if (revision != null && revision.getWordBorradorRuta() != null) {
            word = leerBorradorWord(revision.getWordBorradorRuta());
        } else if (revision != null && revision.getEstado() == RevisionInforme.Estado.VALORIZACION_GUARDADA) {
            word = documentoService.informeTareaWord(tareaId, leerFilas(revision),
                    texto(revision.getInformacionAdicional())).bytes();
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
                .toLocalDate().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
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

    private void exigirEditable(RevisionInforme revision) {
        if (revision.getEstado() == RevisionInforme.Estado.FINALIZADO) {
            throw new ApiException("El informe ya fue generado y no admite más cambios.", HttpStatus.CONFLICT);
        }
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }
}
