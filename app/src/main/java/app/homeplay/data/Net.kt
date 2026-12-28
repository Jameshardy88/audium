package app.homeplay.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Background work that should finish even if the screen that started it goes away. */
val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

object Net {
    /** One shared HTTP client. Adds the Audiobookshelf login to requests that go to that server. */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val token = Prefs.absToken
                if (token.isNotEmpty() && Abs.isAbsUrl(req.url) && req.header("Authorization") == null) {
                    chain.proceed(req.newBuilder().header("Authorization", "Bearer $token").build())
                } else {
                    chain.proceed(req)
                }
            }
            .authenticator { _, response ->
                // Login expired: sign in again once and retry.
                val req = response.request
                if (!Abs.isAbsUrl(req.url) || req.url.encodedPath.endsWith("/login")) return@authenticator null
                if (response.priorResponse != null) return@authenticator null
                val fresh = runCatching { Abs.loginBlocking() }.getOrNull() ?: return@authenticator null
                req.newBuilder().header("Authorization", "Bearer $fresh").build()
            }
            .build()
    }
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)
fun JSONObject.num(key: String): Double =
    if (isNull(key)) 0.0 else optDouble(key, 0.0).let { if (it.isNaN()) 0.0 else it }
