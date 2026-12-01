package com.allan.frameplayer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.au.module_android.simpleflow.StatusState
import com.au.module_android.utils.myHideSystemUI
import com.au.module_android.utils.myShowSystemUI
import java.io.File

/** 选片、分享导入和逐帧播放共用的 Compose 入口。 */
class FramePlayerActivity : ComponentActivity() {
    private val model by viewModels<VideoSourceViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receiveVideo(intent)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                val state by model.videoFlow.collectAsStateWithLifecycle()
                val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
                    if (uri != null) model.openPickedVideo(uri)
                }
                BackHandler(enabled = state !is StatusState.Uninitialized, onBack = model::close)
                when (val source = state) {
                    StatusState.Uninitialized -> HomeScreen { picker.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly)) }
                    StatusState.Loading, is StatusState.Error -> ImportScreen(source.isLoading, model::close)
                    is StatusState.Success -> key(source.data) {
                        DisposableEffect(Unit) {
                            myHideSystemUI()
                            onDispose { myShowSystemUI() }
                        }
                        FramePlayerScreen(source.data, model::close)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveVideo(intent)
    }

    private fun receiveVideo(intent: Intent) {
        val videos = linkedSetOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: IntentCompat.getSerializableExtra(intent, Intent.EXTRA_STREAM, File::class.java)?.let(Uri::fromFile)
                    ?: intent.getStringExtra(Intent.EXTRA_STREAM)?.let { location ->
                        if (location.startsWith('/')) Uri.fromFile(File(location)) else Uri.parse(location)
                    }
                stream?.let(videos::add)
            }
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(videos::addAll)
            Intent.ACTION_VIEW -> Unit
            else -> return
        }
        intent.data?.let(videos::add)
        intent.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) clip.getItemAt(index).uri?.let(videos::add)
        }
        model.importVideos(videos)
    }
}

@Composable
private fun HomeScreen(onPick: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.home_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Button(onClick = onPick) { Text(stringResource(R.string.choose_video)) }
        }
    }
}

@Composable
private fun ImportScreen(loading: Boolean, onClose: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (loading) CircularProgressIndicator()
            Text(stringResource(if (loading) R.string.importing_video else R.string.import_error))
            TextButton(onClick = onClose) { Text(stringResource(R.string.preview_close)) }
        }
    }
}
