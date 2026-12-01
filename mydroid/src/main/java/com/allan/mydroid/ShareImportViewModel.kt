package com.allan.mydroid

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allan.mydroid.beansinner.FROM_SHARE_IN
import com.allan.mydroid.repository.GlobalShareInRepoObj
import com.au.module_android.log.logEx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** 串行提交分享批次，最后一次导入完成后通知宿主打开列表。 */
class ShareImportViewModel(
    private val repository: GlobalShareInRepoObj,
    private val saved: SavedStateHandle,
) : ViewModel() {
    enum class State { Idle, Loading, Ready, Failed }

    private val state = MutableStateFlow(State.Idle)
    val stateFlow = state.asStateFlow()
    private var importJob: Job? = null

    init {
        saved.get<String>(BATCH)?.let { batch ->
            // 系统重建进程后只核对已提交的数据，不重新读取旧 Intent 的临时 URI。
            enqueue(batch) { repository.hasImportBatch(batch) }
        }
    }

    fun importFiles(uris: List<Uri>) {
        val batch = UUID.randomUUID().toString()
        enqueue(batch) {
            repository.addShareInUris(uris, FROM_SHARE_IN, batchId = batch)
            true
        }
    }

    private fun enqueue(batch: String, work: suspend () -> Boolean) {
        saved[BATCH] = batch
        state.value = State.Loading
        val previous = importJob
        importJob = viewModelScope.launch {
            previous?.join()
            val success = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logEx(throwable = e) { "Import shared files failed" }
                false
            }
            if (saved.get<String>(BATCH) == batch) {
                state.value = if (success) State.Ready else State.Failed
            }
        }
    }

    fun consume() {
        saved.remove<String>(BATCH)
        state.value = State.Idle
    }

    private companion object {
        const val BATCH = "shareImportBatch"
    }
}
