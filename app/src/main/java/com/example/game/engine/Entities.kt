package com.example.game.engine

import com.example.game.model.BlockRole
import com.example.game.model.MaterialType

/**
 * Compact entity classes for the 2D physics simulation engine.
 * Designed to avoid excessive allocations during high-chaos destruction frames.
 */
class Block(
    val id: Int,
    var x: Float,
    var y: Float,
    var w: Float,
    var h: Float,
    var material: MaterialType,
    var role: BlockRole = BlockRole.WALL,
    val buildingId: Int = 0,
    var angle: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var omega: Float = 0f,
    var durability: Float = material.baseDurability * ((w * h) / 1400f).coerceIn(0.6f, 2.4f),
    var maxDurability: Float = durability,
    var isStatic: Boolean = false,
    var isFrozen: Boolean = false,
    var isSleeping: Boolean = true,
    var isAnchored: Boolean = false, // Intact structural bond to building support
    var isOnFire: Boolean = false,
    var fireLife: Float = 0f,
    var temperature: Float = 20f,
    var electricCharge: Float = 0f,
    var bendOffset: Float = 0f, // Steel deformation visual
    val initialX: Float = x,
    val initialY: Float = y,
    val initialAngle: Float = angle,
    val initialDurability: Float = durability,
    val supportIds: MutableList<Int> = mutableListOf(),
) {
    val mass: Float
        get() = if (isStatic || isFrozen) Float.POSITIVE_INFINITY else ((w * h) / 900f * material.density).coerceIn(0.25f, 80f)

    val invMass: Float
        get() = if (isStatic || isFrozen) 0f else 1f / mass

    val damageRatio: Float
        get() = (1f - (durability / maxDurability.coerceAtLeast(1f))).coerceIn(0f, 1f)

    val isDestroyed: Boolean
        get() = durability <= 0f
}

enum class ProjectileKind {
    BULLET, PELLET, SNIPER, ROCKET, GRENADE, FIREBALL, PLASMA, ICE_SPIKE, BOULDER, DISINTEGRATOR
}

class Projectile(
    val id: Int,
    var kind: ProjectileKind,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    var damage: Float,
    var blastRadius: Float,
    var life: Float,
    var colorHex: Long,
    var bouncesLeft: Int = 0,
    var gravityScale: Float = 0.45f,
    var temporalFrozen: Boolean = false,
    var isEnemy: Boolean = false,
)

enum class FieldKind {
    BLACK_HOLE, GRAVITY_WELL, ANTI_GRAVITY, TORNADO, TIME_BUBBLE, FIRESTORM, TEMPORAL_BOMB
}

class ForceField(
    val id: Int,
    val kind: FieldKind,
    var x: Float,
    var y: Float,
    var radius: Float,
    var strength: Float,
    var life: Float,
    var maxLife: Float,
    var phase: Float = 0f,
    var detonateWhenResumed: Boolean = false,
)

enum class ParticleKind {
    DEBRIS, GLASS, SPARK, SMOKE, FIRE, SHOCKWAVE, SNOW, RAIN, ASH, ENERGY, WATER_MIST
}

class Particle(
    var active: Boolean = false,
    var kind: ParticleKind = ParticleKind.SPARK,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var size: Float = 4f,
    var angle: Float = 0f,
    var omega: Float = 0f,
    var life: Float = 0f,
    var maxLife: Float = 1f,
    var colorHex: Long = 0xFFFFFFFF,
    var gravityScale: Float = 1f,
)

class LiquidDrop(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var life: Float = 0f,
    var electrified: Boolean = false,
)

class LightningArc(
    var points: FloatArray,
    var life: Float,
    var maxLife: Float,
    var colorHex: Long,
    var thickness: Float,
)

class BeamFlash(
    var x1: Float,
    var y1: Float,
    var x2: Float,
    var y2: Float,
    var life: Float,
    var maxLife: Float,
    var colorHex: Long,
    var width: Float,
)

class EnemyActor(
    val id: Int,
    var x: Float,
    var y: Float,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var hp: Float = 75f,
    var maxHp: Float = 75f,
    var radius: Float = 20f,
    var fireCooldown: Float = 1.6f,
    var isFrozen: Boolean = false,
    var isBoss: Boolean = false,
    var bobPhase: Float = 0f,
)

class CloneAction(
    val timeOffset: Float,
    val x: Float,
    val y: Float,
    val aimAngle: Float,
    val castPower: com.example.game.model.PowerId?,
)

class TimeClone(
    val id: Int,
    val actions: List<CloneAction>,
    var elapsed: Float = 0f,
    var lastFiredIdx: Int = -1,
    var x: Float = 0f,
    var y: Float = 0f,
    var aimAngle: Float = 0f,
)

class PlayerState(
    var x: Float = 760f,
    var y: Float = 420f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var facingRight: Boolean = true,
    var aimAngle: Float = 0f,
    var hp: Float = 100f,
    var isFlying: Boolean = true,
    var castAnim: Float = 0f,
    var walkCycle: Float = 0f,
    var cloakWave: Float = 0f,
)

/**
 * Compact snapshot for smooth Time Reversal reconstruction!
 * Stores block transforms, durability, active fire/freeze, and terrain heights.
 */
class WorldSnapshot(
    val terrainHeights: FloatArray,
    val scorchMarks: FloatArray,
    val blockIds: IntArray,
    val blockX: FloatArray,
    val blockY: FloatArray,
    val blockA: FloatArray,
    val blockVx: FloatArray,
    val blockVy: FloatArray,
    val blockDur: FloatArray,
    val blockFlags: ByteArray, // bit0: onFire, bit1: frozen, bit2: anchored, bit3: sleeping
    val blockMaterialIdx: ByteArray,
    val blockW: FloatArray,
    val blockH: FloatArray,
    val blockRoleIdx: ByteArray,
    val blockBuildingId: IntArray,
    val destroyedCount: Int,
)

class SnapshotRing(private val capacity: Int = 180) {
    private val buffer = arrayOfNulls<WorldSnapshot>(capacity)
    private var head = 0
    var count = 0
        private set

    fun push(snapshot: WorldSnapshot) {
        buffer[head] = snapshot
        head = (head + 1) % capacity
        if (count < capacity) count++
    }

    fun pop(): WorldSnapshot? {
        if (count <= 0) return null
        head = (head - 1 + capacity) % capacity
        val snap = buffer[head]
        buffer[head] = null
        count--
        return snap
    }

    fun clear() {
        for (i in buffer.indices) buffer[i] = null
        head = 0
        count = 0
    }

    val fillPercent: Int
        get() = ((count.toFloat() / capacity.toFloat()) * 100f).toInt().coerceIn(0, 100)
}
