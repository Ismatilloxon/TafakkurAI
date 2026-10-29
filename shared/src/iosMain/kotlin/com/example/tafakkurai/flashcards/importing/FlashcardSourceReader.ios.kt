package com.example.tafakkurai.flashcards.importing

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSMakeRange
import platform.Foundation.create
import platform.PDFKit.PDFDocument
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.Vision.VNRequestTextRecognitionLevelAccurate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

/** PDFKit for text, Vision for OCR; both run on-device and off the main thread. */
@OptIn(ExperimentalForeignApi::class)
private object IosSourceReader : FlashcardSourceReader {
    private const val MAX_IMAGE_SIDE = 1800.0

    override val supportsPdf: Boolean = true
    override val supportsImageText: Boolean = true

    override suspend fun openPdf(bytes: ByteArray): PdfOpenResult = withContext(Dispatchers.Default) {
        val document = PDFDocument(data = bytes.toNSData())
        when {
            document.isLocked -> PdfOpenResult.Protected
            document.pageCount.toInt() <= 0 -> PdfOpenResult.Unreadable
            else -> PdfOpenResult.Ok(document.pageCount.toInt())
        }
    }

    override suspend fun pdfText(bytes: ByteArray, pages: IntRange): List<String>? = withContext(Dispatchers.Default) {
        val document = PDFDocument(data = bytes.toNSData())
        if (document.isLocked) return@withContext null
        val count = document.pageCount.toInt()
        val first = pages.first.coerceAtLeast(1)
        val last = pages.last.coerceAtMost(count)
        if (first > last) return@withContext null
        (first..last).map { page -> document.pageAtIndex((page - 1).toULong())?.string.orEmpty() }
    }

    override suspend fun scanWords(imageBytes: ByteArray): List<ScannedWord>? = withContext(Dispatchers.Default) {
        val source = UIImage(data = imageBytes.toNSData()) ?: return@withContext null
        val cg = upright(source) ?: return@withContext null
        val pixels = Pixels.of(cg) ?: return@withContext null
        val request = VNRecognizeTextRequest()
        request.recognitionLevel = VNRequestTextRecognitionLevelAccurate
        request.usesLanguageCorrection = true
        val handler = VNImageRequestHandler(cGImage = cg, options = mapOf<Any?, Any?>())
        if (!handler.performRequests(listOf(request), error = null)) return@withContext null
        val lines = request.results.orEmpty().filterIsInstance<VNRecognizedTextObservation>()
            .sortedWith(compareBy({ obs -> obs.boundingBox.useContents { ((1 - origin.y - size.height) * 40).roundToInt() } },
                { obs -> obs.boundingBox.useContents { origin.x } }))
        val words = mutableListOf<ScannedWord>()
        lines.forEach { line ->
            val candidate = line.topCandidates(1u).firstOrNull() as? VNRecognizedText ?: return@forEach
            val text = candidate.string
            WORD.findAll(text).forEach { match ->
                val box = candidate.boundingBoxForRange(
                    NSMakeRange(match.range.first.toULong(), (match.range.last - match.range.first + 1).toULong()),
                    error = null,
                )
                val highlighted = box?.boundingBox?.useContents {
                    pixels.isHighlighted(origin.x, origin.y, size.width, size.height)
                } ?: false
                words += ScannedWord(match.value, candidate.confidence, highlighted)
            }
            // A line break ends a phrase even when both lines carry highlighter.
            words += ScannedWord("", candidate.confidence, false)
        }
        words.filter { it.text.isNotEmpty() || !it.highlighted }
    }

    private fun upright(image: UIImage): CGImageRef? {
        val (w, h) = image.size.useContents { width to height }
        if (w <= 0.0 || h <= 0.0) return null
        val scale = min(1.0, MAX_IMAGE_SIDE / max(w, h))
        val target = CGSizeMake(w * scale, h * scale)
        val format = UIGraphicsImageRendererFormat.defaultFormat()
        format.scale = 1.0
        val renderer = UIGraphicsImageRenderer(size = target, format = format)
        val drawn = renderer.imageWithActions { _ -> image.drawInRect(CGRectMake(0.0, 0.0, w * scale, h * scale)) }
        return drawn.CGImage
    }

    private val WORD = Regex("\\S+")
}

/** RGBA copy of an image, used to tell highlighter colour from paper and ink. */
@OptIn(ExperimentalForeignApi::class)
private class Pixels(private val width: Int, private val height: Int, private val rgba: ByteArray) {

    /** Box in Vision's normalised coordinates (origin bottom-left). */
    fun isHighlighted(x: Double, y: Double, w: Double, h: Double): Boolean {
        val left = (x * width).toInt().coerceIn(0, width - 1)
        val right = ((x + w) * width).toInt().coerceIn(left + 1, width)
        val top = ((1 - y - h) * height).toInt().coerceIn(0, height - 1)
        val bottom = ((1 - y) * height).toInt().coerceIn(top + 1, height)
        val stepX = max(1, (right - left) / 24)
        val stepY = max(1, (bottom - top) / 12)
        var marked = 0
        var background = 0
        var py = top
        while (py < bottom) {
            var px = left
            while (px < right) {
                val i = (py * width + px) * 4
                val r = rgba[i].toInt() and 0xFF
                val g = rgba[i + 1].toInt() and 0xFF
                val b = rgba[i + 2].toInt() and 0xFF
                val hi = max(r, max(g, b))
                val lo = min(r, min(g, b))
                if (hi >= 90) { // darker pixels are ink, not background
                    background++
                    val saturation = (hi - lo).toDouble() / hi
                    if (saturation > 0.28 && hi > 128) marked++
                }
                px += stepX
            }
            py += stepY
        }
        return background > 0 && marked.toDouble() / background > 0.4
    }

    companion object {
        fun of(image: CGImageRef): Pixels? {
            val width = CGImageGetWidth(image).toInt()
            val height = CGImageGetHeight(image).toInt()
            if (width <= 0 || height <= 0) return null
            val buffer = ByteArray(width * height * 4)
            val space = CGColorSpaceCreateDeviceRGB()
            val drawn = buffer.usePinned { pin ->
                val context = CGBitmapContextCreate(
                    pin.addressOf(0), width.toULong(), height.toULong(), 8u, (width * 4).toULong(), space,
                    CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
                ) ?: return@usePinned false
                CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
                CGContextRelease(context)
                true
            }
            CGColorSpaceRelease(space)
            return if (drawn) Pixels(width, height, buffer) else null
        }
    }
}

actual fun platformFlashcardSourceReader(): FlashcardSourceReader = IosSourceReader
