package com.freetushkan.revocal

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import com.freetushkan.revocal.audio.AiVocalRemover
import com.freetushkan.revocal.data.AccentPalette
import com.freetushkan.revocal.data.AppLanguage
import com.freetushkan.revocal.data.LocaleContext
import com.freetushkan.revocal.data.FileHistory
import com.freetushkan.revocal.data.Track
import com.freetushkan.revocal.data.TrackSortOrder
import com.freetushkan.revocal.ui.LibraryScreen
import com.freetushkan.revocal.ui.PlayerScreen
import com.freetushkan.revocal.ui.theme.ReVocalTheme
import com.freetushkan.revocal.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@UnstableApi
class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleContext.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ReVocalApp()
        }
    }
}

@UnstableApi
@Composable
private fun ReVocalApp() {
    val context = LocalContext.current
    val history = remember { FileHistory(context) }
    val preferences = remember {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    var language by remember {
        mutableStateOf(AppLanguage.fromPreference(preferences.getString("language", null)))
    }
    var accentPalette by remember {
        mutableStateOf(AccentPalette.fromPreference(preferences.getString("accent", null)))
    }
    var historySortOrder by remember { mutableStateOf(history.currentSortOrder()) }
    var tracks by remember { mutableStateOf(history.all(historySortOrder)) }
    val scope = rememberCoroutineScope()
    var activeTrack by remember { mutableStateOf<Track?>(null) }

    fun changeLanguage(value: AppLanguage) {
        if (value == language) return
        preferences.edit().putString("language", value.preferenceValue).apply()
        language = value
        context.findActivity()?.recreate()
    }

    fun changeAccent(value: AccentPalette) {
        preferences.edit().putString("accent", value.preferenceValue).apply()
        accentPalette = value
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val name = queryDisplayName(context, uri)
            val addedAt = System.currentTimeMillis()
            val track = Track(
                uri = uri.toString(),
                name = name ?: context.getString(R.string.audio_file),
                addedAt = addedAt,
                lastOpenedAt = addedAt,
            )
            history.add(track)
            tracks = history.all(historySortOrder)

            // Skip the intermediate result screen and go straight to playback.
            activeTrack = track
        }
    }

    ReVocalTheme(accentPalette) {
        if (activeTrack != null) {
            PlayerScreen(
            language = language,
            title = activeTrack!!.name,
            uri = activeTrack!!.uri,
            onBack = { activeTrack = null },
        )
        } else {
            LibraryScreen(
                language = language,
                onLanguageChange = ::changeLanguage,
                accentPalette = accentPalette,
                onAccentChange = ::changeAccent,
                history = tracks,
                historySortOrder = historySortOrder,
                onHistorySortOrderChange = { order ->
                    history.setSortOrder(order)
                    historySortOrder = order
                    tracks = history.all(order)
                },
                onPickFile = { openDocument.launch(arrayOf("audio/*")) },
                onOpenTrack = { track ->
                    val openedAt = System.currentTimeMillis()
                    history.markOpened(track.uri, openedAt)
                    tracks = history.all(historySortOrder)
                    activeTrack = track.copy(lastOpenedAt = openedAt)
                },
                onDeleteFromHistory = { uri ->
                    history.remove(uri)
                    tracks = history.all(historySortOrder)
                    context.getSharedPreferences("ai_profile_selection", Context.MODE_PRIVATE)
                        .edit().remove("last-profile:$uri").apply()
                    scope.launch(Dispatchers.IO) {
                        AiVocalRemover.deleteCachedOutput(context, Uri.parse(uri))
                    }
                },
            )
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
}.getOrNull()


private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
