package com.yaz.sms.core.link

import com.yaz.sms.core.update.StoreLink
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import java.security.MessageDigest

/**
 * Our readers, each by the registrable domains of the links it reads (PublicSuffix, never a piece of the host): a link
 * of theirs tapped in one of our apps opens in the reader when it is on the phone and signed with our certificate, and
 * the reader's page in Store is offered when it is missing. Since Android 12 a web link to a domain an app has not
 * verified goes to the browser, so without this a link never reaches the reader that declares it.
 *
 * The digests are the public SHA-256 of each reader's signing certificate, the ones Store pins (its our_certs.xml).
 * The check is androidx's PackageInfoCompat.hasSignatures with an exact match, a single signer:
 * https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/pm/PackageInfoCompat.java#hasSignatures
 * A debug build of a reader (".debug", signed with a debug key) counts only when this app is itself a debug build signed
 * alike, the rule Store's debug package follows in StoreLink.storePackage.
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
object OurReaders {

    /** A reader of ours: its name as users read it, its release package, the registrable domains it reads, its certificate's SHA-256. */
    class Reader(val name: String, val packageName: String, val domains: Set<String>, val certificate: String)

    /** The four readers, their certificates as Store pins them (upper case hex). */
    val readers = listOf(
        Reader("MTGA", "com.mtga.app", setOf("x.com", "twitter.com"), "BA03AB7DD2E037EA72478C6EBC3676E641DA5ADB642A9BEC13BC978D3D81F395"),
        Reader("Yiḍ", "com.yid.app", setOf("bsky.app"), "5D936F4EFA3E8DB62B9F60AA007B60E31A56B3FF906E1F1C9122FD6800DAF6B6"),
        Reader("LinkedOut", "com.linkedout.app", setOf("linkedin.com"), "2B47625E39D7B546C711BA4B2682D5CFA3CD08698A6F31517108A4620685D36D"),
        Reader("Frontr", "com.frontr.app", setOf("reddit.com"), "56853FE216B763A7E63B83B2881DB9502117960388A041236D54AC6E62B6EA1B")
    )

    /**
     * The reader of [url]'s site: its host's registrable domain (LinkWarnings.host gives the host in punycode, past any
     * name before an @) is one of a reader's domains. An https link only, the scheme the readers' links are opened in.
     */
    fun readerFor(url: String): Reader? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        val host = LinkWarnings.host(url) ?: return null
        val domain = PublicSuffix.registrable(host.encoded) ?: return null
        return readers.firstOrNull { domain in it.domains }
    }

    /** Whether [reader] is the app running this code, in its release or debug package. */
    fun isThisApp(context: Context, reader: Reader): Boolean = context.packageName.removeSuffix(".debug") == reader.packageName

    /** The packages to look for: the release one, and the debug one in a debug build only. */
    internal fun packages(packageName: String, debug: Boolean): List<String> =
        if (debug) listOf(packageName, "$packageName.debug") else listOf(packageName)

    /**
     * The package of [reader] that is installed and ours, or null. The release package must carry exactly our
     * certificate (hasSignatures, matchExact); in a debug build its debug package may instead be signed as this app is
     * (PackageManager.checkSignatures). Not installed: getSignatures throws NameNotFoundException, so null.
     */
    fun installedPackage(context: Context, reader: Reader, debug: Boolean = com.yaz.sms.BuildConfig.DEBUG): String? {
        val packageManager = context.packageManager
        val certificatesAndType = mapOf(StoreLink.hexBytes(reader.certificate) to PackageManager.CERT_INPUT_SHA256)
        return packages(reader.packageName, debug).firstOrNull { packageName ->
            runCatching {
                hasSignatures(packageManager, packageName, certificatesAndType, matchExact = true) ||
                    (packageName != reader.packageName &&
                        packageManager.checkSignatures(context.packageName, packageName) == PackageManager.SIGNATURE_MATCH)
            }.getOrDefault(false)
        }
    }

    /**
     * The intent that opens [packageName]'s page in Store, or null when Store is missing or not ours (StoreLink's own
     * check): Android's "App details", ACTION_SHOW_APP_INFO with EXTRA_PACKAGE_NAME, sent to Store's package alone.
     */
    fun storePage(context: Context, packageName: String): Intent? {
        val store = StoreLink.storePackage(context) ?: return null
        return Intent(Intent.ACTION_SHOW_APP_INFO)
            .setPackage(store)
            .putExtra(Intent.EXTRA_PACKAGE_NAME, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * The certificates a package is signed with, androidx's getSignatures from API 28 on (minSdk 31 here): the signers
     * of the APK when there are several, else the certificate and its history of rotations.
     * https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/pm/PackageInfoCompat.java#getSignatures
     * not ported: the GET_SIGNATURES branch below API 28 (every app of ours starts at 31)
     */
    internal fun getSignatures(packageManager: PackageManager, packageName: String): List<Signature> {
        @Suppress("DEPRECATION")
        val pkgInfo = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = pkgInfo.signingInfo ?: return emptyList()
        val array = if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
        // Framework code implies nullable/empty, although it may be impossible in practice.
        return array?.toList().orEmpty()
    }

    /**
     * androidx's hasSignatures: whether [packageName] is signed with the certificates of [certificatesAndType], raw
     * X.509 or SHA-256; with [matchExact] the package has those and no other. One change: androidx returns true after
     * the first certificate found; here every certificate asked must be found (the same answer for one certificate).
     * https://github.com/androidx/androidx/blob/androidx-main/core/core/src/main/java/androidx/core/content/pm/PackageInfoCompat.java#hasSignatures
     * not ported: hasMultipleSigners, hasSigningCertificate (androidx's Api28Impl wrappers, the platform's own calls are made directly)
     * not ported: longVersionCode (PackageInfoCompat's version code, not about signatures)
     */
    internal fun hasSignatures(
        packageManager: PackageManager,
        packageName: String,
        certificatesAndType: Map<ByteArray, Int>,
        matchExact: Boolean
    ): Boolean {
        // If empty is passed in, return false to prevent accidentally succeeding
        if (certificatesAndType.isEmpty()) return false
        val expectedCertBytes = certificatesAndType.keys
        for (bytes in expectedCertBytes) {
            when (val type = certificatesAndType.getValue(bytes)) {
                PackageManager.CERT_INPUT_RAW_X509, PackageManager.CERT_INPUT_SHA256 -> Unit
                else -> throw IllegalArgumentException("Unsupported certificate type $type when verifying $packageName")
            }
        }
        // getSignatures is called first to throw NameNotFoundException if necessary
        val signers = getSignatures(packageManager, packageName)
        if (!matchExact) {
            // If not matching exact, delegate to the API 28 PackageManager API for checking individual certificates.
            for (bytes in expectedCertBytes) {
                if (!packageManager.hasSigningCertificate(packageName, bytes, certificatesAndType.getValue(bytes))) return false
            }
            return true
        }
        // Fail if the query is larger than the actual set, or the size doesn't match and it should.
        if (signers.isEmpty() || certificatesAndType.size > signers.size || certificatesAndType.size != signers.size) return false
        val hasSha256 = certificatesAndType.containsValue(PackageManager.CERT_INPUT_SHA256)
        // Since the search does several array contains checks, cache the SHA256 digests here.
        val sha256Digests = if (hasSha256) signers.map { computeSHA256Digest(it.toByteArray()) } else emptyList()
        for (bytes in expectedCertBytes) {
            when (certificatesAndType.getValue(bytes)) {
                PackageManager.CERT_INPUT_RAW_X509 -> if (Signature(bytes) !in signers) return false
                PackageManager.CERT_INPUT_SHA256 -> if (!byteArrayContains(sha256Digests, bytes)) return false
            }
        }
        return true
    }

    private fun byteArrayContains(array: List<ByteArray>, expected: ByteArray): Boolean = array.any { it.contentEquals(expected) }

    // SHA256 is required since API level 1, so getInstance never fails here.
    private fun computeSHA256Digest(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA256").digest(bytes)
}
