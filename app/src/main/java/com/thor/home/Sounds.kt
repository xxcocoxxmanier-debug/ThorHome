package com.thor.home

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Les sons de console de Thor Home. Ils sont fabriqués par l'application (de courtes notes),
 * donc aucun fichier à embarquer et rien qui vienne d'une vraie console.
 */
object Sounds {
    enum class Fx { MOVE, OK, BACK, LAUNCH, BOOT }

    private const val RATE = 44_100

    /** Une note : fréquence (Hz), départ et durée (secondes), volume. */
    private class Note(val freq: Double, val at: Double, val length: Double, val gain: Double)

    private fun notes(fx: Fx): List<Note> = when (fx) {
        Fx.MOVE -> listOf(Note(1320.0, 0.0, 0.045, 0.22))
        Fx.OK -> listOf(Note(880.0, 0.0, 0.08, 0.35), Note(1318.5, 0.05, 0.12, 0.35))
        Fx.BACK -> listOf(Note(880.0, 0.0, 0.07, 0.3), Note(587.3, 0.045, 0.11, 0.3))
        Fx.LAUNCH -> listOf(
            Note(523.3, 0.0, 0.2, 0.3), Note(659.3, 0.07, 0.2, 0.3),
            Note(784.0, 0.14, 0.2, 0.3), Note(1046.5, 0.21, 0.4, 0.34),
        )
        Fx.BOOT -> listOf(
            Note(261.6, 0.0, 1.1, 0.2), Note(392.0, 0.12, 1.0, 0.2),
            Note(659.3, 0.3, 0.9, 0.22), Note(1046.5, 0.48, 0.85, 0.2), Note(1568.0, 0.6, 0.7, 0.1),
        )
    }

    private var pool: SoundPool? = null
    private val ids = HashMap<Fx, Int>()
    private val ready = HashSet<Int>()
    private var bootWanted = false

    @Synchronized
    fun init(context: Context) {
        if (pool != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        p.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded(id) }
        pool = p
        runCatching {
            val dir = File(context.cacheDir, "sons").apply { mkdirs() }
            for (fx in Fx.values()) {
                val file = File(dir, "${fx.name.lowercase()}-1.wav")
                if (!file.exists()) file.writeBytes(wav(notes(fx)))
                ids[fx] = p.load(file.path, 1)
            }
        }
    }

    @Synchronized
    private fun loaded(id: Int) {
        ready.add(id)
        // Le son d'ouverture a été demandé avant la fin du chargement
        if (bootWanted && id == ids[Fx.BOOT]) {
            bootWanted = false
            pool?.play(id, 0.8f, 0.8f, 1, 0, 1f)
        }
    }

    @Synchronized
    fun play(fx: Fx) {
        if (!HomeState.sounds.value) return
        val id = ids[fx] ?: return
        if (id in ready) pool?.play(id, 0.8f, 0.8f, 1, 0, 1f)
        else if (fx == Fx.BOOT) bootWanted = true
    }

    /** Fabrique un WAV 16 bits mono : sinusoïdes avec une harmonique, attaque nette et fin douce. */
    private fun wav(notes: List<Note>): ByteArray {
        val seconds = notes.maxOf { it.at + it.length }
        val mix = DoubleArray((seconds * RATE).toInt() + 1)
        for (n in notes) {
            val start = (n.at * RATE).toInt()
            val count = (n.length * RATE).toInt()
            for (i in 0 until count) {
                if (start + i >= mix.size) break
                val t = i.toDouble() / RATE
                val envelope = min(1.0, t / 0.004) * exp(-4.0 * t / n.length) * min(1.0, (count - i) / (0.006 * RATE))
                val wave = sin(2 * PI * n.freq * t) + 0.25 * sin(4 * PI * n.freq * t)
                mix[start + i] += wave * envelope * n.gain
            }
        }
        val data = mix.size * 2
        val out = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
        out.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        out.putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        out.put("data".toByteArray()).putInt(data)
        for (v in mix) out.putShort((v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort())
        return out.array()
    }
}
