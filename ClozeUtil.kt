package com.memodeck.flashcards.util

object ClozeUtil {
    private val re = Regex("\\{\\{c(\\d+)::(.*?)(?:::(.*?))?\\}\\}", RegexOption.DOT_MATCHES_ALL)

    fun numbers(text: String): List<Int> =
        re.findAll(text).map { it.groupValues[1].toInt() }.distinct().sorted().toList()

    /** hide = true -> question side, hide = false -> answer side. */
    fun render(text: String, target: Int, hide: Boolean): String =
        re.replace(text) { m ->
            val n = m.groupValues[1].toInt()
            val answer = m.groupValues[2]
            val hint = m.groupValues[3]
            if (n == target) {
                if (hide) "[" + hint.ifEmpty { "..." } + "]" else "<b>$answer</b>"
            } else {
                answer
            }
        }
}
