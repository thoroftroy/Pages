package dev.wonderdesk.pages

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** The phone's text-to-speech voice, started on first use. [speak] returns once the text has been said (or stopped). */
class Speech(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ok = false
    private val waiting = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private var n = 0

    suspend fun ready(): Boolean {
        if (tts != null) return ok
        ok = suspendCancellableCoroutine { cont ->
            var engine: TextToSpeech? = null
            engine = TextToSpeech(context.applicationContext) { status -> if (cont.isActive) cont.resume(status == TextToSpeech.SUCCESS) }
            tts = engine
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { id?.let { waiting.remove(it)?.complete(Unit) } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { id?.let { waiting.remove(it)?.complete(Unit) } }
            override fun onStop(id: String?, interrupted: Boolean) { id?.let { waiting.remove(it)?.complete(Unit) } }
        })
        return ok
    }

    /** Says [text], in pieces no longer than the voice accepts, and waits until the last one is done. */
    suspend fun speak(text: String) {
        val t = tts ?: return
        val max = (TextToSpeech.getMaxSpeechInputLength() - 100).coerceAtLeast(500)
        val pieces = chunks(text, max)
        var last: CompletableDeferred<Unit>? = null
        for (piece in pieces) {
            val id = "p${n++}"
            val done = CompletableDeferred<Unit>(); waiting[id] = done; last = done
            if (t.speak(piece, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) { waiting.remove(id); done.complete(Unit) }
        }
        try { last?.await() } finally { if (last?.isCompleted != true) stop() }
    }

    fun stop() { tts?.stop(); waiting.values.forEach { it.complete(Unit) }; waiting.clear() }
    fun shutdown() { stop(); tts?.shutdown(); tts = null }

    companion object {
        /** Splits at sentence ends (or spaces) so no piece is longer than [max]. */
        fun chunks(text: String, max: Int): List<String> {
            val out = ArrayList<String>(); var rest = text.trim()
            while (rest.length > max) {
                val window = rest.substring(0, max)
                val cut = listOf(". ", "? ", "! ", "; ", ", ", " ").firstNotNullOfOrNull { sep -> window.lastIndexOf(sep).takeIf { it > max / 3 }?.plus(sep.length) } ?: max
                out += rest.substring(0, cut).trim(); rest = rest.substring(cut).trim()
            }
            if (rest.isNotEmpty()) out += rest
            return out
        }
    }
}
