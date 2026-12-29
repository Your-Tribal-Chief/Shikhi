package com.shikhi.education.core.tutor

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.shikhi.education.core.data.AuthRepository
import com.shikhi.education.core.database.StudyDao
import com.shikhi.education.core.database.TutorMessageEntity
import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class TutorError { NOT_CONFIGURED, BAD_KEY, RATE_LIMIT, DAILY_LIMIT, TOO_LONG, NETWORK, UNKNOWN }

class TutorException(val error: TutorError) : Exception(error.name)

data class TutorConfig(val workerUrl: String? = null, val dailyLimit: Int = 10)

/** Request building and reply parsing, kept free of Android types so it can be unit-tested. */
object TutorProtocol {
    const val MAX_INPUT = 3_000
    const val HISTORY = 8
    /** Tried in order; a model that is rate-limited or withdrawn is skipped. */
    val MODELS = listOf("openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b")

    fun systemPrompt(classLevel: Int, group: String?, language: AppLanguage): String = buildString {
        append("You are 'শিখি টিউটর', a warm, patient teacher for school students in Bangladesh (NCTB curriculum). ")
        append("The student is in class $classLevel")
        if (group != null) append(" ($group group)")
        append(". ")
        append(
            when {
                classLevel <= 3 -> "Use very short, simple sentences and everyday examples. "
                classLevel <= 8 -> "Use simple language and one clear example. "
                else -> "Give a complete explanation at the level of the class, with steps and formulas. "
            },
        )
        append(if (language == AppLanguage.EN) "Reply in English. " else "Reply in natural Bangla (keep necessary English terms). ")
        append("Help the student understand; do not just give the answer. Solve maths and physics step by step. ")
        append("If you are not sure of a fact, say so clearly and never invent sources, board questions or years. ")
        append("Never say your answer is an official board or NCTB answer. ")
        append("If a verified correct answer is given in the question, treat it as correct. ")
        append("Keep every reply suitable for children: politely decline sexual, violent, hateful or dangerous topics, and if the ")
        append("student seems unsafe or very upset, kindly tell them to talk to a parent, teacher or another trusted adult. ")
        append("Never ask for personal information. ")
        append("Write formulas in LaTeX between single dollar signs, like \$v = u + at\$, each on one line, never with brackets or display blocks. Use short paragraphs, '- ' bullets and **bold**; no tables wider than 3 columns, no HTML.")
    }

    /** Explains a finished multiple-choice question. */
    fun explainPrompt(question: String, options: List<String>, chosen: String?, correct: String, explanation: String?): String = buildString {
        append("এই MCQ-টা আমাকে বুঝিয়ে দাও।\n\n")
        append("প্রশ্ন: $question\n")
        options.forEach { append("- $it\n") }
        append(if (chosen == null) "আমি উত্তর দিইনি।\n" else if (chosen == correct) "আমার উত্তর: $chosen (সঠিক)\n" else "আমার উত্তর: $chosen (ভুল)\n")
        append("সঠিক উত্তর: $correct\n")
        if (!explanation.isNullOrBlank()) append("দেওয়া ব্যাখ্যা: $explanation\n")
        append("\nবলো: প্রশ্নটা কী চাইছে, ")
        if (chosen != null && chosen != correct) append("আমার উত্তর কেন ভুল, ")
        append("সঠিক উত্তর কেন সঠিক, মূল ধারণাটা কী, একটা সহজ উদাহরণ, আর শেষে একই রকম একটা অনুশীলন প্রশ্ন।")
    }

    fun body(model: String, system: String, history: List<Pair<String, String>>): String = buildJsonObject {
        put("model", model)
        put("max_completion_tokens", 1400)
        put("temperature", 0.4)
        if (model.startsWith("openai/gpt-oss")) put("reasoning_effort", "low")
        putJsonArray("messages") {
            addJsonObject { put("role", "system"); put("content", system) }
            history.forEach { (role, text) -> addJsonObject { put("role", role); put("content", text) } }
        }
    }.toString()

    fun reply(json: String): String? = runCatching {
        val root = Json.parseToJsonElement(json) as JsonObject
        root["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.contentOrNull
            ?.replace(Regex("(?s)<think>.*?</think>"), "")?.trim()?.ifEmpty { null }
    }.getOrNull()
}

/** A question handed over from an exam or practice review. */
@Singleton
class TutorInbox @Inject constructor() {
    val pending = MutableStateFlow<String?>(null)
}

@Singleton
class TutorRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val db: FirebaseFirestore,
    private val auth: AuthRepository,
    private val dao: StudyDao,
    private val secrets: SecretStore,
) {
    private val prefs = context.getSharedPreferences("tutor_usage", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).readTimeout(55, TimeUnit.SECONDS).build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private var config: TutorConfig? = null

    val messages: Flow<List<TutorMessageEntity>> = dao.observeTutorMessages()

    fun hasOwnKey(): Boolean = secrets.read() != null
    fun saveOwnKey(key: String?) = secrets.save(key)

    /** The shared tutor server is configured in Firestore, so it can be switched on without a new APK. */
    suspend fun config(): TutorConfig = config ?: run {
        val doc = withTimeoutOrNull(8_000) { runCatching { db.collection("app_config").document("ai").get().await() }.getOrNull() }
        TutorConfig(
            workerUrl = doc?.getString("workerUrl")?.takeIf { it.startsWith("https://") },
            dailyLimit = doc?.getLong("dailyLimit")?.toInt() ?: 10,
        ).also { if (doc != null) config = it }
    }

    suspend fun isReady(): Boolean = hasOwnKey() || config().workerUrl != null

    private fun usageKey(): String = "${auth.currentUid}_${ExamCalendar.dayOf(System.currentTimeMillis())}"
    private fun limit(c: TutorConfig) = if (c.workerUrl == null) OWN_KEY_LIMIT else c.dailyLimit
    suspend fun remainingToday(): Int = (limit(config()) - prefs.getInt(usageKey(), 0)).coerceAtLeast(0)

    suspend fun ask(text: String, profile: UserProfile, language: AppLanguage): Result<Unit> {
        val question = text.trim()
        if (question.isEmpty()) return Result.success(Unit)
        if (question.length > TutorProtocol.MAX_INPUT) return Result.failure(TutorException(TutorError.TOO_LONG))
        val c = config()
        val ownKey = secrets.read()
        if (c.workerUrl == null && ownKey == null) return Result.failure(TutorException(TutorError.NOT_CONFIGURED))
        if (remainingToday() == 0) return Result.failure(TutorException(TutorError.DAILY_LIMIT))

        dao.insertTutorMessage(TutorMessageEntity(role = "user", text = question, createdAt = System.currentTimeMillis()))
        val history = dao.recentTutorMessages(TutorProtocol.HISTORY).reversed().dropWhile { it.role != "user" }.map { it.role to it.text }
        val result = try {
            val reply = withContext(Dispatchers.IO) {
                if (c.workerUrl != null) askWorker(c.workerUrl, history, profile, language) else askDirect(ownKey!!, history, profile, language)
            }
            Result.success(reply)
        } catch (e: TutorException) {
            Result.failure(e)
        } catch (e: IOException) {
            Result.failure(TutorException(TutorError.NETWORK))
        }
        return result.map { reply ->
            dao.insertTutorMessage(TutorMessageEntity(role = "assistant", text = reply, createdAt = System.currentTimeMillis()))
            val key = usageKey()
            prefs.edit { putInt(key, prefs.getInt(key, 0) + 1) }
        }
    }

    private suspend fun askWorker(url: String, history: List<Pair<String, String>>, profile: UserProfile, language: AppLanguage): String {
        val token = auth.idToken() ?: throw TutorException(TutorError.UNKNOWN)
        val body = buildJsonObject {
            put("classLevel", profile.classLevel)
            put("group", profile.group?.id)
            put("language", language.tag)
            putJsonArray("messages") { history.forEach { (r, t) -> addJsonObject { put("role", r); put("content", t) } } }
        }.toString()
        val request = Request.Builder().url("${url.trimEnd('/')}/ai/chat").header("Authorization", "Bearer $token").post(body.toRequestBody(jsonType)).build()
        http.newCall(request).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.isSuccessful) return TutorProtocol.reply(text) ?: throw TutorException(TutorError.UNKNOWN)
            throw TutorException(if (r.code == 429) (if ("daily" in text) TutorError.DAILY_LIMIT else TutorError.RATE_LIMIT) else TutorError.UNKNOWN)
        }
    }

    private fun askDirect(key: String, history: List<Pair<String, String>>, profile: UserProfile, language: AppLanguage): String {
        val system = TutorProtocol.systemPrompt(profile.classLevel, profile.group?.id, language)
        var last = TutorError.UNKNOWN
        for (model in TutorProtocol.MODELS) {
            val request = Request.Builder().url(GROQ_URL).header("Authorization", "Bearer $key")
                .post(TutorProtocol.body(model, system, history).toRequestBody(jsonType)).build()
            http.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (r.isSuccessful) TutorProtocol.reply(text)?.let { return it }
                if (r.code == 401 || r.code == 403) throw TutorException(TutorError.BAD_KEY)
                last = if (r.code == 429) TutorError.RATE_LIMIT else TutorError.UNKNOWN
            }
        }
        throw TutorException(last)
    }

    suspend fun clear() = dao.clearTutorMessages()

    /** Sends a wrong or unsuitable reply to the reviewers. */
    suspend fun report(message: TutorMessageEntity, reason: String): Result<Unit> = runCatching {
        val uid = auth.currentUid ?: error("signed out")
        val data = mapOf(
            "reporterUid" to uid, "kind" to "ai_answer", "refId" to "local_${message.id}",
            "reason" to "$reason\n---\n${message.text}".take(1000), "status" to "open", "createdAt" to FieldValue.serverTimestamp(),
        )
        withTimeoutOrNull(15_000) { db.collection("ai_reports").add(data).await() } ?: throw IOException("timeout")
        Unit
    }

    private companion object {
        const val GROQ_URL = "https://api.groq.com/openai/v1/chat/completions"
        const val OWN_KEY_LIMIT = 50
    }
}
