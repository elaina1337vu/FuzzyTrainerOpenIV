package com.fuzzy.traineropeniv.data

data class VehicleItem(
    val displayName: String,
    val spawnName: String,
    val category: String,
    val isAddon: Boolean = false
)

data class SkinItem(
    val displayName: String,
    val modelName: String,
    val category: String,
    val isAddon: Boolean = false
)

data class TeleportSpot(
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float
)

data class AddonRegistry(
    val dlcNames: MutableList<String> = mutableListOf(),
    val addonVehicles: MutableList<VehicleItem> = mutableListOf(),
    val addonSkins: MutableList<SkinItem> = mutableListOf()
)

object TrainerCatalog {

    val vehicleCategories = listOf(
        "Super", "Sports", "Muscle", "SUV & Off-Road",
        "Motorcycles", "Emergency", "Planes & Helis", "Add-on"
    )

    val defaultVehicles = listOf(
        // Super
        VehicleItem("Truffade Adder", "adder", "Super"),
        VehicleItem("Pegassi Zentorno", "zentorno", "Super"),
        VehicleItem("Progen T20", "t20", "Super"),
        VehicleItem("Pegassi Osiris", "osiris", "Super"),
        VehicleItem("Benefactor Krieger", "krieger", "Super"),
        VehicleItem("Progen Emerus", "emerus", "Super"),
        // Sports
        VehicleItem("Annis Elegy RH8", "elegy2", "Sports"),
        VehicleItem("Pfister Comet", "comet2", "Sports"),
        VehicleItem("Dinka Jester", "jester", "Sports"),
        VehicleItem("Karin Kuruma (Armored)", "kuruma2", "Sports"),
        VehicleItem("Bravado Banshee", "banshee", "Sports"),
        // Muscle
        VehicleItem("Vapid Dominator", "dominator", "Muscle"),
        VehicleItem("Imponte Dukes", "dukes", "Muscle"),
        VehicleItem("Bravado Gauntlet", "gauntlet", "Muscle"),
        VehicleItem("Declasse Sabre Turbo", "sabregt", "Muscle"),
        // SUV & Off-Road
        VehicleItem("Gallivanter Baller", "baller", "SUV & Off-Road"),
        VehicleItem("Benefactor Dubsta 6x6", "dubsta3", "SUV & Off-Road"),
        VehicleItem("Vapid Sandking XL", "sandking", "SUV & Off-Road"),
        VehicleItem("HVY Insurgent", "insurgent2", "SUV & Off-Road"),
        // Motorcycles
        VehicleItem("Pegassi Bati 801", "bati", "Motorcycles"),
        VehicleItem("Shitzu Hakuchou", "hakuchou", "Motorcycles"),
        VehicleItem("Maibatsu Sanchez", "sanchez", "Motorcycles"),
        VehicleItem("Pegassi Oppressor Mk II", "oppressor2", "Motorcycles"),
        // Emergency
        VehicleItem("Police Cruiser", "police", "Emergency"),
        VehicleItem("FIB Buffalo", "fbi", "Emergency"),
        VehicleItem("Police Riot", "riot", "Emergency"),
        VehicleItem("Ambulance", "ambulance", "Emergency"),
        // Planes & Helis
        VehicleItem("P-996 LAZER", "lazer", "Planes & Helis"),
        VehicleItem("Mammoth Hydra", "hydra", "Planes & Helis"),
        VehicleItem("Buzzard Attack Chopper", "buzzard", "Planes & Helis"),
        VehicleItem("Savage", "savage", "Planes & Helis"),
        VehicleItem("Buckingham Luxor", "luxor", "Planes & Helis")
    )

    val defaultSkins = listOf(
        SkinItem("Michael De Santa", "player_zero", "Story"),
        SkinItem("Franklin Clinton", "player_one", "Story"),
        SkinItem("Trevor Philips", "player_two", "Story"),
        SkinItem("LSPD Officer", "s_m_y_cop_01", "NPC"),
        SkinItem("NOOSE / SWAT", "s_m_y_swat_01", "NPC"),
        SkinItem("Lester Crest", "ig_lestercrest", "NPC"),
        SkinItem("Lamar Davis", "ig_lamardavis", "NPC"),
        SkinItem("Impotent Rage", "u_m_y_imporage", "Special"),
        SkinItem("Alien", "s_m_m_movalien_01", "Special")
    )

    val weathers = listOf(
        "EXTRASUNNY", "CLEAR", "CLOUDS", "SMOG", "FOGGY",
        "OVERCAST", "RAIN", "THUNDER", "CLEARING", "NEUTRAL",
        "SNOW", "BLIZZARD", "SNOWLIGHT", "XMAS", "HALLOWEEN"
    )

    val teleportSpots = listOf(
        TeleportSpot("Mount Chiliad Summit", 501.77f, 5604.85f, 797.91f),
        TeleportSpot("LSIA Airport Runway", -1336.0f, -3044.0f, 13.94f),
        TeleportSpot("Maze Bank Tower Roof", -75.01f, -818.21f, 326.17f),
        TeleportSpot("Fort Zancudo Base", -2047.4f, 3132.1f, 32.81f),
        TeleportSpot("Vespucci Beach", -1393.5f, -1525.2f, 4.3f),
        TeleportSpot("Michael's Mansion", -813.6f, 179.5f, 72.15f),
        TeleportSpot("Franklin's Vinewood House", 7.11f, 536.61f, 176.02f),
        TeleportSpot("Trevor's Trailer", 1972.61f, 3817.04f, 33.42f),
        TeleportSpot("Diamond Casino", 925.32f, 46.15f, 80.90f)
    )
}
