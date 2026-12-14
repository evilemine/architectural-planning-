package com.example.ui.canvas

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.DraftingTool
import com.example.model.FloorPlanProject
import com.example.model.FurnitureItem
import com.example.model.FurnitureKind
import com.example.model.OpeningItem
import com.example.model.OpeningKind
import com.example.model.SelectedElement
import com.example.model.WallItem
import com.example.ui.theme.CanvasDoorAccent
import com.example.ui.theme.CanvasSelectionHighlight
import com.example.ui.theme.CanvasWindowAccent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

private data class SnapResult(
    val point: Offset,
    val snappedToCorner: Boolean = false,
    val alignX: Float? = null,
    val alignY: Float? = null,
    val angleLockedDeg: Int? = null
)

private sealed interface ActiveDragOp {
    data class DrawingWall(
        val startWorld: Offset,
        val currentSnap: SnapResult
    ) : ActiveDragOp

    data class DrawingRoom(
        val startWorld: Offset,
        val currentSnap: SnapResult
    ) : ActiveDragOp

    data class PlacingOpening(
        val kind: OpeningKind,
        val wall: WallItem?,
        val offsetRatio: Double,
        val cursorWorld: Offset,
        val snappedToMidpoint: Boolean
    ) : ActiveDragOp

    data class PlacingFurniture(
        val kind: FurnitureKind,
        val worldPos: Offset
    ) : ActiveDragOp

    data class DraggingFurniture(
        val itemId: String,
        val offsetFromCenter: Offset
    ) : ActiveDragOp

    data class DraggingOpening(
        val openingId: String,
        val wallId: String,
        val offsetRatio: Double,
        val snappedToMidpoint: Boolean
    ) : ActiveDragOp

    data class DraggingWallEndpoint(
        val wallId: String,
        val isStart: Boolean,
        val currentSnap: SnapResult
    ) : ActiveDragOp

    data class DraggingWallWhole(
        val wallId: String,
        val origStart: Offset,
        val origEnd: Offset,
        val grabWorld: Offset
    ) : ActiveDragOp
}

@Composable
fun FloorPlan2DCanvas(
    project: FloorPlanProject,
    activeTool: DraftingTool,
    selectedFurnitureKind: FurnitureKind,
    selectedElement: SelectedElement?,
    snapToGrid: Boolean,
    showDimensions: Boolean,
    onSelectElement: (SelectedElement?) -> Unit,
    onAddWall: (Double, Double, Double, Double) -> Unit,
    onAddRoom: (Double, Double, Double, Double) -> Unit,
    onPlaceOpening: (String, Double, OpeningKind) -> Unit,
    onPlaceFurniture: (Double, Double, FurnitureKind) -> Unit,
    onBeginDragEdit: () -> Unit,
    onMoveFurnitureLive: (String, Double, Double) -> Unit,
    onMoveWallEndpointLive: (String, Boolean, Double, Double) -> Unit,
    onMoveWallWholeLive: (String, Double, Double, Double, Double) -> Unit,
    onMoveOpeningLive: (String, String, Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var pixelsPerMeter by remember { mutableFloatStateOf(48f) }
    var panOffset by remember { mutableStateOf(Offset(80f, 120f)) }
    var hasAutoCentered by remember(project.id) { mutableStateOf(false) }
    var activeDrag by remember { mutableStateOf<ActiveDragOp?>(null) }

    val latestProject by rememberUpdatedState(project)
    val latestTool by rememberUpdatedState(activeTool)
    val latestFurnitureKind by rememberUpdatedState(selectedFurnitureKind)
    val latestSelected by rememberUpdatedState(selectedElement)
    val latestSnap by rememberUpdatedState(snapToGrid)

    fun fitToView(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        val p = latestProject
        val allX = buildList {
            p.walls.forEach { add(it.startX); add(it.endX) }
            p.rooms.forEach { add(it.x); add(it.x + it.width) }
        }
        val allY = buildList {
            p.walls.forEach { add(it.startY); add(it.endY) }
            p.rooms.forEach { add(it.y); add(it.y + it.depth) }
        }
        if (allX.isEmpty() || allY.isEmpty()) {
            pixelsPerMeter = 48f
            panOffset = Offset(size.width * 0.25f, size.height * 0.25f)
            return
        }
        val minX = allX.min().toFloat()
        val maxX = allX.max().toFloat()
        val minY = allY.min().toFloat()
        val maxY = allY.max().toFloat()
        val spanX = max(4f, maxX - minX)
        val spanY = max(4f, maxY - minY)
        val pad = 80f
        val ppm = min((size.width - pad * 2) / spanX, (size.height - pad * 2) / spanY)
            .coerceIn(22f, 115f)
        pixelsPerMeter = ppm
        panOffset = Offset(
            x = (size.width - spanX * ppm) * 0.5f - minX * ppm,
            y = (size.height - spanY * ppm) * 0.5f - minY * ppm
        )
    }

    fun zoomAroundCenter(factor: Float) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return
        val center = Offset(canvasSize.width * 0.5f, canvasSize.height * 0.5f)
        val oldPpm = pixelsPerMeter
        val newPpm = (oldPpm * factor).coerceIn(18f, 170f)
        val ratio = newPpm / oldPpm
        panOffset = Offset(
            x = center.x - (center.x - panOffset.x) * ratio,
            y = center.y - (center.y - panOffset.y) * ratio
        )
        pixelsPerMeter = newPpm
    }

    LaunchedEffect(canvasSize, project.id) {
        if (canvasSize.width > 0 && !hasAutoCentered) {
            fitToView(canvasSize)
            hasAutoCentered = true
        }
    }

    fun screenToWorld(screen: Offset): Offset = Offset(
        (screen.x - panOffset.x) / pixelsPerMeter,
        (screen.y - panOffset.y) / pixelsPerMeter
    )

    fun worldToScreen(wx: Double, wy: Double): Offset = Offset(
        wx.toFloat() * pixelsPerMeter + panOffset.x,
        wy.toFloat() * pixelsPerMeter + panOffset.y
    )

    /**
     * Precision architectural snap solver:
     * 1. Magnetic corner snap to existing wall endpoints (within 0.35m)
     * 2. Soft orthogonal / 45-degree angle-assist relative to an optional anchor point
     * 3. Alignment guides to existing wall X/Y axes (within 0.22m)
     * 4. Grid snapping to configured gridSpacingMeters
     */
    fun snapWorld(
        raw: Offset,
        magneticWalls: Boolean = true,
        anchorForAngleLock: Offset? = null,
        ignoreWallId: String? = null
    ): SnapResult {
        val p = latestProject

        // 1. Magnetic endpoint snap
        if (magneticWalls) {
            var bestPt: Offset? = null
            var bestDist = 0.36f
            for (w in p.walls) {
                if (w.itemId == ignoreWallId) continue
                val s = Offset(w.startX.toFloat(), w.startY.toFloat())
                val e = Offset(w.endX.toFloat(), w.endY.toFloat())
                val ds = hypot(raw.x - s.x, raw.y - s.y)
                if (ds < bestDist) {
                    bestDist = ds
                    bestPt = s
                }
                val de = hypot(raw.x - e.x, raw.y - e.y)
                if (de < bestDist) {
                    bestDist = de
                    bestPt = e
                }
            }
            if (bestPt != null) {
                return SnapResult(point = bestPt, snappedToCorner = true)
            }
        }

        var pt = raw
        var lockedAngle: Int? = null

        // 2. Soft 45-degree angle-assist when drawing or stretching a wall
        if (anchorForAngleLock != null) {
            val dx = pt.x - anchorForAngleLock.x
            val dy = pt.y - anchorForAngleLock.y
            val dist = hypot(dx, dy)
            if (dist > 0.25f) {
                val rawDeg = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                val nearest45 = (round(rawDeg / 45.0) * 45.0) % 360.0
                val diff = abs(((rawDeg - nearest45 + 540.0) % 360.0) - 180.0)
                if (diff <= 5.5) {
                    val rad = nearest45 * PI / 180.0
                    pt = Offset(
                        anchorForAngleLock.x + (cos(rad) * dist).toFloat(),
                        anchorForAngleLock.y + (sin(rad) * dist).toFloat()
                    )
                    lockedAngle = nearest45.toInt()
                }
            }
        }

        // 3. Grid snap
        if (latestSnap) {
            val step = p.gridSpacingMeters.toFloat().coerceIn(0.1f, 2.0f)
            pt = Offset(
                round(pt.x / step) * step,
                round(pt.y / step) * step
            )
        }

        // 4. Axis alignment guidelines with existing wall corners
        var alignX: Float? = null
        var alignY: Float? = null
        if (magneticWalls) {
            for (w in p.walls) {
                if (w.itemId == ignoreWallId) continue
                val xs = listOf(w.startX.toFloat(), w.endX.toFloat())
                val ys = listOf(w.startY.toFloat(), w.endY.toFloat())
                for (wx in xs) {
                    if (abs(pt.x - wx) <= 0.16f) {
                        pt = pt.copy(x = wx)
                        alignX = wx
                        break
                    }
                }
                for (wy in ys) {
                    if (abs(pt.y - wy) <= 0.16f) {
                        pt = pt.copy(y = wy)
                        alignY = wy
                        break
                    }
                }
            }
        }

        return SnapResult(
            point = pt,
            snappedToCorner = false,
            alignX = alignX,
            alignY = alignY,
            angleLockedDeg = lockedAngle
        )
    }

    fun findNearestWallForOpening(
        worldPt: Offset,
        maxDist: Float = 0.85f
    ): Triple<WallItem, Double, Boolean>? {
        var bestWall: WallItem? = null
        var bestT = 0.5
        var bestDist = maxDist
        for (w in latestProject.walls) {
            val dx = (w.endX - w.startX).toFloat()
            val dy = (w.endY - w.startY).toFloat()
            val lenSq = dx * dx + dy * dy
            if (lenSq < 0.25f) continue
            val rawT = (((worldPt.x - w.startX.toFloat()) * dx + (worldPt.y - w.startY.toFloat()) * dy) / lenSq)
                .coerceIn(0.12f, 0.88f)
            val px = w.startX.toFloat() + dx * rawT
            val py = w.startY.toFloat() + dy * rawT
            val dist = hypot(worldPt.x - px, worldPt.y - py)
            if (dist < bestDist) {
                bestDist = dist
                bestWall = w
                bestT = rawT.toDouble()
            }
        }
        val wall = bestWall ?: return null
        // Magnetic snap to exact midpoint (50%) or grid step along the wall!
        val snappedMid = abs(bestT - 0.5) < 0.045
        val finalT = when {
            snappedMid -> 0.5
            latestSnap -> {
                val len = wall.lengthMeters().coerceAtLeast(0.5)
                val step = (latestProject.gridSpacingMeters * 0.5).coerceAtLeast(0.125)
                val distAlong = round((bestT * len) / step) * step
                (distAlong / len).coerceIn(0.12, 0.88)
            }
            else -> bestT
        }
        return Triple(wall, finalT, snappedMid)
    }

    fun findNearestWall(worldPt: Offset, maxDist: Float = 0.45f): Pair<WallItem, Double>? {
        val res = findNearestWallForOpening(worldPt, maxDist) ?: return null
        return res.first to res.second
    }

    fun hitTestElement(worldPt: Offset): SelectedElement? {
        val p = latestProject
        val wallMap = p.walls.associateBy { it.itemId }
        // 1. Openings
        for (o in p.openings.asReversed()) {
            val w = wallMap[o.wallId] ?: continue
            val ox = (w.startX + (w.endX - w.startX) * o.offsetRatio).toFloat()
            val oy = (w.startY + (w.endY - w.startY) * o.offsetRatio).toFloat()
            if (hypot(worldPt.x - ox, worldPt.y - oy) < max(0.58f, o.width.toFloat() * 0.55f)) {
                return SelectedElement.Opening(o.itemId)
            }
        }
        // 2. Furniture
        for (f in p.furniture.asReversed()) {
            val rad = -(f.rotationDeg * PI / 180.0).toFloat()
            val dx = worldPt.x - f.x.toFloat()
            val dy = worldPt.y - f.y.toFloat()
            val lx = dx * cos(rad) - dy * sin(rad)
            val ly = dx * sin(rad) + dy * cos(rad)
            if (abs(lx) <= f.width.toFloat() * 0.55f + 0.16f &&
                abs(ly) <= f.depth.toFloat() * 0.55f + 0.16f
            ) {
                return SelectedElement.Furniture(f.itemId)
            }
        }
        // 3. Walls
        val nearestWall = findNearestWall(worldPt, 0.44f)
        if (nearestWall != null) {
            return SelectedElement.Wall(nearestWall.first.itemId)
        }
        // 4. Room zones
        for (r in p.rooms.asReversed()) {
            if (worldPt.x >= r.x && worldPt.x <= r.x + r.width &&
                worldPt.y >= r.y && worldPt.y <= r.y + r.depth
            ) {
                return SelectedElement.Room(r.itemId)
            }
        }
        return null
    }

    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val minorGridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val majorGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.48f)
    val wallBodyColor = MaterialTheme.colorScheme.onSurface
    val wallOutlineColor = MaterialTheme.colorScheme.primary
    val dimTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceBg)
            .onSizeChanged { canvasSize = it }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("floor_plan_2d_canvas")
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        val downWorld = screenToWorld(downPos)
                        var isMultiTouch = false
                        var movedPastSlop = false
                        var localDrag: ActiveDragOp? = null
                        var undoRecorded = false
                        var lastHapticCorner = false
                        var lastHapticMidpoint = false

                        when (latestTool) {
                            DraftingTool.SELECT -> {
                                val sel = latestSelected
                                // Check selected wall endpoint handles first (generous 0.65m touch hit radius)
                                if (sel is SelectedElement.Wall) {
                                    val wall = latestProject.walls.firstOrNull { it.itemId == sel.itemId }
                                    if (wall != null) {
                                        val sDist = hypot(downWorld.x - wall.startX.toFloat(), downWorld.y - wall.startY.toFloat())
                                        val eDist = hypot(downWorld.x - wall.endX.toFloat(), downWorld.y - wall.endY.toFloat())
                                        when {
                                            sDist < 0.65f -> {
                                                localDrag = ActiveDragOp.DraggingWallEndpoint(
                                                    wall.itemId, true, SnapResult(Offset(wall.startX.toFloat(), wall.startY.toFloat()))
                                                )
                                            }
                                            eDist < 0.65f -> {
                                                localDrag = ActiveDragOp.DraggingWallEndpoint(
                                                    wall.itemId, false, SnapResult(Offset(wall.endX.toFloat(), wall.endY.toFloat()))
                                                )
                                            }
                                        }
                                    }
                                }
                                if (localDrag == null) {
                                    when (val hit = hitTestElement(downWorld)) {
                                        is SelectedElement.Opening -> {
                                            val o = latestProject.openings.firstOrNull { it.itemId == hit.itemId }
                                            if (o != null) {
                                                onSelectElement(hit)
                                                localDrag = ActiveDragOp.DraggingOpening(
                                                    openingId = o.itemId,
                                                    wallId = o.wallId,
                                                    offsetRatio = o.offsetRatio,
                                                    snappedToMidpoint = abs(o.offsetRatio - 0.5) < 0.03
                                                )
                                            }
                                        }
                                        is SelectedElement.Furniture -> {
                                            val f = latestProject.furniture.firstOrNull { it.itemId == hit.itemId }
                                            if (f != null) {
                                                onSelectElement(hit)
                                                localDrag = ActiveDragOp.DraggingFurniture(
                                                    itemId = f.itemId,
                                                    offsetFromCenter = Offset(downWorld.x - f.x.toFloat(), downWorld.y - f.y.toFloat())
                                                )
                                            }
                                        }
                                        is SelectedElement.Wall -> {
                                            val w = latestProject.walls.firstOrNull { it.itemId == hit.itemId }
                                            if (w != null && sel == hit) {
                                                // Dragging an already-selected wall translates the entire wall smoothly
                                                localDrag = ActiveDragOp.DraggingWallWhole(
                                                    wallId = w.itemId,
                                                    origStart = Offset(w.startX.toFloat(), w.startY.toFloat()),
                                                    origEnd = Offset(w.endX.toFloat(), w.endY.toFloat()),
                                                    grabWorld = downWorld
                                                )
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }

                            DraftingTool.WALL -> {
                                val snapped = snapWorld(downWorld, magneticWalls = true)
                                localDrag = ActiveDragOp.DrawingWall(snapped.point, snapped)
                                activeDrag = localDrag
                                if (snapped.snappedToCorner) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHapticCorner = true
                                }
                            }

                            DraftingTool.ROOM -> {
                                val snapped = snapWorld(downWorld, magneticWalls = true)
                                localDrag = ActiveDragOp.DrawingRoom(snapped.point, snapped)
                                activeDrag = localDrag
                            }

                            DraftingTool.DOOR, DraftingTool.WINDOW -> {
                                val kind = if (latestTool == DraftingTool.DOOR) OpeningKind.DOOR else OpeningKind.WINDOW
                                val nearest = findNearestWallForOpening(downWorld, 1.0f)
                                localDrag = ActiveDragOp.PlacingOpening(
                                    kind = kind,
                                    wall = nearest?.first,
                                    offsetRatio = nearest?.second ?: 0.5,
                                    cursorWorld = downWorld,
                                    snappedToMidpoint = nearest?.third ?: false
                                )
                                activeDrag = localDrag
                            }

                            DraftingTool.FURNITURE -> {
                                val snapped = snapWorld(downWorld, magneticWalls = false)
                                localDrag = ActiveDragOp.PlacingFurniture(
                                    kind = latestFurnitureKind,
                                    worldPos = snapped.point
                                )
                                activeDrag = localDrag
                            }

                            DraftingTool.PAN -> Unit
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val activePointers = event.changes.filter { it.pressed }
                            if (activePointers.isEmpty()) break

                            // Two-finger pinch-to-zoom & pan works seamlessly in ANY tool
                            if (activePointers.size >= 2) {
                                isMultiTouch = true
                                activeDrag = null
                                localDrag = null
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                val oldPpm = pixelsPerMeter
                                val newPpm = (oldPpm * zoom).coerceIn(18f, 170f)
                                val ratio = newPpm / oldPpm
                                panOffset = Offset(
                                    x = centroid.x - (centroid.x - panOffset.x) * ratio + pan.x,
                                    y = centroid.y - (centroid.y - panOffset.y) * ratio + pan.y
                                )
                                pixelsPerMeter = newPpm
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            if (isMultiTouch) continue

                            val change = activePointers.first()
                            val dragDelta = change.position - change.previousPosition
                            if (hypot(change.position.x - downPos.x, change.position.y - downPos.y) > 9f) {
                                movedPastSlop = true
                            }

                            when (latestTool) {
                                DraftingTool.PAN -> {
                                    panOffset += dragDelta
                                    change.consume()
                                }

                                DraftingTool.WALL -> {
                                    val op = localDrag as? ActiveDragOp.DrawingWall
                                    if (op != null) {
                                        val snap = snapWorld(
                                            raw = screenToWorld(change.position),
                                            magneticWalls = true,
                                            anchorForAngleLock = op.startWorld
                                        )
                                        if (snap.snappedToCorner && !lastHapticCorner) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        lastHapticCorner = snap.snappedToCorner
                                        val updated = op.copy(currentSnap = snap)
                                        localDrag = updated
                                        activeDrag = updated
                                        change.consume()
                                    }
                                }

                                DraftingTool.ROOM -> {
                                    val op = localDrag as? ActiveDragOp.DrawingRoom
                                    if (op != null) {
                                        val snap = snapWorld(screenToWorld(change.position), magneticWalls = true)
                                        val updated = op.copy(currentSnap = snap)
                                        localDrag = updated
                                        activeDrag = updated
                                        change.consume()
                                    }
                                }

                                DraftingTool.DOOR, DraftingTool.WINDOW -> {
                                    val op = localDrag as? ActiveDragOp.PlacingOpening
                                    if (op != null) {
                                        val wPos = screenToWorld(change.position)
                                        val nearest = findNearestWallForOpening(wPos, 1.15f)
                                        val isMid = nearest?.third == true
                                        if (isMid && !lastHapticMidpoint) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        lastHapticMidpoint = isMid
                                        val updated = op.copy(
                                            wall = nearest?.first,
                                            offsetRatio = nearest?.second ?: 0.5,
                                            cursorWorld = wPos,
                                            snappedToMidpoint = isMid
                                        )
                                        localDrag = updated
                                        activeDrag = updated
                                        change.consume()
                                    }
                                }

                                DraftingTool.FURNITURE -> {
                                    val op = localDrag as? ActiveDragOp.PlacingFurniture
                                    if (op != null) {
                                        val snap = snapWorld(screenToWorld(change.position), magneticWalls = false)
                                        val updated = op.copy(worldPos = snap.point)
                                        localDrag = updated
                                        activeDrag = updated
                                        change.consume()
                                    }
                                }

                                DraftingTool.SELECT -> {
                                    when (val op = localDrag) {
                                        is ActiveDragOp.DraggingFurniture -> {
                                            if (movedPastSlop) {
                                                if (!undoRecorded) {
                                                    onBeginDragEdit()
                                                    undoRecorded = true
                                                }
                                                val raw = screenToWorld(change.position) - op.offsetFromCenter
                                                val snap = snapWorld(raw, magneticWalls = false)
                                                onMoveFurnitureLive(op.itemId, snap.point.x.toDouble(), snap.point.y.toDouble())
                                                activeDrag = op
                                                change.consume()
                                            }
                                        }
                                        is ActiveDragOp.DraggingOpening -> {
                                            if (movedPastSlop) {
                                                if (!undoRecorded) {
                                                    onBeginDragEdit()
                                                    undoRecorded = true
                                                }
                                                val wPos = screenToWorld(change.position)
                                                val nearest = findNearestWallForOpening(wPos, 1.1f)
                                                if (nearest != null) {
                                                    val isMid = nearest.third
                                                    if (isMid && !lastHapticMidpoint) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    lastHapticMidpoint = isMid
                                                    onMoveOpeningLive(op.openingId, nearest.first.itemId, nearest.second)
                                                    val updated = op.copy(
                                                        wallId = nearest.first.itemId,
                                                        offsetRatio = nearest.second,
                                                        snappedToMidpoint = isMid
                                                    )
                                                    localDrag = updated
                                                    activeDrag = updated
                                                }
                                                change.consume()
                                            }
                                        }
                                        is ActiveDragOp.DraggingWallEndpoint -> {
                                            if (movedPastSlop) {
                                                if (!undoRecorded) {
                                                    onBeginDragEdit()
                                                    undoRecorded = true
                                                }
                                                val wall = latestProject.walls.firstOrNull { it.itemId == op.wallId }
                                                val otherEnd = wall?.let {
                                                    if (op.isStart) Offset(it.endX.toFloat(), it.endY.toFloat())
                                                    else Offset(it.startX.toFloat(), it.startY.toFloat())
                                                }
                                                val snap = snapWorld(
                                                    raw = screenToWorld(change.position),
                                                    magneticWalls = true,
                                                    anchorForAngleLock = otherEnd,
                                                    ignoreWallId = op.wallId
                                                )
                                                if (snap.snappedToCorner && !lastHapticCorner) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                lastHapticCorner = snap.snappedToCorner
                                                onMoveWallEndpointLive(op.wallId, op.isStart, snap.point.x.toDouble(), snap.point.y.toDouble())
                                                val updated = op.copy(currentSnap = snap)
                                                localDrag = updated
                                                activeDrag = updated
                                                change.consume()
                                            }
                                        }
                                        is ActiveDragOp.DraggingWallWhole -> {
                                            if (movedPastSlop) {
                                                if (!undoRecorded) {
                                                    onBeginDragEdit()
                                                    undoRecorded = true
                                                }
                                                val curWorld = screenToWorld(change.position)
                                                val rawDelta = curWorld - op.grabWorld
                                                val snappedStart = snapWorld(
                                                    op.origStart + rawDelta,
                                                    magneticWalls = false
                                                ).point
                                                val appliedDelta = snappedStart - op.origStart
                                                val newEnd = op.origEnd + appliedDelta
                                                onMoveWallWholeLive(
                                                    op.wallId,
                                                    snappedStart.x.toDouble(),
                                                    snappedStart.y.toDouble(),
                                                    newEnd.x.toDouble(),
                                                    newEnd.y.toDouble()
                                                )
                                                activeDrag = op
                                                change.consume()
                                            }
                                        }
                                        null -> {
                                            if (movedPastSlop) {
                                                panOffset += dragDelta
                                                change.consume()
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        }

                        // Pointer up — commit placement or selection
                        if (!isMultiTouch) {
                            when (val op = localDrag) {
                                is ActiveDragOp.DrawingWall -> {
                                    val len = hypot(
                                        op.currentSnap.point.x - op.startWorld.x,
                                        op.currentSnap.point.y - op.startWorld.y
                                    )
                                    if (len >= 0.3f) {
                                        onAddWall(
                                            op.startWorld.x.toDouble(),
                                            op.startWorld.y.toDouble(),
                                            op.currentSnap.point.x.toDouble(),
                                            op.currentSnap.point.y.toDouble()
                                        )
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }

                                is ActiveDragOp.DrawingRoom -> {
                                    onAddRoom(
                                        op.startWorld.x.toDouble(),
                                        op.startWorld.y.toDouble(),
                                        op.currentSnap.point.x.toDouble(),
                                        op.currentSnap.point.y.toDouble()
                                    )
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                is ActiveDragOp.PlacingOpening -> {
                                    val targetWall = op.wall
                                    if (targetWall != null) {
                                        onPlaceOpening(targetWall.itemId, op.offsetRatio, op.kind)
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }

                                is ActiveDragOp.PlacingFurniture -> {
                                    onPlaceFurniture(
                                        op.worldPos.x.toDouble(),
                                        op.worldPos.y.toDouble(),
                                        op.kind
                                    )
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                else -> {
                                    if (!movedPastSlop && latestTool == DraftingTool.SELECT) {
                                        onSelectElement(hitTestElement(downWorld))
                                    }
                                }
                            }
                        }
                        activeDrag = null
                    }
                }
        ) {
            // 1. Precision Blueprint Drafting Grid
            drawBlueprintGrid(
                ppm = pixelsPerMeter,
                pan = panOffset,
                gridMeters = project.gridSpacingMeters.toFloat(),
                minorColor = minorGridColor,
                majorColor = majorGridColor
            )

            val labelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 27f
                color = dimTextColor.toArgb()
                textAlign = Paint.Align.CENTER
                typeface = Typeface.MONOSPACE
            }

            // 2. Room Floor Zones & Labels
            project.rooms.forEach { room ->
                val isSel = selectedElement is SelectedElement.Room && selectedElement.itemId == room.itemId
                val tl = worldToScreen(room.x, room.y)
                val wPx = room.width.toFloat() * pixelsPerMeter
                val dPx = room.depth.toFloat() * pixelsPerMeter
                val baseTint = Color(room.resolvedFloorStyle().hexColor)
                drawRect(
                    color = baseTint.copy(alpha = if (isSel) 0.32f else 0.16f),
                    topLeft = tl,
                    size = Size(wPx, dPx)
                )
                if (isSel) {
                    drawRect(
                        color = CanvasSelectionHighlight,
                        topLeft = tl,
                        size = Size(wPx, dPx),
                        style = Stroke(width = 3f)
                    )
                }
                if (wPx > 60f && dPx > 40f) {
                    val roomPaint = Paint(labelPaint).apply {
                        textSize = 26f
                        color = wallBodyColor.copy(alpha = 0.72f).toArgb()
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    val cx = tl.x + wPx * 0.5f
                    val cy = tl.y + dPx * 0.5f
                    drawContext.canvas.nativeCanvas.drawText(room.name, cx, cy - 4f, roomPaint)
                    val areaPaint = Paint(labelPaint).apply {
                        textSize = 22f
                        color = dimTextColor.copy(alpha = 0.85f).toArgb()
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        project.formatArea(room.areaSqMeters()),
                        cx,
                        cy + 24f,
                        areaPaint
                    )
                }
            }

            // 3. Furniture Top-Down Architectural Symbols
            project.furniture.forEach { item ->
                val isSel = selectedElement is SelectedElement.Furniture && selectedElement.itemId == item.itemId
                drawFurnitureSymbol(
                    item = item,
                    center = worldToScreen(item.x, item.y),
                    ppm = pixelsPerMeter,
                    selected = isSel,
                    fillBase = primaryColor,
                    accent = secondaryColor
                )
            }

            // 4. Architectural Walls
            project.walls.forEach { wall ->
                val isSel = selectedElement is SelectedElement.Wall && selectedElement.itemId == wall.itemId
                val p1 = worldToScreen(wall.startX, wall.startY)
                val p2 = worldToScreen(wall.endX, wall.endY)
                val strokePx = max(5.5f, wall.thickness.toFloat() * pixelsPerMeter)

                drawLine(
                    color = if (isSel) CanvasSelectionHighlight else wallBodyColor,
                    start = p1,
                    end = p2,
                    strokeWidth = strokePx,
                    cap = StrokeCap.Square
                )
                drawLine(
                    color = if (isSel) CanvasSelectionHighlight else wallOutlineColor.copy(alpha = 0.45f),
                    start = p1,
                    end = p2,
                    strokeWidth = 2f
                )

                // Dimension label along wall
                if (showDimensions && wall.lengthMeters() >= 0.4) {
                    val mid = Offset((p1.x + p2.x) * 0.5f, (p1.y + p2.y) * 0.5f)
                    val dx = p2.x - p1.x
                    val dy = p2.y - p1.y
                    val lenPx = hypot(dx, dy).coerceAtLeast(1f)
                    val nx = -dy / lenPx
                    val ny = dx / lenPx
                    val dimPos = Offset(mid.x + nx * (strokePx * 0.5f + 22f), mid.y + ny * (strokePx * 0.5f + 22f))
                    drawContext.canvas.nativeCanvas.drawText(
                        project.formatLength(wall.lengthMeters()),
                        dimPos.x,
                        dimPos.y + 8f,
                        labelPaint
                    )
                }

                // Touch-friendly endpoint drag handles when wall is selected
                if (isSel) {
                    listOf(p1, p2).forEach { pt ->
                        drawCircle(CanvasSelectionHighlight.copy(alpha = 0.25f), radius = 22f, center = pt)
                        drawCircle(CanvasSelectionHighlight, radius = 12f, center = pt)
                        drawCircle(surfaceBg, radius = 5.5f, center = pt)
                    }
                }
            }

            // 5. Doors & Windows
            val wallMap = project.walls.associateBy { it.itemId }
            project.openings.forEach { opening ->
                val wall = wallMap[opening.wallId] ?: return@forEach
                val isSel = selectedElement is SelectedElement.Opening && selectedElement.itemId == opening.itemId
                drawOpeningSymbol(
                    wall = wall,
                    opening = opening,
                    ppm = pixelsPerMeter,
                    pan = panOffset,
                    surfaceBg = surfaceBg,
                    selected = isSel,
                    isGhost = false
                )
            }

            // 6. Active Gesture Ghost Previews, Alignment Guides & Crosshair Reticles
            when (val op = activeDrag) {
                is ActiveDragOp.DrawingWall -> {
                    drawAlignmentGuides(op.currentSnap, pixelsPerMeter, panOffset, primaryColor)
                    val p1 = worldToScreen(op.startWorld.x.toDouble(), op.startWorld.y.toDouble())
                    val p2 = worldToScreen(op.currentSnap.point.x.toDouble(), op.currentSnap.point.y.toDouble())
                    drawLine(
                        color = primaryColor,
                        start = p1,
                        end = p2,
                        strokeWidth = max(6f, project.wallThicknessMeters.toFloat() * pixelsPerMeter),
                        cap = StrokeCap.Square
                    )
                    drawSnapReticle(p1, primaryColor, isCorner = true)
                    drawSnapReticle(p2, if (op.currentSnap.snappedToCorner) CanvasSelectionHighlight else primaryColor, op.currentSnap.snappedToCorner)
                }

                is ActiveDragOp.DraggingWallEndpoint -> {
                    drawAlignmentGuides(op.currentSnap, pixelsPerMeter, panOffset, CanvasSelectionHighlight)
                    val pt = worldToScreen(op.currentSnap.point.x.toDouble(), op.currentSnap.point.y.toDouble())
                    drawSnapReticle(pt, CanvasSelectionHighlight, op.currentSnap.snappedToCorner)
                }

                is ActiveDragOp.DrawingRoom -> {
                    drawAlignmentGuides(op.currentSnap, pixelsPerMeter, panOffset, primaryColor)
                    val p1 = worldToScreen(op.startWorld.x.toDouble(), op.startWorld.y.toDouble())
                    val p2 = worldToScreen(op.currentSnap.point.x.toDouble(), op.currentSnap.point.y.toDouble())
                    val tl = Offset(min(p1.x, p2.x), min(p1.y, p2.y))
                    val sz = Size(abs(p2.x - p1.x), abs(p2.y - p1.y))
                    drawRect(color = primaryColor.copy(alpha = 0.16f), topLeft = tl, size = sz)
                    drawRect(
                        color = primaryColor,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(
                            width = 3.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                        )
                    )
                    drawSnapReticle(p2, CanvasSelectionHighlight, op.currentSnap.snappedToCorner)
                }

                is ActiveDragOp.PlacingOpening -> {
                    val w = op.wall
                    if (w != null) {
                        val ghostWidth = if (op.kind == OpeningKind.DOOR) {
                            minOf(0.95, w.lengthMeters() * 0.65)
                        } else {
                            minOf(1.6, w.lengthMeters() * 0.65)
                        }
                        val ghost = OpeningItem(
                            itemId = "ghost",
                            wallId = w.itemId,
                            kind = op.kind.name,
                            offsetRatio = op.offsetRatio,
                            width = ghostWidth
                        )
                        // Highlight host wall subtly
                        drawLine(
                            color = primaryColor.copy(alpha = 0.35f),
                            start = worldToScreen(w.startX, w.startY),
                            end = worldToScreen(w.endX, w.endY),
                            strokeWidth = max(10f, w.thickness.toFloat() * pixelsPerMeter + 8f),
                            cap = StrokeCap.Square
                        )
                        drawOpeningSymbol(
                            wall = w,
                            opening = ghost,
                            ppm = pixelsPerMeter,
                            pan = panOffset,
                            surfaceBg = surfaceBg,
                            selected = true,
                            isGhost = true
                        )
                        val gx = w.startX + (w.endX - w.startX) * op.offsetRatio
                        val gy = w.startY + (w.endY - w.startY) * op.offsetRatio
                        drawSnapReticle(worldToScreen(gx, gy), CanvasSelectionHighlight, op.snappedToMidpoint)
                    } else {
                        // Guide crosshair showing finger position waiting to approach a wall
                        val c = worldToScreen(op.cursorWorld.x.toDouble(), op.cursorWorld.y.toDouble())
                        drawSnapReticle(c, dimTextColor.copy(alpha = 0.7f), false)
                    }
                }

                is ActiveDragOp.PlacingFurniture -> {
                    val ghostItem = FurnitureItem(
                        itemId = "ghost_f",
                        kind = op.kind.name,
                        label = op.kind.displayName,
                        x = op.worldPos.x.toDouble(),
                        y = op.worldPos.y.toDouble(),
                        width = op.kind.defaultWidth,
                        depth = op.kind.defaultDepth,
                        height = op.kind.defaultHeight
                    )
                    val c = worldToScreen(ghostItem.x, ghostItem.y)
                    drawFurnitureSymbol(
                        item = ghostItem,
                        center = c,
                        ppm = pixelsPerMeter,
                        selected = true,
                        fillBase = primaryColor,
                        accent = secondaryColor
                    )
                    drawSnapReticle(c, CanvasSelectionHighlight, false)
                }

                else -> Unit
            }
        }

        // Top Live Drafting HUD Pill (Dynamic measurement readout during touch gestures)
        when (val op = activeDrag) {
            is ActiveDragOp.DrawingWall -> {
                val dx = (op.currentSnap.point.x - op.startWorld.x).toDouble()
                val dy = (op.currentSnap.point.y - op.startWorld.y).toDouble()
                val len = hypot(dx, dy)
                val deg = ((atan2(dy, dx) * 180.0 / PI) + 360.0) % 360.0
                val lockSuffix = when {
                    op.currentSnap.snappedToCorner -> " · CORNER SNAP"
                    op.currentSnap.angleLockedDeg != null -> " · ${op.currentSnap.angleLockedDeg}° LOCK"
                    else -> ""
                }
                DraftingHudBadge(
                    text = "${project.formatLength(len)}  ·  ${deg.toInt()}°$lockSuffix",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
            }

            is ActiveDragOp.DrawingRoom -> {
                val w = abs(op.currentSnap.point.x - op.startWorld.x).toDouble()
                val d = abs(op.currentSnap.point.y - op.startWorld.y).toDouble()
                DraftingHudBadge(
                    text = "${project.formatLength(w)} × ${project.formatLength(d)}  (${project.formatArea(w * d)})",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
            }

            is ActiveDragOp.PlacingOpening -> {
                val hudText = if (op.wall != null) {
                    val fromStart = op.wall.lengthMeters() * op.offsetRatio
                    val midTag = if (op.snappedToMidpoint) " · CENTERED" else ""
                    "Drop ${op.kind.displayName} · ${project.formatLength(fromStart)} from corner$midTag"
                } else {
                    "Slide finger onto a wall to snap ${op.kind.displayName.lowercase()}"
                }
                DraftingHudBadge(
                    text = hudText,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
            }

            is ActiveDragOp.DraggingOpening -> {
                val wall = project.walls.firstOrNull { it.itemId == op.wallId }
                val distText = wall?.let { project.formatLength(it.lengthMeters() * op.offsetRatio) } ?: ""
                val midTag = if (op.snappedToMidpoint) " · CENTERED" else ""
                DraftingHudBadge(
                    text = "Slide opening · $distText$midTag",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
            }

            is ActiveDragOp.PlacingFurniture -> {
                DraftingHudBadge(
                    text = "Drop ${op.kind.displayName} at (${project.formatLength(op.worldPos.x.toDouble())}, ${project.formatLength(op.worldPos.y.toDouble())})",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                )
            }

            else -> {
                // Area, Height & Zoom HUD
                val zoomPct = ((pixelsPerMeter / 48f) * 100f).toInt()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "AREA ${project.formatArea(project.totalFloorAreaSqMeters())}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${zoomPct}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // Right-Side Touch Zoom Controls (+ / - / Fit)
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(
                onClick = { zoomAroundCenter(1.25f) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("zoom_in_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
            }
            SmallFloatingActionButton(
                onClick = { zoomAroundCenter(0.8f) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("zoom_out_button")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
            }
            SmallFloatingActionButton(
                onClick = { fitToView(canvasSize) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("fit_canvas_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.CenterFocusStrong,
                    contentDescription = "Fit floor plan to screen",
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Contextual Touch Gesture Hint Pill at bottom-left
        val toolHint = when (activeTool) {
            DraftingTool.SELECT -> "Tap to select · Drag furniture, openings, or wall handles · Pinch to zoom"
            DraftingTool.WALL -> "Drag to draw wall · Auto-snaps corners & 45°/90° angles"
            DraftingTool.ROOM -> "Drag diagonally to create a 4-wall room enclosure"
            DraftingTool.DOOR -> "Drag along any wall and release to snap a Door"
            DraftingTool.WINDOW -> "Drag along any wall and release to snap a Window"
            DraftingTool.FURNITURE -> "Drag on grid and release to place ${selectedFurnitureKind.displayName}"
            DraftingTool.PAN -> "Drag to pan blueprint · Pinch with two fingers to zoom"
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = toolHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun DraftingHudBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

private fun DrawScope.drawAlignmentGuides(
    snap: SnapResult,
    ppm: Float,
    pan: Offset,
    guideColor: Color
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
    snap.alignX?.let { wx ->
        val sx = wx * ppm + pan.x
        drawLine(
            color = guideColor.copy(alpha = 0.55f),
            start = Offset(sx, 0f),
            end = Offset(sx, size.height),
            strokeWidth = 1.6f,
            pathEffect = dash
        )
    }
    snap.alignY?.let { wy ->
        val sy = wy * ppm + pan.y
        drawLine(
            color = guideColor.copy(alpha = 0.55f),
            start = Offset(0f, sy),
            end = Offset(size.width, sy),
            strokeWidth = 1.6f,
            pathEffect = dash
        )
    }
}

private fun DrawScope.drawSnapReticle(center: Offset, color: Color, isCorner: Boolean) {
    val outer = if (isCorner) 22f else 16f
    drawCircle(color = color.copy(alpha = 0.22f), radius = outer, center = center)
    drawCircle(color = color, radius = if (isCorner) 11f else 7f, center = center, style = Stroke(width = 2.5f))
    // Precision crosshair ticks
    drawLine(color, Offset(center.x - outer - 6f, center.y), Offset(center.x - outer + 4f, center.y), 2f)
    drawLine(color, Offset(center.x + outer - 4f, center.y), Offset(center.x + outer + 6f, center.y), 2f)
    drawLine(color, Offset(center.x, center.y - outer - 6f), Offset(center.x, center.y - outer + 4f), 2f)
    drawLine(color, Offset(center.x, center.y + outer - 4f), Offset(center.x, center.y + outer + 6f), 2f)
}

private fun DrawScope.drawBlueprintGrid(
    ppm: Float,
    pan: Offset,
    gridMeters: Float,
    minorColor: Color,
    majorColor: Color
) {
    val minorStep = (gridMeters * ppm).coerceAtLeast(14f)
    val majorEvery = 4

    val startCol = ((-pan.x) / minorStep).toInt() - 1
    val endCol = ((size.width - pan.x) / minorStep).toInt() + 1
    for (c in startCol..endCol) {
        val x = pan.x + c * minorStep
        val isMajor = c % majorEvery == 0
        drawLine(
            color = if (isMajor) majorColor else minorColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = if (isMajor) 1.5f else 0.8f
        )
    }

    val startRow = ((-pan.y) / minorStep).toInt() - 1
    val endRow = ((size.height - pan.y) / minorStep).toInt() + 1
    for (r in startRow..endRow) {
        val y = pan.y + r * minorStep
        val isMajor = r % majorEvery == 0
        drawLine(
            color = if (isMajor) majorColor else minorColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = if (isMajor) 1.5f else 0.8f
        )
    }
}

private fun DrawScope.drawOpeningSymbol(
    wall: WallItem,
    opening: OpeningItem,
    ppm: Float,
    pan: Offset,
    surfaceBg: Color,
    selected: Boolean,
    isGhost: Boolean
) {
    val dx = (wall.endX - wall.startX).toFloat()
    val dy = (wall.endY - wall.startY).toFloat()
    val len = hypot(dx, dy).coerceAtLeast(0.05f)
    val ux = dx / len
    val uy = dy / len
    val nx = -uy
    val ny = ux

    val centerDist = opening.offsetRatio.toFloat().coerceIn(0.1f, 0.9f) * len
    val halfW = (opening.width.toFloat() * 0.5f).coerceAtMost(len * 0.45f)

    val p1World = Offset(
        wall.startX.toFloat() + ux * (centerDist - halfW),
        wall.startY.toFloat() + uy * (centerDist - halfW)
    )
    val p2World = Offset(
        wall.startX.toFloat() + ux * (centerDist + halfW),
        wall.startY.toFloat() + uy * (centerDist + halfW)
    )

    val p1 = Offset(p1World.x * ppm + pan.x, p1World.y * ppm + pan.y)
    val p2 = Offset(p2World.x * ppm + pan.x, p2World.y * ppm + pan.y)
    val wallStroke = max(6f, wall.thickness.toFloat() * ppm)
    val alphaMul = if (isGhost) 0.85f else 1f

    // Cut clear wall break
    drawLine(surfaceBg, p1, p2, strokeWidth = wallStroke + 3f, cap = StrokeCap.Butt)

    if (opening.resolvedKind() == OpeningKind.DOOR) {
        val color = (if (selected) CanvasSelectionHighlight else CanvasDoorAccent).copy(alpha = alphaMul)
        val leafLenPx = (halfW * 2f) * ppm
        val swingSign = if (opening.flipSwing) -1f else 1f
        val openTip = Offset(
            p1.x + nx * leafLenPx * swingSign,
            p1.y + ny * leafLenPx * swingSign
        )
        drawLine(color, p1, openTip, strokeWidth = 4.5f, cap = StrokeCap.Round)

        val startAngleDeg = (atan2(p2.y - p1.y, p2.x - p1.x) * 180.0 / PI).toFloat()
        val sweepDeg = 90f * swingSign
        drawArc(
            color = color.copy(alpha = 0.72f * alphaMul),
            startAngle = startAngleDeg,
            sweepAngle = sweepDeg,
            useCenter = false,
            topLeft = Offset(p1.x - leafLenPx, p1.y - leafLenPx),
            size = Size(leafLenPx * 2f, leafLenPx * 2f),
            style = Stroke(
                width = 2.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
            )
        )
    } else {
        val color = (if (selected) CanvasSelectionHighlight else CanvasWindowAccent).copy(alpha = alphaMul)
        val offset = wallStroke * 0.34f
        val offVec = Offset(nx * offset, ny * offset)
        drawLine(color, p1 + offVec, p2 + offVec, strokeWidth = 2.6f)
        drawLine(color, p1 - offVec, p2 - offVec, strokeWidth = 2.6f)
        drawLine(color.copy(alpha = 0.65f * alphaMul), p1, p2, strokeWidth = 2f)
    }
}

private fun DrawScope.drawFurnitureSymbol(
    item: FurnitureItem,
    center: Offset,
    ppm: Float,
    selected: Boolean,
    fillBase: Color,
    accent: Color
) {
    val w = item.width.toFloat() * ppm
    val d = item.depth.toFloat() * ppm
    val tl = Offset(center.x - w * 0.5f, center.y - d * 0.5f)
    val strokeColor = if (selected) CanvasSelectionHighlight else fillBase.copy(alpha = 0.85f)
    val fillColor = if (selected) CanvasSelectionHighlight.copy(alpha = 0.25f) else accent.copy(alpha = 0.22f)

    rotate(degrees = item.rotationDeg.toFloat(), pivot = center) {
        drawRect(color = fillColor, topLeft = tl, size = Size(w, d))
        drawRect(
            color = strokeColor,
            topLeft = tl,
            size = Size(w, d),
            style = Stroke(width = if (selected) 3.4f else 2f)
        )

        when (item.resolvedKind()) {
            FurnitureKind.SOFA -> {
                val backH = d * 0.26f
                drawLine(strokeColor, Offset(tl.x, tl.y + backH), Offset(tl.x + w, tl.y + backH), 2f)
                drawLine(strokeColor, Offset(tl.x + w * 0.14f, tl.y + backH), Offset(tl.x + w * 0.14f, tl.y + d), 1.8f)
                drawLine(strokeColor, Offset(tl.x + w * 0.86f, tl.y + backH), Offset(tl.x + w * 0.86f, tl.y + d), 1.8f)
                drawLine(strokeColor.copy(alpha = 0.6f), Offset(center.x, tl.y + backH), Offset(center.x, tl.y + d), 1.5f)
            }
            FurnitureKind.BED -> {
                val pW = w * 0.36f
                val pH = d * 0.20f
                drawRect(strokeColor, Offset(tl.x + w * 0.08f, tl.y + d * 0.08f), Size(pW, pH), style = Stroke(1.8f))
                drawRect(strokeColor, Offset(tl.x + w * 0.56f, tl.y + d * 0.08f), Size(pW, pH), style = Stroke(1.8f))
                drawLine(strokeColor, Offset(tl.x, tl.y + d * 0.36f), Offset(tl.x + w, tl.y + d * 0.36f), 2f)
            }
            FurnitureKind.BATHTUB -> {
                val inset = min(w, d) * 0.14f
                drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(tl.x + inset, tl.y + inset),
                    size = Size(w - inset * 2f, d - inset * 2f),
                    cornerRadius = CornerRadius(inset * 1.4f),
                    style = Stroke(1.8f)
                )
            }
            FurnitureKind.COUNTER -> {
                drawRect(
                    color = strokeColor,
                    topLeft = Offset(center.x - w * 0.15f, tl.y + d * 0.2f),
                    size = Size(w * 0.30f, d * 0.6f),
                    style = Stroke(1.8f)
                )
            }
            FurnitureKind.WARDROBE -> {
                drawLine(strokeColor.copy(alpha = 0.65f), tl, Offset(tl.x + w, tl.y + d), 1.5f)
                drawLine(strokeColor.copy(alpha = 0.65f), Offset(tl.x + w, tl.y), Offset(tl.x, tl.y + d), 1.5f)
            }
            FurnitureKind.PLANT -> {
                drawCircle(
                    color = Color(0xFF4FB37A).copy(alpha = 0.45f),
                    radius = min(w, d) * 0.46f,
                    center = center
                )
                drawCircle(
                    color = Color(0xFF4FB37A),
                    radius = min(w, d) * 0.46f,
                    center = center,
                    style = Stroke(2f)
                )
            }
            else -> {
                drawLine(strokeColor.copy(alpha = 0.35f), Offset(tl.x, center.y), Offset(tl.x + w, center.y), 1.2f)
            }
        }
    }
}
