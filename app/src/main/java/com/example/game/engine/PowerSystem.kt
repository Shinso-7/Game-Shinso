package com.example.game.engine

import com.example.game.model.*
import kotlin.math.*
import kotlin.random.Random

/**
 * Executes all 12 supernatural magic powers, 9 ballistic/energy weapons,
 * time manipulation abilities, and sandbox build/edit tools.
 */
object PowerSystem {

    fun cast(
        engine: ApocalypseEngine,
        power: PowerId,
        targetX: Float,
        targetY: Float,
        fromX: Float = engine.player.x,
        fromY: Float = engine.player.y - 12f,
    ) {
        val cfg = engine.powerConfig
        val frozen = engine.timeMode == TimeMode.FROZEN
        val dx = targetX - fromX
        val dy = targetY - fromY
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val nx = dx / dist
        val ny = dy / dist

        when (power) {
            // ── MAGIC ──────────────────────────────────────────────────────────
            PowerId.FIREBALL -> {
                val spd = 680f
                engine.projectiles.add(
                    Projectile(
                        id = engine.nextEntityId(),
                        kind = ProjectileKind.FIREBALL,
                        x = fromX + nx * 24f, y = fromY + ny * 24f,
                        vx = nx * spd, vy = ny * spd,
                        radius = 15f * cfg.objectScale,
                        damage = 140f * cfg.intensity,
                        blastRadius = 128f * cfg.radiusScale,
                        life = 3.5f,
                        colorHex = 0xFFFF6D26,
                        gravityScale = 0.25f,
                        temporalFrozen = frozen,
                    )
                )
                engine.sfx.playShot(220f)
            }

            PowerId.FIRESTORM -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.FIRESTORM,
                        x = targetX, y = targetY,
                        radius = 175f * cfg.radiusScale,
                        strength = 220f * cfg.intensity,
                        life = 5.5f, maxLife = 5.5f,
                    )
                )
                engine.triggerExplosion(targetX, targetY, 110f * cfg.radiusScale, 110f * cfg.intensity, 0xFFFF4B1F, true)
            }

            PowerId.LIGHTNING -> {
                val skyY = (targetY - 580f).coerceAtLeast(0f)
                engine.spawnLightningBolt(targetX + (Random.nextFloat() - 0.5f) * 80f, skyY, targetX, targetY, 0xFFFFF46B, 6f)
                engine.spawnLightningBolt(targetX + (Random.nextFloat() - 0.5f) * 40f, skyY, targetX, targetY, 0xFFFFFFFF, 2.5f)
                engine.sfx.playLightning()
                engine.triggerExplosion(targetX, targetY, 96f * cfg.radiusScale, 195f * cfg.intensity, 0xFFFFF04B, true)
                electrifyNearby(engine, targetX, targetY, 210f * cfg.radiusScale)
            }

            PowerId.CHAIN_LIGHTNING -> {
                engine.sfx.playLightning()
                val targets = engine.blocks
                    .filter { !it.isDestroyed && hypot(it.x - targetX, it.y - targetY) < 280f * cfg.radiusScale }
                    .sortedBy { if (it.material.conductive) 0 else 1 }
                    .take(8)
                var px = fromX; var py = fromY
                if (targets.isEmpty()) {
                    engine.spawnLightningBolt(px, py, targetX, targetY, 0xFF6DF4FF, 4.5f)
                    engine.spawnSparks(targetX, targetY, 12, 0xFF6DF4FF)
                } else {
                    for (t in targets) {
                        engine.spawnLightningBolt(px, py, t.x, t.y, 0xFF6DF4FF, 4f)
                        t.electricCharge = 1.5f
                        engine.damageBlock(t, 95f * cfg.intensity, t.x, t.y)
                        engine.spawnSparks(t.x, t.y, 6, 0xFF9DF7FF)
                        px = t.x; py = t.y
                    }
                    electrifyNearby(engine, px, py, 160f)
                }
            }

            PowerId.BLACK_HOLE -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.BLACK_HOLE,
                        x = targetX, y = targetY,
                        radius = 230f * cfg.radiusScale,
                        strength = 540f * cfg.intensity,
                        life = 6.5f, maxLife = 6.5f,
                    )
                )
                engine.spawnRing(targetX, targetY, 240f * cfg.radiusScale, 0xFFC56CFF)
                engine.sfx.playSingularity()
            }

            PowerId.GRAVITY_WELL -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.GRAVITY_WELL,
                        x = targetX, y = targetY,
                        radius = 260f * cfg.radiusScale,
                        strength = 620f * cfg.intensity,
                        life = 6.0f, maxLife = 6.0f,
                    )
                )
                engine.spawnRing(targetX, targetY, 220f * cfg.radiusScale, 0xFF5C8DFF)
                engine.sfx.playSingularity()
            }

            PowerId.REVERSE_GRAV -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.ANTI_GRAVITY,
                        x = targetX, y = targetY,
                        radius = 280f * cfg.radiusScale,
                        strength = 520f * cfg.intensity,
                        life = 6.5f, maxLife = 6.5f,
                    )
                )
                engine.spawnRing(targetX, targetY, 260f * cfg.radiusScale, 0xFF61FFE0)
                engine.sfx.playTimeShift(false)
            }

            PowerId.EARTHQUAKE -> {
                engine.shakeMag = max(engine.shakeMag, 28f)
                engine.sfx.playExplosion(1.6f)
                engine.onHaptic?.invoke(true)
                val r = 460f * cfg.radiusScale
                val gy = engine.groundYAt(targetX)
                engine.carveCrater(targetX - 90f, 110f, 38f * cfg.intensity)
                engine.carveCrater(targetX + 85f, 120f, 44f * cfg.intensity)
                engine.spawnRing(targetX, gy, r * 0.7f, 0xFFD99A4E)
                for (b in engine.blocks) {
                    val d = abs(b.x - targetX)
                    if (d < r) {
                        val f = 1f - d / r
                        b.isSleeping = false
                        if (f > 0.2f) b.isAnchored = false
                        b.vy -= (180f + Random.nextFloat() * 210f) * f * cfg.intensity
                        b.vx += (Random.nextFloat() - 0.5f) * 260f * f
                        b.omega += (Random.nextFloat() - 0.5f) * 4f
                        engine.damageBlock(b, 55f * f * cfg.intensity, b.x, b.y)
                    }
                }
                // Erupt boulders
                repeat(4) { i ->
                    engine.projectiles.add(
                        Projectile(
                            engine.nextEntityId(), ProjectileKind.BOULDER,
                            targetX + (i - 1.5f) * 90f, gy - 14f,
                            (Random.nextFloat() - 0.5f) * 260f, -380f - Random.nextFloat() * 200f,
                            16f, 120f, 70f, 3.5f, 0xFF8C867E, bouncesLeft = 1, gravityScale = 0.9f, temporalFrozen = frozen,
                        )
                    )
                }
            }

            PowerId.ICE_NOVA -> {
                val r = 210f * cfg.radiusScale
                engine.sfx.playIce()
                engine.spawnRing(targetX, targetY, r * 1.1f, 0xFF9BE7FF)
                for (b in engine.blocks) {
                    if (hypot(b.x - targetX, b.y - targetY) < r) {
                        b.isFrozen = true
                        b.isOnFire = false
                        b.temperature = -80f
                        b.vx = 0f; b.vy = 0f; b.omega = 0f
                    }
                }
                for (e in engine.enemies) {
                    if (hypot(e.x - targetX, e.y - targetY) < r) {
                        e.isFrozen = true
                        e.hp -= 25f
                    }
                }
                repeat(4) { i ->
                    val a = -0.6f + i * 0.4f
                    engine.projectiles.add(
                        Projectile(
                            engine.nextEntityId(), ProjectileKind.ICE_SPIKE,
                            fromX, fromY,
                            cos(engine.player.aimAngle + a) * 640f, sin(engine.player.aimAngle + a) * 640f,
                            10f, 65f * cfg.intensity, 48f, 2.2f, 0xFF9BE7FF, 0, 0.1f, frozen,
                        )
                    )
                }
            }

            PowerId.TORNADO -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.TORNADO,
                        x = targetX, y = engine.groundYAt(targetX) - 110f,
                        radius = 190f * cfg.radiusScale,
                        strength = 580f * cfg.intensity,
                        life = 8.0f, maxLife = 8.0f,
                    )
                )
                engine.sfx.playSingularity()
            }

            // ── WEAPONS ────────────────────────────────────────────────────────
            PowerId.PISTOL -> fireBullet(engine, fromX, fromY, nx, ny, 920f, 5f, 38f * cfg.intensity, 0f, 0xFFE2E8F0, frozen, 680f)
            PowerId.ASSAULT_RIFLE -> fireBullet(engine, fromX, fromY, nx, ny, 980f, 4.5f, 26f * cfg.intensity, 0f, 0xFFFFD166, frozen, 760f)
            PowerId.SHOTGUN -> {
                engine.sfx.playShot(280f)
                repeat(7) {
                    val spread = (Random.nextFloat() - 0.5f) * 0.24f
                    val a = atan2(ny, nx) + spread
                    engine.projectiles.add(
                        Projectile(
                            engine.nextEntityId(), ProjectileKind.PELLET,
                            fromX + cos(a) * 20f, fromY + sin(a) * 20f,
                            cos(a) * (760f + Random.nextFloat() * 140f),
                            sin(a) * (760f + Random.nextFloat() * 140f),
                            4f, 22f * cfg.intensity, 0f, 1.4f, 0xFFFFB04B, 1, 0.15f, frozen,
                        )
                    )
                }
            }
            PowerId.SNIPER -> {
                engine.sfx.playShot(920f)
                engine.beams.add(BeamFlash(fromX, fromY, fromX + nx * 1600f, fromY + ny * 1600f, 0.22f, 0.22f, 0xFF39E09B, 5f))
                fireBullet(engine, fromX, fromY, nx, ny, 1450f, 6f, 165f * cfg.intensity, 48f, 0xFF39E09B, frozen, 920f)
            }
            PowerId.ROCKET -> {
                engine.sfx.playShot(180f)
                engine.projectiles.add(
                    Projectile(
                        engine.nextEntityId(), ProjectileKind.ROCKET,
                        fromX + nx * 24f, fromY + ny * 24f,
                        nx * 640f, ny * 640f,
                        8f, 165f * cfg.intensity, 138f * cfg.radiusScale, 4f, 0xFFFF595E, 0, 0.08f, frozen,
                    )
                )
            }
            PowerId.GRENADE -> {
                engine.sfx.playShot(240f)
                engine.projectiles.add(
                    Projectile(
                        engine.nextEntityId(), ProjectileKind.GRENADE,
                        fromX + nx * 20f, fromY + ny * 20f,
                        nx * 540f, ny * 540f - 120f,
                        9f, 145f * cfg.intensity, 125f * cfg.radiusScale, 3.2f, 0xFF8AC926, bouncesLeft = 2, gravityScale = 0.78f, temporalFrozen = frozen,
                    )
                )
            }
            PowerId.PLASMA -> {
                engine.sfx.playShot(480f)
                engine.projectiles.add(
                    Projectile(
                        engine.nextEntityId(), ProjectileKind.PLASMA,
                        fromX + nx * 22f, fromY + ny * 22f,
                        nx * 740f, ny * 740f,
                        13f * cfg.objectScale, 155f * cfg.intensity, 118f * cfg.radiusScale, 3.2f, 0xFFFF4EDB, 0, 0f, frozen,
                    )
                )
            }
            PowerId.DISINTEGRATOR -> {
                engine.sfx.playShot(1200f)
                engine.projectiles.add(
                    Projectile(
                        engine.nextEntityId(), ProjectileKind.DISINTEGRATOR,
                        fromX + nx * 22f, fromY + ny * 22f,
                        nx * 960f, ny * 960f,
                        12f, 999f, 75f * cfg.radiusScale, 2.2f, 0xFFFF3B8D, 0, 0f, frozen,
                    )
                )
            }

            // ── TIME MANIPULATION ──────────────────────────────────────────────
            PowerId.TIME_STOP -> engine.setTimeMode(if (engine.timeMode == TimeMode.FROZEN) TimeMode.NORMAL else TimeMode.FROZEN)
            PowerId.TIME_SLOW -> engine.setTimeMode(if (engine.timeMode == TimeMode.SLOW) TimeMode.NORMAL else TimeMode.SLOW)
            PowerId.TIME_FAST -> engine.setTimeMode(if (engine.timeMode == TimeMode.FAST) TimeMode.NORMAL else TimeMode.FAST)
            PowerId.TIME_BUBBLE -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.TIME_BUBBLE,
                        x = targetX, y = targetY,
                        radius = 185f * cfg.radiusScale,
                        strength = 1f, life = 9f, maxLife = 9f,
                    )
                )
                engine.spawnRing(targetX, targetY, 185f * cfg.radiusScale, 0xFF38E8C6)
                engine.sfx.playTimeShift(true)
            }
            PowerId.TEMPORAL_BOMB -> {
                engine.fields.add(
                    ForceField(
                        id = engine.nextEntityId(),
                        kind = FieldKind.TEMPORAL_BOMB,
                        x = targetX, y = targetY,
                        radius = 180f * cfg.radiusScale,
                        strength = 250f * cfg.intensity,
                        life = if (frozen) 999f else 2.2f,
                        maxLife = 2.2f,
                        detonateWhenResumed = true,
                    )
                )
                engine.spawnRing(targetX, targetY, 55f, 0xFFFF7A26)
                engine.sfx.playTimeShift(true)
            }

            // ── SANDBOX BUILD TOOLS ────────────────────────────────────────────
            PowerId.SPAWN_CONCRETE -> spawnBlock(engine, targetX, targetY, 56f * cfg.objectScale, 42f * cfg.objectScale, cfg.spawnMaterial)
            PowerId.SPAWN_GLASS -> spawnBlock(engine, targetX, targetY, 54f * cfg.objectScale, 54f * cfg.objectScale, MaterialType.GLASS)
            PowerId.SPAWN_TNT -> spawnBlock(engine, targetX, targetY, 30f * cfg.objectScale, 36f * cfg.objectScale, MaterialType.EXPLOSIVE, BlockRole.BARREL)
            PowerId.SPAWN_FUEL -> spawnBlock(engine, targetX, targetY, 24f * cfg.objectScale, 34f * cfg.objectScale, MaterialType.FUEL, BlockRole.BARREL)
            PowerId.SPAWN_REACTOR -> spawnBlock(engine, targetX, targetY, 38f * cfg.objectScale, 46f * cfg.objectScale, MaterialType.ELECTRIC, BlockRole.REACTOR)
            PowerId.SPAWN_WATER_PIPE -> spawnBlock(engine, targetX, targetY, 36f * cfg.objectScale, 44f * cfg.objectScale, MaterialType.PIPE, BlockRole.PIPE)
            PowerId.SPAWN_CAR -> {
                val bld = engine.nextBuildId()
                WorldBuilder.addVehicle(targetX, targetY, bld) { x, y, w, h, m, r, id, anc, st ->
                    val blk = Block(engine.nextEntityId(), x, y, w, h, m, r, id, isStatic = st, isAnchored = anc, isSleeping = false)
                    engine.addBlockDirect(blk)
                    blk
                }
            }
            PowerId.SPAWN_TOWER -> {
                val temp = mutableListOf<Block>()
                WorldBuilder.spawnMiniTower(targetX, engine.groundYAt(targetX), engine.nextBuildId(), cfg.objectScale, engine::nextEntityId, temp)
                temp.forEach { engine.addBlockDirect(it) }
                engine.totalInitialBlocks += temp.size
            }
            PowerId.SPAWN_NPC -> {
                engine.enemies.add(EnemyActor(engine.nextEntityId(), targetX, targetY))
                engine.spawnRing(targetX, targetY, 45f, 0xFFFF595E)
            }
            PowerId.SANDBOX_FREEZE -> {
                val r = 110f * cfg.radiusScale
                engine.blocks.filter { hypot(it.x - targetX, it.y - targetY) < r }.forEach {
                    it.isFrozen = !it.isFrozen
                    it.vx = 0f; it.vy = 0f; it.omega = 0f
                }
                engine.spawnRing(targetX, targetY, r, 0xFF9BE7FF)
            }
            PowerId.SANDBOX_REPAIR -> {
                engine.repairAll()
            }
            PowerId.SANDBOX_DELETE -> {
                val r = 95f * cfg.radiusScale
                val toRemove = engine.blocks.filter { hypot(it.x - targetX, it.y - targetY) < r }
                toRemove.forEach { engine.removeBlockDirect(it) }
                engine.spawnRing(targetX, targetY, r, 0xFFFF3B5C)
            }
            else -> {}
        }
    }

    fun fireContinuousBeam(engine: ApocalypseEngine, targetX: Float, targetY: Float, dt: Float) {
        val isEnergy = engine.activePower == PowerId.ENERGY_BEAM
        val fx = engine.player.x
        val fy = engine.player.y - 12f
        val dx = targetX - fx
        val dy = targetY - fy
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = dx / len
        val ny = dy / len

        var hitX = fx + nx * 1050f
        var hitY = fy + ny * 1050f
        val steps = 28
        val stepLen = 38f
        for (i in 1..steps) {
            val sx = fx + nx * (i * stepLen)
            val sy = fy + ny * (i * stepLen)
            if (sy >= engine.groundYAt(sx)) {
                hitX = sx; hitY = sy
                if (isEnergy) engine.carveCrater(sx, 28f * engine.powerConfig.radiusScale, 12f * dt)
                break
            }
            val hitBlock = engine.blocks.firstOrNull { !it.isDestroyed && abs(sx - it.x) < it.w * 0.55f && abs(sy - it.y) < it.h * 0.55f }
            if (hitBlock != null) {
                hitX = sx; hitY = sy
                val dmg = (if (isEnergy) 360f else 220f) * engine.powerConfig.intensity * dt
                engine.damageBlock(hitBlock, dmg, sx, sy)
                hitBlock.isSleeping = false
                hitBlock.vx += nx * 140f * dt
                hitBlock.vy += ny * 140f * dt
                hitBlock.temperature += 280f * dt
                if (hitBlock.material.flammable && hitBlock.temperature > 110f) {
                    hitBlock.isOnFire = true; hitBlock.fireLife = 5f
                }
                break
            }
            val hitEnemy = engine.enemies.firstOrNull { hypot(sx - it.x, sy - it.y) < it.radius + 8f }
            if (hitEnemy != null) {
                hitX = sx; hitY = sy
                hitEnemy.hp -= 240f * engine.powerConfig.intensity * dt
                break
            }
        }
        engine.beamActive = true
        engine.beamEndX = hitX
        engine.beamEndY = hitY
        engine.beamColorHex = if (isEnergy) 0xFF2CE6FF else 0xFFFF3B8D
        engine.shakeMag = max(engine.shakeMag, if (isEnergy) 4.5f else 2.2f)
        if (Random.nextFloat() < 0.75f) {
            engine.spawnSparks(hitX, hitY, 2, engine.beamColorHex)
        }
    }

    private fun fireBullet(
        engine: ApocalypseEngine,
        fx: Float, fy: Float, nx: Float, ny: Float,
        spd: Float, rad: Float, dmg: Float, blast: Float,
        colorHex: Long, frozen: Boolean, pitch: Float,
    ) {
        engine.sfx.playShot(pitch)
        engine.projectiles.add(
            Projectile(
                engine.nextEntityId(), ProjectileKind.BULLET,
                fx + nx * 22f, fy + ny * 22f,
                nx * spd, ny * spd, rad, dmg, blast, 2.5f, colorHex, 0, 0.08f, frozen,
            )
        )
    }

    private fun electrifyNearby(engine: ApocalypseEngine, cx: Float, cy: Float, radius: Float) {
        for (b in engine.blocks) {
            if (!b.isDestroyed && b.material.conductive && hypot(b.x - cx, b.y - cy) < radius) {
                b.electricCharge = 2.0f
                if (b.material == MaterialType.ELECTRIC || b.material.explosive) {
                    engine.damageBlock(b, 140f, b.x, b.y)
                }
            }
        }
        for (l in engine.liquids) {
            if (l.active && hypot(l.x - cx, l.y - cy) < radius) {
                l.electrified = true
            }
        }
    }

    private fun spawnBlock(engine: ApocalypseEngine, x: Float, y: Float, w: Float, h: Float, mat: MaterialType, role: BlockRole = BlockRole.WALL) {
        val b = Block(engine.nextEntityId(), x, y, w, h, mat, role, engine.nextBuildId(), isAnchored = false, isSleeping = false)
        engine.addBlockDirect(b)
        engine.totalInitialBlocks++
        engine.spawnRing(x, y, 36f, mat.accentColor)
    }
}
