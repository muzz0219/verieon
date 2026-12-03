package com.mozammil.verieon.data.innertube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Client-config parser + signature tests (Slice F, ARCHITECTURE.md §6.1.1).
 * The bundled `clients.json` must always parse to the same 7 identities
 * in the verified chain order — a regression here silently breaks
 * playback, so the test pins the names, order, versions and hosts.
 */
class ClientConfigTest {

    private fun fixtureText(name: String): String =
        javaClass.classLoader
            ?.getResourceAsStream("fixtures/$name")
            ?.bufferedReader()?.readText()
            ?: error("missing fixture $name")

    private fun minimalClient(name: String = "VISIONOS") = """
        {"name":"$name","version":"1.02","numericId":"101",
         "userAgent":"TestAgent/1.0","host":"music.youtube.com",
         "musicEndpoint":true}
    """.trimIndent()

    @Test
    fun bundledConfigParsesToSevenIdentitiesInOrder() {
        val doc = ClientConfigParser
            .parseDocument(fixtureText("clients.json"))
            .getOrThrow()

        assertEquals(
            listOf(
                "VISIONOS", "ANDROID_VR", "IOS_PRODUCER", "TVHTML5",
                "ANDROID", "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "WEB_REMIX",
            ),
            doc.clients.map { it.name },
        )
        // The bundled file and the in-code fallback must never drift apart.
        assertEquals(BuiltInClients.DEFAULT.map { it.name }, doc.clients.map { it.name })
        assertEquals(
            BuiltInClients.DEFAULT.map { it.version },
            doc.clients.map { it.version },
        )
        assertEquals(
            BuiltInClients.DEFAULT.map { it.numericId },
            doc.clients.map { it.numericId },
        )
        assertEquals(
            BuiltInClients.DEFAULT.map { it.host },
            doc.clients.map { it.host },
        )
        assertNull(doc.update)
    }

    @Test
    fun updateObjectParsesWhenPresent() {
        val doc = ClientConfigParser.parseDocument(
            """{"version":2,"clients":[${minimalClient()}],
               "update":{"versionCode":2,"versionName":"1.1",
                         "apkUrl":"https://example.com/octave-1.1.apk",
                         "notes":"Fixes playback"}}""",
        ).getOrThrow()
        val update = doc.update
        require(update != null)
        assertEquals(2, update.versionCode)
        assertEquals("1.1", update.versionName)
        assertEquals("https://example.com/octave-1.1.apk", update.apkUrl)
        assertEquals("Fixes playback", update.notes)
    }

    @Test
    fun hostOutsideAllowlistIsRejected() {
        val result = ClientConfigParser.parseDocument(
            """{"clients":[{"name":"BAD","version":"1","numericId":"1",
               "userAgent":"x","host":"evil.example.com"}]}""",
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun tooManyClientsAreRejected() {
        val clients = (1..13).joinToString(",") { minimalClient("C$it") }
        val result = ClientConfigParser.parseDocument("""{"clients":[$clients]}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun missingRequiredFieldIsRejected() {
        val result = ClientConfigParser.parseDocument(
            """{"clients":[{"name":"VISIONOS","version":"1.02",
               "numericId":"101","host":"music.youtube.com"}]}""",
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun nonDigitNumericIdIsRejected() {
        val result = ClientConfigParser.parseDocument(
            """{"clients":[{"name":"VISIONOS","version":"1.02",
               "numericId":"10a","userAgent":"x","host":"music.youtube.com"}]}""",
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun duplicateClientNamesAreRejected() {
        val result = ClientConfigParser.parseDocument(
            """{"clients":[${minimalClient()},${minimalClient()}]}""",
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun badUpdateObjectIsRejected() {
        val noVersionCode = ClientConfigParser.parseDocument(
            """{"clients":[${minimalClient()}],
               "update":{"versionCode":0,"versionName":"1.1",
                         "apkUrl":"https://example.com/x.apk"}}""",
        )
        assertTrue(noVersionCode.isFailure)

        val httpApk = ClientConfigParser.parseDocument(
            """{"clients":[${minimalClient()}],
               "update":{"versionCode":2,"versionName":"1.1",
                         "apkUrl":"http://example.com/x.apk"}}""",
        )
        assertTrue(httpApk.isFailure)
    }

    @Test
    fun emptyDocumentIsRejected() {
        assertTrue(ClientConfigParser.parseDocument("{}").isFailure)
        assertTrue(ClientConfigParser.parseDocument("not json").isFailure)
    }

    // -- ECDSA P-256 signature verification --------------------------------

    private fun generateKeyPair() =
        KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()

    private fun publicKeyPem(keyPair: java.security.KeyPair): String {
        val body = Base64.getMimeEncoder(64, "\n".toByteArray())
            .encodeToString(keyPair.public.encoded)
        return "-----BEGIN PUBLIC KEY-----\n$body\n-----END PUBLIC KEY-----\n"
    }

    private fun sign(payload: ByteArray, keyPair: java.security.KeyPair): String {
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(payload)
        return Base64.getEncoder().encodeToString(signer.sign())
    }

    @Test
    fun validSignatureVerifies() {
        val keyPair = generateKeyPair()
        val payload = """{"version":1,"clients":[${minimalClient()}]}""".toByteArray()
        assertTrue(
            ClientConfigParser.verifySignature(
                payload,
                sign(payload, keyPair),
                publicKeyPem(keyPair),
            ),
        )
    }

    @Test
    fun tamperedPayloadFailsVerification() {
        val keyPair = generateKeyPair()
        val payload = """{"version":1,"clients":[${minimalClient()}]}""".toByteArray()
        val signature = sign(payload, keyPair)
        val tampered = """{"version":2,"clients":[${minimalClient()}]}""".toByteArray()
        assertFalse(ClientConfigParser.verifySignature(tampered, signature, publicKeyPem(keyPair)))
    }

    @Test
    fun signatureFromAnotherKeyFailsVerification() {
        val keyPair = generateKeyPair()
        val otherKeyPair = generateKeyPair()
        val payload = """{"version":1,"clients":[${minimalClient()}]}""".toByteArray()
        assertFalse(
            ClientConfigParser.verifySignature(
                payload,
                sign(payload, keyPair),
                publicKeyPem(otherKeyPair),
            ),
        )
    }

    @Test
    fun malformedSignatureOrKeyNeverThrows() {
        val keyPair = generateKeyPair()
        val payload = "payload".toByteArray()
        assertFalse(ClientConfigParser.verifySignature(payload, "!!!not-base64!!!", publicKeyPem(keyPair)))
        assertFalse(ClientConfigParser.verifySignature(payload, sign(payload, keyPair), "garbage"))
        assertFalse(ClientConfigParser.verifySignature(payload, "", ""))
    }
}

/** Rollback counter (Slice F): roll back after N consecutive failures. */
class PlaybackFailureTrackerTest {

    @Test
    fun tripsExactlyAtThresholdAndResets() {
        val tracker = PlaybackFailureTracker(threshold = 3)
        assertFalse(tracker.recordFailure())
        assertFalse(tracker.recordFailure())
        assertTrue(tracker.recordFailure())
        // After the trip the counter is back at zero.
        assertEquals(0, tracker.failures())
        assertFalse(tracker.recordFailure())
    }

    @Test
    fun successResetsTheCounter() {
        val tracker = PlaybackFailureTracker(threshold = 3)
        assertFalse(tracker.recordFailure())
        assertFalse(tracker.recordFailure())
        tracker.recordSuccess()
        assertEquals(0, tracker.failures())
        assertFalse(tracker.recordFailure())
        assertFalse(tracker.recordFailure())
        assertTrue(tracker.recordFailure())
    }
}
