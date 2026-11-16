package com.ruler.ar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ruler.ar.ui.ar.ArMeasureScreen
import com.ruler.ar.ui.history.HistoryScreen
import com.ruler.ar.ui.theme.RulerTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RulerTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "ar_measure"
                ) {
                    composable("ar_measure") {
                        ArMeasureScreen(
                            onOpenHistory = { navController.navigate("history") }
                        )
                    }
                    composable("history") {
                        HistoryScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
