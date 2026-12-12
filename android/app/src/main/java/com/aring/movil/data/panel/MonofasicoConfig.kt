package com.aring.movil.data.panel

/**
 * Configuración EXCLUSIVA del tablero monofásico.
 * No debe utilizarse en el flujo trifásico.
 */
object MonofasicoConfig {

    const val TYPE = "MONOFASICO"

    val variables: List<VariableDef> = listOf(
        VariableDef("mono_corriente", "Corriente I", "Amp"),
        VariableDef("mono_vfn", "Voltaje F - N", "Volt"),
        VariableDef("mono_vnt", "Voltaje N - T", "Volt"),
        VariableDef("mono_termografia", "Termografía", "°C")
    )

    val checklist: List<ChecklistDef> = listOf(
        ChecklistDef("mono_c1", "Chasis del tablero"),
        ChecklistDef("mono_c2", "Estado de pomeles"),
        ChecklistDef("mono_c17", "Estado de chapas"),
        ChecklistDef("mono_c3", "Aterrizado de tapas y contratapas"),
        ChecklistDef("mono_c4", "Automático"),
        ChecklistDef("mono_c5", "Diferencial"),
        ChecklistDef("mono_c6", "Barra de distribución"),
        ChecklistDef("mono_c7", "Barra de tierra"),
        ChecklistDef("mono_c8", "Barra de servicio"),
        ChecklistDef("mono_c9", "Orden del conexionado"),
        ChecklistDef("mono_c10", "Conductores (estructura y temperatura)"),
        ChecklistDef("mono_c11", "Terminales y conexiones"),
        ChecklistDef("mono_c12", "Borneras"),
        ChecklistDef("mono_c13", "Bandejas eléctricas"),
        ChecklistDef("mono_c14", "Acrílicos protectores"),
        ChecklistDef("mono_c15", "Rotulado"),
        ChecklistDef("mono_c16", "Termografía")
    )
}
