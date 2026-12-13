package com.aring.movil.ui.panel.trifasico

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.delay
import com.aring.movil.camera.OpenCamera
import com.aring.movil.camera.PhotoBus
import com.aring.movil.data.panel.ChecklistCommentSuggestions
import com.aring.movil.data.panel.TrifasicoChecklistSuggestions
import com.aring.movil.data.panel.MeasurementEvidenceMode
import com.aring.movil.data.panel.TrifasicoMeasurementGroups
import com.aring.movil.data.panel.TableroDraftStore
import com.aring.movil.ui.panel.common.ChecklistCard
import com.aring.movil.ui.panel.common.ChecklistObservationsSection
import com.aring.movil.ui.panel.common.CollectPhotoResult
import com.aring.movil.ui.panel.common.ErrorBanner
import com.aring.movil.ui.panel.common.FormTextField
import com.aring.movil.ui.panel.common.MeasurementCard
import com.aring.movil.ui.panel.common.ObservacionesSection
import com.aring.movil.ui.panel.common.PhaseScreen
import com.aring.movil.ui.panel.common.PhotoSlotCard
import com.aring.movil.ui.panel.common.PhotoViewerDialog
import com.aring.movil.ui.panel.common.PrimaryButton
import com.aring.movil.ui.panel.common.SectionSubtitle
import com.aring.movil.ui.panel.common.SectionTitle
import com.aring.movil.ui.panel.common.Spacing12
import com.aring.movil.ui.panel.common.Spacing16
import com.aring.movil.ui.panel.common.Spacing8
import com.aring.movil.ui.panel.common.TamanioTableroField
import com.aring.movil.ui.theme.AzulAccion
import com.aring.movil.ui.theme.NaranjaAccion
import com.aring.movil.ui.theme.GrisAccion

@Composable
fun TrifasicoRegistroScreen(
    vm: TrifasicoViewModel,
    nombresServidor: List<com.aring.movil.data.TableroExistente> = emptyList(),
    onNext: () -> Unit,
    onBack: () -> Unit,
    onStepSelected: (Int) -> Unit = {}
) {
    val state by vm.state.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    var nombreDuplicadoDetectado by remember { mutableStateOf("") }
    var nombreDuplicadoConfirmado by remember { mutableStateOf("") }
    val descripcionFocusRequester = remember { FocusRequester() }
    fun normalizarNombre(value: String) = value.trim().replace("\\s+".toRegex(), " ").lowercase(Locale.ROOT)
    fun verificarNombreDuplicado(): Boolean {
        val nombre = state.registration.descripcion
        val existeEnServidor = nombresServidor.any {
            it.clientOperationId != state.inspectionId && TableroDraftStore.nombresIguales(it.descripcion, nombre)
        }
        return vm.descripcionDuplicada() || existeEnServidor
    }
    fun advertirSiDuplicado() {
        val nombre = state.registration.descripcion
        if (nombre.isNotBlank() && normalizarNombre(nombre) != nombreDuplicadoConfirmado && verificarNombreDuplicado()) {
            nombreDuplicadoDetectado = nombre.trim()
        }
    }
    fun avanzar() {
        val result = vm.validate(1)
        if (!result.valid) {
            error = result.message
        } else if (normalizarNombre(state.registration.descripcion) != nombreDuplicadoConfirmado && verificarNombreDuplicado()) {
            nombreDuplicadoDetectado = state.registration.descripcion.trim()
        } else {
            onNext()
        }
    }

    PhaseScreen(
        step = 1,
        onBack = onBack,
        onStepSelected = onStepSelected,
        topBarTitle = "Registro",
        content = {
            SectionTitle("Registro de mantenimiento preventivo")
            Spacing16()
            FormTextField("Descripción", state.registration.descripcion, modifier = Modifier.focusRequester(descripcionFocusRequester)) {
                error = null
                vm.setDescripcion(it)
            }
            Spacing12()
            FormTextField(
                "Ubicación",
                state.registration.ubicacion,
                sugerencias = ChecklistCommentSuggestions.ubicaciones,
                onFocusChange = { focused -> if (focused) advertirSiDuplicado() }
            ) { vm.setUbicacion(it) }
            Spacing12()
            FormTextField("Piso", state.registration.nivel, keyboardType = KeyboardType.Number) { vm.setNivel(it) }
            Spacing12()
            TamanioTableroField(
                value = state.registration.tamanioTablero,
                onValueChange = { vm.setTamanioTablero(it) }
            )
            Spacing16()
            ErrorBanner(error)
        },
        onNext = { avanzar() }
    )
    if (nombreDuplicadoDetectado.isNotBlank()) {
        AlertDialog(
            onDismissRequest = {
                nombreDuplicadoDetectado = ""
                descripcionFocusRequester.requestFocus()
            },
            title = { Text("Nombre de tablero ya existe") },
            text = { Text("Ya hay un tablero llamado «$nombreDuplicadoDetectado» en esta tarea. ¿Deseas continuar de todos modos?") },
            confirmButton = {
                Button(onClick = {
                    nombreDuplicadoConfirmado = normalizarNombre(nombreDuplicadoDetectado)
                    vm.marcarDuplicado(nombreDuplicadoDetectado)
                    nombreDuplicadoDetectado = ""
                }, colors = ButtonDefaults.buttonColors(containerColor = NaranjaAccion)) {
                    Text("Continuar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    nombreDuplicadoDetectado = ""
                    descripcionFocusRequester.requestFocus()
                }) { Text("Cambiar nombre", color = GrisAccion) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrifasicoEvidenciasPreviasScreen(
    vm: TrifasicoViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit,
    openCamera: OpenCamera,
    onStepSelected: (Int) -> Unit = {}
) {
    val state by vm.state.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    var viewPhotoPath by remember { mutableStateOf<String?>(null) }
    val agregarFotoRequester = remember { BringIntoViewRequester() }
    val fotosTomadas = state.previousPhotos.count { it.path != null }

    LaunchedEffect(fotosTomadas) {
        if (fotosTomadas > 0) {
            delay(120)
            agregarFotoRequester.bringIntoView()
        }
    }

    CollectPhotoResult { res ->
        if (res.request.category == PhotoBus.CATEGORY_PREVIOUS) {
            vm.setPreviousPhoto(res.request.slotIndex, res.filePath)
        }
    }

    PhaseScreen(
        step = 2,
        onBack = onBack,
        onStepSelected = onStepSelected,
        topBarTitle = "Evidencias previas",
        content = {
            SectionTitle("Evidencias previas")
            SectionSubtitle("Capture una foto del estado inicial del tablero. Puede agregar todas las evidencias adicionales que necesite.")
            Spacing16()
            state.previousPhotos.forEach { slot ->
                PhotoSlotCard(
                    title = "Evidencia previa ${slot.index}",
                    subtitle = if (slot.index == 1) "Foto base obligatoria" else "Foto adicional",
                    path = slot.path,
                    onTakePhoto = {
                        openCamera(2, PhotoBus.CATEGORY_PREVIOUS, null, slot.index, "Evidencia previa ${slot.index}")
                    },
                    onViewPhoto = { slot.path?.let { viewPhotoPath = it } },
                    onRetakePhoto = {
                        openCamera(2, PhotoBus.CATEGORY_PREVIOUS, null, slot.index, "Evidencia previa ${slot.index}")
                    },
                    onPhotoEdited = { nuevaRuta ->
                        vm.setPreviousPhoto(slot.index, nuevaRuta)
                    },
                    onPhotoDeleted = { vm.setPreviousPhoto(slot.index, null) }
                )
                Spacing12()
            }
            PrimaryButton("Agregar foto", modifier = Modifier.bringIntoViewRequester(agregarFotoRequester), containerColor = AzulAccion) {
                val nextIndex = (state.previousPhotos.maxOfOrNull { it.index } ?: 0) + 1
                openCamera(2, PhotoBus.CATEGORY_PREVIOUS, null, nextIndex, "Evidencia previa $nextIndex")
            }
            Spacing12()
            ErrorBanner(error)
        },
        onNext = {
            val result = vm.validate(2)
            if (result.valid) onNext() else error = result.message
        }
    )

    viewPhotoPath?.let { PhotoViewerDialog(path = it, onDismiss = { viewPhotoPath = null }) }
}

@Composable
fun TrifasicoVariablesScreen(
    vm: TrifasicoViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit,
    openCamera: OpenCamera,
    onStepSelected: (Int) -> Unit = {}
) {
    val state by vm.state.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    var viewPhotoPath by remember { mutableStateOf<String?>(null) }
    val focusers = remember(state.measurements.map { it.variableId }) {
        state.measurements.associate { it.variableId to FocusRequester() }
    }
    var ultimaFotoReapriete by remember { mutableStateOf(state.reaprietePhoto) }

    LaunchedEffect(state.reaprietePhoto) {
        val fotoNueva = state.reaprietePhoto != null && state.reaprietePhoto != ultimaFotoReapriete
        ultimaFotoReapriete = state.reaprietePhoto
        if (fotoNueva && state.aseoPhoto == null) {
            kotlinx.coroutines.delay(180)
            openCamera(3, PhotoBus.CATEGORY_ASEO, null, -1, "Aseo")
        }
    }

    fun avanzarDesdeMedicion(index: Int) {
        val siguiente = state.measurements.getOrNull(index + 1)
        if (siguiente == null) {
            if (state.reaprietePhoto == null) {
                openCamera(3, PhotoBus.CATEGORY_REAPRIETE, null, -1, "Reapriete")
            } else if (state.aseoPhoto == null) {
                openCamera(3, PhotoBus.CATEGORY_ASEO, null, -1, "Aseo")
            }
            return
        }
        val siguienteGrupo = TrifasicoMeasurementGroups.groupFor(siguiente.variableId)
        val modoSiguiente = siguienteGrupo?.let {
            state.measurementGroupModes[it.id] ?: state.measurementEvidenceMode
        } ?: MeasurementEvidenceMode.INDIVIDUAL
        if (siguienteGrupo != null && modoSiguiente == MeasurementEvidenceMode.GRUPAL) {
            if (state.measurementGroupPhotos[siguienteGrupo.id] == null) {
                openCamera(3, PhotoBus.CATEGORY_MEASUREMENT_GROUP, siguienteGrupo.id, -1, siguienteGrupo.title)
            } else {
                focusers[siguiente.variableId]?.requestFocus()
            }
        } else if (siguiente.photoPath == null) {
            openCamera(3, PhotoBus.CATEGORY_MEASUREMENT, siguiente.variableId, -1, siguiente.label)
        } else {
            focusers[siguiente.variableId]?.requestFocus()
        }
    }

    CollectPhotoResult { res ->
        when (res.request.category) {
            PhotoBus.CATEGORY_MEASUREMENT ->
                res.request.referenceId?.let { vm.setMeasurementPhoto(it, res.filePath) }
            PhotoBus.CATEGORY_MEASUREMENT_GROUP ->
                res.request.referenceId?.let { vm.setMeasurementGroupPhoto(it, res.filePath) }
            PhotoBus.CATEGORY_REAPRIETE -> vm.setReaprietePhoto(res.filePath)
            PhotoBus.CATEGORY_ASEO -> vm.setAseoPhoto(res.filePath)
        }
    }

    PhaseScreen(
        step = 3,
        onBack = onBack,
        onStepSelected = onStepSelected,
        topBarTitle = "Variables a medir",
        content = {
            SectionTitle("Variables a medir")
            SectionSubtitle("Elija una modalidad para corrientes y voltajes. La selección de corrientes se aplica inicialmente a los demás grupos; puede personalizar cada grupo.")
            Spacing16()
            TrifasicoMeasurementGroups.all.forEachIndexed { groupIndex, group ->
                val groupMode = state.measurementGroupModes[group.id] ?: state.measurementEvidenceMode
                SectionSubtitle(group.title)
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = groupMode == MeasurementEvidenceMode.GRUPAL,
                        onClick = {
                            if (groupIndex == 0) vm.setMeasurementEvidenceMode(MeasurementEvidenceMode.GRUPAL)
                            else vm.setMeasurementGroupMode(group.id, MeasurementEvidenceMode.GRUPAL)
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("Una foto para 3 medidas") }
                    )
                    FilterChip(
                        selected = groupMode == MeasurementEvidenceMode.INDIVIDUAL,
                        onClick = {
                            if (groupIndex == 0) vm.setMeasurementEvidenceMode(MeasurementEvidenceMode.INDIVIDUAL)
                            else vm.setMeasurementGroupMode(group.id, MeasurementEvidenceMode.INDIVIDUAL)
                        },
                        modifier = Modifier.weight(1f),
                        label = { Text("Una foto por medida") }
                    )
                }
                if (groupMode == MeasurementEvidenceMode.GRUPAL) {
                    val groupPhoto = state.measurementGroupPhotos[group.id]
                    val tomarFotoGrupo = {
                        error = null
                        openCamera(3, PhotoBus.CATEGORY_MEASUREMENT_GROUP, group.id, -1, group.title)
                    }
                    PhotoSlotCard(
                        title = group.title,
                        subtitle = "Una evidencia para los tres valores",
                        path = groupPhoto,
                        onTakePhoto = tomarFotoGrupo,
                        onViewPhoto = { groupPhoto?.let { viewPhotoPath = it } },
                        onRetakePhoto = tomarFotoGrupo,
                        onPhotoEdited = { vm.setMeasurementGroupPhoto(group.id, it) },
                        onPhotoDeleted = { vm.setMeasurementGroupPhoto(group.id, null) }
                    )
                }
                val medicionesGrupo = state.measurements.filter { it.variableId in group.measurementIds }
                medicionesGrupo.forEach { measurement ->
                    val usaFotoDeGrupo = groupMode == MeasurementEvidenceMode.GRUPAL
                    MeasurementCard(
                        label = measurement.label,
                        unit = measurement.unit,
                        unitOptions = if (measurement.variableId.startsWith("tri_corriente")) listOf("Amp", "mA") else emptyList(),
                        onUnitChange = { vm.setMeasurementUnit(measurement.variableId, it) },
                        value = measurement.value,
                        onValueChange = { vm.setMeasurementValue(measurement.variableId, it) },
                        photoPath = measurement.photoPath,
                        onTakePhoto = {
                            error = null
                            openCamera(3, PhotoBus.CATEGORY_MEASUREMENT, measurement.variableId, -1, measurement.label)
                        },
                        onViewPhoto = { measurement.photoPath?.let { viewPhotoPath = it } },
                        onRetakePhoto = {
                            error = null
                            openCamera(3, PhotoBus.CATEGORY_MEASUREMENT, measurement.variableId, -1, measurement.label)
                        },
                        onPhotoEdited = { nuevaRuta -> vm.setMeasurementPhoto(measurement.variableId, nuevaRuta) },
                        onPhotoDeleted = { vm.setMeasurementPhoto(measurement.variableId, null) },
                        showPhoto = !usaFotoDeGrupo,
                        photoFocusKey = if (usaFotoDeGrupo) {
                            if (measurement == medicionesGrupo.firstOrNull()) state.measurementGroupPhotos[group.id] else null
                        } else measurement.photoPath,
                        valueFocusRequester = focusers[measurement.variableId],
                        onValueNext = { avanzarDesdeMedicion(state.measurements.indexOfFirst { it.variableId == measurement.variableId }) }
                    )
                    Spacing12()
                }
            }
            state.measurements
                .filter { TrifasicoMeasurementGroups.groupFor(it.variableId) == null }
                .forEach { measurement ->
                    MeasurementCard(
                        label = measurement.label,
                        unit = measurement.unit,
                        unitOptions = if (measurement.variableId.startsWith("tri_corriente")) listOf("Amp", "mA") else emptyList(),
                        onUnitChange = { vm.setMeasurementUnit(measurement.variableId, it) },
                        value = measurement.value,
                        onValueChange = { vm.setMeasurementValue(measurement.variableId, it) },
                        photoPath = measurement.photoPath,
                        onTakePhoto = {
                            error = null
                            openCamera(3, PhotoBus.CATEGORY_MEASUREMENT, measurement.variableId, -1, measurement.label)
                        },
                        onViewPhoto = { measurement.photoPath?.let { viewPhotoPath = it } },
                        onRetakePhoto = {
                            error = null
                            openCamera(3, PhotoBus.CATEGORY_MEASUREMENT, measurement.variableId, -1, measurement.label)
                        },
                        onPhotoEdited = { vm.setMeasurementPhoto(measurement.variableId, it) },
                        onPhotoDeleted = { vm.setMeasurementPhoto(measurement.variableId, null) },
                        valueFocusRequester = focusers[measurement.variableId],
                        onValueNext = { avanzarDesdeMedicion(state.measurements.indexOfFirst { it.variableId == measurement.variableId }) }
                    )
                    Spacing12()
                }
            Spacing8()
            PhotoSlotCard(
                title = "Reapriete",
                subtitle = "Obligatoria",
                path = state.reaprietePhoto,
                onTakePhoto = {
                    error = null
                    openCamera(3, PhotoBus.CATEGORY_REAPRIETE, null, -1, "Reapriete")
                },
                onViewPhoto = { state.reaprietePhoto?.let { viewPhotoPath = it } },
                onRetakePhoto = {
                    error = null
                    openCamera(3, PhotoBus.CATEGORY_REAPRIETE, null, -1, "Reapriete")
                },
                onPhotoEdited = { vm.setReaprietePhoto(it) },
                onPhotoDeleted = { vm.setReaprietePhoto(null) }
            )
            Spacing12()
            PhotoSlotCard(
                title = "Aseo",
                subtitle = "Obligatoria",
                path = state.aseoPhoto,
                onTakePhoto = {
                    error = null
                    openCamera(3, PhotoBus.CATEGORY_ASEO, null, -1, "Aseo")
                },
                onViewPhoto = { state.aseoPhoto?.let { viewPhotoPath = it } },
                onRetakePhoto = {
                    error = null
                    openCamera(3, PhotoBus.CATEGORY_ASEO, null, -1, "Aseo")
                },
                onPhotoEdited = { vm.setAseoPhoto(it) },
                onPhotoDeleted = { vm.setAseoPhoto(null) }
            )
            Spacing16()
            ErrorBanner(error)
        },
        onNext = {
            val result = vm.validate(3)
            if (result.valid) onNext() else error = result.message
        }
    )

    viewPhotoPath?.let { PhotoViewerDialog(path = it, onDismiss = { viewPhotoPath = null }) }
}

@Composable
fun TrifasicoChecklistScreen(
    vm: TrifasicoViewModel,
    onNext: () -> Unit,
    onBack: () -> Unit,
    openCamera: OpenCamera,
    onStepSelected: (Int) -> Unit = {}
) {
    val state by vm.state.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    var viewPhotoPath by remember { mutableStateOf<String?>(null) }
    var fotoChecklistEnEdicion by remember { mutableStateOf<Pair<String, Int>?>(null) }

    CollectPhotoResult { res ->
        if (res.request.category == PhotoBus.CATEGORY_CHECKLIST) {
            res.request.referenceId?.let { itemId ->
                val indice = fotoChecklistEnEdicion
                    ?.takeIf { it.first == itemId }
                    ?.second
                if (indice == null) vm.addChecklistPhoto(itemId, res.filePath)
                else vm.replaceChecklistPhoto(itemId, indice, res.filePath)
                fotoChecklistEnEdicion = null
            }
        }
    }

    PhaseScreen(
        step = 4,
        onBack = onBack,
        onStepSelected = onStepSelected,
        topBarTitle = "Checklist",
        content = {
            SectionTitle("Checklist de inspección")
            SectionSubtitle("Marque el estado de cada elemento. Los elementos C/R requieren fotografía.")
            Spacing16()
            state.checklist.forEach { item ->
                ChecklistCard(
                    label = item.label,
                    status = item.status,
                    onStatusSelected = { vm.setChecklistStatus(item.itemId, it) },
                    observation = item.observation,
                    onObservationChange = { vm.setChecklistObservation(item.itemId, it) },
                    photoPath = item.photoPath,
                    photoPaths = item.photoPaths,
                    onTakePhoto = {
                        fotoChecklistEnEdicion = null
                        openCamera(4, PhotoBus.CATEGORY_CHECKLIST, item.itemId, -1, item.label)
                    },
                    onViewPhoto = { item.photoPath?.let { viewPhotoPath = it } },
                    onViewPhotoAt = { index -> item.photoPaths.getOrNull(index)?.let { viewPhotoPath = it } },
                    onRetakePhoto = {
                        fotoChecklistEnEdicion = if (item.photoPaths.isNotEmpty()) item.itemId to 0 else null
                        openCamera(4, PhotoBus.CATEGORY_CHECKLIST, item.itemId, -1, item.label)
                    },
                    onRetakePhotoAt = { index ->
                        fotoChecklistEnEdicion = item.itemId to index
                        openCamera(4, PhotoBus.CATEGORY_CHECKLIST, item.itemId, -1, item.label)
                    },
                    onPhotoEdited = { nuevaRuta ->
                        vm.setChecklistPhoto(item.itemId, nuevaRuta)
                    },
                    onPhotoDeleted = { vm.setChecklistPhoto(item.itemId, null) },
                    onPhotoEditedAt = { index, nuevaRuta -> vm.replaceChecklistPhoto(item.itemId, index, nuevaRuta) },
                    onPhotoDeletedAt = { index -> vm.removeChecklistPhoto(item.itemId, index) },
                    sugerenciasObservacion = TrifasicoChecklistSuggestions.paraItem(item.itemId)
                )
                Spacing12()
            }
            ErrorBanner(error)
        },
        onNext = {
            val result = vm.validate(4)
            if (result.valid) onNext() else error = result.message
        }
    )

    viewPhotoPath?.let { PhotoViewerDialog(path = it, onDismiss = { viewPhotoPath = null }) }
}

@Composable
fun TrifasicoObservacionesScreen(
    vm: TrifasicoViewModel,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onStepSelected: (Int) -> Unit = {}
) {
    val state by vm.state.collectAsState()

    PhaseScreen(
        step = 5,
        onBack = onBack,
        onStepSelected = onStepSelected,
        topBarTitle = "Observaciones",
        content = {
            SectionTitle("Observaciones")
            SectionSubtitle("Agregue cualquier observación sobre el mantenimiento realizado.")
            Spacing16()
            ObservacionesSection(
                observaciones = state.observations,
                onValueChange = { index, value -> vm.setObservation(index, value) },
                onAdd = { vm.addObservation() },
                onRemove = { vm.removeObservation(it) },
                sugerencias = ChecklistCommentSuggestions.observacionesGenerales
            )
            Spacing16()
            ChecklistObservationsSection(
                state.checklist.filter { it.status == com.aring.movil.data.panel.ChecklistStatus.CR && it.observation.isNotBlank() }
                    .map { it.label to it.observation }
            )
        },
        onNext = onNext
    )
}
