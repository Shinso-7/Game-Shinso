package com.example.game.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.game.engine.ApocalypseEngine
import com.example.game.engine.WorldBuilder
import com.example.game.model.*
import com.example.game.ui.WorldRenderer.render
import com.example.ui.theme.*
import kotlinx.coroutines.isActive
import kotlin.math.hypot

@Composable
fun ApocalypseApp() {
    val context = LocalContext.current
    val engine = remember {
        ApocalypseEngine(context).apply {
            onHaptic = { heavy -> triggerHaptic(context, heavy) }
        }
    }

    DisposableEffect(Unit) {
        onDispose { engine.sfx.release() }
    }

    var showTitle by remember { mutableStateOf(true) }
    var selectedMenuMode by remember { mutableStateOf(GameMode.SANDBOX) }

    if (showTitle) {
        TitleOverlay(
            selectedMode = selectedMenuMode,
            onSelectMode = { selectedMenuMode = it },
            onStartGame = { mode ->
                engine.loadMode(mode)
                showTitle = false
            },
        )
    } else {
        GameScreen(
            engine = engine,
            onReturnTitle = { showTitle = true },
        )
    }
}

@Composable
private fun GameScreen(
    engine: ApocalypseEngine,
    onReturnTitle: () -> Unit,
) {
    var activeCategory by remember { mutableStateOf(AbilityCategory.MAGIC) }
    var activePower by remember { mutableStateOf(engine.activePower) }
    var timeMode by remember { mutableStateOf(engine.timeMode) }
    var stats by remember { mutableStateOf(engine.getHudStats()) }
    var envState by remember { mutableStateOf(engine.env) }
    var powerCfg by remember { mutableStateOf(engine.powerConfig) }
    var playerForm by remember { mutableStateOf(engine.playerForm) }

    var cameraPanMode by remember { mutableStateOf(false) }
    var showWheel by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }

    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var aimWorldX by remember { mutableFloatStateOf(engine.player.x + 260f) }
    var aimWorldY by remember { mutableFloatStateOf(engine.player.y + 40f) }
    var isHoldingCast by remember { mutableStateOf(false) }
    var showReticle by remember { mutableStateOf(false) }

    var joyX by remember { mutableFloatStateOf(0f) }
    var joyY by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }

    // Back handler dismisses overlays first, then returns to title
    BackHandler {
        when {
            showWheel -> showWheel = false
            showSettings -> showSettings = false
            showStats -> showStats = false
            else -> onReturnTitle()
        }
    }

    // 60 FPS game loop driven by Compose Choreographer
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        var hudTimer = 0f
        while (isActive) {
            withFrameNanos { now ->
                if (lastNanos == 0L) lastNanos = now
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now

                engine.step(dt, joyX, joyY, isHoldingCast && !cameraPanMode, aimWorldX, aimWorldY)

                // Gently follow player when flying far from camera center (unless user is actively panning)
                if (!cameraPanMode) {
                    val targetCamX = (engine.player.x + 120f).coerceIn(300f, WorldBuilder.WORLD_WIDTH - 300f)
                    engine.camX += (targetCamX - engine.camX) * (dt * 1.6f).coerceAtMost(1f)
                }

                frameTick = now
                hudTimer += dt
                if (hudTimer >= 0.14f) {
                    hudTimer = 0f
                    stats = engine.getHudStats()
                    timeMode = engine.timeMode
                }
            }
        }
    }

    fun screenToWorld(pos: Offset): Offset {
        val wx = (pos.x - canvasSize.width * 0.5f) / engine.camZoom + engine.camX
        val wy = (pos.y - canvasSize.height * 0.5f) / engine.camZoom + engine.camY
        return Offset(wx, wy)
    }

    val powersInCategory = remember(activeCategory) {
        PowerId.entries.filter { it.category == activeCategory }
    }

    Box(modifier = Modifier.fillMaxSize().background(Obsidian)) {
        // Main 2D Physics Destruction Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(cameraPanMode, activePower) {
                    detectTapGestures { tapOffset ->
                        val world = screenToWorld(tapOffset)
                        aimWorldX = world.x
                        aimWorldY = world.y
                        showReticle = true
                        if (!cameraPanMode) {
                            engine.castAt(world.x, world.y)
                            stats = engine.getHudStats()
                            timeMode = engine.timeMode
                        }
                    }
                }
                .pointerInput(cameraPanMode, activePower) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val world = screenToWorld(start)
                            aimWorldX = world.x
                            aimWorldY = world.y
                            showReticle = true
                            if (!cameraPanMode) {
                                isHoldingCast = true
                                if (!activePower.isContinuous && activePower != PowerId.TELEKINESIS && activePower != PowerId.ENERGY_BEAM && activePower != PowerId.LASER) {
                                    engine.castAt(world.x, world.y)
                                }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (cameraPanMode) {
                                engine.camX = (engine.camX - dragAmount.x / engine.camZoom).coerceIn(220f, WorldBuilder.WORLD_WIDTH - 220f)
                                engine.camY = (engine.camY - dragAmount.y / engine.camZoom).coerceIn(240f, 760f)
                            } else {
                                val world = screenToWorld(change.position)
                                aimWorldX = world.x
                                aimWorldY = world.y
                            }
                        },
                        onDragEnd = { isHoldingCast = false },
                        onDragCancel = { isHoldingCast = false },
                    )
                },
        ) {
            // Read frameTick so Compose invalidates the Canvas each frame
            if (frameTick >= 0L) {
                render(engine, aimWorldX, aimWorldY, showReticle)
            }
        }

        // ── Top Slim Telemetry HUD ─────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left Telemetry Pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SlateAbyss.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, AmberBlast.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = AmberBlast, modifier = Modifier.size(16.dp))
                            Text("${stats.destructionPercent}%", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = SolarGold)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SlateAbyss.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, if (timeMode == TimeMode.FROZEN) ChronoCyan else Color(0x33FFFFFF)),
                    ) {
                        Text(
                            timeMode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (timeMode == TimeMode.REVERSE) PlasmaMagenta else ChronoCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }

                    if (stats.currentCombo > 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = VoidViolet.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, VoidViolet),
                        ) {
                            Text(
                                "×${stats.currentCombo}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }

                    if (engine.mode == GameMode.SURVIVAL) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CrimsonCore.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, CrimsonCore),
                        ) {
                            Text(
                                "W${stats.waveNumber} • HP ${stats.playerHp}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                // Right Action Icon Buttons (all full 48dp touch targets!)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { showWheel = true },
                        modifier = Modifier.testTag("open_wheel_button"),
                    ) {
                        Icon(Icons.Rounded.DonutLarge, contentDescription = "Magic wheel", tint = ChronoCyan)
                    }
                    IconButton(
                        onClick = { engine.repairAll(); stats = engine.getHudStats() },
                        modifier = Modifier.testTag("repair_world_button"),
                    ) {
                        Icon(Icons.Rounded.Build, contentDescription = "Repair structures", tint = TerraEmerald)
                    }
                    IconButton(
                        onClick = { showSettings = true },
                        modifier = Modifier.testTag("open_settings_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Physics and power settings", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = { showStats = true },
                        modifier = Modifier.testTag("open_stats_button"),
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = "Statistics and modes", tint = SolarGold)
                    }
                }
            }

            // Optional Challenge Banner
            AnimatedVisibility(visible = stats.challengeGoalText.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (stats.challengeCompleted) TerraEmerald.copy(alpha = 0.25f) else SlateAbyss.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, if (stats.challengeCompleted) TerraEmerald else SolarGold.copy(alpha = 0.5f)),
                ) {
                    Text(
                        if (stats.challengeCompleted) "CHALLENGE COMPLETE • ${stats.challengeGoalText}" else "GOAL: ${stats.challengeGoalText} (${stats.destructionPercent}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (stats.challengeCompleted) TerraEmerald else SolarGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }

        // ── Bottom Dock: Virtual Joystick + Time Controls + Power Deck ─────────
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Row above deck: compact Flight Stick (left) + Zoom/Pan & Time Bar (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                // Virtual flight thumbstick
                FlightPad(
                    onVector = { dx, dy -> joyX = dx; joyY = dy },
                )

                // Camera Zoom + Pan toggle + Quick Time Bar
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (cameraPanMode) ChronoCyan.copy(alpha = 0.28f) else SlateAbyss.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, if (cameraPanMode) ChronoCyan else Color(0x33FFFFFF)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { cameraPanMode = !cameraPanMode }
                                .testTag("toggle_pan_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.OpenWith, contentDescription = "Pan camera", tint = if (cameraPanMode) ChronoCyan else TextSecondary, modifier = Modifier.size(18.dp))
                                Text(if (cameraPanMode) "PAN" else "CAST", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = SlateAbyss.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        ) {
                            IconButton(onClick = { engine.camZoom = (engine.camZoom - 0.14f).coerceAtLeast(0.42f) }) {
                                Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = SlateAbyss.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        ) {
                            IconButton(onClick = { engine.camZoom = (engine.camZoom + 0.14f).coerceAtMost(1.65f) }) {
                                Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in", tint = TextPrimary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Quick Time Controls Strip
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlateAbyss.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, ChronoCyan.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            TimeIconBtn(Icons.Rounded.FastRewind, "Rewind time", timeMode == TimeMode.REVERSE, PlasmaMagenta) {
                                val next = if (timeMode == TimeMode.REVERSE) TimeMode.NORMAL else TimeMode.REVERSE
                                engine.setTimeMode(next)
                                timeMode = next
                            }
                            TimeIconBtn(Icons.Rounded.Pause, "Time stop", timeMode == TimeMode.FROZEN, ChronoCyan) {
                                val next = if (timeMode == TimeMode.FROZEN) TimeMode.NORMAL else TimeMode.FROZEN
                                engine.setTimeMode(next)
                                timeMode = next
                            }
                            TimeIconBtn(Icons.Rounded.SlowMotionVideo, "Slow motion", timeMode == TimeMode.SLOW, FrostIce) {
                                val next = if (timeMode == TimeMode.SLOW) TimeMode.NORMAL else TimeMode.SLOW
                                engine.setTimeMode(next)
                                timeMode = next
                            }
                            TimeIconBtn(Icons.Rounded.PlayArrow, "Normal speed", timeMode == TimeMode.NORMAL, TerraEmerald) {
                                engine.setTimeMode(TimeMode.NORMAL)
                                timeMode = TimeMode.NORMAL
                            }
                            TimeIconBtn(Icons.Rounded.FastForward, "Accelerate time", timeMode == TimeMode.FAST, SolarGold) {
                                val next = if (timeMode == TimeMode.FAST) TimeMode.NORMAL else TimeMode.FAST
                                engine.setTimeMode(next)
                                timeMode = next
                            }
                            TimeIconBtn(Icons.Rounded.People, "Spawn time clone", false, ChronoCyan) {
                                engine.spawnTimeClone()
                            }
                        }
                    }
                }
            }

            // Bottom Power Dock (Categories + Scrollable Ability Pills)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SlateAbyss.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, BorderGlass),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Category Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AbilityCategory.entries.forEach { cat ->
                            val selected = cat == activeCategory
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) ChronoCyan.copy(alpha = 0.22f) else Color.Transparent,
                                border = if (selected) BorderStroke(1.dp, ChronoCyan) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { activeCategory = cat }
                                    .testTag("cat_${cat.name.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                                    Text(
                                        cat.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) ChronoCyan else TextSecondary,
                                    )
                                }
                            }
                        }
                    }

                    // Powers Carousel
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(powersInCategory) { p ->
                            val selected = p == activePower
                            val accent = p.accentHex.toComposeColor()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) accent.copy(alpha = 0.24f) else GraphiteCard,
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else Color(0x22FFFFFF)),
                                modifier = Modifier
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        activePower = p
                                        engine.activePower = p
                                        cameraPanMode = false
                                        // Instant toggle actions for global time powers
                                        if (p == PowerId.TIME_STOP || p == PowerId.TIME_SLOW || p == PowerId.TIME_FAST || p == PowerId.TIME_CLONE || p == PowerId.SANDBOX_REPAIR) {
                                            engine.castAt(engine.player.x, engine.player.y)
                                            timeMode = engine.timeMode
                                        }
                                    }
                                    .testTag("power_${p.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(powerIcon(p), contentDescription = p.title, tint = accent, modifier = Modifier.size(18.dp))
                                    Text(
                                        p.shortName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                        color = if (selected) TextPrimary else TextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Modal Overlays ─────────────────────────────────────────────────────
        if (showWheel) {
            RadialMagicWheel(
                activePower = activePower,
                onSelect = {
                    activePower = it
                    engine.activePower = it
                    activeCategory = it.category
                    cameraPanMode = false
                },
                onDismiss = { showWheel = false },
            )
        }

        if (showSettings) {
            SettingsAndPowerSheet(
                env = envState,
                powerConfig = powerCfg,
                playerForm = playerForm,
                onEnvChange = {
                    envState = it
                    engine.env = it
                    engine.sfx.enabled = it.soundEnabled
                },
                onPowerConfigChange = {
                    powerCfg = it
                    engine.powerConfig = it
                },
                onFormChange = {
                    playerForm = it
                    engine.playerForm = it
                },
                onDismiss = { showSettings = false },
            )
        }

        if (showStats) {
            StatsAndModesSheet(
                engine = engine,
                stats = stats,
                onSwitchMode = {
                    engine.loadMode(it)
                    stats = engine.getHudStats()
                },
                onReturnTitle = onReturnTitle,
                onDismiss = { showStats = false },
            )
        }
    }
}

@Composable
private fun TimeIconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, active: Boolean, tint: Color, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (active) tint.copy(alpha = 0.25f) else Color.Transparent,
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = desc, tint = if (active) tint else TextSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FlightPad(onVector: (Float, Float) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val maxR = 34f
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(SlateAbyss.copy(alpha = 0.62f))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knob = Offset.Zero
                        onVector(0f, 0f)
                    },
                    onDragCancel = {
                        knob = Offset.Zero
                        onVector(0f, 0f)
                    },
                ) { change, drag ->
                    change.consume()
                    val nx = knob.x + drag.x
                    val ny = knob.y + drag.y
                    val d = hypot(nx, ny).coerceAtLeast(1f)
                    knob = if (d > maxR) Offset(nx / d * maxR, ny / d * maxR) else Offset(nx, ny)
                    onVector(knob.x / maxR, knob.y / maxR)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = ChronoCyan.copy(alpha = 0.35f), radius = size.minDimension * 0.45f, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawCircle(color = ChronoCyan.copy(alpha = 0.55f), radius = 16.dp.toPx(), center = Offset(center.x + knob.x, center.y + knob.y))
        }
    }
}

private fun triggerHaptic(context: Context, heavy: Boolean) {
    try {
        val vib = context.getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vib.vibrate(VibrationEffect.createOneShot(if (heavy) 55L else 22L, if (heavy) 210 else 95))
        }
    } catch (_: Throwable) {
        // Ignore if vibrator unavailable
    }
}
