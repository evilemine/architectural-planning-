package com.example.mesh

import com.example.model.ExportFormat3D
import kotlin.math.sqrt

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float) = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun normalized(): Vec3 {
        val len = sqrt(x * x + y * y + z * z)
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }
}

enum class MeshCategory {
    FLOOR,
    WALL,
    OPENING,
    FURNITURE
}

enum class MeshMaterial(
    val materialKey: String,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float = 1f,
    val roughness: Float = 0.78f,
    val metallic: Float = 0.05f
) {
    PLASTER_WALL("Wall_Plaster", 0.92f, 0.91f, 0.87f, 1f, 0.85f, 0.0f),
    WALL_CAP("Wall_TopCap", 0.78f, 0.82f, 0.88f, 1f, 0.75f, 0.05f),
    PLINTH_BASE("Foundation_Plinth", 0.24f, 0.28f, 0.34f, 1f, 0.85f, 0.1f),
    FLOOR_OAK("Floor_Oak", 0.78f, 0.65f, 0.49f, 1f, 0.68f, 0.02f),
    FLOOR_CONCRETE("Floor_Concrete", 0.62f, 0.65f, 0.69f, 1f, 0.80f, 0.05f),
    FLOOR_TILE("Floor_Tile", 0.49f, 0.55f, 0.60f, 1f, 0.55f, 0.08f),
    FLOOR_MARBLE("Floor_Marble", 0.89f, 0.87f, 0.82f, 1f, 0.35f, 0.05f),
    FLOOR_CARPET("Floor_Carpet", 0.77f, 0.73f, 0.65f, 1f, 0.95f, 0.0f),
    DOOR_TIMBER("Door_Timber", 0.64f, 0.42f, 0.24f, 1f, 0.60f, 0.04f),
    WINDOW_FRAME("Window_Frame", 0.20f, 0.25f, 0.32f, 1f, 0.45f, 0.35f),
    WINDOW_GLASS("Window_Glass", 0.46f, 0.78f, 0.92f, 0.52f, 0.12f, 0.15f),
    FURN_FABRIC("Furniture_Fabric", 0.35f, 0.49f, 0.62f, 1f, 0.90f, 0.0f),
    FURN_WOOD("Furniture_Wood", 0.69f, 0.52f, 0.35f, 1f, 0.62f, 0.03f),
    FURN_METAL("Furniture_Metal", 0.30f, 0.35f, 0.41f, 1f, 0.40f, 0.65f),
    FURN_CERAMIC("Furniture_Ceramic", 0.94f, 0.95f, 0.96f, 1f, 0.25f, 0.05f),
    FURN_FOLIAGE("Furniture_Foliage", 0.29f, 0.62f, 0.44f, 1f, 0.80f, 0.0f),
    FURN_PILLOW("Furniture_Linen", 0.94f, 0.92f, 0.88f, 1f, 0.92f, 0.0f)
}

data class MeshQuad(
    val v0: Vec3,
    val v1: Vec3,
    val v2: Vec3,
    val v3: Vec3,
    val normal: Vec3,
    val material: MeshMaterial,
    val category: MeshCategory,
    val groupName: String
) {
    fun center(): Vec3 = Vec3(
        (v0.x + v1.x + v2.x + v3.x) * 0.25f,
        (v0.y + v1.y + v2.y + v3.y) * 0.25f,
        (v0.z + v1.z + v2.z + v3.z) * 0.25f
    )
}

data class Scene3DMesh(
    val quads: List<MeshQuad>,
    val minBounds: Vec3,
    val maxBounds: Vec3
) {
    val vertexCount: Int get() = quads.size * 4
    val triangleCount: Int get() = quads.size * 2
    val widthMeters: Float get() = (maxBounds.x - minBounds.x).coerceAtLeast(0f)
    val heightMeters: Float get() = (maxBounds.y - minBounds.y).coerceAtLeast(0f)
    val depthMeters: Float get() = (maxBounds.z - minBounds.z).coerceAtLeast(0f)
    val center: Vec3
        get() = Vec3(
            (minBounds.x + maxBounds.x) * 0.5f,
            (minBounds.y + maxBounds.y) * 0.5f,
            (minBounds.z + maxBounds.z) * 0.5f
        )
}

data class Export3DOptions(
    val format: ExportFormat3D = ExportFormat3D.GLTF,
    val includeWalls: Boolean = true,
    val includeOpenings: Boolean = true,
    val includeFloorSlab: Boolean = true,
    val includeFurniture: Boolean = true,
    val wallHeightOverrideMeters: Double? = null,
    val floorThicknessOverrideMeters: Double? = null,
    val stlScaleMillimetersPerMeter: Float = 10f // 10mm/m = 1:100 architectural scale model
)

data class ExportedModelResult(
    val fileName: String,
    val format: ExportFormat3D,
    val content: String,
    val vertexCount: Int,
    val triangleCount: Int,
    val byteSize: Int,
    val widthMeters: Float,
    val depthMeters: Float,
    val heightMeters: Float
)
