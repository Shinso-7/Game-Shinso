package com.example.game.engine

import com.example.game.model.BlockRole
import com.example.game.model.GameMode
import com.example.game.model.MaterialType
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural builder for richly detailed, multi-component 2D destructible environments.
 * Every building is constructed from real physical blocks (foundations, columns, floors,
 * glass walls, interiors, conduits, pipes, roofs) with support links for progressive collapse.
 */
object WorldBuilder {
    const val WORLD_WIDTH = 4200f
    const val TERRAIN_SEGMENTS = 168
    const val SEGMENT_WIDTH = WORLD_WIDTH / TERRAIN_SEGMENTS
    const val BASE_GROUND_Y = 760f
    const val WATER_LEVEL_Y = 828f

    class BuiltWorld(
        val terrain: FloatArray,
        val scorch: FloatArray,
        val blocks: MutableList<Block>,
        val enemies: MutableList<EnemyActor>,
        val nextId: Int,
        val challengeBuildingId: Int,
        val challengeLabel: String,
        val playerSpawnX: Float,
        val playerSpawnY: Float,
        val hasRiver: Boolean,
        val riverStartX: Float,
        val riverEndX: Float,
    )

    fun build(mode: GameMode): BuiltWorld {
        val terrain = FloatArray(TERRAIN_SEGMENTS + 1) { BASE_GROUND_Y }
        val scorch = FloatArray(TERRAIN_SEGMENTS + 1) { 0f }
        val blocks = mutableListOf<Block>()
        val enemies = mutableListOf<EnemyActor>()
        var idGen = 1
        var bldGen = 1
        var challengeBldId = 0
        var challengeLabel = ""
        var hasRiver = false
        var riverStart = 0f
        var riverEnd = 0f
        var spawnX = 620f
        var spawnY = 470f

        fun addBlock(
            x: Float,
            y: Float,
            w: Float,
            h: Float,
            mat: MaterialType,
            role: BlockRole,
            bldId: Int,
            anchored: Boolean = true,
            isStatic: Boolean = false,
        ): Block {
            val b = Block(
                id = idGen++,
                x = x,
                y = y,
                w = w,
                h = h,
                material = mat,
                role = role,
                buildingId = bldId,
                isStatic = isStatic,
                isAnchored = anchored,
                isSleeping = true,
            )
            blocks.add(b)
            return b
        }

        fun groundAt(worldX: Float): Float {
            val idx = (worldX / SEGMENT_WIDTH).coerceIn(0f, TERRAIN_SEGMENTS.toFloat() - 0.001f)
            val i = idx.toInt()
            val f = idx - i
            return terrain[i] * (1f - f) + terrain[i + 1] * f
        }

        fun buildSkyscraper(
            centerX: Float,
            floors: Int,
            bays: Int,
            bayWidth: Float = 52f,
            floorH: Float = 44f,
            isGlassTower: Boolean = true,
        ): Int {
            val bldId = bldGen++
            val totalW = bays * bayWidth
            val startX = centerX - totalW / 2f
            val baseY = groundAt(centerX)
            val prevFloorBlocks = mutableListOf<Block>()

            // Heavy concrete foundation
            val found = addBlock(centerX, baseY - 10f, totalW + 18f, 20f, MaterialType.CONCRETE, BlockRole.FOUNDATION, bldId, anchored = true)
            prevFloorBlocks.add(found)

            var yBottom = baseY - 20f
            for (floor in 0 until floors) {
                val floorMidY = yBottom - floorH / 2f
                val currentSupports = mutableListOf<Block>()

                // Structural columns
                for (c in 0..bays) {
                    val colX = startX + c * bayWidth
                    val colMat = if (floor < 2 || isGlassTower) MaterialType.STEEL else MaterialType.CONCRETE
                    val col = addBlock(colX, floorMidY, 9f, floorH - 4f, colMat, BlockRole.COLUMN, bldId)
                    prevFloorBlocks.forEach { if (kotlin.math.abs(it.x - col.x) < bayWidth * 1.15f) col.supportIds.add(it.id) }
                    currentSupports.add(col)
                }

                // Windows / walls / interior furniture / conduits
                for (b in 0 until bays) {
                    val bx = startX + b * bayWidth + bayWidth / 2f
                    val wallMat = when {
                        isGlassTower -> MaterialType.GLASS
                        floor == 0 && b == bays / 2 -> MaterialType.WOOD // entrance door bay
                        b % 2 == 0 -> MaterialType.GLASS
                        else -> MaterialType.CONCRETE
                    }
                    val role = if (wallMat == MaterialType.GLASS) BlockRole.WINDOW else BlockRole.WALL
                    val pane = addBlock(bx, floorMidY, bayWidth - 11f, floorH - 10f, wallMat, role, bldId)
                    currentSupports.forEach { if (kotlin.math.abs(it.x - pane.x) < bayWidth * 0.7f) pane.supportIds.add(it.id) }

                    // Interior detail (desks, electrical conduits, water pipes, explosive barrels in upper mechanical floor)
                    if (floor == floors / 2 && b == 0) {
                        val pipe = addBlock(bx - 6f, floorMidY, 10f, floorH - 12f, MaterialType.PIPE, BlockRole.PIPE, bldId)
                        pipe.supportIds.add(pane.id)
                    } else if (floor == 1 && b == bays - 1) {
                        val elec = addBlock(bx, floorMidY + 4f, 20f, 24f, MaterialType.ELECTRIC, BlockRole.CONDUIT, bldId)
                        currentSupports.firstOrNull()?.let { elec.supportIds.add(it.id) }
                    } else if (floor == 2 && b == bays / 2) {
                        addBlock(bx, yBottom - 11f, 24f, 14f, MaterialType.WOOD, BlockRole.FURNITURE, bldId, anchored = false)
                    }
                }

                // Floor slab
                val slabY = yBottom - floorH
                val nextFloorBlocks = mutableListOf<Block>()
                for (b in 0 until bays) {
                    val bx = startX + b * bayWidth + bayWidth / 2f
                    val slab = addBlock(bx, slabY, bayWidth + 4f, 9f, MaterialType.CONCRETE, BlockRole.FLOOR, bldId)
                    currentSupports.forEach { if (kotlin.math.abs(it.x - slab.x) < bayWidth * 0.75f) slab.supportIds.add(it.id) }
                    nextFloorBlocks.add(slab)
                }

                prevFloorBlocks.clear()
                prevFloorBlocks.addAll(nextFloorBlocks)
                yBottom = slabY - 4f
            }

            // Rooftop spire & equipment
            val roofY = yBottom
            val cap = addBlock(centerX, roofY - 12f, 28f, 20f, MaterialType.STEEL, BlockRole.ROOF, bldId)
            prevFloorBlocks.firstOrNull()?.let { cap.supportIds.add(it.id) }
            val antenna = addBlock(centerX, roofY - 46f, 6f, 48f, MaterialType.STEEL, BlockRole.CONDUIT, bldId)
            antenna.supportIds.add(cap.id)
            if (bays >= 3) {
                val drum = addBlock(centerX - bayWidth * 0.8f, roofY - 14f, 18f, 24f, MaterialType.FUEL, BlockRole.BARREL, bldId, anchored = false)
                drum.durability = 22f
                drum.maxDurability = 22f
            }
            return bldId
        }

        fun buildHouse(centerX: Float, stories: Int = 2): Int {
            val bldId = bldGen++
            val baseY = groundAt(centerX)
            val w = 136f
            val floorH = 42f
            val found = addBlock(centerX, baseY - 7f, w + 12f, 14f, MaterialType.STONE, BlockRole.FOUNDATION, bldId)
            var yB = baseY - 14f
            val supports = mutableListOf(found)
            for (s in 0 until stories) {
                val midY = yB - floorH / 2f
                val left = addBlock(centerX - w / 2f + 6f, midY, 12f, floorH - 2f, MaterialType.BRICK, BlockRole.WALL, bldId)
                val mid = addBlock(centerX, midY, 10f, floorH - 2f, MaterialType.WOOD, BlockRole.COLUMN, bldId)
                val right = addBlock(centerX + w / 2f - 6f, midY, 12f, floorH - 2f, MaterialType.BRICK, BlockRole.WALL, bldId)
                supports.forEach {
                    left.supportIds.add(it.id); mid.supportIds.add(it.id); right.supportIds.add(it.id)
                }
                addBlock(centerX - w / 4f, midY, w / 2f - 18f, floorH - 14f, MaterialType.GLASS, BlockRole.WINDOW, bldId).apply {
                    supportIds.add(left.id); supportIds.add(mid.id)
                }
                addBlock(centerX + w / 4f, midY, w / 2f - 18f, floorH - 14f, MaterialType.WOOD, BlockRole.WALL, bldId).apply {
                    supportIds.add(mid.id); supportIds.add(right.id)
                }
                val slab = addBlock(centerX, yB - floorH, w + 8f, 9f, MaterialType.WOOD, BlockRole.FLOOR, bldId)
                slab.supportIds.add(left.id); slab.supportIds.add(mid.id); slab.supportIds.add(right.id)
                supports.clear(); supports.add(slab)
                yB -= floorH + 4f
            }
            // Pitched roof blocks
            val r1 = addBlock(centerX - 36f, yB - 13f, 82f, 12f, MaterialType.WOOD, BlockRole.ROOF, bldId).apply {
                angle = -0.30f; supportIds.add(supports.first().id)
            }
            addBlock(centerX + 36f, yB - 13f, 82f, 12f, MaterialType.WOOD, BlockRole.ROOF, bldId).apply {
                angle = 0.30f; supportIds.add(supports.first().id); supportIds.add(r1.id)
            }
            return bldId
        }

        fun buildFactory(centerX: Float): Int {
            val bldId = bldGen++
            val baseY = groundAt(centerX)
            val w = 260f
            val h = 110f
            val found = addBlock(centerX, baseY - 10f, w + 24f, 20f, MaterialType.CONCRETE, BlockRole.FOUNDATION, bldId)
            val midY = baseY - 20f - h / 2f
            val cols = listOf(-120f, -40f, 40f, 120f).map { dx ->
                addBlock(centerX + dx, midY, 14f, h, MaterialType.STEEL, BlockRole.COLUMN, bldId).apply {
                    supportIds.add(found.id)
                }
            }
            // Corrugated steel roof
            for (i in 0..2) {
                val rx = centerX - 80f + i * 80f
                val r = addBlock(rx, baseY - 20f - h - 7f, 86f, 14f, MaterialType.STEEL, BlockRole.ROOF, bldId)
                r.supportIds.add(cols[i].id); r.supportIds.add(cols[i + 1].id)
            }
            // Smokestack
            val s1 = addBlock(centerX + 100f, baseY - 175f, 24f, 80f, MaterialType.BRICK, BlockRole.COLUMN, bldId)
            s1.supportIds.add(cols.last().id)
            val s2 = addBlock(centerX + 100f, baseY - 245f, 20f, 60f, MaterialType.BRICK, BlockRole.COLUMN, bldId)
            s2.supportIds.add(s1.id)

            // Interior explosive fuel drums, TNT, water pipe & reactor
            addBlock(centerX - 85f, baseY - 38f, 22f, 34f, MaterialType.FUEL, BlockRole.BARREL, bldId, anchored = false)
            addBlock(centerX - 58f, baseY - 38f, 22f, 34f, MaterialType.FUEL, BlockRole.BARREL, bldId, anchored = false)
            addBlock(centerX - 2f, baseY - 40f, 28f, 38f, MaterialType.EXPLOSIVE, BlockRole.BARREL, bldId, anchored = false)
            addBlock(centerX + 70f, baseY - 44f, 24f, 44f, MaterialType.PIPE, BlockRole.PIPE, bldId, anchored = false)
            addBlock(centerX + 26f, baseY - 96f, 26f, 34f, MaterialType.ELECTRIC, BlockRole.REACTOR, bldId).apply {
                supportIds.add(cols[2].id)
            }
            return bldId
        }

        fun buildBridge(startX: Float, endX: Float, deckY: Float): Int {
            val bldId = bldGen++
            val span = endX - startX
            val segments = 8
            val segW = span / segments
            val tower1X = startX + span * 0.22f
            val tower2X = startX + span * 0.78f

            // Concrete piers descending to canyon floor
            val pier1 = addBlock(tower1X, (BASE_GROUND_Y + 120f + deckY - 120f) / 2f, 26f, BASE_GROUND_Y + 120f - (deckY - 120f), MaterialType.CONCRETE, BlockRole.COLUMN, bldId)
            val pier2 = addBlock(tower2X, (BASE_GROUND_Y + 120f + deckY - 120f) / 2f, 26f, BASE_GROUND_Y + 120f - (deckY - 120f), MaterialType.CONCRETE, BlockRole.COLUMN, bldId)

            val decks = mutableListOf<Block>()
            for (i in 0 until segments) {
                val dx = startX + i * segW + segW / 2f
                val d = addBlock(dx, deckY, segW - 2f, 16f, MaterialType.STEEL, BlockRole.BRIDGE_DECK, bldId)
                if (i < 4) d.supportIds.add(pier1.id) else d.supportIds.add(pier2.id)
                decks.add(d)
                // Steel hanger cables
                if (i % 2 == 1) {
                    val cableH = 100f
                    val c = addBlock(dx, deckY - cableH / 2f - 8f, 4f, cableH, MaterialType.STEEL, BlockRole.BRIDGE_CABLE, bldId)
                    c.supportIds.add(d.id)
                }
            }
            // Vehicles on the bridge!
            addVehicle(startX + span * 0.42f, deckY - 22f, bldId, ::addBlock)
            addVehicle(startX + span * 0.63f, deckY - 22f, bldId, ::addBlock)
            return bldId
        }

        fun buildBunkerAndReactor(centerX: Float): Int {
            val bldId = bldGen++
            val baseY = groundAt(centerX)
            val w = 240f
            val h = 92f
            val floor = addBlock(centerX, baseY - 12f, w + 40f, 24f, MaterialType.STONE, BlockRole.FOUNDATION, bldId)
            val lWall = addBlock(centerX - w / 2f, baseY - 24f - h / 2f, 28f, h, MaterialType.CONCRETE, BlockRole.WALL, bldId).apply { supportIds.add(floor.id) }
            val rWall = addBlock(centerX + w / 2f, baseY - 24f - h / 2f, 28f, h, MaterialType.CONCRETE, BlockRole.WALL, bldId).apply { supportIds.add(floor.id) }
            val roof1 = addBlock(centerX - 60f, baseY - 24f - h - 12f, 130f, 24f, MaterialType.STEEL, BlockRole.ROOF, bldId).apply {
                supportIds.add(lWall.id); supportIds.add(rWall.id)
            }
            val roof2 = addBlock(centerX + 60f, baseY - 24f - h - 12f, 130f, 24f, MaterialType.STEEL, BlockRole.ROOF, bldId).apply {
                supportIds.add(lWall.id); supportIds.add(rWall.id)
            }
            // Rocky mountain ridge covering bunker
            for (k in -2..2) {
                val mound = addBlock(centerX + k * 46f, baseY - 24f - h - 38f - (2 - kotlin.math.abs(k)) * 18f, 54f, 44f, MaterialType.STONE, BlockRole.BOULDER, bldId)
                mound.supportIds.add(if (k <= 0) roof1.id else roof2.id)
            }
            // Glowing secret reactor core + TNT charges
            addBlock(centerX, baseY - 56f, 44f, 54f, MaterialType.ELECTRIC, BlockRole.REACTOR, bldId, anchored = false)
            addBlock(centerX - 58f, baseY - 40f, 22f, 30f, MaterialType.EXPLOSIVE, BlockRole.BARREL, bldId, anchored = false)
            addBlock(centerX + 58f, baseY - 40f, 22f, 30f, MaterialType.EXPLOSIVE, BlockRole.BARREL, bldId, anchored = false)
            return bldId
        }

        fun buildTree(centerX: Float) {
            val bldId = bldGen++
            val baseY = groundAt(centerX)
            val trunk = addBlock(centerX, baseY - 36f, 14f, 72f, MaterialType.WOOD, BlockRole.TREE_TRUNK, bldId)
            addBlock(centerX, baseY - 82f, 48f, 32f, MaterialType.WOOD, BlockRole.FOLIAGE, bldId).apply { supportIds.add(trunk.id) }
            addBlock(centerX, baseY - 106f, 30f, 22f, MaterialType.WOOD, BlockRole.FOLIAGE, bldId).apply { supportIds.add(trunk.id) }
        }

        fun addEnemy(x: Float, y: Float, boss: Boolean = false) {
            enemies.add(
                EnemyActor(
                    id = idGen++,
                    x = x,
                    y = y,
                    hp = if (boss) 240f else 75f,
                    maxHp = if (boss) 240f else 75f,
                    radius = if (boss) 30f else 19f,
                    isBoss = boss,
                    bobPhase = Random.nextFloat() * 6.28f,
                )
            )
        }

        when (mode) {
            GameMode.SANDBOX -> {
                // Carve river canyon for suspension bridge
                hasRiver = true
                riverStart = 1880f
                riverEnd = 2480f
                for (i in 0..TERRAIN_SEGMENTS) {
                    val x = i * SEGMENT_WIDTH
                    terrain[i] = when {
                        x in riverStart..riverEnd -> {
                            val u = (x - riverStart) / (riverEnd - riverStart)
                            BASE_GROUND_Y + sin(u * Math.PI).toFloat() * 145f
                        }
                        x > 3350f -> BASE_GROUND_Y - ((x - 3350f) / 850f) * 110f + sin(x * 0.015f) * 16f
                        x < 220f -> BASE_GROUND_Y - ((220f - x) / 220f) * 65f
                        else -> BASE_GROUND_Y
                    }
                }
                // District 1: Forest edge & Residential
                buildTree(260f); buildTree(335f)
                buildHouse(480f, 2)
                buildHouse(680f, 2)
                addVehicle(820f, BASE_GROUND_Y - 22f, bldGen++, ::addBlock)

                // District 2: Modern Skyscraper Metropolis
                buildSkyscraper(1020f, floors = 7, bays = 3, isGlassTower = true)
                buildSkyscraper(1280f, floors = 9, bays = 4, isGlassTower = true)
                buildSkyscraper(1540f, floors = 6, bays = 3, isGlassTower = false)
                addVehicle(1410f, BASE_GROUND_Y - 22f, bldGen++, ::addBlock)

                // District 3: Grand Suspension Bridge over River Canyon
                buildBridge(1860f, 2500f, BASE_GROUND_Y - 10f)

                // District 4: Industrial Factory & Explosive Yard
                buildFactory(2780f)
                addVehicle(3000f, BASE_GROUND_Y - 22f, bldGen++, ::addBlock)

                // District 5: Military Mountain Bunker & Reactor
                buildBunkerAndReactor(3450f)
                buildTree(3860f); buildTree(3940f)
                spawnX = 960f; spawnY = 440f
            }

            GameMode.CHALLENGE_TOWER -> {
                challengeLabel = "Collapse 80% of the Apex Tower"
                challengeBldId = buildSkyscraper(1320f, floors = 10, bays = 4, bayWidth = 54f, floorH = 44f, isGlassTower = true)
                buildHouse(960f, 2)
                buildHouse(1680f, 2)
                addVehicle(1140f, BASE_GROUND_Y - 22f, bldGen++, ::addBlock)
                addVehicle(1520f, BASE_GROUND_Y - 22f, bldGen++, ::addBlock)
                spawnX = 980f; spawnY = 420f
            }

            GameMode.CHALLENGE_BRIDGE -> {
                hasRiver = true
                riverStart = 900f
                riverEnd = 1760f
                for (i in 0..TERRAIN_SEGMENTS) {
                    val x = i * SEGMENT_WIDTH
                    if (x in riverStart..riverEnd) {
                        val u = (x - riverStart) / (riverEnd - riverStart)
                        terrain[i] = BASE_GROUND_Y + sin(u * Math.PI).toFloat() * 170f
                    }
                }
                challengeLabel = "Collapse 65% of the Canyon Bridge"
                challengeBldId = buildBridge(880f, 1780f, BASE_GROUND_Y - 20f)
                buildTree(680f); buildTree(1940f)
                spawnX = 900f; spawnY = 430f
            }

            GameMode.CHALLENGE_REACTOR -> {
                challengeLabel = "Breach the bunker & shatter the core"
                challengeBldId = buildBunkerAndReactor(1350f)
                buildFactory(1720f)
                addVehicle(1060f, BASE_GROUND_Y - 22f, bldGen++, ::addBlock)
                addEnemy(1190f, 520f)
                addEnemy(1520f, 510f)
                spawnX = 920f; spawnY = 470f
            }

            GameMode.SURVIVAL -> {
                buildHouse(920f, 2)
                buildSkyscraper(1320f, floors = 5, bays = 3, isGlassTower = false)
                buildFactory(1720f)
                addEnemy(1140f, 430f)
                addEnemy(1480f, 390f)
                addEnemy(1680f, 440f)
                spawnX = 1120f; spawnY = 480f
            }

            GameMode.POWER_LAB -> {
                // Organized material comparison & chain-reaction test range!
                val startX = 760f
                val mats = listOf(
                    MaterialType.GLASS,
                    MaterialType.WOOD,
                    MaterialType.BRICK,
                    MaterialType.CONCRETE,
                    MaterialType.STEEL,
                    MaterialType.ICE,
                )
                mats.forEachIndexed { idx, mat ->
                    val bx = startX + idx * 145f
                    val bId = bldGen++
                    val f = addBlock(bx, BASE_GROUND_Y - 10f, 94f, 20f, MaterialType.CONCRETE, BlockRole.FOUNDATION, bId)
                    val l = addBlock(bx - 34f, BASE_GROUND_Y - 70f, 16f, 100f, mat, BlockRole.COLUMN, bId).apply { supportIds.add(f.id) }
                    val r = addBlock(bx + 34f, BASE_GROUND_Y - 70f, 16f, 100f, mat, BlockRole.COLUMN, bId).apply { supportIds.add(f.id) }
                    addBlock(bx, BASE_GROUND_Y - 70f, 50f, 96f, mat, BlockRole.WALL, bId).apply { supportIds.add(l.id); supportIds.add(r.id) }
                    addBlock(bx, BASE_GROUND_Y - 128f, 96f, 16f, mat, BlockRole.ROOF, bId).apply { supportIds.add(l.id); supportIds.add(r.id) }
                }
                // Chain-reaction zone: TNT -> Fuel -> Water Tank -> Electrical Conduits
                val rx = 1720f
                val rId = bldGen++
                repeat(4) { i ->
                    addBlock(rx + i * 32f, BASE_GROUND_Y - 24f, 24f, 36f, if (i % 2 == 0) MaterialType.EXPLOSIVE else MaterialType.FUEL, BlockRole.BARREL, rId, anchored = false)
                }
                addBlock(rx + 150f, BASE_GROUND_Y - 34f, 36f, 54f, MaterialType.PIPE, BlockRole.PIPE, rId, anchored = false)
                addBlock(rx + 210f, BASE_GROUND_Y - 36f, 36f, 58f, MaterialType.ELECTRIC, BlockRole.REACTOR, rId, anchored = false)
                spawnX = 940f; spawnY = 470f
            }

            GameMode.WORLD_CREATOR -> {
                // Clean flat canvas with one starter foundation pad
                buildTree(680f); buildTree(1820f)
                spawnX = 1120f; spawnY = 510f
            }

            GameMode.ENDLESS -> {
                buildSkyscraper(1120f, floors = 6, bays = 3, isGlassTower = true)
                buildHouse(1480f, 2)
                buildFactory(1820f)
                spawnX = 940f; spawnY = 450f
            }
        }

        return BuiltWorld(
            terrain = terrain,
            scorch = scorch,
            blocks = blocks,
            enemies = enemies,
            nextId = idGen,
            challengeBuildingId = challengeBldId,
            challengeLabel = challengeLabel,
            playerSpawnX = spawnX,
            playerSpawnY = spawnY,
            hasRiver = hasRiver,
            riverStartX = riverStart,
            riverEndX = riverEnd,
        )
    }

    fun addVehicle(
        centerX: Float,
        centerY: Float,
        bldId: Int,
        addBlock: (Float, Float, Float, Float, MaterialType, BlockRole, Int, Boolean, Boolean) -> Block,
    ) {
        val chassis = addBlock(centerX, centerY, 76f, 20f, MaterialType.STEEL, BlockRole.VEHICLE_BODY, bldId, false, false)
        addBlock(centerX - 6f, centerY - 18f, 44f, 16f, MaterialType.GLASS, BlockRole.WINDOW, bldId, false, false)
        addBlock(centerX - 24f, centerY + 13f, 16f, 16f, MaterialType.STONE, BlockRole.VEHICLE_WHEEL, bldId, false, false)
        addBlock(centerX + 24f, centerY + 13f, 16f, 16f, MaterialType.STONE, BlockRole.VEHICLE_WHEEL, bldId, false, false)
        chassis.durability = 95f; chassis.maxDurability = 95f
    }

    fun spawnMiniTower(
        centerX: Float,
        groundY: Float,
        bldId: Int,
        scale: Float,
        nextId: () -> Int,
        out: MutableList<Block>,
    ) {
        val bw = 42f * scale
        val fh = 36f * scale
        val f = Block(nextId(), centerX, groundY - 8f, bw * 2f + 12f, 16f, MaterialType.CONCRETE, BlockRole.FOUNDATION, bldId, isAnchored = true)
        out.add(f)
        var yb = groundY - 16f
        val prev = mutableListOf(f)
        repeat(4) {
            val mid = yb - fh / 2f
            val l = Block(nextId(), centerX - bw, mid, 8f * scale, fh, MaterialType.STEEL, BlockRole.COLUMN, bldId, isAnchored = true)
            val m = Block(nextId(), centerX, mid, 8f * scale, fh, MaterialType.STEEL, BlockRole.COLUMN, bldId, isAnchored = true)
            val r = Block(nextId(), centerX + bw, mid, 8f * scale, fh, MaterialType.STEEL, BlockRole.COLUMN, bldId, isAnchored = true)
            prev.forEach { p -> l.supportIds.add(p.id); m.supportIds.add(p.id); r.supportIds.add(p.id) }
            val g1 = Block(nextId(), centerX - bw / 2f, mid, bw - 10f, fh - 8f, MaterialType.GLASS, BlockRole.WINDOW, bldId, isAnchored = true).apply { supportIds.add(l.id); supportIds.add(m.id) }
            val g2 = Block(nextId(), centerX + bw / 2f, mid, bw - 10f, fh - 8f, MaterialType.GLASS, BlockRole.WINDOW, bldId, isAnchored = true).apply { supportIds.add(m.id); supportIds.add(r.id) }
            val slab = Block(nextId(), centerX, yb - fh, bw * 2f + 10f, 8f * scale, MaterialType.CONCRETE, BlockRole.FLOOR, bldId, isAnchored = true).apply {
                supportIds.add(l.id); supportIds.add(m.id); supportIds.add(r.id)
            }
            out.add(l); out.add(m); out.add(r); out.add(g1); out.add(g2); out.add(slab)
            prev.clear(); prev.add(slab)
            yb -= fh + 4f * scale
        }
    }
}
