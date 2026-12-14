package com.aring.controller;

import com.aring.service.DocumentoService;
import com.aring.service.RevisionInformeService;
import com.aring.dto.GuardarRevisionInformeRequest;
import com.aring.dto.RevisionInformeDto;
import com.aring.dto.ResumenTareaInformeDto;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/documentos")
public class DocumentoController {

    private static final String EXCEL_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String WORD_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final ZoneId ZONA_CHILE = ZoneId.of("America/Santiago");
    private static final DateTimeFormatter MES_ANO = DateTimeFormatter
            .ofPattern("MMMM-yyyy", Locale.forLanguageTag("es-CL"))
            .withZone(ZONA_CHILE);

    private final DocumentoService documentoService;
    private final RevisionInformeService revisionInformeService;

    public DocumentoController(DocumentoService documentoService, RevisionInformeService revisionInformeService) {
        this.documentoService = documentoService;
        this.revisionInformeService = revisionInformeService;
    }

    @GetMapping("/edificios/sugerencias")
    public List<String> sugerenciasEdificios(@RequestParam("q") String consulta) {
        return documentoService.sugerirEdificios(consulta);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/informes/pendientes")
    public List<ResumenTareaInformeDto> informesPendientes() {
        return revisionInformeService.tareasPendientesDeInforme();
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/informes/definitivos")
    public List<ResumenTareaInformeDto> informesDefinitivos() {
        return revisionInformeService.informesDefinitivos();
    }

    @GetMapping("/edificios/tareas")
    public List<DocumentoService.TareaInforme> tareasDeEdificio(
            @RequestParam(required = false) String nombreRecinto,
            @RequestParam(required = false) String direccion,
            @RequestParam(required = false) String nombreTecnico,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta) {
        return documentoService.buscarTareasFinalizadasParaInforme(nombreRecinto, direccion, nombreTecnico,
                inicioDelDia(fechaDesde), finDelDia(fechaHasta));
    }

    @GetMapping("/historial.xlsx")
    public ResponseEntity<byte[]> historialExcel(
            @RequestParam(required = false) String idTarea,
            @RequestParam(required = false) String nombreTecnico,
            @RequestParam(required = false) String nombreRecinto,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta) {
        byte[] bytes = documentoService.historialExcel(
                idTarea, nombreTecnico, nombreRecinto, inicioDelDia(fechaDesde), finDelDia(fechaHasta));
        return descargar(bytes, "historial-tareas.xlsx", EXCEL_MEDIA_TYPE);
    }

    private Instant inicioDelDia(String fecha) {
        if (fecha == null || fecha.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(fecha).atStartOfDay(ZONA_CHILE).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private Instant finDelDia(String fecha) {
        if (fecha == null || fecha.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(fecha).atTime(LocalTime.MAX).atZone(ZONA_CHILE).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    @GetMapping("/finalizadas.xlsx")
    public ResponseEntity<byte[]> finalizadasExcel(
            @RequestParam(required = false) String idTarea,
            @RequestParam(required = false) String nombreTecnico,
            @RequestParam(required = false) String nombreRecinto) {
        byte[] bytes = documentoService.finalizadasExcel(idTarea, nombreTecnico, nombreRecinto);
        String nombre = nombreArchivo(documentoService.datosArchivoTarea(idTarea), ".xlsx",
                "Rendición de servicios.xlsx");
        return descargar(bytes, nombre, EXCEL_MEDIA_TYPE);
    }

    @GetMapping("/finalizadas.docx")
    public ResponseEntity<byte[]> finalizadasWord(
            @RequestParam(required = false) String idTarea,
            @RequestParam(required = false) String nombreTecnico,
            @RequestParam(required = false) String nombreRecinto) {
        byte[] bytes = documentoService.finalizadasWord(idTarea, nombreTecnico, nombreRecinto);
        String nombre = nombreArchivo(documentoService.datosArchivoTarea(idTarea), ".docx",
                "Informe de tarea finalizada.docx");
        return descargar(bytes, nombre, WORD_MEDIA_TYPE);
    }

    @GetMapping("/finalizada.zip")
    public ResponseEntity<byte[]> documentosTareaZip(@RequestParam("idTarea") String idTarea) {
        byte[] bytes = documentoService.documentosTareaZip(idTarea);
        String nombre = nombreArchivo(documentoService.datosArchivoTarea(idTarea), ".zip",
                "documentos-tarea.zip");
        return descargar(bytes, nombre, "application/zip");
    }

    @GetMapping("/informe-tarea.docx")
    public ResponseEntity<byte[]> informeTareaWord(@RequestParam("tareaId") Long tareaId) {
        DocumentoService.InformeTarea informe = documentoService.informeTareaWord(tareaId);
        return descargar(informe.bytes(), nombreArchivo(informe.tarea(), ".docx",
                "informe-tareas-finalizadas.docx"), WORD_MEDIA_TYPE);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/tareas/{tareaId}/revision")
    public RevisionInformeDto obtenerRevision(@PathVariable Long tareaId) {
        return revisionInformeService.obtener(tareaId);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PutMapping("/tareas/{tareaId}/revision")
    public RevisionInformeDto guardarRevision(@PathVariable Long tareaId,
                                              @Valid @RequestBody GuardarRevisionInformeRequest request) {
        return revisionInformeService.guardar(tareaId, request);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PostMapping("/tareas/{tareaId}/revision/finalizar")
    public RevisionInformeDto finalizarRevision(@PathVariable Long tareaId) {
        return revisionInformeService.finalizar(tareaId);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/tareas/{tareaId}/revision/vista-previa.pdf")
    public ResponseEntity<byte[]> vistaPrevia(@PathVariable Long tareaId) {
        byte[] pdf = revisionInformeService.vistaPreviaPdf(tareaId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=revision-informe.pdf")
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0")
                .header("Pragma", "no-cache")
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(pdf.length)
                .body(pdf);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/tareas/{tareaId}/revision/word/editor-config")
    public Map<String, Object> configuracionEditorWord(@PathVariable Long tareaId) {
        return revisionInformeService.configuracionEditorWord(tareaId, "http://frontend/api/documentos");
    }

    @GetMapping("/tareas/{tareaId}/revision/word/archivo")
    public ResponseEntity<byte[]> archivoBorradorWord(@PathVariable Long tareaId,
                                                       @RequestParam String token) {
        byte[] bytes = revisionInformeService.archivoBorradorWord(tareaId, token);
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .contentType(MediaType.parseMediaType(WORD_MEDIA_TYPE)).contentLength(bytes.length).body(bytes);
    }

    @PostMapping("/tareas/{tareaId}/revision/word/callback")
    public Map<String, Object> callbackEditorWord(@PathVariable Long tareaId, @RequestParam String token,
            @RequestBody Map<String, Object> callback, HttpServletRequest request) {
        return revisionInformeService.callbackEditorWord(tareaId, token, request.getHeader("Authorization"), callback);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PostMapping("/tareas/{tareaId}/revision/word/edicion/guardar")
    public Map<String, Object> guardarCambiosWord(@PathVariable Long tareaId, @RequestParam String sesion) {
        return revisionInformeService.solicitarGuardadoWord(tareaId, sesion);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/tareas/{tareaId}/revision/word/edicion/estado")
    public Map<String, Object> estadoGuardadoWord(@PathVariable Long tareaId,
            @RequestParam String sesion, @RequestParam long versionAnterior) {
        return revisionInformeService.estadoGuardadoWord(tareaId, sesion, versionAnterior);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PostMapping("/tareas/{tareaId}/revision/word/edicion/confirmar")
    public ResponseEntity<Void> confirmarCambiosWord(@PathVariable Long tareaId,
            @RequestParam String sesion, @RequestParam long version) {
        revisionInformeService.confirmarEdicionWord(tareaId, sesion, version);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @DeleteMapping("/tareas/{tareaId}/revision/word/edicion")
    public ResponseEntity<Void> cancelarCambiosWord(@PathVariable Long tareaId, @RequestParam String sesion) {
        revisionInformeService.cancelarEdicionWord(tareaId, sesion);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PostMapping("/tareas/{tareaId}/revision/word/edicion/cerrar")
    public ResponseEntity<Void> cerrarRevisionWord(@PathVariable Long tareaId, @RequestParam String sesion) {
        revisionInformeService.cerrarRevisionWord(tareaId, sesion);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PostMapping("/tareas/{tareaId}/revision/word/edicion/actividad")
    public ResponseEntity<Void> renovarActividadEdicionWord(@PathVariable Long tareaId,
                                                             @RequestParam String sesion) {
        revisionInformeService.renovarActividadEdicionWord(tareaId, sesion);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @PostMapping("/tareas/{tareaId}/revision/word/actualizar")
    public ResponseEntity<Void> actualizarBorradorWord(@PathVariable Long tareaId,
            @RequestParam(defaultValue = "false") boolean descartarEdicionActiva) {
        revisionInformeService.regenerarBorradorWord(tareaId, descartarEdicionActiva);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/tareas/{tareaId}/informe-final.docx")
    public ResponseEntity<byte[]> descargarInformeFinal(@PathVariable Long tareaId) {
        byte[] word = revisionInformeService.informeFinal(tareaId);
        String nombre = nombreArchivoDefinitivo(documentoService.datosArchivoTarea(tareaId), tareaId);
        return descargar(word, nombre, WORD_MEDIA_TYPE);
    }

    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN','ROLE_SUPER')")
    @GetMapping("/tareas/{tareaId}/documentos-finales.zip")
    public ResponseEntity<byte[]> descargarDocumentosFinales(@PathVariable Long tareaId) {
        byte[] zip = revisionInformeService.documentosFinalesZip(tareaId);
        String nombre = nombreArchivoDefinitivo(documentoService.datosArchivoTarea(tareaId), tareaId)
                .replaceFirst("\\.docx$", ".zip");
        return descargar(zip, nombre, "application/zip");
    }

    private String nombreArchivoDefinitivo(DocumentoService.DatosArchivoTarea tarea, Long tareaId) {
        if (tarea == null) return tareaId + "-Tarea-sin-fecha.docx";
        Instant fecha = tarea.fechaFin() != null ? tarea.fechaFin()
                : tarea.fechaInicio() != null ? tarea.fechaInicio() : tarea.fechaCreacion();
        String fechaTexto = fecha == null ? "sin-fecha"
                : DateTimeFormatter.ofPattern("dd-MM-yyyy").withZone(ZONA_CHILE).format(fecha);
        return limpiarParteNombre(tarea.codigo()) + "-" + limpiarParteNombre(tarea.nombreRecinto())
                + "-" + fechaTexto + ".docx";
    }

    private String limpiarParteNombre(String valor) {
        if (valor == null || valor.isBlank()) return "Tarea";
        return valor.trim().replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "-")
                .replaceAll("\\s+", "-").replaceAll("[. -]+$", "");
    }

    private String nombreArchivo(DocumentoService.DatosArchivoTarea tarea, String extension, String respaldo) {
        if (tarea == null) {
            return respaldo;
        }
        Instant fecha = tarea.fechaFin() != null ? tarea.fechaFin()
                : tarea.fechaInicio() != null ? tarea.fechaInicio() : tarea.fechaCreacion();
        if (fecha == null) {
            return respaldo;
        }
        String mesAno = MES_ANO.format(fecha);
        mesAno = mesAno.substring(0, 1).toUpperCase(Locale.forLanguageTag("es-CL")) + mesAno.substring(1);
        String recinto = tarea.nombreRecinto() == null ? "" : tarea.nombreRecinto().trim();
        recinto = recinto.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "-")
                .replaceAll("[. ]+$", "");
        if (recinto.isBlank()) {
            recinto = "Tarea";
        }
        return recinto + "-" + mesAno + "-" + tarea.codigo() + extension;
    }

    private ResponseEntity<byte[]> descargar(byte[] bytes, String nombreArchivo, String mediaType) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(nombreArchivo, StandardCharsets.UTF_8)
                                .build().toString())
                .contentType(MediaType.parseMediaType(mediaType))
                .contentLength(bytes.length)
                .body(bytes);
    }
}
