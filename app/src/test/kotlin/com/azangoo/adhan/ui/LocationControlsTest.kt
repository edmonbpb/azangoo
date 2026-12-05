package com.azangoo.adhan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Location permission and fix failures need a visible row on both settings and the city picker.
 * These file-level guards keep the value views, translated messages, and shared policy wiring present.
 */
class LocationControlsTest {

    @Test
    fun settingRowExposesItsValue() {
        val layout = locate("src/main/res/layout/item_setting_switch.xml").readText()
        assertTrue(
            "item_setting_switch.xml has no @+id/setting_value view for the location status message",
            layout.contains("@+id/setting_value")
        )
    }

    @Test
    fun settingValueWrapsWithoutTruncation() {
        val nodes = parse(locate("src/main/res/layout/item_setting_switch.xml"))
            .getElementsByTagName("TextView")
        val value = (0 until nodes.length)
            .map { nodes.item(it) as Element }
            .first { it.getAttributeNS(ANDROID_NAMESPACE, "id") == "@+id/setting_value" }

        assertFalse(
            "setting_value still limits long place or status text to one line",
            value.hasAttributeNS(ANDROID_NAMESPACE, "maxLines")
        )
        assertFalse(
            "setting_value still truncates long place or status text with an ellipsis",
            value.hasAttributeNS(ANDROID_NAMESPACE, "ellipsize")
        )
    }

    @Test
    fun settingsUsesSharedLocationPolicyAndPositionRefresh() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt").readText()
        assertTrue(
            "SettingsPanelController.kt does not call positionLabel(, so its location status bypasses the shared policy",
            source.contains("positionLabel(")
        )
        assertTrue(
            "SettingsPanelController.kt does not call LocationController.updatePosition(, so its location state is not refreshed",
            source.contains("LocationController.updatePosition(")
        )
        assertTrue(
            "SettingsPanelController.kt does not give its location request its own gate",
            source.contains("requestGate = locationRequestGate")
        )
    }

    @Test
    fun settingsSavesRestoresAndResumesLocationWork() {
        assertLocationRecreationWiring(
            locate("src/main/kotlin/com/azangoo/adhan/ui/SettingsPanelController.kt").readText(),
            "SettingsPanelController.kt"
        )
    }

    @Test
    fun cityPickerExposesDeviceLocation() {
        val layout = locate("src/main/res/layout/activity_city_picker.xml").readText()
        assertTrue(
            "activity_city_picker.xml has no @+id/text_device_location view, so the device location cannot be shown",
            layout.contains("@+id/text_device_location")
        )
    }

    @Test
    fun cityPickerUsesSharedLocationPolicyAndPositionRefresh() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/ui/CityPickerActivity.kt").readText()
        assertTrue(
            "CityPickerActivity.kt does not call positionLabel(, so its location name bypasses the shared policy",
            source.contains("positionLabel(")
        )
        assertTrue(
            "CityPickerActivity.kt does not call LocationController.updatePosition(, so its location state is not refreshed",
            source.contains("LocationController.updatePosition(")
        )
        assertTrue(
            "CityPickerActivity.kt does not give its location request its own gate",
            source.contains("requestGate = locationRequestGate")
        )
    }

    @Test
    fun cityPickerSavesRestoresAndResumesLocationWork() {
        assertLocationRecreationWiring(
            locate("src/main/kotlin/com/azangoo/adhan/ui/CityPickerActivity.kt").readText(),
            "CityPickerActivity.kt"
        )
    }

    @Test
    fun successfulGpsFixReturnsMainResultAndKeepsPickerOpen() {
        val source = locate("src/main/kotlin/com/azangoo/adhan/ui/CityPickerActivity.kt").readText()
        val fixSource = source.substringAfter("private fun requestLocationFix()")
            .substringBefore("\n    override fun onDestroy()")
        val successBlock = Regex(
            """if\s*\(position\s*!=\s*null\)\s*\{[^{}]*setResult\(RESULT_OK,\s*Intents\.main\(this\)\)[^{}]*\}""",
            RegexOption.DOT_MATCHES_ALL
        ).find(fixSource)

        assertTrue(
            "CityPickerActivity.kt does not return RESULT_OK with Intents.main(this) after a successful GPS fix",
            successBlock != null
        )
        assertFalse(
            "CityPickerActivity.kt closes the picker before the detected place name can be shown",
            fixSource.contains("finish()")
        )
    }

    @Test
    fun locationStatusMessagesExistInBothLanguages() {
        val required = listOf("location_finding", "location_permission_needed", "location_fix_failed")
        val files = listOf(
            "values/strings.xml",
            "values-fa/strings.xml"
        ).map { locate("src/main/res/$it") }
        val missingByFile = LinkedHashMap<String, List<String>>()
        for (file in files) {
            val nodes = parse(file).getElementsByTagName("string")
            val declared = HashSet<String>()
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as? Element ?: continue
                declared.add(element.getAttribute("name"))
            }
            val missing = required.filterNot { it in declared }
            if (missing.isNotEmpty()) missingByFile[file.parentFile.name] = missing
        }
        assertTrue("Location status messages missing by resource folder: $missingByFile", missingByFile.isEmpty())
    }

    private fun assertLocationRecreationWiring(source: String, fileName: String) {
        assertTrue(
            "$fileName does not save the in-flight location flag",
            source.contains("fun onSaveInstanceState(") &&
                source.contains("outState.putBoolean(STATE_FINDING_LOCATION, findingLocation)")
        )
        assertTrue(
            "$fileName does not save the pending location-permission request id",
            source.contains(
                "outState.putLong(STATE_LOCATION_PERMISSION_REQUEST_ID, locationPermissionRequestId)"
            )
        )
        val create = if (source.contains("override fun onCreate(")) {
            source.substringAfter("override fun onCreate(", "")
                .substringBefore("\n    override fun onSaveInstanceState(")
        } else {
            source.substringAfter("fun initIfNeeded(", "")
                .substringBefore("\n    fun onResume(")
        }
        assertTrue(
            "$fileName does not restore and then consider resuming its location work",
            create.contains("restoreLocationState(savedInstanceState)") &&
                create.contains("resumeLocationFixIfNeeded()")
        )
        val restore = source.substringAfter("private fun restoreLocationState(", "")
            .substringBefore("\n    private fun resumeLocationFixIfNeeded(")
        assertTrue(
            "$fileName does not restore findingLocation and the permission request id",
            restore.contains("getBoolean(STATE_FINDING_LOCATION, false)") &&
                restore.contains("getLong(") &&
                restore.contains("STATE_LOCATION_PERMISSION_REQUEST_ID, 0L")
        )
        assertTrue(
            "$fileName does not restore the pending permission request state",
            restore.contains("locationPermissionRequests.begin(locationPermissionRequestId)")
        )
        val resume = source.substringAfter("private fun resumeLocationFixIfNeeded(")
            .substringBefore("\n    override fun")
            .substringBefore("\n    fun ")
            .substringBefore("\n    /**")
        assertTrue(
            "$fileName resumes without checking GPS mode, permission, and a pending prompt",
            resume.contains("settings.locationMode != SettingsStore.MODE_GPS") &&
                (resume.contains("LocationController.hasPermission(this)") ||
                    resume.contains("LocationController.hasPermission(activity)")) &&
                resume.contains("locationPermissionRequestId != 0L") &&
                resume.contains("requestLocationFix()")
        )
    }

    private fun parse(file: File): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://apache.org/xml/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/external-parameter-entities", false) }
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        return factory.newDocumentBuilder().parse(file)
    }

    /** Same upward walk as the other source guards, covering the app/ and repository working directories. */
    private fun locate(suffix: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, suffix)
            if (direct.exists()) return direct
            val nested = File(dir, "app/$suffix")
            if (nested.exists()) return nested
            dir = dir.parentFile
        }
        throw AssertionError("Could not locate $suffix from ${File("").absolutePath}")
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
