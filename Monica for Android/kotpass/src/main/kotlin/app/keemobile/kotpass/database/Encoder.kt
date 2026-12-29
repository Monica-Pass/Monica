package app.keemobile.kotpass.database

import app.keemobile.kotpass.cryptography.EncryptionSaltGenerator
import app.keemobile.kotpass.cryptography.KeyTransform
import app.keemobile.kotpass.cryptography.format.BaseCiphers
import app.keemobile.kotpass.cryptography.format.CipherProvider
import app.keemobile.kotpass.database.header.DatabaseHeader
import app.keemobile.kotpass.database.modifiers.binaries
import app.keemobile.kotpass.database.modifiers.regenerateVectors
import app.keemobile.kotpass.errors.FormatError
import app.keemobile.kotpass.models.XmlContext
import app.keemobile.kotpass.xml.DefaultXmlContentParser
import app.keemobile.kotpass.xml.XmlContentParser
import okio.Buffer
import okio.BufferedSink
import okio.ByteString
import okio.ByteString.Companion.toByteString
import okio.buffer
import okio.sink
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.zip.GZIPOutputStream

fun KeePassDatabase.encode(
    outputStream: OutputStream,
    contentParser: XmlContentParser = DefaultXmlContentParser,
    cipherProviders: List<CipherProvider> = BaseCiphers.entries,
    random: SecureRandom = SecureRandom()
) = regenerateVectors(random, cipherProviders)
    .encodeAsBinary(outputStream, contentParser, cipherProviders, contentExecutor = null)

fun KeePassDatabase.encodeWithOverlappedContent(
    outputStream: OutputStream,
    contentParser: XmlContentParser,
    cipherProviders: List<CipherProvider>,
    random: SecureRandom,
    contentExecutor: Executor
) = regenerateVectors(random, cipherProviders)
    .encodeAsBinary(outputStream, contentParser, cipherProviders, contentExecutor)

private fun KeePassDatabase.encodeAsBinary(
    outputStream: OutputStream,
    contentParser: XmlContentParser,
    cipherProviders: List<CipherProvider>,
    contentExecutor: Executor?
) = apply {
    val headerBuffer = Buffer().apply { header.writeTo(this) }
    val headerHash = headerBuffer.sha256()
    // The XML only needs the fresh header and inner stream vectors. Keep the KDF
    // on the caller so thread-local transform providers stay in scope.
    val contentJob = contentExecutor?.let { executor ->
        try {
            CompletableFuture.supplyAsync({ encodeContent(contentParser, headerHash) }, executor)
        } catch (_: RejectedExecutionException) {
            null
        }
    }
    val transformedKey = try {
        KeyTransform.transformedKey(header, credentials)
    } catch (error: Throwable) {
        // Join even on failure so no worker retains the database after encode returns.
        contentJob?.handle { payload, _ -> payload?.fill(0) }?.join()
        throw error
    }
    var rawContent: ByteArray? = null
    try {
        rawContent = contentJob?.awaitContent() ?: encodeContent(contentParser, headerHash)
        if (header is DatabaseHeader.Ver4x) {
            headerBuffer.authenticateHeader(headerHash, header.masterSeed, transformedKey)
        }
        outputStream.sink().buffer().use { sink ->
            sink.write(headerBuffer, headerBuffer.size)
            sink.writeEncryptedContent(header, rawContent, transformedKey, cipherProviders)
        }
    } finally {
        rawContent?.fill(0)
        transformedKey.fill(0)
    }
}

private fun CompletableFuture<ByteArray>.awaitContent(): ByteArray = try {
    join()
} catch (error: CompletionException) {
    throw error.cause ?: error
}

private fun Buffer.authenticateHeader(headerHash: ByteString, masterSeed: ByteString, transformedKey: ByteArray) {
    val hmacKey = KeyTransform.hmacKey(masterSeed.toByteArray(), transformedKey)
    try {
        val signature = hmacSha256(hmacKey.toByteString())
        write(headerHash)
        write(signature)
    } finally {
        hmacKey.fill(0)
    }
}

private fun KeePassDatabase.encodeContent(
    contentParser: XmlContentParser,
    headerHash: ByteString
): ByteArray {
    val rawContent = when (this) {
        is KeePassDatabase.Ver3x -> {
            val saltGenerator = EncryptionSaltGenerator.create(
                id = header.innerRandomStreamId,
                key = header.innerRandomStreamKey
            )
            val context = XmlContext.Encode(
                version = header.version,
                encryption = saltGenerator,
                binaries = binaries,
                isXmlExport = false
            )
            val newMeta = content.meta.copy(headerHash = headerHash)

            contentParser
                .marshalContent(context, content.copy(meta = newMeta))
                .toByteArray(Charsets.UTF_8)
        }
        is KeePassDatabase.Ver4x -> {
            val saltGenerator = EncryptionSaltGenerator.create(
                id = innerHeader.randomStreamId,
                key = innerHeader.randomStreamKey
            )
            val context = XmlContext.Encode(
                version = header.version,
                encryption = saltGenerator,
                binaries = binaries,
                isXmlExport = false
            )
            val rawContent = contentParser
                .marshalContent(context, content)
                .toByteArray(Charsets.UTF_8)

            val contentBuffer = Buffer()
            try {
                innerHeader.writeTo(contentBuffer)
                contentBuffer.write(rawContent)
            } finally {
                rawContent.fill(0)
            }

            contentBuffer.readByteArray()
        }
    }

    if (header.compression != DatabaseHeader.Compression.GZip) return rawContent
    return try {
        val gzipStream = ByteArrayOutputStream()
        GZIPOutputStream(gzipStream).use { it.write(rawContent) }
        gzipStream.toByteArray()
    } finally {
        rawContent.fill(0)
    }
}

fun KeePassDatabase.encodeAsXml(
    contentParser: XmlContentParser = DefaultXmlContentParser
): String {
    val saltGenerator = when (this) {
        is KeePassDatabase.Ver3x -> {
            EncryptionSaltGenerator.create(
                id = header.innerRandomStreamId,
                key = header.innerRandomStreamKey
            )
        }
        is KeePassDatabase.Ver4x -> {
            EncryptionSaltGenerator.create(
                id = innerHeader.randomStreamId,
                key = innerHeader.randomStreamKey
            )
        }
    }

    return contentParser.marshalContent(
        context = XmlContext.Encode(
            version = header.version,
            encryption = saltGenerator,
            binaries = binaries,
            isXmlExport = true
        ),
        content = content,
        pretty = true
    )
}

private fun BufferedSink.writeEncryptedContent(
    header: DatabaseHeader,
    rawContent: ByteArray,
    transformedKey: ByteArray,
    cipherProviders: List<CipherProvider>
) {
    val cipher = cipherProviders
        .firstOrNull { it.uuid == header.cipherId }
        ?: throw FormatError.InvalidHeader("Unsupported cipher ID (${header.cipherId}).")
    val masterSeed = header.masterSeed.toByteArray()

    when (header) {
        is DatabaseHeader.Ver3x -> {
            val contentBuffer = Buffer()
            contentBuffer.write(header.streamStartBytes)
            ContentBlocks.writeContentBlocksVer3x(contentBuffer, rawContent)

            val encryptedContent = cipher.encrypt(
                key = KeyTransform.masterKey(masterSeed, transformedKey),
                iv = header.encryptionIV.toByteArray(),
                data = contentBuffer.readByteArray()
            )
            write(encryptedContent)
        }
        is DatabaseHeader.Ver4x -> {
            val encryptedContent = cipher.encrypt(
                key = KeyTransform.masterKey(masterSeed, transformedKey),
                iv = header.encryptionIV.toByteArray(),
                data = rawContent
            )
            ContentBlocks.writeContentBlocksVer4x(
                sink = this,
                contentData = encryptedContent,
                masterSeed = masterSeed,
                transformedKey = transformedKey
            )
        }
    }
}
