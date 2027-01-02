package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.ThemeMode
import com.galaxyrio.gracelauncher.platform.shizuku.ShizukuAppAction
import com.galaxyrio.gracelauncher.platform.voice.VoiceAction
import com.galaxyrio.gracelauncher.platform.voice.VoiceAiClient
import com.galaxyrio.gracelauncher.platform.voice.parseLocalVoiceCommand
import com.galaxyrio.gracelauncher.platform.voice.parseVoiceActionJson
import com.galaxyrio.gracelauncher.platform.voice.VoiceProviders
import com.galaxyrio.gracelauncher.platform.voice.bestVoiceAlternative
import com.galaxyrio.gracelauncher.platform.voice.voiceProviderForBaseUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class VoiceActionsTest {
    @Test fun aiJsonClosedList() {
        assertEquals(VoiceAction.OpenApp("WhatsApp"),
            parseVoiceActionJson("""{"action":"open_app","app":"WhatsApp"}"""))
        assertEquals(VoiceAction.OpenAppFreeform("WhatsApp"),
            parseVoiceActionJson("""{"action":"open_app_freeform","app":"WhatsApp"}"""))
        assertEquals(VoiceAction.SetWallpaperGradient("#112233", "#445566"),
            parseVoiceActionJson("""{"action":"set_wallpaper_gradient","from":"#112233","to":"#445566"}"""))
        assertEquals(VoiceAction.SetTheme(ThemeMode.Dark),
            parseVoiceActionJson("""{"action":"set_theme","mode":"dark"}"""))
        assertEquals(VoiceAction.SetFeed(true, 30),
            parseVoiceActionJson("""{"action":"set_feed","enabled":true,"interval_minutes":30}"""))
        assertEquals(VoiceAction.Shizuku(ShizukuAppAction.Freeze, "TikTok"),
            parseVoiceActionJson("""{"action":"shizuku","operation":"freeze","app":"TikTok"}"""))
    }

    @Test fun aiJsonRejectsOutsideListAndBadValues() {
        assertEquals(VoiceAction.Unknown, parseVoiceActionJson("""{"action":"run_shell","cmd":"rm -rf /"}"""))
        assertEquals(VoiceAction.Unknown, parseVoiceActionJson("""{"action":"set_wallpaper_color","color":"blue"}"""))
        assertEquals(VoiceAction.Unknown, parseVoiceActionJson("""{"action":"set_feed","interval_minutes":7}"""))
        assertEquals(VoiceAction.Unknown, parseVoiceActionJson("not json"))
        assertEquals(VoiceAction.Unknown, parseVoiceActionJson("""{"action":"open_app"}"""))
    }

    @Test fun localRulesSpanish() {
        assertEquals(VoiceAction.OpenApp("whatsapp"), parseLocalVoiceCommand("Abre WhatsApp"))
        assertEquals(VoiceAction.OpenAppFreeform("whatsapp"),
            parseLocalVoiceCommand("abre WhatsApp en ventana emergente"))
        assertEquals(VoiceAction.OpenAppFreeform("whatsapp"),
            parseLocalVoiceCommand("abre WhatsApp en pequeño"))
        assertEquals(VoiceAction.SetTheme(ThemeMode.Dark), parseLocalVoiceCommand("pon el tema oscuro"))
        assertEquals(VoiceAction.SetWallpaperColor("#1565C0"), parseLocalVoiceCommand("fondo azul"))
        assertEquals(VoiceAction.WallpaperDarker, parseLocalVoiceCommand("fondo más oscuro"))
        assertEquals(VoiceAction.SetFeed(null, 30), parseLocalVoiceCommand("feed cada 30 minutos"))
        assertEquals(VoiceAction.SetFeed(false, null), parseLocalVoiceCommand("desactiva el feed"))
        assertEquals(VoiceAction.SetFeed(true, null), parseLocalVoiceCommand("activa el feed"))
        assertEquals(VoiceAction.SetAnimations(false), parseLocalVoiceCommand("desactiva las animaciones"))
        assertEquals(VoiceAction.Uninstall("tiktok"), parseLocalVoiceCommand("desinstala TikTok"))
        assertEquals(VoiceAction.Shizuku(ShizukuAppAction.Freeze, "tiktok"),
            parseLocalVoiceCommand("congela TikTok"))
        assertEquals(VoiceAction.Unknown, parseLocalVoiceCommand("cuéntame un chiste"))
    }

    @Test fun localRulesNaturalPhrasing() {
        // The exact phrasing Maik used that failed before.
        assertEquals(VoiceAction.OpenLauncherSettings, parseLocalVoiceCommand("ir a ajustes"))
        assertEquals(VoiceAction.OpenLauncherSettings, parseLocalVoiceCommand("llévame a ajustes"))
        assertEquals(VoiceAction.OpenLauncherSettings, parseLocalVoiceCommand("quiero entrar en la configuración"))
        assertEquals(VoiceAction.OpenLauncherSettings, parseLocalVoiceCommand("abre los ajustes"))
        assertEquals(VoiceAction.OpenApp("whatsapp"), parseLocalVoiceCommand("quiero abrir WhatsApp"))
        assertEquals(VoiceAction.OpenApp("whatsapp"), parseLocalVoiceCommand("ponme WhatsApp, por favor"))
        assertEquals(VoiceAction.OpenApp("whatsapp"), parseLocalVoiceCommand("entra en WhatsApp"))
        assertEquals(VoiceAction.SetTheme(ThemeMode.Dark), parseLocalVoiceCommand("pon el tema oscuro"))
        assertEquals(VoiceAction.Uninstall("tiktok"), parseLocalVoiceCommand("quita TikTok"))
        assertEquals(VoiceAction.SetFeed(false, null), parseLocalVoiceCommand("quita el feed"))
        assertEquals(VoiceAction.SetAnimations(false), parseLocalVoiceCommand("quita las animaciones"))
        assertEquals(VoiceAction.Search("fotos del cumpleaños"),
            parseLocalVoiceCommand("búscame fotos del cumpleaños"))
        assertEquals(VoiceAction.Shizuku(ShizukuAppAction.ForceStop, "tiktok"),
            parseLocalVoiceCommand("cierra TikTok"))
    }

    @Test fun museCommandAndAlternatives() {
        assertEquals(VoiceAction.SendToMuse("añademe esto a la lista"),
            parseLocalVoiceCommand("Muse, añádeme esto a la lista"))
        assertEquals("ir a ajustes",
            bestVoiceAlternative(listOf("ir ajustes", "ir a ajustes")))
        assertEquals("lo que sea", bestVoiceAlternative(listOf("lo que sea", "otra cosa")))
    }

    @Test fun providersHaveModelsAndMatchBaseUrl() {
        // Gemini first: it is the free-tier provider, so it leads the picker.
        assertEquals(listOf("gemini", "openai", "claude"), VoiceProviders.map { it.id })
        VoiceProviders.forEach { provider ->
            assertTrue(provider.baseUrl.startsWith("https://"))
            assertTrue(provider.models.isNotEmpty())
            assertEquals(provider, voiceProviderForBaseUrl(provider.baseUrl + "/"))
        }
        assertEquals(null, voiceProviderForBaseUrl("https://example.com/v1"))
    }

    @Test fun aiEndpointRejectsPublicCleartextAndMalformedUrls() {
        listOf("https://api.openai.com/v1", "http://192.168.2.10:8080/v1",
            "http://10.0.0.1/v1", "http://172.16.0.1/v1", "http://172.31.0.1/v1",
            "http://localhost:8080", "http://127.0.0.1:8080", "http://[::1]:8080")
            .forEach { assertTrue(it, VoiceAiClient.isAllowedBaseUrl(it)) }
        listOf("http://10.example.com", "http://192.168.example.com",
            "http://172.15.0.1", "http://172.32.0.1", "http://8.8.8.8",
            "http://10.0.0.999", "http://10.00.0.1", "https://user@example.com",
            "https://example.com/v1?key=x", "https://example.com/#fragment",
            "https://example.com:99999", "file:///tmp/test", "https:///v1")
            .forEach { assertFalse(it, VoiceAiClient.isAllowedBaseUrl(it)) }
    }

    @Test fun destructiveActionsNeedConfirmation() {
        assertTrue(VoiceAction.Uninstall("x").needsConfirmation)
        assertTrue(VoiceAction.Shizuku(ShizukuAppAction.Freeze, "x").needsConfirmation)
        assertTrue(VoiceAction.Shizuku(ShizukuAppAction.ClearCache, "x").needsConfirmation)
    }
}
