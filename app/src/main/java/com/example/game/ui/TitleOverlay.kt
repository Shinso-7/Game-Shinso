package com.example.game.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.game.model.GameMode
import com.example.ui.theme.*

@Composable
fun TitleOverlay(
    selectedMode: GameMode,
    onSelectMode: (GameMode) -> Unit,
    onStartGame: (GameMode) -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "pulse")
    val glowAlpha by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian),
    ) {
        val previewPainter = if (LocalInspectionMode.current) {
            painterResource(R.drawable.img_apocalypse_hero_1798301505987)
        } else {
            null
        }
        AsyncImage(
            model = R.drawable.img_apocalypse_hero_1798301505987,
            contentDescription = "Apocalypse metropolis destruction artwork",
            placeholder = previewPainter,
            error = previewPainter,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )

        // Moody gradient scrim for razor-sharp UI contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Obsidian.copy(alpha = 0.55f),
                        0.45f to Obsidian.copy(alpha = 0.35f),
                        0.72f to Obsidian.copy(alpha = 0.85f),
                        1f to Obsidian.copy(alpha = 0.96f),
                    )
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top eyebrow badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SlateAbyss.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, ChronoCyan.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = ChronoCyan,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            "2D PHYSICS SANDBOX",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChronoCyan,
                        )
                    }
                }
            }

            // Bottom title, primary play CTA, and mode strip
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "APOCALYPSE",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 44.sp,
                            letterSpacing = 5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = TextPrimary,
                    )
                    Text(
                        "Shatter skyscrapers, bend gravity, stop time, and rewrite destruction.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }

                // Primary launch button
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { onStartGame(selectedMode) },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("start_game_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChronoCyan,
                            contentColor = Obsidian,
                        ),
                        contentPadding = PaddingValues(horizontal = 28.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "PLAY ${selectedMode.badge}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GraphiteCard.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, AmberBlast.copy(alpha = glowAlpha * 0.6f)),
                        modifier = Modifier
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onStartGame(GameMode.SANDBOX) }
                            .testTag("quick_sandbox_button"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "SANDBOX",
                                style = MaterialTheme.typography.titleMedium,
                                color = SolarGold,
                            )
                        }
                    }
                }

                // Horizontal Mode Selector Strip
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 4.dp),
                ) {
                    items(GameMode.entries) { mode ->
                        val active = mode == selectedMode
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) SteelSurface.copy(alpha = 0.95f) else SlateAbyss.copy(alpha = 0.78f),
                            border = BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) ChronoCyan else Color(0x28FFFFFF),
                            ),
                            modifier = Modifier
                                .width(176.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectMode(mode) }
                                .testTag("mode_card_${mode.name.lowercase()}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    mode.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) ChronoCyan else AmberBlast,
                                )
                                Text(
                                    mode.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                )
                                Text(
                                    mode.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    modifier = Modifier.alpha(0.9f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
