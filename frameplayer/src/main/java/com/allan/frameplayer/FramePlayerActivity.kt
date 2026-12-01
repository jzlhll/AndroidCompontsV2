package com.allan.frameplayer

import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.fragment.app.activityViewModels
import com.au.module_androiduiex.ui.ComposeViewFragment
import com.au.module_androidui.ui.clearToHome
import com.au.module_androidui.ui.AbsNav2Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
class FramePlayerActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    private val model by viewModels<VideoSourceViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receiveVideo(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                model.videoFlow.collect { state ->
                    val target = when (state) {
                        StatusState.Uninitialized -> R.id.videoHome
                        is StatusState.Success -> R.id.videoPlayer
                        else -> R.id.videoImport
                    }
                    if (navController.currentDestination?.id != target) {
                        navController.clearToHome()
                        if (target != R.id.videoHome) navController.navigate(target)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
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

class VideoHomeFragment : ComposeViewFragment() {
    private val model by activityViewModels<VideoSourceViewModel>()

    @Composable
    override fun ScreenContent() {
        val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            if (uri != null) model.openPickedVideo(uri)
        }
        PlayerTheme { HomeScreen { picker.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly)) } }
    }
}

class VideoImportFragment : ComposeViewFragment() {
    private val model by activityViewModels<VideoSourceViewModel>()

    @Composable
    override fun ScreenContent() {
        val state by model.videoFlow.collectAsStateWithLifecycle()
        BackHandler(onBack = model::close)
        PlayerTheme { ImportScreen(state.isLoading, model::close) }
    }
}

class VideoPlayerFragment : ComposeViewFragment() {
    private val model by activityViewModels<VideoSourceViewModel>()

    @Composable
    override fun ScreenContent() {
        val state by model.videoFlow.collectAsStateWithLifecycle()
        val videos = (state as? StatusState.Success<List<Uri>>)?.data ?: return
        BackHandler(onBack = model::close)
        val activity = requireActivity()
        DisposableEffect(activity) {
            activity.myHideSystemUI()
            onDispose { activity.myShowSystemUI() }
        }
        PlayerTheme { key(videos) { FramePlayerScreen(videos, model::close) } }
    }
}

@Composable
private fun PlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(), content = content)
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
