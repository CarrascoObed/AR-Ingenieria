package com.aring.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "revision_informe")
public class RevisionInforme {

    public enum Estado {
        PENDIENTE, VALORIZACION_GUARDADA, FINALIZADO
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tarea_id", nullable = false, unique = true)
    private Tarea tarea;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Estado estado = Estado.PENDIENTE;

    @Column(name = "filas_json", nullable = false, columnDefinition = "text")
    private String filasJson = "[]";

    @Column(name = "informacion_adicional", columnDefinition = "text")
    private String informacionAdicional = "";

    // Se conserva para leer/migrar informes definitivos creados antes del guardado en disco.
    @Column(name = "informe_final", columnDefinition = "bytea")
    private byte[] informeFinal;

    @Column(name = "ruta_archivo", length = 1000)
    private String rutaArchivo;

    @Column(name = "word_borrador_ruta", length = 1000)
    private String wordBorradorRuta;

    @Column(name = "word_edicion_ruta", length = 1000)
    private String wordEdicionRuta;

    @Column(name = "word_edicion_id", length = 36)
    private String wordEdicionId;

    @Column(name = "word_edicion_ultima_actividad")
    private Instant wordEdicionUltimaActividad;

    @Column(name = "word_edicion_clave", length = 128)
    private String wordEdicionClave;

    @Column(name = "word_edicion_version")
    private Long wordEdicionVersion = 0L;

    @Column(name = "valorizacion_version")
    private long valorizacionVersion = 0;

    @Column(name = "word_valorizacion_version")
    private long wordValorizacionVersion = -1;

    @Column(name = "word_revisado", nullable = false, columnDefinition = "boolean not null default false")
    private boolean wordRevisado = false;

    // Marca qué versión de la plantilla generó el borrador. Así los archivos
    // persistidos se reconocen como obsoletos después de actualizar el diseño.
    @Column(name = "word_plantilla_version")
    private Long wordPlantillaVersion = 0L;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn = Instant.now();

    @Column(name = "finalizado_en")
    private Instant finalizadoEn;
}
