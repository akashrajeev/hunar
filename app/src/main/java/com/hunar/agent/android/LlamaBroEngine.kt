package com.hunar.agent.android

import android.content.Context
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
    private var llama: LlamaBro? = null
    private var model: Model? = null
    private var loadMs = 0L
    private var tps = 0.0
    private var ceiling = 2048
    private var backend = "cpu"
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
        val encoder = File(mmprojPath)
        val hasEncoder = mmprojAttached()
        val policy =
            when (backend) {
                "npu" -> DevicePolicy.Prefer(DeviceKind.Npu)
                "gpu" -> DevicePolicy.Prefer(DeviceKind.Gpu)
                else -> DevicePolicy.Prefer(DeviceKind.Cpu)
            }
        val started = System.currentTimeMillis()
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
            m
                .chat(
                    ChatRequest {
                        this.messages = messages
                        sampling { this.maxTokens = maxTokens }
                    },
                ).collect { event ->
                    when (event) {
                        is ChatEvent.ContentDelta -> out.append(event.delta)
                        is ChatEvent.Done -> event.timings?.let { if (it.predictedPerSecond > 0.0) tps = it.predictedPerSecond }
                        else -> Unit
                    }
                }
            out.toString()
        }

    override fun close() {
        try {
            model?.close()
        } catch (e: Exception) {
            // already closed
        }
        model = null
        llama = null
    }

    override fun isLoaded(): Boolean = model != null

    override fun loadMillis(): Long = loadMs

    override fun tokensPerSecond(): Double = tps

    override fun tokenCeiling(): Int = ceiling
}
