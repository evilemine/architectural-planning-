package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DraftingTool
import com.example.model.FloorPlanProject
import com.example.model.FloorStyle
import com.example.model.FurnitureKind
import com.example.model.OpeningKind
import com.example.model.SelectedElement
import com.example.ui.canvas.Architectural3DCanvas
import com.example.ui.canvas.FloorPlan2DCanvas
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.SaveStatus
import com.example.viewmodel.StudioViewMode
import com.example.viewmodel.StudioViewModel

@Composable
fun EditorScreen(
    state: EditorUiState,
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit
) {
    val project = state.activeProject ?: return
    val snackbarHostState = remember { SnackbarHostState() }
    var showRenameDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        if (state.exportSheetOpen) {
            viewModel.closeExportSheet()
        } else if (state.viewMode == StudioViewMode.PREVIEW_3D) {
            viewModel.setViewMode(StudioViewMode.DRAFT_2D)
        } else {
            onNavigateBack()
        }
    }

    LaunchedEffect(state.statusMessage) {
        if (!state.statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(state.statusMessage)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudioTopToolbar(
                project = project,
                viewMode = state.viewMode,
                saveStatus = state.saveStatus,
                onBack = onNavigateBack,
                onTapTitle = { showRenameDialog = true },
                onSwitchMode = viewModel::setViewMode,
                onSave = viewModel::saveActiveProject,
                onOpenExport = viewModel::openExportSheet
            )
        },
        bottomBar = {
            if (state.viewMode == StudioViewMode.DRAFT_2D) {
                StudioBottomDraftingDock(
                    project = project,
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpanded = maxWidth >= 760.dp

            Row(modifier = Modifier.fillMaxSize()) {
                // Primary 2D or 3D Viewport
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (state.viewMode == StudioViewMode.DRAFT_2D) {
                        FloorPlan2DCanvas(
                            project = project,
                            activeTool = state.activeTool,
                            selectedFurnitureKind = state.selectedFurnitureKind,
                            selectedElement = state.selectedElement,
                            snapToGrid = state.snapToGrid,
                            showDimensions = state.showDimensions,
                            onSelectElement = viewModel::selectElement,
                            onAddWall = viewModel::addWall,
                            onAddRoom = viewModel::addRoomEnclosure,
                            onPlaceOpening = viewModel::placeOpeningOnWall,
                            onPlaceFurniture = viewModel::placeFurniture,
                            onBeginDragEdit = viewModel::pushUndoSnapshotBeforeDrag,
                            onMoveFurnitureLive = viewModel::moveFurnitureLive,
                            onMoveWallEndpointLive = viewModel::moveWallEndpointLive,
                            onMoveWallWholeLive = viewModel::moveWallWholeLive,
                            onMoveOpeningLive = viewModel::moveOpeningLive
                        )
                    } else {
                        Architectural3DCanvas(
                            project = project,
                            showFurniture = state.show3DFurniture,
                            showFloorSlab = state.show3DFloor,
                            wireframe = state.wireframe3D,
                            onToggleFurniture = viewModel::toggle3DFurniture,
                            onToggleFloor = viewModel::toggle3DFloor,
                            onToggleWireframe = viewModel::toggle3DWireframe
                        )
                    }
                }

                // Side Inspector Pane on Expanded Screens (Tablets / Foldables)
                if (isExpanded && state.viewMode == StudioViewMode.DRAFT_2D) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .width(290.dp)
                            .fillMaxHeight()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "PROPERTIES",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            SelectedElementInspectorContent(
                                project = project,
                                selected = state.selectedElement,
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
        }
    }

    // Export 3D Modal Sheet
    if (state.exportSheetOpen) {
        Export3DSheet(
            project = project,
            options = state.exportOptions,
            exportedModel = state.exportedModel,
            isGenerating = state.isGeneratingExport,
            onUpdateOptions = viewModel::updateExportOptions,
            onFeedback = viewModel::showMessage,
            onDismiss = viewModel::closeExportSheet
        )
    }

    if (showRenameDialog) {
        var nameText by remember(project.name) { mutableStateOf(project.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Floor Plan") },
            text = {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it.take(80) },
                    singleLine = true,
                    label = { Text("Project Name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (project.id.isNotBlank()) {
                            viewModel.renameProject(project.id, nameText)
                        }
                        showRenameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StudioTopToolbar(
    project: FloorPlanProject,
    viewMode: StudioViewMode,
    saveStatus: SaveStatus,
    onBack: () -> Unit,
    onTapTitle: () -> Unit,
    onSwitchMode: (StudioViewMode) -> Unit,
    onSave: () -> Unit,
    onOpenExport: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // Row 1: Projects Drawer/Back, Title, Save, Export 3D
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("editor_back_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = "All floor plans"
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTapTitle)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (saveStatus) {
                            SaveStatus.SAVED -> "Saved on device"
                            SaveStatus.UNSAVED -> "Unsaved changes"
                            SaveStatus.SAVING -> "Saving…"
                            SaveStatus.ERROR -> "Save failed — tap to retry"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (saveStatus) {
                            SaveStatus.SAVED -> MaterialTheme.colorScheme.tertiary
                            SaveStatus.UNSAVED -> MaterialTheme.colorScheme.secondary
                            SaveStatus.SAVING -> MaterialTheme.colorScheme.primary
                            SaveStatus.ERROR -> MaterialTheme.colorScheme.error
                        }
                    )
                }

                // Local Save IconButton
                IconButton(
                    onClick = onSave,
                    enabled = saveStatus != SaveStatus.SAVING,
                    modifier = Modifier.testTag("save_plan_button")
                ) {
                    when (saveStatus) {
                        SaveStatus.SAVING -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        SaveStatus.SAVED -> Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.saved_cloud),
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = stringResource(R.string.save_cloud),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // Export 3D Primary Action Button
                Button(
                    onClick = onOpenExport,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 12.dp,
                        vertical = 8.dp
                    ),
                    modifier = Modifier.testTag("export_3d_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Export 3D",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Row 2: 2D Draft / 3D View Segmented Mode Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModeSegmentButton(
                    label = stringResource(R.string.mode_2d),
                    icon = Icons.Filled.Straighten,
                    selected = viewMode == StudioViewMode.DRAFT_2D,
                    onClick = { onSwitchMode(StudioViewMode.DRAFT_2D) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mode_2d_tab")
                )
                ModeSegmentButton(
                    label = stringResource(R.string.mode_3d),
                    icon = Icons.Filled.ViewInAr,
                    selected = viewMode == StudioViewMode.PREVIEW_3D,
                    onClick = { onSwitchMode(StudioViewMode.PREVIEW_3D) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mode_3d_tab")
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ModeSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = modifier.height(38.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun StudioBottomDraftingDock(
    project: FloorPlanProject,
    state: EditorUiState,
    viewModel: StudioViewModel
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Contextual Selected Element Quick Inspector Bar (on compact screens)
            AnimatedVisibility(visible = state.selectedElement != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        SelectedElementInspectorContent(
                            project = project,
                            selected = state.selectedElement,
                            viewModel = viewModel
                        )
                    }
                }
            }

            // Furniture Catalog Strip when Furniture tool is active
            AnimatedVisibility(visible = state.activeTool == DraftingTool.FURNITURE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FurnitureKind.entries.forEach { kind ->
                        FilterChip(
                            selected = state.selectedFurnitureKind == kind,
                            onClick = { viewModel.setFurnitureKind(kind) },
                            label = { Text(kind.displayName, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // Utility Strip: Undo, Redo, Snap, Units, Dimensions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = viewModel::undo,
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("undo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.undo))
                    }
                    IconButton(
                        onClick = viewModel::redo,
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("redo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = stringResource(R.string.redo))
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniTogglePill(
                        label = if (state.snapToGrid) "Snap" else "Free",
                        icon = Icons.Filled.GridOn,
                        active = state.snapToGrid,
                        onClick = viewModel::toggleSnapToGrid
                    )
                    MiniTogglePill(
                        label = project.formatLength(project.gridSpacingMeters),
                        icon = null,
                        active = state.snapToGrid,
                        onClick = viewModel::cycleGridSpacing
                    )
                    MiniTogglePill(
                        label = project.resolvedUnits().shortLabel.uppercase(),
                        icon = Icons.Filled.Straighten,
                        active = true,
                        onClick = viewModel::toggleUnitSystem
                    )
                    MiniTogglePill(
                        label = "Dims",
                        icon = null,
                        active = state.showDimensions,
                        onClick = viewModel::toggleDimensions
                    )
                }
            }

            // Primary Drafting Tools Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DraftingToolButton(DraftingTool.SELECT, Icons.Filled.NearMe, state.activeTool, viewModel::setTool)
                DraftingToolButton(DraftingTool.WALL, Icons.Filled.Timeline, state.activeTool, viewModel::setTool)
                DraftingToolButton(DraftingTool.ROOM, Icons.Filled.CropSquare, state.activeTool, viewModel::setTool)
                DraftingToolButton(DraftingTool.DOOR, Icons.Filled.DoorFront, state.activeTool, viewModel::setTool)
                DraftingToolButton(DraftingTool.WINDOW, Icons.Filled.Window, state.activeTool, viewModel::setTool)
                DraftingToolButton(DraftingTool.FURNITURE, Icons.Filled.Chair, state.activeTool, viewModel::setTool)
                DraftingToolButton(DraftingTool.PAN, Icons.Filled.OpenWith, state.activeTool, viewModel::setTool)
            }
        }
    }
}

@Composable
private fun DraftingToolButton(
    tool: DraftingTool,
    icon: ImageVector,
    activeTool: DraftingTool,
    onSelect: (DraftingTool) -> Unit
) {
    val selected = tool == activeTool
    Surface(
        onClick = { onSelect(tool) },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .height(50.dp)
            .width(66.dp)
            .testTag("tool_${tool.name.lowercase()}")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tool.label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = tool.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniTogglePill(
    label: String,
    icon: ImageVector?,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SelectedElementInspectorContent(
    project: FloorPlanProject,
    selected: SelectedElement?,
    viewModel: StudioViewModel
) {
    if (selected == null) {
        Text(
            text = "Tap any wall, door, window, room, or furniture piece in Select mode to adjust its dimensions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    when (selected) {
        is SelectedElement.Wall -> {
            val wall = project.walls.firstOrNull { it.itemId == selected.itemId } ?: return
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WALL · ${project.formatLength(wall.lengthMeters())} · H ${project.formatLength(wall.height)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = viewModel::deleteSelectedElement) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete wall", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Height", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = wall.height.toFloat(),
                        onValueChange = { viewModel.updateSelectedWallHeight((Math.round(it * 10f) / 10.0)) },
                        valueRange = 1.8f..4.8f,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        is SelectedElement.Opening -> {
            val opening = project.openings.firstOrNull { it.itemId == selected.itemId } ?: return
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${opening.resolvedKind().displayName.uppercase()} · W ${project.formatLength(opening.width)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Slider(
                        value = opening.width.toFloat(),
                        onValueChange = { viewModel.updateSelectedOpeningWidth((Math.round(it * 20f) / 20.0)) },
                        valueRange = 0.6f..3.0f
                    )
                }
                if (opening.resolvedKind() == OpeningKind.DOOR) {
                    IconButton(onClick = viewModel::flipSelectedDoorSwing) {
                        Icon(Icons.Filled.Flip, contentDescription = "Flip door swing")
                    }
                }
                IconButton(onClick = viewModel::deleteSelectedElement) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete opening", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        is SelectedElement.Furniture -> {
            val item = project.furniture.firstOrNull { it.itemId == selected.itemId } ?: return
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${item.label.uppercase()} · ${project.formatLength(item.width)} × ${project.formatLength(item.depth)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Drag on canvas to move · ${item.rotationDeg.toInt()}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { viewModel.rotateSelectedFurniture(45.0) },
                    modifier = Modifier.testTag("rotate_furniture_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 45 degrees")
                }
                IconButton(onClick = viewModel::deleteSelectedElement) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete furniture", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        is SelectedElement.Room -> {
            val room = project.rooms.firstOrNull { it.itemId == selected.itemId } ?: return
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${room.name.uppercase()} · ${project.formatArea(room.areaSqMeters())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = viewModel::deleteSelectedElement) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete room zone", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FloorStyle.entries.forEach { style ->
                        FilterChip(
                            selected = room.resolvedFloorStyle() == style,
                            onClick = { viewModel.updateSelectedRoomFloorStyle(style) },
                            label = { Text(style.displayName, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(style.hexColor))
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
