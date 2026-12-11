package ar.edu.dai.robotmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.edu.dai.robotmonitor.ui.RobotScreen
import ar.edu.dai.robotmonitor.ui.RobotViewModel
import ar.edu.dai.robotmonitor.ui.RobotViewModelFactory

class MainActivity : ComponentActivity() {
    private val viewModel: RobotViewModel by viewModels { RobotViewModelFactory(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF174C72))) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                RobotScreen(
                    state = state,
                    onRefresh = viewModel::refresh,
                    onSearchChange = viewModel::onSearchChange,
                    onOnlyCriticalChange = viewModel::onOnlyCriticalChange,
                    onQueryOperator = viewModel::queryOperator,
                    onRequestOperation = viewModel::requestOperation
                )
            }
        }
    }
}
