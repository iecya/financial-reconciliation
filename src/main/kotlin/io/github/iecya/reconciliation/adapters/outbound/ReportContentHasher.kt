package io.github.iecya.reconciliation.adapters.outbound

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

class ReportContentHasher {
    fun hashNormalizedContent(file: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val readBuffer = ByteArray(8192)
        val carriageReturn = 13.toByte()
        val lineFeed = 10.toByte()

        var previousWasCarriageReturn = false

        Files.newInputStream(file).use { stream ->
            var bytesRead = stream.read(readBuffer)
            while (bytesRead != -1) {
                for (index in 0 until bytesRead) {
                    val currentByte = readBuffer[index]
                    when (currentByte) {
                        carriageReturn -> {
                            digest.update(lineFeed)
                            previousWasCarriageReturn = true
                        }
                        lineFeed if previousWasCarriageReturn -> {
                            previousWasCarriageReturn = false
                        }
                        else -> {
                            digest.update(currentByte)
                            previousWasCarriageReturn = false
                        }
                    }
                }

                bytesRead = stream.read(readBuffer)
            }
        }
        return digest.digest().toHexString()
    }
}