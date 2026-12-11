package ar.edu.dai.robotmonitor.model

data class Robot(
    val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long // Epoch milliseconds; instante de generación de la muestra.
) {
    /** Condición crítica: estado ERROR o batería estrictamente inferior al 20% (20% no es crítico). */
    val isCritical: Boolean
        get() = status == "ERROR" || battery < CRITICAL_BATTERY_THRESHOLD

    companion object {
        const val CRITICAL_BATTERY_THRESHOLD = 20
    }
}
