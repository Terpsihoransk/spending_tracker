package spending.tracker.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import org.koin.androidx.compose.koinViewModel
import spending.tracker.android.presentation.components.SyncStatusBanner
import spending.tracker.android.presentation.components.SyncStatusViewModel
import spending.tracker.android.presentation.navigation.AppNavHost
import spending.tracker.android.presentation.navigation.BottomBar
import spending.tracker.android.presentation.theme.SpendingTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SpendingTrackerTheme {
                val navController = rememberNavController()
                val syncViewModel: SyncStatusViewModel = koinViewModel()
                val syncIndicator by syncViewModel.indicator.collectAsStateWithLifecycle()
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Scaffold(
                        bottomBar = { BottomBar(navController = navController) },
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            SyncStatusBanner(indicator = syncIndicator)
                            AppNavHost(
                                navController = navController,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}
