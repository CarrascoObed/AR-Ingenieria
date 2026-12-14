package com.aring.service;

import com.aring.exception.ApiException;
import com.aring.model.ChecklistTablero;
import com.aring.model.Cliente;
import com.aring.model.EstadoTarea;
import com.aring.model.ImagenTablero;
import com.aring.model.InformeTablero;
import com.aring.model.MedicionTablero;
import com.aring.model.ObservacionTablero;
import com.aring.dto.FilaValorizacionDto;
import com.aring.model.Tarea;
import com.aring.model.Tecnico;
import com.aring.model.TipoTablero;
import com.aring.repository.InformeTableroRepository;
import com.aring.repository.TareaRepository;
import com.aring.spec.TareaSpecifications;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.BreakType;
import org.apache.poi.xwpf.usermodel.Document;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.TableRowAlign;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.XWPFFooter;
import org.apache.poi.xwpf.usermodel.XWPFHeader;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTLanguage;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTShd;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblCellMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STFldCharType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STShd;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class DocumentoService {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter
            .ofPattern("dd/MM/yyyy HH:mm")
            .withZone(ZoneId.of("America/Santiago"));

    private static final DateTimeFormatter FORMATO_MES = DateTimeFormatter
            .ofPattern("MMMM", new Locale("es", "CL"));

    private static final DateTimeFormatter FORMATO_ARCHIVO_MES_ANO = DateTimeFormatter
            .ofPattern("MMMM-yyyy", new Locale("es", "CL"))
            .withZone(ZoneId.of("America/Santiago"));

    // IDs usados por las versiones de Android: el tablero trifásico llama
    // "tri_temp" a la medición cuya evidencia es la fotografía termográfica.
    private static final Set<String> VARIABLES_TERMOGRAFIA = Set.of(
            "mono_termografia", "tri_termografia", "tri_temp");
    private static final Set<String> ITEMS_TERMOGRAFIA = Set.of("mono_c16", "tri_c27");
    private static final Set<String> CATEGORIAS_EVIDENCIA_TERMOGRAFICA_CHECKLIST =
            Set.of("CHECKLIST:TRI_C27", "CHECKLIST:MONO_C16");
    private static final long ANCHO_PORTADA_EMU = cmToEmu(15.59);
    private static final long ALTO_PORTADA_EMU = cmToEmu(12.44);

    private final TareaRepository tareaRepository;
    private final InformeTableroRepository informeTableroRepository;
    private final AtomicInteger contadorFotosWord = new AtomicInteger();

    public DocumentoService(TareaRepository tareaRepository, InformeTableroRepository informeTableroRepository) {
        this.tareaRepository = tareaRepository;
        this.informeTableroRepository = informeTableroRepository;
    }

    // ------------------------------------------------------------------
    // Excel: Historial de tareas
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public byte[] historialExcel(String codigo, String nombreTecnico, String nombreRecinto,
                                 Instant fechaDesde, Instant fechaHasta) {
        List<Tarea> tareas = buscarTareas(codigo, nombreTecnico, nombreRecinto, null, fechaDesde, fechaHasta);
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Historial");
            sheet.setDisplayGridlines(false);

            String[] cabeceras = {"ID Tarea", "Técnico de cabecera", "Dirección", "Nombre recinto",
                    "Fecha inicio", "Fecha finalización", "Estado"};
            int[] anchos = {12, 24, 36, 28, 19, 19, 16};
            for (int i = 0; i < cabeceras.length; i++) {
                sheet.setColumnWidth(i + 1, anchos[i] * 256);
            }

            // Título B2:H2
            Row filaTitulo = sheet.createRow(1);
            filaTitulo.setHeightInPoints(28);
            CellStyle estiloTitulo = estiloTituloHistorial(workbook);
            for (int c = 1; c <= 7; c++) {
                filaTitulo.createCell(c).setCellStyle(estiloTitulo);
            }
            filaTitulo.getCell(1).setCellValue("Historial de tareas");
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 1, 7));

            // Cabecera B3:H3
            Row filaCabecera = sheet.createRow(2);
            filaCabecera.setHeightInPoints(22);
            CellStyle estiloCabecera = estiloCabeceraHistorial(workbook);
            for (int i = 0; i < cabeceras.length; i++) {
                Cell cell = filaCabecera.createCell(i + 1);
                cell.setCellValue(cabeceras[i]);
                cell.setCellStyle(estiloCabecera);
            }

            // Datos desde la fila 4
            if (tareas.isEmpty()) {
                Row row = sheet.createRow(3);
                escribirCelda(row, 1,
                        "No hay tareas registradas con los filtros seleccionados.",
                        estiloDatoHistorial(workbook, false, false));
                sheet.addMergedRegion(new CellRangeAddress(3, 3, 1, 7));
            } else {
                CellStyle datoTexto = estiloDatoHistorial(workbook, false, false);
                CellStyle datoTextoAlt = estiloDatoHistorial(workbook, false, true);
                CellStyle datoCentrado = estiloDatoHistorial(workbook, true, false);
                CellStyle datoCentradoAlt = estiloDatoHistorial(workbook, true, true);

                int fila = 3;
                boolean alternar = false;
                for (Tarea t : tareas) {
                    Row row = sheet.createRow(fila++);
                    escribirCelda(row, 1, t.getCodigo(), alternar ? datoCentradoAlt : datoCentrado);
                    escribirCelda(row, 2, nombreCompletoTecnico(t), alternar ? datoTextoAlt : datoTexto);
                    escribirCelda(row, 3, t.getDireccion(), alternar ? datoTextoAlt : datoTexto);
                    escribirCelda(row, 4, t.getNombreRecinto(), alternar ? datoTextoAlt : datoTexto);
                    escribirCelda(row, 5, formatear(t.getFechaInicio()), alternar ? datoCentradoAlt : datoCentrado);
                    escribirCelda(row, 6, formatear(t.getFechaFin()), alternar ? datoCentradoAlt : datoCentrado);
                    escribirCelda(row, 7, estadoTarea(t), alternar ? datoCentradoAlt : datoCentrado);
                    alternar = !alternar;
                }
                sheet.createFreezePane(0, 3);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new ApiException("No se pudo generar el archivo Excel: " + e.getMessage(),
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // ------------------------------------------------------------------
    // Excel: Rendición de servicios
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public byte[] finalizadasExcel(String codigo, String nombreTecnico, String nombreRecinto) {
        List<Tarea> tareas = tareasFinalizadasConDatos(codigo, nombreTecnico, nombreRecinto);
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Rendición de servicios");
            sheet.setDisplayGridlines(false);

            int[] anchos = {7, 20, 33, 18, 16, 50, 22, 22};
            for (int i = 0; i < anchos.length; i++) {
                sheet.setColumnWidth(i + 1, anchos[i] * 256);
            }

            CellStyle estiloTitulo = estiloTituloHistorial(workbook);
            CellStyle estiloCabecera = estiloCabeceraHistorial(workbook);
            CellStyle datoTexto = estiloDatoHistorial(workbook, false, false);
            CellStyle datoTextoAlt = estiloDatoHistorial(workbook, false, true);
            CellStyle datoCentrado = estiloDatoHistorial(workbook, true, false);
            CellStyle datoCentradoAlt = estiloDatoHistorial(workbook, true, true);
            CellStyle datoMoneda = estiloDatoMonedaHistorial(workbook, false);
            CellStyle datoMonedaAlt = estiloDatoMonedaHistorial(workbook, true);

            int fila = 2;
            boolean primerBloque = true;
            for (Tarea tarea : tareas) {
                List<InformeTablero> informes = informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tarea.getId())
                        .stream()
                        .sorted(OrdenTablerosPorPiso.ascendente())
                        .filter(informe -> !observacionesConTexto(informe).isEmpty())
                        .toList();
                if (informes.isEmpty()) {
                    continue;
                }
                if (!primerBloque) {
                    fila += 2;
                }
                primerBloque = false;

                // Título B3:I3
                Row filaTitulo = sheet.createRow(fila++);
                filaTitulo.setHeightInPoints(28);
                for (int c = 1; c <= 8; c++) {
                    filaTitulo.createCell(c).setCellStyle(estiloTitulo);
                }
                filaTitulo.getCell(1).setCellValue("Rendicion de servicios");
                sheet.addMergedRegion(new CellRangeAddress(fila - 1, fila - 1, 1, 8));

                // Cabecera B4:I4
                String[] cabeceras = {"Piso", "Ubicación", "Descripcion", "Tipo de tablero", "Tamaño tablero", "Observaciones",
                        "Nivel de criticidad", "Valor reparación"};
                Row filaCabecera = sheet.createRow(fila++);
                filaCabecera.setHeightInPoints(22);
                for (int i = 0; i < cabeceras.length; i++) {
                    Cell cell = filaCabecera.createCell(i + 1);
                    cell.setCellValue(cabeceras[i]);
                    cell.setCellStyle(estiloCabecera);
                }

                // Datos: una fila por observación, repitiendo piso/ubicación/descripción/tipo y tamaño de tablero
                boolean alternar = false;
                for (InformeTablero informe : informes) {
                    String tipoTablero = tipoTableroRendicion(informe);
                    String tamanioTablero = tamanioTableroRendicion(informe);
                    for (ObservacionTablero obs : observacionesConTexto(informe)) {
                        Row row = sheet.createRow(fila++);
                        escribirCelda(row, 1, informe.getNivel(), alternar ? datoCentradoAlt : datoCentrado);
                        escribirCelda(row, 2, informe.getUbicacion(), alternar ? datoTextoAlt : datoTexto);
                        escribirCelda(row, 3, informe.getDescripcion(), alternar ? datoTextoAlt : datoTexto);
                        escribirCelda(row, 4, tipoTablero, alternar ? datoTextoAlt : datoTexto);
                        escribirCelda(row, 5, tamanioTablero, alternar ? datoTextoAlt : datoTexto);
                        escribirCelda(row, 6, obs.getTexto().trim(), alternar ? datoTextoAlt : datoTexto);
                        escribirCelda(row, 7, "", alternar ? datoCentradoAlt : datoCentrado);
                        escribirCelda(row, 8, "", alternar ? datoMonedaAlt : datoMoneda);
                        alternar = !alternar;
                    }
                }
            }

            if (primerBloque) {
                Row row = sheet.createRow(fila);
                escribirCelda(row, 1,
                        "No hay tableros con comentarios escritos para los filtros seleccionados.",
                        datoTexto);
                sheet.addMergedRegion(new CellRangeAddress(fila, fila, 1, 8));
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new ApiException("No se pudo generar el archivo Excel: " + e.getMessage(),
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @Transactional(readOnly = true)
    public byte[] valorizacionExcel(List<FilaValorizacionDto> filas, String informacionAdicional) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Valorización");
            sheet.setDisplayGridlines(false);
            int[] anchos = {10, 22, 38, 18, 16, 54, 23, 20};
            for (int i = 0; i < anchos.length; i++) sheet.setColumnWidth(i, anchos[i] * 256);

            CellStyle titulo = estiloTituloHistorial(workbook);
            CellStyle encabezado = estiloCabeceraHistorial(workbook);
            Row filaTitulo = sheet.createRow(0);
            filaTitulo.setHeightInPoints(28);
            for (int col = 0; col < 8; col++) filaTitulo.createCell(col).setCellStyle(titulo);
            filaTitulo.getCell(0).setCellValue("Rendición de servicios");
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 7));

            String[] titulos = {"Piso", "Ubicación", "Descripción", "Tipo de tablero", "Tamaño tablero",
                    "Observaciones", "Nivel de criticidad", "Valor reparación"};
            Row filaEncabezado = sheet.createRow(1);
            filaEncabezado.setHeightInPoints(26);
            for (int col = 0; col < titulos.length; col++) {
                Cell cell = filaEncabezado.createCell(col);
                cell.setCellValue(titulos[col]);
                cell.setCellStyle(encabezado);
            }

            BigDecimal subtotal = BigDecimal.ZERO;
            for (int indice = 0; indice < filas.size(); indice++) {
                FilaValorizacionDto fila = filas.get(indice);
                Row row = sheet.createRow(indice + 2);
                String criticidad = fila.criticidad() == null ? "" : fila.criticidad();
                Color fondo = switch (criticidad) {
                    case "GRAVE" -> new Color(252, 228, 228);
                    case "MEDIA" -> new Color(255, 240, 219);
                    case "LEVE" -> new Color(230, 244, 234);
                    default -> indice % 2 == 0 ? Color.WHITE : new Color(247, 246, 252);
                };
                String[] valores = {fila.piso(), fila.ubicacion(), fila.descripcion(), fila.tipoTablero(),
                        fila.tamanioTablero(), fila.observacion(), etiquetaCriticidad(fila.criticidad())};
                for (int col = 0; col < valores.length; col++) {
                    Cell cell = row.createCell(col);
                    cell.setCellValue(valores[col] == null ? "" : valores[col]);
                    cell.setCellStyle(estiloValorizacion(workbook, fondo,
                            col == 0 || col == 6 ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT));
                }
                Cell valor = row.createCell(7);
                if (fila.valorReparacion() != null && !fila.valorReparacion().isBlank()) {
                    BigDecimal monto = new BigDecimal(fila.valorReparacion())
                            .setScale(0, java.math.RoundingMode.HALF_UP);
                    valor.setCellValue(monto.doubleValue());
                    subtotal = subtotal.add(monto);
                } else {
                    valor.setCellValue("");
                }
                CellStyle moneda = estiloValorizacion(workbook, fondo, HorizontalAlignment.RIGHT);
                moneda.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("$#,##0"));
                valor.setCellStyle(moneda);
            }

            int filaTotales = filas.size() + 3;
            BigDecimal iva = subtotal.multiply(new BigDecimal("0.19")).setScale(0, java.math.RoundingMode.HALF_UP);
            String[][] totales = {{"Subtotal neto", subtotal.toPlainString()},
                    {"IVA (19%)", iva.toPlainString()}, {"Total", subtotal.add(iva).toPlainString()}};
            CellStyle totalConcepto = estiloBloqueTotales(workbook, false);
            CellStyle totalMonto = estiloBloqueTotales(workbook, true);
            for (int i = 0; i < totales.length; i++) {
                Row row = sheet.createRow(filaTotales + i);
                Cell concepto = row.createCell(6);
                concepto.setCellValue(totales[i][0]);
                concepto.setCellStyle(totalConcepto);
                Cell monto = row.createCell(7);
                monto.setCellValue(new BigDecimal(totales[i][1]).doubleValue());
                monto.setCellStyle(totalMonto);
            }

            if (informacionAdicional != null && !informacionAdicional.isBlank()) {
                int filaNota = filaTotales + totales.length + 1;
                Row encabezadoNota = sheet.createRow(filaNota++);
                Cell tituloNota = encabezadoNota.createCell(0);
                tituloNota.setCellValue("Comentarios finales");
                tituloNota.setCellStyle(encabezado);
                for (int col = 1; col < 8; col++) encabezadoNota.createCell(col).setCellStyle(encabezado);
                sheet.addMergedRegion(new CellRangeAddress(filaNota - 1, filaNota - 1, 0, 7));
                Row contenidoNota = sheet.createRow(filaNota);
                Cell nota = contenidoNota.createCell(0);
                nota.setCellValue(informacionAdicional);
                CellStyle estiloNota = estiloValorizacion(workbook, Color.WHITE, HorizontalAlignment.LEFT);
                nota.setCellStyle(estiloNota);
                for (int col = 1; col < 8; col++) contenidoNota.createCell(col).setCellStyle(estiloNota);
                sheet.addMergedRegion(new CellRangeAddress(filaNota, filaNota, 0, 7));
                contenidoNota.setHeightInPoints(Math.min(120, Math.max(30, informacionAdicional.length() / 90 * 15)));
                estiloNota.setWrapText(true);
            }
            sheet.createFreezePane(0, 2);
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new ApiException("No se pudo generar el Excel de valorización: " + e.getMessage(),
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private CellStyle estiloValorizacion(Workbook workbook, Color fondo, HorizontalAlignment alineacion) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(new XSSFColor(fondo, null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(alineacion);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        aplicarBordes(style);
        return style;
    }

    private CellStyle estiloBloqueTotales(Workbook workbook, boolean numerico) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.BLACK.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(numerico ? HorizontalAlignment.RIGHT : HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        aplicarBordes(style);
        if (numerico) style.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("$#,##0"));
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        return style;
    }

    private List<ObservacionTablero> observacionesConTexto(InformeTablero informe) {
        return informe.getObservaciones().stream()
                .filter(observacion -> observacion.getTexto() != null && !observacion.getTexto().isBlank())
                .sorted(Comparator.comparingInt(ObservacionTablero::getOrden))
                .toList();
    }

    // ------------------------------------------------------------------
    // Word: Informe de tarea finalizada
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public byte[] finalizadasWord(String codigo, String nombreTecnico, String nombreRecinto) {
        List<Tarea> tareas = tareasFinalizadasConDatos(codigo, nombreTecnico, nombreRecinto);
        return generarInformeWord(tareas);
    }

    @Transactional(readOnly = true)
    public byte[] documentosFinalizadasZip(int anio, Integer mes) {
        if (mes != null && (mes < 1 || mes > 12)) {
            throw new ApiException("El mes debe estar entre 1 y 12.",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        List<Tarea> tareas = buscarTareas(null, null, null, EstadoTarea.FINALIZADA, null, null).stream()
                .filter(tarea -> fechaDentroDelPeriodo(tarea, anio, mes))
                .filter(tarea -> !informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tarea.getId()).isEmpty())
                .sorted(Comparator.comparing(this::fechaParaDocumento,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        if (tareas.isEmpty()) {
            throw new ApiException("No hay documentos de tareas finalizadas para el período seleccionado.",
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }

        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Tarea tarea : tareas) {
                String nombreBase = nombreBaseArchivoZip(tarea);
                agregarEntradaZip(zip, nombreBase + ".xlsx", finalizadasExcel(tarea.getCodigo(), null, null));
                agregarEntradaZip(zip, nombreBase + ".docx", informeTareaWord(tarea.getId()).bytes());
            }
            zip.finish();
            return bytes.toByteArray();
        } catch (Exception e) {
            throw new ApiException("No se pudieron generar los documentos del período: " + e.getMessage(),
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }


    @Transactional(readOnly = true)
    public byte[] documentosTareaZip(String codigo) {
        List<Tarea> tareas = tareasFinalizadasConDatos(codigo, null, null);
        if (tareas.size() != 1) {
            throw new ApiException("No se encontró una única tarea finalizada para descargar.",
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }
        Tarea tarea = tareas.get(0);
        String nombreBase = nombreBaseArchivoZip(tarea);
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(bytes)) {
            agregarEntradaZip(zip, nombreBase + ".xlsx", finalizadasExcel(tarea.getCodigo(), null, null));
            agregarEntradaZip(zip, nombreBase + ".docx", informeTareaWord(tarea.getId()).bytes());
            zip.finish();
            return bytes.toByteArray();
        } catch (Exception e) {
            throw new ApiException("No se pudieron generar los documentos de la tarea: " + e.getMessage(),
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private boolean fechaDentroDelPeriodo(Tarea tarea, int anio, Integer mes) {
        Instant fecha = fechaParaDocumento(tarea);
        if (fecha == null) {
            return false;
        }
        var fechaLocal = fecha.atZone(ZoneId.of("America/Santiago"));
        return fechaLocal.getYear() == anio && (mes == null || fechaLocal.getMonthValue() == mes);
    }

    private Instant fechaParaDocumento(Tarea tarea) {
        return tarea.getFechaFin() != null ? tarea.getFechaFin()
                : tarea.getFechaInicio() != null ? tarea.getFechaInicio() : tarea.getFechaCreacion();
    }

    private String nombreBaseArchivoZip(Tarea tarea) {
        String recinto = texto(tarea.getNombreRecinto()).trim()
                .replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "-")
                .replaceAll("[. ]+$", "");
        if (recinto.isBlank()) {
            recinto = "Tarea";
        }
        Instant fecha = fechaParaDocumento(tarea);
        String mesAno = fecha == null ? "" : capitalizar(FORMATO_ARCHIVO_MES_ANO.format(fecha));
        return recinto + (mesAno.isBlank() ? "" : "-" + mesAno) + "-" + tarea.getCodigo();
    }

    private void agregarEntradaZip(ZipOutputStream zip, String nombre, byte[] contenido) throws java.io.IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido);
        zip.closeEntry();
    }

    public record DatosArchivoTarea(
            String codigo,
            String nombreRecinto,
            Instant fechaCreacion,
            Instant fechaInicio,
            Instant fechaFin) {
    }

    public DatosArchivoTarea datosArchivoTarea(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        return tareaRepository.findByCodigoIgnoreCase(codigo.trim())
                .map(tarea -> new DatosArchivoTarea(
                        tarea.getCodigo(),
                        tarea.getNombreRecinto(),
                        tarea.getFechaCreacion(),
                        tarea.getFechaInicio(),
                        tarea.getFechaFin()))
                .orElse(null);
    }

    public DatosArchivoTarea datosArchivoTarea(Long tareaId) {
        return tareaRepository.findById(tareaId)
                .map(tarea -> new DatosArchivoTarea(tarea.getCodigo(), tarea.getNombreRecinto(),
                        tarea.getFechaCreacion(), tarea.getFechaInicio(), tarea.getFechaFin()))
                .orElse(null);
    }

    public record TareaInforme(Long id, String codigo, String nombreRecinto, String direccion,
                               String nombreTecnico, Instant fecha) {
    }

    @Transactional(readOnly = true)
    public List<String> sugerirEdificios(String consulta) {
        if (consulta == null || consulta.trim().length() < 2) {
            return List.of();
        }
        return tareaRepository.sugerirEdificiosFinalizados(consulta.trim(), PageRequest.of(0, 10));
    }

    @Transactional(readOnly = true)
    public List<TareaInforme> buscarTareasFinalizadasParaInforme(String nombreRecinto, String direccion,
                                                                  String nombreTecnico, Instant fechaDesde,
                                                                  Instant fechaHasta) {
        if ((nombreRecinto == null || nombreRecinto.isBlank())
                && (direccion == null || direccion.isBlank())
                && (nombreTecnico == null || nombreTecnico.isBlank())
                && fechaDesde == null && fechaHasta == null) {
            return List.of();
        }
        Specification<Tarea> spec = TareaSpecifications.documentosFinalizados(
                nombreRecinto, direccion, nombreTecnico, fechaDesde, fechaHasta);
        return tareaRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "fechaFin")).stream()
                .map(tarea -> new TareaInforme(
                        tarea.getId(),
                        tarea.getCodigo(),
                        tarea.getNombreRecinto(),
                        tarea.getDireccion(),
                        tarea.getTecnicoCabecera() == null ? "Sin técnico asignado"
                                : tarea.getTecnicoCabecera().getNombre() + " "
                                        + tarea.getTecnicoCabecera().getApellido(),
                        tarea.getFechaFin() != null ? tarea.getFechaFin()
                                : tarea.getFechaInicio() != null ? tarea.getFechaInicio() : tarea.getFechaCreacion()))
                .toList();
    }

    public record InformeTarea(byte[] bytes, DatosArchivoTarea tarea) {
    }

    @Transactional(readOnly = true)
    public InformeTarea informeTareaWord(Long tareaId) {
        return informeTareaWord(tareaId, null);
    }

    @Transactional(readOnly = true)
    public InformeTarea informeTareaWord(Long tareaId, List<FilaValorizacionDto> filasValorizacion) {
        return informeTareaWord(tareaId, filasValorizacion, "");
    }

    @Transactional(readOnly = true)
    public InformeTarea informeTareaWord(Long tareaId, List<FilaValorizacionDto> filasValorizacion,
                                         String informacionAdicional) {
        Tarea tarea = tareaRepository.findById(tareaId)
                .orElseThrow(() -> new ApiException("La tarea no existe.",
                        org.springframework.http.HttpStatus.NOT_FOUND));
        if (informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tarea.getId()).isEmpty()) {
            throw new ApiException("La tarea " + tarea.getCodigo()
                            + " no tiene tableros inspeccionados para generar el informe.",
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }
        byte[] documento = generarInformeWord(List.of(tarea), Map.of(tarea.getId(), filasValorizacion == null
                        ? List.of() : List.copyOf(filasValorizacion)), filasValorizacion != null,
                        Map.of(tarea.getId(), informacionAdicional == null ? "" : informacionAdicional));
        return new InformeTarea(
                documento,
                new DatosArchivoTarea(
                        tarea.getCodigo(),
                        tarea.getNombreRecinto(),
                        tarea.getFechaCreacion(),
                        tarea.getFechaInicio(),
                        tarea.getFechaFin()));
    }

    @Transactional(readOnly = true)
    public byte[] informeTareasWord(String codigo, String nombreTecnico, String nombreRecinto,
                                    Instant fechaDesde, Instant fechaHasta) {
        List<Tarea> tareas = buscarTareas(codigo, nombreTecnico, nombreRecinto, null, fechaDesde, fechaHasta);
        List<Tarea> conDatos = tareas.stream()
                .filter(t -> !informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(t.getId()).isEmpty())
                .toList();
        if (conDatos.isEmpty()) {
            String mensaje = codigo != null && !codigo.isBlank()
                    ? "La tarea " + codigo + " no tiene tableros inspeccionados para generar el informe."
                    : "No hay tareas con tableros inspeccionados para los filtros seleccionados.";
            throw new ApiException(mensaje, org.springframework.http.HttpStatus.NOT_FOUND);
        }
        return generarInformeWord(conDatos);
    }

    private byte[] generarInformeWord(List<Tarea> tareas) {
        return generarInformeWord(tareas, Map.of(), false);
    }

    private byte[] generarInformeWord(List<Tarea> tareas, Map<Long, List<FilaValorizacionDto>> filasPorTarea,
                                     boolean incluirValorizacion) {
        return generarInformeWord(tareas, filasPorTarea, incluirValorizacion, Map.of());
    }

    private byte[] generarInformeWord(List<Tarea> tareas, Map<Long, List<FilaValorizacionDto>> filasPorTarea,
                                     boolean incluirValorizacion, Map<Long, String> informacionPorTarea) {
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            boolean hayInformes = false;
            for (Tarea tarea : tareas) {
                List<InformeTablero> informes = informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(tarea.getId())
                        .stream()
                        .sorted(OrdenTablerosPorPiso.ascendente())
                        .toList();
                if (informes.isEmpty()) {
                    continue;
                }
                agregarInformeTarea(document, tarea, informes,
                        incluirValorizacion ? filasPorTarea.getOrDefault(tarea.getId(), List.of()) : null,
                        informacionPorTarea.getOrDefault(tarea.getId(), ""));
                hayInformes = true;
            }

            if (!hayInformes) {
                parrafoCuerpo(document,
                        "No se encontraron tableros inspeccionados para las tareas seleccionadas.");
            }

            configurarPagina(document);
            if (hayInformes) {
                agregarEncabezadoLogo(document);
            }

            document.enforceUpdateFields();
            aplicarIdiomaEspanolChile(document);
            document.write(out);
            return actualizarIndiceConMotorPaginacion(out.toByteArray());
        } catch (Exception e) {
            throw new ApiException("No se pudo generar el archivo Word: " + e,
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private void aplicarIdiomaEspanolChile(XWPFDocument document) {
        XWPFStyle estiloNormal = document.getStyles() == null ? null : document.getStyles().getStyle("Normal");
        if (estiloNormal != null) {
            var propiedades = estiloNormal.getCTStyle().isSetRPr()
                    ? estiloNormal.getCTStyle().getRPr() : estiloNormal.getCTStyle().addNewRPr();
            establecerIdioma(propiedades);
        }
        document.getParagraphs().forEach(this::establecerIdioma);
        document.getTables().forEach(this::establecerIdioma);
        document.getHeaderList().forEach(header -> {
            header.getParagraphs().forEach(this::establecerIdioma);
            header.getTables().forEach(this::establecerIdioma);
        });
        document.getFooterList().forEach(footer -> {
            footer.getParagraphs().forEach(this::establecerIdioma);
            footer.getTables().forEach(this::establecerIdioma);
        });
    }

    private void establecerIdioma(XWPFParagraph paragraph) {
        paragraph.getRuns().forEach(run -> {
            CTRPr propiedades = run.getCTR().isSetRPr() ? run.getCTR().getRPr() : run.getCTR().addNewRPr();
            establecerIdioma(propiedades);
        });
    }

    private void establecerIdioma(XWPFTable table) {
        table.getRows().forEach(row -> row.getTableCells().forEach(cell -> {
            cell.getParagraphs().forEach(this::establecerIdioma);
            cell.getTables().forEach(this::establecerIdioma);
        }));
    }

    private void establecerIdioma(CTRPr propiedades) {
        // En la versión de XMLBeans incluida por POI 5.2.5, `lang` se expone
        // como arreglo aunque el documento normalmente contenga un solo valor.
        CTLanguage language = propiedades.sizeOfLangArray() > 0
                ? propiedades.getLangArray(0)
                : propiedades.addNewLang();
        language.setVal("es-CL");
        language.setEastAsia("es-CL");
        language.setBidi("es-CL");
    }

    public byte[] convertirDocxAPdf(byte[] docx) {
        Path temporal = null;
        try {
            temporal = Files.createTempDirectory("aring-vista-previa-");
            Path entrada = temporal.resolve("informe.docx");
            Files.write(entrada, docx);
            Process proceso = new ProcessBuilder("soffice", "--headless",
                    "-env:UserInstallation=" + temporal.resolve("perfil-libreoffice").toUri(),
                    "--convert-to", "pdf", "--outdir", temporal.toString(), entrada.toString())
                    .redirectErrorStream(true).start();
            if (!proceso.waitFor(180, TimeUnit.SECONDS)) {
                proceso.destroyForcibly();
                throw new IllegalStateException("Se agotó el tiempo al preparar la vista previa.");
            }
            Path pdf = temporal.resolve("informe.pdf");
            if (proceso.exitValue() != 0 || !Files.isRegularFile(pdf) || Files.size(pdf) == 0) {
                String detalle = new String(proceso.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                throw new IllegalStateException("No se pudo preparar la vista previa del informe. " + detalle);
            }
            return Files.readAllBytes(pdf);
        } catch (Exception e) {
            throw new ApiException("No se pudo preparar la vista previa del Word: " + e.getMessage(),
                    org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR);
        } finally {
            if (temporal != null) {
                try (var archivos = Files.walk(temporal)) {
                    archivos.sorted(Comparator.reverseOrder()).forEach(ruta -> {
                        try { Files.deleteIfExists(ruta); } catch (Exception ignored) { }
                    });
                } catch (Exception ignored) { }
            }
        }
    }

    private byte[] actualizarIndiceConMotorPaginacion(byte[] docx) throws Exception {
        Path temporal = Files.createTempDirectory("aring-informe-");
        Path entrada = temporal.resolve("informe-generado.docx");
        Path salida = temporal.resolve("informe-actualizado.docx");
        Path script = temporal.resolve("actualizar_indice.py");
        try {
            Files.write(entrada, docx);
            try (InputStream recurso = getClass().getResourceAsStream("/tools/actualizar_indice_docx.py")) {
                if (recurso == null) {
                    throw new IllegalStateException("No se encontró el actualizador del índice del informe.");
                }
                Files.copy(recurso, script);
            }

            Process proceso = new ProcessBuilder("python3", script.toString(), entrada.toString(), salida.toString())
                    .redirectErrorStream(true)
                    .start();
            boolean termino;
            try {
                termino = proceso.waitFor(180, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                proceso.destroyForcibly();
                Thread.currentThread().interrupt();
                throw e;
            }
            if (!termino) {
                proceso.destroyForcibly();
                throw new IllegalStateException("Se agotó el tiempo al calcular las páginas del informe.");
            }

            String salidaProceso = new String(proceso.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (proceso.exitValue() != 0 || !Files.isRegularFile(salida) || Files.size(salida) == 0) {
                throw new IllegalStateException("LibreOffice no pudo actualizar el índice del informe. " + salidaProceso);
            }
            return Files.readAllBytes(salida);
        } finally {
            try (var archivos = Files.walk(temporal)) {
                archivos.sorted(Comparator.reverseOrder()).forEach(ruta -> {
                    try {
                        Files.deleteIfExists(ruta);
                    } catch (Exception ignored) {
                        // La limpieza temporal no debe ocultar el resultado de la generación.
                    }
                });
            }
        }
    }

    private void agregarInformeTarea(XWPFDocument document, Tarea tarea, List<InformeTablero> informes,
                                     List<FilaValorizacionDto> filasValorizacion,
                                     String informacionAdicional) {
        agregarPortada(document, tarea, informes);
        saltoPagina(document);
        agregarIndice(document);
        saltoPagina(document);
        agregarContenidoGeneral(document, tarea);

        // Deja que la sección 3.3 continúe después del contenido general. El
        // salto forzado podía dejar una página con solo la última línea del texto.
        tituloSeccion(document, "3.3 Pautas de revisión para tableros");
        for (int indice = 0; indice < informes.size(); indice++) {
            agregarSeccionTablero(document, tarea, informes.get(indice), indice + 1);
        }

        tituloSeccion(document, "4. Levantamiento, valorización y condiciones de pago.");
        parrafoCuerpo(document,
                "A continuación se presenta el detalle de los hallazgos y trabajos valorizados durante el "
                        + "levantamiento. Los montos se expresan en pesos chilenos.");
        if (filasValorizacion != null) {
            agregarTablaValorizacionResumen(document, filasValorizacion);
            if (informacionAdicional != null && !informacionAdicional.isBlank()) {
                XWPFParagraph tituloAdicional = document.createParagraph();
                tituloAdicional.setSpacingBefore(100);
                tituloAdicional.setSpacingAfter(40);
                XWPFRun runTitulo = tituloAdicional.createRun();
                runTitulo.setBold(true);
                runTitulo.setText("Condiciones y comentarios");
                parrafoCuerpo(document, informacionAdicional);
            }
        } else {
            parrafoCuerpo(document,
                    "El detalle valorizado del servicio y las condiciones de pago se incorporarán una vez "
                            + "completada la valorización.");
        }

        tituloSeccion(document, "5. Respaldo fotográfico termografía");
        agregarRespaldoTermografia(document, informes);

        tituloSeccion(document, "6. Resumen de mantenimiento y observaciones.");
        agregarResumenMantenimiento(document, informes);

        tituloSeccion(document, "7. Agradecimientos.");
        parrafoCuerpo(document,
                "Agradeciendo su interés por nuestros productos y/o servicios, quedamos a vuestra disposición, "
                        + "en caso de requerir mayor información, no dude en contactar a nuestra empresa al correo: "
                        + "montajesindustriales.a@gmail.com, o directamente a nuestro jefe de operación.");
        agregarLineasEnBlanco(document, 5);
        parrafoCuerpo(document, "Saludos cordiales");
        parrafoCuerpo(document, "Luis Rojas Liberona");
        parrafoCuerpo(document, "Gerente general");
        parrafoCuerpo(document, "AR Ingeniería Eléctrica SpA");
        parrafoCuerpo(document, "Móvil +569 64200260");
    }

    private record FotoInforme(byte[] bytes, String pie) {
    }

    private void agregarPortada(XWPFDocument document, Tarea tarea, List<InformeTablero> informes) {
        Cliente cliente = tarea.getCliente();
        String recinto = cliente != null && !texto(cliente.getNombreRecinto()).isBlank()
                ? texto(cliente.getNombreRecinto())
                : texto(tarea.getNombreRecinto());
        String direccion = cliente != null && !texto(cliente.getDireccion()).isBlank()
                ? texto(cliente.getDireccion())
                : texto(tarea.getDireccion());
        String periodoEjecucion = periodoEjecucion(tarea, informes);

        tituloPortada(document, "Informe de mantenimiento preventivo eléctrico", 16);
        if (!recinto.isBlank()) {
            subtituloPortada(document, recinto, true);
        }
        if (!direccion.isBlank()) {
            subtituloPortada(document, direccion, false);
        }
        subtituloPortada(document, "Mantenimiento eléctrico", false);
        if (!periodoEjecucion.isBlank()) {
            subtituloPortada(document, periodoEjecucion, false);
        }

        byte[] edificio = cliente != null ? decodificar(cliente.getImagenBase64()) : null;
        if (edificio != null) {
            agregarImagenPortada(document, edificio);
        }

        subtituloPortada(document, "Elaborado por Luis Rojas Liberona", false);
        subtituloPortada(document, "Licencia SEC: 17.566.330", false);
        if (!periodoEjecucion.isBlank()) {
            subtituloPortada(document, "Santiago, " + periodoEjecucion.toLowerCase(new Locale("es", "CL")), false);
        }
    }

    private String periodoEjecucion(Tarea tarea, List<InformeTablero> informes) {
        Instant inicio = tarea.getFechaInicio();
        Instant termino = tarea.getFechaFin();
        if (inicio == null || termino == null) {
            Instant primeraFechaTablero = informes.stream()
                    .map(InformeTablero::getFechaCreacion)
                    .filter(java.util.Objects::nonNull)
                    .min(Comparator.naturalOrder())
                    .orElse(null);
            Instant ultimaFechaTablero = informes.stream()
                    .map(InformeTablero::getFechaCreacion)
                    .filter(java.util.Objects::nonNull)
                    .max(Comparator.naturalOrder())
                    .orElse(null);
            if (inicio == null) {
                inicio = primeraFechaTablero;
            }
            if (termino == null) {
                termino = ultimaFechaTablero;
            }
        }
        if (inicio == null && termino == null) {
            inicio = tarea.getFechaCreacion();
            termino = inicio;
        } else if (inicio == null) {
            inicio = termino;
        } else if (termino == null) {
            termino = inicio;
        }

        YearMonth mesInicio = YearMonth.from(inicio.atZone(ZoneId.of("America/Santiago")));
        YearMonth mesTermino = YearMonth.from(termino.atZone(ZoneId.of("America/Santiago")));
        if (mesTermino.isBefore(mesInicio)) {
            YearMonth temporal = mesInicio;
            mesInicio = mesTermino;
            mesTermino = temporal;
        }

        String nombreInicio = capitalizar(FORMATO_MES.format(mesInicio.atDay(1)));
        String nombreTermino = capitalizar(FORMATO_MES.format(mesTermino.atDay(1)));
        if (mesInicio.equals(mesTermino)) {
            return nombreInicio + " " + mesInicio.getYear();
        }
        if (mesInicio.getYear() == mesTermino.getYear()) {
            return nombreInicio + "-" + nombreTermino + " " + mesInicio.getYear();
        }
        return nombreInicio + " " + mesInicio.getYear() + "-"
                + nombreTermino + " " + mesTermino.getYear();
    }

    private void tituloPortada(XWPFDocument document, String valor, int tamano) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setAlignment(ParagraphAlignment.CENTER);
        parrafo.setSpacingBefore(1200);
        parrafo.setSpacingAfter(0);
        XWPFRun run = parrafo.createRun();
        run.setText(valor);
        run.setBold(true);
        run.setFontSize(Math.max(tamano, 22));
        run.setFontFamily("Arial");
        run.setColor("2E74B5");
    }

    private void subtituloPortada(XWPFDocument document, String valor, boolean negrita) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setAlignment(ParagraphAlignment.CENTER);
        parrafo.setSpacingAfter(60);
        XWPFRun run = parrafo.createRun();
        run.setText(valor);
        run.setBold(negrita);
        run.setFontFamily("Arial");
        run.setFontSize(negrita ? 16 : 14);
        run.setColor("1B6DC1");
    }

    private void agregarIndice(XWPFDocument document) {
        XWPFParagraph titulo = document.createParagraph();
        titulo.setSpacingBefore(120);
        titulo.setSpacingAfter(200);
        XWPFRun run = titulo.createRun();
        run.setText("Índice");
        run.setBold(true);
        run.setFontFamily("Arial");
        run.setFontSize(16);
        run.setColor("1B6DC1");

        XWPFParagraph campoIndice = document.createParagraph();
        campoIndice.setSpacingAfter(100);
        XWPFRun inicio = campoIndice.createRun();
        inicio.getCTR().addNewFldChar().setFldCharType(STFldCharType.BEGIN);
        XWPFRun instruccion = campoIndice.createRun();
        instruccion.getCTR().addNewInstrText().setStringValue("TOC \\h \\z \\u");
        XWPFRun separador = campoIndice.createRun();
        separador.getCTR().addNewFldChar().setFldCharType(STFldCharType.SEPARATE);
        XWPFRun mensaje = campoIndice.createRun();
        mensaje.setText("Actualice el índice en Word si no aparecen las páginas.");
        mensaje.setFontFamily("Arial");
        mensaje.setFontSize(10);
        XWPFRun fin = campoIndice.createRun();
        fin.getCTR().addNewFldChar().setFldCharType(STFldCharType.END);
    }

    private void agregarContenidoGeneral(XWPFDocument document, Tarea tarea) {
        Cliente cliente = tarea.getCliente();
        String recinto = cliente != null && !texto(cliente.getNombreRecinto()).isBlank()
                ? texto(cliente.getNombreRecinto())
                : texto(tarea.getNombreRecinto());

        tituloSeccion(document, "Declaración de Confidencialidad");
        parrafoCuerpo(document,
                "La presente documentación y material de soporte contiene información confidencial. "
                        + "Este material puede ser impreso o fotocopiado para uso en la evaluación del servicio realizado por "
                        + "AR ingeniería eléctrica spa, pero no compartido con terceros.");

        tituloSeccion(document, "1. Introducción.");
        parrafoCuerpo(document,
                "El presente informe tiene el objetivo de concentrar los resultados obtenidos del trabajo de mantenimiento "
                        + "preventivo, realizado por la empresa AR Ingeniería SpA a los tableros de espacio común de "
                        + (recinto.isBlank() ? "la propiedad" : recinto)
                        + "; individualizados en el punto 3.3 de este informe.");

        tituloSeccion(document, "2. Objetivos del Mantenimiento.");
        parrafoCuerpo(document,
                "El mantenimiento tiene por propósito extender la vida útil de los activos eléctricos del edificio. "
                        + "También debe ser capaz de generar ahorros a largo plazo, principalmente derivados de la alta "
                        + "continuidad operacional de los recintos, control de fallas y bajo costo de reparaciones "
                        + "(gestionados a través de los mantenimientos preventivos).");

        tituloSeccion(document, "3. Procedimiento general del mantenimiento.");
        tituloSubseccion(document, "3.1 Instrumentación para el servicio");
        parrafoCuerpo(document,
                "Para el desarrollo de las actividades de mantenimiento, es necesario la aplicación de instrumentos "
                        + "especializados tales como cámara termográfica, analizador de redes, probador de aislación e "
                        + "instrumentación de puesta en servicio de nuevas instalaciones; elementos que AR Ingeniería SpA. "
                        + "ha adquirido de las empresas que cuentan con mayor renombre en el rubro (Uni-t, Fluke y Hioki).");
        agregarInstrumentos(document);
        tituloSubseccion(document, "3.2 Procedimiento de mantenimiento.");
        parrafoCuerpo(document,
                "El procedimiento de mantenimiento preventivo, aplicado a los tableros eléctricos, se subdivide en tres "
                        + "áreas de ejecución. Cada una de las áreas, se centra en pautas de chequeo que aseguran la revisión "
                        + "de manera confiable y sistemática.");
        parrafoCuerpo(document,
                "Inspección visual: es donde se realizan revisión de índole físicas, fallas que pueden ser detectadas de "
                        + "fácil manera por los ojos de los técnicos especializados e inconsistencias que pudieran existir.");
        parrafoCuerpo(document,
                "Limpieza y mediciones: Se refiere al trabajo directo de la toma de parámetros eléctricos, voltajes, "
                        + "corrientes, temperaturas, factor de potencia. Además de la captura de las mediciones, se realiza "
                        + "el trabajo de limpieza general y re apriete de terminales y fijaciones; de esta manera, se "
                        + "minimiza el daño que el polvo puede causar y se chequean desviaciones en las mediciones, que "
                        + "pudiesen evidenciar un problema en los tableros.");
        parrafoCuerpo(document,
                "Termografía: Se refiere a la captura de referencias infrarrojas emitidas por los componentes de los "
                        + "tableros, mediante instrumento especializado como lo es la cámara termográfica. Los diferenciales "
                        + "de temperatura observados en el instrumento, permiten la detección indirecta de fallas que de otro "
                        + "modo no pudiesen ser detectadas (Puntos de discontinuidad térmica, mal dimensionamiento de "
                        + "conductores o fuerte presencia de armónicos en la red).");
    }

    private void agregarInstrumentos(XWPFDocument document) {
        List<FotoInforme> instrumentos = new ArrayList<>();
        for (String nombre : List.of("instrumento1.jpg", "instrumento2.jpg", "instrumento3.jpg", "instrumento4.png")) {
            byte[] bytes = recursoInforme(nombre);
            if (bytes != null) {
                instrumentos.add(new FotoInforme(bytes, null));
            }
        }
        if (!instrumentos.isEmpty()) {
            agregarGaleria(document, instrumentos, 4, 4.33, 4.33);
        }
    }

    private void agregarSeccionTablero(XWPFDocument document, Tarea tarea, InformeTablero informe, int numeroTablero) {
        String nombre = texto(informe.getDescripcion()).isBlank() ? "Sin nombre" : texto(informe.getDescripcion());
        if (numeroTablero > 1) {
            saltoPagina(document);
        }
        tituloAuxiliar(document, "Tablero " + numeroTablero + " · " + nombre);

        agregarTablaDatos(document, new String[][] {
                {"Ubicación", texto(informe.getUbicacion()).isBlank() ? "No registrada" : texto(informe.getUbicacion())},
                {"Nivel", texto(informe.getNivel()).isBlank() ? "No registrado" : texto(informe.getNivel())},
                {"Tipo de tablero", informe.getTipoTablero() == null ? "No registrado" : informe.getTipoTablero().getEtiqueta()},
                {"Fecha y hora", informe.getFechaCreacion() == null ? "No registrada" : FORMATO_FECHA.format(informe.getFechaCreacion())},
                {"Responsable del registro", responsableMantenimiento(informe, tarea)},
                {"Equipo técnico de la tarea", equipoTecnicoTarea(tarea)},
        });

        XWPFTable tablaMedicionesChecklist = agregarTablaMedicionesYChecklist(document, informe);
        agregarObservacionesAlChecklist(tablaMedicionesChecklist, informe);

        List<FotoInforme> fotosTablero = fotosNoTermograficas(informe);
        fotosTablero.addAll(fotosTermografia(informe));
        if (!fotosTablero.isEmpty()) {
            saltoPagina(document);
            tituloAuxiliar(document, "Evidencias fotográficas");
            agregarGaleria(document, fotosTablero, 6, 2.8, 4.98);
        }
    }

    private void saltoPagina(XWPFDocument document) {
        XWPFParagraph salto = document.createParagraph();
        salto.createRun().addBreak(BreakType.PAGE);
    }

    private XWPFTable agregarTablaMedicionesYChecklist(XWPFDocument document, InformeTablero informe) {
        List<MedicionTablero> mediciones = new ArrayList<>(informe.getMediciones());
        mediciones.sort(Comparator.comparingLong(medicion -> medicion.getId() == null ? 0L : medicion.getId()));
        List<String[]> filasMediciones = new ArrayList<>();
        if (mediciones.isEmpty()) {
            filasMediciones.add(new String[] {"Mediciones", "Sin registro"});
        } else {
            for (MedicionTablero medicion : mediciones) {
                String variable = texto(medicion.getLabel());
                String unidad = texto(medicion.getUnit()).trim();
                if (!unidad.isBlank()) {
                    variable += " (" + unidad + ")";
                }
                String valor = texto(medicion.getValor()).trim();
                if (valor.isBlank()) {
                    valor = "Sin registro";
                } else if (!unidad.isBlank() && !valorIncluyeUnidad(valor, unidad)) {
                    valor += " " + unidad;
                }
                filasMediciones.add(new String[] {variable, valor});
            }
        }

        List<ChecklistTablero> checklist = new ArrayList<>(informe.getChecklist());
        checklist.sort(Comparator.comparingLong(item -> item.getId() == null ? 0L : item.getId()));
        List<List<ChecklistTablero>> gruposChecklist = distribuirChecklist(checklist, 4);
        int maximoFilasChecklist = gruposChecklist.stream().mapToInt(List::size).max().orElse(0);
        int cantidadFilas = Math.max(filasMediciones.size(), maximoFilasChecklist);
        int columnas = 2 + gruposChecklist.size() * 2;
        XWPFTable tabla = document.createTable(cantidadFilas + 2, columnas);
        tabla.setWidth("100%");
        tabla.setTableAlignment(TableRowAlign.LEFT);
        CTTblPr tblPr = tabla.getCTTbl().getTblPr();
        tblPr.addNewTblLayout().setType(STTblLayoutType.FIXED);
        CTTblCellMar cellMar = tblPr.addNewTblCellMar();
        cellMar.addNewTop().setW(BigInteger.valueOf(20));
        cellMar.addNewBottom().setW(BigInteger.valueOf(20));
        cellMar.addNewLeft().setW(BigInteger.valueOf(75));
        cellMar.addNewRight().setW(BigInteger.valueOf(75));
        CTTblBorders bordes = tblPr.addNewTblBorders();
        for (CTBorder borde : List.of(
                bordes.addNewTop(), bordes.addNewLeft(), bordes.addNewBottom(), bordes.addNewRight(),
                bordes.addNewInsideH(), bordes.addNewInsideV())) {
            borde.setVal(STBorder.SINGLE);
            borde.setSz(BigInteger.valueOf(4));
            borde.setColor("C9CFE0");
        }

        // La suma de anchos conserva el ancho imprimible y reparte el checklist
        // en cuatro bloques para evitar que una lista extensa genere una página vacía.
        String[] anchos = {"2200", "800", "1500", "450", "1500", "450", "1500", "450", "1500", "450"};
        XWPFTableRow encabezados = tabla.getRow(0);
        encabezados.getCtRow().addNewTrPr().addNewCantSplit();
        configurarCeldaTablaCompacta(encabezados.getCell(0), "Variables medidas",
                "4B2495", "FFFFFF", true, false, anchos[0], 10);
        configurarCeldaTablaCompacta(encabezados.getCell(1), "",
                "4B2495", "FFFFFF", true, false, anchos[1], 10);
        for (int grupo = 0; grupo < gruposChecklist.size(); grupo++) {
            int columna = 2 + grupo * 2;
            configurarCeldaTablaCompacta(encabezados.getCell(columna),
                    "Checklist de inspección (" + (grupo + 1) + "/" + gruposChecklist.size() + ")",
                    "4B2495", "FFFFFF", true, true, anchos[columna], 9);
            configurarCeldaTablaCompacta(encabezados.getCell(columna + 1), "",
                    "4B2495", "FFFFFF", true, false, anchos[columna + 1], 9);
        }
        for (int columna = columnas - 2; columna >= 0; columna -= 2) {
            combinarCeldas(encabezados, columna, 2);
            int anchoCombinado = Integer.parseInt(anchos[columna]) + Integer.parseInt(anchos[columna + 1]);
            encabezados.getCell(columna).setWidth(Integer.toString(anchoCombinado));
        }

        XWPFTableRow subencabezados = tabla.getRow(1);
        subencabezados.getCtRow().addNewTrPr().addNewCantSplit();
        configurarCeldaTablaCompacta(subencabezados.getCell(0), "Variable",
                "EDF1F9", "1B6DC1", true, false, anchos[0], 8);
        configurarCeldaTablaCompacta(subencabezados.getCell(1), "Valor",
                "EDF1F9", "1B6DC1", true, true, anchos[1], 8);
        for (int grupo = 0; grupo < gruposChecklist.size(); grupo++) {
            int columna = 2 + grupo * 2;
            configurarCeldaTablaCompacta(subencabezados.getCell(columna), "Punto revisado",
                    "EDF1F9", "1B6DC1", true, false,
                    anchos[columna], 8);
            configurarCeldaTablaCompacta(subencabezados.getCell(columna + 1), "Resultado",
                    "EDF1F9", "1B6DC1", true, true, anchos[columna + 1], 7);
        }

        for (int filaIndice = 0; filaIndice < cantidadFilas; filaIndice++) {
            XWPFTableRow fila = tabla.getRow(filaIndice + 2);
            fila.getCtRow().addNewTrPr().addNewCantSplit();
            String fondo = filaIndice % 2 == 0 ? "FFFFFF" : "F7F6FC";
            if (filaIndice < filasMediciones.size()) {
                String[] medicion = filasMediciones.get(filaIndice);
                configurarCeldaTablaCompacta(fila.getCell(0), medicion[0], "EDF1F9", "333333",
                        false, false, anchos[0], 9);
                configurarCeldaTablaCompacta(fila.getCell(1), medicion[1], fondo, "333333",
                        false, true, anchos[1], 9);
            } else {
                configurarCeldaTablaCompacta(fila.getCell(0), "", "FFFFFF", "333333",
                        false, false, anchos[0], 9);
                configurarCeldaTablaCompacta(fila.getCell(1), "", "FFFFFF", "333333",
                        false, false, anchos[1], 9);
            }

            for (int grupo = 0; grupo < gruposChecklist.size(); grupo++) {
                int columna = 2 + grupo * 2;
                List<ChecklistTablero> itemsGrupo = gruposChecklist.get(grupo);
                if (filaIndice < itemsGrupo.size()) {
                    ChecklistTablero item = itemsGrupo.get(filaIndice);
                    String estado = estadoChecklist(item.getStatus());
                    String fondoEstado = switch (estado) {
                        case "OK" -> "E5F4EA";
                        case "C/R" -> "FFF1D6";
                        case "N/A" -> "EEF0F4";
                        default -> fondo;
                    };
                    String colorEstado = switch (estado) {
                        case "OK" -> "187443";
                        case "C/R" -> "9A5B00";
                        case "N/A" -> "626B7A";
                        default -> "333333";
                    };
                    configurarCeldaTablaCompacta(fila.getCell(columna), texto(item.getLabel()), fondo,
                            "333333", false, false, anchos[columna], 8);
                    configurarCeldaTablaCompacta(fila.getCell(columna + 1), estado, fondoEstado,
                            colorEstado, true, true, anchos[columna + 1], 8);
                } else {
                    configurarCeldaTablaCompacta(fila.getCell(columna), "", "FFFFFF", "333333",
                            false, false, anchos[columna], 8);
                    configurarCeldaTablaCompacta(fila.getCell(columna + 1), "", "FFFFFF", "333333",
                            false, false, anchos[columna + 1], 8);
                }
            }
        }
        return tabla;
    }

    private List<List<ChecklistTablero>> distribuirChecklist(List<ChecklistTablero> checklist, int cantidadGrupos) {
        List<List<ChecklistTablero>> grupos = new ArrayList<>();
        int elementosPorGrupo = checklist.size() / cantidadGrupos;
        int gruposConElementoExtra = checklist.size() % cantidadGrupos;
        int inicio = 0;
        for (int grupo = 0; grupo < cantidadGrupos; grupo++) {
            int cantidad = elementosPorGrupo + (grupo < gruposConElementoExtra ? 1 : 0);
            grupos.add(new ArrayList<>(checklist.subList(inicio, inicio + cantidad)));
            inicio += cantidad;
        }
        return grupos;
    }

    private void agregarObservacionesAlChecklist(XWPFTable tabla, InformeTablero informe) {
        List<ObservacionTablero> observaciones = new ArrayList<>(informe.getObservaciones());
        observaciones.sort(Comparator.comparingInt(ObservacionTablero::getOrden));
        XWPFTableRow encabezado = tabla.createRow();
        combinarCeldas(encabezado, 0, 10);
        configurarCeldaTablaCompacta(encabezado.getCell(0), "Observaciones",
                "4B2495", "FFFFFF", true, false, "10800", 10);

        XWPFTableRow filaContenido = tabla.createRow();
        combinarCeldas(filaContenido, 0, 10);
        configurarCeldaTablaCompacta(filaContenido.getCell(0), "",
                "F7F6FC", "333333", false, false, "10800", 9);
        XWPFParagraph parrafo = filaContenido.getCell(0).getParagraphs().get(0);
        if (observaciones.isEmpty()) {
            XWPFRun run = parrafo.createRun();
            run.setText("Sin observaciones registradas.");
            run.setFontFamily("Arial");
            run.setFontSize(9);
            run.setColor("333333");
        } else {
            for (int indice = 0; indice < observaciones.size(); indice++) {
                if (indice > 0) {
                    parrafo.createRun().addBreak();
                }
                XWPFRun run = parrafo.createRun();
                run.setText("- " + texto(observaciones.get(indice).getTexto()));
                run.setFontFamily("Arial");
                run.setFontSize(9);
                run.setColor("333333");
            }
        }
    }

    private void combinarCeldas(XWPFTableRow fila, int indiceInicial, int cantidad) {
        CTTcPr propiedades = fila.getCell(indiceInicial).getCTTc().isSetTcPr()
                ? fila.getCell(indiceInicial).getCTTc().getTcPr()
                : fila.getCell(indiceInicial).getCTTc().addNewTcPr();
        propiedades.addNewGridSpan().setVal(BigInteger.valueOf(cantidad));
        for (int indice = 1; indice < cantidad; indice++) {
            fila.removeCell(indiceInicial + 1);
        }
    }

    private void configurarCeldaTablaCompacta(XWPFTableCell celda, String valor, String fondo,
                                                String colorTexto, boolean negrita, boolean centrar,
                                                String ancho, int tamano) {
        celda.setWidth(ancho);
        celda.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
        sombrearCelda(celda, fondo);
        XWPFParagraph parrafo = celda.getParagraphs().isEmpty()
                ? celda.addParagraph()
                : celda.getParagraphs().get(0);
        parrafo.setSpacingBefore(15);
        parrafo.setSpacingAfter(15);
        if (centrar) {
            parrafo.setAlignment(ParagraphAlignment.CENTER);
        }
        XWPFRun run = parrafo.createRun();
        run.setText(valor == null || valor.isBlank() ? "" : valor);
        run.setFontFamily("Arial");
        run.setFontSize(tamano);
        run.setBold(negrita);
        run.setColor(colorTexto);
    }

    private boolean valorIncluyeUnidad(String valor, String unidad) {
        String normalizado = valor.toLowerCase(Locale.ROOT).replace(" ", "");
        String unidadNormalizada = unidad.toLowerCase(Locale.ROOT).replace(" ", "");
        return switch (unidadNormalizada) {
            case "amp", "a", "ma", "amp/mamp" -> normalizado.endsWith("amp")
                    || normalizado.endsWith("ma") || normalizado.endsWith("a");
            case "v", "volt", "volts" -> normalizado.endsWith("v") || normalizado.endsWith("volt");
            case "°c", "c", "celsius" -> normalizado.endsWith("°c") || normalizado.endsWith("celsius");
            default -> normalizado.endsWith(unidadNormalizada);
        };
    }

    private String estadoChecklist(String estado) {
        String normalizado = texto(estado).trim().toUpperCase(Locale.ROOT).replace(" ", "");
        return switch (normalizado) {
            case "OK" -> "OK";
            case "CR", "C/R" -> "C/R";
            case "NA", "N/A" -> "N/A";
            default -> normalizado.isBlank() ? "—" : normalizado;
        };
    }

    private String equipoTecnicoTarea(Tarea tarea) {
        List<String> nombres = new ArrayList<>();
        Tecnico cabecera = tarea.getTecnicoCabecera();
        if (cabecera != null) {
            agregarNombreTecnico(nombres, cabecera);
        }
        for (Tecnico invitado : tarea.getTecnicosInvitados()) {
            agregarNombreTecnico(nombres, invitado);
        }
        return nombres.isEmpty() ? "Sin técnicos registrados" : String.join(" · ", nombres);
    }

    private void agregarNombreTecnico(List<String> nombres, Tecnico tecnico) {
        String nombre = (texto(tecnico.getNombre()) + " " + texto(tecnico.getApellido())).trim();
        if (!nombre.isBlank() && !nombres.contains(nombre)) {
            nombres.add(nombre);
        }
    }

    private void agregarLineasEnBlanco(XWPFDocument document, int cantidad) {
        for (int i = 0; i < cantidad; i++) {
            XWPFParagraph parrafo = document.createParagraph();
            parrafo.setSpacingBefore(0);
            parrafo.setSpacingAfter(0);
            XWPFRun run = parrafo.createRun();
            run.setFontFamily("Arial");
            run.setFontSize(10);
        }
    }

    private void parrafoListaConGuion(XWPFDocument document, String texto) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setSpacingAfter(40);
        parrafo.setIndentationLeft(360);
        XWPFRun run = parrafo.createRun();
        run.setText("- " + texto(texto));
        run.setFontFamily("Arial");
        run.setFontSize(12);
    }

    private void agregarTablaDatos(XWPFDocument document, String[][] campos) {
        XWPFTable tabla = document.createTable(campos.length, 2);
        tabla.setWidth("100%");
        tabla.setTableAlignment(TableRowAlign.LEFT);

        CTTblPr tblPr = tabla.getCTTbl().getTblPr();
        tblPr.addNewTblLayout().setType(STTblLayoutType.FIXED);

        CTTblCellMar cellMar = tblPr.addNewTblCellMar();
        cellMar.addNewTop().setW(BigInteger.valueOf(80));
        cellMar.addNewBottom().setW(BigInteger.valueOf(80));
        cellMar.addNewLeft().setW(BigInteger.valueOf(130));
        cellMar.addNewRight().setW(BigInteger.valueOf(130));

        CTTblBorders bordes = tblPr.addNewTblBorders();
        for (CTBorder borde : List.of(
                bordes.addNewTop(), bordes.addNewLeft(), bordes.addNewBottom(), bordes.addNewRight(),
                bordes.addNewInsideH(), bordes.addNewInsideV())) {
            borde.setVal(STBorder.SINGLE);
            borde.setSz(BigInteger.valueOf(4));
            borde.setColor("C9CFE0");
        }

        for (int i = 0; i < campos.length; i++) {
            XWPFTableRow fila = tabla.getRow(i);
            fila.getCtRow().addNewTrPr().addNewCantSplit();

            XWPFTableCell celdaLabel = fila.getCell(0);
            celdaLabel.setWidth("2800");
            celdaLabel.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
            sombrearCelda(celdaLabel, "EDF1F9");
            escribirCeldaTexto(celdaLabel, campos[i][0], true);

            XWPFTableCell celdaValor = fila.getCell(1);
            celdaValor.setWidth("6030");
            celdaValor.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
            escribirCeldaTexto(celdaValor, campos[i][1], false);
        }
    }

    private void agregarTablaDosColumnas(XWPFDocument document, String cabecera1, String cabecera2,
                                         List<String[]> filas) {
        if (filas.isEmpty()) {
            return;
        }
        XWPFTable tabla = document.createTable(filas.size() + 1, 2);
        tabla.setWidth("100%");
        tabla.setTableAlignment(TableRowAlign.LEFT);

        CTTblPr tblPr = tabla.getCTTbl().getTblPr();
        tblPr.addNewTblLayout().setType(STTblLayoutType.FIXED);

        CTTblCellMar cellMar = tblPr.addNewTblCellMar();
        cellMar.addNewTop().setW(BigInteger.valueOf(80));
        cellMar.addNewBottom().setW(BigInteger.valueOf(80));
        cellMar.addNewLeft().setW(BigInteger.valueOf(130));
        cellMar.addNewRight().setW(BigInteger.valueOf(130));

        CTTblBorders bordes = tblPr.addNewTblBorders();
        for (CTBorder borde : List.of(
                bordes.addNewTop(), bordes.addNewLeft(), bordes.addNewBottom(), bordes.addNewRight(),
                bordes.addNewInsideH(), bordes.addNewInsideV())) {
            borde.setVal(STBorder.SINGLE);
            borde.setSz(BigInteger.valueOf(4));
            borde.setColor("C9CFE0");
        }

        XWPFTableRow filaCabecera = tabla.getRow(0);
        filaCabecera.getCtRow().addNewTrPr().addNewCantSplit();
        for (int c = 0; c < 2; c++) {
            XWPFTableCell celda = filaCabecera.getCell(c);
            celda.setWidth("4415");
            celda.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
            sombrearCelda(celda, "EDF1F9");
            escribirCeldaTexto(celda, c == 0 ? cabecera1 : cabecera2, true);
        }

        for (int i = 0; i < filas.size(); i++) {
            XWPFTableRow fila = tabla.getRow(i + 1);
            fila.getCtRow().addNewTrPr().addNewCantSplit();
            for (int c = 0; c < 2; c++) {
                XWPFTableCell celda = fila.getCell(c);
                celda.setWidth("4415");
                celda.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
                escribirCeldaTexto(celda, filas.get(i)[c], false);
            }
        }
    }

    private String nombreTablero(InformeTablero informe) {
        List<String> partes = new ArrayList<>();
        if (!texto(informe.getDescripcion()).isBlank()) {
            partes.add(texto(informe.getDescripcion()));
        }
        if (!texto(informe.getUbicacion()).isBlank()) {
            partes.add(texto(informe.getUbicacion()));
        }
        if (!texto(informe.getNivel()).isBlank()) {
            partes.add("Piso " + texto(informe.getNivel()));
        }
        return partes.isEmpty() ? "Tablero" : String.join(" - ", partes);
    }

    private String capitalizar(String valor) {
        if (valor == null || valor.isBlank()) {
            return valor;
        }
        return Character.toUpperCase(valor.charAt(0)) + valor.substring(1);
    }

    private byte[] recursoInforme(String nombre) {
        try (InputStream in = DocumentoService.class.getResourceAsStream("/informe/" + nombre)) {
            return in == null ? null : in.readAllBytes();
        } catch (Exception e) {
            return null;
        }
    }

    private void escribirCeldaTexto(XWPFTableCell celda, String valor, boolean negrita) {
        XWPFParagraph parrafo = celda.getParagraphs().isEmpty()
                ? celda.addParagraph()
                : celda.getParagraphs().get(0);
        parrafo.setSpacingBefore(40);
        parrafo.setSpacingAfter(40);
        XWPFRun run = parrafo.createRun();
        run.setText(valor == null ? "" : valor);
        run.setFontFamily("Arial");
        run.setFontSize(11);
        run.setBold(negrita);
        run.setColor(negrita ? "1B6DC1" : "333333");
    }

    private void sombrearCelda(XWPFTableCell celda, String color) {
        CTTcPr tcPr = celda.getCTTc().getTcPr();
        if (tcPr == null) {
            tcPr = celda.getCTTc().addNewTcPr();
        }
        CTShd shd = tcPr.isSetShd() ? tcPr.getShd() : tcPr.addNewShd();
        shd.setVal(STShd.CLEAR);
        shd.setColor("auto");
        shd.setFill(color);
    }

    private String responsableMantenimiento(InformeTablero informe) {
        return responsableMantenimiento(informe, informe.getTarea());
    }

    private String responsableMantenimiento(InformeTablero informe, Tarea tarea) {
        Tecnico tecnico = informe.getTecnico() != null ? informe.getTecnico() : tarea.getTecnicoCabecera();
        if (tecnico == null) {
            return "No registrado";
        }
        return tecnico.getNombre() + " " + tecnico.getApellido();
    }

    private List<FotoInforme> fotosNoTermograficas(InformeTablero informe) {
        List<FotoInforme> fotos = new ArrayList<>();
        List<ImagenTablero> imagenes = new ArrayList<>(informe.getImagenes());
        imagenes.sort(Comparator
                .comparingInt((ImagenTablero imagen) -> ordenCategoriaImagen(imagen.getCategoria()))
                .thenComparingInt(ImagenTablero::getIndice));
        agregarImagenesCategoria(fotos, imagenes, "PREVIA");

        List<MedicionTablero> mediciones = new ArrayList<>(informe.getMediciones());
        mediciones.sort(Comparator.comparingLong(m -> m.getId() == null ? 0L : m.getId()));
        for (MedicionTablero medicion : mediciones) {
            if (!esMedicionTermografica(medicion)) {
                byte[] bytes = decodificar(medicion.getFotoBase64());
                if (bytes != null) {
                    fotos.add(new FotoInforme(bytes, null));
                }
            }
        }

        agregarImagenesCategoria(fotos, imagenes, "REAPRIETE");
        agregarImagenesCategoria(fotos, imagenes, "ASEO");

        List<ChecklistTablero> checklist = new ArrayList<>(informe.getChecklist());
        checklist.sort(Comparator.comparingLong(c -> c.getId() == null ? 0L : c.getId()));
        for (ChecklistTablero item : checklist) {
            if (!esChecklistTermografico(item)) {
                byte[] bytes = decodificar(item.getFotoBase64());
                if (bytes != null) {
                    fotos.add(new FotoInforme(bytes, null));
                }
            }
        }
        agregarImagenesCategoria(fotos, imagenes, "POSTERIOR");
        for (ImagenTablero imagen : imagenes) {
            String categoria = texto(imagen.getCategoria()).toUpperCase(Locale.ROOT);
            if (!List.of("PREVIA", "REAPRIETE", "ASEO", "POSTERIOR").contains(categoria)
                    && !CATEGORIAS_EVIDENCIA_TERMOGRAFICA_CHECKLIST.contains(categoria)) {
                agregarImagen(fotos, imagen);
            }
        }
        return fotos;
    }

    private void agregarImagenesCategoria(List<FotoInforme> fotos, List<ImagenTablero> imagenes, String categoria) {
        for (ImagenTablero imagen : imagenes) {
            if (categoria.equalsIgnoreCase(texto(imagen.getCategoria()))) {
                agregarImagen(fotos, imagen);
            }
        }
    }

    private void agregarImagen(List<FotoInforme> fotos, ImagenTablero imagen) {
        byte[] bytes = decodificar(imagen.getBase64());
        if (bytes != null) {
            fotos.add(new FotoInforme(bytes, null));
        }
    }

    private int ordenCategoriaImagen(String categoria) {
        return switch (texto(categoria).toUpperCase(Locale.ROOT)) {
            case "PREVIA" -> 0;
            case "REAPRIETE" -> 1;
            case "ASEO" -> 2;
            case "POSTERIOR" -> 3;
            default -> 4;
        };
    }

    private void agregarRespaldoTermografia(XWPFDocument document, List<InformeTablero> informes) {
        List<FotoInforme> fotos = new ArrayList<>();
        for (InformeTablero informe : informes) {
            fotos.addAll(fotosTermografia(informe));
        }
        if (fotos.isEmpty()) {
            parrafoCuerpo(document,
                    "No se registraron fotografías termográficas para los tableros de este mantenimiento.");
            return;
        }
        agregarGaleria(document, fotos, 6, 2.8, 4.98);
    }

    private List<FotoInforme> fotosTermografia(InformeTablero informe) {
        List<FotoInforme> fotos = new ArrayList<>();
        List<MedicionTablero> mediciones = new ArrayList<>(informe.getMediciones());
        mediciones.sort(Comparator.comparingLong(m -> m.getId() == null ? 0L : m.getId()));
        for (MedicionTablero medicion : mediciones) {
            if (esMedicionTermografica(medicion)) {
                byte[] bytes = decodificar(medicion.getFotoBase64());
                if (bytes != null) fotos.add(new FotoInforme(bytes, null));
            }
        }
        List<ChecklistTablero> checklist = new ArrayList<>(informe.getChecklist());
        checklist.sort(Comparator.comparingLong(c -> c.getId() == null ? 0L : c.getId()));
        for (ChecklistTablero item : checklist) {
            if (esChecklistTermografico(item)) {
                byte[] bytes = decodificar(item.getFotoBase64());
                if (bytes != null) fotos.add(new FotoInforme(bytes, null));
            }
        }
        for (ImagenTablero imagen : informe.getImagenes()) {
            if (CATEGORIAS_EVIDENCIA_TERMOGRAFICA_CHECKLIST.contains(texto(imagen.getCategoria()).toUpperCase(Locale.ROOT))) {
                agregarImagen(fotos, imagen);
            }
        }
        return fotos;
    }

    private boolean esMedicionTermografica(MedicionTablero medicion) {
        return VARIABLES_TERMOGRAFIA.contains(texto(medicion.getVariableId()))
                || "Termografía".equalsIgnoreCase(texto(medicion.getLabel()))
                || "Temperatura".equalsIgnoreCase(texto(medicion.getLabel()));
    }

    private boolean esChecklistTermografico(ChecklistTablero item) {
        return ITEMS_TERMOGRAFIA.contains(texto(item.getItemId()))
                || "Termografía".equalsIgnoreCase(texto(item.getLabel()));
    }

    private void agregarResumenMantenimiento(XWPFDocument document, List<InformeTablero> informes) {
        parrafoCuerpo(document,
                "Se realiza el procedimiento estándar para mantenimiento preventivo de tableros: limpieza, "
                        + "inspección visual, medición de parámetros eléctricos y termografía.");

        int cantidadObservaciones = informes.stream().mapToInt(informe -> informe.getObservaciones().size()).sum();
        if (cantidadObservaciones == 0) {
            parrafoCuerpo(document,
                    "No se detectan observaciones de operatividad a la fecha en los tableros revisados.");
        } else {
            parrafoCuerpo(document, "Se detectan las siguientes observaciones durante el mantenimiento:");
            agregarTablaObservacionesMantenimiento(document, informes, cantidadObservaciones);
        }

        parrafoCuerpo(document,
                "Se sugiere cambio de componentes una vez se detecte falla, para evitar problemas acumulados en el tiempo.");
    }

    private String formatoPesos(java.math.BigDecimal monto) {
        return java.text.NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CL")).format(monto);
    }

    private void agregarTablaObservacionesMantenimiento(XWPFDocument document, List<InformeTablero> informes,
                                                         int cantidadObservaciones) {
        String[] titulos = {"N.º", "Tablero eléctrico", "Ubicación", "Piso", "Observación"};
        int[] anchosTwips = {600, 2200, 2000, 800, 5200};
        XWPFTable tabla = document.createTable(cantidadObservaciones + 1, titulos.length);
        prepararTablaAnchoCompleto(tabla, anchosTwips);
        var propiedadesEncabezado = tabla.getRow(0).getCtRow().addNewTrPr();
        propiedadesEncabezado.addNewTblHeader();
        propiedadesEncabezado.addNewCantSplit();
        for (int columna = 0; columna < titulos.length; columna++) {
            configurarCeldaTablaCompacta(tabla.getRow(0).getCell(columna), titulos[columna],
                    "4B2495", "FFFFFF", true, columna == 0 || columna == 3,
                    Integer.toString(anchosTwips[columna]), 9);
            fijarAnchoCelda(tabla.getRow(0).getCell(columna), anchosTwips[columna]);
        }

        int numero = 0;
        for (InformeTablero informe : informes) {
            List<ObservacionTablero> observaciones = new ArrayList<>(informe.getObservaciones());
            observaciones.sort(Comparator.comparingInt(ObservacionTablero::getOrden));
            for (ObservacionTablero observacion : observaciones) {
                numero++;
                XWPFTableRow fila = tabla.getRow(numero);
                fila.getCtRow().addNewTrPr().addNewCantSplit();
                String fondo = numero % 2 == 0 ? "FFFFFF" : "F7F6FC";
                String[] valores = {Integer.toString(numero), texto(informe.getDescripcion()),
                        texto(informe.getUbicacion()), texto(informe.getNivel()), texto(observacion.getTexto())};
                for (int columna = 0; columna < valores.length; columna++) {
                    configurarCeldaTablaCompacta(fila.getCell(columna), valores[columna], fondo,
                            "333333", false, columna == 0 || columna == 3,
                            Integer.toString(anchosTwips[columna]), 9);
                    fijarAnchoCelda(fila.getCell(columna), anchosTwips[columna]);
                }
            }
        }
    }

    private void agregarTablaValorizacionResumen(XWPFDocument document, List<FilaValorizacionDto> filas) {
        String[] titulos = {"Piso", "Ubicación", "Activo", "Tipo", "Tamaño", "Hallazgo / trabajo",
                "Criticidad", "Valor"};
        // Anchos DXA que suman los 10.800 twips del área imprimible carta.
        int[] anchosTwips = {600, 1400, 1400, 800, 800, 3300, 1150, 1350};
        XWPFTable tabla = document.createTable(Math.max(1, filas.size()) + 1, titulos.length);
        prepararTablaAnchoCompleto(tabla, anchosTwips);
        var propiedadesEncabezado = tabla.getRow(0).getCtRow().addNewTrPr();
        propiedadesEncabezado.addNewTblHeader();
        propiedadesEncabezado.addNewCantSplit();
        for (int col = 0; col < titulos.length; col++) {
            configurarCeldaTablaCompacta(tabla.getRow(0).getCell(col), titulos[col], "4B2495", "FFFFFF",
                    true, false, Integer.toString(anchosTwips[col]), 9);
            fijarAnchoCelda(tabla.getRow(0).getCell(col), anchosTwips[col]);
        }
        for (int index = 0; index < filas.size(); index++) {
            tabla.getRow(index + 1).getCtRow().addNewTrPr().addNewCantSplit();
            FilaValorizacionDto fila = filas.get(index);
            String fondo = switch (fila.criticidad() == null ? "" : fila.criticidad()) {
                case "GRAVE" -> "FCE4E4";
                case "MEDIA" -> "FFF0DB";
                case "LEVE" -> "E6F4EA";
                default -> index % 2 == 0 ? "FFFFFF" : "F7F6FC";
            };
            String valorReparacion = fila.valorReparacion() == null || fila.valorReparacion().isBlank() ? ""
                    : "$\u00A0" + formatoPesos(new java.math.BigDecimal(fila.valorReparacion())
                    .setScale(0, java.math.RoundingMode.HALF_UP));
            String[] valores = {fila.piso(), fila.ubicacion(), fila.descripcion(), fila.tipoTablero(),
                    fila.tamanioTablero(), fila.observacion(), etiquetaCriticidad(fila.criticidad()),
                    valorReparacion};
            for (int col = 0; col < valores.length; col++) {
                configurarCeldaTablaCompacta(tabla.getRow(index + 1).getCell(col), valores[col], fondo,
                        "333333", false, col == 0 || col == 3 || col == 4 || col == 7,
                        Integer.toString(anchosTwips[col]), 9);
                fijarAnchoCelda(tabla.getRow(index + 1).getCell(col), anchosTwips[col]);
            }
        }

        if (filas.isEmpty()) {
            XWPFTableRow filaVacia = tabla.getRow(1);
            filaVacia.getCtRow().addNewTrPr().addNewCantSplit();
            combinarCeldas(filaVacia, 0, titulos.length);
            configurarCeldaTablaCompacta(filaVacia.getCell(0), "No se ingresaron partidas valorizadas.",
                    "F7F6FC", "333333", false, false, "10800", 9);
            fijarAnchoCelda(filaVacia.getCell(0), 10800);
        }

        java.math.BigDecimal subtotal = filas.stream()
                .map(FilaValorizacionDto::valorReparacion)
                .filter(valor -> valor != null && !valor.isBlank())
                .map(valor -> new java.math.BigDecimal(valor.trim())
                        .setScale(0, java.math.RoundingMode.HALF_UP))
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        java.math.BigDecimal iva = subtotal.multiply(new java.math.BigDecimal("0.19"))
                .setScale(0, java.math.RoundingMode.HALF_UP);
        int anchoEtiqueta = java.util.Arrays.stream(anchosTwips).limit(anchosTwips.length - 1).sum();
        agregarFilaTotalValorizacion(tabla, "Subtotal neto", subtotal, anchoEtiqueta, anchosTwips[7]);
        agregarFilaTotalValorizacion(tabla, "IVA (19%)", iva, anchoEtiqueta, anchosTwips[7]);
        agregarFilaTotalValorizacion(tabla, "Total", subtotal.add(iva), anchoEtiqueta, anchosTwips[7]);
    }

    private void agregarFilaTotalValorizacion(XWPFTable tabla, String concepto, java.math.BigDecimal monto,
                                               int anchoEtiqueta, int anchoValor) {
        XWPFTableRow fila = tabla.createRow();
        fila.getCtRow().addNewTrPr().addNewCantSplit();
        combinarCeldas(fila, 0, 7);
        configurarCeldaTablaCompacta(fila.getCell(0), concepto, "252525", "FFFFFF",
                true, false, Integer.toString(anchoEtiqueta), 9);
        configurarCeldaTablaCompacta(fila.getCell(1), "$\u00A0" + formatoPesos(monto), "252525", "FFFFFF",
                true, true, Integer.toString(anchoValor), 9);
        fijarAnchoCelda(fila.getCell(0), anchoEtiqueta);
        fijarAnchoCelda(fila.getCell(1), anchoValor);
    }

    private void prepararTablaAnchoCompleto(XWPFTable tabla, int[] anchosTwips) {
        tabla.setWidth("100%");
        tabla.setTableAlignment(TableRowAlign.LEFT);
        CTTblPr propiedadesTabla = tabla.getCTTbl().getTblPr();
        var anchoTabla = propiedadesTabla.isSetTblW()
                ? propiedadesTabla.getTblW()
                : propiedadesTabla.addNewTblW();
        anchoTabla.setW(BigInteger.valueOf(5000));
        anchoTabla.setType(STTblWidth.PCT);
        propiedadesTabla.addNewTblLayout().setType(STTblLayoutType.FIXED);

        CTTblGrid gridTabla = tabla.getCTTbl().getTblGrid();
        if (gridTabla == null) {
            gridTabla = tabla.getCTTbl().addNewTblGrid();
        }
        while (gridTabla.sizeOfGridColArray() > 0) {
            gridTabla.removeGridCol(0);
        }
        for (int ancho : anchosTwips) {
            gridTabla.addNewGridCol().setW(BigInteger.valueOf(ancho));
        }

        CTTblCellMar margenes = propiedadesTabla.addNewTblCellMar();
        margenes.addNewTop().setW(BigInteger.valueOf(55));
        margenes.addNewBottom().setW(BigInteger.valueOf(55));
        margenes.addNewLeft().setW(BigInteger.valueOf(55));
        margenes.addNewRight().setW(BigInteger.valueOf(55));
        CTTblBorders bordes = propiedadesTabla.addNewTblBorders();
        for (CTBorder borde : List.of(
                bordes.addNewTop(), bordes.addNewLeft(), bordes.addNewBottom(), bordes.addNewRight(),
                bordes.addNewInsideH(), bordes.addNewInsideV())) {
            borde.setVal(STBorder.SINGLE);
            borde.setSz(BigInteger.valueOf(4));
            borde.setColor("C9CFE0");
        }
    }

    private void fijarAnchoCelda(XWPFTableCell celda, int anchoTwips) {
        CTTcPr propiedades = celda.getCTTc().isSetTcPr()
                ? celda.getCTTc().getTcPr()
                : celda.getCTTc().addNewTcPr();
        var ancho = propiedades.isSetTcW() ? propiedades.getTcW() : propiedades.addNewTcW();
        ancho.setW(BigInteger.valueOf(anchoTwips));
        ancho.setType(STTblWidth.DXA);
    }

    private String etiquetaCriticidad(String criticidad) {
        return switch (criticidad == null ? "" : criticidad) {
            case "GRAVE" -> "Grave";
            case "MEDIA" -> "Observación media";
            case "LEVE" -> "Observación leve";
            default -> "";
        };
    }

    private void agregarEncabezadoLogo(XWPFDocument document) {
        byte[] logo = recursoInforme("logo-aring.png");
        if (logo == null) {
            return;
        }
        try {
            XWPFHeader cabecera = document.createHeader(HeaderFooterType.DEFAULT);
            XWPFParagraph parrafo = cabecera.createParagraph();
            parrafo.setAlignment(ParagraphAlignment.RIGHT);
            parrafo.setSpacingAfter(0);
            XWPFRun run = parrafo.createRun();
            int[] dimensiones = dimensionesFoto(logo, Units.toEMU(110), Units.toEMU(28));
            run.addPicture(new ByteArrayInputStream(logo), Document.PICTURE_TYPE_PNG,
                    "logo_aring.png", dimensiones[0], dimensiones[1]);
        } catch (Exception ignorada) {
            // el informe se genera igual si el logo no está disponible
        }
    }

    private void agregarImagenPortada(XWPFDocument document, byte[] bytes) {
        long ancho = ANCHO_PORTADA_EMU;
        long alto = ALTO_PORTADA_EMU;
        byte[] recortada = recortarImagen(bytes, (double) ancho / alto);
        if (recortada == null) {
            agregarImagenCentrada(document, bytes, ancho, alto);
            return;
        }
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setAlignment(ParagraphAlignment.CENTER);
        parrafo.setSpacingBefore(120);
        parrafo.setSpacingAfter(120);
        try {
            XWPFRun run = parrafo.createRun();
            int numero = contadorFotosWord.incrementAndGet();
            run.addPicture(new ByteArrayInputStream(recortada), Document.PICTURE_TYPE_JPEG,
                    "edificio_portada_" + numero + ".jpg", (int) ancho, (int) alto);
        } catch (Exception ignorada) {
            // Si la imagen no se puede insertar, la portada se genera sin ella.
        }
    }

    private byte[] recortarImagen(byte[] bytes, double proporcionObjetivo) {
        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(bytes));
            if (original == null || original.getWidth() <= 0 || original.getHeight() <= 0) {
                return null;
            }
            int x = 0;
            int y = 0;
            int ancho = original.getWidth();
            int alto = original.getHeight();
            double proporcion = (double) ancho / alto;
            if (proporcion > proporcionObjetivo) {
                ancho = Math.max(1, (int) Math.round(alto * proporcionObjetivo));
                x = (original.getWidth() - ancho) / 2;
            } else if (proporcion < proporcionObjetivo) {
                alto = Math.max(1, (int) Math.round(ancho / proporcionObjetivo));
                y = (original.getHeight() - alto) / 2;
            }
            BufferedImage recorte = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = recorte.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(original, 0, 0, ancho, alto, x, y, x + ancho, y + alto, null);
            graphics.dispose();
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                ImageIO.write(recorte, "jpg", out);
                return out.toByteArray();
            }
        } catch (Exception ignorada) {
            return null;
        }
    }

    private void agregarImagenCentrada(XWPFDocument document, byte[] bytes, long anchoMaxEmu, long altoMaxEmu) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setAlignment(ParagraphAlignment.CENTER);
        parrafo.setSpacingBefore(120);
        parrafo.setSpacingAfter(120);
        try {
            int tipo = tipoImagen(bytes);
            int[] dimensiones = dimensionesFoto(bytes, anchoMaxEmu, altoMaxEmu);
            XWPFRun run = parrafo.createRun();
            int numero = contadorFotosWord.incrementAndGet();
            run.addPicture(new ByteArrayInputStream(bytes), tipo,
                    "foto_" + numero + (tipo == Document.PICTURE_TYPE_PNG ? ".png" : ".jpg"),
                    dimensiones[0], dimensiones[1]);
        } catch (Exception ignorada) {
            // si una foto no se puede incrustar, el informe se genera igual
        }
    }

    private void agregarGaleria(XWPFDocument document, List<FotoInforme> fotos, int columnas,
                                double anchoFotoCm, double altoFotoCm) {
        if (fotos.isEmpty()) {
            return;
        }
        int columnasEfectivas = Math.max(1, Math.min(columnas, fotos.size()));
        int totalFilas = (fotos.size() + columnasEfectivas - 1) / columnasEfectivas;

        XWPFTable tabla = document.createTable(totalFilas, columnasEfectivas);
        tabla.setTableAlignment(TableRowAlign.CENTER);
        long anchoCeldaEMU = cmToEmu(anchoFotoCm);
        long altoFotoEMU = cmToEmu(altoFotoCm);
        int twipsCelda = (int) Math.round(anchoFotoCm / 2.54 * 1440);
        tabla.setWidth((twipsCelda * columnasEfectivas) + "");

        CTTblPr tblPr = tabla.getCTTbl().getTblPr();
        tblPr.addNewTblLayout().setType(STTblLayoutType.FIXED);
        CTTblBorders bordes = tblPr.addNewTblBorders();
        for (CTBorder borde : List.of(
                bordes.addNewTop(), bordes.addNewLeft(), bordes.addNewBottom(), bordes.addNewRight(),
                bordes.addNewInsideH(), bordes.addNewInsideV())) {
            borde.setVal(STBorder.NONE);
            borde.setSz(BigInteger.ZERO);
            borde.setColor("000000");
        }
        tblPr.addNewTblCellSpacing().setType(STTblWidth.DXA);
        tblPr.getTblCellSpacing().setW(BigInteger.ZERO);
        CTTblCellMar cellMargins = tblPr.addNewTblCellMar();
        cellMargins.addNewTop().setW(BigInteger.ZERO);
        cellMargins.addNewBottom().setW(BigInteger.ZERO);
        cellMargins.addNewLeft().setW(BigInteger.ZERO);
        cellMargins.addNewRight().setW(BigInteger.ZERO);

        int indiceFoto = 0;
        for (int fila = 0; fila < totalFilas; fila++) {
            XWPFTableRow filaTabla = tabla.getRow(fila);
            filaTabla.setHeightRule(TableRowHeightRule.AUTO);
            filaTabla.getCtRow().addNewTrPr().addNewCantSplit();
            for (int columna = 0; columna < columnasEfectivas; columna++) {
                XWPFTableCell celda = filaTabla.getCell(columna);
                celda.setWidth(twipsCelda + "");
                celda.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
                if (indiceFoto >= fotos.size()) {
                    continue;
                }
                FotoInforme foto = fotos.get(indiceFoto++);
                XWPFParagraph parrafo = celda.getParagraphs().isEmpty()
                        ? celda.addParagraph()
                        : celda.getParagraphs().get(0);
                parrafo.setAlignment(ParagraphAlignment.CENTER);
                parrafo.setSpacingBefore(0);
                parrafo.setSpacingAfter(0);
                try {
                    byte[] bytes = normalizarFotoVertical(foto.bytes(), anchoFotoCm / altoFotoCm);
                    if (bytes == null) {
                        bytes = foto.bytes();
                    }
                    int tipo = tipoImagen(bytes);
                    int[] dimensiones = dimensionesFoto(bytes, anchoCeldaEMU, altoFotoEMU);
                    XWPFRun run = parrafo.createRun();
                    int numero = contadorFotosWord.incrementAndGet();
                    run.addPicture(new ByteArrayInputStream(bytes), tipo,
                            "foto_" + numero + (tipo == Document.PICTURE_TYPE_PNG ? ".png" : ".jpg"),
                            dimensiones[0], dimensiones[1]);
                } catch (Exception ignorada) {
                    // si una foto no se puede incrustar, el informe se genera igual
                }
                if (foto.pie() != null && !foto.pie().isBlank()) {
                    XWPFParagraph parrafoPie = celda.addParagraph();
                    parrafoPie.setAlignment(ParagraphAlignment.CENTER);
                    parrafoPie.setSpacingBefore(20);
                    parrafoPie.setSpacingAfter(60);
                    XWPFRun runPie = parrafoPie.createRun();
                    runPie.setText(foto.pie());
                    runPie.setFontFamily("Arial");
                    runPie.setFontSize(9);
                    runPie.setItalic(true);
                    runPie.setColor("5A6275");
                }
            }
        }
    }

    private byte[] normalizarFotoVertical(byte[] bytes, double proporcionObjetivo) {
        try {
            BufferedImage original = ImageIO.read(new ByteArrayInputStream(bytes));
            if (original == null || original.getWidth() <= 0 || original.getHeight() <= 0) {
                return null;
            }

            BufferedImage vertical = original;
            if (original.getWidth() > original.getHeight()) {
                vertical = new BufferedImage(original.getHeight(), original.getWidth(), BufferedImage.TYPE_INT_RGB);
                Graphics2D rotacion = vertical.createGraphics();
                rotacion.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                rotacion.setColor(Color.WHITE);
                rotacion.fillRect(0, 0, vertical.getWidth(), vertical.getHeight());
                rotacion.translate(vertical.getWidth(), 0);
                rotacion.rotate(Math.PI / 2);
                rotacion.drawImage(original, 0, 0, null);
                rotacion.dispose();
            }

            int x = 0;
            int y = 0;
            int ancho = vertical.getWidth();
            int alto = vertical.getHeight();
            double proporcion = (double) ancho / alto;
            if (proporcion > proporcionObjetivo) {
                ancho = Math.max(1, (int) Math.round(alto * proporcionObjetivo));
                x = (vertical.getWidth() - ancho) / 2;
            } else if (proporcion < proporcionObjetivo) {
                alto = Math.max(1, (int) Math.round(ancho / proporcionObjetivo));
                y = (vertical.getHeight() - alto) / 2;
            }

            BufferedImage recorte = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = recorte.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(vertical, 0, 0, ancho, alto, x, y, x + ancho, y + alto, null);
            graphics.dispose();

            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                ImageIO.write(recorte, "jpg", out);
                return out.toByteArray();
            }
        } catch (Exception ignorada) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Word: utilidades
    // ------------------------------------------------------------------

    private void tituloSeccion(XWPFDocument document, String texto) {
        XWPFParagraph parrafo = document.createParagraph();
        establecerNivelEsquema(parrafo, 0);
        parrafo.setSpacingBefore(240);
        parrafo.setSpacingAfter(80);
        XWPFRun run = parrafo.createRun();
        run.setText(texto);
        run.setBold(true);
        run.setFontFamily("Arial");
        run.setFontSize(16);
        run.setColor("1B6DC1");
    }

    private void tituloSubseccion(XWPFDocument document, String texto) {
        XWPFParagraph parrafo = document.createParagraph();
        establecerNivelEsquema(parrafo, 1);
        parrafo.setSpacingBefore(160);
        parrafo.setSpacingAfter(60);
        XWPFRun run = parrafo.createRun();
        run.setText(texto);
        run.setBold(true);
        run.setFontFamily("Arial");
        run.setFontSize(14);
        run.setColor("1B6DC1");
    }

    private void tituloAuxiliar(XWPFDocument document, String texto) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setSpacingBefore(160);
        parrafo.setSpacingAfter(60);
        parrafo.setKeepNext(true);
        XWPFRun run = parrafo.createRun();
        run.setText(texto);
        run.setBold(true);
        run.setFontFamily("Arial");
        run.setFontSize(12);
        run.setColor("4B2495");
    }

    private void establecerNivelEsquema(XWPFParagraph parrafo, int nivel) {
        var propiedades = parrafo.getCTP().isSetPPr()
                ? parrafo.getCTP().getPPr()
                : parrafo.getCTP().addNewPPr();
        propiedades.addNewOutlineLvl().setVal(BigInteger.valueOf(nivel));
    }

    private void parrafoCuerpo(XWPFDocument document, String texto) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setAlignment(ParagraphAlignment.BOTH);
        parrafo.setSpacingAfter(0);
        XWPFRun run = parrafo.createRun();
        run.setText(texto);
        run.setFontFamily("Arial");
        run.setFontSize(12);
    }

    private void parrafoLista(XWPFDocument document, String texto) {
        XWPFParagraph parrafo = document.createParagraph();
        parrafo.setSpacingAfter(40);
        parrafo.setIndentationLeft(360);
        XWPFRun run = parrafo.createRun();
        run.setText("• " + texto(texto));
        run.setFontFamily("Arial");
        run.setFontSize(12);
    }

    private void configurarPagina(XWPFDocument document) {
        CTSectPr sectPr = document.getDocument().getBody().addNewSectPr();
        CTPageSz pageSize = sectPr.addNewPgSz();
        pageSize.setW(12240);
        pageSize.setH(15840);
        CTPageMar margenes = sectPr.addNewPgMar();
        margenes.setTop(720);
        margenes.setRight(720);
        margenes.setBottom(720);
        margenes.setLeft(720);
        margenes.setHeader(432);
        margenes.setFooter(432);

        XWPFFooter pie = document.createFooter(HeaderFooterType.DEFAULT);
        XWPFParagraph parrafo = pie.createParagraph();
        parrafo.setAlignment(ParagraphAlignment.CENTER);
        XWPFRun run = parrafo.createRun();
        run.setFontFamily("Arial");
        run.setFontSize(9);
        run.setColor("8A8A8A");
        run.setText("Página ");
        XWPFRun campo = parrafo.createRun();
        campo.setFontFamily("Arial");
        campo.setFontSize(9);
        campo.setColor("8A8A8A");
        CTR ctr = campo.getCTR();
        ctr.addNewFldChar().setFldCharType(STFldCharType.BEGIN);
        ctr.addNewInstrText().setStringValue(" PAGE ");
        ctr.addNewFldChar().setFldCharType(STFldCharType.END);
    }

    private int tipoImagen(byte[] bytes) {
        if (bytes.length > 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G') {
            return Document.PICTURE_TYPE_PNG;
        }
        return Document.PICTURE_TYPE_JPEG;
    }

    private static long cmToEmu(double centimetros) {
        return Math.round(centimetros / 2.54 * 72 * 12700);
    }

    private int[] dimensionesFoto(byte[] bytes, long anchoMax, long altoMax) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null && img.getWidth() > 0 && img.getHeight() > 0) {
                double proporcion = (double) img.getHeight() / img.getWidth();
                long ancho = anchoMax;
                long alto = Math.round(anchoMax * proporcion);
                if (alto > altoMax) {
                    alto = altoMax;
                    ancho = Math.round(altoMax / proporcion);
                }
                return new int[]{(int) ancho, (int) alto};
            }
        } catch (Exception ignorada) {
            // se usa el tamaño por defecto si no se puede leer la imagen
        }
        return new int[]{(int) anchoMax, (int) altoMax};
    }

    private byte[] decodificar(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Excel: estilos
    // ------------------------------------------------------------------

    private CellStyle estiloTituloHistorial(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        aplicarBordes(style);
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 14);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        return style;
    }

    private CellStyle estiloCabeceraHistorial(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(new XSSFColor(new Color(217, 226, 243), null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        aplicarBordes(style);
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 11);
        font.setColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFont(font);
        return style;
    }

    private CellStyle estiloDatoMonedaHistorial(Workbook workbook, boolean alternar) {
        CellStyle style = workbook.createCellStyle();
        style.setAlignment(HorizontalAlignment.RIGHT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        if (alternar) {
            style.setFillForegroundColor(new XSSFColor(new Color(242, 247, 251), null));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        aplicarBordes(style);
        style.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("$#,##0.00"));
        return style;
    }

    private CellStyle estiloDatoHistorial(Workbook workbook, boolean centrado, boolean alternar) {
        CellStyle style = workbook.createCellStyle();
        style.setAlignment(centrado ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        if (alternar) {
            style.setFillForegroundColor(new XSSFColor(new Color(242, 247, 251), null));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        aplicarBordes(style);
        return style;
    }

    private void aplicarBordes(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    // ------------------------------------------------------------------
    // Utilidades generales
    // ------------------------------------------------------------------

    private void verificarTareaExiste(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return;
        }
        boolean existe = !buscarTareas(codigo, null, null, null, null, null).isEmpty();
        if (!existe) {
            throw new ApiException("La tarea buscada no existe.",
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

    private List<Tarea> buscarTareas(String codigo, String nombreTecnico, String nombreRecinto, EstadoTarea estado,
                                     Instant fechaDesde, Instant fechaHasta) {
        Specification<Tarea> spec = TareaSpecifications.conFiltros(
                codigo, nombreTecnico, nombreRecinto, estado, fechaDesde, fechaHasta);
        return tareaRepository.findAll(spec, Sort.by(Sort.Direction.DESC, "fechaCreacion"));
    }

    private List<Tarea> tareasFinalizadasConDatos(String codigo, String nombreTecnico, String nombreRecinto) {
        verificarTareaExiste(codigo);
        List<Tarea> tareas = buscarTareas(codigo, nombreTecnico, nombreRecinto, EstadoTarea.FINALIZADA, null, null);
        if (codigo != null && !codigo.isBlank() && tareas.isEmpty()) {
            throw new ApiException("La tarea " + codigo + " no existe o aún no está finalizada.",
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }
        List<Tarea> conDatos = tareas.stream()
                .filter(t -> !informeTableroRepository.findAllByTareaIdOrderByFechaCreacionAscIdAsc(t.getId()).isEmpty())
                .toList();
        if (conDatos.isEmpty()) {
            String mensaje = codigo != null && !codigo.isBlank()
                    ? "La tarea " + codigo + " no tiene tableros inspeccionados para generar el informe."
                    : "No hay tareas finalizadas con tableros registrados para los filtros seleccionados.";
            throw new ApiException(mensaje, org.springframework.http.HttpStatus.NOT_FOUND);
        }
        return conDatos;
    }

    private void escribirCelda(Row row, int index, String valor, CellStyle style) {
        Cell cell = row.createCell(index);
        cell.setCellValue(valor == null ? "" : valor);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private String nombreCompletoTecnico(Tarea tarea) {
        if (tarea.getTecnicoCabecera() == null) {
            return "Sin técnico de cabecera";
        }
        return tarea.getTecnicoCabecera().getNombre() + " " + tarea.getTecnicoCabecera().getApellido();
    }

    private String tipoTableroRendicion(InformeTablero informe) {
        if (informe.getTipoTablero() == null || informe.getTipoTablero() == TipoTablero.MONOFASICO) {
            return "Monofásico";
        }
        return informe.getTipoTablero().getEtiqueta();
    }

    private String tamanioTableroRendicion(InformeTablero informe) {
        if (informe.getTipoTablero() == null || informe.getTipoTablero() == TipoTablero.MONOFASICO
                || informe.getTamanio() == null || informe.getTamanio().isBlank()) {
            return "No Aplica";
        }
        return informe.getTamanio();
    }

    private String estadoTarea(Tarea tarea) {
        return tarea.getEstado() != null ? tarea.getEstado().getEtiqueta() : "";
    }

    private String formatear(Instant instante) {
        return instante == null ? "" : FORMATO_FECHA.format(instante);
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }
}
