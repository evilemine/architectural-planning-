package com.example.mesh

import android.content.Context
import android.util.Base64
import com.example.model.ExportFormat3D
import com.example.model.FloorPlanProject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object Model3DExporter {

    fun generateExport(
        project: FloorPlanProject,
        options: Export3DOptions
    ): ExportedModelResult {
        val scene = FloorPlanMeshBuilder.buildScene(
            project = project,
            includeWalls = options.includeWalls,
            includeOpenings = options.includeOpenings,
            includeFloorSlab = options.includeFloorSlab,
            includeFurniture = options.includeFurniture,
            wallHeightOverride = options.wallHeightOverrideMeters,
            floorThicknessOverride = options.floorThicknessOverrideMeters
        )

        val safeBaseName = project.name
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "plancraft_floor_plan" }

        val content = when (options.format) {
            ExportFormat3D.OBJ -> serializeObj(project.name, scene)
            ExportFormat3D.GLTF -> serializeGltf(project.name, scene)
            ExportFormat3D.STL -> serializeStl(safeBaseName, scene, options.stlScaleMillimetersPerMeter)
        }

        val byteSize = content.toByteArray(Charsets.UTF_8).size
        return ExportedModelResult(
            fileName = "${safeBaseName}.${options.format.extension}",
            format = options.format,
            content = content,
            vertexCount = scene.vertexCount,
            triangleCount = scene.triangleCount,
            byteSize = byteSize,
            widthMeters = scene.widthMeters,
            depthMeters = scene.depthMeters,
            heightMeters = scene.heightMeters
        )
    }

    fun writeExportToCache(context: Context, exported: ExportedModelResult): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, exported.fileName)
        file.writeText(exported.content, Charsets.UTF_8)
        return file
    }

    /**
     * Generates a Wavefront OBJ file with named architectural object groups,
     * material declarations, vertex coordinates, and vertex normals.
     */
    private fun serializeObj(projectName: String, scene: Scene3DMesh): String {
        val sb = StringBuilder(max(1024, scene.quads.size * 180))
        sb.appendLine("# PlanCraft Architectural 3D Export (Wavefront OBJ)")
        sb.appendLine("# Project: $projectName")
        sb.appendLine("# Units: Meters (Right-Handed Y-Up)")
        sb.appendLine("# Vertices: ${scene.vertexCount} | Triangles: ${scene.triangleCount}")
        sb.appendLine()

        val grouped = scene.quads.groupBy { it.groupName }
        var vertexCursor = 1
        var normalCursor = 1

        for ((groupName, groupQuads) in grouped) {
            val safeGroup = groupName.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            sb.appendLine("o $safeGroup")
            var activeMat: String? = null
            for (q in groupQuads) {
                if (activeMat != q.material.materialKey) {
                    activeMat = q.material.materialKey
                    sb.appendLine("usemtl $activeMat")
                }
                val verts = arrayOf(q.v0, q.v1, q.v2, q.v3)
                for (v in verts) {
                    sb.append("v ")
                        .append(fmt(v.x)).append(' ')
                        .append(fmt(v.y)).append(' ')
                        .appendLine(fmt(v.z))
                }
                sb.append("vn ")
                    .append(fmt(q.normal.x)).append(' ')
                    .append(fmt(q.normal.y)).append(' ')
                    .appendLine(fmt(q.normal.z))

                val i0 = vertexCursor
                val i1 = vertexCursor + 1
                val i2 = vertexCursor + 2
                val i3 = vertexCursor + 3
                val n = normalCursor
                sb.appendLine("f $i0//$n $i1//$n $i2//$n")
                sb.appendLine("f $i0//$n $i2//$n $i3//$n")

                vertexCursor += 4
                normalCursor += 1
            }
            sb.appendLine()
        }
        return sb.toString()
    }

    /**
     * Generates a self-contained glTF 2.0 JSON file with embedded Base64 little-endian
     * binary geometry buffers and PBR metallicRoughness materials per architectural element.
     */
    private fun serializeGltf(projectName: String, scene: Scene3DMesh): String {
        val groupedByMaterial = scene.quads.groupBy { it.material }
        val materials = groupedByMaterial.keys.toList()

        val binaryOut = ByteArrayOutputStream()
        val bufferViews = mutableListOf<String>()
        val accessors = mutableListOf<String>()
        val primitives = mutableListOf<String>()

        fun pad4() {
            val rem = binaryOut.size() % 4
            if (rem != 0) {
                repeat(4 - rem) { binaryOut.write(0) }
            }
        }

        fun appendFloat32(values: FloatArray): Pair<Int, Int> {
            pad4()
            val offset = binaryOut.size()
            val bb = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (f in values) bb.putFloat(f)
            val bytes = bb.array()
            binaryOut.write(bytes)
            return offset to bytes.size
        }

        fun appendUint32(values: IntArray): Pair<Int, Int> {
            pad4()
            val offset = binaryOut.size()
            val bb = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in values) bb.putInt(i)
            val bytes = bb.array()
            binaryOut.write(bytes)
            return offset to bytes.size
        }

        materials.forEachIndexed { matIndex, material ->
            val quads = groupedByMaterial[material].orEmpty()
            if (quads.isEmpty()) return@forEachIndexed

            val vCount = quads.size * 4
            val iCount = quads.size * 6
            val posArr = FloatArray(vCount * 3)
            val normArr = FloatArray(vCount * 3)
            val idxArr = IntArray(iCount)

            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY

            var pOff = 0
            var nOff = 0
            var idxOff = 0
            var baseV = 0

            for (q in quads) {
                val verts = arrayOf(q.v0, q.v1, q.v2, q.v3)
                for (v in verts) {
                    posArr[pOff++] = v.x
                    posArr[pOff++] = v.y
                    posArr[pOff++] = v.z
                    minX = min(minX, v.x); minY = min(minY, v.y); minZ = min(minZ, v.z)
                    maxX = max(maxX, v.x); maxY = max(maxY, v.y); maxZ = max(maxZ, v.z)

                    normArr[nOff++] = q.normal.x
                    normArr[nOff++] = q.normal.y
                    normArr[nOff++] = q.normal.z
                }
                idxArr[idxOff++] = baseV
                idxArr[idxOff++] = baseV + 1
                idxArr[idxOff++] = baseV + 2
                idxArr[idxOff++] = baseV
                idxArr[idxOff++] = baseV + 2
                idxArr[idxOff++] = baseV + 3
                baseV += 4
            }

            // Position bufferView + accessor
            val (posOffset, posLen) = appendFloat32(posArr)
            val posBvIdx = bufferViews.size
            bufferViews += """{"buffer":0,"byteOffset":$posOffset,"byteLength":$posLen,"target":34962}"""
            val posAccIdx = accessors.size
            accessors += """{"bufferView":$posBvIdx,"componentType":5126,"count":$vCount,"type":"VEC3","min":[${fmt(minX)},${fmt(minY)},${fmt(minZ)}],"max":[${fmt(maxX)},${fmt(maxY)},${fmt(maxZ)}]}"""

            // Normal bufferView + accessor
            val (normOffset, normLen) = appendFloat32(normArr)
            val normBvIdx = bufferViews.size
            bufferViews += """{"buffer":0,"byteOffset":$normOffset,"byteLength":$normLen,"target":34962}"""
            val normAccIdx = accessors.size
            accessors += """{"bufferView":$normBvIdx,"componentType":5126,"count":$vCount,"type":"VEC3"}"""

            // Indices bufferView + accessor
            val (idxOffset, idxLen) = appendUint32(idxArr)
            val idxBvIdx = bufferViews.size
            bufferViews += """{"buffer":0,"byteOffset":$idxOffset,"byteLength":$idxLen,"target":34963}"""
            val idxAccIdx = accessors.size
            accessors += """{"bufferView":$idxBvIdx,"componentType":5125,"count":$iCount,"type":"SCALAR"}"""

            primitives += """{"attributes":{"POSITION":$posAccIdx,"NORMAL":$normAccIdx},"indices":$idxAccIdx,"material":$matIndex}"""
        }

        val allBytes = binaryOut.toByteArray()
        val base64Data = Base64.encodeToString(allBytes, Base64.NO_WRAP)

        val materialJson = materials.joinToString(",") { m ->
            val alphaPart = if (m.a < 0.99f) ""","alphaMode":"BLEND","doubleSided":true""" else ""
            """{"name":"${m.materialKey}","pbrMetallicRoughness":{"baseColorFactor":[${fmt(m.r)},${fmt(m.g)},${fmt(m.b)},${fmt(m.a)}],"metallicFactor":${fmt(m.metallic)},"roughnessFactor":${fmt(m.roughness)}}$alphaPart}"""
        }

        val escapedTitle = projectName.replace("\\", "\\\\").replace("\"", "\\\"")

        return buildString {
            appendLine("{")
            appendLine("""  "asset": { "version": "2.0", "generator": "PlanCraft Architectural Studio" },""")
            appendLine("""  "scene": 0,""")
            appendLine("""  "scenes": [{ "name": "$escapedTitle", "nodes": [0] }],""")
            appendLine("""  "nodes": [{ "name": "FloorPlanModel", "mesh": 0 }],""")
            appendLine("""  "meshes": [{ "name": "$escapedTitle", "primitives": [${primitives.joinToString(",")}] }],""")
            appendLine("""  "materials": [$materialJson],""")
            appendLine("""  "buffers": [{ "byteLength": ${allBytes.size}, "uri": "data:application/octet-stream;base64,$base64Data" }],""")
            appendLine("""  "bufferViews": [${bufferViews.joinToString(",")}],""")
            appendLine("""  "accessors": [${accessors.joinToString(",")}]""")
            appendLine("}")
        }
    }

    /**
     * Generates an ASCII STL mesh suitable for 3D slicing/printing.
     * Note: STL conventionally treats Z as vertical up, so we map Y-up -> Z-up
     * and apply the architectural scale multiplier (mm per meter).
     */
    private fun serializeStl(solidName: String, scene: Scene3DMesh, scale: Float): String {
        val sb = StringBuilder(max(1024, scene.quads.size * 340))
        sb.appendLine("solid $solidName")

        fun writeTri(a: Vec3, b: Vec3, c: Vec3, n: Vec3) {
            // Convert Y-up (x, y, z) -> Z-up (x, -z, y) for standard 3D printing orientation
            sb.appendLine("  facet normal ${fmt(n.x)} ${fmt(-n.z)} ${fmt(n.y)}")
            sb.appendLine("    outer loop")
            sb.appendLine("      vertex ${fmt(a.x * scale)} ${fmt(-a.z * scale)} ${fmt(a.y * scale)}")
            sb.appendLine("      vertex ${fmt(b.x * scale)} ${fmt(-b.z * scale)} ${fmt(b.y * scale)}")
            sb.appendLine("      vertex ${fmt(c.x * scale)} ${fmt(-c.z * scale)} ${fmt(c.y * scale)}")
            sb.appendLine("    endloop")
            sb.appendLine("  endfacet")
        }

        for (q in scene.quads) {
            writeTri(q.v0, q.v1, q.v2, q.normal)
            writeTri(q.v0, q.v2, q.v3, q.normal)
        }
        sb.appendLine("endsolid $solidName")
        return sb.toString()
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.4f", v)
}
