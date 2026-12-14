package com.example.model

enum class FloorPlanTemplate(
    val title: String,
    val subtitle: String,
    val dimensionsLabel: String
) {
    COURTYARD_LOFT(
        title = "Courtyard Studio Loft",
        subtitle = "Open living, kitchen bar, bedroom & bath",
        dimensionsLabel = "10m × 7m"
    ),
    TWO_BED_APARTMENT(
        title = "Modern 2BR Residence",
        subtitle = "Dual bedrooms, dining salon & entry hall",
        dimensionsLabel = "11m × 8m"
    ),
    ARCHITECT_OFFICE(
        title = "Design Studio Office",
        subtitle = "Workstations, meeting lounge & pantry",
        dimensionsLabel = "9m × 6m"
    ),
    BLANK_CANVAS(
        title = "Blank Blueprint Grid",
        subtitle = "Start drafting walls from scratch",
        dimensionsLabel = "Custom"
    );

    fun buildProject(userId: String): FloorPlanProject = when (this) {
        COURTYARD_LOFT -> FloorPlanProject(
            userId = userId,
            name = "Courtyard Studio Loft",
            unitSystem = UnitSystem.METRIC.name,
            wallHeightMeters = 2.9,
            wallThicknessMeters = 0.20,
            floorThicknessMeters = 0.16,
            gridSpacingMeters = 0.5,
            walls = listOf(
                // Outer shell 10m x 7m
                WallItem("w1", 0.0, 0.0, 10.0, 0.0, 0.22, 2.9),
                WallItem("w2", 10.0, 0.0, 10.0, 7.0, 0.22, 2.9),
                WallItem("w3", 10.0, 7.0, 0.0, 7.0, 0.22, 2.9),
                WallItem("w4", 0.0, 7.0, 0.0, 0.0, 0.22, 2.9),
                // Interior partitions
                WallItem("w5", 6.0, 0.0, 6.0, 4.2, 0.15, 2.9),
                WallItem("w6", 6.0, 4.2, 10.0, 4.2, 0.15, 2.9),
                WallItem("w7", 6.0, 4.2, 6.0, 7.0, 0.15, 2.9)
            ),
            openings = listOf(
                OpeningItem("o1", "w3", OpeningKind.DOOR.name, 0.72, 1.0, 2.2, 0.0, false),
                OpeningItem("o2", "w1", OpeningKind.WINDOW.name, 0.30, 2.4, 1.5, 0.85, false),
                OpeningItem("o3", "w1", OpeningKind.WINDOW.name, 0.80, 1.8, 1.5, 0.85, false),
                OpeningItem("o4", "w4", OpeningKind.WINDOW.name, 0.50, 2.0, 1.5, 0.85, false),
                OpeningItem("o5", "w5", OpeningKind.DOOR.name, 0.78, 0.9, 2.1, 0.0, true),
                OpeningItem("o6", "w7", OpeningKind.DOOR.name, 0.45, 0.85, 2.1, 0.0, false)
            ),
            rooms = listOf(
                RoomLabelItem("r1", "Living & Kitchen", 0.0, 0.0, 6.0, 7.0, FloorStyle.OAK.name),
                RoomLabelItem("r2", "Primary Bedroom", 6.0, 0.0, 4.0, 4.2, FloorStyle.CARPET.name),
                RoomLabelItem("r3", "Spa Bath", 6.0, 4.2, 4.0, 2.8, FloorStyle.TILE.name)
            ),
            furniture = listOf(
                FurnitureItem("f1", FurnitureKind.SOFA.name, "Lounge Sofa", 2.3, 1.8, 2.3, 0.95, 0.85, 0.0),
                FurnitureItem("f2", FurnitureKind.TABLE.name, "Dining Table", 2.4, 4.5, 1.7, 0.95, 0.76, 0.0),
                FurnitureItem("f3", FurnitureKind.CHAIR.name, "Chair", 1.8, 3.7, 0.52, 0.52, 0.85, 0.0),
                FurnitureItem("f4", FurnitureKind.CHAIR.name, "Chair", 3.0, 3.7, 0.52, 0.52, 0.85, 0.0),
                FurnitureItem("f5", FurnitureKind.COUNTER.name, "Kitchen Bar", 4.9, 5.5, 2.2, 0.65, 0.92, 90.0),
                FurnitureItem("f6", FurnitureKind.BED.name, "Queen Bed", 8.2, 1.8, 1.8, 2.1, 0.65, 0.0),
                FurnitureItem("f7", FurnitureKind.WARDROBE.name, "Wardrobe", 6.5, 1.3, 1.6, 0.6, 2.2, 90.0),
                FurnitureItem("f8", FurnitureKind.BATHTUB.name, "Soaking Tub", 8.5, 5.7, 1.7, 0.8, 0.58, 0.0),
                FurnitureItem("f9", FurnitureKind.PLANT.name, "Ficus", 0.8, 0.9, 0.55, 0.55, 1.3, 0.0)
            )
        )

        TWO_BED_APARTMENT -> FloorPlanProject(
            userId = userId,
            name = "Modern 2BR Residence",
            unitSystem = UnitSystem.METRIC.name,
            wallHeightMeters = 2.8,
            wallThicknessMeters = 0.18,
            floorThicknessMeters = 0.15,
            gridSpacingMeters = 0.5,
            walls = listOf(
                WallItem("w1", 0.0, 0.0, 11.0, 0.0, 0.20, 2.8),
                WallItem("w2", 11.0, 0.0, 11.0, 8.0, 0.20, 2.8),
                WallItem("w3", 11.0, 8.0, 0.0, 8.0, 0.20, 2.8),
                WallItem("w4", 0.0, 8.0, 0.0, 0.0, 0.20, 2.8),
                WallItem("w5", 4.5, 0.0, 4.5, 4.5, 0.15, 2.8),
                WallItem("w6", 0.0, 4.5, 4.5, 4.5, 0.15, 2.8),
                WallItem("w7", 7.0, 4.5, 11.0, 4.5, 0.15, 2.8),
                WallItem("w8", 7.0, 4.5, 7.0, 8.0, 0.15, 2.8)
            ),
            openings = listOf(
                OpeningItem("o1", "w3", OpeningKind.DOOR.name, 0.52, 1.0, 2.15, 0.0, false),
                OpeningItem("o2", "w1", OpeningKind.WINDOW.name, 0.22, 1.8, 1.4, 0.9, false),
                OpeningItem("o3", "w1", OpeningKind.WINDOW.name, 0.72, 2.6, 1.5, 0.85, false),
                OpeningItem("o4", "w2", OpeningKind.WINDOW.name, 0.75, 1.8, 1.4, 0.9, false),
                OpeningItem("o5", "w5", OpeningKind.DOOR.name, 0.75, 0.9, 2.1, 0.0, false),
                OpeningItem("o6", "w8", OpeningKind.DOOR.name, 0.32, 0.9, 2.1, 0.0, true)
            ),
            rooms = listOf(
                RoomLabelItem("r1", "Master Suite", 0.0, 0.0, 4.5, 4.5, FloorStyle.OAK.name),
                RoomLabelItem("r2", "Great Room", 4.5, 0.0, 6.5, 4.5, FloorStyle.MARBLE.name),
                RoomLabelItem("r3", "Guest Room", 7.0, 4.5, 4.0, 3.5, FloorStyle.CARPET.name),
                RoomLabelItem("r4", "Kitchen & Entry", 0.0, 4.5, 7.0, 3.5, FloorStyle.CONCRETE.name)
            ),
            furniture = listOf(
                FurnitureItem("f1", FurnitureKind.BED.name, "King Bed", 2.1, 1.7, 2.0, 2.1, 0.65, 0.0),
                FurnitureItem("f2", FurnitureKind.SOFA.name, "Sectional", 7.6, 1.6, 2.6, 0.95, 0.85, 0.0),
                FurnitureItem("f3", FurnitureKind.TABLE.name, "Dining Table", 6.2, 3.3, 1.6, 0.9, 0.76, 0.0),
                FurnitureItem("f4", FurnitureKind.COUNTER.name, "Galley Kitchen", 1.8, 7.1, 2.8, 0.65, 0.92, 0.0),
                FurnitureItem("f5", FurnitureKind.BED.name, "Guest Bed", 9.1, 6.1, 1.6, 2.0, 0.62, 0.0),
                FurnitureItem("f6", FurnitureKind.DESK.name, "Study Desk", 0.9, 5.6, 1.3, 0.65, 0.75, 90.0)
            )
        )

        ARCHITECT_OFFICE -> FloorPlanProject(
            userId = userId,
            name = "Design Studio Office",
            unitSystem = UnitSystem.METRIC.name,
            wallHeightMeters = 3.1,
            wallThicknessMeters = 0.18,
            floorThicknessMeters = 0.16,
            gridSpacingMeters = 0.5,
            walls = listOf(
                WallItem("w1", 0.0, 0.0, 9.0, 0.0, 0.20, 3.1),
                WallItem("w2", 9.0, 0.0, 9.0, 6.0, 0.20, 3.1),
                WallItem("w3", 9.0, 6.0, 0.0, 6.0, 0.20, 3.1),
                WallItem("w4", 0.0, 6.0, 0.0, 0.0, 0.20, 3.1),
                WallItem("w5", 5.5, 0.0, 5.5, 6.0, 0.14, 3.1)
            ),
            openings = listOf(
                OpeningItem("o1", "w3", OpeningKind.DOOR.name, 0.68, 1.1, 2.3, 0.0, false),
                OpeningItem("o2", "w1", OpeningKind.WINDOW.name, 0.30, 3.0, 1.8, 0.75, false),
                OpeningItem("o3", "w1", OpeningKind.WINDOW.name, 0.80, 2.2, 1.8, 0.75, false),
                OpeningItem("o4", "w5", OpeningKind.DOOR.name, 0.50, 1.0, 2.2, 0.0, false)
            ),
            rooms = listOf(
                RoomLabelItem("r1", "Drafting Bullpen", 0.0, 0.0, 5.5, 6.0, FloorStyle.CONCRETE.name),
                RoomLabelItem("r2", "Conference Room", 5.5, 0.0, 3.5, 6.0, FloorStyle.OAK.name)
            ),
            furniture = listOf(
                FurnitureItem("f1", FurnitureKind.DESK.name, "CAD Desk 1", 1.8, 1.8, 1.6, 0.75, 0.75, 0.0),
                FurnitureItem("f2", FurnitureKind.DESK.name, "CAD Desk 2", 1.8, 3.8, 1.6, 0.75, 0.75, 0.0),
                FurnitureItem("f3", FurnitureKind.CHAIR.name, "Task Chair", 1.8, 2.5, 0.55, 0.55, 0.9, 0.0),
                FurnitureItem("f4", FurnitureKind.CHAIR.name, "Task Chair", 1.8, 4.5, 0.55, 0.55, 0.9, 0.0),
                FurnitureItem("f5", FurnitureKind.TABLE.name, "Board Table", 7.3, 3.0, 2.4, 1.1, 0.76, 90.0),
                FurnitureItem("f6", FurnitureKind.PLANT.name, "Studio Olive", 4.7, 0.8, 0.55, 0.55, 1.4, 0.0)
            )
        )

        BLANK_CANVAS -> FloorPlanProject(
            userId = userId,
            name = "New Blueprint",
            unitSystem = UnitSystem.METRIC.name,
            wallHeightMeters = 2.8,
            wallThicknessMeters = 0.18,
            floorThicknessMeters = 0.15,
            gridSpacingMeters = 0.5,
            walls = emptyList(),
            openings = emptyList(),
            furniture = emptyList(),
            rooms = emptyList()
        )
    }
}
