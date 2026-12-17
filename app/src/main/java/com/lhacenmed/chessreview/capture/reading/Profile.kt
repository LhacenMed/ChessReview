package com.lhacenmed.chessreview.capture.reading

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** Coordinate labels: their colour on light and on dark squares, the eight rank shapes (white at the bottom), and
 *  where in those shapes the digits are: top, bottom, left, right. */
class Labels(val colors: Array<DoubleArray>, val ranks: Array<BooleanArray>, val box: IntArray)

/** A learned board: its two square colours, where it was, one template per piece, the colour distance that separates
 *  piece from board (learned from the board's texture), and its coordinates, if it draws them. */
class Profile(
    val light: DoubleArray,
    val dark: DoubleArray,
    val rect: BoardRect,
    val templates: Map<Char, DoubleArray>,
    val threshold: Double,
    val labels: Labels?,
) {
    fun save(file: File) {
        val partial = File(file.path + ".part")
        DataOutputStream(partial.outputStream().buffered()).use { out ->
            out.writeInt(VERSION)
            (light + dark).forEach(out::writeDouble)
            listOf(rect.x, rect.y, rect.size).forEach(out::writeInt)
            out.writeDouble(threshold)
            out.writeInt(templates.size)
            for ((symbol, template) in templates) {
                out.writeChar(symbol.code)
                out.writeInt(template.size)
                template.forEach(out::writeDouble)
            }
            out.writeBoolean(labels != null)
            labels?.let { found ->
                found.colors.forEach { color -> color.forEach(out::writeDouble) }
                found.ranks.forEach { rank -> rank.forEach(out::writeBoolean) }
                found.box.forEach(out::writeInt)
            }
        }
        partial.renameTo(file) // a crash mid-write leaves the previous board, not half of one
    }

    companion object {
        private const val VERSION = 1

        /** The saved board, or null if none was learned or it was saved by an incompatible version. */
        fun load(file: File): Profile? {
            if (!file.exists()) return null
            return DataInputStream(file.inputStream().buffered()).use { input ->
                if (input.readInt() != VERSION) return null
                val light = DoubleArray(3) { input.readDouble() }
                val dark = DoubleArray(3) { input.readDouble() }
                val rect = BoardRect(input.readInt(), input.readInt(), input.readInt())
                val threshold = input.readDouble()
                val templates = (0 until input.readInt()).associate {
                    input.readChar() to DoubleArray(input.readInt()) { input.readDouble() }
                }
                val labels = if (input.readBoolean()) Labels(
                    Array(2) { DoubleArray(3) { input.readDouble() } },
                    Array(8) { BooleanArray(LABEL_SIZE * LABEL_SIZE) { input.readBoolean() } },
                    IntArray(4) { input.readInt() },
                ) else null
                Profile(light, dark, rect, templates, threshold, labels)
            }
        }
    }
}
