package com.nanoassist.app.router

import com.nanoassist.app.model.SystemSettingTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceActionRouterTest {

    @Test
    fun flashlightOnOffToggleAndSos() {
        assertEquals(DeviceIntent.Flashlight(TorchAction.ON), DeviceActionRouter.parse("turn on flashlight"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.ON), DeviceActionRouter.parse("flash on"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.OFF), DeviceActionRouter.parse("turn off torch!"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.OFF), DeviceActionRouter.parse("light off"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.TOGGLE), DeviceActionRouter.parse("toggle flashlight"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.TOGGLE), DeviceActionRouter.parse("torch"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.SOS_ON), DeviceActionRouter.parse("SOS"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.SOS_ON), DeviceActionRouter.parse("blink flash"))
        assertEquals(DeviceIntent.Flashlight(TorchAction.SOS_OFF), DeviceActionRouter.parse("stop sos"))
    }

    @Test
    fun ignoresNonTorchFlashWords() {
        assertNull(DeviceActionRouter.parse("make flash cards for spanish"))
        assertNull(DeviceActionRouter.parse("how does flash memory work?"))
    }

    @Test
    fun searchesAppsContactsFilesAndWeb() {
        assertEquals(
            DeviceIntent.SearchApps("calculator", autoLaunchIfExact = true),
            DeviceActionRouter.parse("open calculator")
        )
        assertEquals(
            DeviceIntent.SearchApps("notes", autoLaunchIfExact = false),
            DeviceActionRouter.parse("find app notes")
        )
        assertEquals(
            DeviceIntent.SearchContacts("Mom"),
            DeviceActionRouter.parse("search contacts Mom")
        )
        assertEquals(
            DeviceIntent.SearchContacts("Dad"),
            DeviceActionRouter.parse("call Dad")
        )
        assertEquals(
            DeviceIntent.SearchFiles("resume"),
            DeviceActionRouter.parse("find file resume")
        )
        assertEquals(
            DeviceIntent.SearchFiles(""),
            DeviceActionRouter.parse("recent files")
        )
        assertEquals(
            DeviceIntent.WebSearch("weather in delhi"),
            DeviceActionRouter.parse("search web for weather in delhi")
        )
    }

    @Test
    fun parsesSettingsStatusTimersAndAlarms() {
        assertEquals(
            DeviceIntent.OpenSetting(SystemSettingTarget.WIFI),
            DeviceActionRouter.parse("open wifi settings")
        )
        assertEquals(
            DeviceIntent.OpenSetting(SystemSettingTarget.BLUETOOTH),
            DeviceActionRouter.parse("bluetooth settings")
        )
        assertEquals(DeviceIntent.DeviceStatus, DeviceActionRouter.parse("battery"))
        assertEquals(DeviceIntent.DeviceStatus, DeviceActionRouter.parse("how much free storage"))
        assertEquals(
            DeviceIntent.SetTimer(totalSeconds = 300, label = "NanoAssist Timer"),
            DeviceActionRouter.parse("set timer 5 minutes")
        )
        assertEquals(
            DeviceIntent.SetAlarm(hour24 = 19, minute = 30, label = "NanoAssist Alarm"),
            DeviceActionRouter.parse("set alarm 7:30 pm")
        )
        assertEquals(DeviceIntent.Help, DeviceActionRouter.parse("what can you do?"))
    }

    @Test
    fun routesConversationalQueriesToLlm() {
        assertNull(DeviceActionRouter.parse("Explain quantum computing simply"))
        assertNull(DeviceActionRouter.parse("Write a short thank you message"))
        assertNull(DeviceActionRouter.parse("Open a discussion about why the sky is blue"))
        assertTrue(DeviceActionRouter.parse("   ") == null)
    }
}
