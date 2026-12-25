package com.antonio.sharedtasks.domain.household

/**
 * The shape of an invite code, the same one the server makes and checks (spec 006, FR-7): eight characters of an
 * alphabet of 32 without 0, O, 1 and I, so a code read aloud or typed by hand is not mistaken.
 * Typing is forgiving (capitals, spaces and dashes do not matter); this only helps to warn early, the server decides.
 */
object InviteCodes {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 8

    /** What was typed, without spaces or dashes and in capitals. Nothing else is changed. */
    fun normalize(text: String): String =
        text.filterNot { it.isWhitespace() || it == '-' }.uppercase()

    /** True for a normalized code that could be one: the right length and only characters of the alphabet. */
    fun isWellFormed(code: String): Boolean =
        code.length == LENGTH && code.all { it in ALPHABET }
}
