package com.au.agit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.au.agit.R
import com.au.agit.appString
import com.au.agit.model.Catalog
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf


@Composable
fun AGitNavHost(
    model: AppViewModel,
    catalog: Catalog,
    navigation: AGitNavigationState,
    actionBusy: Boolean,
    savedForm: SavedForm?,
    modifier: Modifier = Modifier,
) {
    val content: @Composable () -> Unit = {
        when (val key = navigation.page) {
            is HomeKey -> {
                HomeScreen(catalog, onMenu = navigation::openDrawer,
                    onAddToken = { navigation.go(TokenKey()) },
                    onClone = { catalog.currentGroup?.id?.let(navigation::cloneInGroup) ?: navigation.addProject() },
                    onProject = navigation::openProject)
            }
            is RepositoryKey -> {
                val repositoryModel = koinViewModel<RepositoryViewModel>(key = key.projectId, parameters = { parametersOf(key.projectId) })
                RepositoryRoute(key, catalog, repositoryModel, model,
                    isCurrent = { navigation.currentPage() == key },
                    onBack = navigation::back, onMenu = navigation::openDrawer,
                    onDirectory = { navigation.go(RepositoryKey(key.projectId, it)) },
                    onCommit = { navigation.go(CommitKey(key.projectId)) }, onMedia = { navigation.go(MediaKey(key.projectId, it)) },
                    onDiff = { change -> navigation.go(DiffKey(key.projectId, change.path, change.paths.firstOrNull { it != change.path })) })
            }
            is CommitKey -> {
                val repositoryModel = koinViewModel<RepositoryViewModel>(key = key.projectId, parameters = { parametersOf(key.projectId) })
                CommitRoute(repositoryModel, model, catalog.author, onBack = navigation::back, onAuthor = { navigation.go(AuthorKey()) },
                    onDiff = { change -> navigation.go(DiffKey(key.projectId, change.path, change.paths.firstOrNull { it != change.path })) })
            }
            is DiffKey -> {
                val repositoryModel = koinViewModel<RepositoryViewModel>(key = key.projectId, parameters = { parametersOf(key.projectId) })
                FileDiffRoute(key, repositoryModel, onBack = navigation::back)
            }
            is TokenKey -> {
                TokenRoute(key, catalog, model, actionBusy, onBack = navigation::back,
                    onAuthorSetup = { navigation.go(AuthorKey(tokenGroupSetup = true, cloneAfterSave = key.cloneAfterSave)) })
            }
            is CloneKey -> {
                if (key.groupId == null) {
                    LaunchedEffect(key) { navigation.back(); navigation.choosingTokenGroup = true }
                } else CloneScreen(catalog.groups.firstOrNull { it.id == key.groupId }, actionBusy || catalog.projects.any { it.id == key.projectId },
                    onBack = navigation::back, onClone = { groupId, url -> model.clone(groupId, key.projectId, url) })
            }
            is AuthorKey -> {
                if (key.tokenGroupSetup && model.tokenGroupInput() == null && savedForm?.kind != "token_author") {
                    LaunchedEffect(key) {
                        model.notify(appString(R.string.token_reenter), isError = true)
                        navigation.back()
                    }
                } else AuthorScreen(catalog.author, actionBusy, onBack = navigation::back,
                    onSave = if (key.tokenGroupSetup) model::saveTokenGroupWithAuthor else model::saveAuthor)
            }
            is LogsKey -> {
                val logsModel = koinViewModel<LogsViewModel>()
                LogsRoute(logsModel, model, onBack = navigation::back, onOpen = { navigation.go(LogFileKey(it)) })
            }
            is SettingsKey -> {
                SettingsScreen(onBack = navigation::back, onLogs = { navigation.go(LogsKey) }, onLanguage = { navigation.go(LanguageKey) })
            }
            is LanguageKey -> { LanguageScreen(onBack = navigation::back) }
            is LogFileKey -> {
                val logsModel = koinViewModel<LogsViewModel>(parameters = { parametersOf(key.name) })
                LogFileRoute(key.name, logsModel, onBack = navigation::back)
            }
            is ThemeKey -> { ThemeScreen(catalog.theme, model::setTheme, onBack = navigation::back) }
            is MediaKey -> { MediaRoute(key, model, onBack = navigation::back) }
        }
    }
    val selected = (navigation.currentPage() as? RepositoryKey)?.projectId ?: catalog.currentProject?.id
    val drawerContent: @Composable () -> Unit = {
        ProjectDrawer(catalog, selected, actionBusy,
            onSelect = navigation::openProject, onSelectGroup = navigation::openGroup, onClone = navigation::addProject,
            onDeleteProject = model::deleteProject, onRetryDeletion = model::retryPendingDeletions,
            onToken = { id -> navigation.openFromDrawer(TokenKey(id)) },
            onAuthor = { navigation.openFromDrawer(AuthorKey()) }, onSettings = { navigation.openFromDrawer(SettingsKey) },
            onTheme = { navigation.openFromDrawer(ThemeKey) })
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            PermanentNavigationDrawer(drawerContent = { PermanentDrawerSheet(Modifier.width(280.dp)) { drawerContent() } }) { content() }
        } else {
            ModalNavigationDrawer(drawerState = navigation.drawer, drawerContent = { ModalDrawerSheet(Modifier.widthIn(max = 320.dp)) { drawerContent() } }) { content() }
        }
    }
}
