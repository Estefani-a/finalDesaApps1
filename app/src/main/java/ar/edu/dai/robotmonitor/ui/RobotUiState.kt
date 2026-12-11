package ar.edu.dai.robotmonitor.ui

import ar.edu.dai.robotmonitor.model.RequestState
import ar.edu.dai.robotmonitor.model.Robot

/** Estado tipado de la flota, derivado de Room, los metadatos de sincronización y la consulta. */
sealed interface FleetState {
    /** 1. Sin datos guardados ni éxito previo, con consulta en curso (o aún sin resultado). */
    data object Loading : FleetState

    /** 2. Flota vacía confirmada: hubo un éxito y no hay robots. */
    data class Empty(
        val lastSuccessAt: Long,
        val refreshing: Boolean,
        val refreshFailed: Boolean
    ) : FleetState

    /** 3. Error sin datos: nunca hubo éxito y la consulta falló. */
    data object Error : FleetState

    /** Datos disponibles; [refreshFailed] = caso 4 (error con datos almacenados). */
    data class Content(
        val robots: List<Robot>,
        val visibleRobots: List<Robot>,
        val lastSuccessAt: Long?,
        val refreshing: Boolean,
        val refreshFailed: Boolean
    ) : FleetState
}

data class RobotUiState(
    val fleet: FleetState = FleetState.Loading,
    val search: String = "",
    val onlyCritical: Boolean = false,
    /** Estado de solicitud por ID de robot. */
    val requests: Map<String, RequestState> = emptyMap(),
    /** Aviso cuando una solicitud fue bloqueada por la validación. */
    val notice: String? = null,
    /** Reloj del ViewModel (epoch ms), actualizado cada segundo mientras hay recolectores. */
    val now: Long = 0L,
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
) {
    val refreshing: Boolean
        get() = when (fleet) {
            FleetState.Loading -> true
            FleetState.Error -> false
            is FleetState.Empty -> fleet.refreshing
            is FleetState.Content -> fleet.refreshing
        }
}
