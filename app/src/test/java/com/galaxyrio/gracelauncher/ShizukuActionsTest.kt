package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.platform.shizuku.ShizukuAppAction
import com.galaxyrio.gracelauncher.platform.shizuku.isValidPackageName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuActionsTest {
    @Test fun validPackageNames() {
        assertTrue(isValidPackageName("com.example.app"))
        assertTrue(isValidPackageName("org.mozilla.firefox"))
        assertTrue(isValidPackageName("a.b"))
    }

    @Test fun invalidPackageNamesRejected() {
        assertFalse(isValidPackageName(""))
        assertFalse(isValidPackageName("single"))
        assertFalse(isValidPackageName("com.example; rm -rf /"))
        assertFalse(isValidPackageName("com.example && reboot"))
        assertFalse(isValidPackageName("com.example|cat"))
        assertFalse(isValidPackageName("com..example"))
        assertFalse(isValidPackageName("1com.example"))
        assertFalse(isValidPackageName("com.example "))
        assertFalse(isValidPackageName("-com.example"))
    }

    @Test fun commandsAreFixedArgv() {
        assertEquals(listOf("am", "force-stop", "com.example.app"),
            ShizukuAppAction.ForceStop.command("com.example.app"))
        assertEquals(listOf("pm", "clear", "--cache-only", "com.example.app"),
            ShizukuAppAction.ClearCache.command("com.example.app"))
        assertEquals(listOf("pm", "disable-user", "--user", "0", "com.example.app"),
            ShizukuAppAction.Freeze.command("com.example.app"))
        assertEquals(listOf("pm", "enable", "--user", "0", "com.example.app"),
            ShizukuAppAction.Unfreeze.command("com.example.app"))
        assertNull(ShizukuAppAction.Freeze.command("com.example; reboot"))
        assertEquals(listOf("am", "start", "--windowingMode", "5", "-n", "com.example.app/.Main"),
            ShizukuAppAction.LaunchFreeform.command("com.example.app/.Main"))
        assertNull(ShizukuAppAction.LaunchFreeform.command("com.example.app/.Main; reboot"))
        assertEquals(listOf("am", "start", "--windowingMode", "5", "-n", "com.example.app/com.example.Main"),
            ShizukuAppAction.LaunchFreeform.command("com.example.app/com.example.Main"))
        assertNull(ShizukuAppAction.LaunchFreeform.command("com.example.app/..Main"))
    }
}
