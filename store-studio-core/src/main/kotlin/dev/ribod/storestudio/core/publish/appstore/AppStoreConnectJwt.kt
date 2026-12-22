package dev.ribod.storestudio.core.publish.appstore

import dev.ribod.storestudio.core.publish.PemPrivateKeyParser
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.PrivateKey
import java.security.Signature
import java.time.Instant
import java.util.Base64

/**
 * Native JDK ES256 JWT builder for App Store Connect REST API authentication.
 *
 * Uses `SHA256withECDSAinP1363Format` to emit IEEE P1363 (JOSE) signatures directly without
 * third-party cryptographic dependencies.
 */
public object AppStoreConnectJwt {

    private const val AUDIENCE: String = "appstoreconnect-v1"
    private const val DEFAULT_EXPIRATION_SECONDS: Long = 1200L

    /**
     * Generates a signed ES256 JWT Bearer token valid for App Store Connect API requests.
     */
    public fun generateToken(
        keyId: String,
        issuerId: String,
        privateKeyPemOrPath: String,
        expirationSeconds: Long = DEFAULT_EXPIRATION_SECONDS,
        nowSeconds: Long = Instant.now().epochSecond,
    ): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()

        val headerJson = buildJsonObject {
            put("alg", "ES256")
            put("kid", keyId)
            put("typ", "JWT")
        }.toString()
        val headerB64 = encoder.encodeToString(headerJson.toByteArray(Charsets.UTF_8))

        val claimsJson = buildJsonObject {
            put("iss", issuerId)
            put("iat", nowSeconds)
            put("exp", nowSeconds + expirationSeconds)
            put("aud", AUDIENCE)
        }.toString()
        val claimsB64 = encoder.encodeToString(claimsJson.toByteArray(Charsets.UTF_8))

        val signingInput = "$headerB64.$claimsB64"
        val privateKey = parseEcPrivateKey(privateKeyPemOrPath)

        val joseSignature = Signature.getInstance("SHA256withECDSAinP1363Format").apply {
            initSign(privateKey)
            update(signingInput.toByteArray(Charsets.UTF_8))
        }.sign()
        require(joseSignature.size == 64) {
            "The App Store Connect private key must be a P-256 key, as ES256 requires."
        }

        val signatureB64 = encoder.encodeToString(joseSignature)
        return "$signingInput.$signatureB64"
    }

    /**
     * Parses an EC PKCS#8 private key from PEM string or file path.
     */
    public fun parseEcPrivateKey(rawPemOrPath: String): PrivateKey =
        PemPrivateKeyParser.parsePkcs8(rawPemOrPath, algorithm = "EC", allowFilePath = true)
}

/** Caches an App Store Connect JWT and regenerates it before it expires. */
internal class AppStoreTokens(
    private val keyId: String,
    private val issuerId: String,
    private val privateKey: String,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private var tokenAt = clockMs()
    private var token = AppStoreConnectJwt.generateToken(
        keyId = keyId,
        issuerId = issuerId,
        privateKeyPemOrPath = privateKey,
        nowSeconds = tokenAt / 1000L,
    )

    @Synchronized
    fun fresh(): String {
        val now = clockMs()
        if (now - tokenAt > REFRESH_MS) {
            token = AppStoreConnectJwt.generateToken(
                keyId = keyId,
                issuerId = issuerId,
                privateKeyPemOrPath = privateKey,
                nowSeconds = now / 1000L,
            )
            tokenAt = now
        }
        return token
    }

    internal companion object {
        const val REFRESH_MS = 15L * 60L * 1000L
    }
}
