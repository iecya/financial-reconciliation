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
        var pendingLineFeeds = 0

        Files.newInputStream(file).use { stream ->
            var bytesRead = stream.read(readBuffer)
            while (bytesRead != -1) {
                for (index in 0 until bytesRead) {
                    when (val currentByte = readBuffer[index]) {
                        carriageReturn -> {
                            pendingLineFeeds++
                            previousWasCarriageReturn = true
                        }
                        lineFeed if previousWasCarriageReturn -> {
                            previousWasCarriageReturn = false
                        }
                        lineFeed -> {
                            pendingLineFeeds++
                        }
                        else -> {
                            while (pendingLineFeeds > 0) {
                                digest.update(lineFeed)
                                pendingLineFeeds--
                            }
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