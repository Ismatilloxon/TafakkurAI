package com.example.tafakkurai.flashcards.importing

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.zlibVersion
import platform.zlib.z_stream

@OptIn(ExperimentalForeignApi::class)
actual fun inflateRaw(input: ByteArray, expectedSize: Int): ByteArray? {
    if (expectedSize < 0 || input.isEmpty()) return if (expectedSize == 0) ByteArray(0) else null
    if (expectedSize == 0) return ByteArray(0)
    val out = ByteArray(expectedSize)
    val produced = memScoped {
        val stream = alloc<z_stream>()
        input.usePinned { source ->
            out.usePinned { target ->
                stream.next_in = source.addressOf(0).reinterpret()
                stream.avail_in = input.size.convert()
                stream.next_out = target.addressOf(0).reinterpret()
                stream.avail_out = expectedSize.convert()
                // windowBits -15: raw DEFLATE, as zip entries store it.
                if (inflateInit2_(stream.ptr, -15, zlibVersion()?.toKString(), sizeOf<z_stream>().convert()) != Z_OK) {
                    return@memScoped -1L
                }
                val status = inflate(stream.ptr, Z_FINISH)
                val total = stream.total_out.toLong()
                inflateEnd(stream.ptr)
                if (status == Z_STREAM_END) total else -1L
            }
        }
    }
    return if (produced == expectedSize.toLong()) out else null
}
