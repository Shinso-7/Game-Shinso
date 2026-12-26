package com.example.game.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.game.engine.ApocalypseEngine
import com.example.game.engine.ExperimentStorage
import com.example.game.model.*
import com.example.ui.theme.*
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun powerIcon(power: PowerId): ImageVector = when (power) {
    PowerId.FIREBALL -> Icons.Rounded.LocalFireDepartment
    PowerId.FIRESTORM -> Icons.Rounded.Whatshot
    PowerId.LIGHTNING -> Icons.Rounded.Bolt
    PowerId.CHAIN_LIGHTNING -> Icons.Rounded.ElectricBolt
    PowerId.TELEKINESIS -> Icons.Rounded.PanTool
    PowerId.BLACK_HOLE -> Icons.Rounded.BlurCircular
    PowerId.GRAVITY_WELL -> Icons.Rounded.Compress
    PowerId.REVERSE_GRAV -> Icons.Rounded.North
    PowerId.ENERGY_BEAM -> Icons.Rounded.FlashOn
    PowerId.EARTHQUAKE -> Icons.Rounded.Landscape
    PowerId.ICE_NOVA -> Icons.Rounded.AcUnit
    PowerId.TORNADO -> Icons.Rounded.Air
    PowerId.PISTOL, PowerId.SHOTGUN, PowerId.ASSAULT_RIFLE, PowerId.SNIPER -> Icons.Rounded.GpsFixed
    PowerId.ROCKET -> Icons.Rounded.RocketLaunch
    PowerId.GRENADE -> Icons.Rounded.BrightnessHigh
    PowerId.PLASMA -> Icons.Rounded.Flare
    PowerId.LASER -> Icons.Rounded.LinearScale
    PowerId.DISINTEGRATOR -> Icons.Rounded.AutoAwesome
    PowerId.TIME_STOP -> Icons.Rounded.PauseCircle
    PowerId.TIME_SLOW -> Icons.Rounded.SlowMotionVideo
    PowerId.TIME_FAST -> Icons.Rounded.FastForward
    PowerId.TIME_REVERSE -> Icons.Rounded.FastRewind
    PowerId.TIME_BUBBLE -> Icons.Rounded.BubbleChart
    PowerId.TEMPORAL_BOMB -> Icons.Rounded.Timer
    PowerId.TIME_CLONE -> Icons.Rounded.People
    PowerId.SPAWN_CONCRETE, PowerId.SPAWN_GLASS -> Icons.Rounded.GridView
    PowerId.SPAWN_TNT, PowerId.SPAWN_FUEL -> Icons.Rounded.Dangerous
    PowerId.SPAWN_REACTOR -> Icons.Rounded.Memory
    PowerId.SPAWN_WATER_PIPE -> Icons.Rounded.WaterDrop
    PowerId.SPAWN_CAR -> Icons.Rounded.DirectionsCar
    PowerId.SPAWN_TOWER -> Icons.Rounded.Apartment
    PowerId.SPAWN_NPC -> Icons.Rounded.SmartToy
    PowerId.SANDBOX_FREEZE -> Icons.Rounded.Lock
    PowerId.SANDBOX_REPAIR -> Icons.Rounded.Build
    PowerId.SANDBOX_DELETE -> Icons.Rounded.DeleteOutline
}

@Composable
fun RadialMagicWheel(
    activePower: PowerId,
    onSelect: (PowerId) -> Unit,
    onDismiss: () -> Unit,
) {
    val wheelPowers = remember {
        listOf(
            PowerId.FIREBALL,
            PowerId.LIGHTNING,
            PowerId.BLACK_HOLE,
            PowerId.TELEKINESIS,
            PowerId.EARTHQUAKE,
            PowerId.ICE_NOVA,
            PowerId.TORNADO,
            PowerId.ENERGY_BEAM,
            PowerId.ROCKET,
            PowerId.TIME_STOP,
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian.copy(alpha = 0.68f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(310.dp), contentAlignment = Alignment.Center) {
            // Center close hub
            Surface(
                shape = CircleShape,
                color = GraphiteCard,
                border = BorderStroke(1.5.dp, ChronoCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
                    .testTag("wheel_close_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close wheel", tint = TextPrimary)
                }
            }

            wheelPowers.forEachIndexed { idx, p ->
                val angle = (idx * (360f / wheelPowers.size) - 90f) * (Math.PI / 180.0)
                val ox = (cos(angle) * 116.0).dp
                val oy = (sin(angle) * 116.0).dp
                val selected = p == activePower
                val accent = p.accentHex.toComposeColor()
                Surface(
                    shape = CircleShape,
                    color = if (selected) accent.copy(alpha = 0.28f) else SlateAbyss.copy(alpha = 0.94f),
                    border = BorderStroke(if (selected) 2.dp else 1.dp, accent.copy(alpha = if (selected) 1f else 0.55f)),
                    modifier = Modifier
                        .offset(x = ox, y = oy)
                        .size(58.dp)
                        .clip(CircleShape)
                        .clickable {
                            onSelect(p)
                            onDismiss()
                        }
                        .testTag("wheel_power_${p.name.lowercase()}"),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(powerIcon(p), contentDescription = p.title, tint = accent, modifier = Modifier.size(20.dp))
                        Text(p.shortName, style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAndPowerSheet(
    env: EnvironmentSettings,
    powerConfig: PowerConfig,
    playerForm: PlayerForm,
    onEnvChange: (EnvironmentSettings) -> Unit,
    onPowerConfigChange: (PowerConfig) -> Unit,
    onFormChange: (PlayerForm) -> Unit,
    onDismiss: () -> Unit,
) {
    SheetBackdrop(title = "PHYSICS & POWERS", onDismiss = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionLabel("ENVIRONMENT & PHYSICS") }
            item {
                LabeledSlider("Gravity", env.gravityMultiplier, -1.5f..2.5f, "${String.format("%.1f", env.gravityMultiplier)} G") {
                    onEnvChange(env.copy(gravityMultiplier = it))
                }
                LabeledSlider("Wind Force", env.windForce, -1.5f..1.5f, "${String.format("%.1f", env.windForce)}") {
                    onEnvChange(env.copy(windForce = it))
                }
                LabeledSlider("Time of Day", env.timeOfDay, 0f..1f, "${(env.timeOfDay * 24).roundToInt()}:00") {
                    onEnvChange(env.copy(timeOfDay = it, autoDayCycle = false))
                }
            }
            item {
                SectionLabel("WEATHER")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WeatherType.entries) { w ->
                        FilterChip(
                            selected = env.weather == w,
                            onClick = { onEnvChange(env.copy(weather = w)) },
                            label = { Text(w.label) },
                        )
                    }
                }
            }
            item {
                SectionLabel("QUALITY & FEEDBACK")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityTier.entries.forEach { q ->
                        FilterChip(
                            selected = env.quality == q,
                            onClick = { onEnvChange(env.copy(quality = q)) },
                            label = { Text(q.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Procedural SFX", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Switch(checked = env.soundEnabled, onCheckedChange = { onEnvChange(env.copy(soundEnabled = it)) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Screen Shake", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Switch(checked = env.screenShakeEnabled, onCheckedChange = { onEnvChange(env.copy(screenShakeEnabled = it)) })
                }
            }
            item { SectionLabel("POWER CUSTOMIZATION") }
            item {
                LabeledSlider("Intensity / Damage", powerConfig.intensity, 0.4f..2.2f, "${(powerConfig.intensity * 100).roundToInt()}%") {
                    onPowerConfigChange(powerConfig.copy(intensity = it))
                }
                LabeledSlider("Blast / Field Radius", powerConfig.radiusScale, 0.5f..2.0f, "${(powerConfig.radiusScale * 100).roundToInt()}%") {
                    onPowerConfigChange(powerConfig.copy(radiusScale = it))
                }
                LabeledSlider("Object Spawn Scale", powerConfig.objectScale, 0.6f..1.8f, "${(powerConfig.objectScale * 100).roundToInt()}%") {
                    onPowerConfigChange(powerConfig.copy(objectScale = it))
                }
            }
            item {
                SectionLabel("BUILD MATERIAL")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MaterialType.entries) { m ->
                        FilterChip(
                            selected = powerConfig.spawnMaterial == m,
                            onClick = { onPowerConfigChange(powerConfig.copy(spawnMaterial = m)) },
                            label = { Text(m.displayName) },
                        )
                    }
                }
            }
            item {
                SectionLabel("SUPERNATURAL FORM")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PlayerForm.entries) { f ->
                        val active = f == playerForm
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) f.primaryHex.toComposeColor().copy(alpha = 0.22f) else GraphiteCard,
                            border = BorderStroke(1.dp, if (active) f.primaryHex.toComposeColor() else Color(0x28FFFFFF)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onFormChange(f) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(f.label, style = MaterialTheme.typography.labelMedium, color = if (active) TextPrimary else TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatsAndModesSheet(
    engine: ApocalypseEngine,
    stats: HudStats,
    onSwitchMode: (GameMode) -> Unit,
    onReturnTitle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var saveTick by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf("") }

    SheetBackdrop(title = "TELEMETRY & WORLD", onDismiss = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("DESTROYED", "${stats.destructionPercent}%", AmberBlast, Modifier.weight(1f))
                    StatTile("BLOCKS", "${stats.destroyedCount}/${stats.totalInitialBlocks}", ChronoCyan, Modifier.weight(1f))
                    StatTile("ENERGY", "${stats.energyReleasedKj} kJ", SolarGold, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("PEAK COMBO", "×${stats.peakCombo}", VoidViolet, Modifier.weight(1f))
                    StatTile("ACTIVE FIRES", "${stats.activeFires}", CrimsonCore, Modifier.weight(1f))
                    StatTile("DEBRIS", "${stats.debrisCount}", TextSecondary, Modifier.weight(1f))
                }
            }
            item {
                SectionLabel("LOCAL EXPERIMENT SLOTS")
                if (statusMsg.isNotEmpty()) {
                    Text(statusMsg, style = MaterialTheme.typography.labelSmall, color = TerraEmerald)
                }
                key(saveTick) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (slot in 1..3) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = GraphiteCard,
                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Slot $slot", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text(ExperimentStorage.slotSummary(context, slot), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = {
                                            val ok = ExperimentStorage.save(context, slot, engine)
                                            statusMsg = if (ok) "Saved to Slot $slot" else "Save failed"
                                            saveTick++
                                        }) { Text("SAVE", color = ChronoCyan) }
                                        TextButton(
                                            enabled = ExperimentStorage.hasSlot(context, slot),
                                            onClick = {
                                                val ok = ExperimentStorage.load(context, slot, engine)
                                                statusMsg = if (ok) "Loaded Slot $slot" else "Load failed"
                                                if (ok) onDismiss()
                                            },
                                        ) { Text("LOAD", color = AmberBlast) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                SectionLabel("SWITCH MODE")
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.height(210.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(GameMode.entries) { m ->
                        val active = m == engine.mode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) SteelSurface else GraphiteCard,
                            border = BorderStroke(1.dp, if (active) ChronoCyan else Color(0x22FFFFFF)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSwitchMode(m)
                                    onDismiss()
                                },
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(m.badge, style = MaterialTheme.typography.labelSmall, color = if (active) ChronoCyan else AmberBlast)
                                Text(m.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = onReturnTitle,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("RETURN TO TITLE SCREEN", color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun SheetBackdrop(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateAbyss.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, ChronoCyan.copy(alpha = 0.35f)),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {},
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }
                content()
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = ChronoCyan, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(display, style = MaterialTheme.typography.labelMedium, color = SolarGold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun StatTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = GraphiteCard,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, textAlign = TextAlign.Center)
        }
    }
}
