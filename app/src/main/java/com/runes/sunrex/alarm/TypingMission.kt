package com.runes.sunrex.alarm

import kotlin.random.Random

/** Typing: copy one sentence. Capitals, spaces and punctuation don't count: this wakes you up, it isn't a spelling test. */
object TypingMission {
    fun isRight(sentence: String, typed: String) = plain(sentence) == plain(typed)

    /** True while [typed] is still on its way to [sentence], so a typo shows at once. */
    fun onTrack(sentence: String, typed: String) = plain(sentence).startsWith(plain(typed))

    fun pick(sentences: List<String>, not: String?, random: Random = Random.Default): String = sentences.filter {
        it != not
    }.ifEmpty { sentences }.random(random)

    private fun plain(s: String) = s.lowercase(java.util.Locale.ROOT).filter { it.isLetterOrDigit() }
}
