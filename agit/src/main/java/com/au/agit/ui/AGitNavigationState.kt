package com.au.agit.ui

import com.au.module_androidui.ui.clearToHome
import androidx.navigation.NavController
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.au.agit.model.Catalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 持有应用导航栈、抽屉及分组选择状态，并协调选择持久化和表单完成后的导航。 */
class AGitNavigationState(
    private val controller: NavController,
    val page: AGitPage,
    val drawer: DrawerState,
    private val model: AppViewModel,
    private val scope: CoroutineScope,
    choosingTokenGroupState: MutableState<Boolean>,
) {
    var choosingTokenGroup by choosingTokenGroupState

    fun currentPage(): AGitPage {
        val current = controller.currentBackStackEntry?.arguments.pageRoute()
        return if (current == HomeKey) model.catalogFlow.value?.currentProject?.let { RepositoryKey(it.id) } ?: HomeKey else current
    }

    fun back() {
        if (controller.previousBackStackEntry != null) {
            val key = currentPage()
            if (key is TokenKey && key.groupId == null) model.clearTokenGroupDraft()
            controller.popBackStack()
        }
    }

    fun openProject(id: String) {
        scope.launch {
            if (!model.select(id).await()) return@launch
            controller.clearToHome()
            drawer.close()
        }
    }

    fun openGroup(id: String) {
        scope.launch {
            if (!model.selectGroup(id).await()) return@launch
            controller.clearToHome()
            drawer.close()
        }
    }

    fun go(key: AGitPage) {
        if (currentPage() != key) controller.openPage(key)
    }

    fun openDrawer() {
        scope.launch { drawer.open() }
    }

    fun openFromDrawer(key: AGitPage) {
        scope.launch { drawer.close() }
        go(key)
    }

    fun addProject() {
        scope.launch { drawer.close() }
        if (model.catalogFlow.value?.groups.isNullOrEmpty()) go(TokenKey()) else choosingTokenGroup = true
    }

    fun cloneInGroup(groupId: String) {
        if ((currentPage() as? CloneKey)?.groupId != groupId) go(CloneKey(groupId))
    }

    suspend fun openCompletedClone(key: CloneKey) {
        if (currentPage() != key) return
        if (model.catalogFlow.value?.currentProject?.id != key.projectId && !model.select(key.projectId).await()) return
        if (currentPage() != key) return
        controller.clearToHome()
    }

    fun pruneRemovedEntries(catalog: Catalog) {
        val groups = catalog.groups.map { it.id }.toSet()
        val projects = catalog.projects.map { it.id }.toSet()
        while (controller.previousBackStackEntry != null) {
            val invalid = when (val entry = currentPage()) {
                is TokenKey -> entry.groupId != null && entry.groupId !in groups
                is CloneKey -> (entry.groupId != null && entry.groupId !in groups) || entry.projectId in catalog.pendingDeletionProjectIds
                is RepositoryKey -> entry.projectId !in projects
                is CommitKey -> entry.projectId !in projects
                is MediaKey -> entry.projectId !in projects
                is DiffKey -> entry.projectId !in projects
                else -> false
            }
            if (!invalid || !controller.popBackStack()) break
        }
    }

    fun onFormSaved(saved: SavedForm) {
        val key = currentPage()
        if (saved.kind == "author" && key is AuthorKey) back()
        if (saved.kind == "token_author" && key is AuthorKey && key.tokenGroupSetup) {
            back()
            if (currentPage() is TokenKey) back()
            if (key.cloneAfterSave && saved.savedGroupId != null) cloneInGroup(saved.savedGroupId)
        }
        if (saved.kind == "token" && key is TokenKey && key.groupId == saved.groupId) {
            back()
            if (key.cloneAfterSave && saved.savedGroupId != null) cloneInGroup(saved.savedGroupId)
        }
        model.acknowledgeSavedForm(saved.id)
    }
}

@Composable
fun rememberAGitNavigationState(controller: NavController, page: AGitPage, model: AppViewModel, catalog: Catalog?, savedForm: SavedForm?, hasOperation: Boolean): AGitNavigationState {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val choosingTokenGroup = rememberSaveable { mutableStateOf(false) }
    val navigation = remember(model, controller, page, drawer, scope, choosingTokenGroup) {
        AGitNavigationState(controller, page, drawer, model, scope, choosingTokenGroup)
    }
    val readySavedForm = savedForm?.takeIf { saved ->
        saved.savedGroupId == null || catalog?.groups?.any { it.id == saved.savedGroupId } == true
    }
    LaunchedEffect(readySavedForm?.id) {
        readySavedForm?.let(navigation::onFormSaved)
    }
    LaunchedEffect(catalog?.groups, catalog?.projects, catalog?.pendingDeletionProjectIds, page) {
        catalog?.let(navigation::pruneRemovedEntries)
    }
    val cloneKey = page as? CloneKey
    val completedClone = cloneKey?.takeIf { key -> catalog?.projects?.any { it.id == key.projectId && it.groupId == key.groupId } == true }
    LaunchedEffect(completedClone, hasOperation) {
        if (!hasOperation && completedClone != null) navigation.openCompletedClone(completedClone)
    }
    return navigation
}
