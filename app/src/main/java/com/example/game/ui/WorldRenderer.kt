package com.example.game.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.engine.*
import com.example.game.model.*
import kotlin.math.*

/**
 * High-performance Jetpack Compose Canvas renderer for the 2D Apocalypse world.
 * Draws dynamic day/night skies, parallax cityscapes, destructible multi-material blocks,
 * craters, water, black holes, tornadoes, lightning bolts, time bubbles, particles, and character.
 */
object WorldRenderer {

    fun DrawScope.render(engine: ApocalypseEngine, aimWorldX: Float, aimWorldY: Float, showReticle: Boolean) {
        val w = size.width
        val h = size.height
        val zoom = engine.camZoom
        val shakeX = if (engine.env.screenShakeEnabled && engine.shakeMag > 0.2f) ((Math.random() - 0.5).toFloat() * engine.shakeMag * 2f) else 0f
        val shakeY = if (engine.env.screenShakeEnabled && engine.shakeMag > 0.2f) ((Math.random() - 0.5).toFloat() * engine.shakeMag * 2f) else 0f

        // 1. Dynamic Day/Night Sky Gradient
        drawSky(engine, w, h)

        // 2. Parallax mountains & distant skyline silhouettes
        drawParallaxBackdrop(engine, w, h)

        // 3. World-Space Transform
        withTransform({
            translate(w * 0.5f + shakeX, h * 0.5f + shakeY)
            scale(zoom, zoom, Offset.Zero)
            translate(-engine.camX, -engine.camY)
        }) {
            val viewHalfW = (w * 0.55f) / zoom
            val minVisX = engine.camX - viewHalfW
            val maxVisX = engine.camX + viewHalfW

            // River water behind bridge piers
            if (engine.hasRiver) {
                drawRiver(engine)
            }

            // Force field background halos (Time Bubbles, Gravity Wells)
            drawForceFieldsUnder(engine)

            // Destructible terrain & strata
            drawTerrain(engine, minVisX, maxVisX)

            // Structural blocks (buildings, bridges, factories, vehicles, props)
            drawBlocks(engine, minVisX, maxVisX)

            // Liquid water drops
            drawLiquids(engine, minVisX, maxVisX)

            // Enemy drones & bosses
            drawEnemies(engine)

            // Time Clones (translucent cyan echoes)
            for (c in engine.clones) {
                drawAvatar(c.x, c.y, c.aimAngle, engine.visualTime, 0xFF60E8FF, 0x882CE6FF, 0x66163547, alpha = 0.52f)
            }

            // Player supernatural avatar
            val form = engine.playerForm
            drawAvatar(
                engine.player.x,
                engine.player.y,
                engine.player.aimAngle,
                engine.visualTime,
                form.primaryHex,
                form.auraHex,
                form.cloakHex,
                alpha = 1f,
                castAnim = engine.player.castAnim,
            )

            // Telekinesis tether arcs
            if (engine.grabActive) {
                for (id in engine.grabbedIds) {
                    val b = engine.blocks.firstOrNull { it.id == id } ?: continue
                    drawLine(
                        color = Color(0x999E5BFF),
                        start = Offset(engine.player.x, engine.player.y - 14f),
                        end = Offset(b.x, b.y),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(Color(0x55C56CFF), radius = max(b.w, b.h) * 0.65f, center = Offset(b.x, b.y), style = Stroke(2.2f))
                }
            }

            // Continuous beam (Energy Beam / Laser Rifle)
            if (engine.beamActive) {
                val bx1 = engine.player.x
                val by1 = engine.player.y - 12f
                val bx2 = engine.beamEndX
                val by2 = engine.beamEndY
                val bc = Color(engine.beamColorHex)
                drawLine(bc.copy(alpha = 0.28f), Offset(bx1, by1), Offset(bx2, by2), strokeWidth = 28f, cap = StrokeCap.Round)
                drawLine(bc.copy(alpha = 0.72f), Offset(bx1, by1), Offset(bx2, by2), strokeWidth = 11f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(bx1, by1), Offset(bx2, by2), strokeWidth = 4f, cap = StrokeCap.Round)
                drawCircle(bc.copy(alpha = 0.5f), radius = 26f + sin(engine.visualTime * 30f) * 6f, center = Offset(bx2, by2))
                drawCircle(Color.White, radius = 10f, center = Offset(bx2, by2))
            }

            // Flash beams (Rail Sniper)
            for (bf in engine.beams) {
                val t = (bf.life / bf.maxLife).coerceIn(0f, 1f)
                drawLine(Color(bf.colorHex).copy(alpha = t * 0.55f), Offset(bf.x1, bf.y1), Offset(bf.x2, bf.y2), strokeWidth = bf.width * 3f * t, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = t), Offset(bf.x1, bf.y1), Offset(bf.x2, bf.y2), strokeWidth = bf.width * t, cap = StrokeCap.Round)
            }

            // Projectiles
            drawProjectiles(engine)

            // Foreground singularities & tornadoes
            drawForceFieldsOver(engine)

            // Lightning arcs
            drawLightning(engine)

            // Pooled particles (debris, glass, sparks, smoke, fire, shockwaves, rain)
            drawParticles(engine, minVisX, maxVisX)

            // Aim reticle in world space
            if (showReticle) {
                val rc = Color(engine.activePower.accentHex)
                val pulse = 1f + sin(engine.visualTime * 8f) * 0.08f
                val r = 20f * pulse
                drawCircle(rc.copy(alpha = 0.75f), r, Offset(aimWorldX, aimWorldY), style = Stroke(2f))
                drawLine(rc, Offset(aimWorldX - r - 6f, aimWorldY), Offset(aimWorldX - r + 5f, aimWorldY), 2f)
                drawLine(rc, Offset(aimWorldX + r - 5f, aimWorldY), Offset(aimWorldX + r + 6f, aimWorldY), 2f)
                drawLine(rc, Offset(aimWorldX, aimWorldY - r - 6f), Offset(aimWorldX, aimWorldY - r + 5f), 2f)
                drawLine(rc, Offset(aimWorldX, aimWorldY + r - 5f), Offset(aimWorldX, aimWorldY + r + 6f), 2f)
            }
        }

        // 4. Time Manipulation Screen Overlays (Frozen Vignette / Rewind Scanlines / Flash)
        if (engine.timeMode == TimeMode.FROZEN) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x002CE6FF), Color(0x440B2D48), Color(0x66061A2E)),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = max(w, h) * 0.7f,
                )
            )
            // Subtle chrono clock ring
            val cr = min(w, h) * 0.36f
            drawCircle(Color(0x332CE6FF), cr, Offset(w * 0.5f, h * 0.5f), style = Stroke(2f))
            for (i in 0 until 12) {
                val a = (i * 30.0 * PI / 180.0).toFloat()
                drawLine(
                    Color(0x442CE6FF),
                    Offset(w * 0.5f + cos(a) * (cr - 10f), h * 0.5f + sin(a) * (cr - 10f)),
                    Offset(w * 0.5f + cos(a) * (cr + 8f), h * 0.5f + sin(a) * (cr + 8f)),
                    strokeWidth = 2f,
                )
            }
        } else if (engine.timeMode == TimeMode.REVERSE || engine.activePower == PowerId.TIME_REVERSE) {
            drawRect(Color(0x16FF4EDB))
            var sy = ((engine.visualTime * 180f) % 24f)
            while (sy < h) {
                drawLine(Color(0x18FFFFFF), Offset(0f, sy), Offset(w, sy), 1.5f)
                sy += 24f
            }
        } else if (engine.timeMode == TimeMode.SLOW) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0x33163D5C)),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = max(w, h) * 0.7f,
                )
            )
        }

        if (engine.flashAlpha > 0.01f) {
            drawRect(Color(engine.flashColorHex).copy(alpha = engine.flashAlpha.coerceIn(0f, 0.55f)))
        }
    }

    private fun DrawScope.drawSky(engine: ApocalypseEngine, w: Float, h: Float) {
        val t = engine.env.timeOfDay
        // Blend between night (0/1), dawn (0.25), noon (0.5), dusk (0.75)
        val daylight = (sin(t * PI * 2.0 - PI / 2.0).toFloat() * 0.5f + 0.5f).coerceIn(0f, 1f)
        val duskFactor = (1f - abs(t - 0.75f) * 6f).coerceIn(0f, 1f) + (1f - abs(t - 0.25f) * 6f).coerceIn(0f, 1f)

        val topColor = lerpColor(Color(0xFF060A14), Color(0xFF1F4C8C), daylight)
        val midColor = lerpColor(
            lerpColor(Color(0xFF101933), Color(0xFF477EB8), daylight),
            Color(0xFF5D2D4D),
            duskFactor.coerceAtMost(0.85f),
        )
        val horizonColor = lerpColor(
            lerpColor(Color(0xFF1A2540), Color(0xFF91C2EA), daylight),
            Color(0xFFFF7A3E),
            duskFactor.coerceAtMost(0.85f),
        )

        drawRect(
            brush = Brush.verticalGradient(listOf(topColor, midColor, horizonColor)),
            size = Size(w, h),
        )

        // Stars at night / twilight
        val starAlpha = ((1f - daylight) * 0.9f).coerceIn(0f, 0.9f)
        if (starAlpha > 0.05f) {
            for (i in 0 until 42) {
                val sx = ((i * 197.3f) % 1f + 1f) % 1f * w
                val sy = ((i * 83.7f) % 0.6f) * h
                val twinkle = 0.6f + 0.4f * sin(engine.visualTime * 2f + i)
                drawCircle(Color.White.copy(alpha = starAlpha * twinkle * 0.8f), radius = if (i % 5 == 0) 2.2f else 1.3f, center = Offset(sx, sy))
            }
        }

        // Sun / Moon orb
        val orbX = w * (0.15f + t * 0.7f)
        val orbY = h * (0.52f - sin(t * PI).toFloat() * 0.36f)
        if (daylight > 0.25f) {
            drawCircle(Color(0x33FFD166), 62f, Offset(orbX, orbY))
            drawCircle(Color(0xFFFFE6A3), 26f, Offset(orbX, orbY))
        } else {
            drawCircle(Color(0x289BE7FF), 52f, Offset(orbX, orbY))
            drawCircle(Color(0xFFE6F6FF), 22f, Offset(orbX, orbY))
        }

        // Atmospheric storm darkness
        if (engine.env.weather == WeatherType.STORM) {
            drawRect(Color(0x440A0D18), size = Size(w, h))
        }
    }

    private fun DrawScope.drawParallaxBackdrop(engine: ApocalypseEngine, w: Float, h: Float) {
        val scrollSlow = engine.camX * 0.14f
        val scrollMid = engine.camX * 0.28f
        val baseLine = h * 0.76f

        // Far mountains
        val mPath = Path()
        mPath.moveTo(0f, h)
        val step = 120f
        var x = -step
        while (x <= w + step) {
            val wx = x + scrollSlow
            val mh = sin(wx * 0.0045f) * 65f + cos(wx * 0.011f) * 32f
            mPath.lineTo(x, baseLine - 90f - abs(mh))
            x += step
        }
        mPath.lineTo(w, h)
        mPath.close()
        drawPath(mPath, Color(0x44141F36))

        // Distant silhouetted city skyline
        val bWidth = 54f
        val count = (w / bWidth).toInt() + 4
        val startIdx = (scrollMid / bWidth).toInt() - 1
        for (i in startIdx until startIdx + count) {
            val sx = i * bWidth - scrollMid
            val hash = abs(sin(i * 12.9898f) * 43758.5453f) % 1f
            val bh = 60f + hash * 150f
            drawRect(Color(0x550C1222), Offset(sx, baseLine - bh + 28f), Size(bWidth - 5f, bh + h * 0.3f))
            // Tiny lit windows
            if (hash > 0.35f) {
                var wy = baseLine - bh + 44f
                while (wy < baseLine) {
                    drawRect(Color(0x33FFD166), Offset(sx + 8f, wy), Size(6f, 4f))
                    drawRect(Color(0x339BE7FF), Offset(sx + 24f, wy), Size(6f, 4f))
                    wy += 16f
                }
            }
        }
    }

    private fun DrawScope.drawRiver(engine: ApocalypseEngine) {
        val top = WorldBuilder.WATER_LEVEL_Y
        val rx = engine.riverStartX
        val rw = engine.riverEndX - engine.riverStartX
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xBB1982C4), Color(0xEE0D3B66)),
                startY = top, endY = top + 160f,
            ),
            topLeft = Offset(rx, top),
            size = Size(rw, 200f),
        )
        // Animated wave sheen
        val p = Path()
        p.moveTo(rx, top)
        var wx = rx
        while (wx <= engine.riverEndX) {
            p.lineTo(wx, top + sin(wx * 0.04f + engine.visualTime * 3.5f) * 3.5f)
            wx += 24f
        }
        drawPath(p, Color(0xAA8FE3FF), style = Stroke(3f))
    }

    private fun DrawScope.drawTerrain(engine: ApocalypseEngine, minVisX: Float, maxVisX: Float) {
        val segW = WorldBuilder.SEGMENT_WIDTH
        val startI = (minVisX / segW).toInt().coerceIn(0, WorldBuilder.TERRAIN_SEGMENTS - 1)
        val endI = (maxVisX / segW).toInt().coerceIn(1, WorldBuilder.TERRAIN_SEGMENTS)

        val path = Path()
        path.moveTo(startI * segW, 1300f)
        for (i in startI..endI) {
            path.lineTo(i * segW, engine.terrain[i])
        }
        path.lineTo(endI * segW, 1300f)
        path.close()

        drawPath(
            path,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF3E352C), Color(0xFF28231E), Color(0xFF14151A)),
                startY = 660f, endY = 1120f,
            ),
        )

        // Surface crust & blast scorch marks
        for (i in startI until endI) {
            val x1 = i * segW
            val y1 = engine.terrain[i]
            val x2 = (i + 1) * segW
            val y2 = engine.terrain[i + 1]
            val sc = engine.scorch[i]
            val col = lerpColor(Color(0xFF476953), Color(0xFF1A1614), sc)
            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = 10f, cap = StrokeCap.Round)
            if (sc < 0.25f) {
                drawLine(Color(0x337CE8A5), Offset(x1, y1 - 3f), Offset(x2, y2 - 3f), strokeWidth = 2.5f)
            }
        }
    }

    private fun DrawScope.drawBlocks(engine: ApocalypseEngine, minVisX: Float, maxVisX: Float) {
        for (i in 0 until engine.blocks.size) {
            val b = engine.blocks[i]
            if (b.x + b.w < minVisX || b.x - b.w > maxVisX) continue
            rotate(degrees = Math.toDegrees(b.angle.toDouble()).toFloat(), pivot = Offset(b.x, b.y)) {
                val tl = Offset(b.x - b.w * 0.5f + b.bendOffset, b.y - b.h * 0.5f)
                val sz = Size(b.w, b.h)
                val baseColor = Color(b.material.fillColor)
                val accent = Color(b.material.accentColor)

                when (b.role) {
                    BlockRole.REACTOR -> {
                        drawRoundRect(baseColor, tl, sz, CornerRadius(6f))
                        val glow = 0.55f + 0.45f * sin(engine.visualTime * 6f)
                        drawCircle(Color(0xFF2CE6FF).copy(alpha = glow), radius = min(b.w, b.h) * 0.34f, center = Offset(b.x, b.y))
                        drawCircle(Color.White, radius = min(b.w, b.h) * 0.16f, center = Offset(b.x, b.y))
                        drawRoundRect(accent, tl, sz, CornerRadius(6f), style = Stroke(2.2f))
                    }
                    BlockRole.BARREL -> {
                        drawRoundRect(baseColor, tl, sz, CornerRadius(4f))
                        drawRect(accent, Offset(tl.x, b.y - 3f), Size(b.w, 6f))
                        drawRoundRect(Color(0x66000000), tl, sz, CornerRadius(4f), style = Stroke(1.5f))
                    }
                    BlockRole.WINDOW -> {
                        drawRect(baseColor, tl, sz)
                        // Diagonal specular window reflection
                        drawLine(Color(0x55FFFFFF), Offset(tl.x + 3f, tl.y + b.h * 0.65f), Offset(tl.x + b.w * 0.65f, tl.y + 3f), strokeWidth = 2.5f)
                        drawRect(accent.copy(alpha = 0.45f), tl, sz, style = Stroke(1.2f))
                    }
                    BlockRole.FOLIAGE -> {
                        drawRoundRect(Color(0xFF2F6F4E), tl, sz, CornerRadius(12f))
                        drawRoundRect(Color(0xFF459A6E), Offset(tl.x + 4f, tl.y + 3f), Size(b.w - 8f, b.h * 0.45f), CornerRadius(8f))
                    }
                    BlockRole.VEHICLE_WHEEL -> {
                        drawCircle(Color(0xFF1F242D), min(b.w, b.h) * 0.5f, Offset(b.x, b.y))
                        drawCircle(Color(0xFF6B7380), min(b.w, b.h) * 0.24f, Offset(b.x, b.y))
                    }
                    BlockRole.PIPE -> {
                        drawRoundRect(baseColor, tl, sz, CornerRadius(4f))
                        drawRect(Color(0x998CE4FF), Offset(tl.x + b.w * 0.25f, tl.y), Size(b.w * 0.2f, b.h))
                        drawRoundRect(Color(0x55000000), tl, sz, CornerRadius(4f), style = Stroke(1.4f))
                    }
                    else -> {
                        drawRect(baseColor, tl, sz)
                        drawRect(accent.copy(alpha = 0.28f), tl, Size(b.w, 4f.coerceAtMost(b.h * 0.3f)))
                        drawRect(Color(0x44000000), tl, sz, style = Stroke(1.3f))
                    }
                }

                // Dynamic cracks & damage darkening
                val dmg = b.damageRatio
                if (dmg > 0.22f) {
                    val crackCol = Color(b.material.fractureColor)
                    drawLine(crackCol, Offset(tl.x + b.w * 0.2f, tl.y), Offset(b.x, b.y), strokeWidth = 1.6f)
                    if (dmg > 0.5f) {
                        drawLine(crackCol, Offset(b.x, b.y), Offset(tl.x + b.w * 0.85f, tl.y + b.h), strokeWidth = 1.8f)
                        drawLine(crackCol, Offset(b.x, b.y), Offset(tl.x + b.w * 0.1f, tl.y + b.h * 0.8f), strokeWidth = 1.4f)
                    }
                }

                // Frozen crystal sheen
                if (b.isFrozen) {
                    drawRect(Color(0x66B8F2FF), tl, sz)
                    drawRect(Color(0xCCFFFFFF), tl, sz, style = Stroke(2f))
                }

                // Active fire glow
                if (b.isOnFire) {
                    val fh = 14f + sin(engine.visualTime * 18f + b.id) * 5f
                    drawCircle(Color(0x88FF6D26), max(b.w, b.h) * 0.52f, Offset(b.x, b.y - fh * 0.2f))
                    drawCircle(Color(0xCCFFD145), min(b.w, b.h) * 0.32f, Offset(b.x, b.y - b.h * 0.35f))
                }

                // Electrified halo
                if (b.electricCharge > 0.05f) {
                    drawRect(Color(0xFF6DF4FF).copy(alpha = (b.electricCharge * 0.55f).coerceAtMost(0.8f)), tl, sz, style = Stroke(2.4f))
                }
            }
        }
    }

    private fun DrawScope.drawForceFieldsUnder(engine: ApocalypseEngine) {
        for (f in engine.fields) {
            when (f.kind) {
                FieldKind.TIME_BUBBLE -> {
                    drawCircle(Color(0x2838E8C6), f.radius, Offset(f.x, f.y))
                    drawCircle(Color(0xAA38E8C6), f.radius, Offset(f.x, f.y), style = Stroke(3.5f))
                    drawCircle(Color(0x55FFFFFF), f.radius * (0.65f + 0.15f * sin(f.phase)), Offset(f.x, f.y), style = Stroke(1.5f))
                }
                FieldKind.GRAVITY_WELL -> {
                    drawCircle(Color(0x225C8DFF), f.radius, Offset(f.x, f.y))
                    val rIn = f.radius * (1f - ((f.phase * 0.3f) % 1f))
                    drawCircle(Color(0x665C8DFF), rIn, Offset(f.x, f.y), style = Stroke(2.5f))
                }
                FieldKind.ANTI_GRAVITY -> {
                    drawCircle(Color(0x1E61FFE0), f.radius, Offset(f.x, f.y))
                    drawCircle(Color(0x6661FFE0), f.radius, Offset(f.x, f.y), style = Stroke(2f))
                }
                FieldKind.FIRESTORM -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0x77FF6D26), Color(0x22FF3B2F), Color.Transparent), Offset(f.x, f.y), f.radius),
                        radius = f.radius, center = Offset(f.x, f.y),
                    )
                }
                else -> {}
            }
        }
    }

    private fun DrawScope.drawForceFieldsOver(engine: ApocalypseEngine) {
        for (f in engine.fields) {
            when (f.kind) {
                FieldKind.BLACK_HOLE -> {
                    val pulse = 1f + sin(f.phase * 2.5f) * 0.06f
                    // Accretion disk glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF05020A), Color(0xEE18082E), Color(0xAA9E5BFF), Color(0x55FF8E3C), Color.Transparent),
                            center = Offset(f.x, f.y), radius = f.radius * 0.65f,
                        ),
                        radius = f.radius * 0.65f,
                        center = Offset(f.x, f.y),
                    )
                    // Tilted glowing ring
                    rotate(degrees = Math.toDegrees(f.phase.toDouble()).toFloat() * 0.8f, pivot = Offset(f.x, f.y)) {
                        drawOval(
                            Color(0xCCFFAE52),
                            topLeft = Offset(f.x - 68f * pulse, f.y - 22f * pulse),
                            size = Size(136f * pulse, 44f * pulse),
                            style = Stroke(4.5f),
                        )
                    }
                    // Event horizon core
                    drawCircle(Color.Black, 34f * pulse, Offset(f.x, f.y))
                    drawCircle(Color(0xFFEBD4FF), 36f * pulse, Offset(f.x, f.y), style = Stroke(2.2f))
                }
                FieldKind.TORNADO -> {
                    for (layer in 0 until 8) {
                        val frac = layer / 7f
                        val y = f.y + f.radius * 0.65f - frac * f.radius * 1.45f
                        val rx = 18f + frac * 68f
                        val sway = sin(f.phase * 1.8f + layer * 0.9f) * (10f + frac * 18f)
                        drawOval(
                            Color(0x6692F5C7),
                            topLeft = Offset(f.x + sway - rx, y - 9f),
                            size = Size(rx * 2f, 18f),
                            style = Stroke(4f),
                        )
                    }
                }
                FieldKind.TEMPORAL_BOMB -> {
                    val blink = 0.5f + 0.5f * sin(engine.visualTime * 16f)
                    drawCircle(Color(0x55FF7A26).copy(alpha = blink), 30f, Offset(f.x, f.y))
                    drawCircle(Color(0xFFFFE14D), 16f, Offset(f.x, f.y))
                    drawCircle(Color(0xFF2CE6FF), 38f, Offset(f.x, f.y), style = Stroke(2.5f))
                }
                else -> {}
            }
        }
    }

    private fun DrawScope.drawProjectiles(engine: ApocalypseEngine) {
        for (p in engine.projectiles) {
            val c = Color(p.colorHex)
            when (p.kind) {
                ProjectileKind.FIREBALL, ProjectileKind.PLASMA -> {
                    drawCircle(c.copy(alpha = 0.38f), p.radius * 2.1f, Offset(p.x, p.y))
                    drawCircle(c, p.radius, Offset(p.x, p.y))
                    drawCircle(Color.White, p.radius * 0.45f, Offset(p.x, p.y))
                }
                ProjectileKind.ROCKET -> {
                    val deg = Math.toDegrees(atan2(p.vy, p.vx).toDouble()).toFloat()
                    rotate(deg, Offset(p.x, p.y)) {
                        drawRoundRect(Color(0xFFE2E8F0), Offset(p.x - 12f, p.y - 4f), Size(24f, 8f), CornerRadius(3f))
                        drawCircle(Color(0xFFFF595E), 4.5f, Offset(p.x + 12f, p.y))
                    }
                }
                else -> {
                    drawCircle(c, p.radius, Offset(p.x, p.y))
                    if (p.temporalFrozen) {
                        drawCircle(Color(0xAA2CE6FF), p.radius + 5f, Offset(p.x, p.y), style = Stroke(1.8f))
                    }
                }
            }
        }
    }

    private fun DrawScope.drawLiquids(engine: ApocalypseEngine, minVisX: Float, maxVisX: Float) {
        for (l in engine.liquids) {
            if (!l.active || l.x < minVisX || l.x > maxVisX) continue
            drawCircle(if (l.electrified) Color(0xFF8CF6FF) else Color(0xAA38BDF8), radius = 4.2f, center = Offset(l.x, l.y))
        }
    }

    private fun DrawScope.drawEnemies(engine: ApocalypseEngine) {
        for (e in engine.enemies) {
            val baseCol = if (e.isFrozen) Color(0xFF9BE7FF) else if (e.isBoss) Color(0xFFFF3B5C) else Color(0xFFFF6B4A)
            drawCircle(baseCol.copy(alpha = 0.25f), e.radius * 1.4f, Offset(e.x, e.y))
            drawCircle(Color(0xFF1A2233), e.radius, Offset(e.x, e.y))
            drawCircle(baseCol, e.radius, Offset(e.x, e.y), style = Stroke(3f))
            drawCircle(baseCol, e.radius * 0.42f, Offset(e.x, e.y))
            // HP bar
            val bw = e.radius * 2f
            val hpFrac = (e.hp / e.maxHp).coerceIn(0f, 1f)
            drawRect(Color(0xAA000000), Offset(e.x - bw * 0.5f, e.y - e.radius - 12f), Size(bw, 5f))
            drawRect(baseCol, Offset(e.x - bw * 0.5f, e.y - e.radius - 12f), Size(bw * hpFrac, 5f))
        }
    }

    private fun DrawScope.drawAvatar(
        x: Float, y: Float, aimAngle: Float, visualTime: Float,
        primaryHex: Long, auraHex: Long, cloakHex: Long,
        alpha: Float = 1f, castAnim: Float = 0f,
    ) {
        val hover = sin(visualTime * 4.5f) * 5f
        val py = y + hover
        val pri = Color(primaryHex).copy(alpha = alpha)
        val aura = Color(auraHex).copy(alpha = alpha * (0.28f + castAnim * 0.35f))
        val cloak = Color(cloakHex).copy(alpha = alpha)

        // Supernatural aura halo
        drawCircle(aura, radius = 38f + castAnim * 18f, center = Offset(x, py - 10f))

        // Flowing cape
        val sway = sin(visualTime * 5f) * 10f
        val cape = Path().apply {
            moveTo(x - 6f, py - 14f)
            lineTo(x + 6f, py - 14f)
            lineTo(x + 14f + sway, py + 22f)
            lineTo(x - 16f + sway * 0.8f, py + 24f)
            close()
        }
        drawPath(cape, cloak)

        // Body armor
        drawRoundRect(Color(0xFF0E1420).copy(alpha = alpha), Offset(x - 9f, py - 16f), Size(18f, 30f), CornerRadius(6f))
        drawRoundRect(pri, Offset(x - 9f, py - 16f), Size(18f, 30f), CornerRadius(6f), style = Stroke(2f))
        // Chest core
        drawCircle(pri, 4.5f, Offset(x, py - 4f))

        // Head & glowing visor
        drawCircle(Color(0xFF141C2B).copy(alpha = alpha), 10f, Offset(x, py - 27f))
        drawCircle(pri, 10f, Offset(x, py - 27f), style = Stroke(1.8f))
        drawLine(Color.White.copy(alpha = alpha), Offset(x - 5f, py - 27f), Offset(x + 6f, py - 27f), 3f, cap = StrokeCap.Round)

        // Orbiting arcane energy orb
        val ox = x + cos(visualTime * 3.8f) * 28f
        val oy = py - 14f + sin(visualTime * 3.8f) * 12f
        drawCircle(pri.copy(alpha = alpha * 0.45f), 8f, Offset(ox, oy))
        drawCircle(Color.White.copy(alpha = alpha), 3.5f, Offset(ox, oy))

        // Aim casting arm & glowing palm
        val hx = x + cos(aimAngle) * 22f
        val hy = py - 10f + sin(aimAngle) * 22f
        drawLine(pri, Offset(x, py - 10f), Offset(hx, hy), 4f, cap = StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = alpha), 4f + castAnim * 5f, Offset(hx, hy))
    }

    private fun DrawScope.drawLightning(engine: ApocalypseEngine) {
        for (arc in engine.lightningArcs) {
            val alpha = (arc.life / arc.maxLife).coerceIn(0f, 1f)
            val col = Color(arc.colorHex)
            for (i in 0 until arc.points.size - 2 step 2) {
                val p1 = Offset(arc.points[i], arc.points[i + 1])
                val p2 = Offset(arc.points[i + 2], arc.points[i + 3])
                drawLine(col.copy(alpha = alpha * 0.45f), p1, p2, strokeWidth = arc.thickness * 3f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = alpha), p1, p2, strokeWidth = arc.thickness * 0.9f, cap = StrokeCap.Round)
            }
        }
    }

    private fun DrawScope.drawParticles(engine: ApocalypseEngine, minVisX: Float, maxVisX: Float) {
        for (p in engine.particles) {
            if (!p.active || p.x < minVisX - 60f || p.x > maxVisX + 60f) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val col = Color(p.colorHex).copy(alpha = Color(p.colorHex).alpha * t)
            when (p.kind) {
                ParticleKind.SHOCKWAVE -> {
                    val r = p.size * (1f - t * 0.85f)
                    drawCircle(col, r, Offset(p.x, p.y), style = Stroke(width = (10f * t).coerceAtLeast(1.5f)))
                }
                ParticleKind.DEBRIS, ParticleKind.GLASS -> {
                    rotate(Math.toDegrees(p.angle.toDouble()).toFloat(), Offset(p.x, p.y)) {
                        drawRect(col, Offset(p.x - p.size * 0.5f, p.y - p.size * 0.35f), Size(p.size, p.size * 0.7f))
                    }
                }
                ParticleKind.RAIN -> {
                    drawLine(col, Offset(p.x, p.y), Offset(p.x - p.vx * 0.025f, p.y - p.vy * 0.025f), strokeWidth = 1.6f)
                }
                else -> {
                    drawCircle(col, radius = (p.size * (if (p.kind == ParticleKind.SMOKE) 1.6f - t * 0.6f else t.coerceAtLeast(0.35f))).coerceAtLeast(1f), center = Offset(p.x, p.y))
                }
            }
        }
    }

    private fun lerpColor(a: Color, b: Color, t: Float): Color {
        val c = t.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * c,
            green = a.green + (b.green - a.green) * c,
            blue = a.blue + (b.blue - a.blue) * c,
            alpha = a.alpha + (b.alpha - a.alpha) * c,
        )
    }
}
