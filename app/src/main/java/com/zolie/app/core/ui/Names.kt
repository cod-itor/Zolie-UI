package com.zolie.app.core.ui

/**
 * The name people are called by. Khmer names put the family name first, so "Dita Rector" is called "Rector":
 * the last word of a name with two or more words, otherwise the whole name.
 */
fun callingName(displayName: String): String {
    val words = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return if (words.size >= 2) words.last() else displayName.trim()
}
