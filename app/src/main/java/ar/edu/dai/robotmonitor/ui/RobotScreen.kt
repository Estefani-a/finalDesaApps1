package ar.edu.dai.robotmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ar.edu.dai.robotmonitor.model.RequestState
import ar.edu.dai.robotmonitor.model.Robot
import ar.edu.dai.robotmonitor.model.Validacion
import ar.edu.dai.robotmonitor.model.validarSolicitud
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RobotScreen(
    state: RobotUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOnlyCriticalChange: (Boolean) -> Unit,
    onQueryOperator: () -> Unit,
    onRequestOperation: (String) -> Unit
) {
    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
                Text("DAI · Proyecto base", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Operador", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = onQueryOperator,
                            enabled = !state.operatorLoading) { Text("Consultar operador") }
                        if (state.operatorLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.operatorMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedTextField(value = state.search, onValueChange = onSearchChange,
                    label = { Text("Buscar por nombre o ID") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
            }
            item {
                FilterChip(selected = state.onlyCritical,
                    onClick = { onOnlyCriticalChange(!state.onlyCritical) },
                    label = { Text("Solo críticos") })
                Button(onClick = onRefresh, enabled = !state.refreshing,
                    modifier = Modifier.fillMaxWidth()) { Text("Actualizar") }
                if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.notice?.let {
                    Text("Aviso: $it", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            when (val fleet = state.fleet) {
                FleetState.Loading -> item {
                    Text("Cargando flota...", style = MaterialTheme.typography.bodyMedium)
                }
                FleetState.Error -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("No se pudo obtener la flota y no hay datos guardados.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onRefresh) { Text("Reintentar") }
                    }
                }
                is FleetState.Empty -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (fleet.refreshFailed) StaleWarning()
                        Text("No hay robots en la flota", style = MaterialTheme.typography.titleMedium)
                        LastUpdate(fleet.lastSuccessAt)
                    }
                }
                is FleetState.Content -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (fleet.refreshFailed) StaleWarning()
                            fleet.lastSuccessAt?.let { LastUpdate(it) }
                        }
                    }
                    item { Text("Robots: ${fleet.visibleRobots.size}", style = MaterialTheme.typography.titleMedium) }
                    if (fleet.visibleRobots.isEmpty()) item {
                        Text(
                            if (state.onlyCritical) "Ningún robot en condición crítica"
                            else "Ningún robot coincide con la búsqueda",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    items(fleet.visibleRobots, key = { it.id }) { robot ->
                        RobotCard(robot, state.now, state.requests[robot.id],
                            onOperation = { onRequestOperation(robot.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun StaleWarning() {
    Text("No se pudo actualizar. Se muestran los últimos datos guardados",
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun LastUpdate(epochMillis: Long) {
    val text = remember(epochMillis) {
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
    }
    Text("Última actualización exitosa: $text", style = MaterialTheme.typography.bodySmall)
}

@Composable
fun RobotCard(robot: Robot, now: Long, request: RequestState?, onOperation: () -> Unit) {
    val validation = validarSolicitud(robot, now, enCurso = request == RequestState.EnCurso)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(progress = { (robot.battery / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth())
            val seconds = ((now - robot.updatedAt) / 1000L).coerceAtLeast(0)
            Text("Antigüedad de telemetría: ${seconds}s", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onOperation, enabled = validation is Validacion.Permitida,
                modifier = Modifier.fillMaxWidth()) {
                Text("Solicitar operación")
            }
            if (validation is Validacion.Denegada && request != RequestState.EnCurso) {
                validation.motivos.forEach {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            request?.let {
                Text(requestMessage(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private fun requestMessage(state: RequestState): String = when (state) {
    RequestState.EnCurso -> "Solicitud en curso…"
    RequestState.Aceptada -> "Solicitud aceptada por el gateway. No confirma la ejecución física."
    is RequestState.Rechazada -> "Solicitud rechazada: ${state.detail}"
    RequestState.Desconocida ->
        "Resultado desconocido: no se recibió respuesta. Verificá el estado del robot antes de volver a solicitar."
}
