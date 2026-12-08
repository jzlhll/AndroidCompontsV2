package com.au.module_android.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Build.VERSION
import android.os.Bundle
import android.os.Parcelable
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import java.io.Serializable

/**
 * 切换到主线程
 * 不创建新的协程
 *  withContext开销更低 类似于 async{..}.await()
 */
suspend fun <T> withMainThread(block: suspend () -> T): T {
    return if (!isMainThread) {
        withContext(Dispatchers.Main.immediate) {
            block.invoke()
        }
    } else {
        block.invoke()
    }
}

/**
 * 切换到io线程运行代码
 */
suspend inline fun <T> withIOThread(crossinline block: suspend () -> T): T {
    return if (isMainThread) {
        withContext(Dispatchers.IO) {
            block.invoke()
        }
    } else {
        block.invoke()
    }
}

/**
 * 切换到子线程运行代码
 */
suspend inline fun <T> withSubThread(crossinline block: suspend () -> T): T {
    return if (isMainThread) {
        withContext(Dispatchers.Default) {
            block.invoke()
        }
    } else {
        block.invoke()
    }
}

/**
 * 将异步代码写成同步调用示例
 */
suspend inline fun <T> awaitAny(crossinline block: (CancellableContinuation<T>) -> Unit): T {
    return suspendCancellableCoroutine(block)
}

/**
 * 新增的扩展函数，用于并发执行请求并等待所有结果
 * @param request 确保一定不会报错
 */
suspend fun <T, R> CoroutineScope.awaitAll(
    items: List<T>,
    request: suspend (T) -> R
): List<R> {
    val deferredList = items.map { item ->
        async(Dispatchers.Default) {
            request(item)
        }
    }
    return deferredList.awaitAll()
}

suspend fun <T, R> CoroutineScope.awaitAllNotNull(
    items: List<T>,
    request: suspend (T) -> R
): List<R> {
    val deferredList = items.map { item ->
        async(Dispatchers.Default) {
            request(item)
        }
    }
    return deferredList.awaitAll().filterNotNull()
}

/**
 * 在io线程操作
 */
suspend inline fun <T> awaitOnIoThread(crossinline block: (CancellableContinuation<T>) -> Unit): T {
    return withIOThread {
        suspendCancellableCoroutine(block)
    }
}

fun <T> unsafeLazy(initializer: () -> T) = lazy(LazyThreadSafetyMode.NONE, initializer)

fun CoroutineScope.launchOnThread(
    block: suspend CoroutineScope.() -> Unit
): Job {
    return launch(Dispatchers.Default, start = CoroutineStart.DEFAULT, block = block)
}

fun CoroutineScope.launchOnIOThread(
    block: suspend CoroutineScope.() -> Unit
): Job {
    return launch(Dispatchers.IO, start = CoroutineStart.DEFAULT, block = block)
}

fun CoroutineScope.launchOnUi(
    block: suspend CoroutineScope.() -> Unit
): Job {
    return launch(Dispatchers.Main.immediate, start = CoroutineStart.DEFAULT, block = block)
}

inline fun <reified T : Serializable> Bundle.serializableCompat(key: String): T? = when {
    VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> getSerializable(key, T::class.java)
    else -> getSerializable(key) as? T
}

inline fun <reified T : Serializable> Intent.serializableExtraCompat(key: String): T? = when {
    VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> getSerializableExtra(key, T::class.java)
    else -> getSerializableExtra(key) as? T
}

inline fun <reified T : Parcelable> Intent.parcelableArrayExtraCompat(key: String): Array<T>? {
    if (VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return getParcelableArrayExtra<T>(key, T::class.java)
    }
    val items = getParcelableArrayExtra(key) ?: return null
    // 旧接口可能返回 Parcelable[]，这里用 T 作为新数组的运行时元素类型。
    return Array(items.size) { index -> items[index] as T }
}

inline fun <reified T : Parcelable> Intent.parcelableArrayListExtraCompat(key: String): ArrayList<T>? {
    if (VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return getParcelableArrayListExtra<T>(key, T::class.java)
    }
    return getParcelableArrayListExtra(key)
}

inline fun <reified T : Parcelable> Intent.parcelableExtraCompat(key: String): T? {
    if (VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return getParcelableExtra<T>(key, T::class.java)
    }
    return getParcelableExtra(key) as? T
}

fun LifecycleOwner.tryGetContext() : Context? {
    when (this) {
        is Fragment  -> {
            return context
        }
         is Activity -> {
            return this
        }
    }
    return null
}


/**
 * 封装 launch + repeatOnLifecycle 模式，用于安全地收集 Flow
 * @param block 要执行的收集逻辑
 */
inline fun LifecycleOwner.launchRepeatOnStarted(
    crossinline block: suspend () -> Unit
) {
    val owner = if (this is Fragment) viewLifecycleOwner else this
    owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            block()
        }
    }
}

/**
 * 便捷方法：直接收集 Flow 并处理结果
 * @param flow 要收集的 Flow
 * @param collector 处理 Flow 发送值的函数
 */
inline fun <T> LifecycleOwner.launchRepeatOnStarted(
    flow: Flow<T>,
    crossinline collector: (T) -> Unit
) {
    val owner = if (this is Fragment) viewLifecycleOwner else this
    owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect { value ->
                collector(value)
            }
        }
    }
}
