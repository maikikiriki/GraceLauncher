package com.galaxyrio.gracelauncher.platform.shizuku

import android.content.Context
import com.galaxyrio.gracelauncher.shizuku.IVistaShizukuService
import kotlin.system.exitProcess

/**
 * Runs in the Shizuku-spawned process (shell or root uid). It only executes
 * the fixed argv built by [ShizukuAppAction] after re-validating the package
 * name here, so even a compromised client cannot get an arbitrary shell.
 */
class VistaShizukuService(@Suppress("UNUSED_PARAMETER") context: Context) : IVistaShizukuService.Stub() {
    override fun runAction(action: Int, packageName: String?): Int {
        val command = ShizukuAppAction.fromOrdinal(action)
            ?.command(packageName.orEmpty()) ?: return -1
        return runCatching {
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            process.inputStream.readBytes()
            process.waitFor()
        }.getOrDefault(-2)
    }

    override fun destroy() {
        exitProcess(0)
    }
}
