package com.hinterlay.app.studio

import com.hinterlay.app.editor.FontChoice
import org.json.JSONArray
import org.json.JSONObject

/*
 * Studio: a small vector design board. A document holds named frames; every frame is one Design that can be
 * used in a video or a photo, or exported. Everything is plain immutable data, so undo is a list of old
 * documents and saving is one JSON file (see StudioStore).
 *
 * Coordinates are frame pixels (0,0 = the frame's top-left). Group and boolean children keep their own frame
 * coordinates too, so moving a group moves its children and nothing needs a nested transform.
 */

enum class NodeKind { Rect, Ellipse, Line, Polygon, Star, Text, Group, Boolean }

/** Boolean groups, in the words the app shows first (Figma's names second). */
enum class BoolOp(val label: String, val figma: String) {
    Union("Join", "Union"),
    Subtract("Cut out", "Subtract"),
    Intersect("Keep the overlap", "Intersect"),
    Exclude("Cut the overlap", "Exclude"),
}

enum class FillKind { Solid, Linear, Radial, Image }

data class Fill(
    val kind: FillKind = FillKind.Solid,
    val color: Int = 0xFF111111.toInt(),
    val color2: Int = 0xFF888888.toInt(),   // gradient end
    val angle: Float = 90f,                  // linear gradient direction, degrees (90 = top to bottom)
    val opacity: Float = 1f,
    val image: String? = null,               // image fill: a PNG/JPG in filesDir/studio/media
    val visible: Boolean = true,
)

enum class StrokeAlign { Inside, Center, Outside }

data class Stroke(
    val color: Int = 0xFF111111.toInt(),
    val width: Float = 4f,
    val align: StrokeAlign = StrokeAlign.Center,
    val dash: Float = 0f,                    // 0 = solid line
    val round: Boolean = true,
    val visible: Boolean = true,
)

enum class EffectKind(val label: String) { Shadow("Shadow"), Blur("Blur"), BackgroundBlur("Background blur"), Noise("Noise") }

data class Effect(
    val kind: EffectKind,
    val color: Int = 0x40000000,
    val dx: Float = 0f,
    val dy: Float = 12f,
    val radius: Float = 24f,                 // shadow softness / blur radius, frame px
    val amount: Float = 0.25f,               // noise strength 0..1
    val visible: Boolean = true,
)

enum class TextAlign { Left, Center, Right }

data class Node(
    val id: Long,
    val kind: NodeKind,
    val name: String,
    val x: Float, val y: Float, val w: Float, val h: Float,
    val rotation: Float = 0f,
    /** Corner radius for each corner: top-left, top-right, bottom-right, bottom-left (rectangles). */
    val radii: List<Float> = listOf(0f, 0f, 0f, 0f),
    val sides: Int = 5,                      // polygon sides / star points
    val inner: Float = 0.45f,                // star: inner radius / outer radius
    val arrowEnd: Boolean = false,           // line: arrow-head at the end
    val fills: List<Fill> = listOf(Fill()),
    val stroke: Stroke? = null,
    val effects: List<Effect> = emptyList(),
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val locked: Boolean = false,
    // Text
    val text: String = "",
    val font: FontChoice = FontChoice.entries.first(),
    val fontSize: Float = 96f,
    val weight: Int = 700,
    val align: TextAlign = TextAlign.Center,
    val lineHeight: Float = 1.15f,
    val spacing: Float = 0f,
    // Group / boolean
    val children: List<Node> = emptyList(),
    val op: BoolOp = BoolOp.Union,
) {
    val isContainer get() = kind == NodeKind.Group || kind == NodeKind.Boolean
    val cx get() = x + w / 2f
    val cy get() = y + h / 2f

    /** Moves this node (and everything inside it) by dx, dy. */
    fun moved(dx: Float, dy: Float): Node =
        copy(x = x + dx, y = y + dy, children = children.map { it.moved(dx, dy) })

    /** Scales this node (and its children) around the point (ox, oy). */
    fun scaled(sx: Float, sy: Float, ox: Float, oy: Float): Node {
        val nx = ox + (x - ox) * sx; val ny = oy + (y - oy) * sy
        val k = (kotlin.math.abs(sx) + kotlin.math.abs(sy)) / 2f
        return copy(
            x = nx, y = ny, w = (w * sx).coerceAtLeast(1f), h = (h * sy).coerceAtLeast(1f),
            radii = radii.map { it * minOf(sx, sy) },
            fontSize = if (kind == NodeKind.Text) fontSize * sy else fontSize,
            stroke = stroke?.let { it.copy(width = it.width * k) },
            children = children.map { it.scaled(sx, sy, ox, oy) },
        )
    }

    /** Every node in this subtree, this one first. */
    fun flatten(): List<Node> = listOf(this) + children.flatMap { it.flatten() }
}

/** The frame's size presets, shown when a frame is added or resized. */
enum class FramePreset(val label: String, val w: Int, val h: Int) {
    Portrait("Card 4:5", 1080, 1350),
    Square("Square", 1080, 1080),
    Story("Story 9:16", 1080, 1920),
    Wide("Wide 16:9", 1920, 1080),
    Logo("Logo", 1024, 1024),
    LowerThird("Lower third", 1920, 360),
    Sticker("Sticker", 512, 512),
}

data class Frame(
    val id: Long,
    val name: String,
    val w: Int, val h: Int,
    /** null = see-through (a transparent PNG, a sticker). */
    val background: Fill? = Fill(color = 0xFFFFFFFF.toInt()),
    val nodes: List<Node> = emptyList(),
)

data class StudioDoc(
    val id: String,
    val frames: List<Frame>,
    val nextId: Long,
    val updatedAt: Long = System.currentTimeMillis(),
)

// ---------------------------------------------------------------------------------------------------------
// JSON. Enums are saved by name, so only ever add enum values (older documents must keep loading).

object StudioJson {

    fun write(d: StudioDoc): String = JSONObject()
        .put("v", 1).put("id", d.id).put("nextId", d.nextId).put("updatedAt", d.updatedAt)
        .put("frames", JSONArray(d.frames.map(::frame)))
        .toString()

    fun read(s: String): StudioDoc {
        val o = JSONObject(s)
        val frames = o.getJSONArray("frames").let { a -> (0 until a.length()).map { frame(a.getJSONObject(it)) } }
        return StudioDoc(o.getString("id"), frames, o.optLong("nextId", 1000), o.optLong("updatedAt"))
    }

    private fun frame(f: Frame) = JSONObject()
        .put("id", f.id).put("name", f.name).put("w", f.w).put("h", f.h)
        .put("bg", f.background?.let(::fill) ?: JSONObject.NULL)
        .put("nodes", JSONArray(f.nodes.map(::node)))

    private fun frame(o: JSONObject) = Frame(
        id = o.getLong("id"), name = o.optString("name", "Design"), w = o.getInt("w"), h = o.getInt("h"),
        background = o.optJSONObject("bg")?.let(::fill),
        nodes = o.optJSONArray("nodes")?.let(::nodes).orEmpty(),
    )

    private fun nodes(a: JSONArray) = (0 until a.length()).map { node(a.getJSONObject(it)) }

    private fun node(n: Node): JSONObject = JSONObject()
        .put("id", n.id).put("kind", n.kind.name).put("name", n.name)
        .put("x", n.x.toDouble()).put("y", n.y.toDouble()).put("w", n.w.toDouble()).put("h", n.h.toDouble())
        .put("rot", n.rotation.toDouble()).put("radii", JSONArray(n.radii.map { it.toDouble() }))
        .put("sides", n.sides).put("inner", n.inner.toDouble()).put("arrowEnd", n.arrowEnd)
        .put("fills", JSONArray(n.fills.map(::fill)))
        .put("stroke", n.stroke?.let(::stroke) ?: JSONObject.NULL)
        .put("effects", JSONArray(n.effects.map(::effect)))
        .put("opacity", n.opacity.toDouble()).put("visible", n.visible).put("locked", n.locked)
        .put("text", n.text).put("font", n.font.name).put("fontSize", n.fontSize.toDouble()).put("weight", n.weight)
        .put("align", n.align.name).put("lineHeight", n.lineHeight.toDouble()).put("spacing", n.spacing.toDouble())
        .put("children", JSONArray(n.children.map(::node))).put("op", n.op.name)

    private fun node(o: JSONObject): Node = Node(
        id = o.getLong("id"), kind = enumOr(o.optString("kind"), NodeKind.Rect), name = o.optString("name"),
        x = f(o, "x"), y = f(o, "y"), w = f(o, "w", 1f), h = f(o, "h", 1f), rotation = f(o, "rot"),
        radii = o.optJSONArray("radii")?.let { a -> (0 until 4).map { a.optDouble(it, 0.0).toFloat() } } ?: listOf(0f, 0f, 0f, 0f),
        sides = o.optInt("sides", 5), inner = f(o, "inner", 0.45f), arrowEnd = o.optBoolean("arrowEnd"),
        fills = o.optJSONArray("fills")?.let { a -> (0 until a.length()).map { fill(a.getJSONObject(it)) } }.orEmpty(),
        stroke = o.optJSONObject("stroke")?.let(::stroke),
        effects = o.optJSONArray("effects")?.let { a -> (0 until a.length()).mapNotNull { runCatching { effect(a.getJSONObject(it)) }.getOrNull() } }.orEmpty(),
        opacity = f(o, "opacity", 1f), visible = o.optBoolean("visible", true), locked = o.optBoolean("locked"),
        text = o.optString("text"), font = enumOr(o.optString("font"), FontChoice.entries.first()),
        fontSize = f(o, "fontSize", 96f), weight = o.optInt("weight", 700),
        align = enumOr(o.optString("align"), TextAlign.Center), lineHeight = f(o, "lineHeight", 1.15f), spacing = f(o, "spacing"),
        children = o.optJSONArray("children")?.let(::nodes).orEmpty(), op = enumOr(o.optString("op"), BoolOp.Union),
    )

    private fun fill(f: Fill) = JSONObject()
        .put("kind", f.kind.name).put("color", f.color).put("color2", f.color2).put("angle", f.angle.toDouble())
        .put("opacity", f.opacity.toDouble()).put("image", f.image ?: JSONObject.NULL).put("visible", f.visible)

    private fun fill(o: JSONObject) = Fill(
        kind = enumOr(o.optString("kind"), FillKind.Solid), color = o.optInt("color"), color2 = o.optInt("color2"),
        angle = f(o, "angle", 90f), opacity = f(o, "opacity", 1f),
        image = o.optString("image").takeIf { !o.isNull("image") && it.isNotEmpty() }, visible = o.optBoolean("visible", true),
    )

    private fun stroke(s: Stroke) = JSONObject()
        .put("color", s.color).put("width", s.width.toDouble()).put("align", s.align.name)
        .put("dash", s.dash.toDouble()).put("round", s.round).put("visible", s.visible)

    private fun stroke(o: JSONObject) = Stroke(
        color = o.optInt("color"), width = f(o, "width", 4f), align = enumOr(o.optString("align"), StrokeAlign.Center),
        dash = f(o, "dash"), round = o.optBoolean("round", true), visible = o.optBoolean("visible", true),
    )

    private fun effect(e: Effect) = JSONObject()
        .put("kind", e.kind.name).put("color", e.color).put("dx", e.dx.toDouble()).put("dy", e.dy.toDouble())
        .put("radius", e.radius.toDouble()).put("amount", e.amount.toDouble()).put("visible", e.visible)

    private fun effect(o: JSONObject) = Effect(
        kind = EffectKind.valueOf(o.getString("kind")), color = o.optInt("color"), dx = f(o, "dx"), dy = f(o, "dy"),
        radius = f(o, "radius", 24f), amount = f(o, "amount", 0.25f), visible = o.optBoolean("visible", true),
    )

    private fun f(o: JSONObject, k: String, def: Float = 0f) = o.optDouble(k, def.toDouble()).toFloat()
    private inline fun <reified E : Enum<E>> enumOr(name: String, def: E): E =
        runCatching { enumValueOf<E>(name) }.getOrDefault(def)
}
