package dev.ribod.storestudio.core.publish.appstore

import dev.ribod.storestudio.core.publish.PemPrivateKeyParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class AppStoreConnectJwtTest {

    @get:Rule
    val tempDir: TemporaryFolder = TemporaryFolder()

    private val ecKeyPair by lazy {
        KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
    }

    private fun ecPem(escapedNewlines: Boolean = false): String {
        val body = Base64.getEncoder().encodeToString(ecKeyPair.private.encoded)
        val sep = if (escapedNewlines) "\\n" else "\n"
        return "-----BEGIN PRIVATE KEY-----$sep$body$sep-----END PRIVATE KEY-----"
    }

    @Test
    fun generatesVerifiableEs256JwtWith64ByteP1363Signature() {
        val token = AppStoreConnectJwt.generateToken(
            keyId = "KEY123",
            issuerId = "ISSUER456",
            privateKeyPemOrPath = ecPem(),
            expirationSeconds = 1200L,
            nowSeconds = 1_700_000_000L,
        )

        val parts = token.split('.')
        assertEquals(3, parts.size)

        val header = String(Base64.getUrlDecoder().decode(parts[0]))
        val claims = String(Base64.getUrlDecoder().decode(parts[1]))
        val signature = Base64.getUrlDecoder().decode(parts[2])

        assertTrue(header.contains("\"alg\":\"ES256\""))
        assertTrue(header.contains("\"kid\":\"KEY123\""))
        assertTrue(claims.contains("\"iss\":\"ISSUER456\""))
        assertTrue(claims.contains("\"aud\":\"appstoreconnect-v1\""))
        assertTrue(claims.contains("\"iat\":1700000000"))
        assertTrue(claims.contains("\"exp\":1700001200"))
        assertEquals(64, signature.size)

        val verifier = Signature.getInstance("SHA256withECDSAinP1363Format").apply {
            initVerify(ecKeyPair.public)
            update("${parts[0]}.${parts[1]}".toByteArray(Charsets.UTF_8))
        }
        assertTrue(verifier.verify(signature))
    }

    @Test
    fun rejectsKeysThatAreNotP256() {
        val p384 = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp384r1"))
        }.generateKeyPair()
        val body = Base64.getEncoder().encodeToString(p384.private.encoded)
        val error = assertThrows(IllegalArgumentException::class.java) {
            AppStoreConnectJwt.generateToken(
                keyId = "KEY123",
                issuerId = "ISSUER456",
                privateKeyPemOrPath =
                "-----BEGIN PRIVATE KEY-----\n$body\n-----END PRIVATE KEY-----",
            )
        }
        assertTrue(error.message!!.contains("P-256"))
    }

    @Test
    fun pemParserSupportsEscapedNewlinesFilePathsAndRsaKeys() {
        val fromEscaped = PemPrivateKeyParser.parsePkcs8(ecPem(escapedNewlines = true), "EC")
        assertEquals("EC", fromEscaped.algorithm)

        val pemFile = tempDir.newFile("AuthKey.p8").apply { writeText(ecPem()) }
        val fromFile = AppStoreConnectJwt.parseEcPrivateKey(pemFile.absolutePath)
        assertEquals("EC", fromFile.algorithm)

        val rsaKp = KeyPairGenerator.getInstance("RSA").apply {
            initialize(2048)
        }.generateKeyPair()
        val rsaPem = "-----BEGIN PRIVATE KEY-----\n" +
            Base64.getEncoder().encodeToString(rsaKp.private.encoded) +
            "\n-----END PRIVATE KEY-----"
        val parsedRsa = PemPrivateKeyParser.parsePkcs8(rsaPem, "RSA", allowFilePath = false)
        assertEquals("RSA", parsedRsa.algorithm)
    }

    @Test
    fun appStoreTokensReusesUntilRefreshWindowThenRegenerates() {
        var nowMs = 1_700_000_000_000L
        val tokens = AppStoreTokens(
            keyId = "KEY123",
            issuerId = "ISSUER456",
            privateKey = ecPem(),
            clockMs = { nowMs },
        )

        val first = tokens.fresh()
        nowMs += AppStoreTokens.REFRESH_MS - 1_000L
        assertEquals(first, tokens.fresh())

        nowMs += 2_000L
        val refreshed = tokens.fresh()
        assertNotEquals(first, refreshed)

        val expectedIat = nowMs / 1000L
        val claims = String(Base64.getUrlDecoder().decode(refreshed.split('.')[1]))
        assertTrue(claims.contains("\"iat\":$expectedIat"))
    }
}
