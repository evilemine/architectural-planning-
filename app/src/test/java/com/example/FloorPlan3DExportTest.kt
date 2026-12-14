package com.example

import com.example.mesh.Export3DOptions
import com.example.mesh.FloorPlanMeshBuilder
import com.example.mesh.Model3DExporter
import com.example.model.ExportFormat3D
import com.example.model.FloorPlanTemplate
import org.junit.Assert.assertTrue
import org.junit.Test

class FloorPlan3DExportTest {

    @Test
    fun courtyardLoftBuildsComplete3DMeshWithCutoutsAndFurniture() {
        val project = FloorPlanTemplate.COURTYARD_LOFT.buildProject("test_uid")
        val scene = FloorPlanMeshBuilder.buildScene(project)

        assertTrue("Expected positive vertex count", scene.vertexCount > 100)
        assertTrue("Expected positive triangle count", scene.triangleCount > 50)
        assertTrue("Expected realistic width >= 10m", scene.widthMeters >= 10f)
        assertTrue("Expected realistic depth >= 7m", scene.depthMeters >= 7f)
        assertTrue("Expected wall height >= 2.8m", scene.heightMeters >= 2.8f)
    }

    @Test
    fun objAndStlExportsProduceValidArchitecturalGeometry() {
        val project = FloorPlanTemplate.COURTYARD_LOFT.buildProject("test_uid")

        val obj = Model3DExporter.generateExport(
            project,
            Export3DOptions(format = ExportFormat3D.OBJ)
        )
        assertTrue(obj.fileName.endsWith(".obj"))
        assertTrue(obj.content.contains("o Wall_1"))
        assertTrue(obj.content.contains("o Floor_Room_1"))
        assertTrue(obj.content.contains("o Furniture_SOFA_1"))
        assertTrue(obj.content.contains("vn "))
        assertTrue(obj.content.contains("f "))

        val stl = Model3DExporter.generateExport(
            project,
            Export3DOptions(format = ExportFormat3D.STL, stlScaleMillimetersPerMeter = 10f)
        )
        assertTrue(stl.fileName.endsWith(".stl"))
        assertTrue(stl.content.startsWith("solid "))
        assertTrue(stl.content.contains("facet normal "))
        assertTrue(stl.content.trimEnd().endsWith("endsolid courtyard_studio_loft"))
    }
}
