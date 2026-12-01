package childmonitor.ui

import com.au.module_androidui.ui.clearToHome
import com.au.module_androidui.ui.clearTo
import com.au.module_androidui.ui.AbsNav2Activity
import com.au.module_androiduiex.ui.ComposeViewFragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.NavController
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import childmonitor.android.R
import childmonitor.data.repository.MonitorRepository
import childmonitor.model.SaveState
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import childmonitor.android.BuildConfig
import childmonitor.app.MonitorApplication
import childmonitor.model.RunState
import kotlinx.serialization.Serializable
import kotlinx.coroutines.launch

@Serializable data object HomeKey : MonitorPage
@Serializable data object CapabilityProbeKey : MonitorPage
@Serializable data object StatisticsKey : MonitorPage
@Serializable data object StorageKey : MonitorPage
@Serializable data class AvatarKey(val fromSettings: Boolean) : MonitorPage
@Serializable data class AlbumKey(val cleanup: Boolean = false, val sourceResult: String? = null, val protectedId: String? = null) : MonitorPage
@Serializable data class ResultKey(val sessionId: String, val celebrate: Boolean = false) : MonitorPage
@Serializable data class PlaybackKey(val sessionId: String) : MonitorPage

/** 唯一页面宿主，Fragment 持有页面状态；失效记录从所有返回路径移除。 */
class MainActivity : AbsNav2Activity(R.layout.activity_nav_host, R.id.pageNavHost) {
    override fun onStop() {
        (application as MonitorApplication).parentAccess.lock()
        super.onStop()
    }
}

class MonitorPageFragment : ComposeViewFragment() {
    @Composable
    override fun ScreenContent() {
        val app = requireActivity().application as MonitorApplication
        MonitorTheme { MonitorNavigation(app, arguments.pageRoute(), findNavController()) }
    }
}

@Composable
private fun MonitorNavigation(app: MonitorApplication, page: MonitorPage, controller: NavController) {
    val snapshot by app.runtime.snapshotFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val exportState by app.videoExporter.stateFlow.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingExportPath by rememberSaveable { mutableStateOf<String?>(null) }
    // 选择器注册在授权页面之外；授权撤销不丢失用户已发起的保存结果。
    val document = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val path = pendingExportPath
        pendingExportPath = null
        if (uri != null && path != null) app.videoExporter.export(path, uri)
    }
    LaunchedEffect(exportState.message) {
        exportState.message?.let { snackbar.showSnackbar(app.getString(it)) }
    }
    fun export(result: MonitorRepository.Result) {
        if (pendingExportPath != null || exportState.busy || !app.parentAccess.isAuthorized()) return
        val media = result.media ?: return
        if (media.saveState != SaveState.Saved.name) return
        pendingExportPath = media.relativePath
        try { document.launch("monitor-${result.session.localDate}-${result.session.id.take(8)}.mp4") }
        catch (_: Exception) {
            pendingExportPath = null
            scope.launch { snackbar.showSnackbar(app.getString(R.string.export_failed)) }
        }
    }
    fun go(key: MonitorPage) {
        if (!snapshot.captureReleased || snapshot.runState !in listOf(RunState.Idle, RunState.Stopped)) return
        if (controller.currentBackStackEntry?.arguments.pageRoute() != page) return
        if (key == HomeKey) {
            controller.clearToHome()
            return
        }
        val existing = runCatching { controller.getBackStackEntry(key.destinationId) }.getOrNull()
        val previous = existing?.arguments.pageRoute()
        if (existing != null && (previous == key ||
                previous is ResultKey && key is ResultKey && previous.sessionId == key.sessionId)) {
            controller.clearTo(key.destinationId)
        } else {
            controller.openPage(key)
        }
    }
    fun back() {
        if (controller.currentBackStackEntry?.arguments.pageRoute() == page) controller.popBackStack()
    }
    fun deleted(ids: Set<String>) {
        if (ids.isEmpty() || controller.currentBackStackEntry?.arguments.pageRoute() != page) return
        // 删除记录后重建有效的相册路径，返回时不会重新打开失效的详情。
        controller.clearToHome()
        controller.openPage(if (page is AlbumKey && page.sourceResult !in ids) page else AlbumKey())
    }
    LaunchedEffect(snapshot.runState, snapshot.ready) {
        if (snapshot.ready && snapshot.runState !in listOf(RunState.Idle, RunState.Stopped) && page != HomeKey) {
            controller.clearToHome()
        }
    }
    Box(Modifier.fillMaxSize()) {
        ParentProtected(app, protected = page != HomeKey, onCancel = { go(HomeKey) }) {
            when (val key = page) {
                is HomeKey -> {
                    val model = viewModel { MonitorViewModel(app.runtime) }
                    MonitorRoute(model, app, onOpenProbe = { if (BuildConfig.DEBUG) go(CapabilityProbeKey) },
                        onAlbum = { go(AlbumKey()) }, onAvatar = { go(AvatarKey(false)) }, onResult = { id, celebrate -> go(ResultKey(id, celebrate)) }, onCleanup = { go(AlbumKey(cleanup = true)) })
                }
                is StatisticsKey -> {
                    val model = viewModel { RecordViewModel(app.runtime) }
                    StatisticsScreen(model, { back() })
                }
                is StorageKey -> {
                    val model = viewModel { RecordViewModel(app.runtime) }
                    StorageScreen(model, { go(AlbumKey(cleanup = true)) }, { back() })
                }
                is AvatarKey -> {
                    val model = viewModel { MonitorViewModel(app.runtime) }
                    AvatarScreen(model, { back() })
                }
                is AlbumKey -> {
                    val model = viewModel { RecordViewModel(app.runtime) }
                    AlbumScreen(model, app, key.cleanup, key.protectedId,
                        onOpen = { id, saved -> go(if (saved) PlaybackKey(id) else ResultKey(id)) },
                        onDone = { back(); model.runtime.let { runtime -> scope.launch { runtime.refreshStorage(java.util.UUID.randomUUID().toString()) } } },
                        onStatistics = { go(StatisticsKey) }, onDeleted = ::deleted)
                }
                is ResultKey -> {
                    val model = viewModel { RecordViewModel(app.runtime) }
                    ResultScreen(key.sessionId, model, onDone = { go(HomeKey) }, onPlayback = { go(PlaybackKey(key.sessionId)) },
                        onCleanup = { go(AlbumKey(true, key.sessionId, key.sessionId)) }, onDeleted = ::deleted, exporting = exportState.busy || pendingExportPath != null, onExport = ::export, celebrate = key.celebrate)
                }
                is PlaybackKey -> {
                    val model = viewModel { RecordViewModel(app.runtime) }
                    PlaybackScreen(key.sessionId, model, app, { back() }, { go(ResultKey(key.sessionId)) }, ::deleted)
                }
                is CapabilityProbeKey -> {
                    if (BuildConfig.DEBUG) {
                        val model = viewModel { ProbeViewModel(app) }
                        ProbeRoute(model, { back() })
                    } else LaunchedEffect(Unit) { controller.clearToHome() }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding())
    }
}
