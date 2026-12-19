package com.hinterlay.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AutoFixNormal
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.Brightness7
import androidx.compose.material.icons.outlined.CameraRoll
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropDin
import androidx.compose.material.icons.outlined.CropLandscape
import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.East
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Filter
import androidx.compose.material.icons.outlined.FilterBAndW
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InvertColorsOff
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.North
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.South
import androidx.compose.material.icons.outlined.StayCurrentPortrait
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tonality
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.West
import androidx.compose.material.icons.outlined.BorderStyle
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.BrightnessLow
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FilterCenterFocus
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.FirstPage
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LastPage
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LineWeight
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Paid
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * The icon shown next to a slider or switch, picked from its label, so every option in the app has one and new
 * options get one without extra work. Exact labels first, then words inside the label. Null = no icon.
 */
fun optionIcon(label: String): ImageVector? {
    val l = label.lowercase()
    exact[l]?.let { return it }
    return words.firstOrNull { (w, _) -> w in l }?.second
}

/** A small leading icon for a [Chip]. */
fun chipIcon(icon: ImageVector): @Composable () -> Unit = { Icon(icon, null, Modifier.size(18.dp)) }

private val exact: Map<String, ImageVector> = mapOf(
    // Curves
    "blacks" to Icons.Outlined.DarkMode, "shadows" to Icons.Outlined.BrightnessLow, "mids" to Icons.Outlined.BrightnessMedium,
    "lights" to Icons.Outlined.BrightnessHigh, "whites" to Icons.Outlined.LightMode,
    // Positions and ranges
    "from" to Icons.Outlined.FirstPage, "to" to Icons.Outlined.LastPage, "start at" to Icons.Outlined.Schedule,
    "horizontal" to Icons.Outlined.SwapHoriz, "vertical" to Icons.Outlined.SwapVert,
    "move across" to Icons.Outlined.SwapHoriz, "move up/down" to Icons.Outlined.SwapVert,
    "light" to Icons.Outlined.WbSunny, "lightness" to Icons.Outlined.WbSunny,
    "length" to Icons.Outlined.Timer, "width" to Icons.Outlined.Straighten, "depth" to Icons.Outlined.ViewInAr,
    "strength" to Icons.Outlined.Tune, "wash" to Icons.Outlined.WaterDrop, "visible" to Icons.Outlined.Visibility,
)

private val words: List<Pair<String, ImageVector>> = listOf(
    "brush" to Icons.Outlined.LineWeight,
    "rotation" to Icons.Outlined.Rotate90DegreesCw,
    "opacity" to Icons.Outlined.Opacity,
    "spacing" to Icons.Outlined.SpaceBar,
    "bend" to Icons.Outlined.Gesture, "curved" to Icons.Outlined.Gesture,
    "brightness" to Icons.Outlined.LightMode,
    "contrast" to Icons.Outlined.Contrast,
    "saturation" to Icons.Outlined.InvertColors,
    "warmth" to Icons.Outlined.Thermostat,
    "vignette" to Icons.Outlined.Vignette,
    "structure" to Icons.Outlined.Grain,
    "hue" to Icons.Outlined.Palette,
    "music volume" to Icons.Outlined.MusicNote,
    "lower the music" to Icons.AutoMirrored.Outlined.VolumeDown,
    "voice" to Icons.Outlined.RecordVoiceOver,
    "sound" to Icons.AutoMirrored.Outlined.VolumeUp,
    "boost speech" to Icons.Outlined.GraphicEq,
    "scene blend" to Icons.Outlined.Layers,
    "outline" to Icons.Outlined.BorderStyle,
    "shadow" to Icons.Outlined.FilterNone,
    "zoom" to Icons.Outlined.ZoomIn,
    "size" to Icons.Outlined.OpenInFull,
    "24-hour" to Icons.Outlined.Schedule,
    "date" to Icons.Outlined.CalendarToday,
    "separator" to Icons.Outlined.HorizontalRule,
    "stack" to Icons.Outlined.ViewAgenda,
    "behind" to Icons.Outlined.FlipToBack,
    "fill the frame" to Icons.Outlined.FitScreen,
    "backwards" to Icons.Outlined.FastRewind,
    "mark" to Icons.Outlined.BrandingWatermark,
    "overlap" to Icons.Outlined.FilterCenterFocus,
    "perspective" to Icons.Outlined.Transform,
    "bubble" to Icons.Outlined.BubbleChart,
    "earning" to Icons.Outlined.Paid,
    "feature" to Icons.Outlined.StarOutline,
    "mine to share" to Icons.Outlined.VerifiedUser,
)

/** Leading icon for a chip by its label (null when there is no fitting one, e.g. names typed by the user). */
fun chipIconFor(label: String): (@Composable () -> Unit)? =
    (chipIcons[label] ?: optionIcon(label))?.let { chipIcon(it) }

private val chipIcons: Map<String, ImageVector> = mapOf(
    "Original" to Icons.Outlined.Image,
    "Vivid" to Icons.Outlined.Colorize,
    "Warm" to Icons.Outlined.WbSunny,
    "Cool" to Icons.Outlined.AcUnit,
    "Fade" to Icons.Outlined.Gradient,
    "Mono" to Icons.Outlined.FilterBAndW,
    "Noir" to Icons.Outlined.Contrast,
    "Sepia" to Icons.Outlined.Filter,
    "Drama" to Icons.Outlined.TheaterComedy,
    "Matte" to Icons.Outlined.Texture,
    "Vintage" to Icons.Outlined.CameraRoll,
    "Cinema" to Icons.Outlined.Movie,
    "Flat" to Icons.Outlined.TextFields,
    "Silver balloon" to Icons.Outlined.BubbleChart,
    "Gold balloon" to Icons.Outlined.BubbleChart,
    "Rose balloon" to Icons.Outlined.BubbleChart,
    "Chrome" to Icons.Outlined.AutoAwesome,
    "Ice" to Icons.Outlined.AcUnit,
    "Holo" to Icons.Outlined.Flare,
    "Normal" to Icons.Outlined.Layers,
    "Mix" to Icons.Outlined.Layers,
    "Multiply" to Icons.Outlined.Brightness4,
    "Screen" to Icons.Outlined.Brightness7,
    "Overlay" to Icons.Outlined.Layers,
    "Soft light" to Icons.Outlined.Lightbulb,
    "Hard light" to Icons.Outlined.FlashOn,
    "Darken" to Icons.Outlined.BrightnessLow,
    "Lighten" to Icons.Outlined.BrightnessHigh,
    "Burn" to Icons.Outlined.LocalFireDepartment,
    "Dodge" to Icons.Outlined.Flare,
    "Difference" to Icons.Outlined.Difference,
    "Luminosity" to Icons.Outlined.Tonality,
    "Colour" to Icons.Outlined.Palette,
    "Mute" to Icons.Outlined.InvertColorsOff,
    "Frost" to Icons.Outlined.AcUnit,
    "Blur" to Icons.Outlined.BlurOn,
    "Reveal" to Icons.Outlined.Visibility,
    "Thin" to Icons.Outlined.CropSquare,
    "Wide" to Icons.Outlined.CropDin,
    "Rounded" to Icons.Outlined.RoundedCorner,
    "Polaroid" to Icons.Outlined.PhotoCamera,
    "Film" to Icons.Outlined.Theaters,
    "Double" to Icons.Outlined.FilterNone,
    "White" to Icons.Outlined.WaterDrop,
    "Black" to Icons.Outlined.WaterDrop,
    "Cream" to Icons.Outlined.WaterDrop,
    "Everywhere" to Icons.Outlined.FitScreen,
    "In subject" to Icons.Outlined.Person,
    "Background" to Icons.Outlined.Landscape,
    "None" to Icons.Outlined.Block,
    "Shadow" to Icons.Outlined.FilterNone,
    "Outline" to Icons.Outlined.BorderStyle,
    "Glow" to Icons.Outlined.Flare,
    "Gradient" to Icons.Outlined.Gradient,
    "Photo fill" to Icons.Outlined.Image,
    "Clock" to Icons.Outlined.Schedule,
    "Font" to Icons.Outlined.FontDownload,
    "Color" to Icons.Outlined.Palette,
    "Effects" to Icons.Outlined.AutoAwesome,
    "Position" to Icons.Outlined.OpenWith,
    "Pulse" to Icons.Outlined.MusicNote,
    "Drift" to Icons.Outlined.MusicNote,
    "Retro" to Icons.Outlined.MusicNote,
    "My song…" to Icons.Outlined.LibraryMusic,
    "Wobble" to Icons.Outlined.Vibration,
    "Orbit" to Icons.Outlined.Sync,
    "Push" to Icons.Outlined.ZoomIn,
    "Tilt" to Icons.Outlined.ScreenRotation,
    "As typed" to Icons.Outlined.TextFields,
    "UPPERCASE" to Icons.Outlined.TextFormat,
    "lowercase" to Icons.Outlined.TextFormat,
    "Title Case" to Icons.Outlined.TextFormat,
    "Light" to Icons.Outlined.FormatSize,
    "Regular" to Icons.Outlined.FormatSize,
    "Bold" to Icons.Outlined.FormatBold,
    "Italic" to Icons.Outlined.FormatItalic,
    "Free" to Icons.Outlined.Crop,
    "1:1" to Icons.Outlined.CropSquare,
    "4:5" to Icons.Outlined.CropPortrait,
    "3:4" to Icons.Outlined.CropPortrait,
    "9:16" to Icons.Outlined.StayCurrentPortrait,
    "16:9" to Icons.Outlined.CropLandscape,
    "Straight" to Icons.Outlined.HorizontalRule,
    "Arch" to Icons.Outlined.Gesture,
    "Smile" to Icons.Outlined.Gesture,
    "Wave" to Icons.Outlined.Gesture,
    "Rise" to Icons.Outlined.TrendingUp,
    "Reset" to Icons.Outlined.RestartAlt,
    "Wall left" to Icons.Outlined.West,
    "Wall right" to Icons.Outlined.East,
    "Floor" to Icons.Outlined.South,
    "Ceiling" to Icons.Outlined.North,
    "Left wall" to Icons.Outlined.West,
    "Wall (left)" to Icons.Outlined.West,
    "Wall (right)" to Icons.Outlined.East,
    "Right wall" to Icons.Outlined.East,
    "Cartoon" to Icons.Outlined.Face,
    "Comic" to Icons.Outlined.AutoStories,
    "Pop art" to Icons.Outlined.Palette,
    "Pencil" to Icons.Outlined.Edit,
    "Flip" to Icons.Outlined.Flip,
)

/** Fixed icons for chips whose label is not a known word (dates, the user's own song names). */
object OptionGlyphs {
    val Today: ImageVector get() = Icons.Outlined.Today
    val CalendarMonth: ImageVector get() = Icons.Outlined.CalendarMonth
    val Place: ImageVector get() = Icons.Outlined.Place
    val MusicOff: ImageVector get() = Icons.Outlined.MusicOff
    val MusicNote: ImageVector get() = Icons.Outlined.MusicNote
    val LibraryMusic: ImageVector get() = Icons.Outlined.LibraryMusic
    val Schedule: ImageVector get() = Icons.Outlined.Schedule
    val Idea: ImageVector get() = Icons.Outlined.Lightbulb
    val TextLayer: ImageVector get() = Icons.Outlined.TextFields
    val Subject: ImageVector get() = Icons.Outlined.Person
    val Erase: ImageVector get() = Icons.Outlined.AutoFixNormal
    val Restore: ImageVector get() = Icons.Outlined.Restore
}
