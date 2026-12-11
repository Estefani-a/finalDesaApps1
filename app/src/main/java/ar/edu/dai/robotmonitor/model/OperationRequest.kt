package ar.edu.dai.robotmonitor.model

/** Estado de la solicitud operativa de un robot (vive en el ViewModel, no se persiste). */
sealed interface RequestState {
    data object EnCurso : RequestState
    /** El gateway aceptó el pedido; no demuestra ejecución física. */
    data object Aceptada : RequestState
    /** Rechazo explícito del gateway. */
    data class Rechazada(val detail: String) : RequestState
    /** Falla de comunicación: se ignora si el pedido llegó o no. */
    data object Desconocida : RequestState
}

sealed interface Validacion {
    data object Permitida : Validacion
    data class Denegada(val motivos: List<String>) : Validacion
}

const val MAX_TELEMETRY_AGE_SECONDS = 30L
const val MIN_BATTERY_FOR_REQUEST = 20

/**
 * Única regla de validación de solicitudes. Se exige, a la vez: estado IDLE, batería >= 20%,
 * telemetría de no más de 30 s (now - updatedAt) y ninguna solicitud en curso para el robot.
 */
fun validarSolicitud(robot: Robot, now: Long, enCurso: Boolean): Validacion {
    val motivos = buildList {
        if (robot.status != "IDLE") add("Estado ${robot.status}: solo se permite IDLE")
        if (robot.battery < MIN_BATTERY_FOR_REQUEST)
            add("Batería ${robot.battery}% (mínimo $MIN_BATTERY_FOR_REQUEST%)")
        val ageMillis = now - robot.updatedAt
        if (ageMillis > MAX_TELEMETRY_AGE_SECONDS * 1000L)
            add("Telemetría de ${ageMillis / 1000L} s (máximo $MAX_TELEMETRY_AGE_SECONDS s)")
        if (enCurso) add("Solicitud en curso")
    }
    return if (motivos.isEmpty()) Validacion.Permitida else Validacion.Denegada(motivos)
}
