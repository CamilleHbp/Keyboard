package helium314.keyboard.settings.preferences

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import helium314.keyboard.latin.R
import helium314.keyboard.latin.gesture.GlidePack
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

internal data class DownloadState(val busy: Boolean = false, val message: Int? = null)

internal object PackDownload {
    val state = MutableStateFlow(DownloadState())
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Synchronized fun start(context: Context) {
        if (state.value.busy) return
        state.value = DownloadState(true, R.string.google_glide_checking)
        worker.launch {
            try {
                GlidePack.update(context) { state.value = DownloadState(true, it) }
                state.value = DownloadState()
            } catch (e: Exception) {
                android.util.Log.w("GlideUpdate", "Pack update failed", e)
                state.value = DownloadState(message = R.string.google_glide_error)
            }
        }
    }
}

@Composable
internal fun GoogleGlidePreference(setting: Setting) {
    val context = LocalContext.current.applicationContext
    val download by PackDownload.state.collectAsState()
    val installed = GlidePack.current(context)
    val status = when {
        download.busy -> stringResource(requireNotNull(download.message))
        download.message != null -> stringResource(requireNotNull(download.message))
        installed == null -> stringResource(R.string.google_glide_get)
        else -> stringResource(R.string.google_glide_check)
    }
    val version = installed?.let { stringResource(R.string.google_glide_version, it.version) }
    Preference(setting.title, description = listOfNotNull(version, status).joinToString("\n"), onClick = {
        if (!download.busy) {
            if (installed == null) PackDownload.start(context)
            else SettingsDestination.navigateTo(SettingsDestination.About)
        }
    })
}
