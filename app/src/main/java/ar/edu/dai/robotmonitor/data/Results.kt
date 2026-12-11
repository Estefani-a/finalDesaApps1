package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.model.OperatorInfo

/** Resultado de sincronizar con el servidor. Los datos se leen de Room, no de este resultado. */
sealed interface RefreshResult {
    data object Success : RefreshResult
    data object Failure : RefreshResult
}

sealed interface OperationResult {
    data object Accepted : OperationResult
    data class Rejected(val detail: String) : OperationResult
    /** Falla de comunicación: el resultado real es desconocido. */
    data object Failure : OperationResult
}

sealed interface OperatorResult {
    data class Success(val info: OperatorInfo, val publicSource: Boolean) : OperatorResult
    data object Failure : OperatorResult
}
