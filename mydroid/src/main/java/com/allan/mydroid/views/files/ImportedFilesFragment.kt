package com.allan.mydroid.views.files

import android.os.Bundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.allan.mydroid.R
import com.allan.mydroid.beansinner.FROM_PICKER
import com.allan.mydroid.beansinner.ShareInBean
import com.allan.mydroid.client.TransferTheme
import com.allan.mydroid.repository.GlobalShareInRepoObj
import com.au.module_android.Globals
import com.au.module_android.log.logEx
import com.au.module_android.simpleflow.StatusState
import com.au.module_android.simpleflow.asStatusState
import com.au.module_androidui.toast.MyToastUtil
import com.au.module_androiduiex.ui.ComposeViewFragment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** 按导入来源展示文件名、大小和对应的移除操作。 */
class ImportedFilesFragment : ComposeViewFragment() {
    override var customBackActionEnable = false
    private val repository: GlobalShareInRepoObj by inject()

    companion object {
        private const val ARG_SOURCE = "source"

        fun forSource(source: String) = ImportedFilesFragment().apply {
            arguments = Bundle().apply { putString(ARG_SOURCE, source) }
        }
    }

    @Composable
    override fun ScreenContent() {
        val source = requireNotNull(requireArguments().getString(ARG_SOURCE))
        val filesFlow = remember(source) { repository.importedFilesFlow(source).asStatusState(StatusState.Loading) }
        val state by filesFlow.collectAsStateWithLifecycle(StatusState.Loading)
        TransferTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                ImportedFilesList(source == FROM_PICKER, state) { file ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        try {
                            repository.deleteUris(listOf(file.uriUuid), expectedBatchId = file.importBatchId)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logEx(throwable = e) { "Remove imported file failed" }
                            MyToastUtil.toastOnTopError(Globals.app.getString(R.string.something_error))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportedFilesList(
    isReference: Boolean,
    state: StatusState<List<ShareInBean>>,
    onRemove: (ShareInBean) -> Unit,
) {
    val action = stringResource(if (isReference) R.string.remove_file_reference else R.string.delete)
    var pendingRemoval by remember { mutableStateOf<ShareInBean?>(null) }
    Column(Modifier.fillMaxSize()) {
        Text(
            text = stringResource(if (isReference) R.string.file_references_hint else R.string.shared_imports_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (state) {
                StatusState.Loading, StatusState.Uninitialized -> CircularProgressIndicator()
                is StatusState.Error -> Text(stringResource(R.string.something_error))
                is StatusState.Success -> if (state.data.isEmpty()) {
                    Text(stringResource(if (isReference) R.string.file_references_empty else R.string.shared_imports_empty))
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(state.data, key = { it.uriUuid }) { file ->
                            ListItem(
                                headlineContent = {
                                    Text(file.displayName(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                },
                                supportingContent = { Text(file.fileSizeStr) },
                                trailingContent = {
                                    TextButton(onClick = { pendingRemoval = file }) { Text(action) }
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
    pendingRemoval?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(action) },
            text = { Text(file.displayName()) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRemoval = null
                    onRemove(file)
                }) { Text(action) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

private fun ShareInBean.displayName() = name?.ifBlank { null } ?: uri.lastPathSegment ?: uri.toString()
