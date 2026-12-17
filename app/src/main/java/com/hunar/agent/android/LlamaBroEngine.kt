package com.hunar.agent.android

import android.content.Context
import android.util.Log
import com.hunar.agent.core.InferenceEngine
import com.suhel.llamabro.ContextSize
import com.suhel.llamabro.DeviceKind
import com.suhel.llamabro.DevicePolicy
import com.suhel.llamabro.LlamaBro
import com.suhel.llamabro.Model
import com.suhel.llamabro.ModelConfig
import com.suhel.llamabro.ModelSource
import com.suhel.llamabro.chat
import com.suhel.llamabro.chat.ChatEvent
import com.suhel.llamabro.chat.ChatRequest
import com.suhel.llamabro.chat.Content
import com.suhel.llamabro.chat.Message
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * The slow path, on llama-bro 2.4.0-alpha (llama.cpp b13151). It clears the b12292 floor the hybrid
 * qwen35 model needs, and it takes an image and text on the same request, so vision is real image
 * tokens rather than a slot.
 *
 * Every call here blocks on a coroutine. The runner only reaches this from the slow path, off the
 * main thread, and the fast path never touches it.
 */
class LlamaBroEngine(
    private val ctx: Context,
    private val modelPath: String,
    private val mmprojPath: String,
) : InferenceEngine {
    companion object {
        private const val TAG = "HunarLlama"
    }

    private var llama: LlamaBro? = null
    private var model: Model? = null
    private var loadMs = 0L
    private var tps = 0.0
    private var ceiling = 2048
    private var backend = "cpu"
    private var usedBackend = ""
    private var contextTokens = 4096
    private var threadCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)

    fun setBackend(b: String) {
        backend = b
    }

    fun setContextTokens(n: Int) {
        contextTokens = n
    }

    fun setThreads(n: Int) {
        threadCount = n
    }

    fun mmprojAttached(): Boolean = mmprojPath.isNotEmpty() && File(mmprojPath).isFile

    override fun name(): String = "llama-bro (llama.cpp b13151)"

    override fun load() {
        val weights = File(modelPath)
        if (!weights.isFile) throw IllegalStateException("no model file at $modelPath")
        val requested = backend.lowercase()
        try {
            loadWith(weights, requested)
            usedBackend = requested
        } catch (t: Throwable) {
            // A phone without the vendor GPU/NPU driver must still run: fall back to CPU once.
            if (requested == "cpu") throw t
            Log.w(TAG, "backend $requested failed (${t.message}); falling back to CPU")
            try {
                close()
            } catch (ignored: Exception) {
                // nothing loaded yet
            }
            loadWith(weights, "cpu")
            usedBackend = "cpu"
        }
        Log.i(TAG, "loaded in $loadMs ms backend=$usedBackend ctx=$contextTokens threads=$threadCount")
    }

    private fun loadWith(
        weights: File,
        which: String,
    ) {
        val encoder = File(mmprojPath)
        val hasEncoder = mmprojAttached()
        val policy =
            when (which) {
                "npu" -> DevicePolicy.Prefer(DeviceKind.Npu)
                "gpu" -> DevicePolicy.Prefer(DeviceKind.Gpu)
                else -> DevicePolicy.Prefer(DeviceKind.Cpu)
            }
        val started = System.currentTimeMillis()
        Log.i(TAG, "loading ${weights.absolutePath} backend=$which threads=$threadCount mmproj=$hasEncoder")
        runBlocking {
            val bro = LlamaBro.create(ctx)
            val source =
                ModelSource.file(weights.absolutePath) {
                    if (hasEncoder) mmproj = encoder.absolutePath
                }
            val config =
                ModelConfig {
                    contextSize = ContextSize.Fixed(this@LlamaBroEngine.contextTokens)
                    devicePolicy = policy
                    this.threads = this@LlamaBroEngine.threadCount
                }
            model = bro.loadModel(source, config)
            llama = bro
        }
        loadMs = System.currentTimeMillis() - started
        ceiling = model?.info?.contextSize ?: contextTokens
    }

    fun backendUsed(): String = usedBackend

    override fun complete(
        prompt: String,
        maxTokens: Int,
    ): String = ask(listOf(Message.user(prompt)), maxTokens)

    /** One image and one question on the same request, as image tokens the model actually sees. */
    fun completeWithImage(
        image: ByteArray,
        question: String,
        maxTokens: Int,
    ): String = ask(listOf(Message.user(Content.Text(question), Content.Image(image, "image/jpeg"))), maxTokens)

    private fun ask(
        messages: List<Message>,
        maxTokens: Int,
    ): String =
        runBlocking {
            val m = model ?: throw IllegalStateException("no model is loaded")
            val out = StringBuilder()
            val started = System.currentTimeMillis()
            m
                .chat(
                    ChatRequest {
                        this.messages = messages
                        sampling { this.maxTokens = maxTokens }
                        // Qwen 3.5 thinks by default. Hunar asks for one JSON object or one short
                        // answer, so hidden reasoning only burns minutes on a phone CPU.
                        reasoning { this.enableThinking = false }
                    },
                ).collect { event ->
                    when (event) {
                        is ChatEvent.ContentDelta -> out.append(event.delta)
                        is ChatEvent.Done -> event.timings?.let { if (it.predictedPerSecond > 0.0) tps = it.predictedPerSecond }
                        else -> Unit
                    }
                }
            Log.i(
                TAG,
                "ask done in ${System.currentTimeMillis() - started} ms, ${out.length} chars, $tps tok/s, maxTokens=$maxTokens",
            )
            out.toString()
        }

    override fun close() {
        val had = model
        try {
            // LlamaBro is a factory with no close(): the native shutdown hangs off the Model.
            // Model.close() only queues it, so wait for the join here; otherwise the weights can
            // still be resident when unload() returns and the next slow-path load doubles the RAM.
            runBlocking { had?.closeAndJoin() }
        } catch (e: Exception) {
            // already closed, or the native side is already gone
            try {
                had?.close()
            } catch (ignored: Exception) {
                // nothing left to release
            }
        }
        model = null
        llama = null
        if (had != null) Log.i(TAG, "closed; weights released")
    }

    override fun isLoaded(): Boolean = model != null

    override fun loadMillis(): Long = loadMs

    override fun tokensPerSecond(): Double = tps

    override fun tokenCeiling(): Int = ceiling
}
