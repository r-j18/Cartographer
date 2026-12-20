package com.cartographer.app.ui.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cartographer.app.AppContainer
import com.cartographer.app.data.DistrictSpec
import com.cartographer.app.data.LessonNodeSpec
import com.cartographer.app.data.db.NodeProgressEntity
import com.cartographer.app.data.db.PracticeDayEntity
import com.cartographer.app.data.prefs.ToolbarDockEdge
import com.cartographer.app.data.prefs.UserPreferences
import com.cartographer.app.domain.NodeState
import com.cartographer.app.domain.StageMask
import com.cartographer.app.domain.UnexploredTapState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ProgressPeekMode {
    CURRENT_UNIT,
    TOTAL_PROGRESS
}

@Immutable
data class LedgerEntryItem(
    val node: LessonNodeSpec,
    val progress: NodeProgressEntity
)

@Immutable
data class TownMapUiState(
    val isReady: Boolean = false,
    val districts: List<DistrictSpec> = emptyList(),
    val nodes: List<LessonNodeSpec> = emptyList(),
    val playableDistrictIds: Set<String> = setOf("hub"),
    val progressMap: Map<String, NodeProgressEntity> = emptyMap(),
    val practiceDays: List<PracticeDayEntity> = emptyList(),
    val owlNode: LessonNodeSpec? = null,
    val guideTargetNode: LessonNodeSpec? = null,
    val roads: List<RoadEdge> = emptyList(),
    val ambientProps: List<AmbientPropPlacement> = emptyList(),
    val hoveredNodeId: String? = null,
    val unexploredCueNodeId: String? = null,
    val selectedFieldNoteNode: LessonNodeSpec? = null,
    val isProgressPeekOpen: Boolean = false,
    val progressPeekMode: ProgressPeekMode = ProgressPeekMode.CURRENT_UNIT,
    val currentUnitId: String = "T1",
    val currentUnitPercent: Int = 0,
    val totalProgressPercent: Int = 0,
    val isLedgerOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val showSPenCheckOverlay: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val activeDistrictId: String = "hub",
    val statusMessage: String? = null
) {
    fun stateFor(nodeId: String): NodeState =
        progressMap[nodeId]?.state ?: NodeState.UNEXPLORED

    fun fillFractionFor(nodeId: String): Float {
        val entry = progressMap[nodeId] ?: return 0f
        return when (entry.state) {
            NodeState.UNEXPLORED -> 0f
            NodeState.COMPLETED -> 1f
            NodeState.IN_PROGRESS -> StageMask.fillFraction(entry.stagesClearedMask)
        }
    }

    fun clearedMaskFor(nodeId: String): Int =
        progressMap[nodeId]?.stagesClearedMask ?: 0

    fun isNodePlayable(node: LessonNodeSpec): Boolean =
        node.districtId in playableDistrictIds

    fun ledgerEntries(): List<LedgerEntryItem> = nodes.mapNotNull { node ->
        val progress = progressMap[node.id] ?: return@mapNotNull null
        if (progress.bossSnapshotPath != null || progress.state == NodeState.COMPLETED) {
            LedgerEntryItem(node = node, progress = progress)
        } else {
            null
        }
    }
}

class MapViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val syllabus = container.syllabusRepository.loadSyllabus()
    private val playableDistrictIds = syllabus.districts.filter { it.isTrialEnabled }.map { it.id }.toSet()
    private val roads = MapAmbientLayout.buildRoads(syllabus.nodes, playableDistrictIds)
    private val playableNodes = syllabus.nodes.filter { it.districtId in playableDistrictIds }

    private var unexploredTapState = UnexploredTapState()
    private var hasEvaluatedInitialSPenCheck = false
    private var cueDismissJob: kotlinx.coroutines.Job? = null
    private var statusDismissJob: kotlinx.coroutines.Job? = null

    private val _uiState = MutableStateFlow(
        TownMapUiState(
            districts = syllabus.districts,
            nodes = syllabus.nodes,
            playableDistrictIds = playableDistrictIds,
            roads = roads,
            owlNode = playableNodes.firstOrNull(),
            guideTargetNode = MapAmbientLayout.resolveSingleGuideTarget(
                owlNode = playableNodes.firstOrNull(),
                recommendedNode = playableNodes.firstOrNull(),
                playableNodes = playableNodes
            ),
            ambientProps = MapAmbientLayout.buildAmbientProps(roads, 0, emptyMap())
        )
    )
    val uiState: StateFlow<TownMapUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                container.database.nodeProgressDao().observeAll(),
                container.database.practiceDayDao().observeAll(),
                container.userPreferences.preferences
            ) { progressList, practiceDays, prefs ->
                Triple(progressList, practiceDays, prefs)
            }.collect { (progressList, practiceDays, prefs) ->
                val progressMap = progressList.associateBy { it.nodeId }
                val recommended = container.dagEngine.resolveRecommendedNextNode(
                    nodes = syllabus.nodes,
                    progressMap = progressMap,
                    playableDistrictIds = playableDistrictIds
                )
                val owlNode = recommended ?: playableNodes.lastOrNull()
                val guideTarget = MapAmbientLayout.resolveSingleGuideTarget(
                    owlNode = owlNode,
                    recommendedNode = recommended,
                    playableNodes = playableNodes
                )
                val unitId = owlNode?.unitId ?: "T1"
                val unitPercent = container.dagEngine.calculateUnitProgressPercent(
                    unitId = unitId,
                    nodes = syllabus.nodes,
                    progressMap = progressMap
                )
                val totalPercent = container.dagEngine.calculateTotalProgressPercent(
                    nodes = syllabus.nodes,
                    progressMap = progressMap,
                    playableDistrictIds = playableDistrictIds
                )
                val ambientProps = MapAmbientLayout.buildAmbientProps(
                    roads = roads,
                    practiceDayCount = practiceDays.size,
                    progressMap = progressMap
                )

                val shouldShowSPenCheck = if (!hasEvaluatedInitialSPenCheck) {
                    hasEvaluatedInitialSPenCheck = true
                    !prefs.hasCompletedSPenCheck
                } else {
                    _uiState.value.showSPenCheckOverlay
                }

                _uiState.update { current ->
                    current.copy(
                        isReady = true,
                        progressMap = progressMap,
                        practiceDays = practiceDays,
                        owlNode = owlNode,
                        guideTargetNode = guideTarget,
                        ambientProps = ambientProps,
                        currentUnitId = unitId,
                        currentUnitPercent = unitPercent,
                        totalProgressPercent = totalPercent,
                        preferences = prefs,
                        showSPenCheckOverlay = shouldShowSPenCheck
                    )
                }
            }
        }
    }

    fun onNodeTapped(node: LessonNodeSpec) {
        val state = _uiState.value.stateFor(node.id)
        when (val outcome = unexploredTapState.onNodeTapped(node.id, state)) {
            is UnexploredTapState.TapOutcome.ShowUnexploredCue -> {
                unexploredTapState = outcome.nextState
                _uiState.update {
                    it.copy(
                        unexploredCueNodeId = outcome.nodeId,
                        selectedFieldNoteNode = null,
                        isProgressPeekOpen = false
                    )
                }
                scheduleCueDismiss()
            }
            is UnexploredTapState.TapOutcome.OpenFieldNote -> {
                unexploredTapState = outcome.nextState
                cueDismissJob?.cancel()
                _uiState.update {
                    it.copy(
                        unexploredCueNodeId = null,
                        selectedFieldNoteNode = node,
                        isProgressPeekOpen = false
                    )
                }
            }
        }
    }

    fun onMapBackgroundTapped() {
        cueDismissJob?.cancel()
        unexploredTapState = UnexploredTapState()
        _uiState.update {
            it.copy(
                unexploredCueNodeId = null,
                isProgressPeekOpen = false,
                selectedFieldNoteNode = null
            )
        }
    }

    fun onHoveredNodeChanged(nodeId: String?) {
        if (_uiState.value.hoveredNodeId == nodeId) return
        _uiState.update { it.copy(hoveredNodeId = nodeId) }
    }

    fun dismissFieldNote() {
        _uiState.update { it.copy(selectedFieldNoteNode = null) }
    }

    fun toggleProgressPeek() {
        _uiState.update {
            it.copy(
                isProgressPeekOpen = !it.isProgressPeekOpen,
                unexploredCueNodeId = null
            )
        }
    }

    fun dismissProgressPeek() {
        if (_uiState.value.isProgressPeekOpen) {
            _uiState.update { it.copy(isProgressPeekOpen = false) }
        }
    }

    fun setProgressPeekMode(mode: ProgressPeekMode) {
        _uiState.update { it.copy(progressPeekMode = mode) }
    }

    fun setLedgerOpen(open: Boolean) {
        _uiState.update { it.copy(isLedgerOpen = open, isProgressPeekOpen = false) }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = open, isProgressPeekOpen = false) }
    }

    fun setActiveDistrict(districtId: String) {
        _uiState.update { it.copy(activeDistrictId = districtId, isProgressPeekOpen = false) }
    }

    fun openSPenCheck() {
        _uiState.update { it.copy(showSPenCheckOverlay = true, isSettingsOpen = false) }
    }

    fun completeSPenCheck() {
        _uiState.update { it.copy(showSPenCheckOverlay = false) }
        viewModelScope.launch {
            container.userPreferences.setSPenCheckCompleted(true)
        }
    }

    fun setToolbarDockEdge(edge: ToolbarDockEdge) {
        viewModelScope.launch {
            container.userPreferences.setToolbarDock(edge)
        }
    }

    fun setHoverSensitivity(sensitivity: Float) {
        viewModelScope.launch {
            container.userPreferences.setHoverSensitivity(sensitivity)
        }
    }

    fun setAudioEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.userPreferences.setAudioEnabled(enabled)
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.userPreferences.setHapticsEnabled(enabled)
        }
    }

    fun setBossTimerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.userPreferences.setBossTimerEnabled(enabled)
        }
    }

    fun exportProgressJson(uri: Uri) {
        viewModelScope.launch {
            val result = container.progressBackupManager.exportToUri(uri)
            showTransientStatus(
                if (result.isSuccess) "Progress exported." else "Export failed."
            )
        }
    }

    fun importProgressJson(uri: Uri) {
        viewModelScope.launch {
            val result = container.progressBackupManager.importFromUri(uri)
            showTransientStatus(
                result.fold(
                    onSuccess = { "Imported ${it.nodeProgress.size} landmark records." },
                    onFailure = { "Import failed — invalid backup file." }
                )
            )
        }
    }

    fun exportBossSnapshotToGallery(item: LedgerEntryItem) {
        val path = item.progress.bossSnapshotPath
        if (path.isNullOrBlank()) {
            showTransientStatus("No snapshot saved yet.")
            return
        }
        viewModelScope.launch {
            val bitmap: Bitmap? = withContext(Dispatchers.IO) {
                val file = File(path)
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            }
            if (bitmap == null) {
                showTransientStatus("Snapshot file not found.")
                return@launch
            }
            val result = container.fieldLedgerExporter.exportPngToGallery(
                bitmap = bitmap,
                displayName = "cartographer_${item.node.id.lowercase().replace('.', '_')}.png"
            )
            showTransientStatus(
                if (result.isSuccess) "Saved to Pictures/Cartographer." else "Gallery save failed."
            )
        }
    }

    fun showTransientStatus(message: String) {
        statusDismissJob?.cancel()
        _uiState.update { it.copy(statusMessage = message) }
        statusDismissJob = viewModelScope.launch {
            delay(2800L)
            _uiState.update { current ->
                if (current.statusMessage == message) current.copy(statusMessage = null) else current
            }
        }
    }

    private fun scheduleCueDismiss() {
        cueDismissJob?.cancel()
        cueDismissJob = viewModelScope.launch {
            delay(3600L)
            unexploredTapState = UnexploredTapState()
            _uiState.update { it.copy(unexploredCueNodeId = null) }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MapViewModel(container) as T
        }
    }
}
