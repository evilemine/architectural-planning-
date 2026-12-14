package com.example.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.mesh.FloorPlanMeshBuilder
import com.example.mesh.MeshQuad
import com.example.mesh.Vec3
import com.example.model.FloorPlanProject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

private enum class CameraPreset(val label: String, val azimuth: Float, val elevation: Float, val zoom: Float) {
    ISO("Isometric", 38f, 34f, 1.0f),
    CORNER("Perspective", 132f, 24f, 1.15f),
    TOP("Top Cutaway", 0f, 78f, 1.05f),
    FRONT("Elevation", 90f, 16f, 1.1f)
}

private data class ProjectedFace(
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val p3: Offset,
    val depth: Float,
    val fillColor: Color,
    val edgeColor: Color
)

@Composable
fun Architectural3DCanvas(
    project: FloorPlanProject,
    showFurniture: Boolean,
    showFloorSlab: Boolean,
    wireframe: Boolean,
    onToggleFurniture: () -> Unit,
    onToggleFloor: () -> Unit,
    onToggleWireframe: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scene = remember(project, showFurniture, showFloorSlab) {
        FloorPlanMeshBuilder.buildScene(
            project = project,
            includeWalls = true,
            includeOpenings = true,
            includeFloorSlab = showFloorSlab,
            includeFurniture = showFurniture
        )
    }

    var azimuthDeg by remember { mutableFloatStateOf(38f) }
    var elevationDeg by remember { mutableFloatStateOf(34f) }
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }

    val bgTop = MaterialTheme.colorScheme.background
    val bgBottom = MaterialTheme.colorScheme.surfaceContainer
    val wireColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
    ) {
        if (scene.quads.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Draw walls or rooms in 2D Draft to preview your 3D model.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("architectural_3d_canvas")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    val zoom = event.calculateZoom()
                                    zoomFactor = (zoomFactor * zoom).coerceIn(0.45f, 2.8f)
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val change = pressed.first()
                                    val delta = change.position - change.previousPosition
                                    azimuthDeg = (azimuthDeg - delta.x * 0.42f) % 360f
                                    elevationDeg = (elevationDeg + delta.y * 0.35f).coerceIn(10f, 84f)
                                    change.consume()
                                }
                            }
                        }
                    }
            ) {
                val center = scene.center
                val span = max(4f, hypot(scene.widthMeters, scene.depthMeters))
                val camDist = span * 1.85f
                val azRad = (azimuthDeg * PI / 180.0).toFloat()
                val elRad = (elevationDeg * PI / 180.0).toFloat()

                val cosAz = cos(azRad)
                val sinAz = sin(azRad)
                val cosEl = cos(elRad)
                val sinEl = sin(elRad)

                // Camera basis vectors (orbiting around scene center)
                val camPos = Vec3(
                    center.x + camDist * cosEl * sinAz,
                    center.y + camDist * sinEl,
                    center.z + camDist * cosEl * cosAz
                )
                val forward = (center - camPos).normalized()
                val worldUp = Vec3(0f, 1f, 0f)
                val right = forward.cross(worldUp).normalized()
                val up = right.cross(forward).normalized()

                val focal = minOf(size.width, size.height) * 1.15f * zoomFactor
                val cxScreen = size.width * 0.5f
                val cyScreen = size.height * 0.52f

                val sunDir = Vec3(0.48f, 0.78f, 0.38f).normalized()
                val fillDir = Vec3(-0.55f, 0.30f, -0.60f).normalized()

                fun projectPoint(v: Vec3): Pair<Offset, Float>? {
                    val rel = v - camPos
                    val zCam = rel.dot(forward)
                    if (zCam <= 0.15f) return null
                    val xCam = rel.dot(right)
                    val yCam = rel.dot(up)
                    val sx = cxScreen + (xCam / zCam) * focal
                    val sy = cyScreen - (yCam / zCam) * focal
                    return Offset(sx, sy) to zCam
                }

                // Draw subtle 3D reference ground grid around model
                val gridExtent = (span * 0.75f).toInt().coerceIn(5, 16)
                val gridY = scene.minBounds.y
                val gridLineColor = Color(0xFF4CC9F0).copy(alpha = 0.12f)
                for (i in -gridExtent..gridExtent) {
                    val gx = center.x + i
                    val gz = center.z + i
                    val a1 = projectPoint(Vec3(gx, gridY, center.z - gridExtent))
                    val b1 = projectPoint(Vec3(gx, gridY, center.z + gridExtent))
                    if (a1 != null && b1 != null) {
                        drawLine(gridLineColor, a1.first, b1.first, strokeWidth = 1.1f)
                    }
                    val a2 = projectPoint(Vec3(center.x - gridExtent, gridY, gz))
                    val b2 = projectPoint(Vec3(center.x + gridExtent, gridY, gz))
                    if (a2 != null && b2 != null) {
                        drawLine(gridLineColor, a2.first, b2.first, strokeWidth = 1.1f)
                    }
                }

                // Transform, backface-cull opaque faces, shade, and depth-sort quads
                val faces = ArrayList<ProjectedFace>(scene.quads.size)
                for (q: MeshQuad in scene.quads) {
                    val faceCenter = q.center()
                    val viewVec = (camPos - faceCenter).normalized()
                    val facing = q.normal.dot(viewVec)
                    // Cull backfaces for opaque solids (keep transparent glass visible from both sides)
                    if (q.material.a >= 0.99f && facing < -0.02f) continue

                    val p0 = projectPoint(q.v0) ?: continue
                    val p1 = projectPoint(q.v1) ?: continue
                    val p2 = projectPoint(q.v2) ?: continue
                    val p3 = projectPoint(q.v3) ?: continue

                    val avgDepth = (p0.second + p1.second + p2.second + p3.second) * 0.25f

                    val sunDot = max(0f, q.normal.dot(sunDir))
                    val fillDot = max(0f, q.normal.dot(fillDir))
                    val hemiUp = (q.normal.y * 0.5f + 0.5f)
                    val lightIntensity = (0.34f + 0.50f * sunDot + 0.14f * fillDot + 0.10f * hemiUp)
                        .coerceIn(0.25f, 1.08f)

                    val r = (q.material.r * lightIntensity).coerceIn(0f, 1f)
                    val g = (q.material.g * lightIntensity).coerceIn(0f, 1f)
                    val b = (q.material.b * lightIntensity).coerceIn(0f, 1f)
                    val fillCol = Color(r, g, b, q.material.a)
                    val edgeCol = if (wireframe) {
                        wireColor.copy(alpha = 0.85f)
                    } else {
                        Color(
                            (r * 0.72f).coerceIn(0f, 1f),
                            (g * 0.72f).coerceIn(0f, 1f),
                            (b * 0.72f).coerceIn(0f, 1f),
                            minOf(1f, q.material.a + 0.25f)
                        )
                    }

                    faces += ProjectedFace(
                        p0 = p0.first,
                        p1 = p1.first,
                        p2 = p2.first,
                        p3 = p3.first,
                        depth = avgDepth,
                        fillColor = fillCol,
                        edgeColor = edgeCol
                    )
                }

                // Painter's algorithm: draw farthest quads first
                faces.sortByDescending { it.depth }

                val path = Path()
                for (f in faces) {
                    path.reset()
                    path.moveTo(f.p0.x, f.p0.y)
                    path.lineTo(f.p1.x, f.p1.y)
                    path.lineTo(f.p2.x, f.p2.y)
                    path.lineTo(f.p3.x, f.p3.y)
                    path.close()

                    if (!wireframe) {
                        drawPath(path = path, color = f.fillColor, style = Fill)
                    }
                    drawPath(
                        path = path,
                        color = f.edgeColor,
                        style = Stroke(width = if (wireframe) 1.6f else 0.9f)
                    )
                }
            }
        }

        // Top-Left Mesh Diagnostics Pill
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Text(
                text = "3D MESH · ${scene.triangleCount} TRIS · DRAG TO ORBIT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Bottom Floating Camera Presets & Display Layer Toggles
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Camera angle preset pills
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CameraPreset.entries.forEach { preset ->
                    Surface(
                        onClick = {
                            azimuthDeg = preset.azimuth
                            elevationDeg = preset.elevation
                            zoomFactor = preset.zoom
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Layer toggles
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showFloorSlab,
                    onClick = onToggleFloor,
                    label = { Text("Floor", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                FilterChip(
                    selected = showFurniture,
                    onClick = onToggleFurniture,
                    label = { Text("Furniture", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                FilterChip(
                    selected = wireframe,
                    onClick = onToggleWireframe,
                    label = { Text("Wireframe", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            }
        }
    }
}
