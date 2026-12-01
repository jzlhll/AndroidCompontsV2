package com.au.agit.ui

import androidx.activity.compose.BackHandler
import com.au.module_androiduiex.ui.ComposeViewFragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.NavController
import com.au.agit.MainActivity
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import com.au.agit.ui.components.AGitButton as Button
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.au.agit.R
import com.au.agit.model.AppTheme
import com.au.agit.model.OperationStatus
import com.au.agit.ui.theme.AGitTheme
import com.au.module_androiduiex.styles.dismissKeyboardOnBlankTap

class AGitPageFragment : ComposeViewFragment() {
    private val model: AppViewModel by activityViewModel()

    @Composable
    override fun ScreenContent() {
        val activity = requireActivity() as MainActivity
        AGitRoot(model, arguments.pageRoute(), findNavController(), activity::onContentReady)
    }
}

@Composable
private fun AGitRoot(model: AppViewModel, page: AGitPage, controller: NavController, onReady: () -> Unit) {
    val catalog by model.catalogFlow.collectAsStateWithLifecycle()
    val loadError by model.loadErrorFlow.collectAsStateWithLifecycle()
    if (catalog == null && loadError == null) return
    AGitTheme(catalog?.theme ?: AppTheme.Black) {
        val destination = if (page == HomeKey) catalog?.currentProject?.let { RepositoryKey(it.id) } ?: HomeKey else page
        AGitApp(model, destination, controller)
        SideEffect { onReady() }
    }
}

@Composable
private fun AGitApp(model: AppViewModel, page: AGitPage, controller: NavController) {
    val catalog by model.catalogFlow.collectAsStateWithLifecycle()
    val loadError by model.loadErrorFlow.collectAsStateWithLifecycle()
    val operation by model.operationFlow.collectAsStateWithLifecycle()
    val notice by model.noticeFlow.collectAsStateWithLifecycle()
    val actionBusy by model.actionBusyFlow.collectAsStateWithLifecycle()
    val savedForm by model.savedFormFlow.collectAsStateWithLifecycle()
    val navigation = rememberAGitNavigationState(controller, page, model, catalog, savedForm, hasOperation = operation != null)
    BackHandler(enabled = page is TokenKey && page.groupId == null && navigation.drawer.isClosed, onBack = navigation::back)
    val currentCatalog = catalog
    Surface(Modifier.fillMaxSize().dismissKeyboardOnBlankTap()) {
        if (currentCatalog == null) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                if (loadError == null) CircularProgressIndicator()
                else Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(loadError!!)
                    Button(onClick = model::loadCatalog) { Text(stringResource(R.string.retry)) }
                }
            }
        } else {
            AGitNavHost(model, currentCatalog, navigation, actionBusy, savedForm)
        }
        if (operation == null) NoticeHost(notice, model::acknowledgeNotice)
        if (navigation.choosingTokenGroup && currentCatalog != null) {
            TokenGroupPickerDialog(currentCatalog.groups,
                onDismiss = { navigation.choosingTokenGroup = false },
                onGroup = { id -> navigation.choosingTokenGroup = false; navigation.cloneInGroup(id) },
                onAddGroup = { navigation.choosingTokenGroup = false; navigation.go(TokenKey(cloneAfterSave = true)) })
        }
        operation?.let { state ->
            OperationDialog(state, notice, model::acknowledgeNotice, model::cancelOperation,
                onClose = {
                    model.closeOperation()
                    if (state.status == OperationStatus.Success && state.kind == "commit") navigation.back()
                }, onPush = model::continuePush, onBranchChoice = model::continueBranchChoice)
        }
    }
}
