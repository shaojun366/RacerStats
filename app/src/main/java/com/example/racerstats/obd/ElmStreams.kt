package com.example.racerstats.obd

import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Commands and replies may cross packet boundaries on every transport. */
internal class ElmPrompt {
    private val reply = StringBuilder()

    fun append(chunk: ByteArray): String? {
        for (byte in chunk) append(byte.toInt())?.let { return it }
        return null
    }

    fun append(byte: Int): String? {
        if (byte == '>'.code) return reply.toString()
        if (reply.length >= 4096) throw IOException("Missing ELM327 prompt")
        reply.append(byte.toChar())
        return null
    }
}

/** Exactly one command in flight. Neither a newline nor a partial packet ends a reply. */
internal class ElmStreams(input: InputStream, private val output: OutputStream) {
    private val input = input.buffered()

    fun request(command: String): String {
        output.write("$command\r".toByteArray(Charsets.US_ASCII))
        output.flush()
        val reply = ElmPrompt()
        while (true) {
            val byte = input.read()
            if (byte == -1) throw EOFException("ELM327 disconnected")
            reply.append(byte)?.let { return it }
        }
    }
}
