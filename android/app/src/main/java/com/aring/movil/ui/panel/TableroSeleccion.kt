package com.aring.movil.ui.panel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aring.movil.data.Tarea
import com.aring.movil.data.TableroCompartido
import com.aring.movil.data.panel.TableroDraftStore
import com.aring.movil.data.panel.TYPE_MONOFASICO
import com.aring.movil.data.panel.TYPE_TRIFASICO
import com.aring.movil.ui.components.BtnPrimario
import com.aring.movil.ui.components.ConfirmarDialog
import com.aring.movil.ui.components.Tarjeta
import com.aring.movil.ui.theme.FondoGris
import com.aring.movil.ui.theme.TextoGris
import com.aring.movil.ui.theme.TextoOscuro
import com.aring.movil.ui.theme.VerdeOk
import com.aring.movil.ui.theme.NaranjaAccion
import com.aring.movil.ui.theme.Violeta
import com.aring.movil.ui.theme.VioletaClaro
import com.aring.movil.ui.theme.VioletaOscuro
import java.time.Instant

private data class ElementoListaTablero(
    val local: TableroDraftStore.Borrador? = null,
    val remoto: TableroCompartido? = null,
    val fechaOrden: Long
)

private fun fechaTablero(iso: String?): Long =
    iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: Long.MAX_VALUE

@Composable
private fun TarjetaTipoTablero(
    titulo: String,
    subtitulo: String,
    detalles: String,
    icono: androidx.compose.ui.graphics.vector.ImageVector,
    fondo: Color,
    borde: Color,
    fondoIcono: Color,
    colorIcono: Color,
    colorDetalle: Color,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(fondo)
            .border(1.dp, borde, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(fondoIcono),
                contentAlignment = Alignment.Center
            ) {
                Icon(icono, contentDescription = null, tint = colorIcono, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = TextoOscuro)
                Text(subtitulo, fontSize = 13.sp, color = TextoGris)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            detalles,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 13.sp,
            color = colorDetalle,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TableroSeleccion(
    tarea: Tarea,
    borradores: List<TableroDraftStore.Borrador> = emptyList(),
    scrollState: ScrollState = rememberScrollState(),
    tablerosCompartidos: List<TableroCompartido> = emptyList(),
    puedeFinalizar: Boolean = true,
    onSeleccionarTipo: (String) -> Unit,
    onEditar: (TableroDraftStore.Borrador) -> Unit = {},
    onEliminar: (TableroDraftStore.Borrador) -> Unit = {},
    onVerCompartido: (TableroCompartido) -> Unit = {},
    onFinalizar: () -> Unit,
    onVolver: () -> Unit
) {
    BackHandler(onBack = onVolver)
    var tableroAEliminarId by rememberSaveable(tarea.id) { mutableStateOf<String?>(null) }
    var idsEliminados by rememberSaveable(tarea.id) { mutableStateOf("|") }
    val claveTablero: (TableroDraftStore.Borrador) -> String = { "${it.tipo}|${it.id}" }
    val ordenadosPorCreacion = borradores.sortedWith(compareBy<TableroDraftStore.Borrador>(
        { it.fechaCreacion.takeIf { fecha -> fecha > 0 } ?: it.fechaFinalizacion.takeIf { fecha -> fecha > 0 } ?: Long.MAX_VALUE },
        { it.id }
    ))
    val tablerosVisibles = ordenadosPorCreacion.filterNot { "|${claveTablero(it)}|" in idsEliminados }
    val idsLocales = tablerosVisibles.mapNotNull { it.id.takeIf { id -> id != "legacy" } }.toSet()
    val remotosSinCopiaLocal = tablerosCompartidos.filterNot { remoto ->
        remoto.clientOperationId?.let(idsLocales::contains) == true
    }
    val elementosTablero = (tablerosVisibles.map { local ->
        ElementoListaTablero(local = local, fechaOrden = local.fechaCreacion.takeIf { it > 0 }
            ?: local.fechaFinalizacion.takeIf { it > 0 } ?: Long.MAX_VALUE)
    } + remotosSinCopiaLocal.map { remoto ->
        ElementoListaTablero(remoto = remoto, fechaOrden = fechaTablero(remoto.fechaCreacion))
    }).sortedWith(compareBy<ElementoListaTablero>({ it.fechaOrden }, { it.local?.id ?: it.remoto?.id.toString() }))

    LaunchedEffect(tarea.id, borradores.map { it.id }, tablerosCompartidos.map { it.id }) {
        // Al abrir o volver a esta pantalla, deja a la vista el final de la lista
        // y las opciones para crear otro tablero.
        withFrameNanos { }
        withFrameNanos { }
        scrollState.scrollTo(scrollState.maxValue)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(FondoGris)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Text(
            "Tableros de la tarea",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextoOscuro
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tarea.codigo,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = VioletaOscuro,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Seleccione el tipo de tablero a inspeccionar.",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = TextoGris,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(20.dp))

        if (elementosTablero.isNotEmpty()) {
            Text("Tableros creados", fontWeight = FontWeight.Bold, color = TextoOscuro, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            elementosTablero.forEachIndexed { index, elemento ->
                val local = elemento.local
                val remoto = elemento.remoto
                val nombreTablero = local?.let { b ->
                    b.descripcion.ifBlank { if (b.tipo == TYPE_TRIFASICO) "Tablero trifásico" else "Tablero monofásico" }
                } ?: remoto?.let { b -> b.descripcion.ifBlank { "Tablero ${b.tipoTablero}" } }.orEmpty()
                Tarjeta(fondo = Color.White, borde = Color(0xFFE3E1EA)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            if (local != null) onEditar(local) else remoto?.let(onVerCompartido)
                        }.padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(nombreTablero, fontWeight = FontWeight.Bold, color = TextoOscuro)
                            Text(
                                "Tablero N°${index + 1}" + (remoto?.let { " · Realizado por ${it.tecnicoNombre}" } ?: ""),
                                color = TextoGris,
                                fontSize = 11.sp
                            )
                        }
                        if (local != null) {
                            IconButton(onClick = { tableroAEliminarId = claveTablero(local) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar tablero", tint = Color(0xFFC62828))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
        }

        TarjetaTipoTablero(
            titulo = "Tablero Trifásico",
            subtitulo = "Alimentación trifásica",
            detalles = "12 variables · 28 puntos de checklist",
            icono = Icons.Rounded.ElectricalServices,
            fondo = Color(0xFFEAF4FF),
            borde = Color(0xFFB8D8F5),
            fondoIcono = Color(0xFFD5EAFE),
            colorIcono = Color(0xFF1565C0),
            colorDetalle = Color(0xFF15538A),
            onClick = { onSeleccionarTipo(TYPE_TRIFASICO) }
        )
        Spacer(Modifier.height(14.dp))
        TarjetaTipoTablero(
            titulo = "Tablero Monofásico",
            subtitulo = "Alimentación monofásica",
            detalles = "4 variables · 17 puntos de checklist",
            icono = Icons.Rounded.Bolt,
            fondo = Color(0xFFFFF6E5),
            borde = Color(0xFFFFD890),
            fondoIcono = Color(0xFFFFE9B8),
            colorIcono = Color(0xFFB45309),
            colorDetalle = Color(0xFF87500D),
            onClick = { onSeleccionarTipo(TYPE_MONOFASICO) }
        )

        Spacer(Modifier.height(20.dp))

        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(VioletaClaro),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VerdeOk, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Tableros finalizados", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextoGris)
                    Text(
                        "${tablerosVisibles.count { it.terminado } + remotosSinCopiaLocal.size}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp,
                        color = TextoOscuro
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        if (puedeFinalizar) {
            BtnPrimario(
                texto = "Finalizar tarea",
                modifier = Modifier.fillMaxWidth(),
                icono = Icons.Rounded.Flag,
                coloresFondo = listOf(NaranjaAccion, Color(0xFFB45309)),
                onClick = onFinalizar
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Revise los tableros guardados antes de confirmar el cierre.",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = TextoGris,
                fontSize = 12.sp
            )
        } else {
            Text(
                "Solo el técnico de cabecera puede finalizar esta tarea.",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = TextoGris,
                fontSize = 12.sp
            )
        }
    }

    borradores.firstOrNull { claveTablero(it) == tableroAEliminarId }?.let { tablero ->
        ConfirmarDialog(
            titulo = "Eliminar tablero",
            mensaje = if (tablero.terminado) {
                "¿Eliminar este tablero realizado? No se incluirá en el informe al cerrar la tarea."
            } else {
                "¿Eliminar este tablero sin terminar? Se borrará el avance guardado en este teléfono."
            },
            confirmarTexto = "Eliminar",
            onConfirmar = {
                onEliminar(tablero)
                idsEliminados += "${claveTablero(tablero)}|"
                tableroAEliminarId = null
            },
            onCancelar = { tableroAEliminarId = null }
        )
    }
}
