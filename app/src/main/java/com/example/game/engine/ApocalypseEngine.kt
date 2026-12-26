package com.example.game.engine

import android.content.Context
import com.example.game.model.*
import kotlin.math.*
import kotlin.random.Random

/**
 * Core 2D physics simulation & destruction engine for Apocalypse.
 * Handles structural integrity, progressive collapse, terrain cratering,
 * water/fire/electricity propagation, time manipulation, snapshot rewind,
 * pooled particles, enemies, and camera shake.
 */
class ApocalypseEngine(context: Context? = null) {
    val sfx = SoundFx()
    val player = PlayerState()

    var mode: GameMode = GameMode.SANDBOX
    var activePower: PowerId = PowerId.FIREBALL
    var powerConfig = PowerConfig()
    var env = EnvironmentSettings()
    var playerForm: PlayerForm = PlayerForm.ASTRAL

    var timeMode: TimeMode = TimeMode.NORMAL
        private set
    var timeScale: Float = 1f

    // Camera in world coordinates (center X, center Y, zoom)
    var camX = 1150f
    var camY = 560f
    var camZoom = 0.85f
    var shakeMag = 0f
    var flashAlpha = 0f
    var flashColorHex = 0xFFFFFFFF

    // World buffers
    var terrain = FloatArray(WorldBuilder.TERRAIN_SEGMENTS + 1) { WorldBuilder.BASE_GROUND_Y }
    var scorch = FloatArray(WorldBuilder.TERRAIN_SEGMENTS + 1) { 0f }
    var hasRiver = false
    var riverStartX = 0f
    var riverEndX = 0f

    val blocks = ArrayList<Block>(512)
    private val blockMap = HashMap<Int, Block>(512)
    val projectiles = ArrayList<Projectile>(128)
    val fields = ArrayList<ForceField>(24)
    val enemies = ArrayList<EnemyActor>(32)
    val clones = ArrayList<TimeClone>(8)
    val lightningArcs = ArrayList<LightningArc>(24)
    val beams = ArrayList<BeamFlash>(24)
    val particles = Array(550) { Particle() }
    val liquids = Array(200) { LiquidDrop() }
    private var particleCursor = 0
    private var liquidCursor = 0

    // Rewind ring buffer + clone recording
    val history = SnapshotRing(180)
    private val recordedActions = ArrayList<CloneAction>(240)
    private var recordClock = 0f
    private var snapshotTimer = 0f

    // Telekinesis state
    var grabActive = false
    var grabTargetX = 0f
    var grabTargetY = 0f
    val grabbedIds = HashSet<Int>()

    // Active continuous beam visual target
    var beamActive = false
    var beamEndX = 0f
    var beamEndY = 0f
    var beamColorHex = 0xFF2CE6FF

    // Progression & stats
    private var nextId = 1
    private var nextBuildingId = 500
    var totalInitialBlocks = 0
    var destroyedCount = 0
    var energyReleasedKj = 0L
    var currentCombo = 0
    var peakCombo = 0
    private var comboTimer = 0f
    var challengeBuildingId = 0
    var challengeLabel = ""
    var challengeInitialCount = 0
    var challengeCompleted = false
    var waveNumber = 1
    private var waveCooldown = 0f
    private var stormFlashTimer = 4f
    private var continuousFireCooldown = 0f
    private var frameCounter = 0
    private var fpsClock = 0f
    var measuredFps = 60

    // Render helper: total world elapsed time (never freezes for UI glow)
    var visualTime = 0f

    // Optional haptic callback
    var onHaptic: ((heavy: Boolean) -> Unit)? = null

    init {
        context?.let { /* reserved for future local prefs */ }
        loadMode(GameMode.SANDBOX)
    }

    fun nextEntityId(): Int = nextId++
    fun nextBuildId(): Int = nextBuildingId++

    fun loadMode(newMode: GameMode) {
        mode = newMode
        blocks.clear()
        blockMap.clear()
        projectiles.clear()
        fields.clear()
        enemies.clear()
        clones.clear()
        lightningArcs.clear()
        beams.clear()
        grabbedIds.clear()
        grabActive = false
        beamActive = false
        recordedActions.clear()
        history.clear()
        for (p in particles) p.active = false
        for (l in liquids) l.active = false

        val built = WorldBuilder.build(newMode)
        terrain = built.terrain
        scorch = built.scorch
        hasRiver = built.hasRiver
        riverStartX = built.riverStartX
        riverEndX = built.riverEndX
        blocks.addAll(built.blocks)
        built.blocks.forEach { blockMap[it.id] = it }
        enemies.addAll(built.enemies)
        nextId = built.nextId
        challengeBuildingId = built.challengeBuildingId
        challengeLabel = built.challengeLabel
        challengeInitialCount = blocks.count { it.buildingId == challengeBuildingId && challengeBuildingId != 0 }
        challengeCompleted = false

        player.x = built.playerSpawnX
        player.y = built.playerSpawnY
        player.vx = 0f
        player.vy = 0f
        player.hp = 100f

        camX = built.playerSpawnX + 220f
        camY = 560f
        camZoom = 0.80f

        totalInitialBlocks = blocks.size.coerceAtLeast(1)
        destroyedCount = 0
        energyReleasedKj = 0L
        currentCombo = 0
        peakCombo = 0
        waveNumber = 1
        waveCooldown = 3f
        timeMode = TimeMode.NORMAL
        timeScale = 1f
        captureSnapshot()
    }

    fun groundYAt(worldX: Float): Float {
        val seg = (worldX / WorldBuilder.SEGMENT_WIDTH).coerceIn(0f, WorldBuilder.TERRAIN_SEGMENTS - 0.001f)
        val i = seg.toInt()
        val f = seg - i
        return terrain[i] * (1f - f) + terrain[i + 1] * f
    }

    fun carveCrater(cx: Float, radius: Float, depth: Float) {
        val minI = ((cx - radius) / WorldBuilder.SEGMENT_WIDTH).toInt().coerceIn(1, WorldBuilder.TERRAIN_SEGMENTS - 1)
        val maxI = ((cx + radius) / WorldBuilder.SEGMENT_WIDTH).toInt().coerceIn(1, WorldBuilder.TERRAIN_SEGMENTS - 1)
        for (i in minI..maxI) {
            val wx = i * WorldBuilder.SEGMENT_WIDTH
            val d = abs(wx - cx) / radius
            if (d < 1f) {
                val carve = (1f - d * d) * depth
                terrain[i] = (terrain[i] + carve).coerceIn(420f, 975f)
                scorch[i] = (scorch[i] + (1f - d) * 0.7f).coerceAtMost(1f)
            }
        }
        // Wake blocks resting over the crater
        for (b in blocks) {
            if (abs(b.x - cx) < radius + b.w) {
                b.isSleeping = false
                if (b.role == BlockRole.FOUNDATION && abs(b.x - cx) < radius * 0.85f) {
                    b.isAnchored = false
                }
            }
        }
    }

    fun step(realDt: Float, moveX: Float, moveY: Float, isHoldingCast: Boolean, aimWorldX: Float, aimWorldY: Float) {
        val clampedRealDt = realDt.coerceIn(0.001f, 0.035f)
        visualTime += clampedRealDt
        frameCounter++
        fpsClock += clampedRealDt
        if (fpsClock >= 0.5f) {
            measuredFps = (frameCounter / fpsClock).roundToInt().coerceIn(1, 120)
            frameCounter = 0
            fpsClock = 0f
        }

        // Decay screen flash & shake smoothly regardless of time stop
        shakeMag = (shakeMag - clampedRealDt * 42f).coerceAtLeast(0f)
        flashAlpha = (flashAlpha - clampedRealDt * 2.8f).coerceAtLeast(0f)
        if (comboTimer > 0f) {
            comboTimer -= clampedRealDt
            if (comboTimer <= 0f) currentCombo = 0
        }

        // Auto day/night cycle
        if (env.autoDayCycle && timeMode != TimeMode.FROZEN) {
            env = env.copy(timeOfDay = (env.timeOfDay + clampedRealDt * 0.0035f) % 1f)
        }

        // Player ALWAYS moves freely even during Time Stop!
        updatePlayer(clampedRealDt, moveX, moveY, aimWorldX, aimWorldY)

        // Handle Rewind Mode
        if (timeMode == TimeMode.REVERSE) {
            val snap = history.pop()
            if (snap != null) {
                applySnapshot(snap)
            } else {
                setTimeMode(TimeMode.NORMAL)
            }
            updateParticles(clampedRealDt * 0.3f, 0f)
            return
        }

        // Continuous cast / telekinesis / beam
        beamActive = false
        if (isHoldingCast) {
            if (activePower == PowerId.TIME_REVERSE) {
                val snap = history.pop()
                if (snap != null) applySnapshot(snap)
                return
            }
            continuousFireCooldown -= clampedRealDt
            if (activePower == PowerId.TELEKINESIS) {
                if (!grabActive) beginTelekinesis(aimWorldX, aimWorldY)
                grabTargetX = aimWorldX
                grabTargetY = aimWorldY
                updateTelekinesis(clampedRealDt)
            } else if (activePower == PowerId.ENERGY_BEAM || activePower == PowerId.LASER) {
                PowerSystem.fireContinuousBeam(this, aimWorldX, aimWorldY, clampedRealDt)
            } else if (activePower.isContinuous && continuousFireCooldown <= 0f) {
                PowerSystem.cast(this, activePower, aimWorldX, aimWorldY)
                continuousFireCooldown = when (activePower) {
                    PowerId.ASSAULT_RIFLE -> 0.09f
                    else -> 0.14f
                }
            }
        } else if (grabActive) {
            releaseTelekinesis()
        }

        // Record player actions for Time Clones
        if (timeMode != TimeMode.FROZEN) {
            recordClock += clampedRealDt
            if (recordClock >= 0.08f) {
                recordedActions.add(
                    CloneAction(
                        timeOffset = recordClock,
                        x = player.x,
                        y = player.y,
                        aimAngle = player.aimAngle,
                        castPower = if (isHoldingCast && !activePower.isContinuous) activePower else null,
                    )
                )
                if (recordedActions.size > 110) recordedActions.removeAt(0)
                recordClock = 0f
            }
        }

        val simDt = clampedRealDt * timeScale
        if (simDt <= 0.0001f) {
            // World frozen: still fade UI beams slightly so flashes don't lock screen
            fadeVisualEffects(clampedRealDt * 0.15f)
            return
        }

        // Update world snapshot every ~0.12s for buttery Time Reversal
        snapshotTimer += clampedRealDt
        if (snapshotTimer >= 0.12f) {
            snapshotTimer = 0f
            captureSnapshot()
        }

        val substeps = env.quality.physicsSubsteps
        val subDt = simDt / substeps
        repeat(substeps) {
            updateForceFields(subDt)
            updateBlocks(subDt)
            updateProjectiles(subDt)
            updateLiquids(subDt)
        }
        updateEnemies(simDt)
        updateTimeClones(simDt)
        updateWeather(simDt)
        updateParticles(simDt, env.gravityMultiplier * 680f)
        fadeVisualEffects(clampedRealDt)
        updateModeRules(simDt)

        // Check newly destroyed blocks
        pruneDestroyedBlocks()
    }

    private fun updatePlayer(dt: Float, moveX: Float, moveY: Float, aimX: Float, aimY: Float) {
        val speed = 420f
        player.vx += (moveX * speed - player.vx) * (dt * 10f).coerceAtMost(1f)
        player.vy += (moveY * speed - player.vy) * (dt * 10f).coerceAtMost(1f)
        player.x = (player.x + player.vx * dt).coerceIn(60f, WorldBuilder.WORLD_WIDTH - 60f)
        val g = groundYAt(player.x) - 34f
        player.y = (player.y + player.vy * dt).coerceIn(70f, g)
        player.aimAngle = atan2(aimY - (player.y - 12f), aimX - player.x)
        player.facingRight = aimX >= player.x
        player.walkCycle += (abs(player.vx) * 0.03f + 1.2f) * dt
        player.cloakWave += dt * 4.5f
        player.castAnim = (player.castAnim - dt * 3f).coerceAtLeast(0f)
    }

    fun castAt(worldX: Float, worldY: Float) {
        if (activePower == PowerId.TELEKINESIS) {
            beginTelekinesis(worldX, worldY)
            grabTargetX = worldX
            grabTargetY = worldY
            return
        }
        if (activePower == PowerId.TIME_REVERSE) {
            setTimeMode(TimeMode.REVERSE)
            return
        }
        if (activePower == PowerId.TIME_CLONE) {
            spawnTimeClone()
            return
        }
        player.castAnim = 1f
        if (recordedActions.size < 120) {
            recordedActions.add(CloneAction(0.05f, player.x, player.y, player.aimAngle, activePower))
        }
        PowerSystem.cast(this, activePower, worldX, worldY)
    }

    fun setTimeMode(newMode: TimeMode) {
        val wasFrozen = timeMode == TimeMode.FROZEN
        timeMode = newMode
        timeScale = newMode.scale
        if (newMode == TimeMode.FROZEN) {
            sfx.playTimeShift(true)
            flashColorHex = 0xFF2CE6FF
            flashAlpha = 0.25f
        } else if (wasFrozen && newMode != TimeMode.FROZEN) {
            sfx.playTimeShift(false)
            // Release all frozen projectiles & temporal bombs simultaneously!
            for (p in projectiles) p.temporalFrozen = false
            val bombs = fields.filter { it.kind == FieldKind.TEMPORAL_BOMB && it.detonateWhenResumed }
            fields.removeAll(bombs.toSet())
            bombs.forEach { triggerExplosion(it.x, it.y, it.radius, it.strength, 0xFFFF8826, true) }
        }
    }

    fun spawnTimeClone() {
        if (recordedActions.isEmpty()) return
        val copy = ArrayList(recordedActions.takeLast(60))
        clones.add(TimeClone(nextEntityId(), copy, x = player.x, y = player.y))
        if (clones.size > 4) clones.removeAt(0)
        spawnRing(player.x, player.y, 70f, 0xFF2CE6FF)
        sfx.playTimeShift(false)
    }

    private fun localTimeScale(x: Float, y: Float): Float {
        var mult = 1f
        for (f in fields) {
            if (f.kind == FieldKind.TIME_BUBBLE) {
                val dx = x - f.x
                val dy = y - f.y
                if (dx * dx + dy * dy <= f.radius * f.radius) {
                    mult *= 0.12f
                }
            }
        }
        return mult
    }

    private fun beginTelekinesis(tx: Float, ty: Float) {
        grabbedIds.clear()
        grabActive = true
        val r = 135f * powerConfig.radiusScale
        val r2 = r * r
        for (b in blocks) {
            if (b.isStatic || b.isDestroyed) continue
            val dx = b.x - tx
            val dy = b.y - ty
            if (dx * dx + dy * dy <= r2) {
                grabbedIds.add(b.id)
                b.isSleeping = false
                b.isAnchored = false
                b.isFrozen = false
            }
        }
        if (grabbedIds.isEmpty()) {
            // Pull closest non-static block
            blocks.filter { !it.isStatic && !it.isDestroyed }
                .minByOrNull { (it.x - tx) * (it.x - tx) + (it.y - ty) * (it.y - ty) }
                ?.takeIf { hypot(it.x - tx, it.y - ty) < 280f }
                ?.let {
                    grabbedIds.add(it.id)
                    it.isSleeping = false
                    it.isAnchored = false
                }
        }
    }

    private fun updateTelekinesis(dt: Float) {
        if (grabbedIds.isEmpty()) return
        val strength = 15f * powerConfig.intensity
        val it = grabbedIds.iterator()
        while (it.hasNext()) {
            val b = blockMap[it.next()]
            if (b == null || b.isDestroyed) {
                it.remove()
                continue
            }
            val dx = grabTargetX - b.x
            val dy = grabTargetY - b.y
            b.vx = b.vx * 0.82f + dx * strength * dt * 10f
            b.vy = b.vy * 0.82f + dy * strength * dt * 10f
            b.omega = (b.omega * 0.9f) + (dx * 0.002f)
            b.isSleeping = false
        }
    }

    private fun releaseTelekinesis() {
        // Throw velocity preserved for exhilarating launches!
        grabbedIds.clear()
        grabActive = false
    }

    private fun updateForceFields(dt: Float) {
        val it = fields.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.life -= dt
            f.phase += dt * 4f
            if (f.life <= 0f) {
                if (f.kind == FieldKind.TEMPORAL_BOMB) {
                    triggerExplosion(f.x, f.y, f.radius, f.strength, 0xFFFF9A26, true)
                }
                it.remove()
                continue
            }
            if (f.kind == FieldKind.TIME_BUBBLE || f.kind == FieldKind.TEMPORAL_BOMB) continue

            val r = f.radius
            val r2 = r * r

            // Affect blocks
            for (b in blocks) {
                if (b.isStatic || b.isDestroyed) continue
                val dx = f.x - b.x
                val dy = f.y - b.y
                val d2 = dx * dx + dy * dy
                if (d2 > r2) continue
                val d = sqrt(d2).coerceAtLeast(18f)
                val falloff = 1f - (d / r)
                b.isSleeping = false
                when (f.kind) {
                    FieldKind.BLACK_HOLE -> {
                        val pull = f.strength * falloff * 2.1f * dt
                        b.vx += (dx / d) * pull - (dy / d) * pull * 0.25f
                        b.vy += (dy / d) * pull + (dx / d) * pull * 0.25f
                        b.omega += falloff * 4f * dt
                        if (d < r * 0.52f) b.isAnchored = false
                        if (d < 34f) b.durability -= 260f * dt * powerConfig.intensity
                    }
                    FieldKind.GRAVITY_WELL -> {
                        val pull = f.strength * falloff * 1.35f * dt
                        b.vx += (dx / d) * pull
                        b.vy += (dy / d) * pull
                        if (falloff > 0.35f) b.isAnchored = false
                    }
                    FieldKind.ANTI_GRAVITY -> {
                        b.vy -= (env.gravityMultiplier.absoluteValue * 920f + f.strength * 0.6f) * falloff * dt
                        b.omega += (Random.nextFloat() - 0.5f) * 2f * dt
                        if (falloff > 0.25f) b.isAnchored = false
                    }
                    FieldKind.TORNADO -> {
                        b.isAnchored = false
                        val lift = f.strength * falloff * 1.15f * dt
                        b.vy -= lift
                        b.vx += ((f.x + sin(f.phase * 1.8f + b.id) * 45f) - b.x) * 4.5f * dt
                        b.omega += 5f * falloff * dt
                    }
                    FieldKind.FIRESTORM -> {
                        b.temperature += 240f * falloff * dt
                        if (b.material.flammable && b.temperature > 120f) {
                            b.isOnFire = true
                            b.fireLife = 6f
                        }
                        if (b.temperature > b.material.meltTemp * 0.45f) {
                            b.durability -= 65f * falloff * dt
                        }
                    }
                    else -> {}
                }
            }

            // Affect projectiles near black hole
            if (f.kind == FieldKind.BLACK_HOLE || f.kind == FieldKind.GRAVITY_WELL) {
                for (p in projectiles) {
                    val dx = f.x - p.x
                    val dy = f.y - p.y
                    val d2 = dx * dx + dy * dy
                    if (d2 < r2) {
                        val d = sqrt(d2).coerceAtLeast(16f)
                        val pull = f.strength * (1f - d / r) * 1.6f * dt
                        p.vx += (dx / d) * pull
                        p.vy += (dy / d) * pull
                    }
                }
            }

            // Visual ambient particles inside force fields
            if (Random.nextFloat() < 0.65f) {
                val a = Random.nextFloat() * 6.283f
                val dist = r * (0.2f + Random.nextFloat() * 0.7f)
                val px = f.x + cos(a) * dist
                val py = f.y + sin(a) * dist
                when (f.kind) {
                    FieldKind.BLACK_HOLE -> spawnParticle(ParticleKind.ENERGY, px, py, -cos(a) * 160f - sin(a) * 90f, -sin(a) * 160f + cos(a) * 90f, 3.5f, 0.35f, 0xFFC56CFF, 0f)
                    FieldKind.TORNADO -> spawnParticle(ParticleKind.SMOKE, f.x + (Random.nextFloat() - 0.5f) * r * 0.6f, f.y + (Random.nextFloat() - 0.5f) * r * 0.6f, sin(f.phase) * 90f, -150f, 10f, 0.5f, 0x999EE8D2, -0.2f)
                    FieldKind.FIRESTORM -> spawnParticle(ParticleKind.FIRE, px, py, (Random.nextFloat() - 0.5f) * 60f, -160f - Random.nextFloat() * 120f, 9f, 0.45f, 0xFFFF7A26, -0.4f)
                    FieldKind.ANTI_GRAVITY -> spawnParticle(ParticleKind.ENERGY, px, py, 0f, -110f, 3f, 0.5f, 0xFF61FFE0, -0.1f)
                    else -> {}
                }
            }

            // Tornado slowly drifts with wind
            if (f.kind == FieldKind.TORNADO) {
                f.x = (f.x + (env.windForce * 55f + 22f) * dt).coerceIn(100f, WorldBuilder.WORLD_WIDTH - 100f)
                f.y = groundYAt(f.x) - f.radius * 0.65f
            }
        }
    }

    private fun updateBlocks(dt: Float) {
        val gravity = env.gravityMultiplier * 680f
        val wind = env.windForce * 120f

        for (i in 0 until blocks.size) {
            val b = blocks[i]
            if (b.isDestroyed) continue
            val lt = localTimeScale(b.x, b.y)
            val bdt = dt * lt

            // Fire propagation & heat weakening
            if (b.isOnFire) {
                b.fireLife -= bdt
                b.temperature += 55f * bdt
                b.durability -= (if (b.material == MaterialType.WOOD) 14f else if (b.material.explosive) 45f else 4f) * bdt
                if (Random.nextFloat() < 0.25f) {
                    spawnParticle(ParticleKind.FIRE, b.x + (Random.nextFloat() - 0.5f) * b.w * 0.8f, b.y - b.h * 0.4f, wind * 0.3f, -85f - Random.nextFloat() * 60f, 7f, 0.35f, if (Random.nextBoolean()) 0xFFFF7A26 else 0xFFFFD145, -0.3f)
                }
                if (b.fireLife <= 0f) b.isOnFire = false
            }
            if (b.electricCharge > 0f) {
                b.electricCharge = (b.electricCharge - bdt * 0.9f).coerceAtLeast(0f)
            }

            // Structural integrity check: if anchored, verify at least one support remains intact & nearby
            if (b.isAnchored && b.supportIds.isNotEmpty() && b.role != BlockRole.FOUNDATION) {
                var validSupports = 0
                for (sid in b.supportIds) {
                    val sup = blockMap[sid]
                    if (sup != null && !sup.isDestroyed && hypot(sup.x - b.x, sup.y - b.y) < 155f) {
                        validSupports++
                    }
                }
                if (validSupports == 0) {
                    b.isAnchored = false
                    b.isSleeping = false
                    b.omega += (Random.nextFloat() - 0.5f) * 0.6f
                }
            }

            if (b.isStatic || b.isFrozen || b.isAnchored || b.isSleeping) continue

            // Dynamic rigid body integration
            b.vy += gravity * bdt
            b.vx += (wind / b.mass.coerceAtLeast(1f)) * bdt
            b.vx *= (1f - 0.14f * bdt).coerceAtLeast(0.8f)
            b.vy *= (1f - 0.08f * bdt).coerceAtLeast(0.8f)
            b.omega *= (1f - 0.7f * bdt).coerceAtLeast(0.7f)

            b.x += b.vx * bdt
            b.y += b.vy * bdt
            b.angle += b.omega * bdt

            // Keep in horizontal bounds
            if (b.x < 30f) { b.x = 30f; b.vx = abs(b.vx) * 0.4f }
            if (b.x > WorldBuilder.WORLD_WIDTH - 30f) { b.x = WorldBuilder.WORLD_WIDTH - 30f; b.vx = -abs(b.vx) * 0.4f }

            // Ceiling cap
            if (b.y < 30f) { b.y = 30f; b.vy = abs(b.vy) * 0.3f }

            // Ground collision with real impact damage!
            val gY = groundYAt(b.x)
            val halfH = (abs(cos(b.angle)) * b.h + abs(sin(b.angle)) * b.w) * 0.5f
            if (b.y + halfH > gY) {
                val impactSpeed = abs(b.vy)
                b.y = gY - halfH
                if (impactSpeed > 180f) {
                    val dmg = (impactSpeed - 140f) * 0.24f * (1.2f - b.material.hardness * 0.4f)
                    damageBlock(b, dmg, b.x, gY)
                    sfx.playImpact(impactSpeed / 550f)
                    spawnDust(b.x, gY - 4f, (impactSpeed / 220f).toInt().coerceIn(1, 5))
                }
                b.vy = -b.vy * b.material.restitution
                b.vx *= (1f - b.material.friction * 0.32f).coerceAtLeast(0.5f)
                b.omega *= 0.65f
                if (abs(b.vy) < 26f && abs(b.vx) < 24f && abs(b.omega) < 0.2f) {
                    b.vy = 0f
                    b.vx = 0f
                    b.omega = 0f
                    b.isSleeping = true
                }
            }

            // River buoyancy / splash
            if (hasRiver && b.x in riverStartX..riverEndX && b.y + halfH > WorldBuilder.WATER_LEVEL_Y) {
                b.vx *= 0.92f
                b.vy -= 420f * bdt
                if (b.isOnFire) b.isOnFire = false
            }
        }

        // Fast pairwise collision resolution for falling/moving blocks (capped window for 60 FPS)
        val n = blocks.size
        for (i in 0 until n) {
            val a = blocks[i]
            if (a.isDestroyed || a.isSleeping || a.isStatic || a.isFrozen || a.isAnchored) continue
            for (j in i + 1 until n) {
                val b = blocks[j]
                if (b.isDestroyed) continue
                val dx = b.x - a.x
                val dy = b.y - a.y
                val maxW = (a.w + b.w) * 0.48f
                val maxH = (a.h + b.h) * 0.48f
                if (abs(dx) >= maxW || abs(dy) >= maxH) continue

                val overlapX = maxW - abs(dx)
                val overlapY = maxH - abs(dy)
                val relVx = b.vx - a.vx
                val relVy = b.vy - a.vy
                val relSpeed = hypot(relVx, relVy)

                if (relSpeed > 155f) {
                    val dmg = (relSpeed - 120f) * 0.16f
                    damageBlock(a, dmg * 0.55f, a.x, a.y)
                    damageBlock(b, dmg * 0.75f, b.x, b.y)
                    b.isSleeping = false
                    if (relSpeed > 260f) b.isAnchored = false
                }

                // Separate overlapping bodies
                if (overlapX < overlapY) {
                    val sign = if (dx >= 0f) 1f else -1f
                    if (b.isStatic || b.isFrozen || b.isAnchored) {
                        a.x -= sign * overlapX
                        a.vx = -a.vx * 0.25f
                    } else {
                        a.x -= sign * overlapX * 0.5f
                        b.x += sign * overlapX * 0.5f
                        val avg = (a.vx + b.vx) * 0.5f
                        a.vx = avg * 0.85f; b.vx = avg * 0.85f
                    }
                } else {
                    val sign = if (dy >= 0f) 1f else -1f
                    if (b.isStatic || b.isFrozen || b.isAnchored) {
                        a.y -= sign * overlapY
                        a.vy = if (sign > 0f && a.vy > 0f) -a.vy * 0.12f else -a.vy * 0.2f
                        a.vx *= 0.88f
                    } else {
                        a.y -= sign * overlapY * 0.5f
                        b.y += sign * overlapY * 0.5f
                        val avg = (a.vy + b.vy) * 0.5f
                        a.vy = avg * 0.8f; b.vy = avg * 0.8f
                    }
                }
            }
        }
    }

    private fun updateProjectiles(dt: Float) {
        val g = env.gravityMultiplier * 680f
        val it = projectiles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            if (p.temporalFrozen) continue
            val lt = localTimeScale(p.x, p.y)
            val pdt = dt * lt
            p.life -= pdt
            if (p.life <= 0f || p.x < -60f || p.x > WorldBuilder.WORLD_WIDTH + 60f || p.y > 1050f) {
                it.remove()
                continue
            }
            p.vy += g * p.gravityScale * pdt
            p.x += p.vx * pdt
            p.y += p.vy * pdt

            // Trail particles
            if (p.kind == ProjectileKind.ROCKET || p.kind == ProjectileKind.FIREBALL || p.kind == ProjectileKind.PLASMA) {
                if (Random.nextFloat() < 0.7f) {
                    val tKind = if (p.kind == ProjectileKind.PLASMA) ParticleKind.ENERGY else ParticleKind.SMOKE
                    spawnParticle(tKind, p.x, p.y, -p.vx * 0.08f, -p.vy * 0.08f, p.radius * 0.9f, 0.28f, p.colorHex, -0.1f)
                }
            }

            // Enemy projectile hits player
            if (p.isEnemy && hypot(p.x - player.x, p.y - (player.y - 12f)) < 26f) {
                player.hp = (player.hp - p.damage * 0.25f).coerceAtLeast(0f)
                shakeMag = max(shakeMag, 8f)
                spawnSparks(p.x, p.y, 6, 0xFFFF3B5C)
                it.remove()
                continue
            }

            // Check enemy hit
            var hit = false
            if (!p.isEnemy) {
                for (e in enemies) {
                    if (hypot(p.x - e.x, p.y - e.y) < e.radius + p.radius) {
                        e.hp -= p.damage
                        e.vx += p.vx * 0.25f
                        e.vy += p.vy * 0.25f
                        spawnSparks(p.x, p.y, 8, p.colorHex)
                        hit = true
                        break
                    }
                }
            }

            // Check block collision
            if (!hit) {
                for (b in blocks) {
                    if (b.isDestroyed) continue
                    if (abs(p.x - b.x) < b.w * 0.5f + p.radius && abs(p.y - b.y) < b.h * 0.5f + p.radius) {
                        damageBlock(b, p.damage, p.x, p.y)
                        b.isSleeping = false
                        b.vx += p.vx * 0.14f / b.mass.coerceAtLeast(1f)
                        b.vy += p.vy * 0.14f / b.mass.coerceAtLeast(1f)
                        if (p.kind == ProjectileKind.FIREBALL) {
                            b.isOnFire = true; b.fireLife = 6f
                        } else if (p.kind == ProjectileKind.ICE_SPIKE) {
                            b.isFrozen = true; b.temperature = -60f
                        } else if (p.kind == ProjectileKind.DISINTEGRATOR) {
                            b.durability = 0f
                        }
                        hit = true
                        break
                    }
                }
            }

            // Ground collision
            val gY = groundYAt(p.x)
            if (!hit && p.y + p.radius >= gY) {
                p.y = gY - p.radius
                if (p.bouncesLeft > 0) {
                    p.bouncesLeft--
                    p.vy = -abs(p.vy) * 0.55f
                    p.vx *= 0.72f
                    spawnSparks(p.x, p.y, 4, p.colorHex)
                    continue
                }
                hit = true
            }

            if (hit) {
                if (p.blastRadius > 0f) {
                    triggerExplosion(p.x, p.y, p.blastRadius, p.damage * 1.45f, p.colorHex, ignite = p.kind == ProjectileKind.FIREBALL || p.kind == ProjectileKind.ROCKET)
                } else {
                    spawnSparks(p.x, p.y, 6, p.colorHex)
                    sfx.playImpact(0.35f)
                }
                it.remove()
            }
        }
    }

    private fun updateLiquids(dt: Float) {
        val g = env.gravityMultiplier * 620f
        for (l in liquids) {
            if (!l.active) continue
            l.life -= dt
            if (l.life <= 0f) { l.active = false; continue }
            l.vy += g * dt
            l.x += l.vx * dt
            l.y += l.vy * dt
            val gy = groundYAt(l.x)
            if (l.y >= gy) {
                l.y = gy
                l.vy = -abs(l.vy) * 0.15f
                l.vx *= 0.85f
            }
            // Water extinguishes burning blocks!
            if (Random.nextFloat() < 0.2f) {
                for (b in blocks) {
                    if (b.isOnFire && abs(b.x - l.x) < b.w && abs(b.y - l.y) < b.h) {
                        b.isOnFire = false
                        b.temperature = 25f
                        spawnParticle(ParticleKind.WATER_MIST, l.x, l.y, 0f, -45f, 8f, 0.35f, 0x99CCF2FF, -0.1f)
                        break
                    }
                }
            }
        }
    }

    private fun updateEnemies(dt: Float) {
        val it = enemies.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.hp <= 0f) {
                triggerExplosion(e.x, e.y, if (e.isBoss) 150f else 85f, if (e.isBoss) 180f else 90f, 0xFFFF595E, true)
                it.remove()
                continue
            }
            if (e.isFrozen) continue
            e.bobPhase += dt * 2.6f
            val dx = player.x - e.x
            val dy = (player.y - 60f) - e.y
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val desiredDist = if (e.isBoss) 280f else 220f
            val moveDir = if (dist > desiredDist) 1f else if (dist < desiredDist - 80f) -0.8f else 0f
            e.vx += ((dx / dist) * 140f * moveDir - e.vx) * (dt * 2f).coerceAtMost(1f)
            e.vy += ((dy / dist) * 90f + sin(e.bobPhase) * 35f - e.vy) * (dt * 2f).coerceAtMost(1f)
            e.x = (e.x + e.vx * dt).coerceIn(80f, WorldBuilder.WORLD_WIDTH - 80f)
            e.y = (e.y + e.vy * dt).coerceIn(90f, groundYAt(e.x) - 45f)

            e.fireCooldown -= dt
            if (e.fireCooldown <= 0f && dist < 850f && mode != GameMode.POWER_LAB) {
                e.fireCooldown = if (e.isBoss) 1.35f else 2.2f
                val spd = if (e.isBoss) 420f else 360f
                projectiles.add(
                    Projectile(
                        id = nextEntityId(),
                        kind = if (e.isBoss) ProjectileKind.PLASMA else ProjectileKind.BULLET,
                        x = e.x, y = e.y,
                        vx = (dx / dist) * spd, vy = (dy / dist) * spd,
                        radius = if (e.isBoss) 10f else 5f,
                        damage = if (e.isBoss) 38f else 22f,
                        blastRadius = if (e.isBoss) 45f else 0f,
                        life = 3f,
                        colorHex = 0xFFFF3B5C,
                        gravityScale = 0f,
                        isEnemy = true,
                    )
                )
            }
        }
    }

    private fun updateTimeClones(dt: Float) {
        val it = clones.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.elapsed += dt
            val idx = (c.elapsed / 0.08f).toInt()
            if (idx >= c.actions.size) {
                spawnRing(c.x, c.y, 48f, 0xFF60E8FF)
                it.remove()
                continue
            }
            val act = c.actions[idx]
            c.x = act.x
            c.y = act.y
            c.aimAngle = act.aimAngle
            if (idx != c.lastFiredIdx && act.castPower != null) {
                c.lastFiredIdx = idx
                val tx = c.x + cos(c.aimAngle) * 320f
                val ty = c.y + sin(c.aimAngle) * 320f
                PowerSystem.cast(this, act.castPower, tx, ty, fromX = c.x, fromY = c.y)
            }
        }
    }

    private fun updateWeather(dt: Float) {
        when (env.weather) {
            WeatherType.RAIN, WeatherType.STORM -> {
                val count = if (env.weather == WeatherType.STORM) 5 else 3
                repeat(count) {
                    val rx = camX + (Random.nextFloat() - 0.5f) * 1400f
                    spawnParticle(ParticleKind.RAIN, rx, camY - 460f, env.windForce * 160f - 40f, 680f, 12f, 1.3f, 0x779CD8FF, 0f)
                }
                if (env.weather == WeatherType.STORM) {
                    stormFlashTimer -= dt
                    if (stormFlashTimer <= 0f) {
                        stormFlashTimer = 3.2f + Random.nextFloat() * 4.5f
                        val lx = camX + (Random.nextFloat() - 0.5f) * 1000f
                        PowerSystem.cast(this, PowerId.LIGHTNING, lx, groundYAt(lx))
                    }
                }
            }
            WeatherType.ASH -> {
                repeat(2) {
                    val ax = camX + (Random.nextFloat() - 0.5f) * 1400f
                    spawnParticle(ParticleKind.ASH, ax, camY - 420f, env.windForce * 90f + 24f, 65f, 3.5f, 4f, 0xAAFF9F6E, 0.05f)
                }
            }
            WeatherType.WIND -> {
                if (Random.nextFloat() < 0.5f) {
                    spawnParticle(ParticleKind.SMOKE, camX - 650f, camY + (Random.nextFloat() - 0.5f) * 600f, 420f, (Random.nextFloat() - 0.5f) * 40f, 5f, 1.2f, 0x44CBE8FF, 0f)
                }
            }
            WeatherType.CLEAR -> {}
        }
    }

    private fun updateParticles(dt: Float, gravity: Float) {
        val maxP = env.quality.maxParticles
        var alive = 0
        for (p in particles) {
            if (!p.active) continue
            if (alive >= maxP && p.kind != ParticleKind.SHOCKWAVE) { p.active = false; continue }
            alive++
            p.life -= dt
            if (p.life <= 0f) { p.active = false; continue }
            p.vy += gravity * p.gravityScale * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.angle += p.omega * dt
            if (p.kind == ParticleKind.DEBRIS || p.kind == ParticleKind.GLASS) {
                val gy = groundYAt(p.x)
                if (p.y > gy - p.size * 0.4f) {
                    p.y = gy - p.size * 0.4f
                    p.vy = -abs(p.vy) * 0.25f
                    p.vx *= 0.72f
                    p.omega *= 0.7f
                }
            }
        }
    }

    private fun fadeVisualEffects(dt: Float) {
        val arcIt = lightningArcs.iterator()
        while (arcIt.hasNext()) {
            val a = arcIt.next()
            a.life -= dt
            if (a.life <= 0f) arcIt.remove()
        }
        val bIt = beams.iterator()
        while (bIt.hasNext()) {
            val b = bIt.next()
            b.life -= dt
            if (b.life <= 0f) bIt.remove()
        }
    }

    private fun updateModeRules(dt: Float) {
        if (mode == GameMode.SURVIVAL) {
            if (enemies.isEmpty()) {
                waveCooldown -= dt
                if (waveCooldown <= 0f) {
                    waveNumber++
                    waveCooldown = 3.5f
                    val count = 2 + waveNumber
                    repeat(count) { i ->
                        enemies.add(
                            EnemyActor(
                                id = nextEntityId(),
                                x = (player.x + (if (i % 2 == 0) 420f else -420f) + Random.nextFloat() * 140f).coerceIn(120f, WorldBuilder.WORLD_WIDTH - 120f),
                                y = 260f + Random.nextFloat() * 200f,
                                hp = 60f + waveNumber * 20f,
                                maxHp = 60f + waveNumber * 20f,
                                isBoss = i == 0 && waveNumber % 2 == 0,
                                radius = if (i == 0 && waveNumber % 2 == 0) 30f else 19f,
                            )
                        )
                    }
                    spawnRing(player.x, player.y, 140f, 0xFFFF3B5C)
                }
            }
        } else if (mode == GameMode.ENDLESS && blocks.size < 45) {
            val tx = (player.x + (if (Random.nextBoolean()) 320f else -320f)).coerceIn(300f, WorldBuilder.WORLD_WIDTH - 300f)
            WorldBuilder.spawnMiniTower(tx, groundYAt(tx), nextBuildId(), 1.1f, ::nextEntityId, blocks)
            blocks.forEach { blockMap[it.id] = it }
            totalInitialBlocks = max(totalInitialBlocks, blocks.size)
        }

        // Challenge evaluation
        if (challengeBuildingId != 0 && challengeInitialCount > 0 && !challengeCompleted) {
            val intact = blocks.count { it.buildingId == challengeBuildingId && !it.isDestroyed }
            val destroyedPct = (1f - intact.toFloat() / challengeInitialCount) * 100f
            val target = when (mode) {
                GameMode.CHALLENGE_TOWER -> 80f
                GameMode.CHALLENGE_BRIDGE -> 65f
                GameMode.CHALLENGE_REACTOR -> 55f
                else -> 100f
            }
            if (destroyedPct >= target) {
                challengeCompleted = true
                flashColorHex = 0xFF39E09B
                flashAlpha = 0.3f
                sfx.playTimeShift(false)
            }
        }
    }

    fun damageBlock(b: Block, dmg: Float, hx: Float, hy: Float) {
        if (b.isDestroyed) return
        val effective = if (b.isFrozen) dmg * 2.2f else dmg
        b.durability -= effective
        if (b.material == MaterialType.STEEL && effective > 20f) {
            b.bendOffset = (b.bendOffset + (Random.nextFloat() - 0.5f) * 8f).coerceIn(-10f, 10f)
        }
        if (b.durability <= 0f) {
            onBlockDestroyed(b, hx, hy)
        }
    }

    private fun onBlockDestroyed(b: Block, hx: Float, hy: Float) {
        b.durability = 0f
        destroyedCount++
        currentCombo++
        comboTimer = 2.6f
        peakCombo = max(peakCombo, currentCombo)
        energyReleasedKj += (b.mass * 12f).toLong().coerceAtLeast(8L)

        // Material-authentic shatter particles
        when (b.material) {
            MaterialType.GLASS, MaterialType.ICE -> {
                sfx.playGlassShatter()
                repeat(b.material.shatterCount) {
                    spawnParticle(
                        ParticleKind.GLASS,
                        b.x + (Random.nextFloat() - 0.5f) * b.w,
                        b.y + (Random.nextFloat() - 0.5f) * b.h,
                        (Random.nextFloat() - 0.5f) * 280f + b.vx * 0.4f,
                        -Random.nextFloat() * 160f + b.vy * 0.3f,
                        4f + Random.nextFloat() * 6f,
                        0.9f + Random.nextFloat() * 0.9f,
                        if (b.material == MaterialType.ICE) 0xFF9BE7FF else 0xFFD4F6FF,
                        0.9f,
                    )
                }
            }
            MaterialType.PIPE -> {
                // Burst water droplets!
                repeat(28) {
                    spawnLiquid(b.x, b.y, (Random.nextFloat() - 0.5f) * 260f, -120f - Random.nextFloat() * 180f)
                }
            }
            MaterialType.FUEL, MaterialType.EXPLOSIVE, MaterialType.ELECTRIC -> {
                val br = if (b.material == MaterialType.ELECTRIC) 190f else if (b.material == MaterialType.EXPLOSIVE) 155f else 130f
                val dmg = if (b.material == MaterialType.ELECTRIC) 260f else 185f
                val col = if (b.material == MaterialType.ELECTRIC) 0xFF2CE6FF else 0xFFFF7A26
                triggerExplosion(b.x, b.y, br, dmg, col, ignite = b.material != MaterialType.ELECTRIC)
            }
            else -> {
                repeat(b.material.shatterCount) {
                    spawnParticle(
                        ParticleKind.DEBRIS,
                        b.x + (Random.nextFloat() - 0.5f) * b.w * 0.9f,
                        b.y + (Random.nextFloat() - 0.5f) * b.h * 0.9f,
                        (Random.nextFloat() - 0.5f) * 260f + b.vx * 0.35f,
                        -Random.nextFloat() * 180f + b.vy * 0.35f,
                        5f + Random.nextFloat() * 8f,
                        1.4f + Random.nextFloat() * 1.2f,
                        b.material.fillColor,
                        1.0f,
                    )
                }
                spawnDust(hx, hy, 3)
            }
        }
    }

    private fun pruneDestroyedBlocks() {
        val it = blocks.iterator()
        while (it.hasNext()) {
            val b = it.next()
            if (b.isDestroyed) {
                blockMap.remove(b.id)
                it.remove()
            }
        }
    }

    fun triggerExplosion(cx: Float, cy: Float, radius: Float, maxDamage: Float, colorHex: Long, ignite: Boolean) {
        val r = radius * powerConfig.radiusScale
        val d = maxDamage * powerConfig.intensity
        energyReleasedKj += (r * d * 0.4f).toLong()
        shakeMag = max(shakeMag, (r / 12f).coerceIn(4f, 26f))
        flashColorHex = colorHex
        flashAlpha = max(flashAlpha, (r / 650f).coerceIn(0.08f, 0.36f))
        sfx.playExplosion(r / 130f)
        onHaptic?.invoke(r > 120f)

        // Carve terrain crater if near ground
        val gy = groundYAt(cx)
        if (cy + r * 0.9f >= gy) {
            carveCrater(cx, r * 0.72f, (r * 0.28f).coerceIn(10f, 68f))
        }

        // Shockwave ring + fire + smoke + sparks
        spawnRing(cx, cy, r * 1.25f, colorHex)
        val burstCount = (r / 10f).toInt().coerceIn(8, 28)
        repeat(burstCount) {
            val a = Random.nextFloat() * 6.283f
            val spd = 90f + Random.nextFloat() * r * 3.1f
            spawnParticle(
                if (it % 3 == 0) ParticleKind.SMOKE else ParticleKind.FIRE,
                cx, cy, cos(a) * spd, sin(a) * spd - 50f,
                (10f + Random.nextFloat() * 14f) * (r / 120f).coerceIn(0.7f, 1.5f),
                0.45f + Random.nextFloat() * 0.55f,
                if (it % 3 == 0) 0xBB3B4252 else if (it % 2 == 0) colorHex else 0xFFFFEA70,
                if (it % 3 == 0) -0.18f else -0.35f,
            )
        }
        spawnSparks(cx, cy, (burstCount / 2).coerceAtLeast(6), 0xFFFFEA70)

        // Radial structural damage & physics impulse
        val r2 = r * r
        val snapshotBlocks = ArrayList(blocks)
        for (b in snapshotBlocks) {
            if (b.isDestroyed) continue
            val dx = b.x - cx
            val dy = b.y - cy
            val d2 = dx * dx + dy * dy
            if (d2 > r2) continue
            val dist = sqrt(d2).coerceAtLeast(10f)
            val falloff = (1f - dist / r).pow(1.25f)
            b.isSleeping = false
            if (falloff > 0.22f) b.isAnchored = false
            if (!b.isStatic && !b.isFrozen) {
                val impulse = falloff * d * 4.4f / b.mass.coerceAtLeast(0.8f)
                b.vx += (dx / dist) * impulse
                b.vy += (dy / dist) * impulse - impulse * 0.28f
                b.omega += (Random.nextFloat() - 0.5f) * 6f * falloff
            }
            if (ignite && b.material.flammable && falloff > 0.25f) {
                b.isOnFire = true
                b.fireLife = 6f + Random.nextFloat() * 5f
            }
            damageBlock(b, d * falloff, b.x, b.y)
        }

        // Damage enemies
        for (e in enemies) {
            val dist = hypot(e.x - cx, e.y - cy)
            if (dist < r + e.radius) {
                val falloff = (1f - dist / (r + e.radius)).coerceAtLeast(0.1f)
                e.hp -= d * falloff
                e.vx += ((e.x - cx) / dist.coerceAtLeast(1f)) * 320f * falloff
                e.vy += ((e.y - cy) / dist.coerceAtLeast(1f)) * 320f * falloff
            }
        }
    }

    fun repairAll() {
        for (b in blocks) {
            b.x = b.initialX
            b.y = b.initialY
            b.angle = b.initialAngle
            b.vx = 0f; b.vy = 0f; b.omega = 0f
            b.durability = b.initialDurability
            b.isOnFire = false
            b.isFrozen = false
            b.isSleeping = true
            b.isAnchored = b.role != BlockRole.FURNITURE && b.role != BlockRole.BARREL && b.role != BlockRole.VEHICLE_BODY && b.role != BlockRole.VEHICLE_WHEEL
            b.bendOffset = 0f
        }
        scorch.fill(0f)
        fields.clear()
        spawnRing(camX, camY, 340f, 0xFF39E09B)
        sfx.playTimeShift(false)
    }

    fun spawnParticle(kind: ParticleKind, x: Float, y: Float, vx: Float, vy: Float, size: Float, life: Float, colorHex: Long, gravScale: Float) {
        val p = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        p.active = true
        p.kind = kind
        p.x = x; p.y = y
        p.vx = vx; p.vy = vy
        p.size = size
        p.angle = Random.nextFloat() * 6.283f
        p.omega = (Random.nextFloat() - 0.5f) * 8f
        p.life = life; p.maxLife = life
        p.colorHex = colorHex
        p.gravityScale = gravScale
    }

    fun spawnLiquid(x: Float, y: Float, vx: Float, vy: Float) {
        val l = liquids[liquidCursor]
        liquidCursor = (liquidCursor + 1) % liquids.size
        l.active = true
        l.x = x; l.y = y; l.vx = vx; l.vy = vy
        l.life = 4.5f + Random.nextFloat() * 2.5f
        l.electrified = false
    }

    fun spawnRing(x: Float, y: Float, size: Float, colorHex: Long) {
        spawnParticle(ParticleKind.SHOCKWAVE, x, y, 0f, 0f, size, 0.42f, colorHex, 0f)
    }

    fun spawnSparks(x: Float, y: Float, count: Int, colorHex: Long) {
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            val s = 120f + Random.nextFloat() * 260f
            spawnParticle(ParticleKind.SPARK, x, y, cos(a) * s, sin(a) * s, 3f, 0.25f + Random.nextFloat() * 0.2f, colorHex, 0.55f)
        }
    }

    fun spawnDust(x: Float, y: Float, count: Int) {
        repeat(count) {
            spawnParticle(ParticleKind.SMOKE, x + (Random.nextFloat() - 0.5f) * 20f, y, (Random.nextFloat() - 0.5f) * 70f, -25f - Random.nextFloat() * 45f, 10f + Random.nextFloat() * 12f, 0.7f + Random.nextFloat() * 0.6f, 0x889BA3AF, -0.06f)
        }
    }

    fun spawnLightningBolt(x1: Float, y1: Float, x2: Float, y2: Float, colorHex: Long, thickness: Float = 4f) {
        val segments = 9
        val pts = FloatArray((segments + 1) * 2)
        for (i in 0..segments) {
            val t = i.toFloat() / segments
            val jitter = if (i == 0 || i == segments) 0f else (Random.nextFloat() - 0.5f) * 44f
            pts[i * 2] = x1 + (x2 - x1) * t + jitter
            pts[i * 2 + 1] = y1 + (y2 - y1) * t + jitter * 0.4f
        }
        lightningArcs.add(LightningArc(pts, 0.22f, 0.22f, colorHex, thickness))
    }

    fun addBlockDirect(b: Block) {
        blocks.add(b)
        blockMap[b.id] = b
    }

    fun removeBlockDirect(b: Block) {
        blockMap.remove(b.id)
        blocks.remove(b)
    }

    fun captureSnapshot() {
        val n = blocks.size
        val ids = IntArray(n); val bx = FloatArray(n); val by = FloatArray(n); val ba = FloatArray(n)
        val bvx = FloatArray(n); val bvy = FloatArray(n); val bd = FloatArray(n)
        val flags = ByteArray(n); val mat = ByteArray(n); val bw = FloatArray(n); val bh = FloatArray(n)
        val role = ByteArray(n); val bld = IntArray(n)
        for (i in 0 until n) {
            val b = blocks[i]
            ids[i] = b.id; bx[i] = b.x; by[i] = b.y; ba[i] = b.angle
            bvx[i] = b.vx; bvy[i] = b.vy; bd[i] = b.durability
            var f = 0
            if (b.isOnFire) f = f or 1
            if (b.isFrozen) f = f or 2
            if (b.isAnchored) f = f or 4
            if (b.isSleeping) f = f or 8
            flags[i] = f.toByte()
            mat[i] = b.material.ordinal.toByte()
            bw[i] = b.w; bh[i] = b.h
            role[i] = b.role.ordinal.toByte()
            bld[i] = b.buildingId
        }
        history.push(
            WorldSnapshot(
                terrainHeights = terrain.copyOf(),
                scorchMarks = scorch.copyOf(),
                blockIds = ids, blockX = bx, blockY = by, blockA = ba,
                blockVx = bvx, blockVy = bvy, blockDur = bd, blockFlags = flags,
                blockMaterialIdx = mat, blockW = bw, blockH = bh,
                blockRoleIdx = role, blockBuildingId = bld,
                destroyedCount = destroyedCount,
            )
        )
    }

    private fun applySnapshot(s: WorldSnapshot) {
        System.arraycopy(s.terrainHeights, 0, terrain, 0, terrain.size)
        System.arraycopy(s.scorchMarks, 0, scorch, 0, scorch.size)
        blocks.clear()
        blockMap.clear()
        val mats = MaterialType.entries
        val roles = BlockRole.entries
        for (i in s.blockIds.indices) {
            val f = s.blockFlags[i].toInt()
            val b = Block(
                id = s.blockIds[i],
                x = s.blockX[i], y = s.blockY[i],
                w = s.blockW[i], h = s.blockH[i],
                material = mats[s.blockMaterialIdx[i].toInt().coerceIn(0, mats.lastIndex)],
                role = roles[s.blockRoleIdx[i].toInt().coerceIn(0, roles.lastIndex)],
                buildingId = s.blockBuildingId[i],
                angle = s.blockA[i],
                vx = s.blockVx[i], vy = s.blockVy[i],
                durability = s.blockDur[i],
                isOnFire = (f and 1) != 0,
                isFrozen = (f and 2) != 0,
                isAnchored = (f and 4) != 0,
                isSleeping = (f and 8) != 0,
            )
            blocks.add(b)
            blockMap[b.id] = b
        }
        destroyedCount = s.destroyedCount
    }

    fun getHudStats(): HudStats {
        val intact = blocks.size
        val pct = if (challengeBuildingId != 0 && challengeInitialCount > 0) {
            val left = blocks.count { it.buildingId == challengeBuildingId && !it.isDestroyed }
            ((1f - left.toFloat() / challengeInitialCount) * 100f).toInt().coerceIn(0, 100)
        } else {
            ((destroyedCount.toFloat() / totalInitialBlocks.coerceAtLeast(1)) * 100f).toInt().coerceIn(0, 100)
        }
        val activeDebris = particles.count { it.active && (it.kind == ParticleKind.DEBRIS || it.kind == ParticleKind.GLASS) }
        return HudStats(
            destructionPercent = pct,
            intactBlocks = intact,
            totalInitialBlocks = totalInitialBlocks,
            destroyedCount = destroyedCount,
            debrisCount = activeDebris,
            activeFires = blocks.count { it.isOnFire },
            activeFields = fields.size,
            activeProjectiles = projectiles.size,
            enemiesAlive = enemies.size,
            waveNumber = waveNumber,
            playerHp = player.hp.roundToInt(),
            energyReleasedKj = energyReleasedKj,
            peakCombo = peakCombo,
            currentCombo = currentCombo,
            fps = measuredFps,
            timeMode = timeMode,
            rewindBufferPct = history.fillPercent,
            challengeGoalText = challengeLabel,
            challengeCompleted = challengeCompleted,
        )
    }
}
