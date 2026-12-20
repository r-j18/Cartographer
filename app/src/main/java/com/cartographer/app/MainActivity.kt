package com.cartographer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.ui.canvas.DraftingScreen
import com.cartographer.app.ui.canvas.DraftingViewModel
import com.cartographer.app.ui.home.HomeScreen
import com.cartographer.app.ui.map.MapReturnEvent
import com.cartographer.app.ui.map.MapViewModel
import com.cartographer.app.ui.map.TownMapScreen
import com.cartographer.app.ui.theme.CartographerTheme

private data class ActiveDraftingSession(
    val node: LessonNodeSpec,
    val stageIndex: Int,
    val sessionKey: Int
)

class MainActivity : ComponentActivity() {

    private val appContainer: AppContainer by lazy {
        AppContainer(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CartographerTheme {
                val mapViewModel: MapViewModel = viewModel(
                    factory = MapViewModel.Factory(appContainer)
                )
                var activeSession by remember { mutableStateOf<ActiveDraftingSession?>(null) }
                var pendingReturnEvent by remember { mutableStateOf<MapReturnEvent?>(null) }
                var sessionCounter by remember { mutableStateOf(0) }
                var showHomeScreen by remember { mutableStateOf(false) }

                val currentSession = activeSession
                if (currentSession == null) {
                    if (showHomeScreen) {
                        HomeScreen(
                            viewModel = mapViewModel,
                            resolver = appContainer.assetResolver,
                            onOpenMap = { showHomeScreen = false }
                        )
                    } else {
                        TownMapScreen(
                            viewModel = mapViewModel,
                            resolver = appContainer.assetResolver,
                            pendingReturnEvent = pendingReturnEvent,
                            onConsumeReturnEvent = { pendingReturnEvent = null },
                            onStartNode = { node, stageIndex ->
                                pendingReturnEvent = null
                                sessionCounter += 1
                                activeSession = ActiveDraftingSession(
                                    node = node,
                                    stageIndex = stageIndex,
                                    sessionKey = sessionCounter
                                )
                            },
                            onOpenHome = { showHomeScreen = true }
                        )
                    }
                } else {
                    val draftingViewModel: DraftingViewModel = viewModel(
                        key = "drafting_${currentSession.node.id}_${currentSession.sessionKey}",
                        factory = DraftingViewModel.Factory(
                            container = appContainer,
                            node = currentSession.node,
                            initialStageIndex = currentSession.stageIndex
                        )
                    )
                    DraftingScreen(
                        viewModel = draftingViewModel,
                        resolver = appContainer.assetResolver,
                        onExitToMap = { returnEvent ->
                            pendingReturnEvent = returnEvent
                            activeSession = null
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        appContainer.assetResolver.release()
        super.onDestroy()
    }
}
