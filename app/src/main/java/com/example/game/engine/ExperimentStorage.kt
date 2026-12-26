package com.example.game.engine

import android.content.Context
import com.example.game.model.BlockRole
import com.example.game.model.GameMode
import com.example.game.model.MaterialType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists sandbox experiments locally inside app-internal storage as compact JSON.
 */
object ExperimentStorage {
    private fun slotFile(context: Context, slot: Int): File =
        File(context.filesDir, "apocalypse_slot_$slot.json")

    fun hasSlot(context: Context, slot: Int): Boolean = slotFile(context, slot).exists()

    fun slotSummary(context: Context, slot: Int): String {
        val f = slotFile(context, slot)
        if (!f.exists()) return "Empty"
        return try {
            val j = JSONObject(f.readText())
            "${j.optString("mode", "SANDBOX")} • ${j.optInt("blockCount", 0)} parts"
        } catch (_: Throwable) {
            "Saved"
        }
    }

    fun save(context: Context, slot: Int, engine: ApocalypseEngine): Boolean = try {
        val root = JSONObject()
        root.put("mode", engine.mode.name)
        root.put("blockCount", engine.blocks.size)
        root.put("destroyedCount", engine.destroyedCount)
        root.put("camX", engine.camX.toDouble())
        root.put("camY", engine.camY.toDouble())
        val tArr = JSONArray()
        engine.terrain.forEach { tArr.put(it.toDouble()) }
        root.put("terrain", tArr)
        val bArr = JSONArray()
        engine.blocks.forEach { b ->
            val o = JSONObject()
            o.put("id", b.id)
            o.put("x", b.x.toDouble())
            o.put("y", b.y.toDouble())
            o.put("w", b.w.toDouble())
            o.put("h", b.h.toDouble())
            o.put("a", b.angle.toDouble())
            o.put("m", b.material.ordinal)
            o.put("r", b.role.ordinal)
            o.put("d", b.durability.toDouble())
            o.put("b", b.buildingId)
            o.put("f", b.isFrozen)
            o.put("anc", b.isAnchored)
            bArr.put(o)
        }
        root.put("blocks", bArr)
        slotFile(context, slot).writeText(root.toString())
        true
    } catch (_: Throwable) {
        false
    }

    fun load(context: Context, slot: Int, engine: ApocalypseEngine): Boolean = try {
        val f = slotFile(context, slot)
        if (!f.exists()) return false
        val root = JSONObject(f.readText())
        val modeName = root.optString("mode", GameMode.SANDBOX.name)
        val targetMode = GameMode.entries.firstOrNull { it.name == modeName } ?: GameMode.SANDBOX
        engine.loadMode(targetMode)
        val tArr = root.getJSONArray("terrain")
        for (i in 0 until minOf(tArr.length(), engine.terrain.size)) {
            engine.terrain[i] = tArr.getDouble(i).toFloat()
        }
        engine.blocks.clear()
        val bArr = root.getJSONArray("blocks")
        val mats = MaterialType.entries
        val roles = BlockRole.entries
        for (i in 0 until bArr.length()) {
            val o = bArr.getJSONObject(i)
            val b = Block(
                id = o.getInt("id"),
                x = o.getDouble("x").toFloat(),
                y = o.getDouble("y").toFloat(),
                w = o.getDouble("w").toFloat(),
                h = o.getDouble("h").toFloat(),
                material = mats[o.getInt("m").coerceIn(0, mats.lastIndex)],
                role = roles[o.getInt("r").coerceIn(0, roles.lastIndex)],
                buildingId = o.getInt("b"),
                angle = o.getDouble("a").toFloat(),
                durability = o.getDouble("d").toFloat(),
                isFrozen = o.optBoolean("f", false),
                isAnchored = o.optBoolean("anc", false),
                isSleeping = true,
            )
            engine.addBlockDirect(b)
        }
        engine.destroyedCount = root.optInt("destroyedCount", 0)
        engine.camX = root.optDouble("camX", engine.camX.toDouble()).toFloat()
        engine.camY = root.optDouble("camY", engine.camY.toDouble()).toFloat()
        engine.captureSnapshot()
        true
    } catch (_: Throwable) {
        false
    }
}
