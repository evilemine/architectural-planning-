package com.example.data

import com.example.model.FloorPlanProject
import com.example.model.FloorPlanTemplate
import com.example.model.FurnitureItem
import com.example.model.OpeningItem
import com.example.model.RoomLabelItem
import com.example.model.UnitSystem
import com.example.model.WallItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class FloorPlanRepository(
    private val dao: FloorPlanDao
) {
    fun observeFloorPlans(): Flow<List<FloorPlanProject>> =
        dao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun getOrSeedInitialProject(): FloorPlanProject {
        val existing = dao.getMostRecent()
        if (existing != null) {
            return existing.toDomain()
        }
        val starter = FloorPlanTemplate.COURTYARD_LOFT.buildProject("local")
            .copy(
                id = UUID.randomUUID().toString(),
                createdAtMillis = System.currentTimeMillis(),
                updatedAtMillis = System.currentTimeMillis()
            )
        dao.upsert(starter.toEntity())
        return starter
    }

    suspend fun createFloorPlan(project: FloorPlanProject): Result<FloorPlanProject> = runCatching {
        val now = System.currentTimeMillis()
        val clean = project.copy(
            id = project.id.ifBlank { UUID.randomUUID().toString() },
            name = project.name.trim().ifBlank { "Untitled Plan" }.take(80),
            unitSystem = UnitSystem.fromRaw(project.unitSystem).name,
            wallHeightMeters = project.wallHeightMeters.coerceIn(1.5, 6.0),
            wallThicknessMeters = project.wallThicknessMeters.coerceIn(0.05, 0.6),
            floorThicknessMeters = project.floorThicknessMeters.coerceIn(0.05, 0.5),
            gridSpacingMeters = project.gridSpacingMeters.coerceIn(0.1, 2.0),
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsert(clean.toEntity())
        clean
    }

    suspend fun saveFloorPlan(project: FloorPlanProject): Result<FloorPlanProject> = runCatching {
        val now = System.currentTimeMillis()
        val clean = project.copy(
            id = project.id.ifBlank { UUID.randomUUID().toString() },
            name = project.name.trim().ifBlank { "Untitled Plan" }.take(80),
            unitSystem = UnitSystem.fromRaw(project.unitSystem).name,
            wallHeightMeters = project.wallHeightMeters.coerceIn(1.5, 6.0),
            wallThicknessMeters = project.wallThicknessMeters.coerceIn(0.05, 0.6),
            floorThicknessMeters = project.floorThicknessMeters.coerceIn(0.05, 0.5),
            gridSpacingMeters = project.gridSpacingMeters.coerceIn(0.1, 2.0),
            updatedAtMillis = now
        )
        dao.upsert(clean.toEntity())
        clean
    }

    suspend fun renameFloorPlan(planId: String, newName: String): Result<Unit> = runCatching {
        val clean = newName.trim().ifBlank { "Untitled Plan" }.take(80)
        dao.rename(planId, clean, System.currentTimeMillis())
    }

    suspend fun deleteFloorPlan(planId: String): Result<Unit> = runCatching {
        dao.deleteById(planId)
    }

    private fun FloorPlanProject.toEntity(): FloorPlanEntity = FloorPlanEntity(
        id = id,
        name = name,
        unitSystem = unitSystem,
        wallHeightMeters = wallHeightMeters,
        wallThicknessMeters = wallThicknessMeters,
        floorThicknessMeters = floorThicknessMeters,
        gridSpacingMeters = gridSpacingMeters,
        wallsJson = encodeWalls(walls),
        openingsJson = encodeOpenings(openings),
        furnitureJson = encodeFurniture(furniture),
        roomsJson = encodeRooms(rooms),
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun FloorPlanEntity.toDomain(): FloorPlanProject = FloorPlanProject(
        id = id,
        userId = "local",
        name = name,
        unitSystem = unitSystem,
        wallHeightMeters = wallHeightMeters,
        wallThicknessMeters = wallThicknessMeters,
        floorThicknessMeters = floorThicknessMeters,
        gridSpacingMeters = gridSpacingMeters,
        walls = decodeWalls(wallsJson),
        openings = decodeOpenings(openingsJson),
        furniture = decodeFurniture(furnitureJson),
        rooms = decodeRooms(roomsJson),
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )

    private fun encodeWalls(list: List<WallItem>): String = JSONArray().apply {
        list.forEach { w ->
            put(JSONObject().apply {
                put("itemId", w.itemId)
                put("startX", w.startX)
                put("startY", w.startY)
                put("endX", w.endX)
                put("endY", w.endY)
                put("thickness", w.thickness)
                put("height", w.height)
            })
        }
    }.toString()

    private fun decodeWalls(raw: String): List<WallItem> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    WallItem(
                        itemId = o.optString("itemId"),
                        startX = o.optDouble("startX", 0.0),
                        startY = o.optDouble("startY", 0.0),
                        endX = o.optDouble("endX", 0.0),
                        endY = o.optDouble("endY", 0.0),
                        thickness = o.optDouble("thickness", 0.18),
                        height = o.optDouble("height", 2.8)
                    )
                )
            }
        }
    }

    private fun encodeOpenings(list: List<OpeningItem>): String = JSONArray().apply {
        list.forEach { o ->
            put(JSONObject().apply {
                put("itemId", o.itemId)
                put("wallId", o.wallId)
                put("kind", o.kind)
                put("offsetRatio", o.offsetRatio)
                put("width", o.width)
                put("height", o.height)
                put("sillHeight", o.sillHeight)
                put("flipSwing", o.flipSwing)
            })
        }
    }.toString()

    private fun decodeOpenings(raw: String): List<OpeningItem> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    OpeningItem(
                        itemId = o.optString("itemId"),
                        wallId = o.optString("wallId"),
                        kind = o.optString("kind", "DOOR"),
                        offsetRatio = o.optDouble("offsetRatio", 0.5),
                        width = o.optDouble("width", 0.9),
                        height = o.optDouble("height", 2.1),
                        sillHeight = o.optDouble("sillHeight", 0.0),
                        flipSwing = o.optBoolean("flipSwing", false)
                    )
                )
            }
        }
    }

    private fun encodeFurniture(list: List<FurnitureItem>): String = JSONArray().apply {
        list.forEach { f ->
            put(JSONObject().apply {
                put("itemId", f.itemId)
                put("kind", f.kind)
                put("label", f.label)
                put("x", f.x)
                put("y", f.y)
                put("width", f.width)
                put("depth", f.depth)
                put("height", f.height)
                put("rotationDeg", f.rotationDeg)
            })
        }
    }.toString()

    private fun decodeFurniture(raw: String): List<FurnitureItem> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    FurnitureItem(
                        itemId = o.optString("itemId"),
                        kind = o.optString("kind", "SOFA"),
                        label = o.optString("label", "Sofa"),
                        x = o.optDouble("x", 0.0),
                        y = o.optDouble("y", 0.0),
                        width = o.optDouble("width", 2.0),
                        depth = o.optDouble("depth", 0.9),
                        height = o.optDouble("height", 0.85),
                        rotationDeg = o.optDouble("rotationDeg", 0.0)
                    )
                )
            }
        }
    }

    private fun encodeRooms(list: List<RoomLabelItem>): String = JSONArray().apply {
        list.forEach { r ->
            put(JSONObject().apply {
                put("itemId", r.itemId)
                put("name", r.name)
                put("x", r.x)
                put("y", r.y)
                put("width", r.width)
                put("depth", r.depth)
                put("floorStyle", r.floorStyle)
            })
        }
    }.toString()

    private fun decodeRooms(raw: String): List<RoomLabelItem> {
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    RoomLabelItem(
                        itemId = o.optString("itemId"),
                        name = o.optString("name", "Room"),
                        x = o.optDouble("x", 0.0),
                        y = o.optDouble("y", 0.0),
                        width = o.optDouble("width", 4.0),
                        depth = o.optDouble("depth", 3.5),
                        floorStyle = o.optString("floorStyle", "OAK")
                    )
                )
            }
        }
    }
}
