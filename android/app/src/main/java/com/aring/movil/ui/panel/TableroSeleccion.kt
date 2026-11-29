package com.aring.movil.ui.panel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aring.movil.data.Tarea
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
import com.aring.movil.ui.theme.Violeta
import com.aring.movil.ui.theme.VioletaClaro
import com.aring.movil.ui.theme.VioletaOscuro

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
@OptIn(ExperimentalFoundationApi::class)
fun TableroSeleccion(
    tarea: Tarea,
    borradores: List<TableroDraftStore.Borrador> = emptyList(),
    scrollState: ScrollState = rememberScrollState(),
    puedeFinalizar: Boolean = true,
    onSeleccionarTipo: (String) -> Unit,
    onEditar: (TableroDraftStore.Borrador) -> Unit = {},
    onEliminar: (TableroDraftStore.Borrador) -> Unit = {},
    onFinalizar: () -> Unit,
    onVolver: () -> Unit
) {
    BackHandler(onBack = onVolver)
    var tableroAEliminarId by rememberSaveable(tarea.id) { mutableStateOf<String?>(null) }
    var idsEliminados by rememberSaveable(tarea.id) { mutableStateOf("|") }
    val completados = borradores.filter { it.terminado && "|${it.id}|" !in idsEliminados }
    val enCurso = borradores.filterNot { it.terminado }
    val ultimoCompletado = completados.maxWithOrNull(
        compareBy<TableroDraftStore.Borrador>({ it.fechaFinalizacion }, { it.id })
    )
    val ultimoTableroRequester = remember { BringIntoViewRequester() }

    LaunchedEffect(tarea.id, ultimoCompletado?.id, ultimoCompletado?.fechaFinalizacion) {
        if (ultimoCompletado != null) {
            // Espera a que el listado se mida antes de llevar el último tablero a pantalla.
            withFrameNanos { }
            ultimoTableroRequester.bringIntoView()
        }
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

        if (completados.isNotEmpty()) {
            Text("Tableros realizados", fontWeight = FontWeight.Bold, color = TextoOscuro, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            completados.forEachIndexed { index, b ->
                Tarjeta(
                    modifier = if (b.id == ultimoCompletado?.id) {
                        Modifier.bringIntoViewRequester(ultimoTableroRequester)
                    } else Modifier,
                    fondo = if (b.duplicado) Color(0xFFFFF7E6) else Color.White,
                    borde = if (b.duplicado) Color(0xFFF0B44C) else Color(0xFFE3E1EA)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).clickable { onEditar(b) }.padding(vertical = 4.dp)) {
                            if (b.duplicado) {
                                Text(
                                    "DUPLICADO · REVISIÓN",
                                    color = Color(0xFF9A5B00),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                                Spacer(Modifier.height(3.dp))
                            }
                            Text(
                                b.descripcion.ifBlank { "Tablero sin nombre" },
                                fontWeight = FontWeight.Bold,
                                color = TextoOscuro
                            )
                            Text(
                                "Tablero ${index + 1}",
                                fontFamily = FontFamily.SansSerif,
                                color = TextoGris,
                                fontSize = 11.sp
                            )
                        }
                        IconButton(onClick = { onEditar(b) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Modificar tablero", tint = Violeta)
                        }
                        IconButton(onClick = { tableroAEliminarId = b.id }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar tablero", tint = androidx.compose.ui.graphics.Color(0xFFC62828))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
        }

        if (enCurso.isNotEmpty()) {
            Text("Tableros por continuar", fontWeight = FontWeight.Bold, color = TextoOscuro, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            enCurso.forEach { borrador ->
                Tarjeta(fondo = Color(0xFFF2F6FF), borde = Color(0xFFC7D7F2)) {
                    Column(
                        Modifier.fillMaxWidth().clickable { onEditar(borrador) }.padding(4.dp)
                    ) {
                        Text("BORRADOR LOCAL", color = Color(0xFF355B91), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            borrador.descripcion.ifBlank { "Tablero sin descripción" },
                            fontWeight = FontWeight.Bold,
                            color = TextoOscuro
                        )
                        Text(
                            "${if (borrador.tipo == TYPE_TRIFASICO) "Trifásico" else "Monofásico"} · ${borrador.ubicacion.ifBlank { "Ubicación pendiente" }} · Nivel ${borrador.nivel.ifBlank { "—" }}",
                            color = TextoGris,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
        }

        TarjetaTipoTablero(
            titulo = "Tablero Trifásico",
            subtitulo = "Alimentación trifásica",
            detalles = "12 variables · 21 puntos de checklist",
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
            detalles = "4 variables · 9 puntos de checklist",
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
                    Text("Tableros realizados", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextoGris)
                    Text(
                        "${maxOf(tarea.tablerosRealizados, completados.size)}",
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

    borradores.firstOrNull { it.id == tableroAEliminarId && it.terminado }?.let { tablero ->
        ConfirmarDialog(
            titulo = "Eliminar tablero",
            mensaje = "¿Eliminar este tablero realizado? No se incluirá en el informe al cerrar la tarea.",
            confirmarTexto = "Eliminar",
            onConfirmar = {
                onEliminar(tablero)
                idsEliminados += "${tablero.id}|"
                tableroAEliminarId = null
            },
            onCancelar = { tableroAEliminarId = null }
        )
    }
}
