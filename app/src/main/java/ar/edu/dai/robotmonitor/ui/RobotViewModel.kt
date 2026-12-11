package ar.edu.dai.robotmonitor.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.data.OperationResult
import ar.edu.dai.robotmonitor.data.OperatorResult
import ar.edu.dai.robotmonitor.data.RefreshResult
import ar.edu.dai.robotmonitor.data.RobotRepository
import ar.edu.dai.robotmonitor.model.RequestState
import ar.edu.dai.robotmonitor.model.Robot
import ar.edu.dai.robotmonitor.model.Validacion
import ar.edu.dai.robotmonitor.model.validarSolicitud
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RobotViewModel(
    private val repository: RobotRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {
    private enum class SyncStatus { IDLE, RUNNING, FAILED }

    /** Estado propio de la pantalla (no proviene de Room). */
    private data class Local(
        val search: String = "",
        val notice: String? = null,
        val operatorLoading: Boolean = false,
        val operatorMessage: String = "Sin consulta"
    )

    private val syncStatus = MutableStateFlow(SyncStatus.IDLE)
    private val local = MutableStateFlow(Local())

    // Estado de solicitud por robot. Se lee y se escribe solo en Main, sin suspender entre
    // la verificación y la marca EnCurso, por lo que dos toques rápidos generan un único POST.
    private val requests = MutableStateFlow<Map<String, RequestState>>(emptyMap())

    // Filtro "Solo críticos": en SavedStateHandle, sobrevive a rotación y a muerte del proceso.
    private val onlyCritical: StateFlow<Boolean> = savedState.getStateFlow(KEY_ONLY_CRITICAL, false)

    // Flota actual de Room (null hasta la primera emisión). Se usa también para re-validar.
    private val robots: StateFlow<List<Robot>?> =
        repository.robots.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Reloj: emite cada segundo mientras haya recolectores del estado.
    private val clock: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }

    private val fleetUi: Flow<RobotUiState> = combine(
        robots.filterNotNull(), repository.lastSuccessAt, syncStatus, local, onlyCritical
    ) { fleet, lastSuccessAt, status, l, critical ->
        RobotUiState(
            fleet = fleetState(fleet, lastSuccessAt, status, l.search, critical),
            search = l.search,
            onlyCritical = critical,
            notice = l.notice,
            operatorLoading = l.operatorLoading,
            operatorMessage = l.operatorMessage
        )
    }

    val uiState: StateFlow<RobotUiState> = combine(fleetUi, requests, clock) { ui, reqs, now ->
        ui.copy(requests = reqs, now = now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RobotUiState())

    private var refreshJob: Job? = null
    private var operatorJob: Job? = null

    init {
        refresh() // Carga inicial única: el ViewModel sobrevive a recomposiciones y rotaciones.
    }

    fun refresh() {
        if (refreshJob?.isActive == true) return
        syncStatus.value = SyncStatus.RUNNING
        refreshJob = viewModelScope.launch {
            syncStatus.value = when (repository.refresh()) {
                RefreshResult.Success -> SyncStatus.IDLE
                RefreshResult.Failure -> SyncStatus.FAILED
            }
        }
    }

    fun onOnlyCriticalChange(enabled: Boolean) {
        savedState[KEY_ONLY_CRITICAL] = enabled
    }

    fun onSearchChange(text: String) {
        local.update { it.copy(search = text) }
    }

    fun queryOperator() {
        if (operatorJob?.isActive == true) return
        local.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador...") }
        operatorJob = viewModelScope.launch {
            val text = when (val r = repository.fetchOperator()) {
                is OperatorResult.Success -> {
                    val origin = if (r.publicSource) "HTTPS público" else "Mock local"
                    "$origin: ${r.info.name} (${r.info.username})"
                }
                OperatorResult.Failure -> "No se pudo consultar el operador."
            }
            local.update { it.copy(operatorLoading = false, operatorMessage = text) }
        }
    }

    /**
     * Solo la acción explícita del operador inicia un POST: nunca se reenvía nada al rotar,
     * reiniciar, refrescar ni al recuperar la comunicación.
     */
    fun requestOperation(id: String) {
        val robot = robots.value?.firstOrNull { it.id == id }
        if (robot == null) {
            local.update { it.copy(notice = "$id: robot no encontrado") }
            return
        }
        val enCurso = requests.value[id] == RequestState.EnCurso
        when (val v = validarSolicitud(robot, System.currentTimeMillis(), enCurso)) {
            is Validacion.Denegada -> {
                local.update { it.copy(notice = "$id: ${v.motivos.joinToString("; ")}") }
                return
            }
            Validacion.Permitida -> Unit
        }
        // Marca sincrónica (Main) antes de lanzar la corrutina.
        requests.update { it + (id to RequestState.EnCurso) }
        local.update { it.copy(notice = null) }
        viewModelScope.launch {
            val state = when (val r = repository.requestOperation(id)) {
                OperationResult.Accepted -> RequestState.Aceptada
                is OperationResult.Rejected -> RequestState.Rechazada(r.detail)
                OperationResult.Failure -> RequestState.Desconocida
            }
            requests.update { it + (id to state) }
        }
    }

    private fun fleetState(
        robots: List<Robot>, lastSuccessAt: Long?, status: SyncStatus, search: String,
        onlyCritical: Boolean
    ): FleetState {
        val refreshing = status == SyncStatus.RUNNING
        val failed = status == SyncStatus.FAILED
        return when {
            robots.isNotEmpty() -> FleetState.Content(
                robots, visible(robots, search, onlyCritical), lastSuccessAt, refreshing, failed
            )
            lastSuccessAt != null -> FleetState.Empty(lastSuccessAt, refreshing, failed)
            failed -> FleetState.Error
            else -> FleetState.Loading
        }
    }

    private fun visible(robots: List<Robot>, search: String, onlyCritical: Boolean) = robots.filter {
        (!onlyCritical || it.isCritical) &&
        (it.name.contains(search, ignoreCase = true) || it.id.contains(search, ignoreCase = true))
    }

    private companion object {
        const val KEY_ONLY_CRITICAL = "soloCriticos"
    }
}
