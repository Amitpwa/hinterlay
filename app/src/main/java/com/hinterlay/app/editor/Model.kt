package com.hinterlay.app.editor

/** Groups for the font picker. */
enum class FontCategory(val label: String) { BOLD("Bold"), MODERN("Modern"), SERIF("Serif"), SCRIPT("Script"), FUN("Fun"), RETRO("Retro") }

/**
 * System font families (no download) plus Google Fonts bundled in assets/fonts.
 * Bundled fonts have a single weight, so the weight/italic chips don't change them.
 */
enum class FontChoice(
    val label: String, val family: String, val asset: String? = null, val hidden: Boolean = false,
    val category: FontCategory = FontCategory.MODERN,
    /** Shown under "Trending" in the picker. */
    val trending: Boolean = false,
) {
    // Only families that look clearly different on every device. "cursive", "casual" and
    // "smallcaps" often fall back to the default font, so they read as broken buttons.
    SANS("Sans", "sans-serif", category = FontCategory.MODERN),
    // Hidden from the picker (they looked too much like Sans) but kept so older saved creations still open.
    SERIF("Serif", "serif", hidden = true, category = FontCategory.SERIF),
    CONDENSED("Condensed", "sans-serif-condensed", hidden = true, category = FontCategory.MODERN),
    MONO("Mono", "monospace", category = FontCategory.RETRO),
    BEBAS("Bebas Neue", "", "bebas_neue.ttf", category = FontCategory.BOLD),
    ANTON("Anton", "", "anton.ttf", category = FontCategory.BOLD),
    BANGERS("Bangers", "", "bangers.ttf", category = FontCategory.FUN),
    LILITA("Lilita One", "", "lilita_one.ttf", category = FontCategory.FUN),
    LUCKIEST("Luckiest Guy", "", "luckiest_guy.ttf", category = FontCategory.FUN),
    CHEWY("Chewy", "", "chewy.ttf", category = FontCategory.FUN),
    BUNGEE("Bungee", "", "bungee.ttf", category = FontCategory.BOLD),
    BOWLBY("Bowlby One", "", "bowlby_one.ttf", category = FontCategory.BOLD),
    RIGHTEOUS("Righteous", "", "righteous.ttf", category = FontCategory.RETRO),
    ABRIL("Abril Fatface", "", "abril_fatface.ttf", category = FontCategory.SERIF),
    SHRIKHAND("Shrikhand", "", "shrikhand.ttf", category = FontCategory.SCRIPT),
    LOBSTER("Lobster", "", "lobster.ttf", category = FontCategory.SCRIPT),
    PACIFICO("Pacifico", "", "pacifico.ttf", category = FontCategory.SCRIPT),
    MARKER("Permanent Marker", "", "permanent_marker.ttf", category = FontCategory.SCRIPT),
    PIXEL("Press Start 2P", "", "press_start_2p.ttf", category = FontCategory.RETRO),
    ARCHIVO("Archivo Black", "", "archivo_black.ttf", category = FontCategory.BOLD),
    ALFA("Alfa Slab One", "", "alfa_slab_one.ttf", category = FontCategory.SERIF),
    SIGMAR("Sigmar One", "", "sigmar_one.ttf", category = FontCategory.FUN),
    PASSION("Passion One", "", "passion_one.ttf", category = FontCategory.BOLD),
    YESEVA("Yeseva One", "", "yeseva_one.ttf", category = FontCategory.SERIF),
    KAUSHAN("Kaushan Script", "", "kaushan_script.ttf", category = FontCategory.SCRIPT),
    CAVEAT("Caveat", "", "caveat.ttf", category = FontCategory.SCRIPT),
    RYE("Rye", "", "rye.ttf", category = FontCategory.RETRO),
    BLACKOPS("Black Ops One", "", "black_ops_one.ttf", category = FontCategory.RETRO),
    FASCINATE("Fascinate", "", "fascinate.ttf", category = FontCategory.RETRO),
    MONOTON("Monoton", "", "monoton.ttf", category = FontCategory.RETRO),
    BUNGEE_SHADE("Bungee Shade", "", "bungee_shade.ttf", category = FontCategory.RETRO),
    RUBIK_MONO("Rubik Mono One", "", "rubik_mono_one.ttf", category = FontCategory.MODERN),
    // Trending Google Fonts (2026-12-24): fixed at one strong weight and trimmed to Latin, about 1.5 MB together.
    POPPINS("Poppins", "", "poppins_extrabold.ttf", category = FontCategory.MODERN, trending = true),
    MONTSERRAT("Montserrat", "", "montserrat_black.ttf", category = FontCategory.BOLD, trending = true),
    PLAYFAIR("Playfair Display", "", "playfair_display_bold.ttf", category = FontCategory.SERIF, trending = true),
    OSWALD("Oswald", "", "oswald_bold.ttf", category = FontCategory.BOLD, trending = true),
    OUTFIT("Outfit", "", "outfit_extrabold.ttf", category = FontCategory.MODERN, trending = true),
    SPACE_GROTESK("Space Grotesk", "", "space_grotesk_bold.ttf", category = FontCategory.MODERN, trending = true),
    SYNE("Syne", "", "syne_extrabold.ttf", category = FontCategory.MODERN, trending = true),
    UNBOUNDED("Unbounded", "", "unbounded_black.ttf", category = FontCategory.BOLD, trending = true),
    DANCING("Dancing Script", "", "dancing_script_bold.ttf", category = FontCategory.SCRIPT, trending = true),
    FREDOKA("Fredoka", "", "fredoka_bold.ttf", category = FontCategory.FUN, trending = true),
    BRICOLAGE("Bricolage Grotesque", "", "bricolage_grotesque_extrabold.ttf", category = FontCategory.MODERN, trending = true),
    ORBITRON("Orbitron", "", "orbitron_black.ttf", category = FontCategory.RETRO, trending = true),
    GREAT_VIBES("Great Vibes", "", "great_vibes.ttf", category = FontCategory.SCRIPT, trending = true),
    SACRAMENTO("Sacramento", "", "sacramento.ttf", category = FontCategory.SCRIPT, trending = true),
    YELLOWTAIL("Yellowtail", "", "yellowtail.ttf", category = FontCategory.SCRIPT, trending = true),
    DM_SERIF("DM Serif Display", "", "dm_serif_display.ttf", category = FontCategory.SERIF, trending = true),
    INSTRUMENT_SERIF("Instrument Serif", "", "instrument_serif.ttf", category = FontCategory.SERIF, trending = true),
    GLOOCK("Gloock", "", "gloock.ttf", category = FontCategory.SERIF, trending = true),
    TITAN("Titan One", "", "titan_one.ttf", category = FontCategory.FUN, trending = true),
    RUSSO("Russo One", "", "russo_one.ttf", category = FontCategory.BOLD, trending = true),
    AUDIOWIDE("Audiowide", "", "audiowide.ttf", category = FontCategory.RETRO, trending = true),
    CINZEL("Cinzel", "", "cinzel_bold.ttf", category = FontCategory.SERIF, trending = true),
    SATISFY("Satisfy", "", "satisfy.ttf", category = FontCategory.SCRIPT, trending = true),
    SHADOWS("Shadows Into Light", "", "shadows_into_light.ttf", category = FontCategory.SCRIPT, trending = true),
    RUBIK_GLITCH("Rubik Glitch", "", "rubik_glitch.ttf", category = FontCategory.RETRO, trending = true),
    TEKO("Teko", "", "teko_semibold.ttf", category = FontCategory.BOLD, trending = true);

    companion object {
        /** The fonts offered in the picker, without the hidden look-alikes. */
        val picker: List<FontChoice> = entries.filterNot { it.hidden }
    }
}

enum class FontWeightChoice(val label: String, val weight: Int) {
    LIGHT("Light", 300),
    REGULAR("Regular", 400),
    BOLD("Bold", 700),
    BLACK("Black", 900),
}

/** The text every new photo starts with, and the sample shown for each font. "Do magic" replaces it while it is still untouched. */
const val DEFAULT_TEXT = "Hinterlay"

/** Letter casing, independent of the typeface. */
enum class TextCase(val label: String, val sample: String) {
    AS_TYPED("As typed", "Ab"),
    UPPER("UPPERCASE", "AB"),
    LOWER("lowercase", "ab"),
    TITLE("Title Case", "Ab Cd");

    fun apply(text: String): String = when (this) {
        AS_TYPED -> text
        UPPER -> text.uppercase()
        LOWER -> text.lowercase()
        TITLE -> text.split(' ').joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
    }
}

enum class TextAlignChoice(val label: String) { START("Left"), CENTER("Center"), END("Right") }

/** Rendered 3D looks for text. The letters are inflated and shaded by a studio reflection, so the colour setting does not apply. */
enum class TextMaterial(val label: String) {
    NONE("Flat"), SILVER("Silver balloon"), GOLD("Gold balloon"), ROSE("Rose balloon"),
    CHROME("Chrome"), ICE("Ice"), HOLO("Holo"),
}

/**
 * One text layer. All geometry is relative to the image so preview and full-resolution
 * export render identically.
 */
/** A straight line from the left end to the right end of the text: the starting point for a curve. */
val STRAIGHT_CURVE = listOf(-0.5f, 0f, -0.17f, 0f, 0.17f, 0f, 0.5f, 0f)

data class TextLayer(
    val id: Long,
    val text: String,
    val font: FontChoice = FontChoice.SANS,
    val weight: FontWeightChoice = FontWeightChoice.BLACK,
    val italic: Boolean = false,
    val textCase: TextCase = TextCase.AS_TYPED,
    /**
     * Perspective warp: (dx, dy) offsets of the corners TL, TR, BR, BL, in box widths/heights.
     * Null = flat text.
     */
    val perspective: List<Float>? = null,
    /**
     * Text on a curve: a cubic Bezier P0 (start), P1, P2 (the two bend handles), P3 (end) as 8 numbers (x, y pairs) in
     * layer-local space, measured in widths of the straight text so the shape holds when the text or size changes.
     * Null = straight text. The text is laid out on a single line along the curve.
     */
    val curve: List<Float>? = null,
    // Erase mask in image space (alpha = erased): lets the user rub out parts of the text, e.g. to
    // tuck part of front text behind the subject. maskVersion changes on every stroke so the
    // preview redraws.
    val eraseMask: android.graphics.Bitmap? = null,
    val maskVersion: Int = 0,
    /** Text size as a fraction of image width. */
    val sizeRel: Float = 0.24f,
    val color: Int = 0xFFFFFFFF.toInt(),
    /** Second fill colour: the letters fade from [color] at the top to this at the bottom. Null = one colour. */
    val gradient: Int? = null,
    val opacity: Float = 1f,
    /** Centre position, 0..1 of image width / height. */
    val x: Float = 0.5f,
    val y: Float = 0.33f,
    val rotation: Float = 0f,
    /** Extra tracking in em. */
    val letterSpacing: Float = 0f,
    val align: TextAlignChoice = TextAlignChoice.CENTER,
    /** Outline width as a fraction of text size; 0 = off. */
    val strokeWidth: Float = 0f,
    val strokeColor: Int = 0xFF000000.toInt(),
    val shadow: Boolean = false,
    /** Drop-shadow darkness and softness, 0..1. */
    val shadowStrength: Float = 0.6f,
    val shadowColor: Int = 0xFF000000.toInt(),
    /** Glossy inflated "bubble" look: thick rounded rim in [color] with a light, shiny face. */
    val bubble: Boolean = false,
    /** 3D material (balloon, chrome...). Anything but NONE replaces the colour, outline and bubble looks. */
    val material: TextMaterial = TextMaterial.NONE,
    /** Where the studio light sits for a material, 0..1 (0.5 = straight on). Reflections also move with phone tilt in the editor. */
    val materialLight: Float = 0.5f,
    /** Drawn between the background and the detected subject. */
    val behindSubject: Boolean = true,
    /** How the layer mixes with the photo under it (Multiply = ink, Screen = light, ...). Normal = drawn as is. */
    val blend: com.hinterlay.app.video.TextBlend = com.hinterlay.app.video.TextBlend.NORMAL,
    val visible: Boolean = true,
    /**
     * A picture or sticker instead of words: path of a PNG in the app's files. Its width is [sizeRel] x the photo
     * width and its height that times [imageAspect]. It moves, rotates, fades, warps (perspective), erases and sits
     * behind the subject like text; the text styling fields are ignored. [text] is just its label.
     */
    val image: String? = null,
    val imageAspect: Float = 1f,
    /**
     * Words wrapped round the subject like a ring (the "spinning text" look): the ring's turn in degrees, null = off.
     * The near half reads normally; the far half is mirrored and, when the layer is behind the subject, hidden by it.
     */
    val wrap: Float? = null,
    /** How far the ring opens: 0 = seen edge-on (a flat band), 0.4 = seen from well above. */
    val wrapTilt: Float = 0.28f,
    /** The ring's width as a fraction of the photo width. Short words repeat round it (WORD · WORD · ...). */
    val wrapWidth: Float = 0.6f,
    /** Drawing only, never saved: -1 = just the far half, 1 = just the near half, 0 = the whole ring. */
    val wrapSide: Int = 0,
) {
    val isImage get() = image != null
    val isRing get() = wrap != null && image == null
}

/** Largest letter size (fraction of the width) a ring starts with, so the words go round rather than one giant copy. */
const val RING_LETTER_MAX = 0.11f

/**
 * What is drawn between the photo and the subject: layers set behind it, and for a ring only its far half, so the
 * words pass behind the person and come back round in front.
 */
fun List<TextLayer>.behindParts(): List<TextLayer> = mapNotNull { l ->
    when {
        !l.behindSubject -> null
        l.isRing -> l.copy(wrapSide = -1)
        else -> l
    }
}

/** What is drawn over the subject: layers in front, and a ring's near half (its far half too when it isn't behind). */
fun List<TextLayer>.frontParts(): List<TextLayer> = flatMap { l ->
    when {
        !l.isRing -> if (l.behindSubject) emptyList() else listOf(l)
        l.behindSubject -> listOf(l.copy(wrapSide = 1))
        else -> listOf(l.copy(wrapSide = -1), l.copy(wrapSide = 1))
    }
}

enum class ExportFormat(val label: String, val detail: String, val ratioW: Int, val ratioH: Int, val longSide: Int) {
    ORIGINAL("Original", "Same shape as your photo", 0, 0, 0),
    STORY("Story 9:16", "1080 × 1920 for Instagram, WhatsApp, Snapchat", 9, 16, 1920),
    PORTRAIT("Portrait 4:5", "1080 × 1350 feed post", 4, 5, 1350),
    SQUARE("Square 1:1", "1080 × 1080", 1, 1, 1080),
}
