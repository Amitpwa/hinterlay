package com.hinterlay.app.studio

import com.hinterlay.app.editor.FontChoice

/**
 * Ready-made designs to start from. Each one is built from ordinary shapes and text, so every part can be
 * moved, recoloured, retyped or deleted like anything the user draws.
 */
object Starters {

    enum class Kind(val label: String) {
        Quote("Quote card"), Price("Price tag"), Badge("Logo badge"),
        LowerThird("Lower third"), Invite("Event invite"), Business("Business card"),
    }

    /** A new frame with id [firstId]; its shapes take the ids after it. Returns the frame and the next free id. */
    fun build(kind: Kind, firstId: Long): Pair<Frame, Long> {
        val b = Builder(firstId + 1)
        val frame = when (kind) {
            Kind.Quote -> quote(firstId, b)
            Kind.Price -> price(firstId, b)
            Kind.Badge -> badge(firstId, b)
            Kind.LowerThird -> lowerThird(firstId, b)
            Kind.Invite -> invite(firstId, b)
            Kind.Business -> business(firstId, b)
        }
        return frame to b.next
    }

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val INK = 0xFF111111.toInt()

    private class Builder(var next: Long) {
        fun rect(name: String, x: Float, y: Float, w: Float, h: Float, fill: Fill?, radius: Float = 0f, stroke: Stroke? = null, effects: List<Effect> = emptyList(), opacity: Float = 1f) =
            Node(next++, NodeKind.Rect, name, x, y, w, h, radii = List(4) { radius }, fills = listOfNotNull(fill), stroke = stroke, effects = effects, opacity = opacity)

        fun circle(name: String, cx: Float, cy: Float, d: Float, fill: Fill?, stroke: Stroke? = null, effects: List<Effect> = emptyList()) =
            Node(next++, NodeKind.Ellipse, name, cx - d / 2, cy - d / 2, d, d, fills = listOfNotNull(fill), stroke = stroke, effects = effects)

        fun star(name: String, cx: Float, cy: Float, d: Float, color: Int) =
            Node(next++, NodeKind.Star, name, cx - d / 2, cy - d / 2, d, d, sides = 5, fills = listOf(Fill(color = color)))

        /** Text centred on ([cx], [cy]), or with its left edge at [cx] when [left]. */
        fun text(
            name: String, words: String, cx: Float, cy: Float, size: Float, color: Int, font: FontChoice = FontChoice.SANS,
            weight: Int = 700, spacing: Float = 0f, lineHeight: Float = 1.1f, left: Boolean = false,
        ): Node {
            val n = Node(next++, NodeKind.Text, name, 0f, 0f, 10f, 10f, text = words, font = font, fontSize = size, weight = weight,
                align = if (left) TextAlign.Left else TextAlign.Center, spacing = spacing, lineHeight = lineHeight, fills = listOf(Fill(color = color)))
            val (w, h) = StudioRender.measureText(n)
            return n.copy(x = if (left) cx else cx - w / 2, y = cy - h / 2, w = w, h = h)
        }
    }

    private fun softShadow(alpha: Int = 0x40, dy: Float = 18f, radius: Float = 40f) = Effect(EffectKind.Shadow, color = alpha shl 24, dy = dy, radius = radius)

    private fun quote(id: Long, b: Builder): Frame {
        val w = 1080f; val h = 1350f
        return Frame(id, "Quote card", 1080, 1350, background = Fill(FillKind.Linear, color = 0xFF16161A.toInt(), color2 = 0xFF3A3A44.toInt(), angle = 90f), nodes = listOf(
            b.text("Quote mark", "\u201C", w / 2, 360f, 420f, 0x40FFFFFF, FontChoice.ABRIL),
            b.text("Quote", "Make it simple,\nbut significant.", w / 2, h / 2, 96f, WHITE, FontChoice.ABRIL, lineHeight = 1.15f),
            b.rect("Rule", w / 2 - 60f, h / 2 + 190f, 120f, 6f, Fill(color = WHITE), radius = 3f),
            b.text("Author", "Your name", w / 2, h / 2 + 260f, 42f, 0xB3FFFFFF.toInt(), weight = 400, spacing = 0.12f),
        ))
    }

    private fun price(id: Long, b: Builder): Frame {
        val w = 1080f
        val cw = 760f; val ch = 840f; val x = (w - cw) / 2; val y = 150f
        return Frame(id, "Price tag", 1080, 1080, background = Fill(color = 0xFFF3F1EC.toInt()), nodes = listOf(
            b.rect("Tag", x, y, cw, ch, Fill(color = INK), radius = 56f, effects = listOf(softShadow())),
            b.circle("Hole", w / 2, y + 90f, 64f, Fill(color = 0xFFF3F1EC.toInt())),
            b.text("Sale", "SALE", w / 2, y + 260f, 170f, WHITE, FontChoice.BEBAS, spacing = 0.08f),
            b.text("Offer", "50% OFF", w / 2, y + 480f, 210f, 0xFFFFD54F.toInt(), FontChoice.ANTON),
            b.rect("Rule", w / 2 - 90f, y + 630f, 180f, 6f, Fill(color = 0x66FFFFFF), radius = 3f),
            b.text("Note", "This weekend only", w / 2, y + 710f, 46f, 0xCCFFFFFF.toInt(), weight = 400),
        ))
    }

    private fun badge(id: Long, b: Builder): Frame {
        val c = 256f
        return Frame(id, "Logo badge", 512, 512, background = null, nodes = listOf(
            b.circle("Badge", c, c, 480f, Fill(FillKind.Radial, color = 0xFF2A2A2E.toInt(), color2 = INK), effects = listOf(softShadow(0x33, 10f, 24f))),
            b.circle("Ring", c, c, 420f, null, stroke = Stroke(color = WHITE, width = 5f)),
            b.star("Star", c, 128f, 56f, WHITE),
            b.text("Name", "BRAND", c, c + 6f, 118f, WHITE, FontChoice.BEBAS, spacing = 0.1f),
            b.text("Since", "EST. 2027", c, c + 104f, 30f, 0xCCFFFFFF.toInt(), spacing = 0.3f),
        ))
    }

    private fun lowerThird(id: Long, b: Builder): Frame {
        return Frame(id, "Lower third", 1920, 360, background = null, nodes = listOf(
            b.rect("Bar", 80f, 110f, 900f, 190f, Fill(color = 0xE6111111.toInt()), radius = 20f, effects = listOf(softShadow(0x30, 8f, 24f))),
            b.rect("Accent", 80f, 110f, 14f, 190f, Fill(color = 0xFFFFD54F.toInt()), radius = 7f),
            b.text("Name", "Your Name", 140f, 178f, 72f, WHITE, left = true),
            b.text("Title", "Title · Company", 140f, 250f, 40f, 0xBFFFFFFF.toInt(), weight = 400, left = true),
        ))
    }

    private fun invite(id: Long, b: Builder): Frame {
        val w = 1080f
        return Frame(id, "Event invite", 1080, 1920, background = Fill(FillKind.Linear, color = 0xFF101014.toInt(), color2 = 0xFF24242C.toInt(), angle = 90f), nodes = listOf(
            // Soft colour blobs behind the glass, so its blur has something to show.
            b.circle("Glow 1", 300f, 620f, 620f, Fill(FillKind.Radial, color = 0xFFFF7043.toInt(), color2 = 0x00FF7043)),
            b.circle("Glow 2", 800f, 1200f, 700f, Fill(FillKind.Radial, color = 0xFF42A5F5.toInt(), color2 = 0x0042A5F5)),
            b.rect("Glass", 110f, 460f, w - 220f, 1000f, Fill(color = 0x1FFFFFFF), radius = 56f,
                stroke = Stroke(color = 0x4DFFFFFF, width = 2f, align = StrokeAlign.Inside),
                effects = listOf(Effect(EffectKind.BackgroundBlur, radius = 48f), softShadow(0x40, 24f, 60f))),
            b.text("Kicker", "YOU'RE INVITED", w / 2, 620f, 40f, 0xCCFFFFFF.toInt(), spacing = 0.3f),
            b.text("Event", "Summer\nParty", w / 2, 860f, 170f, WHITE, FontChoice.ABRIL),
            b.rect("Rule", w / 2 - 70f, 1080f, 140f, 5f, Fill(color = 0x99FFFFFF.toInt()), radius = 3f),
            b.text("When", "Sat 12 July · 7 PM", w / 2, 1180f, 52f, WHITE),
            b.text("Where", "Rooftop, City Centre", w / 2, 1270f, 42f, 0xCCFFFFFF.toInt(), weight = 400),
        ))
    }

    private fun business(id: Long, b: Builder): Frame {
        return Frame(id, "Business card", 1050, 600, background = Fill(color = WHITE), nodes = listOf(
            b.rect("Panel", 0f, 0f, 360f, 600f, Fill(FillKind.Linear, color = INK, color2 = 0xFF2E2E34.toInt(), angle = 90f)),
            b.circle("Logo", 180f, 300f, 180f, Fill(color = WHITE)),
            b.text("Initial", "A", 180f, 300f, 110f, INK, FontChoice.ABRIL),
            b.text("Name", "Your Name", 430f, 200f, 64f, INK, left = true),
            b.text("Role", "Designer", 430f, 262f, 34f, 0xFF666666.toInt(), weight = 400, left = true),
            b.rect("Rule", 430f, 318f, 80f, 5f, Fill(color = INK), radius = 3f),
            b.text("Contact", "hello@yourname.com\n+00 000 000 000", 430f, 420f, 32f, 0xFF333333.toInt(), weight = 400, lineHeight = 1.45f, left = true),
        ))
    }
}
