package com.hinterlay.app.cloud

import android.graphics.Color
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.hinterlay.app.editor.FontChoice
import com.hinterlay.app.editor.TextCase
import com.hinterlay.app.editor.TextLayer
import com.hinterlay.app.editor.TextMaterial
import com.hinterlay.app.render.FrameParams
import com.hinterlay.app.render.FrameStyle
import com.hinterlay.app.render.FxParams
import com.hinterlay.app.render.Look
import com.hinterlay.app.render.PhotoAdjust
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which drawn scene a template card shows (see ui/screens/TemplateArt.kt). */
enum class Art { DUSK, OCEAN, DESERT, FOREST, SNOW, NEON, CITY, SUNRISE }

/**
 * A ready-made style the user can try on their own photo: the text and how it looks, where it sits (including perspective),
 * and optionally a look and a few photo tools. Every field after [behindSubject] is optional.
 */
data class Preset(
    val text: String,
    val font: FontChoice = FontChoice.SANS,
    val color: Int = Color.WHITE,
    val bubble: Boolean = false,
    val textCase: TextCase = TextCase.AS_TYPED,
    val behindSubject: Boolean = true,
    val material: TextMaterial = TextMaterial.NONE,
    /** Corner offsets TL, TR, BR, BL as (dx, dy) in box widths / heights, or null for flat text. */
    val perspective: List<Float>? = null,
    val rotation: Float = 0f,
    val y: Float = 0.33f,
    val sizeRel: Float = 0.24f,
    val letterSpacing: Float = 0f,
    val strokeWidth: Float = 0f,
    val strokeColor: Int = Color.BLACK,
    val shadow: Boolean? = null,
    val look: Look = Look.NORMAL,
    val vignette: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val glow: Float = 0f,
    val hdr: Float = 0f,
    val grain: Float = 0f,
    val glitch: Float = 0f,
    val frame: FrameStyle? = null,
    /** The drawn scene shown on this template's card. */
    val art: Art = Art.DUSK,
    /** A bundled photo (assets/templates/<name>.webp) to show the template on, instead of a drawn scene. */
    val photo: String? = null,
    /** Horizontal centre, 0..1 of the photo width. */
    val x: Float = 0.5f,
    /** Text on a curve (see [TextLayer.curve]), or null for straight text. */
    val curve: List<Float>? = null,
    /** Second fill colour: the letters fade from [color] (top) to this (bottom). */
    val gradient: Int? = null,
    val align: com.hinterlay.app.editor.TextAlignChoice = com.hinterlay.app.editor.TextAlignChoice.CENTER,
    /** More text layers that come with this template (only their text fields are used; the photo look comes from this one). */
    val more: List<Preset> = emptyList(),
) {
    /** The text layer this style describes. Text goes behind the subject only when there is one. */
    fun toLayer(id: Long, hasSubject: Boolean) = TextLayer(
        id = id, text = text, font = font, color = color, bubble = bubble, textCase = textCase,
        behindSubject = behindSubject && hasSubject, shadow = shadow ?: !behindSubject,
        material = material, perspective = perspective, rotation = rotation, y = y, sizeRel = sizeRel,
        letterSpacing = letterSpacing, strokeWidth = strokeWidth, strokeColor = strokeColor,
        x = x, curve = curve, gradient = gradient, align = align,
    )

    /** Every text layer of this template, ids counting up from [firstId]. */
    fun toLayers(firstId: Long, hasSubject: Boolean): List<TextLayer> =
        (listOf(this) + more).mapIndexed { i, p -> p.toLayer(firstId + i, hasSubject) }

    val adjust get() = PhotoAdjust(look = look, contrast = contrast, saturation = saturation, warmth = warmth, vignette = vignette)

    val fx get() = FxParams(glow = glow, hdr = hdr, grain = grain, glitch = glitch, frame = frame?.let { FrameParams(it) })
}

/** Owner-curated inspiration item (uploaded from the admin panel). */
data class Inspiration(
    val id: String,
    val title: String,
    val caption: String,
    val imageUrl: String?,
    val tags: List<String>,
    val preset: Preset,
    /** When this look is offered (festivals), or null for always. */
    val season: Season? = null,
)

/** Server-driven card for the home screen (announcements, new features, promos). */
data class LiveCard(
    val id: String,
    val title: String,
    val body: String,
    val imageUrl: String?,
    val ctaLabel: String?,
    val ctaAction: String?,
    val priority: Int,
)

/**
 * Inspirations and live cards. They stream from Firestore when the cloud is configured and
 * fall back to built-in content otherwise (first launch, offline, or no Firebase yet), so
 * these sections are never empty.
 */
object ContentRepo {
    // Everything there is; what is shown depends on the date and country (see [Season]).
    private var allLooks = BuiltIn.inspirations
    private var today: java.time.LocalDate? = null // set only by a debug rehearsal
    private var country = java.util.Locale.getDefault().country
    private val _inspirations = MutableStateFlow(arranged())
    val inspirations: StateFlow<List<Inspiration>> = _inspirations.asStateFlow()

    private val _cards = MutableStateFlow(BuiltIn.cards)
    val cards: StateFlow<List<LiveCard>> = _cards.asStateFlow()

    private var started = false

    private fun arranged() = Season.arrange(allLooks, today ?: java.time.LocalDate.now(), country)

    /** Call when the app comes to the front: festivals start and end while it stays in memory. */
    fun refreshSeasons(context: android.content.Context) {
        country = Season.country(context)
        _inspirations.value = arranged()
    }

    /** Debug builds only: shows the looks of another day, "2027-01-20" or "2027-01-20/IN". */
    fun rehearseDate(value: String?) {
        if (!com.hinterlay.app.BuildConfig.DEBUG || value == null) return
        today = java.time.LocalDate.parse(value.substringBefore('/'))
        country = value.substringAfter('/', country)
        _inspirations.value = arranged()
        android.util.Log.i("Seasons", "$value: " + _inspirations.value.joinToString(" ") { it.id })
    }

    fun start() {
        if (started || !Cloud.available) return
        started = true
        val db = FirebaseFirestore.getInstance()
        // Single-field filters only, so no composite index is needed; sorting happens here.
        db.collection("inspirations").whereEqualTo("active", true).addSnapshotListener { snap, _ ->
            val list = snap?.documents?.mapNotNull(::parseInspiration)?.sortedByDescending { it.second }?.map { it.first }
            if (!list.isNullOrEmpty()) { allLooks = list; _inspirations.value = arranged() }
        }
        db.collection("cards").whereEqualTo("active", true).addSnapshotListener { snap, _ ->
            val now = System.currentTimeMillis()
            val list = snap?.documents?.mapNotNull { parseCard(it, now) }?.sortedByDescending { it.priority }
            if (list != null) _cards.value = list
        }
    }

    private fun parseInspiration(d: DocumentSnapshot): Pair<Inspiration, Long>? = runCatching {
        val p = d.get("preset") as? Map<*, *> ?: emptyMap<String, Any>()
        val preset = Preset(
            text = (p["text"] as? String) ?: d.getString("title").orEmpty(),
            font = runCatching { FontChoice.valueOf(p["font"] as String) }.getOrDefault(FontChoice.SANS),
            color = runCatching { Color.parseColor(p["color"] as String) }.getOrDefault(Color.WHITE),
            bubble = p["bubble"] as? Boolean ?: false,
            textCase = runCatching { TextCase.valueOf(p["textCase"] as String) }.getOrDefault(TextCase.AS_TYPED),
            behindSubject = p["behindSubject"] as? Boolean ?: true,
        )
        @Suppress("UNCHECKED_CAST")
        val item = Inspiration(
            id = d.id,
            title = d.getString("title").orEmpty(),
            caption = d.getString("caption").orEmpty(),
            imageUrl = d.getString("imageUrl"),
            tags = (d.get("tags") as? List<String>).orEmpty(),
            preset = preset,
        )
        item to (d.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
    }.getOrNull()

    private fun parseCard(d: DocumentSnapshot, now: Long): LiveCard? = runCatching {
        val expires: Timestamp? = d.getTimestamp("expiresAt")
        if (expires != null && expires.toDate().time < now) return null
        LiveCard(
            id = d.id,
            title = d.getString("title").orEmpty(),
            body = d.getString("body").orEmpty(),
            imageUrl = d.getString("imageUrl"),
            ctaLabel = d.getString("ctaLabel"),
            ctaAction = d.getString("ctaAction"),
            priority = (d.getLong("priority") ?: 0L).toInt(),
        )
    }.getOrNull()
}

/** Offline / not-yet-configured content so the sections always have something good to show. */
private object BuiltIn {
    private val FLOOR = listOf(0.24f, 0f, -0.24f, 0f, 0f, 0f, 0f, 0f)
    private val WALL_R = listOf(0f, 0.2f, 0f, -0.25f, 0f, 0.25f, 0f, -0.2f)
    private val WALL_L = listOf(0f, -0.25f, 0f, 0.2f, 0f, -0.2f, 0f, 0.25f)
    /** Leans back as it rises, so text seems to burst up from behind a head. */
    private val RISE = listOf(0.2f, 0f, -0.2f, 0f, 0f, 0f, 0f, 0f)
    private val SKEW = listOf(0.12f, 0f, 0.12f, 0f, -0.12f, 0f, -0.12f, 0f)
    private fun c(hex: String) = Color.parseColor(hex)
    /** A symmetric bend for curved text: the middle sits [d] text-widths above the ends (negative = below). */
    private fun bend(d: Float): List<Float> { val k = d / 1.05f; return listOf(-0.5f, 0.4f * k, -0.2f, -k, 0.2f, -k, 0.5f, 0.4f * k) }

    val inspirations = listOf(
        // Festival looks (2026-12-31): shown only around their day and where they are celebrated. Republic Day uses the
        // colours on plain words, never the flag or the Ashoka Chakra (Flag Code of India: no lettering on the flag).
        Inspiration("f_san", "Happy Sankranti", "Kite-season colours arching over you.", null, listOf("Photo", "Festival"),
            Preset("HAPPY", FontChoice.FREDOKA, c("#FF6D00"), photo = "campus", y = 0.065f, sizeRel = 0.13f,
                more = listOf(Preset("SANKRANTI", FontChoice.FREDOKA, c("#FF6D00"), gradient = c("#FFB300"), photo = "campus", y = 0.19f, sizeRel = 0.2f, curve = bend(0.06f)))), Season.SANKRANTI),
        Inspiration("f_rep1", "Jai Hind", "Saffron, white and green words behind you.", null, listOf("Photo", "Festival"),
            Preset("JAI", FontChoice.ANTON, c("#FF9933"), photo = "soft", x = 0.24f, y = 0.215f, sizeRel = 0.27f,
                more = listOf(Preset("HIND", FontChoice.ANTON, Color.WHITE, photo = "soft", x = 0.7f, y = 0.215f, sizeRel = 0.27f),
                    Preset("26 JANUARY", FontChoice.ANTON, c("#2EBD4E"), photo = "soft", y = 0.075f, sizeRel = 0.07f, letterSpacing = 0.12f))), Season.REPUBLIC_DAY),
        Inspiration("f_rep2", "Republic Day", "Big, bright and proud on a light wall.", null, listOf("Photo", "Festival"),
            Preset("REPUBLIC", FontChoice.TITAN, c("#F57C00"), photo = "wfh", y = 0.11f, sizeRel = 0.17f,
                more = listOf(Preset("DAY", FontChoice.TITAN, c("#14213D"), photo = "wfh", x = 0.26f, y = 0.24f, sizeRel = 0.2f),
                    Preset("26 JAN", FontChoice.TITAN, c("#138808"), photo = "wfh", x = 0.21f, y = 0.35f, sizeRel = 0.095f))), Season.REPUBLIC_DAY),
        Inspiration("f_val1", "Love is in the hair", "Rose balloon letters behind the hair flip.", null, listOf("Photo", "Festival"),
            Preset("LOVE", FontChoice.TITAN, material = TextMaterial.ROSE, photo = "flip", y = 0.24f, sizeRel = 0.36f), Season.VALENTINE),
        Inspiration("f_val2", "Be mine", "A red script tucked behind her.", null, listOf("Photo", "Festival"),
            Preset("Be mine", FontChoice.PACIFICO, c("#FF3B5C"), photo = "soft", y = 0.17f, sizeRel = 0.27f), Season.VALENTINE),
        Inspiration("f_eid", "Eid Mubarak", "Gold capitals beside the feast.", null, listOf("Photo", "Festival"),
            Preset("EID", FontChoice.CINZEL, c("#F6CD61"), gradient = c("#C9962B"), photo = "thali", x = 0.21f, y = 0.12f, sizeRel = 0.18f,
                more = listOf(Preset("MUBARAK", FontChoice.CINZEL, c("#F6CD61"), gradient = c("#C9962B"), photo = "thali", x = 0.21f, y = 0.23f, sizeRel = 0.07f))), Season.EID_2027),
        Inspiration("f_holi", "Happy Holi", "Bright, splashy colours behind a big laugh.", null, listOf("Photo", "Festival"),
            Preset("HAPPY", FontChoice.LUCKIEST, c("#FF2D78"), gradient = c("#FF8A00"), photo = "lol", rotation = -4f, y = 0.09f, sizeRel = 0.2f,
                more = listOf(Preset("HOLI", FontChoice.LUCKIEST, c("#00A6D6"), gradient = c("#2EBD4E"), photo = "lol", rotation = -4f, y = 0.25f, sizeRel = 0.36f))), Season.HOLI_2027),
        // New Year looks (2026-12-30), from the marketing reels and carousel. Same photos as the lifestyle set below, kept apart from each other.
        Inspiration("y1", "2027 in gold", "Big gold numbers rising behind the hair flip.", null, listOf("Photo", "New Year"),
            Preset("2027", FontChoice.TITAN, material = TextMaterial.GOLD, photo = "flip", y = 0.23f, sizeRel = 0.37f, glow = 0.15f), Season.NEW_YEAR),
        // Nature and food set (2026-12-24). Colours are picked from each photo; text tucks behind trees, plates and hands.
        Inspiration("n4", "Fry day", "Ketchup-red caps behind both hands, and a line that follows the palm.", null, listOf("Photo", "Food"),
            Preset("FRY\nDAY", FontChoice.BOWLBY, c("#D62828"), strokeWidth = 0.035f, strokeColor = Color.WHITE, photo = "fry", y = 0.33f, sizeRel = 0.28f,
                more = listOf(Preset("every day is fry day", FontChoice.PACIFICO, Color.WHITE, photo = "fry", x = 0.66f, y = 0.86f, sizeRel = 0.07f, curve = bend(-0.12f))))),
        Inspiration("y2", "Your name, 2027", "Swap NAME for yours: a New Year profile picture.", null, listOf("Photo", "New Year"),
            Preset("NAME", FontChoice.TITAN, c("#111111"), photo = "lol", y = 0.21f, sizeRel = 0.3f,
                more = listOf(Preset("2027", FontChoice.TITAN, c("#111111"), photo = "lol", y = 0.08f, sizeRel = 0.14f))), Season.NEW_YEAR),
        Inspiration("n2", "Peace", "River-blue letters fading like water, hiding behind the pine tops.", null, listOf("Photo", "Nature"),
            Preset("PEACE", FontChoice.ANTON, c("#3FB6C2"), gradient = c("#0D5A66"), photo = "river", x = 0.46f, y = 0.11f, sizeRel = 0.17f, letterSpacing = 0.04f)),
        Inspiration("y3", "Hello 2027", "Tall white numbers on a dark, quiet background.", null, listOf("Photo", "New Year"),
            Preset("2027", FontChoice.ANTON, Color.WHITE, photo = "soft", y = 0.21f, sizeRel = 0.44f), Season.NEW_YEAR),
        Inspiration("n5", "Healthy & happy", "Two words wrapped round the plate, tucked behind its rim.", null, listOf("Photo", "Food"),
            Preset("HEALTHY", FontChoice.LUCKIEST, c("#2E7D32"), gradient = c("#8BC34A"), photo = "healthy", rotation = -90f, x = 0.09f, y = 0.5f, sizeRel = 0.12f, curve = bend(0.06f),
                more = listOf(Preset("HAPPY", FontChoice.LUCKIEST, c("#2E7D32"), gradient = c("#8BC34A"), photo = "healthy", rotation = 90f, x = 0.91f, y = 0.55f, sizeRel = 0.12f, curve = bend(0.06f))))),
        Inspiration("y4", "New year, new you", "Clean black numbers standing right behind him.", null, listOf("Photo", "New Year"),
            Preset("2027", FontChoice.BEBAS, c("#111111"), photo = "campus", y = 0.21f, sizeRel = 0.54f), Season.NEW_YEAR),
        // The arcs below are true circle arcs round the tray (centre 993,653, radius 631 px in the 1080x1350 photo, fitted to
        // its cut-out), not a bend: BIRYANI's letter bottoms tuck about a fifth under the brass rim.
        Inspiration("n6", "Biryani", "Brass-gold letters following the round tray, tucked under its rim, and a soft note below.", null, listOf("Photo", "Food"),
            Preset("BIRYANI", FontChoice.ANTON, c("#F6CD61"), gradient = c("#B8860B"), photo = "thali", x = 0.271f, y = 0.4837f, sizeRel = 0.24f, letterSpacing = 0.04f,
                curve = listOf(0.1549f, 0.4971f, -0.0516f, 0.1979f, -0.0516f, -0.1979f, 0.1549f, -0.4971f),
                more = listOf(Preset("ghar ka swaad", FontChoice.KAUSHAN, c("#F5E6C8"), photo = "thali", x = 0.7037f, y = 0.947f, sizeRel = 0.06f,
                    curve = listOf(-0.4682f, -0.2591f, -0.182f, -0.0396f, 0.1635f, 0.0891f, 0.5236f, 0.1104f))))),
        Inspiration("n3", "Lock screen by the river", "A big clock in river colours, standing behind the trees.", null, listOf("Photo", "Nature"),
            Preset("6:40", FontChoice.BEBAS, c("#3FB6C2"), gradient = c("#0D5A66"), photo = "river", x = 0.47f, y = 0.14f, sizeRel = 0.3f,
                more = listOf(Preset("Sunday morning", FontChoice.SANS, c("#EAF7F7"), photo = "river", x = 0.47f, y = 0.03f, sizeRel = 0.045f, letterSpacing = 0.05f, behindSubject = false, shadow = false)))),
        Inspiration("y5", "Cover story 2027", "White magazine serif tucked behind her.", null, listOf("Photo", "New Year"),
            Preset("2027", FontChoice.ABRIL, Color.WHITE, photo = "chill", y = 0.15f, sizeRel = 0.38f), Season.NEW_YEAR),
        Inspiration("n7", "Sauce boss", "Loud red caps behind the bottle, and a dip line under the hand.", null, listOf("Photo", "Food"),
            Preset("SAUCE", FontChoice.PASSION, c("#C1121F"), strokeWidth = 0.03f, strokeColor = Color.WHITE, photo = "ketchup", y = 0.2f, sizeRel = 0.3f,
                more = listOf(Preset("BOSS", FontChoice.PASSION, c("#C1121F"), strokeWidth = 0.03f, strokeColor = Color.WHITE, photo = "ketchup", x = 0.25f, y = 0.56f, sizeRel = 0.19f), Preset("dip it. love it.", FontChoice.KAUSHAN, Color.WHITE, photo = "ketchup", x = 0.3f, y = 0.955f, sizeRel = 0.055f, curve = bend(-0.06f))))),
        // Lifestyle photos (free stock, credited once in More > About & credits and in assets/templates/CREDITS.txt). Ordered so the same photo never sits next to itself. Every one puts the
        // text behind the person, each in its own font; a few use perspective.
        Inspiration("p3", "Main character", "Gold letters behind the hair flip.", null, listOf("Photo", "3D"), Preset("MAIN CHARACTER", FontChoice.ANTON, material = TextMaterial.GOLD, photo = "flip", y = 0.13f, sizeRel = 0.16f, glow = 0.15f)),
        Inspiration("p7", "Work from happy", "Bold caps lying on the rug, tucked behind the laptop and the dog.", null, listOf("Photo", "3D"), Preset("WORK FROM HAPPY", FontChoice.BOWLBY, c("#FFB703"), strokeWidth = 0.035f, strokeColor = c("#1D1D1D"), photo = "wfh", perspective = FLOOR, y = 0.885f, sizeRel = 0.12f)),
        Inspiration("p14", "Campus life", "Chunky navy caps running right through him.", null, listOf("Photo", "Bold"), Preset("CAMPUS LIFE", FontChoice.LUCKIEST, c("#14213D"), photo = "campus", y = 0.46f, sizeRel = 0.21f)),
        Inspiration("p9", "Plot twist", "Comic caps behind a laugh-out-loud moment.", null, listOf("Photo", "Fun"), Preset("PLOT TWIST", FontChoice.BANGERS, c("#FF4081"), strokeWidth = 0.04f, strokeColor = Color.WHITE, photo = "lol", y = 0.16f, sizeRel = 0.24f)),
        Inspiration("p16", "Slow mornings", "Quiet serif painted along the brick wall.", null, listOf("Photo", "3D"), Preset("SLOW MORNINGS", FontChoice.YESEVA, c("#2B2B2B"), photo = "slow", perspective = WALL_R, y = 0.2f, sizeRel = 0.14f)),
        Inspiration("p11", "Ride or die", "Gold letters bursting up from behind her head.", null, listOf("Photo", "3D"), Preset("RIDE\nOR DIE", FontChoice.SIGMAR, material = TextMaterial.GOLD, photo = "ride", perspective = RISE, y = 0.2f, sizeRel = 0.2f)),
        Inspiration("p5", "Soft life", "Elegant serif tucked behind you, soft vignette.", null, listOf("Photo", "Elegant"), Preset("SOFT LIFE", FontChoice.ABRIL, Color.WHITE, photo = "soft", y = 0.16f, sizeRel = 0.2f, letterSpacing = 0.06f, vignette = 0.35f)),
        Inspiration("p12", "Do not disturb", "A moody cinema title for me-time.", null, listOf("Photo", "Cinematic"), Preset("DO NOT DISTURB", FontChoice.BEBAS, Color.WHITE, photo = "dnd", letterSpacing = 0.06f, y = 0.2f, sizeRel = 0.145f, look = Look.CINEMA, vignette = 0.3f)),
        Inspiration("p13", "Out of office", "Cream slab caps with a green edge, matching the chair.", null, listOf("Photo", "Bold"), Preset("OUT OF OFFICE", FontChoice.ALFA, c("#F5F0E6"), strokeWidth = 0.04f, strokeColor = c("#1E4D2B"), photo = "chill", y = 0.11f, sizeRel = 0.13f)),
        Inspiration("p8", "Best co-worker", "A loud retro script turned along the wall behind her.", null, listOf("Photo", "3D"), Preset("best co-worker ever", FontChoice.SHRIKHAND, c("#E63946"), photo = "wfh", perspective = WALL_R, y = 0.27f, sizeRel = 0.12f)),
        Inspiration("p15", "But first, coffee", "A brush script hiding behind your head.", null, listOf("Photo", "Fun"), Preset("but first, coffee", FontChoice.KAUSHAN, Color.WHITE, photo = "campus", rotation = -5f, y = 0.15f, sizeRel = 0.14f, shadow = true)),
        Inspiration("p4", "Flip it", "A loose script that the hair flies over.", null, listOf("Photo", "Fun"), Preset("hair flip, life flip", FontChoice.PACIFICO, Color.WHITE, photo = "flip", rotation = -6f, y = 0.24f, sizeRel = 0.14f, look = Look.WARM)),
        Inspiration("p6", "Glow up", "Glossy pink bubble letters behind your best side.", null, listOf("Photo", "Fun"), Preset("GLOW UP", FontChoice.LILITA, c("#FF4081"), bubble = true, photo = "soft", y = 0.14f, sizeRel = 0.26f)),
        Inspiration("p17", "Me time", "Handwritten note behind you, on a faded Polaroid.", null, listOf("Photo", "Retro"), Preset("me time", FontChoice.CAVEAT, c("#2B2B2B"), photo = "slow", y = 0.17f, sizeRel = 0.3f, look = Look.VINTAGE, grain = 0.3f, frame = FrameStyle.POLAROID)),
        Inspiration("p10", "No days off", "Loud orange caps to match the sneakers.", null, listOf("Photo", "Bold"), Preset("NO DAYS OFF", FontChoice.PASSION, c("#FF6B35"), strokeWidth = 0.03f, strokeColor = Color.WHITE, photo = "ride", y = 0.17f, sizeRel = 0.22f, hdr = 0.25f)),
    )

    val cards = listOf(
        LiveCard("c1", "Tuck text behind anything", "Try the new Erase brush to hide just part of a word.", null, "Try it", "create", 10),
        LiveCard("c2", "Make WhatsApp stickers", "Turn any creation into a sticker pack in one tap.", null, "Open stickers", "stickers", 5),
    )
}
