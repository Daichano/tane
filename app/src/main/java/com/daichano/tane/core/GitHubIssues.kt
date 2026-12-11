package com.daichano.tane.core

import com.daichano.tane.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** GitHub の Issue を作る。クラッシュ報告に使う。 */
object GitHubIssues {
    private const val TAG = "GitHubIssues"

    /** 成功したら Issue の URL、失敗したらエラーメッセージを返す。 */
    suspend fun create(token: String, title: String, body: String, labels: List<String>): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/issues")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val payload = JSONObject()
                    .put("title", title)
                    .put("body", body.take(60_000))
                    .put("labels", JSONArray(labels))
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
                if (code !in 200..299) error("HTTP $code: ${text.take(300)}")
                JSONObject(text).optString("html_url")
            }.onFailure { AppLog.e(TAG, "issue creation failed", it) }
        }
}
