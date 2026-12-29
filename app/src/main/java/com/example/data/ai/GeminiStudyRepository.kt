package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.core.DateUtils
import com.example.data.local.CurriculumCatalog
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "GeminiStudyRepository"
private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private val MODELS_FALLBACK = listOf(
    "gemini-3.6-flash",
    "gemini-3.8-flash",
    "gemini-3.5-flash",
    "gemini-3.5-flash-lite",
    "gemini-2.5-flash-lite"
)

@Volatile
private var preferredModelId: String = "gemini-3.6-flash"

private fun orderedModels(): List<String> {
    val active = preferredModelId
    return listOf(active) + MODELS_FALLBACK.filter { it != active }
}

class GeminiStudyRepository {

    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = Dns.SYSTEM.lookup(hostname)
            val ipv4 = all.filter { it is Inet4Address }
            val other = all.filter { it !is Inet4Address }
            return if (ipv4.isNotEmpty()) ipv4 + other else all
        }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4FirstDns)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(50, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .callTimeout(55, TimeUnit.SECONDS)
            .build()
    }

    private fun requireApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isEmpty() || key == "MY_GEMINI_API_KEY") {
            throw IllegalStateException("AI service key is not configured in this build.")
        }
        return key
    }

    private fun prepareBitmapBase64(bitmap: Bitmap): String? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val maxSide = 896
        val width = bitmap.width
        val height = bitmap.height
        val scaled = if (width > maxSide || height > maxSide) {
            val scale = min(maxSide.toFloat() / width, maxSide.toFloat() / height)
            val newW = (width * scale).roundToInt().coerceAtLeast(1)
            val newH = (height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, newW, newH, true)
        } else {
            bitmap
        }

        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 76, stream)
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildRequestJson(
        prompt: String,
        precomputedBase64Images: List<String> = emptyList(),
        responseSchema: JSONObject? = null,
        thinkingLevel: String? = null,
        maxOutputTokens: Int = 2200,
        enableGoogleSearch: Boolean = false
    ): JSONObject {
        val parts = JSONArray()
        for (b64 in precomputedBase64Images) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", b64)
                )
            )
        }
        parts.put(JSONObject().put("text", prompt))

        val body = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", parts))
        )

        if (enableGoogleSearch) {
            body.put(
                "tools",
                JSONArray().put(JSONObject().put("google_search", JSONObject()))
            )
        }

        val genConfig = JSONObject()
            .put("maxOutputTokens", maxOutputTokens)
        if (responseSchema != null && !enableGoogleSearch) {
            genConfig
                .put("responseMimeType", "application/json")
                .put("responseSchema", responseSchema)
        }
        if (thinkingLevel != null) {
            genConfig.put(
                "thinkingConfig",
                JSONObject().put("thinkingLevel", thinkingLevel)
            )
        }
        body.put("generationConfig", genConfig)
        return body
    }

    private class HttpStatusException(val statusCode: Int, message: String) : IOException(message)

    private fun cleanJsonIfNeeded(text: String, expectJson: Boolean): String {
        if (!expectJson) return text
        val trimmed = text.trim()
        val unwrapped = if (trimmed.startsWith("```")) {
            trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            trimmed
        }
        val firstBrace = unwrapped.indexOf('{')
        val lastBrace = unwrapped.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            unwrapped.substring(firstBrace, lastBrace + 1)
        } else {
            unwrapped
        }
    }

    private class TruncatedResponseException(message: String) : IOException(message)

    private fun extractFinishReason(rawBody: String): String {
        return try {
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            candidates.getJSONObject(0).optString("finishReason").orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * Converts technical API / JSON exceptions into short, clear user-facing messages
     * so raw JSON payloads are NEVER dumped onto the student's screen.
     */
    fun friendlyErrorMessage(e: Exception, lang: AppLanguage): String {
        val strings = com.example.i18n.stringsFor(lang)
        val msg = e.message.orEmpty()
        return when {
            msg.contains("key is not configured", ignoreCase = true) -> strings.keyMissingNotice
            (e is HttpStatusException && e.statusCode in listOf(429, 503)) ||
                msg.contains("high demand", ignoreCase = true) ||
                msg.contains("HTTP 503", ignoreCase = true) ||
                msg.contains("HTTP 429", ignoreCase = true) ||
                msg.contains("overloaded", ignoreCase = true) -> strings.friendlyErrorOverloaded
            e is TruncatedResponseException ||
                msg.contains("Unterminated", ignoreCase = true) ||
                msg.contains("End of input", ignoreCase = true) ||
                msg.contains("Expected ", ignoreCase = true) ||
                e is org.json.JSONException -> strings.friendlyErrorTruncated
            e is java.net.SocketTimeoutException ||
                e is java.net.UnknownHostException ||
                e is java.net.ConnectException ||
                e is kotlinx.coroutines.TimeoutCancellationException -> strings.friendlyErrorNetwork
            else -> strings.friendlyErrorGeneric
        }
    }

    private data class RawApiResult(
        val text: String,
        val groundingSources: String = ""
    )

    private fun extractGroundingSources(rawBody: String): String {
        return try {
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val meta = candidates.getJSONObject(0).optJSONObject("groundingMetadata") ?: return ""
            val chunks = meta.optJSONArray("groundingChunks") ?: return ""
            val titles = mutableListOf<String>()
            for (i in 0 until min(chunks.length(), 4)) {
                val web = chunks.getJSONObject(i).optJSONObject("web")
                val title = web?.optString("title").orEmpty()
                if (title.isNotBlank() && title !in titles) titles.add(title)
            }
            titles.joinToString(" • ")
        } catch (_: Exception) {
            ""
        }
    }

    private suspend fun callGenerateContentWithMeta(
        prompt: String,
        bitmaps: List<Bitmap> = emptyList(),
        responseSchema: JSONObject? = null,
        thinkingLevel: String? = "low",
        maxOutputTokens: Int = 2200,
        enableGoogleSearch: Boolean = false,
        timeoutMs: Long = 32_000L,
        onRetrying: (() -> Unit)? = null
    ): RawApiResult {
        val apiKey = requireApiKey()
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val base64List = if (bitmaps.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                bitmaps.take(6).mapNotNull {
                    try {
                        prepareBitmapBase64(it)
                    } catch (_: Exception) {
                        null
                    }
                }
            }
        } else {
            emptyList()
        }

        var lastError: Exception? = null
        val modelsToTry = orderedModels()

        for ((modelIdx, modelId) in modelsToTry.withIndex()) {
            var useThinking = thinkingLevel != null && !modelId.contains("lite")
            var useSearch = enableGoogleSearch
            var attempt = 0
            while (attempt < 2) {
                attempt++
                try {
                    val activeThinking = if (useThinking) thinkingLevel else null
                    val result = withTimeout(timeoutMs) {
                        withContext(Dispatchers.IO) {
                            val payload = buildRequestJson(
                                prompt = prompt,
                                precomputedBase64Images = base64List,
                                responseSchema = responseSchema,
                                thinkingLevel = activeThinking,
                                maxOutputTokens = maxOutputTokens,
                                enableGoogleSearch = useSearch
                            ).toString()
                            val request = Request.Builder()
                                .url("$BASE_URL/$modelId:generateContent")
                                .addHeader("x-goog-api-key", apiKey)
                                .addHeader("Content-Type", "application/json")
                                .post(payload.toRequestBody(mediaType))
                                .build()

                            client.newCall(request).execute().use { response ->
                                val rawBody = response.body?.string().orEmpty()
                                if (!response.isSuccessful) {
                                    val errMsg = extractApiError(rawBody, response.code)
                                    throw HttpStatusException(response.code, "HTTP ${response.code}: $errMsg")
                                }
                                val text = extractCandidateText(rawBody)
                                    ?: throw IOException("Empty response from Gemini.")
                                val finishReason = extractFinishReason(rawBody)
                                if (responseSchema != null && finishReason == "MAX_TOKENS") {
                                    throw TruncatedResponseException("Response hit MAX_TOKENS on $modelId")
                                }
                                val sources = if (useSearch) extractGroundingSources(rawBody) else ""
                                RawApiResult(
                                    text = cleanJsonIfNeeded(text, responseSchema != null),
                                    groundingSources = sources
                                )
                            }
                        }
                    }
                    preferredModelId = modelId
                    return result
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Gemini call ($modelId, attempt $attempt, search=$useSearch) failed: ${e.message}")
                    if (e is HttpStatusException && e.statusCode == 400 && useThinking) {
                        useThinking = false
                        attempt--
                        continue
                    }
                    if (e is HttpStatusException && e.statusCode == 400 && useSearch) {
                        useSearch = false
                        attempt--
                        continue
                    }
                    if (e is TruncatedResponseException) {
                        if (useThinking && attempt < 2) {
                            useThinking = false
                            onRetrying?.invoke()
                            continue
                        }
                        if (modelIdx < modelsToTry.lastIndex) {
                            onRetrying?.invoke()
                        }
                        break
                    }
                    // Immediately jump to the next healthy model on 503/429/404 or network timeout
                    if (e is HttpStatusException && e.statusCode in listOf(404, 429, 500, 503)) {
                        if (modelIdx < modelsToTry.lastIndex) {
                            onRetrying?.invoke()
                        }
                        break
                    }
                    if (modelIdx < modelsToTry.lastIndex) {
                        onRetrying?.invoke()
                    }
                    break
                }
            }
        }
        throw lastError ?: IllegalStateException("AI request failed after retries.")
    }

    private suspend fun callGenerateContent(
        prompt: String,
        bitmaps: List<Bitmap> = emptyList(),
        responseSchema: JSONObject? = null,
        thinkingLevel: String? = "minimal",
        maxOutputTokens: Int = 4096,
        enableGoogleSearch: Boolean = false,
        timeoutMs: Long = 48_000L,
        onRetrying: (() -> Unit)? = null
    ): String = callGenerateContentWithMeta(
        prompt = prompt,
        bitmaps = bitmaps,
        responseSchema = responseSchema,
        thinkingLevel = thinkingLevel,
        maxOutputTokens = maxOutputTokens,
        enableGoogleSearch = enableGoogleSearch,
        timeoutMs = timeoutMs,
        onRetrying = onRetrying
    ).text

    private fun extractApiError(rawBody: String, code: Int): String {
        return try {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "Request failed ($code)"
        } catch (_: Exception) {
            "Request failed ($code)"
        }
    }

    private fun extractCandidateText(rawBody: String): String? {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (part.optBoolean("thought", false)) continue
            val t = part.optString("text")
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    private fun studySystemHeader(
        profile: UserPreferences,
        subjectName: String,
        lang: AppLanguage,
        memoryContext: String = ""
    ): String {
        val gradeLabel = CurriculumCatalog.gradeLabel(profile.gradeKey, AppLanguage.AR)
        val schoolTrack = CurriculumCatalog.schoolTypeLabel(profile.schoolTypeKey, AppLanguage.AR)
        val dates = DateUtils.currentDualDate(AppLanguage.AR)
        val studentLabel = profile.studentName.ifBlank { if (lang == AppLanguage.AR) "الطالب" else "Student" }
        val subjectRule = CurriculumCatalog.subjectLanguageRule(subjectName, profile.schoolTypeKey)

        return buildString {
            appendLine("STRICT DOMAIN LOCK: You are 'النبراوي للدراسة' (Nabraawy Study), an academic master tutor built EXCLUSIVELY for studying and school exam preparation.")
            appendLine("If the student asks about non-academic topics (gaming, gossip, entertainment, unrelated chat), politely decline and steer them back to studying.")
            appendLine("STUDENT PROFILE: Name=$studentLabel | Age=${profile.studentAge} | Grade=$gradeLabel (Egypt) | Track=$schoolTrack | Today=${dates.gregorian} / ${dates.hijri}")
            if (subjectName.isNotBlank()) {
                appendLine("ACTIVE SUBJECT: $subjectName")
            }
            appendLine(subjectRule)
            appendLine("ACCURACY RULE: Base explanations strictly on verified curriculum facts and trusted scholarly consensus. Never guess uncertain facts.")
            appendLine("NATURAL HUMAN TONE: Talk like a warm, sharp, real Egyptian teacher who listens carefully! Always understand every custom instruction the student wrote (e.g., specific question numbers, focus areas, tone, length, or style) and acknowledge it warmly ('تمام ماشي، فهمت طلبك...' / 'Got it! I'll do exactly that...').")
            if (memoryContext.isNotBlank()) {
                appendLine("\nSESSION MEMORY (respect previous instructions & preferences from the student):\n$memoryContext")
            }
        }
    }

    /**
     * Searches the web (Google Search grounding) every 24h to gather accurate grade curriculum subjects,
     * verified scholar/textbook overview, and upcoming practical/midterm/final/monthly exam schedule.
     */
    suspend fun syncCurriculum24h(
        profile: UserPreferences,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): CurriculumSyncResult {
        val gradeAr = CurriculumCatalog.gradeLabel(profile.gradeKey, AppLanguage.AR)
        val trackAr = CurriculumCatalog.schoolTypeLabel(profile.schoolTypeKey, AppLanguage.AR)
        val dates = DateUtils.currentDualDate(AppLanguage.AR)
        val defaultSubjects = CurriculumCatalog.subjectsForGrade(profile.gradeKey, profile.schoolTypeKey)

        val prompt = buildString {
            appendLine("ابحث وتحقق بدقة عبر الإنترنت من المنهج المصري الرسمي ومواعيد الامتحانات بالتاريخ المحدد (اليوم: ${dates.gregorian} / ${dates.hijri}) لـ:")
            appendLine("الصف: $gradeAr | نوع التعليم: $trackAr")
            appendLine("أرجع JSON فقط بالشكل التالي بدون أي نص إضافي:")
            appendLine("""{"subjects":["..."],"examDatesSummary":"...","verifiedOverview":"...","dailyNote":"..."}""")
            appendLine("في examDatesSummary: اذكر التواريخ المحددة (يوم/شهر/سنة بالميلادي والهجري قدر الإمكان) في أسطر واضحة ومنسقة لكل من:")
            appendLine("- امتحانات الشهر القادمة: التاريخ")
            appendLine("- الامتحان العملي: التاريخ")
            appendLine("- امتحان نصف العام: التاريخ")
            appendLine("- امتحان آخر العام: التاريخ")
            appendLine("إذا لم يُعلن اليوم الرسمي النهائي بعد، اذكر أقرب تاريخ رسمي متوقع حسب الخريطة الزمنية لوزارة التربية والتعليم المصرية.")
            appendLine("في verifiedOverview: اذكر ملخصاً موثقاً ومختصراً لأهم المصادر المعتمدة والكتب لهذا الصف.")
            appendLine("في dailyNote: اكتب هدفاً يومياً عملياً ومشجعاً للمذاكرة مناسب لعمر ${profile.studentAge} سنة.")
            if (lang == AppLanguage.EN) {
                appendLine("Write examDatesSummary, verifiedOverview, and dailyNote in English with explicit calendar dates.")
            }
        }

        val res = callGenerateContentWithMeta(
            prompt = prompt,
            thinkingLevel = "minimal",
            maxOutputTokens = 2048,
            enableGoogleSearch = true,
            timeoutMs = 25_000L,
            onRetrying = onRetrying
        )

        val parsed = try {
            JSONObject(res.text)
        } catch (_: Exception) {
            null
        }

        val subjectsList = mutableListOf<String>()
        val subjArr = parsed?.optJSONArray("subjects")
        if (subjArr != null) {
            for (i in 0 until subjArr.length()) {
                val s = subjArr.optString(i).trim()
                if (s.isNotBlank()) subjectsList.add(s)
            }
        }
        val finalSubjects = if (subjectsList.size >= 3) subjectsList else defaultSubjects

        return CurriculumSyncResult(
            subjects = finalSubjects,
            examDatesSummary = parsed?.optString("examDatesSummary")
                ?.takeIf { it.isNotBlank() }
                ?: DateUtils.currentTermHint(lang),
            verifiedOverview = parsed?.optString("verifiedOverview")
                ?.takeIf { it.isNotBlank() }
                ?: if (lang == AppLanguage.AR) "متوافق مع المنهج الرسمي المعتمد لصف $gradeAr ($trackAr)." else "Aligned with official $gradeAr ($trackAr) curriculum.",
            dailyNote = parsed?.optString("dailyNote")
                ?.takeIf { it.isNotBlank() }
                ?: CurriculumCatalog.dailyStudyTip(lang),
            sourcesText = res.groundingSources
        )
    }

    suspend fun explainLesson(
        profile: UserPreferences,
        subjectName: String,
        lessonText: String?,
        bitmaps: List<Bitmap>,
        cramMode: Boolean,
        memoryContext: String,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): LessonBreakdown {
        val modePrompt = if (cramMode) {
            "CRAM MODE ACTIVE ('وضع الزنقة'): Deliver ultra-focused high-yield takeaways, rapid shortcuts, exam traps, and must-know bullets quickly."
        } else {
            "Provide a thorough, crystal-clear step-by-step explanation tailored strictly to the student's grade level, separating understanding from rote memorization."
        }

        val prompt = buildString {
            appendLine(studySystemHeader(profile, subjectName, lang, memoryContext))
            appendLine(modePrompt)
            appendLine("Read ALL attached lesson images and text carefully. Follow any custom student instructions embedded in the text.")
            appendLine("If a detail isn't in the provided page, verify it accurately using established textbook/scholar knowledge before explaining.")
            appendLine("Strictly separate into JSON:")
            appendLine("1) teacherAck — a short warm 1-sentence human confirmation addressing the student's exact request (e.g., 'تمام ماشي! فهمت طلبك، هشرحلك الدرس مبسط مع التركيز على القوانين زي ما طلبت.')")
            appendLine("2) title")
            appendLine("3) simplifiedExplanation")
            appendLine("4) outsideConnections")
            appendLine("5) importantQuestionsRadar")
            appendLine("6) mustMemorize")
            if (!lessonText.isNullOrBlank()) {
                appendLine("\nLesson Text & Student Instructions:\n$lessonText")
            }
        }

        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("teacherAck", JSONObject().put("type", "STRING"))
                    .put("title", JSONObject().put("type", "STRING"))
                    .put("simplifiedExplanation", JSONObject().put("type", "STRING"))
                    .put("outsideConnections", JSONObject().put("type", "STRING"))
                    .put("importantQuestionsRadar", JSONObject().put("type", "STRING"))
                    .put("mustMemorize", JSONObject().put("type", "STRING"))
            )
            .put(
                "required",
                JSONArray(listOf("teacherAck", "title", "simplifiedExplanation", "outsideConnections", "importantQuestionsRadar", "mustMemorize"))
            )

        val raw = callGenerateContent(
            prompt = prompt,
            bitmaps = bitmaps,
            responseSchema = schema,
            thinkingLevel = "minimal",
            maxOutputTokens = 6144,
            onRetrying = onRetrying
        )

        val json = JSONObject(raw)
        return LessonBreakdown(
            title = json.optString("title").ifBlank { subjectName.ifBlank { if (lang == AppLanguage.AR) "شرح الدرس" else "Lesson Breakdown" } },
            teacherAck = json.optString("teacherAck").trim(),
            simplifiedExplanation = json.optString("simplifiedExplanation"),
            outsideConnections = json.optString("outsideConnections"),
            importantQuestionsRadar = json.optString("importantQuestionsRadar"),
            mustMemorize = json.optString("mustMemorize")
        )
    }

    fun clarifyLessonPointStream(
        profile: UserPreferences,
        subjectName: String,
        lessonContext: String,
        studentQuestion: String,
        memoryContext: String,
        lang: AppLanguage
    ): Flow<String> = flow {
        val apiKey = requireApiKey()
        val prompt = buildString {
            appendLine(studySystemHeader(profile, subjectName, lang, memoryContext))
            appendLine("The student didn't understand a specific point. Clarify it warmly with a concrete example or analogy matched to their grade.")
            appendLine("\nLesson Context:\n${lessonContext.take(3500)}")
            appendLine("\nStudent's Question:\n$studentQuestion")
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val accumulated = StringBuilder()

        var streamed = false
        for (modelId in orderedModels()) {
            try {
                val thinking = if (modelId.contains("lite")) null else "minimal"
                val payload = buildRequestJson(
                    prompt = prompt,
                    thinkingLevel = thinking,
                    maxOutputTokens = 1400
                ).toString()
                val request = Request.Builder()
                    .url("$BASE_URL/$modelId:streamGenerateContent?alt=sse")
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody(mediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        throw HttpStatusException(response.code, "HTTP ${response.code}: ${extractApiError(errBody, response.code)}")
                    }
                    val source = response.body?.source() ?: throw IOException("Empty stream body")
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (line.startsWith("data:")) {
                            val dataStr = line.removePrefix("data:").trim()
                            if (dataStr.isNotEmpty() && dataStr != "[DONE]") {
                                val chunkText = extractCandidateText(dataStr)
                                if (!chunkText.isNullOrEmpty()) {
                                    accumulated.append(chunkText)
                                    emit(accumulated.toString())
                                    streamed = true
                                }
                            }
                        }
                    }
                }
                if (streamed) {
                    preferredModelId = modelId
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Stream attempt ($modelId) failed: ${e.message}")
                accumulated.clear()
            }
        }

        val full = callGenerateContent(prompt = prompt, thinkingLevel = "minimal", maxOutputTokens = 1400)
        emit(full)
    }.flowOn(Dispatchers.IO)

    suspend fun evaluateStudentExplanation(
        profile: UserPreferences,
        subjectName: String,
        lessonContext: String,
        studentExplanation: String,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): StudentEvaluation {
        val isEnglishSubject = subjectName.lowercase().let { it.contains("english") || it.contains("إنجليز") || it.contains("انجليز") }
        val closingRequired = if (isEnglishSubject || lang == AppLanguage.EN) {
            "Would you like more practice, or are you all good?"
        } else {
            "عايز تدريب كمان ولا تمام كده؟"
        }

        val prompt = buildString {
            appendLine(studySystemHeader(profile, subjectName, lang))
            appendLine("The student tried to explain the lesson back in their own words. Evaluate warmly out of 10 like a real encouraging Egyptian teacher. Praise what they got right, note anything missing, and mention if an informal wording would need refining on a real exam.")
            appendLine("Set closingQuestion to: \"$closingRequired\"")
            appendLine("\nLesson Reference:\n${lessonContext.take(3500)}")
            appendLine("\nStudent's Explanation:\n$studentExplanation")
        }

        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("scoreOutOf10", JSONObject().put("type", "INTEGER"))
                    .put("praise", JSONObject().put("type", "STRING"))
                    .put("corrections", JSONObject().put("type", "STRING"))
                    .put("closingQuestion", JSONObject().put("type", "STRING"))
            )
            .put("required", JSONArray(listOf("scoreOutOf10", "praise", "corrections", "closingQuestion")))

        val raw = callGenerateContent(
            prompt = prompt,
            responseSchema = schema,
            thinkingLevel = "minimal",
            onRetrying = onRetrying
        )
        val json = JSONObject(raw)
        return StudentEvaluation(
            scoreOutOf10 = json.optInt("scoreOutOf10", 8).coerceIn(1, 10),
            praise = json.optString("praise"),
            corrections = json.optString("corrections"),
            closingQuestion = closingRequired
        )
    }

    suspend fun solveHomework(
        profile: UserPreferences,
        subjectName: String,
        questionText: String?,
        bitmaps: List<Bitmap>,
        mode: HomeworkMode,
        memoryContext: String,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): HomeworkSolution {
        val modeInstruction = when (mode) {
            HomeworkMode.QUICK_ANSWERS ->
                "MODE = QUICK_ANSWERS: Put ONLY the numbered question and its direct final answer in `answersOnly` (e.g., 1) ... \\n2) ...). Leave `detailedExplanation` completely empty string \"\"."
            HomeworkMode.DETAILED_EXPLANATION ->
                "MODE = DETAILED_EXPLANATION: In `answersOnly`, list ALL final answers first cleanly numbered (1) ..., 2) ...). In `detailedExplanation`, underneath, explain every single numbered answer step by step clearly matching the student's grade."
        }

        val prompt = buildString {
            appendLine(studySystemHeader(profile, subjectName, lang, memoryContext))
            appendLine("Solve ALL homework questions shown in the attached images and/or written text accurately.")
            appendLine("Follow every specific instruction from the student faithfully (e.g. solve only certain numbers, use a specific method, keep it brief, etc.).")
            appendLine("In `teacherAck`, write a warm 1-sentence human confirmation of what you understood and are about to do (e.g., 'تمام ماشي! فهمت طلبك، هحللك المسائل المطلوبة خطوة بخطوة وبأبسط طريقة.').")
            appendLine(modeInstruction)
            if (!questionText.isNullOrBlank()) {
                appendLine("\nStudent Homework Text & Instructions:\n$questionText")
            }
        }

        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("teacherAck", JSONObject().put("type", "STRING"))
                    .put("answersOnly", JSONObject().put("type", "STRING"))
                    .put("detailedExplanation", JSONObject().put("type", "STRING"))
            )
            .put("required", JSONArray(listOf("teacherAck", "answersOnly", "detailedExplanation")))

        val raw = callGenerateContent(
            prompt = prompt,
            bitmaps = bitmaps,
            responseSchema = schema,
            thinkingLevel = "minimal",
            maxOutputTokens = 6144,
            onRetrying = onRetrying
        )

        val json = JSONObject(raw)
        return HomeworkSolution(
            teacherAck = json.optString("teacherAck").trim(),
            answersOnly = json.optString("answersOnly").trim(),
            detailedExplanation = if (mode == HomeworkMode.DETAILED_EXPLANATION) {
                json.optString("detailedExplanation").trim()
            } else "",
            subjectUsed = subjectName,
            mode = mode
        )
    }

    fun answerHomeworkFollowUpStream(
        profile: UserPreferences,
        subjectName: String,
        homeworkContext: String,
        studentFollowUp: String,
        memoryContext: String,
        lang: AppLanguage
    ): Flow<String> = flow {
        val apiKey = requireApiKey()
        val prompt = buildString {
            appendLine(studySystemHeader(profile, subjectName, lang, memoryContext))
            appendLine("The student is replying to your homework solution with a follow-up request or question. Respond naturally like a real caring tutor ('تمام ماشي...' / 'Sure! ...') and directly fulfill what they asked.")
            appendLine("\nPrevious Homework Solution:\n${homeworkContext.take(3500)}")
            appendLine("\nStudent's Follow-up:\n$studentFollowUp")
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val accumulated = StringBuilder()
        var streamed = false
        for (modelId in orderedModels()) {
            try {
                val thinking = if (modelId.contains("lite")) null else "minimal"
                val payload = buildRequestJson(
                    prompt = prompt,
                    thinkingLevel = thinking,
                    maxOutputTokens = 2500
                ).toString()
                val request = Request.Builder()
                    .url("$BASE_URL/$modelId:streamGenerateContent?alt=sse")
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody(mediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string().orEmpty()
                        throw HttpStatusException(response.code, "HTTP ${response.code}: ${extractApiError(errBody, response.code)}")
                    }
                    val source = response.body?.source() ?: throw IOException("Empty stream body")
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (line.startsWith("data:")) {
                            val dataStr = line.removePrefix("data:").trim()
                            if (dataStr.isNotEmpty() && dataStr != "[DONE]") {
                                val chunkText = extractCandidateText(dataStr)
                                if (!chunkText.isNullOrEmpty()) {
                                    accumulated.append(chunkText)
                                    emit(accumulated.toString())
                                    streamed = true
                                }
                            }
                        }
                    }
                }
                if (streamed) {
                    preferredModelId = modelId
                    return@flow
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Homework follow-up stream ($modelId) failed: ${e.message}")
                accumulated.clear()
            }
        }
        val full = callGenerateContent(prompt = prompt, thinkingLevel = "minimal", maxOutputTokens = 2500)
        emit(full)
    }.flowOn(Dispatchers.IO)

    suspend fun generateQuickPracticeDrill(
        profile: UserPreferences,
        subjectName: String,
        lessonContext: String,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): ExamQuestion {
        val list = generateExam(
            profile = profile,
            subjectName = subjectName,
            sourceText = lessonContext,
            bitmaps = emptyList(),
            examType = ExamType.MCQ,
            difficulty = ExamDifficulty.MEDIUM,
            count = 1,
            totalGrade = 10,
            lang = lang,
            onRetrying = onRetrying
        )
        return list.first()
    }

    suspend fun generateExam(
        profile: UserPreferences,
        subjectName: String,
        sourceText: String?,
        bitmaps: List<Bitmap>,
        examType: ExamType,
        difficulty: ExamDifficulty,
        count: Int,
        totalGrade: Int,
        lang: AppLanguage,
        onRetrying: () -> Unit = {},
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): List<ExamQuestion> {
        val isEnglishSubject = subjectName.lowercase().let { it.contains("english") || it.contains("إنجليز") || it.contains("انجليز") }
        val tfOptions = if (isEnglishSubject || lang == AppLanguage.EN) {
            "[\"True\", \"False\"]"
        } else {
            "[\"صح\", \"غلط\"]"
        }

        val typeDirective = when (examType) {
            ExamType.MCQ -> "ALL questions must be type MCQ with EXACTLY 4 distinct options."
            ExamType.TRUE_FALSE -> "ALL questions must be type TRUE_FALSE with EXACTLY 2 options: $tfOptions."
            ExamType.STEPS -> "ALL questions must be type STEPS with empty options [] and 2 to 4 clear sub-step prompts in stepPrompts (e.g. 'خطوة ١: اكتب القانون', 'خطوة ٢: عوّض بالقيم', 'خطوة ٣: الناتج النهائي')."
            ExamType.SHORT_ESSAY -> "ALL questions must be type SHORT_ESSAY with empty options []."
            ExamType.MIXED -> "Mix MCQ (4 options), TRUE_FALSE (2 options: $tfOptions), STEPS (stepPrompts with 2-3 steps), and SHORT_ESSAY. Include visual diagrams where helpful (e.g. Geography/Social Studies, Science, Math)."
        }

        val diffDirective = when (difficulty) {
            ExamDifficulty.EASY -> "Difficulty: EASY (direct recall and foundational exam style)."
            ExamDifficulty.MEDIUM -> "Difficulty: MEDIUM (conceptual understanding and standard Egyptian exam style)."
            ExamDifficulty.HARD -> "Difficulty: HARD (analytical synthesis, trick questions, real exam rigor)."
        }

        val diagramSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "diagramType",
                        JSONObject().put("type", "STRING").put(
                            "enum",
                            JSONArray(listOf("NONE", "FLOW_STEPS", "GEOMETRY_TRIANGLE", "GEOMETRY_RECT", "CHART_BAR", "MAP_COMPASS", "LABELED_BOX"))
                        )
                    )
                    .put("title", JSONObject().put("type", "STRING"))
                    .put("labels", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("values", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "NUMBER")))
            )
            .put("required", JSONArray(listOf("diagramType", "title", "labels", "values")))

        val questionItemSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put(
                        "type",
                        JSONObject()
                            .put("type", "STRING")
                            .put("enum", JSONArray(listOf("MCQ", "TRUE_FALSE", "STEPS", "SHORT_ESSAY")))
                    )
                    .put("questionText", JSONObject().put("type", "STRING"))
                    .put("options", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("stepPrompts", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("diagram", diagramSchema)
                    .put("correctAnswer", JSONObject().put("type", "STRING"))
                    .put("explanation", JSONObject().put("type", "STRING"))
            )
            .put("required", JSONArray(listOf("type", "questionText", "options", "stepPrompts", "correctAnswer", "explanation")))

        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put(
                    "questions",
                    JSONObject().put("type", "ARRAY").put("items", questionItemSchema)
                )
            )
            .put("required", JSONArray(listOf("questions")))

        // Split large exams (30..70) into fast reliable batches of 15 so Arabic output NEVER truncates!
        val batchSize = 15
        val batches = mutableListOf<Int>()
        var remaining = count.coerceAtLeast(1)
        while (remaining > 0) {
            val take = min(batchSize, remaining)
            batches.add(take)
            remaining -= take
        }

        val allQuestions = mutableListOf<ExamQuestion>()
        onProgress(0, count)

        for ((batchIdx, batchCount) in batches.withIndex()) {
            val focusSlice = when {
                batches.size == 1 -> ""
                else -> "BATCH ${batchIdx + 1} OF ${batches.size}: Focus on distinct concepts/angles (part ${batchIdx + 1}) so questions do NOT repeat earlier batches."
            }
            val conciseExplanationRule = if (count >= 25) {
                "Keep every `explanation` crisp (1 clear sentence) for speed."
            } else ""

            val prompt = buildString {
                appendLine(studySystemHeader(profile, subjectName, lang))
                appendLine("CRITICAL EXAM RULE: Generate EXACTLY $batchCount authentic exam questions closely matching the student's content and official grade exam style.")
                if (focusSlice.isNotBlank()) appendLine(focusSlice)
                if (conciseExplanationRule.isNotBlank()) appendLine(conciseExplanationRule)
                appendLine("If the source images or text contain diagrams/maps/charts/circuits/shapes (like Social Studies, Science, Geometry), include a compact `diagram` object so the app renders a crisp visual diagram above the question. Otherwise OMIT the `diagram` field completely to stay concise and fast.")
                appendLine("Valid diagramType values: NONE, FLOW_STEPS, GEOMETRY_TRIANGLE, GEOMETRY_RECT, CHART_BAR, MAP_COMPASS, LABELED_BOX.")
                appendLine("For GEOMETRY_TRIANGLE/RECT provide side/angle labels in `labels`. For CHART_BAR provide matching `labels` and numeric `values`. For MAP_COMPASS provide compass/region labels in `labels` (order: North, East, South, West, Center). For FLOW_STEPS/LABELED_BOX provide 2-4 crisp labels.")
                appendLine(typeDirective)
                appendLine(diffDirective)
                appendLine("Total exam grade: $totalGrade points.")
                if (!sourceText.isNullOrBlank()) {
                    appendLine("\nStudy Content:\n$sourceText")
                }
            }

            val raw = callGenerateContent(
                prompt = prompt,
                bitmaps = bitmaps,
                responseSchema = schema,
                thinkingLevel = "minimal",
                maxOutputTokens = 8192,
                timeoutMs = 50_000L,
                onRetrying = onRetrying
            )

            val arr = try {
                JSONObject(raw).optJSONArray("questions") ?: JSONArray()
            } catch (e: Exception) {
                Log.w(TAG, "Batch ${batchIdx + 1} JSON parse failed, attempting salvage", e)
                salvageQuestionObjectsFromRaw(raw)
            }

            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val qType = item.optString("type", "MCQ")
                val optsArr = item.optJSONArray("options") ?: JSONArray()
                val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
                    .let { rawOpts ->
                        when {
                            qType == "TRUE_FALSE" && rawOpts.size != 2 ->
                                if (isEnglishSubject || lang == AppLanguage.EN) listOf("True", "False") else listOf("صح", "غلط")
                            qType == "MCQ" -> rawOpts.take(4)
                            else -> rawOpts
                        }
                    }
                val stepsArr = item.optJSONArray("stepPrompts") ?: JSONArray()
                val steps = (0 until stepsArr.length()).map { stepsArr.getString(it) }.filter { it.isNotBlank() }

                val dObj = item.optJSONObject("diagram")
                val diagram = if (dObj != null && dObj.optString("diagramType", "NONE") != "NONE") {
                    val lArr = dObj.optJSONArray("labels") ?: JSONArray()
                    val vArr = dObj.optJSONArray("values") ?: JSONArray()
                    QuestionDiagram(
                        diagramType = dObj.optString("diagramType", "NONE"),
                        title = dObj.optString("title"),
                        labels = (0 until lArr.length()).map { lArr.getString(it) },
                        values = (0 until vArr.length()).map { vArr.optDouble(it, 0.0) }
                    )
                } else null

                allQuestions.add(
                    ExamQuestion(
                        index = allQuestions.size,
                        type = qType,
                        questionText = item.optString("questionText"),
                        options = opts,
                        stepPrompts = steps,
                        diagram = diagram,
                        correctAnswer = item.optString("correctAnswer"),
                        explanation = item.optString("explanation")
                    )
                )
            }
            onProgress(min(allQuestions.size, count), count)
        }

        val finalQuestions = allQuestions.take(count).mapIndexed { idx, q -> q.copy(index = idx) }
        if (finalQuestions.isEmpty()) throw TruncatedResponseException("No complete questions parsed from response.")
        return finalQuestions
    }

    /**
     * Emergency recovery if an extremely large exam ever cuts off mid-array:
     * extracts every fully closed JSON question object inside `"questions":[...]`.
     */
    private fun salvageQuestionObjectsFromRaw(raw: String): JSONArray {
        val result = JSONArray()
        val startIdx = raw.indexOf('[')
        if (startIdx < 0) return result
        var depth = 0
        var inStr = false
        var escape = false
        var objStart = -1
        for (i in (startIdx + 1) until raw.length) {
            val c = raw[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\' && inStr) {
                escape = true
                continue
            }
            if (c == '"') {
                inStr = !inStr
                continue
            }
            if (inStr) continue
            if (c == '{') {
                if (depth == 0) objStart = i
                depth++
            } else if (c == '}') {
                depth--
                if (depth == 0 && objStart >= 0) {
                    val candidate = raw.substring(objStart, i + 1)
                    try {
                        val obj = JSONObject(candidate)
                        if (obj.has("questionText") && obj.has("correctAnswer")) {
                            result.put(obj)
                        }
                    } catch (_: Exception) {
                    }
                    objStart = -1
                }
            }
        }
        return result
    }

    private fun normalizeAnswerText(raw: String): String {
        val cleaned = raw.trim().lowercase()
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace(Regex("[\\p{Punct}،؟]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return when (cleaned) {
            "صح", "صواب", "صحيح", "true", "t", "yes" -> "__TRUE__"
            "غلط", "خطا", "false", "f", "no" -> "__FALSE__"
            else -> cleaned
        }
    }

    suspend fun gradeExam(
        profile: UserPreferences,
        subjectName: String,
        questions: List<ExamQuestion>,
        studentAnswers: Map<Int, String>,
        totalGrade: Int,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): ExamGradingReport {
        val perQuestionMax = totalGrade.toDouble() / questions.size.coerceAtLeast(1)
        val openQuestions = questions.filter { it.type == "SHORT_ESSAY" || it.type == "STEPS" }

        val aiResultMap = mutableMapOf<Int, GradedAiEntry>()
        var aiOverallNote = ""

        if (openQuestions.isNotEmpty()) {
            val itemSchema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("index", JSONObject().put("type", "INTEGER"))
                        .put("isCorrect", JSONObject().put("type", "BOOLEAN"))
                        .put("earnedRatio", JSONObject().put("type", "NUMBER"))
                        .put("isLenientPass", JSONObject().put("type", "BOOLEAN"))
                        .put("feedback", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray(listOf("index", "isCorrect", "earnedRatio", "isLenientPass", "feedback")))

            val schema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("overallTeacherNote", JSONObject().put("type", "STRING"))
                        .put("items", JSONObject().put("type", "ARRAY").put("items", itemSchema))
                )
                .put("required", JSONArray(listOf("overallTeacherNote", "items")))

            for (chunk in openQuestions.chunked(15)) {
                val payload = JSONArray()
                chunk.forEach { q ->
                    payload.put(
                        JSONObject().apply {
                            put("index", q.index)
                            put("type", q.type)
                            put("question", q.questionText)
                            put("modelAnswer", q.correctAnswer)
                            put("studentAnswer", studentAnswers[q.index].orEmpty().ifBlank { "(No answer)" })
                        }
                    )
                }

                val prompt = buildString {
                    appendLine(studySystemHeader(profile, subjectName, lang))
                    appendLine("Grade like a REAL, warm, human Egyptian teacher reviewing a student's paper.")
                    appendLine("Rules:")
                    appendLine("- If the answer is genuinely right in meaning even if phrased informally/messily, show realistic human leniency (earnedRatio 0.7 to 1.0, isCorrect = true, isLenientPass = true) AND explicitly warn them warmly in feedback: e.g. 'إجابتك صح وبسيطة، هعديهالك المرة دي بس في الامتحان الرسمي الأفضل تكتب الصياغة النموذجية عشان تضمن الدرجة كاملة.'")
                    appendLine("- For STEPS questions, award fair partial credit for each correct step.")
                    appendLine("- For completely wrong or blank answers, earnedRatio = 0.0 and give kind encouraging guidance.")
                    appendLine("- Keep feedback concise (1-2 warm sentences).")
                    appendLine("\nQuestions & Student Answers:\n$payload")
                }

                val raw = callGenerateContent(
                    prompt = prompt,
                    responseSchema = schema,
                    thinkingLevel = "minimal",
                    maxOutputTokens = 4096,
                    onRetrying = onRetrying
                )
                val root = JSONObject(raw)
                if (aiOverallNote.isBlank()) {
                    aiOverallNote = root.optString("overallTeacherNote")
                }
                val itemsArr = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until itemsArr.length()) {
                    val obj = itemsArr.getJSONObject(i)
                    val idx = obj.optInt("index", chunk.getOrNull(i)?.index ?: i)
                    val ratio = obj.optDouble("earnedRatio", if (obj.optBoolean("isCorrect")) 1.0 else 0.0)
                        .coerceIn(0.0, 1.0)
                    val isCorrect = obj.optBoolean("isCorrect", ratio >= 0.65)
                    val lenient = obj.optBoolean("isLenientPass", false)
                    val fb = obj.optString("feedback")
                    aiResultMap[idx] = GradedAiEntry(isCorrect, ratio, fb, lenient)
                }
            }
        }

        val gradedList = questions.map { q ->
            val studentAns = studentAnswers[q.index].orEmpty()
            val aiEntry = aiResultMap[q.index]
            val isCorrect: Boolean
            val ratio: Double
            val fb: String
            val lenient: Boolean
            if (aiEntry != null) {
                isCorrect = aiEntry.isCorrect
                ratio = aiEntry.ratio
                fb = aiEntry.feedback.ifBlank { q.explanation }
                lenient = aiEntry.isLenientPass
            } else {
                val normStudent = normalizeAnswerText(studentAns)
                val normCorrect = normalizeAnswerText(q.correctAnswer)
                val match = normStudent.isNotEmpty() && normStudent == normCorrect
                isCorrect = match
                ratio = if (match) 1.0 else 0.0
                lenient = false
                fb = q.explanation.ifBlank {
                    if (match) {
                        if (lang == AppLanguage.AR) "إجابة ممتازة وصحيحة!" else "Spot on!"
                    } else {
                        if (lang == AppLanguage.AR) "راجع الإجابة النموذجية وأضفها لبنك الأخطاء." else "Review the model answer."
                    }
                }
            }
            GradedQuestionResult(
                index = q.index,
                isCorrect = isCorrect,
                earnedPoints = ((ratio * perQuestionMax) * 10.0).roundToInt() / 10.0,
                maxPoints = (perQuestionMax * 10.0).roundToInt() / 10.0,
                studentAnswer = studentAns,
                correctAnswer = q.correctAnswer,
                teacherFeedback = fb,
                isLenientPass = lenient
            )
        }

        val totalEarned = (gradedList.sumOf { it.earnedPoints } * 10.0).roundToInt() / 10.0
        val pct = if (totalGrade > 0) (totalEarned / totalGrade) * 100.0 else 0.0
        val note = aiOverallNote.ifBlank {
            if (lang == AppLanguage.AR) {
                when {
                    pct >= 85 -> "مستوى ممتاز يا بطل! استمر بنفس التركيز."
                    pct >= 60 -> "أداء جيد جداً، راجع الأسئلة التي أخطأت فيها لتصل للدرجة النهائية."
                    else -> "بداية طيبة، راجع الشرح وبنك الأخطاء وحاول مرة أخرى."
                }
            } else {
                when {
                    pct >= 85 -> "Outstanding work! Keep up this sharp focus."
                    pct >= 60 -> "Solid effort! Review your missed items to reach a perfect score."
                    else -> "Good practice! Review the breakdown and Mistake Bank, then retry."
                }
            }
        }
        return ExamGradingReport(
            totalEarned = totalEarned.coerceAtMost(totalGrade.toDouble()),
            totalMax = totalGrade,
            overallTeacherNote = note,
            results = gradedList
        )
    }

    private data class GradedAiEntry(
        val isCorrect: Boolean,
        val ratio: Double,
        val feedback: String,
        val isLenientPass: Boolean
    )

    suspend fun gradeSingleQuestion(
        profile: UserPreferences,
        subjectName: String,
        question: ExamQuestion,
        studentAnswer: String,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): GradedQuestionResult {
        val report = gradeExam(
            profile = profile,
            subjectName = subjectName,
            questions = listOf(question.copy(index = 0)),
            studentAnswers = mapOf(0 to studentAnswer),
            totalGrade = 10,
            lang = lang,
            onRetrying = onRetrying
        )
        return report.results.first()
    }

    suspend fun generateFlashcards(
        profile: UserPreferences,
        subjectName: String,
        sourceText: String?,
        bitmaps: List<Bitmap>,
        count: Int = 8,
        lang: AppLanguage,
        onRetrying: () -> Unit = {}
    ): List<GeneratedFlashcard> {
        val prompt = buildString {
            appendLine(studySystemHeader(profile, subjectName, lang))
            appendLine("Create $count concise, high-retention study flashcards STRICTLY from the provided content. Each front is a clear prompt/term, and each back is a crisp memorable answer.")
            if (!sourceText.isNullOrBlank()) {
                appendLine("\nContent:\n$sourceText")
            }
        }

        val cardSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("front", JSONObject().put("type", "STRING"))
                    .put("back", JSONObject().put("type", "STRING"))
            )
            .put("required", JSONArray(listOf("front", "back")))

        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put("cards", JSONObject().put("type", "ARRAY").put("items", cardSchema))
            )
            .put("required", JSONArray(listOf("cards")))

        val raw = callGenerateContent(
            prompt = prompt,
            bitmaps = bitmaps,
            responseSchema = schema,
            thinkingLevel = "minimal",
            maxOutputTokens = 4096,
            onRetrying = onRetrying
        )

        val arr = JSONObject(raw).optJSONArray("cards") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            GeneratedFlashcard(
                front = obj.optString("front"),
                back = obj.optString("back")
            )
        }.filter { it.front.isNotBlank() && it.back.isNotBlank() }
    }
}
