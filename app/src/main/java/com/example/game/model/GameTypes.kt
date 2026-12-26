package com.example.game.model

import androidx.compose.ui.graphics.Color

enum class MaterialType(
    val displayName: String,
    val density: Float,
    val hardness: Float,
    val baseDurability: Float,
    val friction: Float,
    val restitution: Float,
    val flammable: Boolean,
    val conductive: Boolean,
    val explosive: Boolean,
    val shatterCount: Int,
    val meltTemp: Float,
    val fillColor: Long,
    val accentColor: Long,
    val fractureColor: Long,
) {
    CONCRETE("Concrete", 2.4f, 0.72f, 100f, 0.72f, 0.14f, false, false, false, 6, 1300f, 0xFF6B7380, 0xFF8B94A3, 0xFF3E444D),
    STEEL("Steel", 4.6f, 0.94f, 220f, 0.50f, 0.25f, false, true, false, 4, 1500f, 0xFF475569, 0xFF7D91AB, 0xFF222A35),
    GLASS("Glass", 1.1f, 0.25f, 22f, 0.30f, 0.10f, false, false, false, 12, 900f, 0x8864D8FF, 0xCCDDF7FF, 0xFF9EE8FF),
    WOOD("Wood", 0.75f, 0.42f, 52f, 0.65f, 0.18f, true, false, false, 7, 500f, 0xFF8A5A35, 0xFFA97448, 0xFF4E2F18),
    BRICK("Brick", 2.0f, 0.62f, 82f, 0.75f, 0.12f, false, false, false, 8, 1200f, 0xFF96473C, 0xFFB86356, 0xFF5A2922),
    STONE("Stone", 2.8f, 0.80f, 140f, 0.80f, 0.10f, false, false, false, 6, 1400f, 0xFF5B5D63, 0xFF797D85, 0xFF34363B),
    ICE("Ice", 0.9f, 0.35f, 34f, 0.12f, 0.22f, false, true, false, 10, 50f, 0xBB8CE4FF, 0xFFE3FAFF, 0xFF55B6E6),
    FUEL("Fuel", 1.3f, 0.30f, 28f, 0.52f, 0.20f, true, true, true, 9, 250f, 0xFFC9372C, 0xFFFFB02E, 0xFF57120E),
    EXPLOSIVE("TNT", 1.4f, 0.30f, 20f, 0.55f, 0.20f, true, true, true, 12, 220f, 0xFFD92647, 0xFFFFE14D, 0xFF6B0F20),
    ELECTRIC("Reactor", 2.6f, 0.68f, 68f, 0.50f, 0.18f, false, true, true, 10, 800f, 0xFF1F6E8C, 0xFF2CE6FF, 0xFF0A2F40),
    PIPE("Water Pipe", 2.1f, 0.58f, 45f, 0.45f, 0.18f, false, true, false, 5, 1100f, 0xFF2E6F9E, 0xFF6AD4FF, 0xFF1A3E59),
    EARTH("Soil", 1.8f, 0.48f, 60f, 0.85f, 0.08f, false, false, false, 5, 1400f, 0xFF5A4634, 0xFF7D6249, 0xFF30241A),
}

enum class BlockRole {
    FOUNDATION,
    COLUMN,
    FLOOR,
    WALL,
    WINDOW,
    ROOF,
    FURNITURE,
    VEHICLE_BODY,
    VEHICLE_WHEEL,
    PIPE,
    CONDUIT,
    BARREL,
    TREE_TRUNK,
    FOLIAGE,
    BOULDER,
    REACTOR,
    BRIDGE_DECK,
    BRIDGE_CABLE,
    DEBRIS,
}

enum class AbilityCategory(val label: String) {
    MAGIC("MAGIC"),
    WEAPONS("WEAPONS"),
    TIME("TIME"),
    SANDBOX("BUILD"),
}

enum class PowerId(
    val title: String,
    val shortName: String,
    val category: AbilityCategory,
    val accentHex: Long,
    val isContinuous: Boolean = false,
) {
    // Magic
    FIREBALL("Fireball", "FIRE", AbilityCategory.MAGIC, 0xFFFF6D26),
    FIRESTORM("Firestorm", "STORM", AbilityCategory.MAGIC, 0xFFFF3B2F),
    LIGHTNING("Sky Lightning", "BOLT", AbilityCategory.MAGIC, 0xFFFFF04B),
    CHAIN_LIGHTNING("Chain Arc", "CHAIN", AbilityCategory.MAGIC, 0xFF6DF4FF),
    TELEKINESIS("Telekinesis", "GRAB", AbilityCategory.MAGIC, 0xFF9E5BFF, isContinuous = true),
    BLACK_HOLE("Singularity", "VOID", AbilityCategory.MAGIC, 0xFFC56CFF),
    GRAVITY_WELL("Gravity Well", "GRAV", AbilityCategory.MAGIC, 0xFF5C8DFF),
    REVERSE_GRAV("Anti-Gravity", "FLOAT", AbilityCategory.MAGIC, 0xFF61FFE0),
    ENERGY_BEAM("Energy Beam", "BEAM", AbilityCategory.MAGIC, 0xFF2CE6FF, isContinuous = true),
    EARTHQUAKE("Earthquake", "QUAKE", AbilityCategory.MAGIC, 0xFFD99A4E),
    ICE_NOVA("Ice Nova", "ICE", AbilityCategory.MAGIC, 0xFF9BE7FF),
    TORNADO("Tornado", "WIND", AbilityCategory.MAGIC, 0xFF92F5C7),

    // Weapons
    PISTOL("Heavy Pistol", "PISTOL", AbilityCategory.WEAPONS, 0xFFE2E8F0),
    SHOTGUN("Shotgun", "SHOTGN", AbilityCategory.WEAPONS, 0xFFFFB04B),
    ASSAULT_RIFLE("Assault Rifle", "RIFLE", AbilityCategory.WEAPONS, 0xFFFFD166, isContinuous = true),
    SNIPER("Rail Sniper", "SNIPER", AbilityCategory.WEAPONS, 0xFF39E09B),
    ROCKET("Rocket Launcher", "ROCKET", AbilityCategory.WEAPONS, 0xFFFF595E),
    GRENADE("Grenade Cluster", "GRNDE", AbilityCategory.WEAPONS, 0xFF8AC926),
    PLASMA("Plasma Cannon", "PLASMA", AbilityCategory.WEAPONS, 0xFFFF4EDB),
    LASER("Laser Rifle", "LASER", AbilityCategory.WEAPONS, 0xFF2CE6FF, isContinuous = true),
    DISINTEGRATOR("Disintegrator", "DISINT", AbilityCategory.WEAPONS, 0xFFFF3B8D),

    // Time Manipulation
    TIME_STOP("Time Stop", "STOP", AbilityCategory.TIME, 0xFF2CE6FF),
    TIME_SLOW("Time Slow 0.2x", "SLOW", AbilityCategory.TIME, 0xFF6AD4FF),
    TIME_FAST("Accelerate 2.5x", "FAST", AbilityCategory.TIME, 0xFFFFC145),
    TIME_REVERSE("Rewind Time", "REWIND", AbilityCategory.TIME, 0xFFFF4EDB, isContinuous = true),
    TIME_BUBBLE("Time Bubble", "BUBBLE", AbilityCategory.TIME, 0xFF38E8C6),
    TEMPORAL_BOMB("Temporal Bomb", "TBOMB", AbilityCategory.TIME, 0xFFFF7A26),
    TIME_CLONE("Time Clone", "CLONE", AbilityCategory.TIME, 0xFF60E8FF),

    // Sandbox Spawners & Tools
    SPAWN_CONCRETE("Concrete Block", "BLOCK", AbilityCategory.SANDBOX, 0xFF94A3B8),
    SPAWN_GLASS("Glass Wall", "GLASS", AbilityCategory.SANDBOX, 0xFF7CE8FF),
    SPAWN_TNT("TNT Barrel", "TNT", AbilityCategory.SANDBOX, 0xFFFF4D6D),
    SPAWN_FUEL("Fuel Drum", "FUEL", AbilityCategory.SANDBOX, 0xFFFF922B),
    SPAWN_REACTOR("Reactor Core", "REACT", AbilityCategory.SANDBOX, 0xFF2CE6FF),
    SPAWN_WATER_PIPE("Water Tank", "WATER", AbilityCategory.SANDBOX, 0xFF38BDF8),
    SPAWN_CAR("Armored Car", "CAR", AbilityCategory.SANDBOX, 0xFFF59E0B),
    SPAWN_TOWER("Mini Tower", "TOWER", AbilityCategory.SANDBOX, 0xFFCBD5E1),
    SPAWN_NPC("Combat Drone", "DRONE", AbilityCategory.SANDBOX, 0xFFFF595E),
    SANDBOX_FREEZE("Freeze/Unfreeze", "LOCK", AbilityCategory.SANDBOX, 0xFF9BE7FF),
    SANDBOX_REPAIR("Repair Pulse", "REPAIR", AbilityCategory.SANDBOX, 0xFF39E09B),
    SANDBOX_DELETE("Erase Tool", "ERASE", AbilityCategory.SANDBOX, 0xFFFF3B5C),
}

enum class GameMode(val title: String, val subtitle: String, val badge: String) {
    SANDBOX("PURE SANDBOX", "Massive city, bridge, factory, bunker & forest", "UNLIMITED"),
    CHALLENGE_TOWER("SKYSCRAPER FALL", "Collapse 80% of the Apex Glass Tower", "CHALLENGE"),
    CHALLENGE_BRIDGE("BRIDGE BREACH", "Sever the canyon suspension bridge", "CHALLENGE"),
    CHALLENGE_REACTOR("REACTOR BREACH", "Crack the bunker & detonate the core", "CHALLENGE"),
    SURVIVAL("SURVIVAL ARENA", "Repel waves of hostile drones & mechs", "COMBAT"),
    POWER_LAB("POWER LAB", "Test materials, fire, water & chain lightning", "EXPERIMENT"),
    WORLD_CREATOR("BLANK CANVAS", "Build custom structures from the ground up", "CREATOR"),
    ENDLESS("ENDLESS SIEGE", "Auto-spawning towers for infinite mayhem", "ENDLESS"),
}

enum class WeatherType(val label: String) {
    CLEAR("Clear"),
    RAIN("Rain"),
    STORM("Storm"),
    ASH("Ashfall"),
    WIND("Gale"),
}

enum class QualityTier(val label: String, val maxParticles: Int, val maxLiquid: Int, val physicsSubsteps: Int) {
    HIGH("Max", 520, 180, 2),
    BALANCED("Auto", 340, 120, 2),
    PERF("Fast", 190, 60, 1),
}

enum class PlayerForm(
    val label: String,
    val primaryHex: Long,
    val auraHex: Long,
    val cloakHex: Long,
) {
    ASTRAL("Astral Sovereign", 0xFF2CE6FF, 0xFF81ECFF, 0xFF1A2B4C),
    SOLAR("Solar Incarnate", 0xFFFFA830, 0xFFFFE066, 0xFF4C1C10),
    VOID("Void Architect", 0xFFC06BFF, 0xFFEB9EFF, 0xFF231138),
    FROST("Frost Harbinger", 0xFFA2EEFF, 0xFFFFFFFF, 0xFF163547),
}

enum class TimeMode(val label: String, val scale: Float) {
    NORMAL("1.0×", 1.0f),
    SLOW("0.2×", 0.2f),
    FROZEN("STOP", 0.0f),
    FAST("2.5×", 2.5f),
    REVERSE("REW", -1.0f),
}

data class PowerConfig(
    val intensity: Float = 1.0f, // 0.4f .. 2.2f
    val radiusScale: Float = 1.0f, // 0.5f .. 2.0f
    val objectScale: Float = 1.0f, // 0.6f .. 1.8f
    val spawnMaterial: MaterialType = MaterialType.CONCRETE,
)

data class EnvironmentSettings(
    val gravityMultiplier: Float = 1.0f, // -1.5f .. 2.5f
    val windForce: Float = 0.0f, // -1.5f .. 1.5f
    val timeOfDay: Float = 0.72f, // 0..1 (0.25 dawn, 0.5 noon, 0.75 dusk, 0/1 night)
    val weather: WeatherType = WeatherType.CLEAR,
    val quality: QualityTier = QualityTier.BALANCED,
    val screenShakeEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val autoDayCycle: Boolean = true,
)

data class HudStats(
    val destructionPercent: Int = 0,
    val intactBlocks: Int = 0,
    val totalInitialBlocks: Int = 0,
    val destroyedCount: Int = 0,
    val debrisCount: Int = 0,
    val activeFires: Int = 0,
    val activeFields: Int = 0,
    val activeProjectiles: Int = 0,
    val enemiesAlive: Int = 0,
    val waveNumber: Int = 1,
    val playerHp: Int = 100,
    val energyReleasedKj: Long = 0,
    val peakCombo: Int = 0,
    val currentCombo: Int = 0,
    val fps: Int = 60,
    val timeMode: TimeMode = TimeMode.NORMAL,
    val rewindBufferPct: Int = 0,
    val challengeGoalText: String = "",
    val challengeCompleted: Boolean = false,
)

fun Long.toComposeColor(): Color = Color(this)
