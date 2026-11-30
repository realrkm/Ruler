package com.ruler.ar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ruler.ar.domain.model.ArTool
import com.ruler.ar.domain.model.SceneItem
import com.ruler.ar.domain.model.UtilityTool
import com.ruler.ar.ui.ar.ArStudioScreen
import com.ruler.ar.ui.ar.ArStudioViewModel
import com.ruler.ar.ui.projects.ProjectsWorkspaceScreen
import com.ruler.ar.ui.roomplan.RoomPlanDesignerScreen
import com.ruler.ar.ui.settings.SettingsScreen
import com.ruler.ar.ui.theme.RulerTheme
import com.ruler.ar.ui.tools.UtilityToolkitScreen
import com.ruler.ar.widget.WidgetLaunchTargets
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var pendingLaunchTarget by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingLaunchTarget = intent?.getStringExtra(WidgetLaunchTargets.EXTRA_KEY)
        enableEdgeToEdge()

        setContent {
            RulerTheme {
                val navController = rememberNavController()
                val studioViewModel: ArStudioViewModel = hiltViewModel()
                val studioState by studioViewModel.uiState.collectAsStateWithLifecycle()

                // Handle Quick-Tools Home Widget & Launcher Shortcut deep links
                LaunchedEffect(pendingLaunchTarget) {
                    val target = pendingLaunchTarget ?: return@LaunchedEffect
                    when (target) {
                        WidgetLaunchTargets.AR_TAPE -> {
                            studioViewModel.selectTool(ArTool.AUTO_OBJECT)
                            navController.navigate("ar_studio") { launchSingleTop = true }
                        }
                        WidgetLaunchTargets.ROOM_PLAN -> {
                            studioViewModel.selectTool(ArTool.ROOM_PLAN)
                            navController.navigate("ar_studio") { launchSingleTop = true }
                        }
                        WidgetLaunchTargets.SCREEN_RULER -> {
                            navController.navigate("toolkit/${UtilityTool.ON_SCREEN_RULER.name}") {
                                launchSingleTop = true
                            }
                        }
                        WidgetLaunchTargets.PHOTO_RULER -> {
                            navController.navigate("toolkit/${UtilityTool.PHOTO_RULER.name}") {
                                launchSingleTop = true
                            }
                        }
                        WidgetLaunchTargets.BUBBLE_LEVEL -> {
                            navController.navigate("toolkit/${UtilityTool.BUBBLE_LEVEL.name}") {
                                launchSingleTop = true
                            }
                        }
                    }
                    pendingLaunchTarget = null
                }

                NavHost(
                    navController = navController,
                    startDestination = "ar_studio"
                ) {
                    composable("ar_studio") {
                        ArStudioScreen(
                            viewModel = studioViewModel,
                            onOpenProjects = { navController.navigate("projects") },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenUtilityTool = { tool ->
                                navController.navigate("toolkit/${tool.name}")
                            },
                            onOpenRoomPlannerSheet = { roomPlanId ->
                                navController.navigate("room_plan/$roomPlanId")
                            }
                        )
                    }

                    composable(
                        route = "room_plan/{roomPlanId}",
                        arguments = listOf(navArgument("roomPlanId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val roomPlanId = backStackEntry.arguments?.getString("roomPlanId")
                        val roomItem = studioState.sceneItems
                            .filterIsInstance<SceneItem.RoomPlan>()
                            .firstOrNull { it.id == roomPlanId }
                            ?: studioState.sceneItems.filterIsInstance<SceneItem.RoomPlan>().lastOrNull()

                        if (roomItem != null) {
                            RoomPlanDesignerScreen(
                                roomPlan = roomItem,
                                settings = studioState.settings,
                                onUpdateRoomPlan = { openings, ceilingH ->
                                    studioViewModel.updateRoomPlanOpenings(roomItem.id, openings, ceilingH)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        } else {
                            LaunchedEffect(Unit) { navController.popBackStack() }
                        }
                    }

                    composable(
                        route = "toolkit/{toolName}",
                        arguments = listOf(navArgument("toolName") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val toolName = backStackEntry.arguments?.getString("toolName")
                        val tool = toolName
                            ?.let { runCatching { UtilityTool.valueOf(it) }.getOrNull() }
                            ?: UtilityTool.ON_SCREEN_RULER

                        UtilityToolkitScreen(
                            initialTool = tool,
                            onReturnToArStudio = {
                                navController.navigate("ar_studio") {
                                    popUpTo("ar_studio") { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                            onOpenProjects = { navController.navigate("projects") },
                            onOpenSettings = { navController.navigate("settings") }
                        )
                    }

                    composable("projects") {
                        ProjectsWorkspaceScreen(
                            onBack = { navController.popBackStack() },
                            onLoadSceneInStudio = { sceneId ->
                                studioViewModel.loadSavedSceneIntoStudio(sceneId)
                                navController.navigate("ar_studio") {
                                    popUpTo("ar_studio") { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingLaunchTarget = intent.getStringExtra(WidgetLaunchTargets.EXTRA_KEY)
    }
}
