package childmonitor.ui

import android.os.Bundle
import androidx.navigation.NavController
import childmonitor.android.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 保存目的地的业务参数，页面实例和返回顺序由 NavController 管理。 */
@Serializable
sealed interface MonitorPage

private const val ROUTE_ARGUMENT = "childmonitor.ui.route"

fun Bundle?.pageRoute(): MonitorPage =
    this?.getString(ROUTE_ARGUMENT)?.let { Json.decodeFromString<MonitorPage>(it) } ?: HomeKey

val MonitorPage.destinationId: Int
    get() = when (this) {
        HomeKey -> R.id.homePage
        CapabilityProbeKey -> R.id.capabilityProbePage
        StatisticsKey -> R.id.statisticsPage
        StorageKey -> R.id.storagePage
        is AvatarKey -> R.id.avatarPage
        is AlbumKey -> R.id.albumPage
        is ResultKey -> R.id.resultPage
        is PlaybackKey -> R.id.playbackPage
    }

fun NavController.openPage(route: MonitorPage) {
    navigate(route.destinationId, Bundle().apply { putString(ROUTE_ARGUMENT, Json.encodeToString(MonitorPage.serializer(), route)) })
}
