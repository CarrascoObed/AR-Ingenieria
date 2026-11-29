package com.aring.movil.ui.panel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch
import com.aring.movil.camera.CameraScreen
import com.aring.movil.camera.OpenCamera
import com.aring.movil.camera.PhotoBus
import com.aring.movil.data.TableroExistente
import com.aring.movil.data.panel.TableroDraftStore
import com.aring.movil.data.panel.MonofasicoState
import com.aring.movil.data.panel.TrifasicoState
import com.aring.movil.data.panel.TYPE_MONOFASICO
import com.aring.movil.data.panel.TYPE_TRIFASICO
import com.aring.movil.data.panel.newId
import com.aring.movil.ui.panel.monofasico.MonofasicoChecklistScreen
import com.aring.movil.ui.panel.monofasico.MonofasicoEvidenciasPreviasScreen
import com.aring.movil.ui.panel.monofasico.MonofasicoObservacionesScreen
import com.aring.movil.ui.panel.monofasico.MonofasicoRegistroScreen
import com.aring.movil.ui.panel.monofasico.MonofasicoVariablesScreen
import com.aring.movil.ui.panel.monofasico.MonofasicoViewModel
import com.aring.movil.ui.panel.trifasico.TrifasicoChecklistScreen
import com.aring.movil.ui.panel.trifasico.TrifasicoEvidenciasPreviasScreen
import com.aring.movil.ui.panel.trifasico.TrifasicoObservacionesScreen
import com.aring.movil.ui.panel.trifasico.TrifasicoRegistroScreen
import com.aring.movil.ui.panel.trifasico.TrifasicoVariablesScreen
import com.aring.movil.ui.panel.trifasico.TrifasicoViewModel
import com.aring.movil.ui.panel.common.PhaseScreen
import com.aring.movil.ui.panel.common.SectionSubtitle
import com.aring.movil.ui.panel.common.SectionTitle
import com.aring.movil.ui.theme.BordeSuave
import com.aring.movil.ui.theme.TextoGris
import com.aring.movil.ui.theme.Violeta

private sealed interface SubPantalla {
    data object Registro : SubPantalla
    data object EvidenciasPrevias : SubPantalla
    data object Variables : SubPantalla
    data object Checklist : SubPantalla
    data object Observaciones : SubPantalla
    data object GuardarCambios : SubPantalla
    data object Camara : SubPantalla
}

private val SubPantallaSaver = listSaver<SubPantalla, String>(
    save = { sub -> listOf(sub::class.simpleName ?: "Registro") },
    restore = { lista ->
        when (lista[0]) {
            "EvidenciasPrevias" -> SubPantalla.EvidenciasPrevias
            "Variables" -> SubPantalla.Variables
            "Checklist" -> SubPantalla.Checklist
            "EvidenciasPosteriores" -> SubPantalla.Observaciones
            "Observaciones" -> SubPantalla.Observaciones
            "GuardarCambios" -> SubPantalla.GuardarCambios
            "Camara" -> SubPantalla.Camara
            else -> SubPantalla.Registro
        }
    }
)

private fun cambiosMonofasico(actual: MonofasicoState, original: MonofasicoState): List<String> = buildList {
    if (actual.registration.descripcion != original.registration.descripcion) add("Descripción")
    if (actual.registration.ubicacion != original.registration.ubicacion) add("Ubicación")
    if (actual.registration.nivel != original.registration.nivel) add("Piso")
    if (actual.previousPhotos != original.previousPhotos) add("Evidencias fotográficas previas")
    if (actual.reaprietePhoto != original.reaprietePhoto) add("Foto de reapriete")
    if (actual.aseoPhoto != original.aseoPhoto) add("Foto de aseo")
    actual.measurements.forEach { measurement ->
        if (measurement != original.measurements.firstOrNull { it.variableId == measurement.variableId }) add(measurement.label)
    }
    actual.checklist.forEach { item ->
        val before = original.checklist.firstOrNull { it.itemId == item.itemId }
        if (item.status != before?.status || item.photoPaths != before?.photoPaths) add("Checklist: ${item.label}")
        if (item.observation != before?.observation) add("Observación: ${item.label}")
    }
    if (actual.observations != original.observations) add("Observaciones generales")
}

private fun cambiosTrifasico(actual: TrifasicoState, original: TrifasicoState): List<String> = buildList {
    if (actual.registration.descripcion != original.registration.descripcion) add("Descripción")
    if (actual.registration.ubicacion != original.registration.ubicacion) add("Ubicación")
    if (actual.registration.nivel != original.registration.nivel) add("Piso")
    if (actual.registration.tamanioTablero != original.registration.tamanioTablero) add("Tamaño de tablero")
    if (actual.previousPhotos != original.previousPhotos) add("Evidencias fotográficas previas")
    if (actual.reaprietePhoto != original.reaprietePhoto) add("Foto de reapriete")
    if (actual.aseoPhoto != original.aseoPhoto) add("Foto de aseo")
    if (actual.measurementEvidenceMode != original.measurementEvidenceMode || actual.measurementGroupModes != original.measurementGroupModes) add("Modo de evidencias de mediciones")
    actual.measurements.forEach { measurement ->
        if (measurement != original.measurements.firstOrNull { it.variableId == measurement.variableId }) add(measurement.label)
    }
    if (actual.measurementGroupPhotos != original.measurementGroupPhotos) add("Fotos comunes de mediciones")
    actual.checklist.forEach { item ->
        val before = original.checklist.firstOrNull { it.itemId == item.itemId }
        if (item.status != before?.status || item.photoPaths != before?.photoPaths) add("Checklist: ${item.label}")
        if (item.observation != before?.observation) add("Observación: ${item.label}")
    }
    if (actual.observations != original.observations) add("Observaciones generales")
}

@Composable
fun TableroFlujo(
    tipo: String,
    tareaId: Int,
    inspectionId: String = newId(),
    tareaFinalizada: Boolean = false,
    onFinalizado: () -> Unit,
    onVolver: () -> Unit
) {
    val trifasicoVm = remember(tareaId, inspectionId) { TrifasicoViewModel(tareaId, inspectionId) }
    val monofasicoVm = remember(tareaId, inspectionId) { MonofasicoViewModel(tareaId, inspectionId) }
    val eraTerminado = remember(tareaId, inspectionId, tipo) {
        if (tipo == TYPE_TRIFASICO) TableroDraftStore.cargarTrifasico(tareaId, inspectionId)?.finished == true
        else TableroDraftStore.cargarMonofasico(tareaId, inspectionId)?.finished == true
    }
    val trifasicoState by trifasicoVm.state.collectAsState()
    val monofasicoState by monofasicoVm.state.collectAsState()
    val trifasicoOriginal = remember(tareaId, inspectionId) {
        TableroDraftStore.cargarTrifasico(tareaId, inspectionId) ?: TrifasicoState(inspectionId = inspectionId)
    }
    val monofasicoOriginal = remember(tareaId, inspectionId) {
        TableroDraftStore.cargarMonofasico(tareaId, inspectionId) ?: MonofasicoState(inspectionId = inspectionId)
    }
    var guardando by remember { mutableStateOf(false) }
    var errorGuardado by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val nombresServidor = emptyList<TableroExistente>()
    var sub by rememberSaveable(stateSaver = SubPantallaSaver) {
        mutableStateOf<SubPantalla>(SubPantalla.Registro)
    }
    var fasePrevia by rememberSaveable { mutableIntStateOf(2) }

    val seleccionarEtapa: (Int) -> Unit = { step ->
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        sub = when (step) {
            1 -> SubPantalla.Registro
            2 -> SubPantalla.EvidenciasPrevias
            3 -> SubPantalla.Variables
            4 -> SubPantalla.Checklist
            5 -> SubPantalla.Observaciones
            else -> SubPantalla.GuardarCambios
        }
    }

    val openCamera: OpenCamera = { phase, category, referenceId, slotIndex, label ->
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        fasePrevia = phase
        PhotoBus.requestPhoto(phase, category, referenceId, slotIndex, label)
        sub = SubPantalla.Camara
    }

    fun volverDeCamara() {
        sub = when (fasePrevia) {
            2 -> SubPantalla.EvidenciasPrevias
            3 -> SubPantalla.Variables
            4 -> SubPantalla.Checklist
            else -> SubPantalla.Registro
        }
    }

    val faseActual: SubPantalla = when (sub) {
        SubPantalla.Camara -> when (fasePrevia) {
            2 -> SubPantalla.EvidenciasPrevias
            3 -> SubPantalla.Variables
            4 -> SubPantalla.Checklist
            else -> SubPantalla.Registro
        }
        else -> sub
    }

    Box(Modifier.fillMaxSize()) {
        when (faseActual) {
            SubPantalla.Camara -> Unit

            SubPantalla.Registro -> {
            if (tipo == TYPE_TRIFASICO) {
                TrifasicoRegistroScreen(
                    vm = trifasicoVm,
                    nombresServidor = nombresServidor,
                    onNext = { sub = SubPantalla.EvidenciasPrevias },
                    onBack = onVolver,
                    onStepSelected = seleccionarEtapa
                )
            } else {
                MonofasicoRegistroScreen(
                    vm = monofasicoVm,
                    nombresServidor = nombresServidor,
                    onNext = { sub = SubPantalla.EvidenciasPrevias },
                    onBack = onVolver,
                    onStepSelected = seleccionarEtapa
                )
            }
        }

        SubPantalla.EvidenciasPrevias -> {
            if (tipo == TYPE_TRIFASICO) {
                TrifasicoEvidenciasPreviasScreen(
                    vm = trifasicoVm,
                    onNext = { sub = SubPantalla.Variables },
                    onBack = onVolver,
                    openCamera = openCamera,
                    onStepSelected = seleccionarEtapa
                )
            } else {
                MonofasicoEvidenciasPreviasScreen(
                    vm = monofasicoVm,
                    onNext = { sub = SubPantalla.Variables },
                    onBack = onVolver,
                    openCamera = openCamera,
                    onStepSelected = seleccionarEtapa
                )
            }
        }

        SubPantalla.Variables -> {
            if (tipo == TYPE_TRIFASICO) {
                TrifasicoVariablesScreen(
                    vm = trifasicoVm,
                    onNext = { sub = SubPantalla.Checklist },
                    onBack = onVolver,
                    openCamera = openCamera,
                    onStepSelected = seleccionarEtapa
                )
            } else {
                MonofasicoVariablesScreen(
                    vm = monofasicoVm,
                    onNext = { sub = SubPantalla.Checklist },
                    onBack = onVolver,
                    openCamera = openCamera,
                    onStepSelected = seleccionarEtapa
                )
            }
        }

        SubPantalla.Checklist -> {
            if (tipo == TYPE_TRIFASICO) {
                TrifasicoChecklistScreen(
                    vm = trifasicoVm,
                    onNext = { sub = SubPantalla.Observaciones },
                    onBack = onVolver,
                    openCamera = openCamera,
                    onStepSelected = seleccionarEtapa
                )
            } else {
                MonofasicoChecklistScreen(
                    vm = monofasicoVm,
                    onNext = { sub = SubPantalla.Observaciones },
                    onBack = onVolver,
                    openCamera = openCamera,
                    onStepSelected = seleccionarEtapa
                )
            }
        }

        SubPantalla.Observaciones -> {
            if (tipo == TYPE_TRIFASICO) {
                TrifasicoObservacionesScreen(
                    vm = trifasicoVm,
                    onBack = onVolver,
                    onNext = { sub = SubPantalla.GuardarCambios },
                    onStepSelected = seleccionarEtapa
                )
            } else {
                MonofasicoObservacionesScreen(
                    vm = monofasicoVm,
                    onBack = onVolver,
                    onNext = { sub = SubPantalla.GuardarCambios },
                    onStepSelected = seleccionarEtapa
                )
            }
        }

        SubPantalla.GuardarCambios -> {
            val seccionesModificadas = if (tipo == TYPE_TRIFASICO) {
                cambiosTrifasico(trifasicoState, trifasicoOriginal)
            } else {
                cambiosMonofasico(monofasicoState, monofasicoOriginal)
            }
            GuardarCambiosScreen(
                titulo = if (eraTerminado) "Guardar cambios" else "Guardar tablero",
                descripcion = if (tipo == TYPE_TRIFASICO) trifasicoState.registration.descripcion else monofasicoState.registration.descripcion,
                ubicacion = if (tipo == TYPE_TRIFASICO) trifasicoState.registration.ubicacion else monofasicoState.registration.ubicacion,
                nivel = if (tipo == TYPE_TRIFASICO) trifasicoState.registration.nivel else monofasicoState.registration.nivel,
                seccionesModificadas = seccionesModificadas,
                guardando = guardando,
                error = errorGuardado,
                onBack = { sub = SubPantalla.Observaciones },
                onStepSelected = seleccionarEtapa
            ) {
                scope.launch {
                    val validacionPendiente = (1..4).asSequence()
                        .map { fase -> if (tipo == TYPE_TRIFASICO) trifasicoVm.validate(fase) else monofasicoVm.validate(fase) }
                        .firstOrNull { !it.valid }
                    if (validacionPendiente != null) {
                        errorGuardado = validacionPendiente.message ?: "Completa los datos obligatorios del tablero."
                        return@launch
                    }
                    guardando = true
                    errorGuardado = null
                    runCatching {
                        check(!tareaFinalizada) { "La tarea ya está finalizada y no admite cambios." }
                        if (tipo == TYPE_TRIFASICO) trifasicoVm.finalize() else monofasicoVm.finalize()
                        onFinalizado()
                    }.onFailure { e -> errorGuardado = e.message ?: "No se pudieron guardar los cambios." }
                    guardando = false
                }
            }
        }
        }

        if (sub == SubPantalla.Camara) {
            CameraScreen(onDone = { volverDeCamara() })
        }
    }
}

@Composable
private fun GuardarCambiosScreen(
    titulo: String,
    descripcion: String,
    ubicacion: String,
    nivel: String,
    seccionesModificadas: List<String>,
    guardando: Boolean,
    error: String?,
    onBack: () -> Unit,
    onStepSelected: (Int) -> Unit,
    onSave: () -> Unit
) {
    PhaseScreen(step = 6, onBack = onBack, onStepSelected = onStepSelected, topBarTitle = titulo, content = {
        SectionTitle(titulo)
        SectionSubtitle("Revisa los datos del tablero y guarda la versión actual.")
        Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(descripcion.ifBlank { "Tablero sin descripción" }, fontWeight = FontWeight.Bold, color = Violeta, fontSize = 18.sp)
                Text("Ubicación: ${ubicacion.ifBlank { "—" }}", modifier = Modifier.padding(top = 8.dp))
                Text("Nivel: ${nivel.ifBlank { "—" }}", modifier = Modifier.padding(top = 4.dp))
                if (seccionesModificadas.isNotEmpty()) {
                    Text("Secciones modificadas", modifier = Modifier.padding(top = 12.dp), fontWeight = FontWeight.SemiBold)
                    seccionesModificadas.forEach { seccion ->
                        Text("• $seccion", modifier = Modifier.padding(top = 4.dp), color = TextoGris)
                    }
                }
            }
        }
        Text(
            text = if (seccionesModificadas.isNotEmpty()) "Hay cambios pendientes por guardar." else "No hay cambios pendientes.",
            modifier = Modifier.padding(top = 16.dp), color = TextoGris
        )
        Text(
            "El tablero queda guardado en este teléfono. Al finalizar la tarea, se enviará junto con los demás informes; su orden se conserva.",
            modifier = Modifier.padding(top = 8.dp), color = TextoGris, fontSize = 13.sp
        )
        error?.let { Text(it, modifier = Modifier.padding(top = 12.dp), color = Color(0xFFB3261E)) }
        val puedeGuardar = seccionesModificadas.isNotEmpty() && !guardando
        Button(
            onClick = onSave,
            enabled = puedeGuardar,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .border(1.dp, if (puedeGuardar) Violeta else BordeSuave, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Violeta,
                contentColor = Color.White,
                disabledContainerColor = Color.White,
                disabledContentColor = TextoGris
            )
        ) {
            Text(if (guardando) "Guardando…" else titulo, fontWeight = FontWeight.SemiBold)
        }
    }, onNext = onSave, nextEnabled = seccionesModificadas.isNotEmpty() && !guardando, nextLoading = guardando)
}
