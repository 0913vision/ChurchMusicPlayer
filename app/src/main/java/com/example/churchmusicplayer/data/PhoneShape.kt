package com.example.churchmusicplayer.data

private val BETWEEN = Regex("[ -]")
private val NUMBER = Regex("[0-9]{1,11}")

/**
 * A Korean number with its dashes put in: 010-1234-5678. Any other is left as
 * it is. The server keeps the digits alone, the dashes being only how a number
 * is shown (the user, 2026-12-27); the admin web's contacts.ts has the same rule.
 */
fun phoneShape(text: String): String {
    val digits = text.replace(BETWEEN, "")
    if (!NUMBER.matches(digits)) return text
    // Note(yoochan.kim): 02 is the one area code of two digits, and 1588 and its like have none.
    val area = if (!digits.startsWith("0")) 0 else if (digits.startsWith("02")) 2 else 3
    val rest = digits.drop(area)
    if (rest.length > 8) return digits
    val middle = if (area == 0 || digits.startsWith("010") || rest.length > 7) 4 else 3
    return listOf(digits.take(area), rest.take(middle), rest.drop(middle)).filter { it.isNotEmpty() }.joinToString("-")
}
