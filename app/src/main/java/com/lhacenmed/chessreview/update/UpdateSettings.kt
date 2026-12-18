package com.lhacenmed.chessreview.update

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/**
 * One stored setting, as the rest of the app sees it - Sona's `Setting`: [value] read from memory, so a screen
 * starts from what the user chose, and [flow] following it from then on.
 */
class Setting<T> internal constructor(private val state: MutableStateFlow<T>) {
    val value: T get() = state.value
    val flow: Flow<T> = state

    internal fun set(value: T) {
        state.value = value
    }
}

/** The setting as a screen holds it, starting from [Setting.value]. */
fun <T> Setting<T>.stateIn(scope: CoroutineScope): StateFlow<T> =
    flow.stateIn(scope, SharingStarted.WhileSubscribed(5_000), value)

/**
 * How the app looks for updates - Sona's `UpdateSettings`, with its keys and defaults, kept in the app's
 * own preferences rather than a DataStore: Chess Review keeps every setting that way.
 */
class UpdateSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("update_settings", Context.MODE_PRIVATE)

    private fun <T> setting(read: () -> T) = Setting(MutableStateFlow(read()))

    // "BETA" is what the Artifact channel was stored as before it was renamed.
    val channel: Setting<UpdateChannel> = setting {
        when (val name = prefs.getString(CHANNEL, null)) {
            "BETA" -> UpdateChannel.ARTIFACT
            else -> UpdateChannel.entries.firstOrNull { it.name == name } ?: UpdateChannel.Default
        }
    }

    suspend fun setChannel(channel: UpdateChannel) {
        prefs.edit { putString(CHANNEL, channel.name) }
        this.channel.set(channel)
    }

    /**
     * Whether the app updates itself: a newer version is downloaded in the background and installed once the app
     * is off the screen and nothing is downloading or reviewing, with nothing shown of either.
     */
    val autoUpdate: Setting<Boolean> = setting { prefs.getBoolean(AUTO_UPDATE, true) }

    suspend fun setAutoUpdate(enabled: Boolean) {
        prefs.edit { putBoolean(AUTO_UPDATE, enabled) }
        autoUpdate.set(enabled)
    }

    /** Whether an update is downloaded by itself on mobile data too, rather than waiting for Wi-Fi. */
    val usesMobileData: Setting<Boolean> = setting { prefs.getBoolean(USES_MOBILE_DATA, false) }

    suspend fun setUsesMobileData(uses: Boolean) {
        prefs.edit { putBoolean(USES_MOBILE_DATA, uses) }
        usesMobileData.set(uses)
    }

    /** Whether the app posts a notification when it finds an update it does not install by itself. */
    val notifications: Setting<Boolean> = setting { prefs.getBoolean(NOTIFICATIONS, false) }

    suspend fun setNotifications(enabled: Boolean) {
        prefs.edit { putBoolean(NOTIFICATIONS, enabled) }
        notifications.set(enabled)
    }

    /**
     * Whether a newer version found as the app opens is shown at once, in its sheet - Khatmah's `autoPrompt`.
     * It governs that sheet and nothing else: updates are still looked for, and checking on the Updates
     * page still shows what it finds. On by default: it is how an update the app could not install by itself -
     * Android or Play Protect asking for the user - still reaches them.
     */
    val autoPrompt: Setting<Boolean> = setting { prefs.getBoolean(AUTO_PROMPT, true) }

    suspend fun setAutoPrompt(enabled: Boolean) {
        prefs.edit { putBoolean(AUTO_PROMPT, enabled) }
        autoPrompt.set(enabled)
    }

    private companion object {
        const val CHANNEL = "channel"
        const val NOTIFICATIONS = "notifications"
        const val AUTO_PROMPT = "auto_prompt"
        const val AUTO_UPDATE = "auto_update"
        const val USES_MOBILE_DATA = "uses_mobile_data"
    }
}
