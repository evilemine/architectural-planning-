package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FloorPlanRepository
import com.example.mesh.Export3DOptions
import com.example.mesh.ExportedModelResult
import com.example.mesh.FloorPlanMeshBuilder
import com.example.mesh.Model3DExporter
import com.example.mesh.Scene3DMesh
import com.example.mesh.Vec3
import com.example.model.DraftingTool
import com.example.model.FloorPlanProject
import com.example.model.FloorPlanTemplate
import com.example.model.FloorStyle
import com.example.model.FurnitureItem
import com.example.model.FurnitureKind
import com.example.model.OpeningItem
import com.example.model.OpeningKind
import com.example.model.RoomLabelItem
import com.example.model.SelectedElement
import com.example.model.UnitSystem
import com.example.model.WallItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.round

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StudioViewMode {
    DRAFT_2D,
    PREVIEW_3D
}

enum class SaveStatus {
    SAVED,
    UNSAVED,
    SAVING,
    ERROR
}

data class EditorUiState(
    val activeProject: FloorPlanProject? = null,
    val isInitializing: Boolean = true,
    val viewMode: StudioViewMode = StudioViewMode.DRAFT_2D,
    val activeTool: DraftingTool = DraftingTool.WALL,
    val selectedFurnitureKind: FurnitureKind = FurnitureKind.SOFA,
    val selectedElement: SelectedElement? = null,
    val snapToGrid: Boolean = true,
    val showDimensions: Boolean = true,
    val show3DFurniture: Boolean = true,
    val show3DFloor: Boolean = true,
    val wireframe3D: Boolean = false,
    val saveStatus: SaveStatus = SaveStatus.SAVED,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val exportSheetOpen: Boolean = false,
    val exportOptions: Export3DOptions = Export3DOptions(),
    val exportedModel: ExportedModelResult? = null,
    val isGeneratingExport: Boolean = false,
    val statusMessage: String? = null
)

class StudioViewModel(
    private val repository: FloorPlanRepository
) : ViewModel() {

    val projectsState: StateFlow<UiState<List<FloorPlanProject>>> =
        repository.observeFloorPlans()
            .map<List<FloorPlanProject>, UiState<List<FloorPlanProject>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing local floor plans", error)
                emit(UiState.Error(error.localizedMessage ?: "Failed to load floor plans"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val undoStack = ArrayDeque<FloorPlanProject>()
    private val redoStack = ArrayDeque<FloorPlanProject>()

    init {
        // Open directly into the latest floor plan (or seed starter template) with zero sign-in friction
        viewModelScope.launch {
            runCatching { repository.getOrSeedInitialProject() }
                .onSuccess { initial ->
                    _editorState.value = EditorUiState(
                        activeProject = initial,
                        isInitializing = false,
                        viewMode = StudioViewMode.DRAFT_2D,
                        activeTool = DraftingTool.WALL,
                        saveStatus = SaveStatus.SAVED
                    )
                }
                .onFailure {
                    _editorState.update { it.copy(isInitializing = false) }
                }
        }
    }

    fun openProject(project: FloorPlanProject) {
        undoStack.clear()
        redoStack.clear()
        _editorState.value = EditorUiState(
            activeProject = project,
            isInitializing = false,
            viewMode = StudioViewMode.DRAFT_2D,
            activeTool = if (project.walls.isEmpty()) DraftingTool.WALL else DraftingTool.SELECT,
            saveStatus = SaveStatus.SAVED
        )
    }

    fun closeProject() {
        val current = _editorState.value.activeProject
        if (current != null && _editorState.value.saveStatus == SaveStatus.UNSAVED) {
            viewModelScope.launch {
                repository.saveFloorPlan(current)
            }
        }
        undoStack.clear()
        redoStack.clear()
        _editorState.update {
            it.copy(
                activeProject = null,
                selectedElement = null,
                exportSheetOpen = false
            )
        }
    }

    fun createFromTemplate(template: FloorPlanTemplate) {
        viewModelScope.launch {
            val draft = template.buildProject("local")
            repository.createFloorPlan(draft)
                .onSuccess { created ->
                    openProject(created)
                    showMessage("Created \"${created.name}\"")
                }
                .onFailure { err ->
                    showMessage(err.localizedMessage ?: "Could not create floor plan")
                }
        }
    }

    fun deleteProject(planId: String) {
        viewModelScope.launch {
            repository.deleteFloorPlan(planId)
                .onSuccess {
                    if (_editorState.value.activeProject?.id == planId) {
                        undoStack.clear()
                        redoStack.clear()
                        _editorState.update { it.copy(activeProject = null, selectedElement = null) }
                    }
                    showMessage("Floor plan deleted")
                }
                .onFailure { err ->
                    showMessage(err.localizedMessage ?: "Delete failed")
                }
        }
    }

    fun renameProject(planId: String, newName: String) {
        val clean = newName.trim().ifBlank { return }.take(80)
        viewModelScope.launch {
            repository.renameFloorPlan(planId, clean)
                .onSuccess {
                    _editorState.update { state ->
                        if (state.activeProject?.id == planId) {
                            state.copy(activeProject = state.activeProject.copy(name = clean))
                        } else state
                    }
                    showMessage("Renamed to \"$clean\"")
                }
                .onFailure { err ->
                    showMessage(err.localizedMessage ?: "Rename failed")
                }
        }
    }

    fun saveActiveProject() {
        val project = _editorState.value.activeProject ?: return
        _editorState.update { it.copy(saveStatus = SaveStatus.SAVING) }
        viewModelScope.launch {
            repository.saveFloorPlan(project)
                .onSuccess { saved ->
                    _editorState.update {
                        it.copy(
                            activeProject = saved,
                            saveStatus = SaveStatus.SAVED,
                            statusMessage = "Saved on device"
                        )
                    }
                }
                .onFailure { err ->
                    _editorState.update {
                        it.copy(
                            saveStatus = SaveStatus.ERROR,
                            statusMessage = err.localizedMessage ?: "Save failed"
                        )
                    }
                }
        }
    }

    fun setViewMode(mode: StudioViewMode) {
        _editorState.update { it.copy(viewMode = mode) }
    }

    fun setTool(tool: DraftingTool) {
        _editorState.update {
            it.copy(
                activeTool = tool,
                selectedElement = if (tool == DraftingTool.SELECT) it.selectedElement else null
            )
        }
    }

    fun setFurnitureKind(kind: FurnitureKind) {
        _editorState.update {
            it.copy(
                selectedFurnitureKind = kind,
                activeTool = DraftingTool.FURNITURE
            )
        }
    }

    fun selectElement(element: SelectedElement?) {
        _editorState.update { it.copy(selectedElement = element) }
    }

    fun toggleSnapToGrid() {
        _editorState.update { it.copy(snapToGrid = !it.snapToGrid) }
    }

    fun toggleDimensions() {
        _editorState.update { it.copy(showDimensions = !it.showDimensions) }
    }

    fun toggleUnitSystem() {
        mutateProject { project ->
            val next = if (project.resolvedUnits() == UnitSystem.METRIC) {
                UnitSystem.IMPERIAL
            } else {
                UnitSystem.METRIC
            }
            project.copy(unitSystem = next.name)
        }
    }

    fun toggle3DFurniture() {
        _editorState.update { it.copy(show3DFurniture = !it.show3DFurniture) }
    }

    fun toggle3DFloor() {
        _editorState.update { it.copy(show3DFloor = !it.show3DFloor) }
    }

    fun toggle3DWireframe() {
        _editorState.update { it.copy(wireframe3D = !it.wireframe3D) }
    }

    fun addWall(startX: Double, startY: Double, endX: Double, endY: Double) {
        val project = _editorState.value.activeProject ?: return
        if (project.walls.size >= 120) {
            showMessage("Maximum 120 walls reached")
            return
        }
        val len = hypot(endX - startX, endY - startY)
        if (len < 0.25) return
        val newWall = WallItem(
            itemId = newId("w"),
            startX = round2(startX),
            startY = round2(startY),
            endX = round2(endX),
            endY = round2(endY),
            thickness = project.wallThicknessMeters,
            height = project.wallHeightMeters
        )
        mutateProject { it.copy(walls = it.walls + newWall) }
        _editorState.update { it.copy(selectedElement = SelectedElement.Wall(newWall.itemId)) }
    }

    fun addRoomEnclosure(x1: Double, y1: Double, x2: Double, y2: Double) {
        val project = _editorState.value.activeProject ?: return
        val minX = round2(minOf(x1, x2))
        val maxX = round2(maxOf(x1, x2))
        val minY = round2(minOf(y1, y2))
        val maxY = round2(maxOf(y1, y2))
        val w = maxX - minX
        val d = maxY - minY
        if (w < 1.0 || d < 1.0) return
        if (project.walls.size + 4 > 120 || project.rooms.size >= 40) {
            showMessage("Room/wall limit reached")
            return
        }

        val t = project.wallThicknessMeters
        val h = project.wallHeightMeters
        val newWalls = listOf(
            WallItem(newId("w"), minX, minY, maxX, minY, t, h),
            WallItem(newId("w"), maxX, minY, maxX, maxY, t, h),
            WallItem(newId("w"), maxX, maxY, minX, maxY, t, h),
            WallItem(newId("w"), minX, maxY, minX, minY, t, h)
        )
        val roomIdx = project.rooms.size + 1
        val newRoom = RoomLabelItem(
            itemId = newId("r"),
            name = "Room $roomIdx",
            x = minX,
            y = minY,
            width = round2(w),
            depth = round2(d),
            floorStyle = FloorStyle.OAK.name
        )
        mutateProject {
            it.copy(
                walls = it.walls + newWalls,
                rooms = it.rooms + newRoom
            )
        }
        _editorState.update { it.copy(selectedElement = SelectedElement.Room(newRoom.itemId)) }
    }

    fun placeOpeningOnWall(wallId: String, offsetRatio: Double, kind: OpeningKind) {
        val project = _editorState.value.activeProject ?: return
        if (project.openings.size >= 80) {
            showMessage("Maximum 80 openings reached")
            return
        }
        val wall = project.walls.firstOrNull { it.itemId == wallId } ?: return
        val wallLen = wall.lengthMeters()
        if (wallLen < 0.7) {
            showMessage("Wall too short for ${kind.displayName.lowercase()}")
            return
        }
        val width = if (kind == OpeningKind.DOOR) {
            minOf(0.95, wallLen * 0.65)
        } else {
            minOf(1.6, wallLen * 0.65)
        }
        val opening = OpeningItem(
            itemId = newId("o"),
            wallId = wallId,
            kind = kind.name,
            offsetRatio = offsetRatio.coerceIn(0.12, 0.88),
            width = round2(width),
            height = if (kind == OpeningKind.DOOR) 2.15 else 1.4,
            sillHeight = if (kind == OpeningKind.DOOR) 0.0 else 0.9,
            flipSwing = false
        )
        mutateProject { it.copy(openings = it.openings + opening) }
        _editorState.update { it.copy(selectedElement = SelectedElement.Opening(opening.itemId)) }
    }

    fun placeFurniture(x: Double, y: Double, kind: FurnitureKind) {
        val project = _editorState.value.activeProject ?: return
        if (project.furniture.size >= 100) {
            showMessage("Maximum 100 furniture items reached")
            return
        }
        val item = FurnitureItem(
            itemId = newId("f"),
            kind = kind.name,
            label = kind.displayName,
            x = round2(x),
            y = round2(y),
            width = kind.defaultWidth,
            depth = kind.defaultDepth,
            height = kind.defaultHeight,
            rotationDeg = 0.0
        )
        mutateProject { it.copy(furniture = it.furniture + item) }
        _editorState.update { it.copy(selectedElement = SelectedElement.Furniture(item.itemId)) }
    }

    fun moveFurnitureLive(itemId: String, newX: Double, newY: Double) {
        val project = _editorState.value.activeProject ?: return
        val updated = project.copy(
            furniture = project.furniture.map {
                if (it.itemId == itemId) it.copy(x = round2(newX), y = round2(newY)) else it
            }
        )
        _editorState.update {
            it.copy(activeProject = updated, saveStatus = SaveStatus.UNSAVED)
        }
    }

    fun moveWallEndpointLive(wallId: String, isStart: Boolean, newX: Double, newY: Double) {
        val project = _editorState.value.activeProject ?: return
        val updated = project.copy(
            walls = project.walls.map { w ->
                if (w.itemId == wallId) {
                    if (isStart) w.copy(startX = round2(newX), startY = round2(newY))
                    else w.copy(endX = round2(newX), endY = round2(newY))
                } else w
            }
        )
        _editorState.update {
            it.copy(activeProject = updated, saveStatus = SaveStatus.UNSAVED)
        }
    }

    fun moveWallWholeLive(
        wallId: String,
        newStartX: Double,
        newStartY: Double,
        newEndX: Double,
        newEndY: Double
    ) {
        val project = _editorState.value.activeProject ?: return
        val updated = project.copy(
            walls = project.walls.map { w ->
                if (w.itemId == wallId) {
                    w.copy(
                        startX = round2(newStartX),
                        startY = round2(newStartY),
                        endX = round2(newEndX),
                        endY = round2(newEndY)
                    )
                } else w
            }
        )
        _editorState.update {
            it.copy(activeProject = updated, saveStatus = SaveStatus.UNSAVED)
        }
    }

    fun moveOpeningLive(openingId: String, newWallId: String, newOffsetRatio: Double) {
        val project = _editorState.value.activeProject ?: return
        val clampedRatio = newOffsetRatio.coerceIn(0.12, 0.88)
        val updated = project.copy(
            openings = project.openings.map { o ->
                if (o.itemId == openingId) {
                    o.copy(wallId = newWallId, offsetRatio = round2(clampedRatio))
                } else o
            }
        )
        _editorState.update {
            it.copy(activeProject = updated, saveStatus = SaveStatus.UNSAVED)
        }
    }

    fun cycleGridSpacing() {
        mutateProject { project ->
            val next = when {
                project.gridSpacingMeters < 0.35 -> 0.5
                project.gridSpacingMeters < 0.75 -> 1.0
                else -> 0.25
            }
            project.copy(gridSpacingMeters = next)
        }
    }

    fun pushUndoSnapshotBeforeDrag() {
        val current = _editorState.value.activeProject ?: return
        pushUndo(current)
    }

    fun rotateSelectedFurniture(deltaDeg: Double = 45.0) {
        val sel = _editorState.value.selectedElement as? SelectedElement.Furniture ?: return
        mutateProject { project ->
            project.copy(
                furniture = project.furniture.map {
                    if (it.itemId == sel.itemId) {
                        it.copy(rotationDeg = (it.rotationDeg + deltaDeg) % 360.0)
                    } else it
                }
            )
        }
    }

    fun updateSelectedWallHeight(height: Double) {
        val sel = _editorState.value.selectedElement as? SelectedElement.Wall ?: return
        mutateProject { project ->
            project.copy(
                walls = project.walls.map {
                    if (it.itemId == sel.itemId) it.copy(height = height.coerceIn(1.5, 5.5)) else it
                }
            )
        }
    }

    fun updateSelectedOpeningWidth(width: Double) {
        val sel = _editorState.value.selectedElement as? SelectedElement.Opening ?: return
        mutateProject { project ->
            project.copy(
                openings = project.openings.map {
                    if (it.itemId == sel.itemId) it.copy(width = round2(width.coerceIn(0.5, 3.6))) else it
                }
            )
        }
    }

    fun flipSelectedDoorSwing() {
        val sel = _editorState.value.selectedElement as? SelectedElement.Opening ?: return
        mutateProject { project ->
            project.copy(
                openings = project.openings.map {
                    if (it.itemId == sel.itemId) it.copy(flipSwing = !it.flipSwing) else it
                }
            )
        }
    }

    fun updateSelectedRoomFloorStyle(style: FloorStyle) {
        val sel = _editorState.value.selectedElement as? SelectedElement.Room ?: return
        mutateProject { project ->
            project.copy(
                rooms = project.rooms.map {
                    if (it.itemId == sel.itemId) it.copy(floorStyle = style.name) else it
                }
            )
        }
    }

    fun deleteSelectedElement() {
        val sel = _editorState.value.selectedElement ?: return
        mutateProject { project ->
            when (sel) {
                is SelectedElement.Wall -> project.copy(
                    walls = project.walls.filterNot { it.itemId == sel.itemId },
                    openings = project.openings.filterNot { it.wallId == sel.itemId }
                )
                is SelectedElement.Opening -> project.copy(
                    openings = project.openings.filterNot { it.itemId == sel.itemId }
                )
                is SelectedElement.Furniture -> project.copy(
                    furniture = project.furniture.filterNot { it.itemId == sel.itemId }
                )
                is SelectedElement.Room -> project.copy(
                    rooms = project.rooms.filterNot { it.itemId == sel.itemId }
                )
            }
        }
        _editorState.update { it.copy(selectedElement = null) }
    }

    fun undo() {
        val current = _editorState.value.activeProject ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        _editorState.update {
            it.copy(
                activeProject = prev,
                selectedElement = null,
                saveStatus = SaveStatus.UNSAVED,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val current = _editorState.value.activeProject ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        _editorState.update {
            it.copy(
                activeProject = next,
                selectedElement = null,
                saveStatus = SaveStatus.UNSAVED,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun buildLive3DScene(): Scene3DMesh {
        val state = _editorState.value
        val project = state.activeProject ?: return Scene3DMesh(emptyList(), Vec3(0f, 0f, 0f), Vec3(0f, 0f, 0f))
        return FloorPlanMeshBuilder.buildScene(
            project = project,
            includeWalls = true,
            includeOpenings = true,
            includeFloorSlab = state.show3DFloor,
            includeFurniture = state.show3DFurniture
        )
    }

    fun openExportSheet() {
        val project = _editorState.value.activeProject ?: return
        val initialOptions = _editorState.value.exportOptions.copy(
            wallHeightOverrideMeters = project.wallHeightMeters,
            floorThicknessOverrideMeters = project.floorThicknessMeters
        )
        _editorState.update {
            it.copy(exportSheetOpen = true, exportOptions = initialOptions)
        }
        regenerateExportModel(initialOptions)
    }

    fun closeExportSheet() {
        _editorState.update { it.copy(exportSheetOpen = false) }
    }

    fun updateExportOptions(transform: (Export3DOptions) -> Export3DOptions) {
        val next = transform(_editorState.value.exportOptions)
        _editorState.update { it.copy(exportOptions = next) }
        regenerateExportModel(next)
    }

    private fun regenerateExportModel(options: Export3DOptions) {
        val project = _editorState.value.activeProject ?: return
        _editorState.update { it.copy(isGeneratingExport = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                Model3DExporter.generateExport(project, options)
            }
            _editorState.update {
                it.copy(exportedModel = result, isGeneratingExport = false)
            }
        }
    }

    fun clearStatusMessage() {
        _editorState.update { it.copy(statusMessage = null) }
    }

    fun showMessage(msg: String) {
        _editorState.update { it.copy(statusMessage = msg) }
    }

    private fun mutateProject(transform: (FloorPlanProject) -> FloorPlanProject) {
        val current = _editorState.value.activeProject ?: return
        pushUndo(current)
        val updated = transform(current)
        _editorState.update {
            it.copy(
                activeProject = updated,
                saveStatus = SaveStatus.UNSAVED,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private fun pushUndo(snapshot: FloorPlanProject) {
        if (undoStack.size >= MAX_UNDO) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().take(8)}"

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

    private companion object {
        const val TAG = "StudioVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val MAX_UNDO = 40
    }
}
