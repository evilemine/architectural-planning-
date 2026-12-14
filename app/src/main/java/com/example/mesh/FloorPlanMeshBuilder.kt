package com.example.mesh

import com.example.model.FloorPlanProject
import com.example.model.FloorStyle
import com.example.model.FurnitureItem
import com.example.model.FurnitureKind
import com.example.model.OpeningItem
import com.example.model.OpeningKind
import com.example.model.WallItem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object FloorPlanMeshBuilder {

    fun buildScene(
        project: FloorPlanProject,
        includeWalls: Boolean = true,
        includeOpenings: Boolean = true,
        includeFloorSlab: Boolean = true,
        includeFurniture: Boolean = true,
        wallHeightOverride: Double? = null,
        floorThicknessOverride: Double? = null
    ): Scene3DMesh {
        val quads = mutableListOf<MeshQuad>()
        val floorThick = (floorThicknessOverride ?: project.floorThicknessMeters).toFloat().coerceIn(0.05f, 0.5f)
        val defaultWallH = (wallHeightOverride ?: project.wallHeightMeters).toFloat().coerceIn(1.5f, 6.0f)

        // 1. Floor Slabs & Foundation Plinth
        if (includeFloorSlab) {
            buildFloorGeometry(project, floorThick, quads)
        }

        // 2. Walls & Parametric Door/Window Cutouts
        if (includeWalls) {
            val openingsByWall = project.openings.groupBy { it.wallId }
            project.walls.forEachIndexed { idx, wall ->
                val wallH = (wallHeightOverride ?: wall.height).toFloat().coerceIn(1.5f, 6.0f)
                val wallOpenings = if (includeOpenings) {
                    openingsByWall[wall.itemId].orEmpty()
                } else {
                    emptyList()
                }
                buildWallWithOpenings(
                    wall = wall,
                    wallIndex = idx + 1,
                    wallHeight = wallH,
                    openings = wallOpenings,
                    includeOpeningTrim = includeOpenings,
                    out = quads
                )
            }
        }

        // 3. Multi-Part 3D Furniture Extrusions
        if (includeFurniture) {
            project.furniture.forEachIndexed { idx, item ->
                buildFurnitureMesh(item, idx + 1, quads)
            }
        }

        if (quads.isEmpty()) {
            return Scene3DMesh(
                quads = emptyList(),
                minBounds = Vec3(0f, 0f, 0f),
                maxBounds = Vec3(0f, 0f, 0f)
            )
        }

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (q in quads) {
            val verts = arrayOf(q.v0, q.v1, q.v2, q.v3)
            for (v in verts) {
                minX = min(minX, v.x)
                minY = min(minY, v.y)
                minZ = min(minZ, v.z)
                maxX = max(maxX, v.x)
                maxY = max(maxY, v.y)
                maxZ = max(maxZ, v.z)
            }
        }

        return Scene3DMesh(
            quads = quads,
            minBounds = Vec3(minX, minY, minZ),
            maxBounds = Vec3(maxX, maxY, maxZ)
        )
    }

    private fun buildFloorGeometry(
        project: FloorPlanProject,
        floorThick: Float,
        out: MutableList<MeshQuad>
    ) {
        val rooms = project.rooms
        if (rooms.isNotEmpty()) {
            rooms.forEachIndexed { idx, room ->
                val mat = when (room.resolvedFloorStyle()) {
                    FloorStyle.OAK -> MeshMaterial.FLOOR_OAK
                    FloorStyle.CONCRETE -> MeshMaterial.FLOOR_CONCRETE
                    FloorStyle.TILE -> MeshMaterial.FLOOR_TILE
                    FloorStyle.MARBLE -> MeshMaterial.FLOOR_MARBLE
                    FloorStyle.CARPET -> MeshMaterial.FLOOR_CARPET
                }
                val cx = (room.x + room.width * 0.5).toFloat()
                val cz = (room.y + room.depth * 0.5).toFloat()
                addOrientedBox(
                    cx = cx,
                    cy = -floorThick * 0.5f,
                    cz = cz,
                    sx = room.width.toFloat().coerceAtLeast(0.2f),
                    sy = floorThick,
                    sz = room.depth.toFloat().coerceAtLeast(0.2f),
                    yawRad = 0f,
                    material = mat,
                    topMaterial = mat,
                    category = MeshCategory.FLOOR,
                    groupName = "Floor_Room_${idx + 1}",
                    out = out
                )
            }
        }

        // Architectural base plinth encompassing walls & rooms
        val allX = buildList {
            project.walls.forEach { add(it.startX); add(it.endX) }
            project.rooms.forEach { add(it.x); add(it.x + it.width) }
            project.furniture.forEach { add(it.x - it.width * 0.5); add(it.x + it.width * 0.5) }
        }
        val allZ = buildList {
            project.walls.forEach { add(it.startY); add(it.endY) }
            project.rooms.forEach { add(it.y); add(it.y + it.depth) }
            project.furniture.forEach { add(it.y - it.depth * 0.5); add(it.y + it.depth * 0.5) }
        }
        if (allX.isNotEmpty() && allZ.isNotEmpty()) {
            val minX = allX.min().toFloat() - 0.18f
            val maxX = allX.max().toFloat() + 0.18f
            val minZ = allZ.min().toFloat() - 0.18f
            val maxZ = allZ.max().toFloat() + 0.18f
            val w = (maxX - minX).coerceAtLeast(0.5f)
            val d = (maxZ - minZ).coerceAtLeast(0.5f)
            val baseHeight = if (rooms.isEmpty()) floorThick else 0.06f
            val baseCenterY = if (rooms.isEmpty()) -floorThick * 0.5f else -floorThick - baseHeight * 0.5f
            val baseMat = if (rooms.isEmpty()) MeshMaterial.FLOOR_CONCRETE else MeshMaterial.PLINTH_BASE
            addOrientedBox(
                cx = (minX + maxX) * 0.5f,
                cy = baseCenterY,
                cz = (minZ + maxZ) * 0.5f,
                sx = w,
                sy = baseHeight,
                sz = d,
                yawRad = 0f,
                material = baseMat,
                topMaterial = baseMat,
                category = MeshCategory.FLOOR,
                groupName = "Floor_Foundation_Plinth",
                out = out
            )
        }
    }

    private fun buildWallWithOpenings(
        wall: WallItem,
        wallIndex: Int,
        wallHeight: Float,
        openings: List<OpeningItem>,
        includeOpeningTrim: Boolean,
        out: MutableList<MeshQuad>
    ) {
        val dx = (wall.endX - wall.startX).toFloat()
        val dz = (wall.endY - wall.startY).toFloat()
        val length = hypot(dx, dz)
        if (length < 0.05f) return

        val dirX = dx / length
        val dirZ = dz / length
        val yawRad = kotlin.math.atan2(dz, dx)
        val thick = wall.thickness.toFloat().coerceIn(0.05f, 0.6f)
        val groupName = "Wall_$wallIndex"

        if (openings.isEmpty()) {
            addWallSegmentBox(
                wall = wall,
                dirX = dirX,
                dirZ = dirZ,
                yawRad = yawRad,
                tStart = 0f,
                tEnd = length,
                yBottom = 0f,
                yTop = wallHeight,
                thickness = thick,
                groupName = groupName,
                out = out
            )
            return
        }

        // Convert openings to non-overlapping linear intervals [s0, s1] along the wall
        data class OpeningSpan(val start: Float, val end: Float, val item: OpeningItem)

        val sortedSpans = openings.mapNotNull { opening ->
            val center = (opening.offsetRatio.toFloat().coerceIn(0.08f, 0.92f)) * length
            val halfW = (opening.width.toFloat().coerceIn(0.35f, max(0.35f, length - 0.12f))) * 0.5f
            val s0 = (center - halfW).coerceIn(0.04f, length - 0.04f)
            val s1 = (center + halfW).coerceIn(s0 + 0.05f, length - 0.02f)
            if (s1 - s0 >= 0.2f) OpeningSpan(s0, s1, opening) else null
        }.sortedBy { it.start }

        var cursor = 0f
        for (span in sortedSpans) {
            val s0 = max(cursor, span.start)
            val s1 = max(s0, span.end)
            if (s0 - cursor > 0.02f) {
                // Full-height solid pier before opening
                addWallSegmentBox(
                    wall, dirX, dirZ, yawRad,
                    tStart = cursor, tEnd = s0,
                    yBottom = 0f, yTop = wallHeight,
                    thickness = thick, groupName = groupName, out = out
                )
            }

            if (s1 - s0 > 0.1f) {
                val opening = span.item
                val isWindow = opening.resolvedKind() == OpeningKind.WINDOW
                val sill = if (isWindow) {
                    opening.sillHeight.toFloat().coerceIn(0.25f, wallHeight - 0.6f)
                } else {
                    0f
                }
                val openTop = (sill + opening.height.toFloat()).coerceIn(sill + 0.4f, wallHeight - 0.12f)

                // Lower sill wall (for windows)
                if (sill > 0.02f) {
                    addWallSegmentBox(
                        wall, dirX, dirZ, yawRad,
                        tStart = s0, tEnd = s1,
                        yBottom = 0f, yTop = sill,
                        thickness = thick, groupName = groupName, out = out
                    )
                }

                // Upper header lintel above door or window
                if (wallHeight - openTop > 0.02f) {
                    addWallSegmentBox(
                        wall, dirX, dirZ, yawRad,
                        tStart = s0, tEnd = s1,
                        yBottom = openTop, yTop = wallHeight,
                        thickness = thick, groupName = groupName, out = out
                    )
                }

                // 3D Door or Window architectural assembly inside cutout
                if (includeOpeningTrim) {
                    if (isWindow) {
                        buildWindowAssembly(
                            wall, dirX, dirZ, yawRad, s0, s1, sill, openTop, thick, out
                        )
                    } else {
                        buildDoorAssembly(
                            wall, dirX, dirZ, yawRad, s0, s1, openTop, thick, opening.flipSwing, out
                        )
                    }
                }
            }
            cursor = max(cursor, s1)
        }

        if (length - cursor > 0.02f) {
            addWallSegmentBox(
                wall, dirX, dirZ, yawRad,
                tStart = cursor, tEnd = length,
                yBottom = 0f, yTop = wallHeight,
                thickness = thick, groupName = groupName, out = out
            )
        }
    }

    private fun addWallSegmentBox(
        wall: WallItem,
        dirX: Float,
        dirZ: Float,
        yawRad: Float,
        tStart: Float,
        tEnd: Float,
        yBottom: Float,
        yTop: Float,
        thickness: Float,
        groupName: String,
        out: MutableList<MeshQuad>
    ) {
        val segLen = tEnd - tStart
        val segH = yTop - yBottom
        if (segLen < 0.01f || segH < 0.01f) return
        val midT = (tStart + tEnd) * 0.5f
        val cx = wall.startX.toFloat() + dirX * midT
        val cz = wall.startY.toFloat() + dirZ * midT
        addOrientedBox(
            cx = cx,
            cy = (yBottom + yTop) * 0.5f,
            cz = cz,
            sx = segLen,
            sy = segH,
            sz = thickness,
            yawRad = yawRad,
            material = MeshMaterial.PLASTER_WALL,
            topMaterial = MeshMaterial.WALL_CAP,
            category = MeshCategory.WALL,
            groupName = groupName,
            out = out
        )
    }

    private fun buildWindowAssembly(
        wall: WallItem,
        dirX: Float,
        dirZ: Float,
        yawRad: Float,
        s0: Float,
        s1: Float,
        sill: Float,
        top: Float,
        wallThick: Float,
        out: MutableList<MeshQuad>
    ) {
        val spanW = s1 - s0
        val spanH = top - sill
        val midT = (s0 + s1) * 0.5f
        val cx = wall.startX.toFloat() + dirX * midT
        val cz = wall.startY.toFloat() + dirZ * midT
        val frameThick = 0.06f
        val frameDepth = wallThick * 0.85f

        // Bottom & top window frame rails
        addOrientedBox(
            cx, sill + frameThick * 0.5f, cz, spanW, frameThick, frameDepth, yawRad,
            MeshMaterial.WINDOW_FRAME, MeshMaterial.WINDOW_FRAME, MeshCategory.OPENING, "Window_Frame", out
        )
        addOrientedBox(
            cx, top - frameThick * 0.5f, cz, spanW, frameThick, frameDepth, yawRad,
            MeshMaterial.WINDOW_FRAME, MeshMaterial.WINDOW_FRAME, MeshCategory.OPENING, "Window_Frame", out
        )

        // Left & right mullions
        val leftX = wall.startX.toFloat() + dirX * (s0 + frameThick * 0.5f)
        val leftZ = wall.startY.toFloat() + dirZ * (s0 + frameThick * 0.5f)
        addOrientedBox(
            leftX, (sill + top) * 0.5f, leftZ, frameThick, spanH, frameDepth, yawRad,
            MeshMaterial.WINDOW_FRAME, MeshMaterial.WINDOW_FRAME, MeshCategory.OPENING, "Window_Frame", out
        )
        val rightX = wall.startX.toFloat() + dirX * (s1 - frameThick * 0.5f)
        val rightZ = wall.startY.toFloat() + dirZ * (s1 - frameThick * 0.5f)
        addOrientedBox(
            rightX, (sill + top) * 0.5f, rightZ, frameThick, spanH, frameDepth, yawRad,
            MeshMaterial.WINDOW_FRAME, MeshMaterial.WINDOW_FRAME, MeshCategory.OPENING, "Window_Frame", out
        )

        // Glazing pane
        addOrientedBox(
            cx, (sill + top) * 0.5f, cz,
            (spanW - frameThick * 2f).coerceAtLeast(0.05f),
            (spanH - frameThick * 2f).coerceAtLeast(0.05f),
            0.03f,
            yawRad,
            MeshMaterial.WINDOW_GLASS, MeshMaterial.WINDOW_GLASS, MeshCategory.OPENING, "Window_Glass", out
        )
    }

    private fun buildDoorAssembly(
        wall: WallItem,
        dirX: Float,
        dirZ: Float,
        yawRad: Float,
        s0: Float,
        s1: Float,
        top: Float,
        wallThick: Float,
        flipSwing: Boolean,
        out: MutableList<MeshQuad>
    ) {
        val spanW = s1 - s0
        val jambW = 0.05f
        val frameDepth = wallThick + 0.02f

        // Left & right door jambs + top head frame
        val leftX = wall.startX.toFloat() + dirX * (s0 + jambW * 0.5f)
        val leftZ = wall.startY.toFloat() + dirZ * (s0 + jambW * 0.5f)
        addOrientedBox(
            leftX, top * 0.5f, leftZ, jambW, top, frameDepth, yawRad,
            MeshMaterial.DOOR_TIMBER, MeshMaterial.DOOR_TIMBER, MeshCategory.OPENING, "Door_Frame", out
        )
        val rightX = wall.startX.toFloat() + dirX * (s1 - jambW * 0.5f)
        val rightZ = wall.startY.toFloat() + dirZ * (s1 - jambW * 0.5f)
        addOrientedBox(
            rightX, top * 0.5f, rightZ, jambW, top, frameDepth, yawRad,
            MeshMaterial.DOOR_TIMBER, MeshMaterial.DOOR_TIMBER, MeshCategory.OPENING, "Door_Frame", out
        )
        val midT = (s0 + s1) * 0.5f
        addOrientedBox(
            wall.startX.toFloat() + dirX * midT, top - jambW * 0.5f, wall.startY.toFloat() + dirZ * midT,
            spanW, jambW, frameDepth, yawRad,
            MeshMaterial.DOOR_TIMBER, MeshMaterial.DOOR_TIMBER, MeshCategory.OPENING, "Door_Frame", out
        )

        // Ajar architectural 3D door leaf pivoted ~38° open for clear visual depth
        val leafLen = (spanW - jambW * 2f).coerceAtLeast(0.3f)
        val leafH = (top - jambW).coerceAtLeast(0.6f)
        val swingAngle = if (flipSwing) -0.68f else 0.68f
        val leafYaw = yawRad + swingAngle
        val hingeX = wall.startX.toFloat() + dirX * (s0 + jambW)
        val hingeZ = wall.startY.toFloat() + dirZ * (s0 + jambW)
        val leafCenterX = hingeX + cos(leafYaw) * (leafLen * 0.5f)
        val leafCenterZ = hingeZ + sin(leafYaw) * (leafLen * 0.5f)

        addOrientedBox(
            cx = leafCenterX,
            cy = leafH * 0.5f,
            cz = leafCenterZ,
            sx = leafLen,
            sy = leafH,
            sz = 0.045f,
            yawRad = leafYaw,
            material = MeshMaterial.DOOR_TIMBER,
            topMaterial = MeshMaterial.DOOR_TIMBER,
            category = MeshCategory.OPENING,
            groupName = "Door_Leaf",
            out = out
        )
    }

    private fun buildFurnitureMesh(
        item: FurnitureItem,
        index: Int,
        out: MutableList<MeshQuad>
    ) {
        val w = item.width.toFloat().coerceAtLeast(0.25f)
        val d = item.depth.toFloat().coerceAtLeast(0.25f)
        val h = item.height.toFloat().coerceAtLeast(0.25f)
        val cx = item.x.toFloat()
        val cz = item.y.toFloat()
        val yawRad = (item.rotationDeg * PI / 180.0).toFloat()
        val group = "Furniture_${item.resolvedKind().name}_$index"

        fun addLocalBox(
            lx: Float, ly: Float, lz: Float,
            sx: Float, sy: Float, sz: Float,
            mat: MeshMaterial
        ) {
            val cosY = cos(yawRad)
            val sinY = sin(yawRad)
            val wx = cx + lx * cosY - lz * sinY
            val wz = cz + lx * sinY + lz * cosY
            addOrientedBox(
                cx = wx, cy = ly, cz = wz,
                sx = sx, sy = sy, sz = sz,
                yawRad = yawRad,
                material = mat,
                topMaterial = mat,
                category = MeshCategory.FURNITURE,
                groupName = group,
                out = out
            )
        }

        when (item.resolvedKind()) {
            FurnitureKind.SOFA -> {
                val seatH = h * 0.46f
                val armW = (w * 0.12f).coerceIn(0.12f, 0.24f)
                val backD = (d * 0.24f).coerceIn(0.14f, 0.28f)
                // Seat cushion base
                addLocalBox(0f, seatH * 0.5f, backD * 0.35f, w - armW * 1.6f, seatH, d - backD * 0.7f, MeshMaterial.FURN_FABRIC)
                // Backrest
                addLocalBox(0f, h * 0.5f, -d * 0.5f + backD * 0.5f, w, h, backD, MeshMaterial.FURN_FABRIC)
                // Left & right armrests
                val armH = h * 0.70f
                addLocalBox(-w * 0.5f + armW * 0.5f, armH * 0.5f, 0f, armW, armH, d, MeshMaterial.FURN_FABRIC)
                addLocalBox(w * 0.5f - armW * 0.5f, armH * 0.5f, 0f, armW, armH, d, MeshMaterial.FURN_FABRIC)
            }

            FurnitureKind.BED -> {
                val baseH = h * 0.45f
                val mattressH = h * 0.40f
                val headH = max(h * 1.45f, 1.05f)
                // Frame + mattress
                addLocalBox(0f, baseH * 0.5f, 0.04f, w, baseH, d - 0.08f, MeshMaterial.FURN_WOOD)
                addLocalBox(0f, baseH + mattressH * 0.5f, 0.05f, w * 0.95f, mattressH, d * 0.90f, MeshMaterial.FURN_FABRIC)
                // Headboard
                addLocalBox(0f, headH * 0.5f, -d * 0.5f + 0.05f, w, headH, 0.10f, MeshMaterial.FURN_WOOD)
                // Dual pillows
                val pillowY = baseH + mattressH + 0.07f
                val pillowZ = -d * 0.5f + 0.34f
                addLocalBox(-w * 0.24f, pillowY, pillowZ, w * 0.38f, 0.14f, 0.40f, MeshMaterial.FURN_PILLOW)
                addLocalBox(w * 0.24f, pillowY, pillowZ, w * 0.38f, 0.14f, 0.40f, MeshMaterial.FURN_PILLOW)
            }

            FurnitureKind.TABLE, FurnitureKind.DESK -> {
                val topThick = 0.06f
                val legH = (h - topThick).coerceAtLeast(0.2f)
                val legW = 0.07f
                addLocalBox(0f, h - topThick * 0.5f, 0f, w, topThick, d, MeshMaterial.FURN_WOOD)
                val offX = w * 0.5f - legW
                val offZ = d * 0.5f - legW
                val legMat = if (item.resolvedKind() == FurnitureKind.DESK) MeshMaterial.FURN_METAL else MeshMaterial.FURN_WOOD
                addLocalBox(-offX, legH * 0.5f, -offZ, legW, legH, legW, legMat)
                addLocalBox(offX, legH * 0.5f, -offZ, legW, legH, legW, legMat)
                addLocalBox(-offX, legH * 0.5f, offZ, legW, legH, legW, legMat)
                addLocalBox(offX, legH * 0.5f, offZ, legW, legH, legW, legMat)
            }

            FurnitureKind.CHAIR -> {
                val seatH = h * 0.52f
                val legW = 0.05f
                addLocalBox(0f, seatH, 0f, w, 0.06f, d, MeshMaterial.FURN_WOOD)
                addLocalBox(0f, seatH + (h - seatH) * 0.5f, -d * 0.5f + 0.04f, w, h - seatH, 0.06f, MeshMaterial.FURN_WOOD)
                val ox = w * 0.5f - legW
                val oz = d * 0.5f - legW
                addLocalBox(-ox, seatH * 0.5f, -oz, legW, seatH, legW, MeshMaterial.FURN_METAL)
                addLocalBox(ox, seatH * 0.5f, -oz, legW, seatH, legW, MeshMaterial.FURN_METAL)
                addLocalBox(-ox, seatH * 0.5f, oz, legW, seatH, legW, MeshMaterial.FURN_METAL)
                addLocalBox(ox, seatH * 0.5f, oz, legW, seatH, legW, MeshMaterial.FURN_METAL)
            }

            FurnitureKind.COUNTER -> {
                val topH = 0.06f
                val baseH = (h - topH).coerceAtLeast(0.4f)
                addLocalBox(0f, baseH * 0.5f, 0f, w * 0.98f, baseH, d * 0.94f, MeshMaterial.FURN_WOOD)
                addLocalBox(0f, baseH + topH * 0.5f, 0f, w, topH, d, MeshMaterial.FURN_CERAMIC)
                addLocalBox(0f, h + 0.09f, -d * 0.5f + 0.025f, w, 0.18f, 0.05f, MeshMaterial.FURN_CERAMIC)
            }

            FurnitureKind.BATHTUB -> {
                val rim = 0.09f
                // Tub floor
                addLocalBox(0f, 0.10f, 0f, w, 0.20f, d, MeshMaterial.FURN_CERAMIC)
                // Four raised perimeter tub walls
                val rimH = (h - 0.18f).coerceAtLeast(0.2f)
                val rimY = 0.18f + rimH * 0.5f
                addLocalBox(0f, rimY, -d * 0.5f + rim * 0.5f, w, rimH, rim, MeshMaterial.FURN_CERAMIC)
                addLocalBox(0f, rimY, d * 0.5f - rim * 0.5f, w, rimH, rim, MeshMaterial.FURN_CERAMIC)
                addLocalBox(-w * 0.5f + rim * 0.5f, rimY, 0f, rim, rimH, d - rim * 2f, MeshMaterial.FURN_CERAMIC)
                addLocalBox(w * 0.5f - rim * 0.5f, rimY, 0f, rim, rimH, d - rim * 2f, MeshMaterial.FURN_CERAMIC)
            }

            FurnitureKind.WARDROBE -> {
                addLocalBox(0f, h * 0.5f, 0f, w, h, d * 0.92f, MeshMaterial.FURN_WOOD)
                // Twin front panel reliefs
                addLocalBox(-w * 0.24f, h * 0.5f, d * 0.47f, w * 0.45f, h * 0.94f, 0.04f, MeshMaterial.FURN_PILLOW)
                addLocalBox(w * 0.24f, h * 0.5f, d * 0.47f, w * 0.45f, h * 0.94f, 0.04f, MeshMaterial.FURN_PILLOW)
            }

            FurnitureKind.PLANT -> {
                val potH = h * 0.34f
                addLocalBox(0f, potH * 0.5f, 0f, w * 0.65f, potH, d * 0.65f, MeshMaterial.FURN_CERAMIC)
                // Layered architectural foliage canopy
                addLocalBox(0f, potH + h * 0.25f, 0f, w * 0.85f, h * 0.36f, d * 0.85f, MeshMaterial.FURN_FOLIAGE)
                addLocalBox(0f, potH + h * 0.50f, 0f, w * 0.55f, h * 0.28f, d * 0.55f, MeshMaterial.FURN_FOLIAGE)
            }
        }
    }

    /**
     * Generates a closed 6-face outward-oriented box centered at (cx, cy, cz) with size (sx, sy, sz)
     * rotated around the Y axis by yawRad (where +X points along (cos(yaw), 0, sin(yaw))).
     */
    private fun addOrientedBox(
        cx: Float,
        cy: Float,
        cz: Float,
        sx: Float,
        sy: Float,
        sz: Float,
        yawRad: Float,
        material: MeshMaterial,
        topMaterial: MeshMaterial,
        category: MeshCategory,
        groupName: String,
        out: MutableList<MeshQuad>
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val cosY = cos(yawRad)
        val sinY = sin(yawRad)

        fun toWorld(lx: Float, ly: Float, lz: Float): Vec3 = Vec3(
            x = cx + lx * cosY - lz * sinY,
            y = cy + ly,
            z = cz + lx * sinY + lz * cosY
        )

        fun rotNormal(nx: Float, ny: Float, nz: Float): Vec3 = Vec3(
            x = nx * cosY - nz * sinY,
            y = ny,
            z = nx * sinY + nz * cosY
        ).normalized()

        // 8 corners
        val p000 = toWorld(-hx, -hy, -hz)
        val p100 = toWorld(hx, -hy, -hz)
        val p110 = toWorld(hx, hy, -hz)
        val p010 = toWorld(-hx, hy, -hz)

        val p001 = toWorld(-hx, -hy, hz)
        val p101 = toWorld(hx, -hy, hz)
        val p111 = toWorld(hx, hy, hz)
        val p011 = toWorld(-hx, hy, hz)

        // +Y Top face (CCW from above)
        out += MeshQuad(p010, p011, p111, p110, rotNormal(0f, 1f, 0f), topMaterial, category, groupName)
        // -Y Bottom face
        out += MeshQuad(p000, p100, p101, p001, rotNormal(0f, -1f, 0f), material, category, groupName)
        // +Z Front face
        out += MeshQuad(p001, p101, p111, p011, rotNormal(0f, 0f, 1f), material, category, groupName)
        // -Z Back face
        out += MeshQuad(p100, p000, p010, p110, rotNormal(0f, 0f, -1f), material, category, groupName)
        // +X Right face
        out += MeshQuad(p101, p100, p110, p111, rotNormal(1f, 0f, 0f), material, category, groupName)
        // -X Left face
        out += MeshQuad(p000, p001, p011, p010, rotNormal(-1f, 0f, 0f), material, category, groupName)
    }
}
