package com.hinterlay.app.editor

import com.hinterlay.app.camera.FaceMask
import com.hinterlay.app.render.FxParams
import com.hinterlay.app.render.PhotoAdjust

/** The look of a finished edit, ready to be put on another photo ("Same style, new photo"). */
class CarriedStyle(val layers: List<TextLayer>, val adjust: PhotoAdjust, val fx: FxParams)

object SameStyle {

    /** What can move to another photo from this edit, or null when there is nothing to carry (no photo, depth clock). */
    fun of(state: EditorUiState): CarriedStyle? {
        if (state.source == null || state.clock != null) return null
        // Brush strokes, selective points, the second photo of a double exposure and a face mask were placed
        // by hand on THIS picture; on another one they would land in the wrong spot.
        val fx = state.fx.copy(strokes = emptyList(), points = emptyList(), blend = null, faceMask = FaceMask.NONE)
        return CarriedStyle(state.layers, state.adjust, fx)
    }

    /**
     * The layers of the old edit as they should start on the new photo. [hasSubject] says whether a subject
     * was found in the new photo (without one nothing can sit behind it).
     */
    fun carryOver(layers: List<TextLayer>, hasSubject: Boolean): List<TextLayer> {
        // TODO(human): decide which layers move to the new photo and what is reset on each.
        // Placeholder so the feature runs: everything moves as it was, minus the erase masks.
        return layers.map { it.copy(eraseMask = null, behindSubject = it.behindSubject && hasSubject) }
    }
}
