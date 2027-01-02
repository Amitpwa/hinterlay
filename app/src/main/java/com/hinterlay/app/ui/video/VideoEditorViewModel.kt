package com.hinterlay.app.ui.video

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hinterlay.app.audio.Music
import com.hinterlay.app.editor.DEFAULT_TEXT
import com.hinterlay.app.editor.TextLayer
import com.hinterlay.app.video.AudioMix
import com.hinterlay.app.video.Animated
import com.hinterlay.app.video.MIN_CLIP_MS
import com.hinterlay.app.video.PHOTO_DEFAULT_MS
import com.hinterlay.app.video.PHOTO_MAX_MS
import com.hinterlay.app.video.PhotoMotion
import com.hinterlay.app.video.Easing
import com.hinterlay.app.video.PathShape
import com.hinterlay.app.video.ProxyStore
import com.hinterlay.app.video.TextAnim
import com.hinterlay.app.video.Transition
import com.hinterlay.app.video.VideoClip
import com.hinterlay.app.video.VideoExport
import com.hinterlay.app.video.VideoMusic
import com.hinterlay.app.video.VideoProbe
import com.hinterlay.app.video.VideoProject
import com.hinterlay.app.video.VideoRatio
import com.hinterlay.app.video.VideoRenderer
import com.hinterlay.app.video.VideoStore
import com.hinterlay.app.video.VideoText
import com.hinterlay.app.video.VoiceOver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What is selected on the timeline. */
sealed interface Selection {
    data object None : Selection
    data class Clip(val id: Long) : Selection
    data class Text(val id: Long) : Selection
    data class Voice(val id: Long) : Selection
    data class Fx(val id: Long) : Selection
}

sealed interface ExportUi {
    data object Idle : ExportUi
    data class Running(val progress: Float) : ExportUi
    data class Done(val file: java.io.File, val saved: Boolean, val audio: Boolean = false) : ExportUi
    data object Failed : ExportUi
}

/**
 * All state of the video editor: the project (with undo / redo and autosave), the playhead, playback
 * and the preview picture. Preview frames come from the same [VideoRenderer] as the export, at a smaller
 * size, so text behind people, transitions and keyframes look exactly as they will in the file.
 */
/** Builds the editor for a draft id from Library, or null for a new video. */
fun videoEditorFactory(app: Application, draftId: String?) = object : androidx.lifecycle.ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = VideoEditorViewModel(app, draftId) as T
}

class VideoEditorViewModel(app: Application, openDraft: String?) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    /** The draft being edited: the one opened from Library, or a new one (saved once it has a clip). */
    private val draftId = openDraft ?: VideoStore.newId()
    /** True for a brand-new video (the screen opens the clip picker straight away). */
    val isNew = openDraft == null
    /** The project as last exported: closing right after an export doesn't turn it back into a draft. */
    private var exported: VideoProject? = null

    private val _project = MutableStateFlow(openDraft?.let { VideoStore.load(app, it) }?.let { p -> p.copy(clips = p.clips.filter { canRead(it.uri) }) } ?: VideoProject())
    val project: StateFlow<VideoProject> = _project.asStateFlow()
    @Volatile private var saved: VideoProject? = _project.value
    private val undo = ArrayDeque<VideoProject>()
    private val redo = ArrayDeque<VideoProject>()
    private val _canUndo = MutableStateFlow(false); val canUndo = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false); val canRedo = _canRedo.asStateFlow()

    private val _playhead = MutableStateFlow(0L); val playhead = _playhead.asStateFlow()
    private val _playing = MutableStateFlow(false); val playing = _playing.asStateFlow()
    private val _selection = MutableStateFlow<Selection>(Selection.None); val selection = _selection.asStateFlow()
    private val _frame = MutableStateFlow<Bitmap?>(null); val frame = _frame.asStateFlow()
    private val _frameVersion = MutableStateFlow(0); val frameVersion = _frameVersion.asStateFlow()
    private val _export = MutableStateFlow<ExportUi>(ExportUi.Idle); val export = _export.asStateFlow()
    private val _busy = MutableStateFlow<String?>(null); val busy = _busy.asStateFlow()

    /** Small pre-decoded copies of the clips (and their cut-outs) so the preview plays smoothly. */
    private val proxies = ProxyStore(app)
    val proxyStatus = proxies.status
    private var renderer: VideoRenderer? = null
    private val renderLock = Mutex()
    private var stillJob: Job? = null
    private var playJob: Job? = null
    private var audio: AudioTrack? = null
    private var buffers = arrayOfNulls<Bitmap>(2)
    private var bufIndex = 0

    init {
        proxies.prune(_project.value.clips.map { it.uri })
        syncProxies()
        requestStill()
    }

    /** Starts preparing any clip that isn't yet (cheap when everything is ready). */
    private var lastNeeds: Pair<List<Uri>, Map<Uri, List<LongRange>>>? = null
    private fun syncProxies() {
        val p = _project.value
        val now = p.clips.map { it.uri } to p.cutoutNeeds()
        if (now == lastNeeds) return
        lastNeeds = now
        proxies.ensure(now.first, now.second)
    }

    private fun canRead(uri: Uri) = runCatching { ctx.contentResolver.openFileDescriptor(uri, "r")?.close(); true }.getOrDefault(false)

    // ---- Editing -----------------------------------------------------------------------------------------

    /** Applies an edit. [record] = false for live drags (one undo step is recorded when the drag starts). */
    fun edit(record: Boolean = true, change: (VideoProject) -> VideoProject) {
        val before = _project.value
        val after = change(before)
        if (after == before) return
        if (record) { undo.addLast(before); if (undo.size > 60) undo.removeFirst(); redo.clear() }
        _project.value = after.copy(texts = after.texts.sortedBy { it.startMs })
        _playhead.value = _playhead.value.coerceIn(0, (after.durationMs - 1).coerceAtLeast(0))
        _canUndo.value = undo.isNotEmpty(); _canRedo.value = redo.isNotEmpty()
        renderer?.sync(after)
        syncProxies() // cheap unless the clips or the texts behind the subject changed
        requestStill()
        scheduleSave()
    }

    /** Call when a drag starts so the whole drag is one undo step. */
    fun beginGesture() { undo.addLast(_project.value); if (undo.size > 60) undo.removeFirst(); redo.clear(); _canUndo.value = true; _canRedo.value = false }

    fun undo() { val p = undo.removeLastOrNull() ?: return; redo.addLast(_project.value); _project.value = p; afterHistory() }
    fun redo() { val p = redo.removeLastOrNull() ?: return; undo.addLast(_project.value); _project.value = p; afterHistory() }
    private fun afterHistory() { _canUndo.value = undo.isNotEmpty(); _canRedo.value = redo.isNotEmpty(); renderer?.sync(_project.value); syncProxies(); requestStill(); scheduleSave() }

    private var saveJob: Job? = null
    private fun scheduleSave() { saveJob?.cancel(); saveJob = viewModelScope.launch(Dispatchers.IO) { delay(600); saveDraft() } }

    private var thumbAt = 0L
    /** Saves the draft, and now and then its card picture (the current preview) for Library. */
    private suspend fun saveDraft(withThumb: Boolean = false) {
        val p = _project.value
        if (p == exported) return
        if (p != saved) { VideoStore.save(ctx, draftId, p); saved = p } // unchanged: keep its "edited" time
        if (p.clips.isNotEmpty() && (withThumb || System.currentTimeMillis() - thumbAt > 4000)) {
            thumbAt = System.currentTimeMillis()
            renderLock.withLock { _frame.value?.takeIf { !it.isRecycled }?.let { VideoStore.saveThumb(ctx, draftId, it) } }
        }
    }

    fun select(s: Selection) { _selection.value = s }

    /** Adds videos and photos (in the order picked) at the end, or at clip position [at]. */
    fun addClips(uris: List<Uri>, at: Int? = null) {
        viewModelScope.launch {
            _busy.value = "Adding clips…"
            val clips = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    if (VideoProbe.isPhoto(ctx, uri)) photoClip(uri)
                    else VideoProbe.duration(ctx, uri).takeIf { it > 0 }?.let { VideoClip(newId(), uri, it) }
                }
            }
            _busy.value = null
            if (clips.isEmpty()) return@launch
            val index = (at ?: _project.value.clips.size).coerceIn(0, _project.value.clips.size)
            edit { p -> p.copy(clips = p.clips.toMutableList().apply { addAll(index, clips) }) }
            seek(_project.value.clipStarts().getOrElse(index) { 0L })
            _selection.value = Selection.Clip(clips.first().id)
        }
    }

    private fun photoClip(uri: Uri, lengthMs: Long = PHOTO_DEFAULT_MS) =
        VideoClip(newId(), uri, PHOTO_MAX_MS, trimEndMs = lengthMs.coerceIn(MIN_CLIP_MS, PHOTO_MAX_MS), photo = true, volume = 0f)

    /** Moves a clip so it becomes clip number [index] (0 = first). */
    fun moveClipTo(id: Long, index: Int) = edit { p ->
        val i = p.clips.indexOfFirst { it.id == id }
        if (i < 0) p else p.copy(clips = p.clips.toMutableList().apply { val c = removeAt(i); add(index.coerceIn(0, size), c) })
    }

    /**
     * Turns a picture or sticker layer into a photo clip at clip position [index] (dragged from its lane into the
     * video lane). It keeps the time it was on screen as its length.
     */
    fun pictureToClip(textId: Long, index: Int) {
        val t = text(textId) ?: return
        val path = t.image ?: return
        val clip = photoClip(Uri.fromFile(java.io.File(path)), t.endMs - t.startMs).copy(motion = PhotoMotion.NONE)
        edit { p -> p.copy(texts = p.texts.filterNot { it.id == textId }, clips = p.clips.toMutableList().apply { add(index.coerceIn(0, size), clip) }) }
        _selection.value = Selection.Clip(clip.id)
        seek(_project.value.clipStarts().getOrElse(index.coerceIn(0, _project.value.clips.lastIndex)) { 0L })
    }

    /** Moves a text or picture (with its keyframes) so it starts at [startMs]. */
    fun moveTextTo(id: Long, startMs: Long) = updateText(id) { v ->
        val len = v.endMs - v.startMs
        v.shifted(startMs.coerceIn(0, (_project.value.durationMs - len).coerceAtLeast(0)) - v.startMs)
    }

    /** Perspective corners (see TextLayer.perspective), or null for flat; a bent text is straightened first. */
    fun setPerspective(id: Long, corners: List<Float>?, record: Boolean = true) = updateText(id, record) { v ->
        v.copy(style = v.style.copy(perspective = corners, curve = null, wrap = if (corners != null) null else v.style.wrap),
            bend = if (corners != null) Animated(0f) else v.bend)
    }

    /**
     * Wraps the words round the subject like a spinning ring ([on] false = flat again): the far half passes behind the
     * person, the near half in front. Perspective, bend and 3D material can't follow a ring, so they are cleared.
     * Turning it on plays the first seconds so the spin is seen at once.
     */
    fun setWrap(id: Long, on: Boolean) {
        updateText(id) { v ->
            v.copy(
                style = v.style.copy(
                    wrap = if (on) 0f else null, perspective = if (on) null else v.style.perspective, curve = null,
                    material = if (on) com.hinterlay.app.editor.TextMaterial.NONE else v.style.material,
                    behindSubject = if (on) true else v.style.behindSubject,
                    sizeRel = if (on) v.style.sizeRel.coerceAtMost(com.hinterlay.app.editor.RING_LETTER_MAX) else v.style.sizeRel,
                ),
                bend = if (on) Animated(0f) else v.bend,
            )
        }
        if (on) {
            com.hinterlay.app.cloud.Track.event("wrap_used", "where" to "video")
            text(id)?.let { previewRange(it.startMs, minOf(it.endMs, it.startMs + 4000)) }
        }
    }

    fun clip(id: Long) = _project.value.clips.firstOrNull { it.id == id }
    fun text(id: Long) = _project.value.texts.firstOrNull { it.id == id }

    fun updateClip(id: Long, record: Boolean = true, f: (VideoClip) -> VideoClip) = edit(record) { p -> p.copy(clips = p.clips.map { if (it.id == id) f(it) else it }) }
    fun updateText(id: Long, record: Boolean = true, f: (VideoText) -> VideoText) = edit(record) { p -> p.copy(texts = p.texts.map { if (it.id == id) f(it) else it }) }

    /** The clip dropped in the bin over the preview. */
    fun deleteClip(id: Long) {
        edit { p -> p.copy(clips = p.clips.filterNot { it.id == id }) }
        if (_selection.value == Selection.Clip(id)) _selection.value = Selection.None
        com.hinterlay.app.cloud.Track.event("clip_binned")
    }

    fun deleteSelected() {
        when (val s = _selection.value) {
            is Selection.Clip -> edit { p -> p.copy(clips = p.clips.filterNot { it.id == s.id }) }
            is Selection.Text -> edit { p -> p.copy(texts = p.texts.filterNot { it.id == s.id }) }
            is Selection.Voice -> edit { p -> p.copy(voices = p.voices.filterNot { it.id == s.id }) } // file kept for undo
            is Selection.Fx -> edit { p -> p.copy(fx = p.fx.filterNot { it.id == s.id }) }
            Selection.None -> return
        }
        _selection.value = Selection.None
    }

    fun duplicateSelected() {
        when (val s = _selection.value) {
            is Selection.Clip -> edit { p -> val i = p.clips.indexOfFirst { it.id == s.id }; if (i < 0) p else p.copy(clips = p.clips.toMutableList().apply { add(i + 1, p.clips[i].copy(id = newId())) }) }
            is Selection.Text -> { val t = text(s.id) ?: return; val id = newId(); edit { p -> p.copy(texts = p.texts + t.copy(id = id, style = t.style.copy(id = id, y = (t.style.y + 0.08f).coerceAtMost(0.9f)), position = t.position.copy(baseY = (t.position.baseY + 0.08f).coerceAtMost(0.9f)))) }; _selection.value = Selection.Text(id) }
            is Selection.Voice, is Selection.Fx, Selection.None -> Unit
        }
    }

    /** Splits the clip under the playhead in two. */
    fun splitAtPlayhead() {
        val p = _project.value
        val (i, local) = p.clipAt(_playhead.value) ?: return
        val c = p.clips[i]
        if (c.photo) { // a photo is split by length: both halves show the whole picture
            if (local < 200 || c.playedMs - local < 200) return
            val first = (local * c.speed).toLong()
            val second = c.copy(id = newId(), trimStartMs = 0, trimEndMs = c.trimEndMs - c.trimStartMs - first, transition = Transition.NONE)
            edit { it.copy(clips = it.clips.toMutableList().apply { set(i, c.copy(trimStartMs = 0, trimEndMs = first)); add(i + 1, second) }) }
            _selection.value = Selection.Clip(second.id)
            return
        }
        val cut = c.sourceTimeMs(local)
        if (cut - c.trimStartMs < 200 || c.trimEndMs - cut < 200) return
        val second = c.copy(id = newId(), trimStartMs = cut, transition = Transition.NONE)
        edit { it.copy(clips = it.clips.toMutableList().apply { set(i, c.copy(trimEndMs = cut)); add(i + 1, second) }) }
        _selection.value = Selection.Clip(second.id)
    }

    /** Where a freeze frame goes against the clip under the playhead. */
    enum class FreezeAt { BEFORE, SPLIT, AFTER }

    /**
     * Where to put the freeze when the playhead is [localMs] into a clip that plays for [playedMs]. Splitting a clip
     * leaves two pieces, and a piece shorter than [MIN_CLIP_MS] can't exist, so near either end the freeze goes
     * before or after the whole clip instead.
     */
    private fun freezePlacement(localMs: Long, playedMs: Long): FreezeAt {
        val toEnd = playedMs - localMs
        return when {
            localMs >= MIN_CLIP_MS && toEnd >= MIN_CLIP_MS -> FreezeAt.SPLIT
            // Too close to an end to split: hold before or after the whole clip, whichever end is nearer.
            localMs <= toEnd -> FreezeAt.BEFORE
            else -> FreezeAt.AFTER
        }
    }

    /**
     * Freeze frame: the picture at the playhead holds still for [lengthMs], then the clip plays on. The frame is saved
     * as a JPEG and becomes a photo clip (no motion, the clip's own colour look) between the two halves of the clip;
     * everything later on the timeline moves along with the video ([VideoProject.withGap]).
     */
    fun freezeAtPlayhead(lengthMs: Long = com.hinterlay.app.video.FREEZE_DEFAULT_MS) {
        val p = _project.value
        val at = _playhead.value
        val (i, local) = p.clipAt(at) ?: return
        val c = p.clips[i]
        if (c.photo) return // a photo is already still
        val src = c.sourceTimeMs(local)
        viewModelScope.launch {
            _busy.value = "Freezing the frame…"
            // The exact frame, upright: the retriever path (as reversed clips use), long side up to 2560 px.
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    com.hinterlay.app.video.ClipFrames(ctx, c.uri, FREEZE_MAX_DIM, backwards = true).use { frames ->
                        val b = frames.frameAt(src) ?: return@runCatching null
                        java.io.File(ctx.filesDir, "video/media").apply { mkdirs() }.let { java.io.File(it, "freeze_${newId()}.jpg") }.also { out ->
                            out.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        }
                    }
                }.getOrNull()
            }
            _busy.value = null
            if (file == null) { android.util.Log.w("VideoEditor", "freeze: no frame at $src ms of ${c.uri}"); return@launch }
            val freeze = photoClip(Uri.fromFile(file), lengthMs).copy(motion = PhotoMotion.NONE, adjust = c.adjust)
            val clipStart = p.clipStarts()[i]
            val where = freezePlacement(local, c.playedMs)
            val gapAt = when (where) { FreezeAt.BEFORE -> clipStart; FreezeAt.SPLIT -> at; FreezeAt.AFTER -> clipStart + c.playedMs }
            edit { pr ->
                val j = pr.clips.indexOfFirst { it.id == c.id }
                if (j < 0) pr else {
                    val cur = pr.clips[j]
                    val parts: List<VideoClip> = when (where) {
                        FreezeAt.BEFORE -> listOf(freeze.copy(transition = cur.transition, transitionMs = cur.transitionMs), cur.copy(transition = Transition.NONE))
                        FreezeAt.AFTER -> listOf(cur, freeze)
                        FreezeAt.SPLIT -> {
                            // A reversed clip plays from trimEnd down to trimStart, so its first piece is the upper part.
                            val first = if (cur.reversed) cur.copy(trimStartMs = src) else cur.copy(trimEndMs = src)
                            val second = (if (cur.reversed) cur.copy(trimEndMs = src) else cur.copy(trimStartMs = src))
                                .copy(id = newId(), transition = Transition.NONE)
                            listOf(first, freeze, second)
                        }
                    }
                    pr.withGap(gapAt, freeze.playedMs).copy(clips = pr.clips.toMutableList().apply { removeAt(j); addAll(j, parts) })
                }
            }
            _selection.value = Selection.Clip(freeze.id)
            seek(gapAt)
        }
    }

    fun moveClip(id: Long, by: Int) = edit { p ->
        val i = p.clips.indexOfFirst { it.id == id }; val j = (i + by).coerceIn(0, p.clips.lastIndex)
        if (i < 0 || i == j) p else p.copy(clips = p.clips.toMutableList().apply { add(j, removeAt(i)) })
    }

    fun addText() {
        val p = _project.value
        val id = newId()
        val start = _playhead.value.coerceAtMost((p.durationMs - 500).coerceAtLeast(0))
        val style = TextLayer(id = id, text = DEFAULT_TEXT, sizeRel = 0.2f, y = 0.3f, behindSubject = true)
        val t = VideoText(id, style, start, (start + 3000).coerceAtMost(p.durationMs.coerceAtLeast(start + 1000)))
        edit { it.copy(texts = it.texts + t) }
        _selection.value = Selection.Text(id)
    }

    // ---- Pictures and stickers ---------------------------------------------------------------------------

    /**
     * Adds a picture as a layer at the playhead, behind the subject. With [cutOut] only its own subject is kept
     * (background removed on the phone), so it looks like a sticker. Stickers from the WhatsApp pack keep
     * their transparency as they are.
     */
    fun addPicture(uri: Uri?, file: java.io.File?, cutOut: Boolean, label: String, design: String? = null) {
        viewModelScope.launch {
            _busy.value = if (cutOut) "Cutting out the subject…" else "Adding…"
            val saved = withContext(Dispatchers.Default) { com.hinterlay.app.render.PictureImport.prepare(ctx, uri, file, cutOut, "video/media") }
            _busy.value = null
            val (f, aspect) = saved ?: return@launch
            val p = _project.value
            val id = newId()
            val start = _playhead.value.coerceAtMost((p.durationMs - 500).coerceAtLeast(0))
            val style = TextLayer(id = id, text = label, sizeRel = 0.5f, y = 0.4f, behindSubject = true)
            val t = VideoText(id, style, start, (start + 3000).coerceAtMost(p.durationMs.coerceAtLeast(start + 1000)),
                enter = TextAnim.POP, image = f.path, imageAspect = aspect, design = design)
            edit { it.copy(texts = it.texts + t) }
            _selection.value = Selection.Text(id)
        }
    }

    // ---- Story looks --------------------------------------------------------------------------------------

    /** Reads the picked photos and finds the subject in each (for the story looks' pop-out). */
    suspend fun storyPhotos(uris: List<Uri>): List<com.hinterlay.app.video.StoryPhoto> =
        withContext(Dispatchers.Default) { com.hinterlay.app.video.StoryLooks.load(ctx, uris) }

    /**
     * Adds a finished story at the end of the video (or as the whole video when it is empty): a still background
     * clip and, on top, the framed photos, cards and words as ordinary pictures and texts that pop in one by one.
     * One undo step.
     */
    fun addStory(plan: com.hinterlay.app.video.StoryPlan) {
        viewModelScope.launch {
            _busy.value = "Making your story…"
            val dir = java.io.File(ctx.filesDir, "video/media").apply { mkdirs() }
            val files = withContext(Dispatchers.IO) {
                fun save(b: android.graphics.Bitmap, name: String, png: Boolean) = java.io.File(dir, "story_${newId()}_$name." + (if (png) "png" else "jpg")).also { f ->
                    f.outputStream().use { b.compress(if (png) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, if (png) 100 else 92, it) }
                }
                save(plan.background, "bg", png = false) to plan.pieces.map { save(it.picture, "piece", png = true) }
            }
            _busy.value = null
            val len = com.hinterlay.app.video.StoryLooks.LENGTH_MS
            val start = _project.value.durationMs
            val bg = photoClip(Uri.fromFile(files.first), len).copy(motion = PhotoMotion.NONE)
            val items = plan.pieces.mapIndexed { i, pc ->
                val id = newId()
                VideoText(id, TextLayer(id = id, text = pc.label, sizeRel = pc.width, x = pc.x, y = pc.y, rotation = pc.rotation, behindSubject = false),
                    start + pc.delayMs, start + len, enter = TextAnim.POP, exit = TextAnim.NONE, enterMs = 500,
                    image = files.second[i].path, imageAspect = pc.picture.height.toFloat() / pc.picture.width)
            } + plan.words.map { wd ->
                val id = newId()
                VideoText(id, wd.style.copy(id = id), start + wd.delayMs, start + len, enter = TextAnim.RISE, exit = TextAnim.NONE, enterMs = 500)
            }
            val wasEmpty = _project.value.clips.isEmpty()
            edit { p -> p.copy(clips = p.clips + bg, texts = p.texts + items, ratio = if (wasEmpty) VideoRatio.Story else p.ratio) }
            _selection.value = Selection.None
            seek(start + 2000) // every piece is in by then
        }
    }

    // ---- Reverse ------------------------------------------------------------------------------------------

    fun toggleReverse(id: Long) = updateClip(id) { it.copy(reversed = !it.reversed) }

    /**
     * Reverses only part of a clip: [fromMs]..[toMs] (times inside the clip as it plays) become their own
     * piece, played backwards; the parts before and after stay as they were.
     */
    fun reversePart(id: Long, fromMs: Long, toMs: Long) {
        val p = _project.value
        val i = p.clips.indexOfFirst { it.id == id }
        if (i < 0) return
        val c = p.clips[i]
        val a = c.sourceTimeMs(minOf(fromMs, toMs)); val b = c.sourceTimeMs(maxOf(fromMs, toMs))
        val lo = minOf(a, b); val hi = maxOf(a, b)
        if (hi - lo < 200) return
        val pieces = mutableListOf<VideoClip>()
        val mid = c.copy(id = newId(), trimStartMs = lo, trimEndMs = hi, reversed = !c.reversed, transition = Transition.NONE)
        // In play order: what comes before the part, the part (backwards), what comes after.
        val before = if (c.reversed) c.copy(trimStartMs = hi) else c.copy(trimEndMs = lo)
        val after = (if (c.reversed) c.copy(trimEndMs = lo) else c.copy(trimStartMs = hi)).copy(id = newId(), transition = Transition.NONE)
        if (before.trimEndMs - before.trimStartMs >= 150) pieces += before
        pieces += if (pieces.isEmpty()) mid.copy(transition = c.transition, transitionMs = c.transitionMs) else mid
        if (after.trimEndMs - after.trimStartMs >= 150) pieces += after
        edit { it.copy(clips = it.clips.toMutableList().apply { removeAt(i); addAll(i, pieces) }) }
        _selection.value = Selection.Clip(mid.id)
    }

    // ---- Voice-over ---------------------------------------------------------------------------------------

    private var recorder: com.hinterlay.app.audio.VoiceRecorder? = null
    private var recordFile: java.io.File? = null
    private var recordStart = 0L
    private val _recording = MutableStateFlow(false); val recording = _recording.asStateFlow()
    /** Microphone level 0..1 while recording, for the meter. */
    private val _micLevel = MutableStateFlow(0f); val micLevel = _micLevel.asStateFlow()
    /** The take being recorded, drawn growing in the voice lane (null when not recording). */
    data class LiveTake(val startMs: Long, val durationMs: Long, val peaks: FloatArray)
    private val _liveTake = MutableStateFlow<LiveTake?>(null); val liveTake = _liveTake.asStateFlow()

    /** Waveforms of voice-overs for their timeline bars (computed once per item, off the main thread). */
    private val waveCache = java.util.concurrent.ConcurrentHashMap<String, FloatArray>()
    suspend fun waveform(v: VoiceOver, bars: Int): FloatArray {
        val key = "${v.path}|${v.source}|${v.offsetMs}|${v.durationMs}|${v.speed}|$bars"
        waveCache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            val pcm = if (v.source == null) com.hinterlay.app.audio.VoiceRecorder.read(java.io.File(v.path))?.let { raw ->
                val a = (v.offsetMs * Music.RATE / 1000).toInt().coerceIn(0, raw.size)
                raw.copyOfRange(a, minOf(raw.size, a + (v.durationMs * Music.RATE / 1000).toInt()))
            } else runCatching { AudioMix.voicePcm(ctx, v.copy(noise = com.hinterlay.app.video.NoiseReduction.OFF, boost = false)) }.getOrNull()
            com.hinterlay.app.audio.VoiceRecorder.peaksOf(pcm ?: ShortArray(0), bars)
        }.also { waveCache[key] = it }
    }

    /** Starts recording at the playhead while the video plays silently. False if the microphone can't start. */
    fun startVoice(): Boolean {
        if (_recording.value || _project.value.clips.isEmpty()) return false
        pause()
        if (_playhead.value >= _project.value.durationMs - 300) _playhead.value = 0
        val f = java.io.File(java.io.File(ctx.filesDir, "video/voice").apply { mkdirs() }, "${newId()}.wav")
        val r = com.hinterlay.app.audio.VoiceRecorder(f)
        if (!r.start()) return false
        recorder = r; recordFile = f; recordStart = _playhead.value
        _recording.value = true
        playRange(null, null, muted = true)
        viewModelScope.launch {
            while (_recording.value) {
                _micLevel.value = r.level
                _liveTake.value = LiveTake(recordStart, r.recordedMs, r.envelope())
                delay(50)
            }
            _micLevel.value = 0f; _liveTake.value = null
        }
        return true
    }

    /** Stops recording; the take becomes a voice-over clip on the timeline (selected). */
    fun stopVoice() {
        val r = recorder ?: return
        recorder = null
        _recording.value = false
        pause()
        val ms = r.stop()
        val f = recordFile ?: return
        if (ms < 300) { f.delete(); return }
        val v = VoiceOver(newId(), f.path, recordStart, ms.coerceAtMost(_project.value.durationMs - recordStart))
        edit { it.copy(voices = it.voices + v) }
        _selection.value = Selection.Voice(v.id)
    }

    /**
     * Text to speech: the made WAV becomes a voice-over at the playhead (no noise clean-up or boost: it is already
     * clean), and with [asText] the words show as a text for as long as they are spoken.
     */
    /** Every blend mode applied to text [id] on the current preview frame, as small tiles (empty if it isn't on screen). */
    suspend fun blendSamples(id: Long, w: Int, h: Int): Map<com.hinterlay.app.video.TextBlend, android.graphics.Bitmap> {
        val t = text(id) ?: return emptyMap()
        val layer = t.layerAt(_playhead.value) ?: return emptyMap()
        val frame = _frame.value?.takeIf { !it.isRecycled }?.let { runCatching { it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull() } ?: return emptyMap()
        return withContext(Dispatchers.Default) {
            try {
                com.hinterlay.app.video.TextBlend.entries.mapNotNull { b -> com.hinterlay.app.video.blendSample(frame, t, layer, b, w, h)?.let { b to it } }.toMap()
            } finally { frame.recycle() }
        }
    }

    // ---- Effects lane.
    /** Adds [kind] at the playhead for 2 s (a flash 0.6 s), or to the end if shorter, and selects it. */
    fun addFx(kind: com.hinterlay.app.video.FxKind) {
        val p = _project.value
        if (p.durationMs <= 0) return
        val start = _playhead.value.coerceIn(0, (p.durationMs - 300).coerceAtLeast(0))
        val len = if (kind == com.hinterlay.app.video.FxKind.FLASH) 600L else 2000L
        val f = com.hinterlay.app.video.VideoFx(newId(), kind, start, minOf(p.durationMs, start + len).coerceAtLeast(start + 300))
        edit { it.copy(fx = it.fx + f) }
        _selection.value = Selection.Fx(f.id)
        previewRange(f.startMs, f.endMs)
    }
    fun fx(id: Long) = _project.value.fx.firstOrNull { it.id == id }

    /** Every effect drawn on the current preview frame, tile-sized (the subject ones use a quick cut-out). */
    suspend fun fxSamples(w: Int, h: Int, group: com.hinterlay.app.video.FxGroup): Map<com.hinterlay.app.video.FxKind, android.graphics.Bitmap> {
        val frame = _frame.value?.takeIf { !it.isRecycled }?.let { runCatching { it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull() } ?: return emptyMap()
        return withContext(Dispatchers.Default) {
            try {
                val kinds = com.hinterlay.app.video.FxKind.entries.filter { it.group == group }
                val mask = if (group != com.hinterlay.app.video.FxGroup.SUBJECT) null else runCatching { com.hinterlay.app.video.PeopleMask().use { pm -> pm.mask(frame)?.copy(android.graphics.Bitmap.Config.ALPHA_8, false) } }.getOrNull()
                val painter = com.hinterlay.app.video.FxPainter(w, h)
                try { kinds.associateWith { painter.sample(frame, mask, it) } }
                finally { painter.release(); mask?.recycle() }
            } finally { frame.recycle() }
        }
    }
    fun updateFx(id: Long, record: Boolean = true, f: (com.hinterlay.app.video.VideoFx) -> com.hinterlay.app.video.VideoFx) =
        edit(record) { p -> p.copy(fx = p.fx.map { if (it.id == id) f(it) else it }) }

    // ---- Cover: frame 0 of the export shows it.
    fun setCoverAt(ms: Long) = edit { it.copy(coverMs = ms.coerceIn(0, (it.durationMs - 1).coerceAtLeast(0)), coverImage = null) }
    fun clearCover() = edit { it.copy(coverMs = null, coverImage = null) }

    /** Copies a picture from the phone (at most 2160 px) into app storage and makes it the cover. */
    fun setCoverImage(uri: android.net.Uri) = viewModelScope.launch {
        val f = withContext(Dispatchers.IO) {
            runCatching {
                val src = com.hinterlay.app.render.ImageLoader.decode(ctx, uri)
                val sc = minOf(1f, 2160f / maxOf(src.width, src.height))
                val b = if (sc < 1f) android.graphics.Bitmap.createScaledBitmap(src, (src.width * sc).toInt(), (src.height * sc).toInt(), true) else src
                java.io.File(ctx.filesDir, "video/media").apply { mkdirs() }.let { java.io.File(it, "cover_${newId()}.jpg") }.also { out ->
                    out.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                }
            }.getOrNull()
        } ?: return@launch
        edit { it.copy(coverImage = f.path, coverMs = null) }
    }

    /** A small picture of the cover for the timeline tile and the cover sheet (null = none set). */
    suspend fun coverThumb(): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        val p = _project.value
        p.coverImage?.let { path ->
            return@withContext runCatching { android.graphics.BitmapFactory.decodeFile(path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull()
        }
        val ms = p.coverMs ?: return@withContext null
        val (ci, local) = p.clipAt(ms) ?: return@withContext null
        val c = p.clips[ci]
        VideoProbe.thumb(ctx, c.uri, c.sourceTimeMs(local), 240)
    }

    /** Words into lines of at most [width] characters (a longer single word gets its own line). */
    private fun wrapWords(text: String, width: Int): List<String> {
        val out = ArrayList<String>(); val line = StringBuilder()
        for (w in text.trim().split(Regex("\\s+"))) {
            if (line.isNotEmpty() && line.length + 1 + w.length > width) { out.add(line.toString()); line.clear() }
            if (line.isNotEmpty()) line.append(' ')
            line.append(w)
        }
        if (line.isNotEmpty()) out.add(line.toString())
        return out
    }

    /**
     * Subtitles from an .srt file: each cue becomes a caption (in front of the subject, near the bottom, wrapped)
     * for its time. Cues past the end of the video are left out; ones running past it are cut. Returns how many
     * were added (0 = none readable), or null when the file couldn't be read.
     */
    suspend fun importSubtitles(uri: android.net.Uri): Int? {
        val raw = withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        } ?: return null
        if (raw.size > 2_000_000) return null
        val cues = com.hinterlay.app.video.Srt.parse(String(raw, Charsets.UTF_8))
        val dur = _project.value.durationMs
        val texts = cues.filter { it.startMs < dur - 100 }.map { c ->
            val id = newId()
            val lines = wrapWords(c.text.take(160), 26)
            val size = when (lines.size) { 1 -> 0.06f; 2 -> 0.052f; else -> 0.045f }
            VideoText(id, TextLayer(id = id, text = lines.joinToString("\n"), sizeRel = size, y = 0.85f, behindSubject = false),
                c.startMs, minOf(c.endMs, dur))
        }
        if (texts.isNotEmpty()) edit { it.copy(texts = it.texts + texts) }
        return texts.size
    }

    fun addSpeech(file: java.io.File, ms: Long, words: String, asText: Boolean) {
        val p = _project.value
        val start = _playhead.value.coerceAtMost((p.durationMs - 300).coerceAtLeast(0))
        val len = ms.coerceAtMost(p.durationMs - start).coerceAtLeast(300)
        val v = VoiceOver(newId(), file.path, start, len, noise = com.hinterlay.app.video.NoiseReduction.OFF, boost = false)
        val t = if (asText) {
            val id = newId()
            // Caption-style: wrapped into short lines so it stays inside the frame; smaller when it runs long.
            val lines = wrapWords(words.take(140), 22)
            val size = when (lines.size) { 1 -> 0.07f; 2 -> 0.06f; 3 -> 0.052f; else -> 0.045f }
            VideoText(id, TextLayer(id = id, text = lines.joinToString("\n"), sizeRel = size, y = 0.8f, behindSubject = false), start, start + len)
        } else null
        edit { it.copy(voices = it.voices + v, texts = if (t != null) it.texts + t else it.texts) }
        _selection.value = Selection.Voice(v.id)
    }

    /** Cuts the selected voice-over (or detached sound) in two at the playhead. */
    fun splitVoiceAtPlayhead() {
        val id = (_selection.value as? Selection.Voice)?.id ?: return
        val v = voice(id) ?: return
        val at = _playhead.value - v.startMs
        if (at < 100 || at > v.durationMs - 100) return
        val srcAt = (at * v.speed).toLong()
        val second = v.copy(id = newId(), startMs = v.startMs + at, durationMs = v.durationMs - at, offsetMs = v.offsetMs + srcAt)
        edit { p -> p.copy(voices = p.voices.flatMap { if (it.id == id) listOf(it.copy(durationMs = at, pristine = false), second.copy(pristine = false)) else listOf(it) }) }
        _selection.value = Selection.Voice(second.id)
    }

    fun voice(id: Long) = _project.value.voices.firstOrNull { it.id == id }
    fun updateVoice(id: Long, record: Boolean = true, f: (VoiceOver) -> VoiceOver) = edit(record) { p ->
        p.copy(voices = p.voices.map { if (it.id == id) f(it).let { n -> if (n != it) n.copy(pristine = false) else n } else it })
    }

    /**
     * Takes a clip's own sound off into its own item in the voice lane, at the same place and with the same volume,
     * speed and clean-up, so it can be moved, split or cleaned on its own. The clip goes silent.
     */
    fun detachAudio(clipId: Long) {
        val p = _project.value
        val i = p.clips.indexOfFirst { it.id == clipId }.takeIf { it >= 0 } ?: return
        val c = p.clips[i]
        if (c.photo || c.reversed || c.audioDetached) return
        val v = VoiceOver(newId(), "", p.clipStarts()[i], c.playedMs, c.volume.coerceAtLeast(0.05f), c.clean, c.boost,
            offsetMs = c.trimStartMs, source = c.uri, speed = c.speed, fromClip = c.id, pristine = true)
        edit { q -> q.copy(clips = q.clips.map { if (it.id == clipId) it.copy(audioDetached = true) else it }, voices = q.voices + v) }
        _selection.value = Selection.Voice(v.id)
    }

    /** The unchanged detached sound of [clipId], if there is one (only that can go back to its clip). */
    fun reattachable(clipId: Long): VoiceOver? = _project.value.voices.firstOrNull { it.fromClip == clipId && it.pristine }

    fun reattachAudio(clipId: Long) {
        val v = reattachable(clipId) ?: return
        edit { q -> q.copy(clips = q.clips.map { if (it.id == clipId) it.copy(audioDetached = false) else it }, voices = q.voices.filterNot { it.id == v.id }) }
        _selection.value = Selection.Clip(clipId)
    }

    /** Mute or unmute a clip's own sound (volume 0, or back to as recorded). */
    fun setClipMuted(clipId: Long, muted: Boolean) = updateClip(clipId) { c -> c.copy(volume = if (muted) 0f else if (c.volume < 0.01f) 1f else c.volume) }
    fun setDuckMusic(on: Boolean) = edit { it.copy(duckMusic = on) }

    fun setRatio(r: VideoRatio) { edit { it.copy(ratio = r) }; rebuildRenderer() }
    fun setFill(fill: Boolean) = edit { it.copy(fill = fill) }
    fun setMusic(m: VideoMusic?) { edit { it.copy(music = m) } }
    fun builtInMusic(track: Music.Track) = setMusic(VideoMusic(null, track, track.label))
    fun pickedMusic(uri: Uri, fallback: String) {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        // Document URIs end in a media id ("audio:1000000088"); ask the provider for the real file name.
        val name = runCatching {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: fallback
        setMusic(VideoMusic(uri, null, name))
    }

    // ---- Keyframes (all at the playhead) -----------------------------------------------------------------

    /** The ◆ button: removes keyframes at the playhead if there are any, otherwise keys every property. */
    fun toggleKeyframe(id: Long) {
        val t = text(id) ?: return
        val at = _playhead.value.coerceIn(t.startMs, t.endMs - 1)
        val hasKey = t.keyTimes.any { kotlin.math.abs(it - at) <= com.hinterlay.app.video.KEY_SNAP_MS }
        updateText(id) { v ->
            if (hasKey) v.copy(position = v.position.removeKey(at), scale = v.scale.removeKey(at), rotation = v.rotation.removeKey(at), opacity = v.opacity.removeKey(at), bend = v.bend.removeKey(at), spacing = v.spacing.removeKey(at))
            else v.copy(position = v.position.addKey(at), scale = v.scale.addKey(at), rotation = v.rotation.addKey(at), opacity = v.opacity.addKey(at), bend = v.bend.addKey(at), spacing = v.spacing.addKey(at))
        }
    }

    fun setEasingAtPlayhead(id: Long, e: Easing) {
        val at = _playhead.value
        updateText(id) { v -> v.copy(position = v.position.setEasing(at, e), scale = v.scale.setEasing(at, e), rotation = v.rotation.setEasing(at, e), opacity = v.opacity.setEasing(at, e), bend = v.bend.setEasing(at, e), spacing = v.spacing.setEasing(at, e)) }
    }

    fun setPath(id: Long, shape: PathShape) = updateText(id) { it.copy(position = it.position.copy(path = shape)) }

    /** Moves the text on the preview. With keyframes this edits/creates the key at the playhead (auto-key). */
    /** The time an edit keys at: an existing key of this text within a few frames of the playhead (any
     *  property), so all properties share key times and diamonds don't pile up; else the playhead. */
    private fun keyTime(v: VideoText): Long {
        val t = _playhead.value
        return v.keyTimes.filter { kotlin.math.abs(it - t) <= com.hinterlay.app.video.KEY_SNAP_MS }.minByOrNull { kotlin.math.abs(it - t) } ?: t
    }

    fun moveText(id: Long, x: Float, y: Float, record: Boolean) = updateText(id, record) { v -> v.copy(position = v.position.set(keyTime(v), x.coerceIn(-0.2f, 1.2f), y.coerceIn(-0.2f, 1.2f), v.hasKeys)) }
    fun scaleText(id: Long, s: Float, record: Boolean) = updateText(id, record) { v -> v.copy(scale = v.scale.set(keyTime(v), s.coerceIn(0.1f, 6f), v.hasKeys)) }
    fun rotateText(id: Long, deg: Float, record: Boolean) = updateText(id, record) { v -> v.copy(rotation = v.rotation.set(keyTime(v), deg, v.hasKeys)) }
    fun opacityText(id: Long, a: Float, record: Boolean) = updateText(id, record) { v -> v.copy(opacity = v.opacity.set(keyTime(v), a.coerceIn(0f, 1f), v.hasKeys)) }
    fun bendText(id: Long, b: Float, record: Boolean) = updateText(id, record) { v -> v.copy(bend = v.bend.set(keyTime(v), b.coerceIn(-1f, 1f), v.hasKeys)) }
    fun spacingText(id: Long, s: Float, record: Boolean) = updateText(id, record) { v -> v.copy(spacing = v.spacing.set(keyTime(v), s.coerceIn(-0.1f, 0.8f), v.hasKeys)) }
    fun setAnims(id: Long, enter: TextAnim? = null, exit: TextAnim? = null) = updateText(id) { it.copy(enter = enter ?: it.enter, exit = exit ?: it.exit) }

    // ---- Playback & preview --------------------------------------------------------------------------

    fun seek(timeMs: Long) {
        if (_playing.value) pause()
        _playhead.value = timeMs.coerceIn(0, (_project.value.durationMs - 1).coerceAtLeast(0))
        requestStill()
    }

    private fun previewSize(): Pair<Int, Int> = VideoRenderer.sizeFor(_project.value.ratio, PREVIEW_SHORT)

    private fun rebuildRenderer() {
        // Old buffers may still be on screen: drop them and let GC take them, never recycle.
        viewModelScope.launch(Dispatchers.Default) { renderLock.withLock { renderer?.close(); renderer = null; buffers = arrayOfNulls(2) } }
        requestStill()
    }

    private fun ensureRenderer(): VideoRenderer {
        val (w, h) = previewSize()
        renderer?.takeIf { it.width == w && it.height == h }?.let { return it }
        renderer?.close()
        return VideoRenderer(ctx, w, h, proxies).also { renderer = it; buffers = arrayOfNulls(2) }
    }

    private fun renderInto(project: VideoProject, t: Long) {
        val r = ensureRenderer()
        val b = buffers[bufIndex]?.takeIf { it.width == r.width && it.height == r.height } ?: Bitmap.createBitmap(r.width, r.height, Bitmap.Config.ARGB_8888).also { buffers[bufIndex] = it }
        // A preview frame that fails to draw is skipped; it must never close the app (1.9 crashed here when a
        // decoder broke during a 1080p export).
        try { r.render(project, t, Canvas(b)) } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            android.util.Log.w("VideoPreview", "frame at $t ms failed", e); return
        }
        _frame.value = b
        _frameVersion.value++
        bufIndex = 1 - bufIndex // draw the next frame into the other buffer while this one is on screen
    }

    fun requestStill() {
        if (_playing.value || _export.value is ExportUi.Running) return // no preview decoders while exporting
        stillJob?.cancel()
        stillJob = viewModelScope.launch(Dispatchers.Default) {
            delay(16) // coalesce bursts of edits
            renderLock.withLock { if (isActive) renderInto(_project.value, _playhead.value) }
        }
    }

    fun togglePlay() = if (_playing.value) pause() else play()

    fun play() { if (_recording.value) stopVoice() else playRange(null, null) }

    /**
     * Plays [fromMs]..[toMs] once so a choice can be seen right away (a transition, an in/out motion,
     * an easing, a speed), then puts the playhead back where it was. Null bounds = normal playback.
     */
    fun previewRange(fromMs: Long, toMs: Long) {
        val d = _project.value.durationMs
        if (d <= 0) return
        pause()
        val from = fromMs.coerceIn(0, d - 1); val to = toMs.coerceIn(from + 200, d)
        playRange(from, to)
    }

    private fun playRange(fromMs: Long?, toMs: Long?, muted: Boolean = false) {
        val p = _project.value
        if (p.clips.isEmpty()) return
        val returnTo = if (fromMs != null) _playhead.value else null
        if (fromMs != null) _playhead.value = fromMs
        else if (_playhead.value >= p.durationMs - 50) _playhead.value = 0
        val end = toMs ?: p.durationMs
        _playing.value = true
        stillJob?.cancel()
        playJob = viewModelScope.launch(Dispatchers.Default) {
            val startT = _playhead.value
            val wall = SystemClock.elapsedRealtime()
            // Pictures start at once; the sound joins when its first piece is mixed, at the matching moment.
            // Muted while recording a voice-over, so the mic only hears the voice.
            if (!muted) audioStart = viewModelScope.launch(Dispatchers.IO) { startAudio(p, startT, wall) }
            renderLock.withLock { ensureRenderer().fastPreview = true }
            var drawn = 0; var renderMs = 0L
            val frameMs = 1000.0 / VideoExport.FPS
            var lastFrame = -1L
            while (isActive && _playing.value) {
                val now = SystemClock.elapsedRealtime() - wall
                // The export's own frame grid (30 fps): the preview shows exactly the frames the file will have.
                val frameNo = ((startT + now) / frameMs).toLong()
                if (frameNo == lastFrame) { delay(((frameNo + 1) * frameMs - (startT + now)).toLong().coerceIn(1, 34)); continue }
                lastFrame = frameNo
                val t = (frameNo * frameMs).toLong()
                if (t >= end) { _playhead.value = (end - 1).coerceAtLeast(0); break }
                _playhead.value = t
                val r0 = SystemClock.elapsedRealtime()
                renderLock.withLock { renderInto(_project.value, t) } // a slow frame just skips the frames it ran over
                renderMs += SystemClock.elapsedRealtime() - r0; drawn++
            }
            val took = SystemClock.elapsedRealtime() - wall
            android.util.Log.d("VideoPreview", "played $drawn frames in $took ms (${if (took > 0) drawn * 1000 / took else 0} fps), ${if (drawn > 0) renderMs / drawn else 0} ms per frame")
            stopAudio()
            if (muted && _recording.value) withContext(Dispatchers.Main) { stopVoice() } // reached the end while recording
            renderLock.withLock { renderer?.fastPreview = false }
            if (isActive && returnTo != null) _playhead.value = returnTo.coerceIn(0, (_project.value.durationMs - 1).coerceAtLeast(0))
            _playing.value = false
            requestStill()
        }
    }

    fun pause() { _playing.value = false; playJob?.cancel(); playJob = null; stopAudio(); requestStill() }

    private suspend fun startAudio(p: VideoProject, fromMs: Long, wall: Long) {
        // Sound is mixed a piece at a time from the playhead (AudioMix.Preview), a few pieces ahead of what is
        // heard. Only the first short piece is waited for, so pictures and sound start together at once; the whole
        // video's sound used to be mixed first (~20 s for a 6 minute video, and Play looked broken meanwhile). The
        // pictures don't wait for it: whatever already played while the first piece was mixed is skipped.
        val mix = AudioMix.Preview(ctx, p)
        var next = (fromMs * Music.RATE / 1000).toInt()
        if (next >= mix.totalFrames) return
        val t0 = SystemClock.elapsedRealtime()
        val first = runCatching { mix.piece(next, FIRST_PIECE) }
            .onFailure { android.util.Log.w("VideoPreview", "sound failed; playing silent", it) }.getOrNull() ?: return
        next += first.size / Music.CHANNELS
        if (!kotlinx.coroutines.currentCoroutineContext().isActive || !_playing.value) return
        // Frames of sound the pictures are already past (a little ahead for the track's own start-up).
        var skip = ((SystemClock.elapsedRealtime() - wall + 40) * Music.RATE / 1000).toInt()
        android.util.Log.d("VideoPreview", "first sound piece in ${SystemClock.elapsedRealtime() - t0} ms, joining ${skip * 1000L / Music.RATE} ms in")
        val track = runCatching {
            val min = AudioTrack.getMinBufferSize(Music.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(Music.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(min, Music.RATE * 2)).build() // ~0.5 s
        }.getOrNull() ?: return
        // Paused while the track was being made: never start sound after Pause.
        if (!kotlinx.coroutines.currentCoroutineContext().isActive || !_playing.value) { track.release(); return }
        var buf = first
        var off = minOf(skip, buf.size / Music.CHANNELS) * Music.CHANNELS
        skip -= off / Music.CHANNELS
        off += track.write(buf, off, buf.size - off, AudioTrack.WRITE_NON_BLOCKING).coerceAtLeast(0)
        runCatching { track.play() }
        audio = track
        // Pieces are mixed on their own coroutine, up to 2 ahead, so a slow piece never leaves the speaker empty.
        val pieces = kotlinx.coroutines.channels.Channel<ShortArray>(2)
        val maker = viewModelScope.launch(Dispatchers.IO) {
            try {
                while (isActive && next < mix.totalFrames) {
                    val pc = mix.piece(next, PIECE)
                    if (pc.isEmpty()) break
                    next += pc.size / Music.CHANNELS
                    pieces.send(pc)
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) android.util.Log.w("VideoPreview", "sound piece failed", e)
            } finally { pieces.close() }
        }
        audioFeed = viewModelScope.launch(Dispatchers.IO) {
            try {
                while (isActive) {
                    if (off >= buf.size) {
                        buf = pieces.receiveCatching().getOrNull() ?: break
                        off = minOf(skip, buf.size / Music.CHANNELS) * Music.CHANNELS; skip -= off / Music.CHANNELS
                        continue
                    }
                    val n = synchronized(track) {
                        if (audio !== track) -1 else track.write(buf, off, minOf(8192, buf.size - off), AudioTrack.WRITE_NON_BLOCKING)
                    }
                    if (n < 0) break
                    off += n
                    if (n == 0) delay(20)
                }
            } finally { maker.cancel() }
        }
    }

    private var audioFeed: Job? = null
    private var audioStart: Job? = null

    private fun stopAudio() {
        audioStart?.cancel(); audioStart = null
        audioFeed?.cancel(); audioFeed = null
        val t = audio ?: return
        synchronized(t) { audio = null; runCatching { t.stop(); t.release() } }
    }

    // ---- Export -----------------------------------------------------------------------------------------

    fun exportVideo(settings: VideoExport.Settings) {
        if (_export.value is ExportUi.Running) return
        pause()
        _export.value = ExportUi.Running(0f)
        val p = _project.value
        viewModelScope.launch(Dispatchers.Default) {
            // Phones allow only so many hardware video codecs at once. The preview keeps up to 3 clip decoders open and
            // the cut-out builder 1 more; with them open a 1080p encoder (about twice the load of 720p) could be refused.
            stillJob?.cancelAndJoin()
            proxies.pause()
            renderLock.withLock { renderer?.close(); renderer = null; buffers = arrayOfNulls(2) } // dropped, never recycled: may be on screen
            val res = runCatching { VideoExport.export(ctx, p, settings, proxies) { _export.value = ExportUi.Running(it) } }
                .onFailure {
                    android.util.Log.e("VideoExport", "export $settings failed", it)
                    com.hinterlay.app.cloud.Crash.nonFatal("video export failed", it,
                        "shortSide" to settings.shortSide, "fps" to settings.fps, "bitrate" to (settings.bitrate ?: 0),
                        "audioOnly" to settings.audioOnly, "clips" to p.clips.size, "durationMs" to p.durationMs,
                        "encoder" to com.hinterlay.app.export.VideoEncoder.lastEncoder)
                }.getOrNull()
            proxies.resume()
            // The finished video goes to Library and this draft leaves Drafts (it comes back if edited further).
            // Sound only (.m4a) stays out of Library and keeps the draft.
            val kept = res?.takeIf { !it.audioOnly }?.let { saveJob?.cancel(); VideoStore.addToLibrary(ctx, draftId, p, it.file) }
            if (kept != null) exported = p
            _export.value = if (res != null) ExportUi.Done(kept?.video ?: res.file, res.savedToGallery, res.audioOnly) else ExportUi.Failed
            requestStill() // brings the preview back
        }
    }

    fun dismissExport() { _export.value = ExportUi.Idle }

    override fun onCleared() {
        if (_recording.value) stopVoice()
        pause()
        kotlinx.coroutines.runBlocking { saveDraft(withThumb = true) }
        renderer?.close(); buffers.forEach { it?.recycle() }
        proxies.close()
    }

    private var lastId = System.currentTimeMillis()
    private fun newId(): Long { lastId = maxOf(lastId + 1, System.currentTimeMillis()); return lastId }

    companion object {
        /** A freeze frame is saved with its long side at most this (sharp up to 1440p exports, small on disk). */
        const val FREEZE_MAX_DIM = 2560
        const val PREVIEW_SHORT = 480
        /** Preview sound pieces, in 44.1 kHz frames: a short first one so Play answers at once, then 2 s. */
        const val FIRST_PIECE = Music.RATE / 2
        const val PIECE = Music.RATE * 2
    }
}
