package app.keemobile.kotpass.xml

import app.keemobile.kotpass.errors.FormatError
import app.keemobile.kotpass.extensions.childNodes
import app.keemobile.kotpass.models.DatabaseContent
import app.keemobile.kotpass.models.Meta
import app.keemobile.kotpass.models.XmlContext
import app.keemobile.kotpass.xml.FormatXml.Tags
import org.redundent.kotlin.xml.Node
import org.redundent.kotlin.xml.PrintOptions
import org.redundent.kotlin.xml.TextElement
import org.redundent.kotlin.xml.XmlVersion
import org.redundent.kotlin.xml.parse
import org.redundent.kotlin.xml.xml
import java.io.InputStream

object DefaultXmlContentParser : XmlContentParser {
    private const val XmlEncoding = "utf-8"

    override fun unmarshalContent(
        xmlData: ByteArray,
        contextBlock: (Meta) -> XmlContext.Decode
    ): DatabaseContent = xmlData
        .inputStream()
        .use { unmarshalContent(it, contextBlock) }

    override fun unmarshalContent(
        source: InputStream,
        contextBlock: (Meta) -> XmlContext.Decode
    ): DatabaseContent {
        val documentNode = parse(source)
        val rootNode = documentNode
            .firstOrNull(Tags.Root)
            ?: throw FormatError.InvalidXml("No root found.")
        val meta = documentNode
            .firstOrNull(Tags.Meta.TagName)
            ?.let(::unmarshalMeta)
            ?: throw FormatError.InvalidXml("No metadata found.")
        val rootGroup = rootNode
            .firstOrNull(Tags.Group.TagName)
            ?.let { unmarshalGroup(contextBlock(meta), it) }
            ?: throw FormatError.InvalidXml("No root group.")
        val deletedObjects = rootNode
            .firstOrNull(Tags.DeletedObjects.TagName)
            ?.childNodes()
            ?.filter { it.nodeName == Tags.DeletedObjects.Object }
            ?.mapNotNull(::unmarshalDeletedObject)
            ?: listOf()

        return DatabaseContent(meta, rootGroup, deletedObjects)
    }

    override fun marshalContent(
        context: XmlContext.Encode,
        content: DatabaseContent,
        pretty: Boolean
    ): String {
        return buildDocument(context, content).toString(
            PrintOptions(
                pretty = pretty,
                singleLineTextElements = true
            )
        )
    }

    fun marshalCompactContentPreservingText(context: XmlContext.Encode, content: DatabaseContent): String {
        val document = buildDocument(context, content)
        return buildString {
            append("<?xml version=\"1.0\" encoding=\"$XmlEncoding\"?>")
            appendNode(document)
        }
    }

    // The Kotpass mapping emits nodes and text only. Serialize that tree in order so
    // protected field values stay aligned with the inner stream and whitespace survives.
    private fun StringBuilder.appendNode(node: Node) {
        append('<').append(node.nodeName)
        node.attributes.forEach { (name, value) ->
            append(' ').append(name).append("=\"")
            appendEscaped(value.toString(), attribute = true)
            append('"')
        }
        val children = node.children
        if (children.isEmpty()) {
            append("/>")
            return
        }
        append('>')
        for (child in children) {
            when (child) {
                is Node -> appendNode(child)
                is TextElement -> appendEscaped(child.text)
                else -> error("Unsupported KeePass XML element")
            }
        }
        append("</").append(node.nodeName).append('>')
    }

    private fun StringBuilder.appendEscaped(text: String, attribute: Boolean = false) {
        var start = 0
        var index = 0
        while (index < text.length) {
            val character = text[index]
            val replacement = when (character) {
                '<' -> "&lt;"
                '>' -> "&gt;"
                '&' -> "&amp;"
                '"' -> "&quot;"
                '\'' -> "&apos;"
                '\r' -> "&#13;"
                '\t' -> if (attribute) "&#9;" else null
                '\n' -> if (attribute) "&#10;" else null
                in '\u007f'..'\u0084', in '\u0086'..'\u009f' -> "&#" + character.code + ";"
                in '\uD800'..'\uDBFF' -> {
                    require(text.getOrNull(index + 1)?.isLowSurrogate() == true) { "Invalid XML surrogate pair" }
                    index++
                    null
                }
                in '\u0000'..'\u001f', in '\uDC00'..'\uDFFF', '\ufffe', '\uffff' ->
                    throw IllegalArgumentException("Invalid XML 1.0 character")
                else -> null
            }
            if (replacement != null) {
                append(text, start, index).append(replacement)
                start = index + 1
            }
            index++
        }
        append(text, start, text.length)
    }

    private fun buildDocument(context: XmlContext.Encode, content: DatabaseContent): Node =
        xml(Tags.Document, XmlEncoding, XmlVersion.V10) {
            addElement(content.meta.marshal(context))
            Tags.Root {
                addElement(content.group.marshal(context))
                Tags.DeletedObjects.TagName {
                    content.deletedObjects.forEach {
                        addElement(it.marshal(context))
                    }
                }
            }
        }
}
