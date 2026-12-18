package com.example.data.api

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import okhttp3.ResponseBody
import retrofit2.Response
import java.io.IOException
import java.util.Locale

data class NetworkDiagnosticEntry(
    val timestampMs: Long,
    val tag: String,
    val stage: String,
    val url: String,
    val httpStatus: Int?,
    val contentType: String?,
    val bodySizeBytes: Int?,
    val bodyPreview: String?,
    val message: String
)

object NetworkDiagnosticLogger {
    private const val MAX_ENTRIES = 50
    private val entries = ArrayDeque<NetworkDiagnosticEntry>()

    @Synchronized
    fun recentEntries(): List<NetworkDiagnosticEntry> = entries.toList()

    @Synchronized
    fun clearForTesting() {
        entries.clear()
    }

    fun sanitizeUrl(rawUrl: String): String {
        return rawUrl.replace(Regex("(?i)(api_?key|token|secret|password|email)=([^&]+)"), "$1=***")
    }

    fun sanitizePreview(rawBody: String?, maxChars: Int = 280): String {
        if (rawBody.isNullOrBlank()) return "<empty>"
        return rawBody
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(maxChars)
    }

    fun logInfo(
        tag: String,
        stage: String,
        url: String,
        httpStatus: Int? = null,
        contentType: String? = null,
        bodySizeBytes: Int? = null,
        bodyPreview: String? = null,
        message: String
    ) {
        val safeUrl = sanitizeUrl(url)
        record(tag, stage, safeUrl, httpStatus, contentType, bodySizeBytes, bodyPreview, message)
        val formatted = buildLogLine(stage, safeUrl, httpStatus, contentType, bodySizeBytes, bodyPreview, message)
        runCatching { Log.i(tag, formatted) }
    }

    fun logWarning(
        tag: String,
        stage: String,
        url: String,
        httpStatus: Int? = null,
        contentType: String? = null,
        bodySizeBytes: Int? = null,
        bodyPreview: String? = null,
        message: String,
        throwable: Throwable? = null
    ) {
        val safeUrl = sanitizeUrl(url)
        record(tag, stage, safeUrl, httpStatus, contentType, bodySizeBytes, bodyPreview, message)
        val detail = if (throwable?.message?.isNotBlank() == true && !message.contains(throwable.message!!)) {
            "$message (${throwable.javaClass.simpleName}: ${throwable.message})"
        } else {
            message
        }
        val formatted = buildLogLine(stage, safeUrl, httpStatus, contentType, bodySizeBytes, bodyPreview, detail)
        runCatching { Log.w(tag, formatted) }
    }

    fun logError(
        tag: String,
        stage: String,
        url: String,
        httpStatus: Int? = null,
        contentType: String? = null,
        bodySizeBytes: Int? = null,
        bodyPreview: String? = null,
        message: String,
        throwable: Throwable? = null
    ) {
        val safeUrl = sanitizeUrl(url)
        record(tag, stage, safeUrl, httpStatus, contentType, bodySizeBytes, bodyPreview, message)
        val formatted = buildLogLine(stage, safeUrl, httpStatus, contentType, bodySizeBytes, bodyPreview, message)
        runCatching {
            if (BuildConfig.DEBUG && throwable != null) {
                Log.e(tag, formatted, throwable)
            } else {
                Log.w(tag, formatted)
            }
        }
    }

    private fun buildLogLine(
        stage: String,
        url: String,
        httpStatus: Int?,
        contentType: String?,
        bodySizeBytes: Int?,
        bodyPreview: String?,
        message: String
    ): String = buildString {
        append("stage=").append(stage)
        append(" | url=").append(url)
        if (httpStatus != null) append(" | status=").append(httpStatus)
        if (!contentType.isNullOrBlank()) append(" | contentType=").append(contentType)
        if (bodySizeBytes != null) append(" | sizeBytes=").append(bodySizeBytes)
        append(" | msg=").append(message)
        if (!bodyPreview.isNullOrBlank()) append(" | bodyStart=").append(bodyPreview)
    }

    @Synchronized
    private fun record(
        tag: String,
        stage: String,
        url: String,
        httpStatus: Int?,
        contentType: String?,
        bodySizeBytes: Int?,
        bodyPreview: String?,
        message: String
    ) {
        if (entries.size >= MAX_ENTRIES) {
            entries.removeFirst()
        }
        entries.addLast(
            NetworkDiagnosticEntry(
                timestampMs = System.currentTimeMillis(),
                tag = tag,
                stage = stage,
                url = url,
                httpStatus = httpStatus,
                contentType = contentType,
                bodySizeBytes = bodySizeBytes,
                bodyPreview = bodyPreview,
                message = message
            )
        )
    }
}

class ApiHttpStatusException(
    val url: String,
    val statusCode: Int,
    val contentType: String?,
    val bodyPreview: String
) : IOException("HTTP $statusCode ($contentType) from $url: $bodyPreview")

class NonJsonResponseException(
    val url: String,
    val statusCode: Int,
    val contentType: String?,
    val bodyPreview: String,
    reason: String
) : IOException("$reason [status=$statusCode, contentType=$contentType] from $url: $bodyPreview")

class StrictJsonParseException(
    val url: String,
    val stage: String,
    val contentType: String?,
    val bodyPreview: String,
    cause: Throwable
) : IOException("Strict JSON parse failed at stage '$stage' [contentType=$contentType] from $url: ${cause.message}", cause)

object StrictJsonResponseValidator {

    fun <T> parseStrictResponse(
        tag: String,
        requestUrlHint: String,
        response: Response<ResponseBody>,
        allowedStartChars: Set<Char> = setOf('{', '['),
        logFailuresAsWarnings: Boolean = true,
        parser: (String) -> T?
    ): T {
        fun reportFailure(
            stage: String,
            url: String,
            httpStatus: Int? = null,
            contentType: String? = null,
            bodySizeBytes: Int? = null,
            bodyPreview: String? = null,
            message: String,
            throwable: Throwable? = null
        ) {
            if (logFailuresAsWarnings) {
                NetworkDiagnosticLogger.logWarning(
                    tag = tag,
                    stage = stage,
                    url = url,
                    httpStatus = httpStatus,
                    contentType = contentType,
                    bodySizeBytes = bodySizeBytes,
                    bodyPreview = bodyPreview,
                    message = message,
                    throwable = throwable
                )
            } else {
                NetworkDiagnosticLogger.logError(
                    tag = tag,
                    stage = stage,
                    url = url,
                    httpStatus = httpStatus,
                    contentType = contentType,
                    bodySizeBytes = bodySizeBytes,
                    bodyPreview = bodyPreview,
                    message = message,
                    throwable = throwable
                )
            }
        }

        val url = NetworkDiagnosticLogger.sanitizeUrl(
            response.raw().request.url.toString().ifBlank { requestUrlHint }
        )
        val status = response.code()
        val rawContentType = response.headers()["Content-Type"]
            ?: response.body()?.contentType()?.toString()
            ?: response.errorBody()?.contentType()?.toString()

        if (!response.isSuccessful) {
            val errText = try {
                response.errorBody()?.use { it.string() }.orEmpty()
            } catch (_: Exception) {
                ""
            }
            val sizeBytes = errText.toByteArray(Charsets.UTF_8).size
            val preview = NetworkDiagnosticLogger.sanitizePreview(errText)
            val ex = ApiHttpStatusException(url, status, rawContentType, preview)
            reportFailure(
                stage = "http_status",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Unsuccessful HTTP status $status",
                throwable = ex
            )
            throw ex
        }

        val rawBody = try {
            response.body()?.use { it.string() }.orEmpty()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            reportFailure(
                stage = "body_read",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                message = "Failed reading response body: ${e.message}",
                throwable = e
            )
            throw IOException("Failed reading response body from $url: ${e.message}", e)
        }

        val sizeBytes = rawBody.toByteArray(Charsets.UTF_8).size
        val preview = NetworkDiagnosticLogger.sanitizePreview(rawBody)

        if (rawBody.isBlank()) {
            val ex = NonJsonResponseException(url, status, rawContentType, preview, "Empty response body")
            reportFailure(
                stage = "body_read",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Empty response body",
                throwable = ex
            )
            throw ex
        }

        val ctLower = rawContentType?.lowercase(Locale.US).orEmpty()
        val isExplicitHtmlOrXmlContentType = ctLower.contains("text/html") ||
            ctLower.contains("application/xhtml") ||
            ctLower.contains("text/xml") ||
            ctLower.contains("application/xml")

        if (isExplicitHtmlOrXmlContentType) {
            val ex = NonJsonResponseException(
                url = url,
                statusCode = status,
                contentType = rawContentType,
                bodyPreview = preview,
                reason = "Server returned HTML/XML instead of JSON"
            )
            reportFailure(
                stage = "content_type",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Rejected non-JSON Content-Type: $rawContentType",
                throwable = ex
            )
            throw ex
        }

        val trimmed = rawBody.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        val firstChar = trimmed.firstOrNull()
        if (firstChar == '<') {
            val ex = NonJsonResponseException(
                url = url,
                statusCode = status,
                contentType = rawContentType,
                bodyPreview = preview,
                reason = "Response body starts with HTML/XML markup instead of JSON"
            )
            reportFailure(
                stage = "body_prefix_validation",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Response starts with '<' (HTML/XML)",
                throwable = ex
            )
            throw ex
        }

        if (firstChar == null || firstChar !in allowedStartChars) {
            val ex = NonJsonResponseException(
                url = url,
                statusCode = status,
                contentType = rawContentType,
                bodyPreview = preview,
                reason = "Response body is not valid JSON (starts with '${firstChar ?: "EOF"}')"
            )
            reportFailure(
                stage = "body_prefix_validation",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Unexpected first character '${firstChar ?: "EOF"}'",
                throwable = ex
            )
            throw ex
        }

        if (ctLower.isNotBlank() &&
            !ctLower.contains("json") &&
            !ctLower.contains("javascript") &&
            !ctLower.contains("text/plain")
        ) {
            val ex = NonJsonResponseException(
                url = url,
                statusCode = status,
                contentType = rawContentType,
                bodyPreview = preview,
                reason = "Unsupported Content-Type '$rawContentType' for JSON response"
            )
            reportFailure(
                stage = "content_type",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Unexpected Content-Type '$rawContentType'",
                throwable = ex
            )
            throw ex
        }

        NetworkDiagnosticLogger.logInfo(
            tag = tag,
            stage = "response_received",
            url = url,
            httpStatus = status,
            contentType = rawContentType,
            bodySizeBytes = sizeBytes,
            bodyPreview = preview.take(160),
            message = "Valid JSON envelope received"
        )

        val parsed = try {
            parser(trimmed)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val wrapped = StrictJsonParseException(
                url = url,
                stage = "json_deserialization",
                contentType = rawContentType,
                bodyPreview = preview,
                cause = e
            )
            reportFailure(
                stage = "json_deserialization",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Strict Moshi deserialization failed: ${e.message}",
                throwable = wrapped
            )
            throw wrapped
        }

        if (parsed == null) {
            val ex = StrictJsonParseException(
                url = url,
                stage = "json_deserialization",
                contentType = rawContentType,
                bodyPreview = preview,
                cause = IllegalStateException("Moshi returned null")
            )
            reportFailure(
                stage = "json_deserialization",
                url = url,
                httpStatus = status,
                contentType = rawContentType,
                bodySizeBytes = sizeBytes,
                bodyPreview = preview,
                message = "Moshi returned null object",
                throwable = ex
            )
            throw ex
        }

        return parsed
    }
}
