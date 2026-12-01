package com.au.agit.ui

import com.au.module_androidui.R as UiR
import androidx.navigation.NavOptions
import android.os.Bundle
import androidx.navigation.NavController
import com.au.agit.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 保存目的地的业务参数，页面实例和返回顺序由 NavController 管理。 */
@Serializable
sealed interface AGitPage

private const val ROUTE_ARGUMENT = "com.au.agit.ui.route"

fun Bundle?.pageRoute(): AGitPage =
    this?.getString(ROUTE_ARGUMENT)?.let { Json.decodeFromString<AGitPage>(it) } ?: HomeKey

fun NavController.openPage(route: AGitPage) {
    val destination = when (route) {
        HomeKey -> R.id.homePage
        is RepositoryKey -> R.id.repositoryPage
        is CommitKey -> R.id.commitPage
        is DiffKey -> R.id.diffPage
        is TokenKey -> R.id.tokenPage
        is CloneKey -> R.id.clonePage
        is AuthorKey -> R.id.authorPage
        LogsKey -> R.id.logsPage
        SettingsKey -> R.id.settingsPage
        LanguageKey -> R.id.languagePage
        is LogFileKey -> R.id.logFilePage
        ThemeKey -> R.id.themePage
        is MediaKey -> R.id.mediaPage
    }
    val arguments = Bundle().apply { putString(ROUTE_ARGUMENT, Json.encodeToString(AGitPage.serializer(), route)) }
    val options = NavOptions.Builder()
        .setEnterAnim(UiR.anim.page_enter_right)
        .setExitAnim(UiR.anim.page_exit_left)
        .setPopEnterAnim(UiR.anim.page_enter_left)
        .setPopExitAnim(UiR.anim.page_exit_right)
        .build()
    navigate(destination, arguments, options)
}
