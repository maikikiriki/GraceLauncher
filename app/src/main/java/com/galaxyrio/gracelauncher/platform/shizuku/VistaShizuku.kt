package com.galaxyrio.gracelauncher.platform.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.galaxyrio.gracelauncher.shizuku.IVistaShizukuService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

enum class ShizukuStatus { Disabled, NotInstalled, NotRunning, NoPermission, Active }

/**
 * Optional Shizuku integration, off by default. Nothing here polls: status is
 * checked when the settings screen opens and when an action is used, and the
 * user service is bound only for the duration of one action (daemon off).
 */
object VistaShizuku {
    const val ManagerPackage = "moe.shizuku.privileged.api"
    const val PermissionRequestCode = 0x5649
    private const val Prefs = "vista_shizuku"
    private const val KeyEnabled = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).getBoolean(KeyEnabled, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putBoolean(KeyEnabled, enabled).apply()
    }

    fun status(context: Context): ShizukuStatus {
        if (!isEnabled(context)) return ShizukuStatus.Disabled
        val installed = runCatching {
            context.packageManager.getPackageInfo(ManagerPackage, 0)
        }.isSuccess
        if (!installed) return ShizukuStatus.NotInstalled
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return ShizukuStatus.NotRunning
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return ShizukuStatus.NotRunning
        return if (runCatching { Shizuku.checkSelfPermission() }.getOrDefault(PackageManager.PERMISSION_DENIED)
            == PackageManager.PERMISSION_GRANTED) ShizukuStatus.Active else ShizukuStatus.NoPermission
    }

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(PermissionRequestCode) }
    }

    /** Returns the command exit code, or null when Shizuku is not usable. */
    suspend fun run(context: Context, action: ShizukuAppAction, packageName: String): Int? {
        // LaunchFreeform carries a flattened component "pkg/class", which
        // command() validates; the other actions carry a plain package name.
        val validTarget = if (action == ShizukuAppAction.LaunchFreeform) {
            action.command(packageName) != null
        } else isValidPackageName(packageName)
        if (status(context) != ShizukuStatus.Active || !validTarget) return null
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, VistaShizukuService::class.java.name),
        ).daemon(false).processNameSuffix("shizuku").version(1).tag("vista-shizuku-actions")
        val service = withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine<IVistaShizukuService?> { continuation ->
                val connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                        if (continuation.isActive) {
                            continuation.resume(binder?.let { IVistaShizukuService.Stub.asInterface(it) })
                        }
                    }
                    override fun onServiceDisconnected(name: ComponentName?) = Unit
                }
                continuation.invokeOnCancellation {
                    runCatching { Shizuku.unbindUserService(args, connection, true) }
                }
                runCatching { Shizuku.bindUserService(args, connection) }
                    .onFailure { if (continuation.isActive) continuation.resume(null) }
                // Keep the connection reachable for unbind below.
                pendingConnection = connection
            }
        } ?: return null
        return try {
            withContext(Dispatchers.IO) { service.runAction(action.ordinal, packageName) }
        } catch (_: Exception) {
            null
        } finally {
            pendingConnection?.let { runCatching { Shizuku.unbindUserService(args, it, true) } }
            pendingConnection = null
        }
    }

    @Volatile private var pendingConnection: ServiceConnection? = null
}
