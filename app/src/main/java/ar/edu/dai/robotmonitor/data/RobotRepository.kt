package ar.edu.dai.robotmonitor.data

import ar.edu.dai.robotmonitor.local.RobotDao
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.model.OperatorInfo
import ar.edu.dai.robotmonitor.model.Robot
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Único punto de acceso a datos de la aplicación. */
class RobotRepository(private val client: ApiClient, private val dao: RobotDao) {

    /** Fuente de verdad: lo que hay en Room. */
    val robots: Flow<List<Robot>> = dao.observarTodos().map { list -> list.map { it.toModel() } }

    /** Instante de la última consulta exitosa; null si nunca hubo una. */
    val lastSuccessAt: Flow<Long?> = dao.observarSync().map { it?.lastSuccessAt }

    /**
     * GET /robots; si es exitoso reemplaza la flota completa en una transacción (una lista
     * vacía válida borra todo). Ante cualquier error no se toca Room.
     */
    suspend fun refresh(): RefreshResult = try {
        val fleet = client.api.obtenerRobots().map { it.toEntity() }
        dao.reemplazarTodos(fleet, System.currentTimeMillis())
        RefreshResult.Success
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        RefreshResult.Failure
    }

    suspend fun requestOperation(id: String): OperationResult = try {
        val reply = client.api.solicitarOperacion(id)
        if (reply.accepted) OperationResult.Accepted
        else OperationResult.Rejected(reply.detail)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        OperationResult.Failure
    }

    suspend fun fetchOperator(): OperatorResult = try {
        val public = client.operatorSource() == OperatorSource.PUBLIC
        val api = if (public) client.publicOperator else client.mockOperator
        val dto = api.consultarOperador()
        OperatorResult.Success(OperatorInfo(dto.name, dto.username), public)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        OperatorResult.Failure
    }

    private fun RobotDto.toEntity() = RobotEntity(id, name, sector, battery, status, updatedAt)
    private fun RobotEntity.toModel() = Robot(id, name, sector, battery, status, updatedAt)
}
