package com.mozammil.verieon.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/**
 * Signing-key fingerprint (Slice F, Rule 0.9). The Diagnostics
 * screen shows the first 16 chars of the SHA-256 of the signing
 * certificate — that proves which key signed the build. Two builds
 * with the same fingerprint install over each other; a different
 * fingerprint means an uninstall is needed.
 *
 * Also used by the in-app updater (T26): a downloaded APK is
 * installed only when its signers match the installed app's.
 */
object SigningInfo {
    /** Lowercase hex SHA-256. Pure — unit-tested on the JVM. */
    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** First 16 chars of the installed app's signing-cert SHA-256. */
    fun signingFingerprint(context: Context): String =
        runCatching {
            val signers = signingCertBytes(context, context.packageName)
            signers.firstOrNull()?.let { sha256Hex(it).take(16) }
        }.getOrNull() ?: "unknown"

    /** SHA-256 of every signer of the installed app. */
    fun installedSignerHashes(context: Context): Set<String> =
        runCatching {
            signingCertBytes(context, context.packageName)
                .map { sha256Hex(it) }.toSet()
        }.getOrDefault(emptySet())

    /** SHA-256 of every signer of an APK file on disk. */
    fun apkSignerHashes(context: Context, apkPath: String): Set<String> =
        runCatching {
            val info = context.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.GET_SIGNING_CERTIFICATES,
            ) ?: return emptySet()
            val signingInfo = info.signingInfo ?: return emptySet()
            val signers = signingInfo.apkContentsSigners
                ?: signingInfo.signingCertificateHistory
                ?: return emptySet()
            signers.map { sha256Hex(it.toByteArray()) }.toSet()
        }.getOrDefault(emptySet())

    /**
     * True when the APK's signers are exactly the installed app's
     * signers (T26). A mismatch means the file was not built with
     * the Slice F key — the updater refuses to install it.
     */
    fun apkMatchesInstalled(context: Context, apkPath: String): Boolean {
        val installed = installedSignerHashes(context)
        if (installed.isEmpty()) return false
        val apk = apkSignerHashes(context, apkPath)
        return apk.isNotEmpty() && apk == installed
    }

    private fun signingCertBytes(context: Context, packageName: String): List<ByteArray> {
        val info = context.packageManager.getPackageInfo(
            packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        val signingInfo = info.signingInfo ?: return emptyList()
        val signers = signingInfo.apkContentsSigners
            ?: signingInfo.signingCertificateHistory
            ?: return emptyList()
        return signers.map { it.toByteArray() }
    }
}
