package app.homeplay.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Keeps an eye on both servers while the app is open and explains, in plain words,
 * what's wrong when one can't be used: offline, Tailscale off, server down or a bad login.
 */
object ServerStatus {
    data class Issue(val title: String, val detail: String)

    var issue by mutableStateOf<Issue?>(null)
        internal set

    private var loop: Job? = null
    private var callback: ConnectivityManager.NetworkCallback? = null

    private val quick by lazy { Net.client.newBuilder().callTimeout(8, TimeUnit.SECONDS).build() }

    /** Starts watching while the app is on screen. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        if (loop?.isActive == true) return
        loop = AppScope.launch {
            while (true) {
                check(app)
                delay(90_000)
            }
        }
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = checkSoon(app)
            override fun onLost(network: Network) = checkSoon(app)
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { callback = cb }
    }

    fun stop(ctx: Context) {
        loop?.cancel()
        loop = null
        callback?.let { runCatching { ctx.applicationContext.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        callback = null
    }

    fun checkSoon(ctx: Context) {
        val app = ctx.applicationContext
        AppScope.launch {
            delay(1_500)
            check(app)
        }
    }

    private enum class Result { OK, UNREACHABLE, LOGIN }

    suspend fun check(ctx: Context) = withContext(Dispatchers.IO) {
        if (!Prefs.absConfigured && !Prefs.ndConfigured) { issue = null; return@withContext }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            issue = Issue("You're offline", "Downloaded books, episodes and kept music still play.")
            return@withContext
        }
        val vpnOn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)

        val nd = if (Prefs.ndConfigured) navidrome() else Result.OK
        val abs = if (Prefs.absConfigured) audiobookshelf() else Result.OK

        val unreachable = listOfNotNull(
            "Navidrome".takeIf { nd == Result.UNREACHABLE },
            "Audiobookshelf".takeIf { abs == Result.UNREACHABLE },
        )
        val login = listOfNotNull(
            "Navidrome".takeIf { nd == Result.LOGIN },
            "Audiobookshelf".takeIf { abs == Result.LOGIN },
        )
        issue = when {
            unreachable.size == 2 && !vpnOn ->
                Issue("Can't reach your NAS", "Tailscale looks to be off. Open the Tailscale app and switch it on.")
            unreachable.size == 2 ->
                Issue("Can't reach your NAS", "Check the NAS is switched on and connected to Tailscale.")
            unreachable.isNotEmpty() ->
                Issue(
                    "Can't reach ${unreachable[0]}",
                    if (!vpnOn) "Tailscale looks to be off. Open the Tailscale app and switch it on."
                    else "Its Docker container may be stopped, or the address in Settings may be wrong.",
                )
            login.isNotEmpty() ->
                Issue("${login.joinToString(" and ")} login failed", "Check your username and password in Settings. Tap here to open it.")
            else -> null
        }
    }

    private fun navidrome(): Result = try {
        Navidrome.pingBlocking(quick)
        Result.OK
    } catch (e: IOException) {
        if (e.message?.startsWith("Wrong username") == true) Result.LOGIN else Result.UNREACHABLE
    } catch (e: Exception) {
        Result.UNREACHABLE
    }

    private fun audiobookshelf(): Result {
        try {
            quick.newCall(Request.Builder().url("${Prefs.absUrl}/ping").build()).execute().use { r ->
                if (!r.isSuccessful) return Result.UNREACHABLE
            }
        } catch (e: Exception) {
            return Result.UNREACHABLE
        }
        return try {
            if (Prefs.absToken.isEmpty()) Abs.loginBlocking()
            quick.newCall(Request.Builder().url("${Prefs.absUrl}/api/me").build()).execute().use { r ->
                if (r.code == 401) Result.LOGIN else Result.OK
            }
        } catch (e: IOException) {
            if (e.message?.contains("password") == true || e.message?.contains("Login failed") == true) Result.LOGIN else Result.UNREACHABLE
        }
    }
}
