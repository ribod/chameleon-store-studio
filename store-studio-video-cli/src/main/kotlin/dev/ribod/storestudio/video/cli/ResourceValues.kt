package dev.ribod.storestudio.video.cli

import org.w3c.dom.Element
import org.xml.sax.SAXException
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** A text, a colour or, when [forms] is not empty, a plural. */
internal class ResourceValue(val type: String, val text: String, val forms: Map<String, String>)

/** Reads XML of the project without following anything it names outside itself. */
internal fun readXml(file: File): Element {
    val factory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = true
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
    }
    val builder = factory.newDocumentBuilder().apply { setErrorHandler(null) }
    return try {
        builder.parse(file).documentElement
    } catch (e: SAXException) {
        throw VideoException("$file cannot be read: ${e.message}")
    }
}

internal fun Element.children(): List<Element> =
    (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }

internal fun readValues(file: File, compose: Boolean): Map<String, ResourceValue> {
    fun text(element: Element) =
        if (compose) composeText(element.textContent) else androidText(element.textContent)
    val root = readXml(file)
    if (root.tagName != "resources") return emptyMap()
    return root.children().mapNotNull { element ->
        val type = element.tagName
        val value = when (type) {
            "string" -> ResourceValue(type, text(element), emptyMap())

            "color" -> ResourceValue(type, element.textContent.trim(), emptyMap())

            "plurals" -> ResourceValue(
                type,
                "",
                element.children().associate { it.getAttribute("quantity") to text(it) },
            )

            else -> return@mapNotNull null
        }
        "$type/${element.getAttribute("name")}" to value
    }.toMap()
}

private val COMPOSE_ESCAPE = Regex("""\\\\|\\u[0-9a-fA-F]{4}|\\n|\\t""")

/** Compose Resources only knows these escapes; quotes are written as they are. */
internal fun composeText(raw: String): String = COMPOSE_ESCAPE.replace(raw) { unescape(it.value) }

private fun unescape(text: String) = when {
    text == "\\n" -> "\n"

    text == "\\t" -> "\t"

    // Android refuses a wrong code when it builds; here it is only shown as it is
    text.startsWith("\\u") -> text.drop(2).toIntOrNull(16)?.toChar()?.toString() ?: text.drop(1)

    else -> text.drop(1)
}

/** The rules of `strings.xml` in Android: spaces join unless they are inside quotes. */
internal fun androidText(raw: String): String = buildString {
    var quoted = false
    var space = false
    var i = 0
    fun put(text: String) {
        if (space && isNotEmpty()) append(' ')
        space = false
        append(text)
    }
    while (i < raw.length) {
        val c = raw[i]
        when {
            c == '\\' && i + 1 < raw.length -> {
                val length = if (raw[i + 1] == 'u' && i + 6 <= raw.length) 6 else 2
                put(unescape(raw.substring(i, i + length)))
                i += length - 1
            }

            c == '"' -> quoted = !quoted

            c.isWhitespace() && !quoted -> space = true

            else -> put(c.toString())
        }
        i++
    }
}
