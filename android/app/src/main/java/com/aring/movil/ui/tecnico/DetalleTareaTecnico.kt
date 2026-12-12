package com.aring.movil.ui.tecnico

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.aring.movil.data.Tarea
import com.aring.movil.data.Repositorio
import com.aring.movil.ui.components.BannerError
import com.aring.movil.ui.components.BtnPrimario
import com.aring.movil.ui.components.BtnSecundario
import com.aring.movil.ui.components.HorizontalSeparador
import com.aring.movil.ui.components.Tarjeta
import com.aring.movil.ui.theme.TextoGris
import com.aring.movil.ui.theme.TextoOscuro
import com.aring.movil.ui.theme.Violeta
import com.aring.movil.ui.theme.AzulAccion
import com.aring.movil.ui.theme.NaranjaAccion
import com.aring.movil.ui.theme.VerdeAccion

@Composable
fun DetalleTareaTecnico(
    tarea: Tarea,
    tecnicoId: Int,
    cierrePendiente: Boolean = false,
    progresoCierre: String = "",
    errorCierre: String? = null,
    onAdministrarAyudantes: () -> Unit = {},
    onCorregirCierre: () -> Unit = {},
    onIngresar: (Tarea) -> Unit,
) {
    var error by remember { mutableStateOf("") }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp)
    ) {
        Text(
            tarea.codigo,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Violeta
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tarea.tipo,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = TextoGris,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(20.dp))

        Tarjeta {
            Text("Nombre del recinto", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoGris)
            Spacer(Modifier.height(2.dp))
            Text(tarea.nombreRecinto, color = TextoOscuro, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            HorizontalSeparador()
            Spacer(Modifier.height(12.dp))
            Text("Dirección", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoGris)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    tarea.direccion,
                    modifier = Modifier.weight(1f),
                    color = TextoOscuro,
                    fontSize = 15.sp
                )
                IconButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(tarea.direccion))
                        Toast.makeText(context, "Dirección copiada", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "Copiar dirección",
                        tint = Violeta
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalSeparador()
            Spacer(Modifier.height(12.dp))
            Text("Descripción de la tarea", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoGris)
            Spacer(Modifier.height(2.dp))
            Text(tarea.descripcion, color = TextoOscuro, fontSize = 14.sp)
        }

        if (tarea.estado == "En proceso") {
            val ayudantes = tarea.tecnicoAyudantesIds.map { id ->
                Repositorio.tecnicos.firstOrNull { it.id == id }
                    ?.let { "${it.nombre} ${it.apellido}" }
                    ?: "Técnico $id"
            }
            Spacer(Modifier.height(14.dp))
            Tarjeta {
                Text("Ayudantes de mantención", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextoGris)
                Spacer(Modifier.height(4.dp))
                Text(
                    ayudantes.joinToString("\n").ifBlank { "Sin ayudantes asignados" },
                    color = TextoOscuro,
                    fontSize = 14.sp
                )
                if (tarea.esCabecera(tecnicoId)) {
                    Spacer(Modifier.height(10.dp))
                    BtnSecundario(
                        texto = "Administrar ayudantes",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onAdministrarAyudantes
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        if (error.isNotEmpty()) {
            BannerError(error)
            Spacer(Modifier.height(12.dp))
        }

        BtnPrimario(
            texto = "Ir a la dirección",
            modifier = Modifier.fillMaxWidth(),
            icono = Icons.Filled.LocationOn,
            coloresFondo = listOf(AzulAccion, Color(0xFF0D47A1))
        ) {
            error = ""
            val uri = Uri.parse("geo:0,0?q=" + Uri.encode(tarea.direccion))
            try {
                context.startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_VIEW, uri),
                        "Abrir con"
                    )
                )
            } catch (_: ActivityNotFoundException) {
                error = "No se encontró una aplicación de mapas instalada."
            }
        }

        Spacer(Modifier.height(12.dp))

        if (tarea.sincronizacionPendiente && !cierrePendiente) {
            Text(
                "La sincronización está pendiente · esta tarea termina de sincronizarse cuando vuelva Internet.",
                color = TextoGris,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
        }

        if (!errorCierre.isNullOrBlank()) {
            BannerError("El servidor rechazó algunos informes:\n$errorCierre")
            Spacer(Modifier.height(8.dp))
            Text(
                "La tarea sigue abierta. Corrige los tableros indicados para volver a preparar y enviar el paquete.",
                color = TextoGris,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
            BtnPrimario(
                texto = "Corregir tableros",
                modifier = Modifier.fillMaxWidth(),
                coloresFondo = listOf(NaranjaAccion, Color(0xFFB45309)),
                onClick = onCorregirCierre
            )
        } else if (cierrePendiente) {
            Text(
                "El cierre está bloqueado para edición. La tarea se marcará finalizada cuando el servidor confirme la recepción completa.",
                color = TextoGris,
                fontSize = 13.sp
            )
            if (progresoCierre.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(progresoCierre, color = TextoGris, fontSize = 13.sp)
            }
        } else if (tarea.estado == "Finalizada" && !tarea.sincronizacionPendiente) {
            Text(
                "Tarea finalizada. El informe completo está disponible en el panel web del administrador.",
                color = TextoGris,
                fontSize = 13.sp
            )
        } else if (!tarea.esCabecera(tecnicoId)) {
            Text(
                "Puedes registrar tus propios tableros y consultar los de tus compañeros. Solo el técnico de cabecera puede iniciar o finalizar la tarea.",
                color = TextoGris,
                fontSize = 13.sp
            )
            if (tarea.estado == "En proceso") {
                Spacer(Modifier.height(12.dp))
                BtnPrimario(
                    texto = "Ver y registrar tableros",
                    modifier = Modifier.fillMaxWidth(),
                    icono = Icons.Filled.PlayArrow,
                    coloresFondo = listOf(VerdeAccion, Color(0xFF176B35)),
                    onClick = { onIngresar(tarea) }
                )
            }
        } else {
            BtnPrimario(
                texto = if (tarea.estado == "En proceso") "Retomar tarea" else "Ingresar a la tarea",
                modifier = Modifier.fillMaxWidth(),
                icono = Icons.Filled.PlayArrow,
                coloresFondo = listOf(VerdeAccion, Color(0xFF176B35))
            ) {
                onIngresar(tarea)
            }
        }
    }
}
