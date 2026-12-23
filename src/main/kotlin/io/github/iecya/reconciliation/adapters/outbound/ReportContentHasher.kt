package io.github.iecya.reconciliation.adapters.outbound

import io.github.iecya.reconciliation.domain.SourceReportContentHasher
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

class ReportContentHasher : SourceReportContentHasher {
    override fun hashNormalizedContent(file: Path): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val readBuffer = ByteArray(8192)
        val carriageReturn = 13.toByte()
        val lineFeed = 10.toByte()
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val firstThreeBytes = ByteArray(3)

        var previousWasCarriageReturn = false
        var pendingLineFeeds = 0
        var filePosition = 0



        fun processContentByte(currentByte: Byte) {
            when (currentByte) {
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

        Files.newInputStream(file).use { stream ->
            var bytesRead = stream.read(readBuffer)
            while (bytesRead != -1) {
                for (index in 0 until bytesRead) {
                    val currentByte = readBuffer[index]
                    if (filePosition < firstThreeBytes.size) {
                        firstThreeBytes[filePosition] = currentByte

                        if (filePosition == 2 && !firstThreeBytes.contentEquals(bomBytes)) {
                            firstThreeBytes.forEach(::processContentByte)
                        }
                    } else {
                        processContentByte(currentByte)
                    }
                    if (filePosition < firstThreeBytes.size) filePosition++
                }
                bytesRead = stream.read(readBuffer)
            }
            if (filePosition < firstThreeBytes.size) {
                for (index in 0 until filePosition) {
                    processContentByte(firstThreeBytes[index])
                }
            }
        }
        return digest.digest().toHexString()
    }
}
