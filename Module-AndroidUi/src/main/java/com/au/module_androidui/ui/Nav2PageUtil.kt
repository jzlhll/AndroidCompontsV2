package com.au.module_androidui.ui

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.lifecycleScope
import android.os.Bundle
import androidx.annotation.IdRes
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraph
import androidx.navigation.fragment.findNavController

private const val FLOW_RESULT_KEY = "com.au.module_androidui.flowResultKey"

fun NavController.clearTo(@IdRes destinationId: Int, inclusive: Boolean = false): Boolean {
    if (graph.id == destinationId || graph.findNode(destinationId) is NavGraph) return false
    if (inclusive && destinationId != graph.findStartDestination().id) return popBackStack(destinationId, true)
    if (currentDestination?.id != destinationId && !popBackStack(destinationId, false)) return false
    return !inclusive || previousBackStackEntry == null || popBackStack()
}

fun NavController.clearToHome(): Boolean {
    val homeId = graph.findStartDestination().id
    while (clearTo(homeId)) {
        if (previousBackStackEntry == null) return true
        // 如果业务再次打开了首页，继续退到最初的首页实例。
        if (!popBackStack()) return false
    }
    return false
}

private fun Fragment.isCurrentPage(): Boolean =
    isAdded && !parentFragmentManager.isStateSaved &&
        parentFragmentManager.primaryNavigationFragment === this &&
        view?.getTag(com.au.module_androidui.R.id.navPageEntry)?.let { it === findNavController().currentBackStackEntry } == true

fun Fragment.finishPage(closeCaller: Boolean = false): Boolean {
    if (!isCurrentPage()) return false
    val controller = findNavController()
    val caller = controller.previousBackStackEntry
    if (caller == null) {
        val activity = requireActivity()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && activity.isTaskRoot) {
            activity.moveTaskToBack(false)
        } else {
            activity.finishAfterTransition()
        }
        return true
    }
    if (closeCaller && caller.destination.id != controller.graph.findStartDestination().id &&
        caller.destination.id != controller.currentDestination?.id) {
        return controller.popBackStack(caller.destination.id, true)
    }
    if (!controller.popBackStack()) return false
    if (!closeCaller || controller.previousBackStackEntry == null) return true
    // 按调用页实例确认连退目标，同一目的地也可以连续入栈。
    if (controller.currentBackStackEntry !== caller) return false
    return controller.popBackStack()
}

/** 由发起页进入嵌套流程图，结果约定随本次图实例恢复。 */
fun Fragment.startFlow(@IdRes graphId: Int, resultKey: String, arguments: Bundle? = null) {
    if (!isCurrentPage()) return
    val controller = findNavController()
    controller.navigate(graphId, arguments)
    controller.getBackStackEntry(graphId).savedStateHandle[FLOW_RESULT_KEY] = resultKey
}

fun Fragment.completeFlow(result: Bundle? = null): Boolean {
    if (!isCurrentPage()) return false
    val controller = findNavController()
    var flow: NavGraph? = controller.currentDestination?.parent
    while (flow != null) {
        val key = controller.getBackStackEntry(flow.id).savedStateHandle.get<String>(FLOW_RESULT_KEY)
        if (key != null) {
            if (!controller.popBackStack(flow.id, true)) return false
            if (result != null) controller.currentBackStackEntry?.savedStateHandle?.set(key, result)
            return true
        }
        flow = flow.parent
    }
    return false
}

/** 在接收页恢复前台后消费一次结果，视图重建时重新绑定。 */
fun Fragment.onFlowResult(key: String, receive: (Bundle) -> Unit) {
    val controller = findNavController()
    val owner = viewLifecycleOwner
    owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.currentBackStackEntryFlow.collectLatest { entry ->
                if (!isCurrentPage()) return@collectLatest
                val handle = entry.savedStateHandle
                handle.getStateFlow<Bundle?>(key, null).filterNotNull().collect { result ->
                    if (isCurrentPage() && controller.currentBackStackEntry === entry) {
                        handle.set<Bundle?>(key, null)
                        receive(result)
                    }
                }
            }
        }
    }
}
