package com.example.model

import kotlin.math.atan2
import kotlin.math.hypot

enum class UnitSystem(val shortLabel: String) {
    METRIC("m"),
    IMPERIAL("ft");

    companion object {
        fun fromRaw(raw: String?): UnitSystem =
            entries.firstOrNull { it.name == raw } ?: METRIC
    }
}

enum class OpeningKind(val displayName: String) {
    DOOR("Door"),
    WINDOW("Window");

    companion object {
        fun fromRaw(raw: String?): OpeningKind =
            entries.firstOrNull { it.name == raw } ?: DOOR
    }
}

enum class FurnitureKind(
    val displayName: String,
    val defaultWidth: Double,
    val defaultDepth: Double,
    val defaultHeight: Double
) {
    SOFA("Sofa", 2.1, 0.9, 0.85),
    BED("Bed", 1.8, 2.1, 0.65),
    TABLE("Dining Table", 1.6, 0.95, 0.76),
    DESK("Work Desk", 1.4, 0.7, 0.75),
    CHAIR("Chair", 0.55, 0.55, 0.85),
    COUNTER("Kitchen Counter", 2.2, 0.65, 0.92),
    BATHTUB("Bathtub", 1.7, 0.8, 0.58),
    WARDROBE("Wardrobe", 1.5, 0.6, 2.1),
    PLANT("Planter", 0.5, 0.5, 1.15);

    companion object {
        fun fromRaw(raw: String?): FurnitureKind =
            entries.firstOrNull { it.name == raw } ?: SOFA
    }
}

enum class FloorStyle(val displayName: String, val hexColor: Long) {
    OAK("Warm Oak", 0xFFC8A67D),
    CONCRETE("Polished Concrete", 0xFF9EA6B0),
    TILE("Slate Tile", 0xFF7D8B99),
    MARBLE("Ivory Stone", 0xFFE3DDD1),
    CARPET("Sand Carpet", 0xFFC5B9A5);

    companion object {
        fun fromRaw(raw: String?): FloorStyle =
            entries.firstOrNull { it.name == raw } ?: OAK
    }
}

enum class DraftingTool(val label: String) {
    SELECT("Select"),
    WALL("Wall"),
    ROOM("Room"),
    DOOR("Door"),
    WINDOW("Window"),
    FURNITURE("Furniture"),
    PAN("Pan")
}

enum class ExportFormat3D(
    val title: String,
    val extension: String,
    val mimeType: String,
    val subtitle: String
) {
    OBJ(
        title = "Wavefront OBJ",
        extension = "obj",
        mimeType = "text/plain",
        subtitle = "Universal mesh for Blender, SketchUp, Rhino & CAD"
    ),
    GLTF(
        title = "glTF 2.0",
        extension = "gltf",
        mimeType = "model/gltf+json",
        subtitle = "Self-contained PBR materials for 3D & Web viewers"
    ),
    STL(
        title = "STL Mesh",
        extension = "stl",
        mimeType = "application/sla",
        subtitle = "Triangulated architectural solid for 3D printing"
    )
}

data class WallItem(
    val itemId: String = "",
    val startX: Double = 0.0,
    val startY: Double = 0.0,
    val endX: Double = 0.0,
    val endY: Double = 0.0,
    val thickness: Double = 0.18,
    val height: Double = 2.8
) {
    fun lengthMeters(): Double = hypot(endX - startX, endY - startY)
    fun angleRad(): Double = atan2(endY - startY, endX - startX)
}

data class OpeningItem(
    val itemId: String = "",
    val wallId: String = "",
    val kind: String = OpeningKind.DOOR.name,
    val offsetRatio: Double = 0.5,
    val width: Double = 0.9,
    val height: Double = 2.1,
    val sillHeight: Double = 0.0,
    val flipSwing: Boolean = false
) {
    fun resolvedKind(): OpeningKind = OpeningKind.fromRaw(kind)
}

data class FurnitureItem(
    val itemId: String = "",
    val kind: String = FurnitureKind.SOFA.name,
    val label: String = "Sofa",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val width: Double = 2.1,
    val depth: Double = 0.9,
    val height: Double = 0.85,
    val rotationDeg: Double = 0.0
) {
    fun resolvedKind(): FurnitureKind = FurnitureKind.fromRaw(kind)
}

data class RoomLabelItem(
    val itemId: String = "",
    val name: String = "Living Room",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val width: Double = 4.0,
    val depth: Double = 3.5,
    val floorStyle: String = FloorStyle.OAK.name
) {
    fun resolvedFloorStyle(): FloorStyle = FloorStyle.fromRaw(floorStyle)
    fun areaSqMeters(): Double = width * depth
}

data class FloorPlanProject(
    val id: String = "",
    val userId: String = "local",
    val name: String = "Untitled Plan",
    val unitSystem: String = UnitSystem.METRIC.name,
    val wallHeightMeters: Double = 2.8,
    val wallThicknessMeters: Double = 0.18,
    val floorThicknessMeters: Double = 0.15,
    val gridSpacingMeters: Double = 0.5,
    val walls: List<WallItem> = emptyList(),
    val openings: List<OpeningItem> = emptyList(),
    val furniture: List<FurnitureItem> = emptyList(),
    val rooms: List<RoomLabelItem> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun resolvedUnits(): UnitSystem = UnitSystem.fromRaw(unitSystem)

    fun totalFloorAreaSqMeters(): Double {
        if (rooms.isNotEmpty()) {
            return rooms.sumOf { it.areaSqMeters() }
        }
        if (walls.isEmpty()) return 0.0
        val minX = walls.minOf { minOf(it.startX, it.endX) }
        val maxX = walls.maxOf { maxOf(it.startX, it.endX) }
        val minY = walls.minOf { minOf(it.startY, it.endY) }
        val maxY = walls.maxOf { maxOf(it.startY, it.endY) }
        return ((maxX - minX) * (maxY - minY)).coerceAtLeast(0.0)
    }

    fun formatLength(meters: Double): String {
        return when (resolvedUnits()) {
            UnitSystem.METRIC -> String.format("%.2f m", meters)
            UnitSystem.IMPERIAL -> {
                val feet = meters * 3.28084
                String.format("%.1f ft", feet)
            }
        }
    }

    fun formatArea(sqMeters: Double): String {
        return when (resolvedUnits()) {
            UnitSystem.METRIC -> String.format("%.1f m²", sqMeters)
            UnitSystem.IMPERIAL -> String.format("%.0f sq ft", sqMeters * 10.7639)
        }
    }
}

sealed interface SelectedElement {
    data class Wall(val itemId: String) : SelectedElement
    data class Opening(val itemId: String) : SelectedElement
    data class Furniture(val itemId: String) : SelectedElement
    data class Room(val itemId: String) : SelectedElement
}
