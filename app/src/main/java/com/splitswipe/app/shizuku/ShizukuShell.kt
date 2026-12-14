package com.splitswipe.app.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import java.io.Reader
import java.lang.reflect.Method
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class ShizukuState {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY,
}

object ShizukuShell {
    private const val REQUEST_CODE = 1001
    private const val DEFAULT_SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val SHIZUKU_WEBSITE = "https://shizuku.rikka.app/"
    private const val MAX_OUTPUT_CHARS = 256_000
    private const val COMMAND_TIMEOUT_MS = 10_000L

    private lateinit var appContext: Context
    private var initialized = false

    private val _state = MutableStateFlow(ShizukuState.NOT_RUNNING)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val newProcessMethod: Method? by lazy {
        runCatching {
            Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }
        }.getOrNull()
    }

    private val watchdog =
        Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "splitswipe-shell-watchdog").apply { isDaemon = true }
        }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        refreshState()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == REQUEST_CODE) {
                refreshState()
            }
        }

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshState()
    }

    fun refreshState(): ShizukuState {
        if (!::appContext.isInitialized) return ShizukuState.NOT_RUNNING
        val next = computeState(appContext)
        _state.value = next
        return next
    }

    fun isInstalled(context: Context): Boolean =
        shizukuPermissionPackage(context) != null

    fun isBinderAlive(): Boolean =
        runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean {
        if (!isBinderAlive()) return false
        return runCatching {
            if (Shizuku.isPreV11() || Shizuku.getVersion() < 11) {
                appContext.checkSelfPermission(ShizukuProvider.PERMISSION) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }
        }.getOrDefault(false)
    }

    fun requestPermission(): Boolean {
        if (!isBinderAlive() || hasPermission()) return false
        return runCatching {
            if (!Shizuku.isPreV11() && Shizuku.getVersion() >= 11) {
                Shizuku.requestPermission(REQUEST_CODE)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun openShizukuApp(context: Context) {
        val pkg = shizukuPermissionPackage(context) ?: DEFAULT_SHIZUKU_PACKAGE
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        } else {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_WEBSITE)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
        }
    }

    fun runCommand(command: String): Boolean {
        val process = startProcess(arrayOf("sh", "-c", command)) ?: return false
        val timeout = watchdog.schedule({ process.destroy() }, COMMAND_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        return try {
            process.waitFor() == 0
        } catch (_: Exception) {
            false
        } finally {
            timeout.cancel(false)
            process.destroy()
        }
    }

    fun runCommandWithOutput(command: String): String? {
        val process = startProcess(arrayOf("sh", "-c", command)) ?: return null
        val timeout = watchdog.schedule({ process.destroy() }, COMMAND_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        return try {
            process.inputStream.bufferedReader().use { it.readCapped(MAX_OUTPUT_CHARS) }.trim()
        } catch (_: Exception) {
            null
        } finally {
            timeout.cancel(false)
            process.destroy()
        }
    }

    private fun startProcess(cmd: Array<String>): Process? {
        if (!hasPermission()) return null
        return runCatching {
            newProcessMethod?.invoke(null, cmd, null, "/") as? Process
        }.getOrNull()
    }

    private fun computeState(context: Context): ShizukuState =
        when {
            isBinderAlive() && hasPermission() -> ShizukuState.READY
            isBinderAlive() -> ShizukuState.PERMISSION_REQUIRED
            isInstalled(context) -> ShizukuState.NOT_RUNNING
            else -> ShizukuState.NOT_INSTALLED
        }

    private fun shizukuPermissionPackage(context: Context): String? =
        runCatching {
            context.packageManager.getPermissionInfo(ShizukuProvider.PERMISSION, 0)?.packageName
        }.getOrNull()

    private fun Reader.readCapped(limit: Int): String {
        val sb = StringBuilder()
        val buf = CharArray(4096)
        while (sb.length < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - sb.length))
            if (n < 0) break
            sb.append(buf, 0, n)
        }
        return sb.toString()
    }
}
