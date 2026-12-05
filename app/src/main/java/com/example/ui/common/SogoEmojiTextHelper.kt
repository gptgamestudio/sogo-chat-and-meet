package com.example.ui.common

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import java.text.BreakIterator
import java.util.Locale

/**
 * Unicode-safe text & emoji helpers for SOGO Chat and Meet.
 *
 * Ensures UTF-16 surrogate pairs, variation selectors, ZWJ compound emojis,
 * skin-tone modifiers, keycap sequences, and regional-indicator flags are
 * never split across character-length caps.
 */
object SogoEmojiTextHelper {

    fun safeTruncate(text: String, maxChars: Int): String {
        if (maxChars <= 0 || text.isEmpty()) return ""
        if (text.length <= maxChars) return trimTrailingIncompleteMarkers(text)

        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(text)
        var lastSafeEnd = 0
        var boundary = iterator.next()
        while (boundary != BreakIterator.DONE && boundary <= maxChars) {
            lastSafeEnd = boundary
            boundary = iterator.next()
        }

        if (lastSafeEnd <= 0) {
            // Single oversized grapheme cluster or BreakIterator edge case:
            // step backward without leaving a lone high surrogate or ZWJ joiner.
            var fallbackEnd = maxChars.coerceAtMost(text.length)
            if (fallbackEnd > 0 && Character.isHighSurrogate(text[fallbackEnd - 1])) {
                fallbackEnd -= 1
            }
            return trimTrailingIncompleteMarkers(text.substring(0, fallbackEnd.coerceAtLeast(0)))
        }

        return trimTrailingIncompleteMarkers(text.substring(0, lastSafeEnd))
    }

    fun safeTruncateEmoji(emoji: String, maxChars: Int = 16): String {
        val trimmed = emoji.trim()
        if (trimmed.isEmpty() || maxChars <= 0) return ""
        if (trimmed.length <= maxChars) return trimTrailingIncompleteMarkers(trimmed)

        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(trimmed)
        val firstEnd = iterator.next()
        if (firstEnd != BreakIterator.DONE && firstEnd in 1..maxChars) {
            return trimTrailingIncompleteMarkers(trimmed.substring(0, firstEnd))
        }
        return safeTruncate(trimmed, maxChars)
    }

    fun clampTextFieldValue(newValue: TextFieldValue, maxChars: Int): TextFieldValue {
        if (newValue.text.length <= maxChars) {
            val start = newValue.selection.start.coerceIn(0, newValue.text.length)
            val end = newValue.selection.end.coerceIn(0, newValue.text.length)
            return if (start == newValue.selection.start && end == newValue.selection.end) {
                newValue
            } else {
                newValue.copy(selection = TextRange(start, end))
            }
        }
        val clamped = safeTruncate(newValue.text, maxChars)
        val start = newValue.selection.start.coerceIn(0, clamped.length)
        val end = newValue.selection.end.coerceIn(0, clamped.length)
        return newValue.copy(text = clamped, selection = TextRange(start, end))
    }

    fun insertAtCursor(
        current: TextFieldValue,
        insertion: String,
        maxChars: Int
    ): TextFieldValue {
        if (insertion.isEmpty()) return current
        val safeInsertion = safeTruncate(insertion, maxChars)
        if (safeInsertion.isEmpty()) return current

        val len = current.text.length
        val selMin = current.selection.min.coerceIn(0, len)
        val selMax = current.selection.max.coerceIn(0, len)

        // Snap selection boundaries outside surrogate pairs or mid-grapheme if needed
        val start = snapToCodePointBoundary(current.text, selMin)
        val end = snapToCodePointBoundary(current.text, selMax)

        val candidate = buildString(len + safeInsertion.length) {
            append(current.text, 0, start)
            append(safeInsertion)
            append(current.text, end, len)
        }

        if (candidate.length <= maxChars) {
            val newCursor = (start + safeInsertion.length).coerceIn(0, candidate.length)
            return TextFieldValue(
                text = candidate,
                selection = TextRange(newCursor)
            )
        }

        // If full insertion doesn't fit, preserve existing text intact instead of chopping an emoji.
        return current
    }

    private fun snapToCodePointBoundary(text: String, index: Int): Int {
        val clamped = index.coerceIn(0, text.length)
        return if (clamped in 1 until text.length &&
            Character.isLowSurrogate(text[clamped]) &&
            Character.isHighSurrogate(text[clamped - 1])
        ) {
            clamped + 1
        } else {
            clamped
        }
    }

    private fun trimTrailingIncompleteMarkers(value: String): String {
        var end = value.length
        while (end > 0) {
            val last = value[end - 1]
            if (last == '\u200D' || Character.isHighSurrogate(last)) {
                end--
            } else {
                break
            }
        }
        return if (end == value.length) value else value.substring(0, end)
    }
}
