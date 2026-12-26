package com.hinterlay.app.audio

import android.content.Context
import android.util.Log
import com.hinterlay.app.video.NoiseReduction
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Voice clean-up and speech boost, all on the phone.
 *
 *  44.1 kHz ─► up to 48 kHz ─► RNNoise (neural network, 1 or 2 passes) ─► back to 44.1 kHz
 *           ─► adaptive Wiener filter (takes out what steady noise is left, learnt while nobody speaks)
 *           ─► gate (quiets the pauses) ─► speech boost: EQ, de-esser, levelling, compressor, limiter
 *
 * The network also says, every 10 ms, how likely it is that someone is speaking; the later steps use that
 * to learn the noise only in pauses, to gate only pauses and to level only speech. If the native library or
 * its weights can't be used, the same chain runs without the network (energy-based speech detection).
 *
 * Every step is "time-aligned": it removes its own delay, so sample k out is sample k in.
 */

/** RNNoise (xiph, BSD) through JNI; weights in assets/audio/rnnoise.bin. */
internal object NeuralDenoise {
    const val RATE = 48000
    const val FRAME = 480
    /** RNNoise's output lags its input by two frames (one for its window, one for its "delayed_X" look-ahead). */
    const val DELAY = 2 * FRAME

    @JvmStatic external fun nativeLoad(data: ByteArray): Long
    @JvmStatic external fun nativeCreate(model: Long): Long
    @JvmStatic external fun nativeProcess(state: Long, buf: FloatArray, frames: Int, vad: FloatArray)
    @JvmStatic external fun nativeDestroy(state: Long)

    @Volatile private var model = 0L
    @Volatile private var failed = false

    /** Crashlytics check only (cloud/Crash.testCrash, test builds): processes with a bogus state, so RNNoise crashes inside libhlaudio. */
    fun testNativeCrash(context: Context) {
        if (model(context) == 0L) return
        nativeProcess(8L, FloatArray(FRAME), 1, FloatArray(1))
    }

    /** The loaded network, or 0 when it can't be used (then the chain runs without it). Kept for the process. */
    fun model(context: Context): Long {
        if (model != 0L || failed) return model
        synchronized(this) {
            if (model != 0L || failed) return model
            model = runCatching {
                System.loadLibrary("hlaudio")
                val bytes = context.applicationContext.assets.open("audio/rnnoise.bin").use { it.readBytes() }
                nativeLoad(bytes)
            }.onFailure { Log.w("VoiceEnhance", "AI noise remover unavailable", it) }.getOrDefault(0L)
            if (model == 0L) failed = true
        }
        return model
    }
}

internal fun interface FloatSink { fun put(v: Float) }

/**
 * Speech likelihood (0..1) per 10 ms block of 441 samples at 44.1 kHz, filled as the audio goes through.
 * Positions inside a [Cleaner] count its warm-up samples too ([at]); [real] counts from the real start.
 */
internal class VadTrack : SpeechAt {
    /** Warm-up samples fed before the real sound (a multiple of [BLOCK]). */
    var offset = 0L
    private var a = FloatArray(1024)
    var size = 0; private set
    fun set(block: Int, v: Float) {
        if (block < 0) return
        if (block >= a.size) a = a.copyOf(max(a.size * 2, block + 1))
        a[block] = v
        if (block >= size) size = block + 1
    }
    /** At sample [s] (44.1 kHz); the last known value past the end. */
    fun at(s: Long): Float {
        if (size == 0) return 1f
        val b = (s / BLOCK).toInt().coerceIn(0, size - 1)
        return a[b]
    }
    override fun real(s: Long) = at(s + offset)
    companion object { const val BLOCK = 441 }
}

internal fun interface SpeechAt { fun real(s: Long): Float }

/**
 * Pushes down sounds much quieter than the main voice (people talking in the background, a TV): below
 * [belowDb] under the held level of the main voice, the level drops 2.5 times faster than it falls.
 */
internal class ExpanderStage(belowDb: Float, private val out: FloatSink) : FloatSink {
    private val k = Math.pow(10.0, -belowDb / 10.0).toFloat() // in mean-square terms
    private val decay = Math.pow(10.0, -4.0 / 10 / Music.RATE).toFloat() // the held level falls 4 dB a second
    private var env = 0f; private var loud = 0f; private var g = 1f
    override fun put(v: Float) {
        env += (v * v - env) * (1f / (0.03f * Music.RATE))
        loud = max(loud * decay, env)
        val thr = loud * k
        val target = if (thr > 100f && env < thr) Math.pow((env / thr).toDouble(), 0.75).toFloat().coerceAtLeast(0.05f) else 1f
        g += (target - g) * (if (target > g) 1f / (0.004f * Music.RATE) else 1f / (0.1f * Music.RATE))
        out.put(v * g)
    }
}

/** Streaming band-limited (windowed sinc) resampler; output j is the input at time j * inRate / outRate. */
internal class Resampler(inRate: Int, outRate: Int, private val out: FloatSink) : FloatSink {
    private val step = inRate.toDouble() / outRate
    private val table = FloatArray((PH + 1) * TAPS)
    private var buf = FloatArray(8192)
    private var len = HALF - 1
    private var start = -(HALF - 1).toLong()
    private var outN = 0L

    init {
        val cut = min(1.0, outRate.toDouble() / inRate) * 0.92
        for (p in 0..PH) {
            val f = p.toDouble() / PH
            var sum = 0.0
            val row = DoubleArray(TAPS)
            for (k in 0 until TAPS) {
                val d = (k - HALF + 1) - f
                val x = PI * cut * d
                val s = if (abs(x) < 1e-9) 1.0 else sin(x) / x
                val w = d / HALF
                val win = if (abs(w) >= 1) 0.0 else 0.42 + 0.5 * cos(PI * w) + 0.08 * cos(2 * PI * w)
                row[k] = s * win; sum += row[k]
            }
            for (k in 0 until TAPS) table[p * TAPS + k] = (row[k] / sum).toFloat()
        }
    }

    override fun put(v: Float) {
        if (len == buf.size) buf = buf.copyOf(buf.size * 2)
        buf[len++] = v
        while (true) {
            val t = outN * step
            val i0 = floor(t).toLong()
            if (i0 + HALF - start >= len) break
            val p = (t - i0) * PH
            val pi = p.toInt(); val pf = (p - pi).toFloat()
            val ta = pi * TAPS; val tb = ta + TAPS
            val o = (i0 - HALF + 1 - start).toInt()
            var acc = 0f
            for (k in 0 until TAPS) { val a = table[ta + k]; acc += buf[o + k] * (a + (table[tb + k] - a) * pf) }
            out.put(acc); outN++
        }
        val keep = floor(outN * step).toLong() - HALF + 1
        val drop = (keep - start).toInt()
        if (drop > 4096) { System.arraycopy(buf, drop, buf, 0, len - drop); len -= drop; start += drop }
    }

    fun flush() { repeat(HALF + 2) { put(0f) } }

    private companion object { const val HALF = 16; const val TAPS = 2 * HALF; const val PH = 256 }
}

/** RNNoise at 48 kHz, [passes] times, mixed [wet] with the dry sound; speech likelihood into [vad]. */
internal class AiStage(model: Long, private val passes: Int, private val wet: Float, private val vad: VadTrack, private val out: FloatSink) : FloatSink {
    private val states = LongArray(passes) { NeuralDenoise.nativeCreate(model) }
    val ok = states.all { it != 0L }
    private val batch = 32
    private val buf = FloatArray(batch * NeuralDenoise.FRAME)
    private val dry = FloatArray(batch * NeuralDenoise.FRAME)
    private val probs = FloatArray(batch)
    private val scratch = FloatArray(batch)
    private var fill = 0
    private var frameIndex = 0L
    /** Dry samples waiting to meet their (delayed) cleaned version. */
    private val dryQueue = FloatQueue()
    private var dropLeft = NeuralDenoise.DELAY * passes

    override fun put(v: Float) {
        buf[fill] = v; dry[fill] = v; fill++
        if (fill == buf.size) run(batch)
    }

    private fun run(frames: Int) {
        val n = frames * NeuralDenoise.FRAME
        for (i in 0 until n) dryQueue.push(dry[i])
        NeuralDenoise.nativeProcess(states[0], buf, frames, probs)
        for (p in 1 until passes) NeuralDenoise.nativeProcess(states[p], buf, frames, scratch)
        // The probability returned with frame f is about the frame before it (input samples [(f-1)*480, f*480) at
        // 48 kHz = the 10 ms block f-1 at 44.1 kHz).
        for (f in 0 until frames) vad.set((frameIndex + f - 1).toInt(), probs[f])
        frameIndex += frames
        for (i in 0 until n) {
            if (dropLeft > 0) { dropLeft--; continue }
            val d = dryQueue.pop()
            out.put(if (wet >= 1f) buf[i] else buf[i] * wet + d * (1f - wet))
        }
        fill = 0
    }

    fun flush() {
        repeat(NeuralDenoise.DELAY * passes + NeuralDenoise.FRAME) { put(0f) }
        if (fill > 0) { val frames = (fill + NeuralDenoise.FRAME - 1) / NeuralDenoise.FRAME; for (i in fill until frames * NeuralDenoise.FRAME) { buf[i] = 0f; dry[i] = 0f }; run(frames) }
    }

    fun close() { states.forEach { if (it != 0L) NeuralDenoise.nativeDestroy(it) } }
}

/** Energy-based speech detection, used when the network isn't running. */
internal class EnergyVad(private val vad: VadTrack, private val out: FloatSink) : FloatSink {
    private var e = 0.0; private var n = 0; private var block = 0
    private var floorDb = 40.0
    override fun put(v: Float) {
        e += v.toDouble() * v; n++
        if (n == VadTrack.BLOCK) {
            val db = 10 * log10(e / n + 1.0)
            floorDb = if (db < floorDb) floorDb * 0.7 + db * 0.3 else floorDb + 0.02
            vad.set(block++, ((db - floorDb - 6) / 9).toFloat().coerceIn(0f, 1f))
            e = 0.0; n = 0
        }
        out.put(v)
    }
}

/**
 * Takes out steady noise that is left (hiss, hum, fan) with a Wiener filter: the noise is learnt from moments
 * [vad] says are pauses (with a minimum-statistics guard when nobody pauses), and gains follow the
 * "decision-directed" signal-to-noise estimate, which avoids the warbling ("musical noise") of plain
 * spectral subtraction.
 */
internal class WienerStage(private val beta: Float, floorDb: Float, private val vad: VadTrack, private val out: FloatSink) : FloatSink {
    private val floor = Math.pow(10.0, floorDb / 20.0).toFloat()
    private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / N)).toFloat() }
    private val inBuf = FloatArray(N)
    private var count = N - HOP
    private var frameStart = -(N - HOP).toLong()
    private val ola = FloatArray(N)
    private val re = FloatArray(N); private val im = FloatArray(N)
    private val noise = FloatArray(BINS); private val pmin = FloatArray(BINS); private val psm = FloatArray(BINS)
    private val gPrev = FloatArray(BINS) { 1f }; private val gamPrev = FloatArray(BINS) { 1f }
    private var started = false
    private var sinceQuiet = 0
    private var dropLeft = N - HOP
    private val lowCut = (75f * N / Music.RATE).toInt()

    override fun put(v: Float) { inBuf[count++] = v; if (count == N) frame() }

    private fun frame() {
        for (i in 0 until N) { re[i] = inBuf[i] * win[i]; im[i] = 0f }
        fft(re, im)
        val speech = vad.at(frameStart + N / 2)
        val quiet = speech < 0.35f
        if (quiet) sinceQuiet = 0 else sinceQuiet++
        for (b in 0 until BINS) {
            val p = re[b] * re[b] + im[b] * im[b]
            if (!started) { noise[b] = p; pmin[b] = p; psm[b] = p }
            psm[b] = psm[b] * 0.8f + p * 0.2f
            pmin[b] = min(psm[b], pmin[b] * 1.0008f + 1e-3f)
            if (quiet) noise[b] = noise[b] * 0.92f + p * 0.08f
            else if (sinceQuiet > 260) noise[b] = noise[b] * 0.98f + 1.5f * pmin[b] * 0.02f // ~1.5 s without a pause
            val n = beta * min(noise[b], 4f * pmin[b] + 1e-3f) + 1e-3f
            val gam = p / n
            val xi = 0.98f * gPrev[b] * gPrev[b] * gamPrev[b] + 0.02f * max(gam - 1f, 0f)
            var g = xi / (1f + xi)
            if (b <= lowCut) g = 0f
            g = max(g, if (b <= lowCut) 0f else floor)
            gPrev[b] = g; gamPrev[b] = min(gam, 1000f)
            re[b] *= g; im[b] *= g
            if (b in 1 until N / 2) { re[N - b] = re[b]; im[N - b] = -im[b] }
        }
        started = true
        ifft(re, im)
        for (i in 0 until N) ola[i] += re[i] * win[i] * (1f / 1.5f)
        for (i in 0 until HOP) { if (dropLeft > 0) dropLeft-- else out.put(ola[i]) }
        System.arraycopy(ola, HOP, ola, 0, N - HOP); java.util.Arrays.fill(ola, N - HOP, N, 0f)
        System.arraycopy(inBuf, HOP, inBuf, 0, N - HOP); count = N - HOP
        frameStart += HOP
    }

    fun flush() { repeat(N) { put(0f) } }

    private companion object { const val N = 1024; const val HOP = 256; const val BINS = N / 2 + 1 }
}

/** Quiets the pauses by up to about 30 dB ([amount] 0..1), opening a little before speech starts. */
internal class GateStage(amount: Float, private val vad: VadTrack, private val out: FloatSink) : FloatSink {
    private val low = 1f - amount * (1f - 0.03f)
    private var g = 1f; private var hold = 0; private var s = 0L
    private val look = (0.02 * Music.RATE).toLong()
    override fun put(v: Float) {
        val open = vad.at(s + look) > 0.3f || vad.at(s) > 0.3f
        if (open) hold = (0.15 * Music.RATE).toInt() else if (hold > 0) hold--
        val target = if (open || hold > 0) 1f else low
        g += (target - g) * (if (target > g) 1f / (0.003f * Music.RATE) else 1f / (0.08f * Music.RATE))
        out.put(v * g); s++
    }
}

/** One second-order filter (RBJ cookbook). */
internal class Biquad(private val b0: Float, private val b1: Float, private val b2: Float, private val a1: Float, private val a2: Float) {
    private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f
    fun f(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }
    companion object {
        private fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())
        fun highPass(fc: Double, q: Double = 0.707): Biquad {
            val w = 2 * PI * fc / Music.RATE; val al = sin(w) / (2 * q); val c = cos(w)
            return make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al)
        }
        fun lowPass(fc: Double, q: Double = 0.707): Biquad {
            val w = 2 * PI * fc / Music.RATE; val al = sin(w) / (2 * q); val c = cos(w)
            return make((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al)
        }
        fun peak(fc: Double, db: Double, q: Double): Biquad {
            val a = Math.pow(10.0, db / 40); val w = 2 * PI * fc / Music.RATE; val al = sin(w) / (2 * q); val c = cos(w)
            return make(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a)
        }
        fun highShelf(fc: Double, db: Double): Biquad {
            val a = Math.pow(10.0, db / 40); val w = 2 * PI * fc / Music.RATE; val c = cos(w); val s = sin(w)
            val al = s / 2 * sqrt(2.0); val sa = 2 * sqrt(a) * al
            return make(a * ((a + 1) + (a - 1) * c + sa), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - sa),
                (a + 1) - (a - 1) * c + sa, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - sa)
        }
    }
}

/**
 * Speech boost, linked across [channels]: voice EQ (rumble cut, less boom, more presence and air), a de-esser,
 * levelling to a steady speaking level (only adapts while someone speaks), a gentle compressor and a
 * look-ahead limiter at -1 dBFS. [startGain] primes the levelling when the whole recording was measured first.
 */
internal class Booster(private val channels: Int, private val vad: SpeechAt, startGain: Float, private val out: (Float, Float) -> Unit) {
    private val eq = Array(channels) { arrayOf(Biquad.highPass(85.0), Biquad.peak(250.0, -2.5, 1.0), Biquad.peak(3200.0, 3.5, 0.9), Biquad.highShelf(9000.0, 2.5)) }
    private val split = Array(channels) { Biquad.lowPass(5500.0) }
    private var envHi = 0f; private var envAll = 0f; private var gHi = 1f
    private var ms = 0f; private var speechSeen = 0; private var agc = startGain; private val primed = startGain != 1f
    private var env = 0f
    private var s = 0L
    // Limiter: look-ahead delay line and a sliding minimum of the gains it needs.
    private val la = (0.003 * Music.RATE).toInt()
    private val delayL = FloatArray(la); private val delayR = FloatArray(la); private var dPos = 0
    private val need = FloatArray(la + 2); private val needIdx = LongArray(la + 2); private var qHead = 0; private var qTail = 0
    private var lim = 1f
    private var dropLeft = la
    private val ceiling = 32767f * 0.89f // -1 dBFS

    fun put(l0: Float, r0: Float) {
        var l = l0; var r = if (channels > 1) r0 else l0
        for (f in eq[0]) l = f.f(l)
        if (channels > 1) for (f in eq[1]) r = f.f(r)
        // De-esser: the band above ~5.5 kHz is turned down when it gets loud next to the whole.
        val lLo = split[0].f(l); val lHi = l - lLo
        val rLo = if (channels > 1) split[1].f(r) else lLo; val rHi = if (channels > 1) r - rLo else lHi
        val hi = max(abs(lHi), abs(rHi)); val all = max(abs(l), abs(r))
        envHi = if (hi > envHi) envHi + (hi - envHi) * 0.2f else envHi * 0.9995f
        envAll = if (all > envAll) envAll + (all - envAll) * 0.2f else envAll * 0.9995f
        val gT = if (envHi > 0.4f * envAll && envHi > 200f) 0.4f * envAll / envHi else 1f
        gHi += (gT - gHi) * (if (gT < gHi) 0.05f else 0.002f)
        l = lLo + lHi * gHi; r = rLo + rHi * gHi
        // Levelling: speak at about -20 dBFS RMS.
        val speaking = vad.real(s) > 0.55f
        if (speaking) {
            ms += ((l * l + r * r) * 0.5f - ms) * (1f / (0.4f * Music.RATE))
            speechSeen++
            if (speechSeen > Music.RATE / 10 || primed) {
                val target = (TARGET / (sqrt(ms) + 1f)).coerceIn(0.35f, 10f)
                val tau = if (speechSeen < Music.RATE / 2 && !primed) 0.15f else 1.0f
                agc += (target - agc) * (1f / (tau * Music.RATE))
            }
        }
        l *= agc; r *= agc
        // Compressor: 3:1 above -16 dBFS, then +3 dB make-up.
        val pk = max(abs(l), abs(r))
        env = if (pk > env) env + (pk - env) * (1f / (0.002f * Music.RATE)) else env + (pk - env) * (1f / (0.12f * Music.RATE))
        val thr = 32767f * 0.158f
        val cg = (if (env > thr) Math.pow((env / thr).toDouble(), 1.0 / 3 - 1).toFloat() else 1f) * 1.41f
        l *= cg; r *= cg
        limit(l, r)
        s++
    }

    private fun limit(l: Float, r: Float) {
        val g = min(1f, ceiling / (max(abs(l), abs(r)) + 1e-3f))
        // Sliding minimum of g over the look-ahead window (monotonic queue).
        val cap = need.size
        while (qTail != qHead && need[(qTail - 1 + cap) % cap] >= g) qTail = (qTail - 1 + cap) % cap
        need[qTail] = g; needIdx[qTail] = s; qTail = (qTail + 1) % cap
        while (needIdx[qHead] <= s - la - 1) qHead = (qHead + 1) % cap
        val gMin = need[qHead]
        lim += (gMin - lim) * (if (gMin < lim) 0.035f else 1f / (0.08f * Music.RATE))
        val oL = delayL[dPos]; val oR = delayR[dPos]
        delayL[dPos] = l; delayR[dPos] = r; dPos = (dPos + 1) % delayL.size
        if (dropLeft > 0) { dropLeft--; return }
        val gl = min(lim, gMin)
        out((oL * gl).coerceIn(-ceiling, ceiling), (oR * gl).coerceIn(-ceiling, ceiling))
    }

    fun flush() { repeat(la) { put(0f, 0f) } }

    companion object { const val TARGET = 3277f } // -20 dBFS
}

/** Growable float FIFO. */
internal class FloatQueue {
    private var a = FloatArray(4096); private var head = 0; private var tail = 0
    val size get() = tail - head
    fun push(v: Float) {
        if (tail == a.size) {
            if (head > a.size / 2) { System.arraycopy(a, head, a, 0, tail - head); tail -= head; head = 0 }
            else a = a.copyOf(a.size * 2)
        }
        a[tail++] = v
    }
    fun pop(): Float = a[head++].also { if (head == tail) { head = 0; tail = 0 } }
}

/**
 * One channel of clean-up: whichever steps [level] asks for, time-aligned, into [out]. [warmUp] is fed first and
 * its output dropped, so the network and the noise estimate have settled when the real sound starts.
 */
internal class Cleaner(context: Context, level: NoiseReduction, val vad: VadTrack, warmUp: FloatArray?, out: FloatSink) {
    private var ai: AiStage? = null
    private var up: Resampler? = null; private var down: Resampler? = null
    private var wiener: WienerStage? = null
    private val head: FloatSink
    private var inCount = 0L
    private var outCount = 0L
    private var limitTo = Long.MAX_VALUE
    private var dropOut = 0
    private val sink = FloatSink { v -> if (dropOut > 0) dropOut-- else if (outCount < limitTo) { out.put(v); outCount++ } }

    init {
        var next: FloatSink = sink
        if (level.expandDb > 0f) next = ExpanderStage(level.expandDb, next)
        if (level.gate > 0f) next = GateStage(level.gate, vad, next)
        if (level.wiener > 0f) next = WienerStage(level.wiener, level.floorDb, vad, next).also { wiener = it }
        val model = if (level.ai > 0f) NeuralDenoise.model(context) else 0L
        head = if (model != 0L) {
            val d = Resampler(NeuralDenoise.RATE, Music.RATE, next).also { down = it }
            val a = AiStage(model, level.passes, level.ai, vad, d)
            if (a.ok) { ai = a; Resampler(Music.RATE, NeuralDenoise.RATE, a).also { up = it } }
            else { a.close(); down = null; EnergyVad(vad, next) }
        } else EnergyVad(vad, next)
        if (warmUp != null && warmUp.isNotEmpty()) {
            vad.offset = warmUp.size.toLong(); dropOut = warmUp.size
            for (v in warmUp) head.put(v)
        }
    }

    fun put(v: Float) { inCount++; head.put(v) }

    /** Pushes the tail through; exactly as many samples come out as went in. */
    fun finish() {
        limitTo = inCount
        up?.flush(); ai?.flush(); down?.flush(); wiener?.flush()
        // Anything still short (it shouldn't be) is padded with silence.
        while (outCount < inCount) sink.put(0f)
        ai?.close()
    }
}

object VoiceEnhance {
    private val cache = object : LinkedHashMap<String, ShortArray>(4, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ShortArray>) = size > 4
    }

    /** True when the neural noise remover is available on this phone. */
    fun aiAvailable(context: Context) = NeuralDenoise.model(context) != 0L

    /** Warm-up length: 1.5 s, a whole number of 10 ms blocks. */
    private const val WARM = VadTrack.BLOCK * 150

    /** The opening of the sound played backwards (so it joins the real start smoothly), for [Cleaner]'s warm-up. */
    internal fun warmUp(first: FloatArray, n: Int): FloatArray? {
        val len = min(n, WARM) / VadTrack.BLOCK * VadTrack.BLOCK
        return if (len == 0) null else FloatArray(len) { first[len - 1 - it] }
    }

    /** A whole mono voice-over, cleaned at [level] and boosted if [boost]. Cached by [key]. */
    fun voiceOver(context: Context, key: String, pcm: ShortArray, level: NoiseReduction, boost: Boolean): ShortArray {
        if ((level == NoiseReduction.OFF && !boost) || pcm.isEmpty()) return pcm
        val k = "$key#$level#$boost"
        synchronized(cache) { cache[k]?.let { return it } }
        val t0 = System.currentTimeMillis()
        val vad = VadTrack()
        val out = ShortArray(pcm.size)
        var w = 0
        val head = FloatArray(min(pcm.size, WARM)) { pcm[it].toFloat() }
        val c = Cleaner(context, level, vad, warmUp(head, head.size)) { v -> out[w++] = v.toInt().coerceIn(-32768, 32767).toShort() }
        for (s in pcm) c.put(s.toFloat())
        c.finish()
        if (boost) {
            // Measure the speaking level of the whole recording first, so levelling starts right.
            var sum = 0.0; var n = 0
            for (i in out.indices) if (vad.real(i.toLong()) > 0.55f) { sum += out[i].toDouble() * out[i]; n++ }
            val start = if (n > Music.RATE / 4) (Booster.TARGET / (sqrt(sum / n).toFloat() + 1f)).coerceIn(0.35f, 10f) else 1f
            var r = 0
            val b = Booster(1, vad, start) { l, _ -> if (r < out.size) out[r++] = l.toInt().toShort() }
            for (i in out.indices) b.put(out[i].toFloat(), 0f) // in place: the booster only writes behind what it read
            b.flush()
        }
        Log.i("VoiceEnhance", "voice-over ${pcm.size / (Music.RATE / 1000)} ms, $level, boost=$boost, ai=${aiAvailable(context)}: ${System.currentTimeMillis() - t0} ms")
        synchronized(cache) { cache[k] = out }
        return out
    }

    /**
     * Streams a clip's stereo sound through the clean-up and boost: feed frames with [put], then [finish].
     * [out] gets (frame, left, right) in order, one per frame fed. The first 1.5 s are held back to warm up on.
     */
    class Stream(private val context: Context, private val level: NoiseReduction, boost: Boolean, private val out: (Int, Int, Int) -> Unit) {
        private val vadL = VadTrack(); private val vadR = VadTrack()
        private val qL = FloatQueue(); private val qR = FloatQueue()
        private var left: Cleaner? = null; private var right: Cleaner? = null
        private val holdL = FloatArray(WARM); private val holdR = FloatArray(WARM); private var held = 0
        private var frame = 0
        private var fed = 0
        private val booster: Booster? =
            if (boost) Booster(2, SpeechAt { s -> max(vadL.real(s), vadR.real(s)) }, 1f) { l, r -> emit(l, r) } else null

        fun put(l: Int, r: Int) {
            fed++
            val a = left
            if (a == null) {
                holdL[held] = l.toFloat(); holdR[held] = r.toFloat(); held++
                if (held == WARM) start()
                return
            }
            a.put(l.toFloat()); right!!.put(r.toFloat())
            drain()
        }

        private fun start() {
            left = Cleaner(context, level, vadL, warmUp(holdL, held)) { qL.push(it) }
            right = Cleaner(context, level, vadR, warmUp(holdR, held)) { qR.push(it) }
            for (i in 0 until held) { left!!.put(holdL[i]); right!!.put(holdR[i]) }
            drain()
        }

        private fun drain() {
            while (qL.size > 0 && qR.size > 0) {
                val l = qL.pop(); val r = qR.pop()
                if (booster != null) booster.put(l, r) else emit(l, r)
            }
        }

        private fun emit(l: Float, r: Float) { if (frame < fed) out(frame++, l.toInt().coerceIn(-32768, 32767), r.toInt().coerceIn(-32768, 32767)) }

        fun finish() {
            if (left == null) start()
            left!!.finish(); right!!.finish()
            drain()
            booster?.flush()
        }
    }
}

/** In-place radix-2 FFT (size a power of two). */
internal fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j or bit
        if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
    }
    var len = 2
    while (len <= n) {
        val ang = -2 * PI / len
        val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
        var i = 0
        while (i < n) {
            var cr = 1f; var ci = 0f
            for (k in 0 until len / 2) {
                val a = i + k; val b = a + len / 2
                val tr = re[b] * cr - im[b] * ci; val ti = re[b] * ci + im[b] * cr
                re[b] = re[a] - tr; im[b] = im[a] - ti; re[a] += tr; im[a] += ti
                val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
            }
            i += len
        }
        len = len shl 1
    }
}

internal fun ifft(re: FloatArray, im: FloatArray) {
    for (i in im.indices) im[i] = -im[i]
    fft(re, im)
    val n = re.size.toFloat()
    for (i in re.indices) { re[i] /= n; im[i] = -im[i] / n }
}
