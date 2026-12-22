package dev.ribod.storestudio.core.publish

import java.io.File
import java.security.KeyFactory
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64

/** Shared PKCS#8 PEM private key parser for EC (App Store Connect) and RSA (Google Play). */
internal object PemPrivateKeyParser {

    private val PEM_HEADER_FOOTER = Regex("-----\\s*(?:BEGIN|END)[^-]+-----")

    fun parsePkcs8(
        rawPemOrPath: String,
        algorithm: String,
        allowFilePath: Boolean = false,
    ): PrivateKey {
        val trimmed = rawPemOrPath.trim()
        val pemContent = if (allowFilePath && !trimmed.startsWith("-----BEGIN")) {
            val file = File(trimmed)
            if (file.exists()) file.readText() else trimmed
        } else {
            trimmed
        }
        val cleanKey = pemContent
            .replace(PEM_HEADER_FOOTER, "")
            .replace("\\n", "")
            .replace("\\r", "")
            .filterNot(Char::isWhitespace)
        val keyBytes = Base64.getDecoder().decode(cleanKey)
        return KeyFactory.getInstance(algorithm).generatePrivate(PKCS8EncodedKeySpec(keyBytes))
    }
}
