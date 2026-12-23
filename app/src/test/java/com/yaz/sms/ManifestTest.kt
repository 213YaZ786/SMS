package com.yaz.sms

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.Telephony
import android.telecom.ConnectionService
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.util.Properties
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.w3c.dom.Element
import org.xmlpull.v1.XmlPullParser

// requests.md point 38, read in the merged manifest as Store's ManifestTest reads it (the Android Gradle plugin names the file in
// com/android/tools/test_config.properties, android_merged_manifest; the release one beside it once build.sh has built it):
// https://github.com/213YaZ786/Store/blob/main/app/src/test/java/com/yaz/store/ManifestTest.kt
// enforceIntentFilter and no backup on the application, Store's door and Advanced Protection's permission in the release and
// debug manifests. Then each explicit intent our apps and the system send to an exported component of SMS goes through Android 16's
// own decision, SaferIntentUtils.enforceIntentFilterMatchingWithIntentMatchingFlags (enforceIntentFilter set, allowNullAction not:
// an intent without an action, or one matching none of the component's filters, is blocked), whose match is
// IntentResolver.intentMatchesFilter (IntentFilter.match on the action, the type, the scheme, the data and the categories):
// https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/services/core/java/com/android/server/pm/SaferIntentUtils.java#enforceIntentFilterMatchingWithIntentMatchingFlags
// https://github.com/LineageOS/android_frameworks_base/blob/lineage-23.0/services/core/java/com/android/server/IntentResolver.java#intentMatchesFilter
// The filters are built from the manifest with IntentFilter's own adders; Robolectric runs IntentFilter's real code. SMS's own intents
// and PendingIntents (notifications, shortcuts, bubbles, reports) are not checked by Android (isSameApp), nor the system's.
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [36])
class ManifestTest {

    private val android = "http://schemas.android.com/apk/res/android"

    private fun mergedPath(): String {
        val props = Properties()
        val stream = javaClass.classLoader!!.getResourceAsStream("com/android/tools/test_config.properties")
        assertNotNull("test_config.properties missing", stream)
        stream!!.use { props.load(it) }
        return props.getProperty("android_merged_manifest")
    }

    private fun parse(file: File): Element {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun merged(): Element = parse(File(mergedPath()))

    // The release build's merged manifest when build.sh has built it, else null (Store's release test).
    private fun release(): Element? {
        val debug = mergedPath()
        val build = debug.substring(0, debug.indexOf("/build/") + "/build/".length)
        val file = File(build, "intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml")
        return if (file.isFile) parse(file) else null
    }

    private fun Element.attr(name: String): String = getAttributeNS(android, name)

    private fun Element.children(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun Element.application(): Element = children("application").single()

    private fun Element.usesPermissions(): Set<String> = children("uses-permission").map { it.attr("name") }.toSet()

    private fun Element.queriedPackages(): Set<String> =
        children("queries").flatMap { it.children("package") }.map { it.attr("name") }.toSet()

    private fun Element.component(name: String): Element =
        listOf("activity", "service", "receiver").flatMap { application().children(it) }.single { it.attr("name") == name }

    // The <intent-filter>s of a component as IntentFilters: each <data> adds its scheme, its authority and its type, as the
    // package parser adds them.
    private fun Element.filters(): List<IntentFilter> = children("intent-filter").map { xml ->
        IntentFilter().apply {
            xml.children("action").forEach { addAction(it.attr("name")) }
            xml.children("category").forEach { addCategory(it.attr("name")) }
            xml.children("data").forEach { data ->
                data.attr("scheme").takeIf { it.isNotEmpty() }?.let { addDataScheme(it) }
                data.attr("host").takeIf { it.isNotEmpty() }?.let { addDataAuthority(it, data.attr("port").ifEmpty { null }) }
                data.attr("mimeType").takeIf { it.isNotEmpty() }?.let { addDataType(it) }
            }
        }
    }

    // IntentResolver.intentMatchesFilter: IntentFilter.match on what the intent carries.
    private fun intentMatchesFilter(filter: IntentFilter, intent: Intent, resolvedType: String?): Boolean =
        filter.match(intent.action, resolvedType, intent.scheme, intent.data, intent.categories, "ManifestTest") >= 0

    // enforceIntentFilterMatchingWithIntentMatchingFlags for one component, enforceIntentFilter on and allowNullAction off: a
    // component with no filter is not checked; else a null action or no matching filter blocks the intent.
    private fun blockIntent(filters: List<IntentFilter>, intent: Intent, resolvedType: String? = intent.type): Boolean {
        if (filters.isEmpty()) return false
        val hasNullAction = intent.action == null
        val intentMatchesComponent = filters.any { intentMatchesFilter(it, intent, resolvedType) }
        return hasNullAction || !intentMatchesComponent
    }

    @Test
    fun `the application enforces intent filters and keeps no backup`() {
        listOfNotNull(merged(), release()).forEach { manifest ->
            val application = manifest.application()
            assertEquals("enforceIntentFilter", application.attr("intentMatchingFlags"))
            assertEquals("false", application.attr("allowBackup"))
            assertTrue(application.attr("dataExtractionRules").isNotEmpty())
            assertEquals("", application.attr("fullBackupContent"))
            assertEquals("sync", application.attr("memtagMode"))
        }
    }

    // StoreLink's header: Store's DOOR permission and Store in the queries, the debug Store's in the debug build only; Advanced
    // Protection's permission, which isAdvancedProtectionEnabled requires.
    @Test
    fun `Store's door and Advanced Protection in the debug manifest`() {
        val debug = merged()
        val permissions = debug.usesPermissions()
        assertTrue("com.yaz.store.permission.DOOR" in permissions)
        assertTrue("com.yaz.store.debug.permission.DOOR" in permissions)
        assertTrue("android.permission.QUERY_ADVANCED_PROTECTION_MODE" in permissions)
        val packages = debug.queriedPackages()
        assertTrue("com.yaz.store" in packages)
        assertTrue("com.yaz.store.debug" in packages)
    }

    @Test
    fun `the release manifest when built has Store's door and no debug Store`() {
        val release = release() ?: return
        val permissions = release.usesPermissions()
        assertTrue("com.yaz.store.permission.DOOR" in permissions)
        assertFalse("com.yaz.store.debug.permission.DOOR" in permissions)
        assertTrue("android.permission.QUERY_ADVANCED_PROTECTION_MODE" in permissions)
        val packages = release.queriedPackages()
        assertTrue("com.yaz.store" in packages)
        assertFalse("com.yaz.store.debug" in packages)
    }

    // requests.md point 42: the debug sisters' permissions, providers and packages live in the debug manifest only, as Store's
    // debug door (https://github.com/213YaZ786/Store/blob/main/app/src/main/AndroidManifest.xml#DOOR); read as Store's release
    // test reads the release manifest when built, and the main manifest beside it:
    // https://github.com/213YaZ786/Store/blob/main/app/src/test/java/com/yaz/store/ManifestTest.kt#L78-L98
    @Test
    fun `the main and release manifests name no debug permission, package or authority`() {
        val debug = mergedPath()
        val build = File(debug.substring(0, debug.indexOf("/build/") + "/build/".length)).absoluteFile
        val main = File(build.parentFile, "src/main/AndroidManifest.xml")
        assertTrue("$main missing", main.isFile)
        listOfNotNull(parse(main), release()).forEach { manifest ->
            val authorities = manifest.children("queries").flatMap { it.children("provider") }.map { it.attr("authorities") }
            val names = manifest.usesPermissions() + manifest.queriedPackages() + authorities
            assertEquals(emptyList<String>(), names.filter { ".debug" in it })
        }
    }

    // Who sends what to an exported component of SMS from outside: launchers and Store (MAIN, LAUNCHER), Contacts (SHOW_KEYS,
    // SENDTO), Dialer (SENDTO, its missed call's Message), Files (SHOW_MESSAGE, extras only), the share sheet (SEND, SEND_MULTIPLE
    // with their type), a camera or a browser (an invite's link), and the system (SMS_DELIVER, WAP_PUSH_DELIVER, the invite's data
    // SMS, Telecom's RESPOND_VIA_MESSAGE and its ConnectionService).
    private fun sent(): List<Pair<String, Intent>> {
        val main = "com.yaz.sms.MainActivity"
        val number = Uri.fromParts("smsto", "+33612345678", null)
        return listOf(
            main to Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            main to Intent("com.yaz.sms.action.SHOW_KEYS", number),
            main to Intent("com.yaz.sms.action.SHOW_MESSAGE").putExtra("thread", 2L).putExtra("message", "sms/7"),
            main to Intent(Intent.ACTION_SENDTO, number),
            main to Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode("+33612345678") + "," + Uri.encode("+4915112345678"))),
            main to Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Hello"),
            main to Intent(Intent.ACTION_SEND).setType("image/jpeg"),
            main to Intent(Intent.ACTION_SEND).setType("text/x-vcard"),
            main to Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*"),
            main to Intent(Intent.ACTION_VIEW, Uri.parse("https://i.delta.chat/#ABCDEF&v=3")).addCategory(Intent.CATEGORY_BROWSABLE),
            "com.yaz.sms.core.sms.SmsReceiver" to Intent(Telephony.Sms.Intents.SMS_DELIVER_ACTION),
            "com.yaz.sms.core.sms.MmsReceiver" to Intent(Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION).setType("application/vnd.wap.mms-message"),
            "com.yaz.sms.core.chat.InviteReceiver" to Intent(Telephony.Sms.Intents.DATA_SMS_RECEIVED_ACTION, Uri.parse("sms://localhost:18471")),
            "com.yaz.sms.core.sms.QuickReplyService" to Intent(TelephonyManager.ACTION_RESPOND_VIA_MESSAGE, number),
            "com.yaz.sms.core.call.ChatConnectionService" to Intent(ConnectionService.SERVICE_INTERFACE),
            // Dialer's encrypted call (requests.md point 72).
            "com.yaz.sms.core.call.EncryptedCallActivity" to Intent("com.yaz.sms.action.ENCRYPTED_CALL", number).putExtra("video", true)
        )
    }

    @Test
    fun `every intent sent to SMS from outside passes its component's filters`() {
        val manifest = merged()
        sent().forEach { (name, intent) ->
            assertFalse("$name refuses $intent", blockIntent(manifest.component(name).filters(), intent))
        }
    }

    // Every exported component of SMS with a filter is in the list above, so a new one is checked too.
    @Test
    fun `every exported component with a filter is reached`() {
        val application = merged().application()
        val exported = listOf("activity", "activity-alias", "service", "receiver").flatMap { application.children(it) }
            .filter { it.attr("exported") == "true" && it.attr("name").startsWith("com.yaz.sms.") && it.children("intent-filter").isNotEmpty() }
            .map { it.attr("name") }.toSet()
        assertEquals(exported, sent().map { it.first }.toSet())
    }

    // What Android 16 turns away: an explicit intent without an action, an action no filter has, and the app's own THREAD action
    // from another app (SMS's notifications and its shortcuts send it as SMS itself, which is not checked).
    @Test
    fun `an intent without its filter's action is blocked`() {
        val filters = merged().component("com.yaz.sms.MainActivity").filters()
        assertTrue(blockIntent(filters, Intent()))
        assertTrue(blockIntent(filters, Intent("com.yaz.sms.THREAD").putExtra("thread", 2L)))
        assertTrue(blockIntent(filters, Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/"))))
        assertTrue(blockIntent(filters, Intent(Intent.ACTION_SEND).setType("application/pdf")))
    }

    // No backup leaves the phone: every domain excluded from the cloud backup and from a device-to-device transfer, nothing
    // included, as Element X's rules (AGPL-3.0):
    // https://github.com/element-hq/element-x-android/blob/develop/app/src/main/res/xml/data_extraction_rules.xml
    @Test
    fun `the data extraction rules exclude everything`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = context.resources.getXml(R.xml.data_extraction_rules)
        val excluded = mutableMapOf<String, MutableSet<String>>()
        var section = ""
        var included = 0
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "cloud-backup", "device-transfer" -> section = parser.name
                "include" -> included++
                "exclude" -> {
                    assertEquals(".", parser.getAttributeValue(null, "path"))
                    excluded.getOrPut(section) { mutableSetOf() } += parser.getAttributeValue(null, "domain")
                }
            }
        }
        assertEquals(0, included)
        val every = setOf("root", "file", "database", "sharedpref", "external")
        assertEquals(every, excluded["cloud-backup"])
        assertEquals(every, excluded["device-transfer"])
    }
}
