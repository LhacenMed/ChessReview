package com.lhacenmed.chessreview.update.support

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// What Chess Review's core modules give its updater, brought here as they are.

/**
 * Whether the device can reach the internet - Chess Review's `NetworkMonitor`, one for the whole app.
 *
 * Online means some network is validated for internet access, not merely connected: a captive-portal
 * Wi-Fi reads as offline until it is signed into. Every network that carries internet is followed on
 * its own, so losing Wi-Fi while mobile data is still validated never reads as going offline.
 */
class NetworkMonitor(context: Context, scope: CoroutineScope) {
    private val connectivityManager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))

    /** Online now, and every change after - followed for as long as the app runs. */
    val isOnline: StateFlow<Boolean> = validatedNetworks()
        .stateIn(scope, SharingStarted.Eagerly, context.isNetworkOnline())

    private fun validatedNetworks(): Flow<Boolean> = callbackFlow {
        val validated = mutableSetOf<Network>()
        connectivityManager.activeNetwork
            ?.takeIf { connectivityManager.getNetworkCapabilities(it).isValidatedInternet() }
            ?.let(validated::add)
        trySend(validated.isNotEmpty())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (capabilities.isValidatedInternet()) validated += network else validated -= network
                trySend(validated.isNotEmpty())
            }

            override fun onLost(network: Network) {
                validated -= network
                trySend(validated.isNotEmpty())
            }
        }
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        connectivityManager.registerNetworkCallback(request, callback)
        awaitClose { runCatching { connectivityManager.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()
}

/** Whether a validated network is up at this moment - for a one-off question asked outside any flow. */
fun Context.isNetworkOnline(): Boolean {
    val connectivityManager = getSystemService(ConnectivityManager::class.java) ?: return false
    return connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork).isValidatedInternet()
}

private fun NetworkCapabilities?.isValidatedInternet(): Boolean =
    this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

/**
 * Whether the app is in the foreground - true while any of its activities is started - starting with
 * where it is now.
 */
fun isAppInForeground(): Flow<Boolean> =
    ProcessLifecycleOwner.get().lifecycle.currentStateFlow
        .map { it.isForeground }
        .distinctUntilChanged()

/** Whether the app is in the foreground at this moment - see [isAppInForeground]. */
val isAppInForegroundNow: Boolean get() = ProcessLifecycleOwner.get().lifecycle.currentState.isForeground

private val Lifecycle.State.isForeground: Boolean get() = isAtLeast(Lifecycle.State.STARTED)

/** The toast still showing - cancelled by the next, so a burst of them replaces itself rather than queueing. */
private var shownToast: Toast? = null

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

/** Shows [message] as a toast, in place of whichever is still showing. Safe to call from any thread. */
fun Context.toast(message: CharSequence) {
    val show = {
        shownToast?.cancel()
        shownToast = Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).apply { show() }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) show() else mainHandler.post(show)
}

/** [toast], with the message read from [messageRes]. */
fun Context.toast(@StringRes messageRes: Int) = toast(getText(messageRes))

/** How a determinate progress indicator moves to a new [progress]: on Material's own spring, never jumping to it. */
@Composable
fun animateProgressAsState(progress: Float): State<Float> =
    animateFloatAsState(progress.coerceIn(0f, 1f), ProgressIndicatorDefaults.ProgressAnimationSpec, label = "progress")
