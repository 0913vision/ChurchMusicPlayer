package com.example.churchmusicplayer.ui

/**
 * Where a line may break, and where it may not.
 *
 * Korean puts no spaces inside a word, and Android's line breaker will happily
 * split one down the middle — the setting that stops it properly arrived in
 * API 33 and this app still runs on 21. So the rule is spelled into the text
 * itself: a joiner welds a word's characters together, a hard space welds two
 * words into one phrase, and an ordinary space is left as the only opening. An
 * address has no spaces, so its opening is one of no width.
 *
 * The characters are written by code point rather than typed. They are
 * invisible, and a line of source nobody can see is a line nobody can fix.
 */
private val JOINER = Char(0x2060).toString()
private val HARD_SPACE = Char(0x00A0)
private val OPENING = Char(0x200B)

/** Words stay whole; a line may still break between them. */
fun weldWords(text: String): String =
    text.split(" ").joinToString(" ") { word -> word.toCharArray().joinToString(JOINER) }

private val INSIDE_A_WORD = Regex("(?<=[가-힣])(?=[가-힣])")

/** The same for words somebody else wrote: only Hangul is welded, since a joiner inside an emoji takes it apart. */
fun weldMessage(text: String): String = text.replace(INSIDE_A_WORD, JOINER)

/** An address too long for its line breaks before its port, never inside a number. */
fun weldAddress(address: String): String =
    address.split(":").joinToString(":$OPENING") { part -> weldWords(part) }

/** One phrase the line breaker may not open up, however many words are in it. */
fun unbreakable(text: String): String = text.replace(' ', HARD_SPACE)
