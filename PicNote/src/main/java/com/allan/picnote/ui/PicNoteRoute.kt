package com.allan.picnote.ui

import com.au.module_androidui.R as UiR
import androidx.navigation.NavOptions
import android.os.Bundle
import androidx.navigation.NavController
import com.allan.picnote.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 保存目的地的业务参数，页面实例和返回顺序由 NavController 管理。 */
@Serializable
sealed interface PicNoteRoute

private const val ROUTE_ARGUMENT = "com.allan.picnote.ui.route"

fun Bundle?.pageRoute(): PicNoteRoute =
    this?.getString(ROUTE_ARGUMENT)?.let { Json.decodeFromString<PicNoteRoute>(it) } ?: HomeRoute

fun NavController.openPage(route: PicNoteRoute) {
    val destination = when (route) {
        HomeRoute -> R.id.homePage
        SettingsRoute -> R.id.settingsPage
        AdvancedSettingsRoute -> R.id.advancedSettingsPage
        AppearanceRoute -> R.id.appearancePage
        LanguageRoute -> R.id.languagePage
        ImportModeRoute -> R.id.importModePage
        is BluetoothSendRoute -> R.id.bluetoothSendPage
        BluetoothReceiveRoute -> R.id.bluetoothReceivePage
        is EditRoute -> R.id.editPage
    }
    val arguments = Bundle().apply { putString(ROUTE_ARGUMENT, Json.encodeToString(PicNoteRoute.serializer(), route)) }
    val options = NavOptions.Builder()
        .setEnterAnim(UiR.anim.page_enter_right)
        .setExitAnim(UiR.anim.page_exit_left)
        .setPopEnterAnim(UiR.anim.page_enter_left)
        .setPopExitAnim(UiR.anim.page_exit_right)
        .build()
    navigate(destination, arguments, options)
}
