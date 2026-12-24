package com.windclicker

import java.text.Normalizer

/** A piece of text on screen. [question]: part of a question, so never something to click. */
class ScreenText(val text: String, val question: Boolean = '?' in text)

/** Screen text at [index] answers the note. [contained]: [label] is only a part of that text. */
class Hit(val index: Int, val label: String, val contained: Boolean)

/**
 * Finds which on-screen option the notes point to. Notes are pasted as they are, in any mix of:
 * question then answer on the next line, "question answer" on one line, or the answer alone.
 *
 * The answer is never split off in advance: an option on screen that ends a note is the answer if
 * the rest of the note, the question, is on screen too. Answers without a question come second.
 */
class NoteMatcher(notes: String) {

    private class Line(val text: String, val bullet: Boolean) {
        val tokens = tokenize(text)
        val key = tokens.joinToString(" ")
        val keys = keys(text)
        val significant = significant(tokens)
        val isQuestion = text.trimEnd { !it.isLetterOrDigit() && it != '?' }.endsWith('?')
        val looksLikeQuestion = isQuestion || bullet || significant.size >= 3
    }

    /** [strict]: a short context, trusted only when it isn't itself one of the options. */
    private class Context(val words: List<String>, val key: String, val strict: Boolean)

    private class Note(val answer: Line, val contexts: List<Context>, val standalone: Boolean)

    private val notes: List<Note>

    init {
        val blocks = split(notes)
        this.notes = blocks.flatMapIndexed { b, block ->
            block.mapIndexedNotNull { i, line -> note(blocks, b, block, i, line) }
        }
    }

    private fun note(blocks: List<List<Line>>, b: Int, block: List<Line>, i: Int, line: Line): Note? {
        if (line.isQuestion || line.tokens.isEmpty()) return null
        // "Question? answer" on a single line.
        val mark = line.text.lastIndexOf('?')
        if (mark >= 0) {
            val answer = Line(line.text.substring(mark + 1), bullet = false)
            val question = Line(line.text.substring(0, mark + 1), line.bullet)
            if (answer.tokens.isEmpty()) return null
            return Note(answer, listOf(Context(question.significant, question.key, strict = false)), standalone = false)
        }
        var before = block.subList(0, i)
        // An isolated line may answer the question left above an empty line.
        val detached = i == 0 && block.size == 1 && !line.bullet && b > 0
        if (detached) before = blocks[b - 1]
        val contexts = contexts(before).toMutableList()
        if (!detached && contexts.isEmpty() && block.size == 2 && i == 1 && blocks.size > 1) {
            contexts += Context(before[0].significant, before[0].key, strict = true)
        }
        val previous = before.lastOrNull()
        val answersQuestion = previous != null && (previous.isQuestion || previous.bullet && !detached)
        return Note(line, contexts, standalone = !answersQuestion)
    }

    // The 1 to 4 lines right above, never going past an earlier question or the start of this one.
    private fun contexts(before: List<Line>): List<Context> {
        val result = mutableListOf<Context>()
        var lines = emptyList<Line>()
        for (line in before.asReversed().take(4)) {
            if (line.isQuestion && lines.isNotEmpty()) break
            lines = listOf(line) + lines
            val words = lines.flatMap { it.significant }
            if (lines.any { it.looksLikeQuestion } || words.size >= 3) {
                result += Context(words, lines.joinToString(" ") { it.key }, strict = false)
            }
            if (line.bullet) break
        }
        return result
    }

    fun find(screen: List<ScreenText>): List<Hit> {
        val options = HashMap<String, MutableList<Int>>()
        screen.forEachIndexed { index, text ->
            if (!text.question) keys(text.text).forEach { options.getOrPut(it) { mutableListOf() } += index }
        }
        val screenTokens = screen.map { tokenize(it.text) }
        val byLength = options.keys.sortedByDescending { it.length }

        // Words of everything on screen but the option itself, which can't confirm its own question.
        val otherWords = HashMap<String, Set<String>>()
        fun wordsWithout(option: String) = otherWords.getOrPut(option) {
            val own = options.getValue(option).toSet()
            screenTokens.filterIndexed { index, _ -> index !in own }.flatten().toSet()
        }

        // Option -> how much of its question is on screen.
        val confirmed = HashMap<String, Double>()
        fun confirm(option: String, question: List<String>) {
            val score = score(question, wordsWithout(option))
            if (score > 0) confirmed.merge(option, score, ::maxOf)
        }
        for (note in notes) {
            val line = note.answer
            val whole = line.keys.firstOrNull { it in options }
            if (whole != null) {
                note.contexts.filterNot { it.strict && it.key in options }.forEach { confirm(whole, it.words) }
            } else {
                byLength.firstOrNull { line.key.endsWith(" $it") }?.let { option ->
                    confirm(option, significant(line.tokens.dropLast(option.count { it == ' ' } + 1)))
                }
            }
        }
        val best = confirmed.values.maxOrNull()
        if (best != null) {
            // Notes that fit about equally well stay ambiguous: better to ask than to tap the wrong one.
            return confirmed.filterValues { it >= best * 0.75 }.keys.flatMap { option ->
                options.getValue(option).map { Hit(it, screen[it].text.trim(), contained = false) }
            }
        }

        val alone = notes.filter { it.standalone }.map { it.answer }.distinctBy { it.key }
        val exact = alone.flatMap { line ->
            line.keys.flatMap { options[it].orEmpty() }.distinct().map { Hit(it, line.text, contained = false) }
        }
        if (exact.isNotEmpty()) return exact
        // A long line may be a question without question mark: only short ones are searched inside other texts.
        return alone.filterNot { it.significant.size >= 3 }.flatMap { line ->
            screen.indices
                .filter { !screen[it].question && " ${line.key} " in " ${screenTokens[it].joinToString(" ")} " }
                .map { Hit(it, line.text, contained = true) }
        }
    }

    companion object {
        private val INVISIBLE = Regex("[\uFEFF\u200B-\u200D\u2060]")
        private val ACCENTS = Regex("\\p{Mn}+")
        private val TOKEN = Regex("(?<![\\p{L}\\p{N}])-\\d+|[\\p{L}\\p{N}]+")
        private val BULLET = Regex("^[-–—•*]\\s+")
        private val OPTION_LETTER = Regex("^\\s*(?:\\p{L}|\\d{1,2})\\s*[).:]\\s+")
        private val STOPWORDS = (
            "che chi con per tra fra una uno gli dei del dal dai nel nei sul sui al la le lo il di da in su ed non " +
                "sono era stato stata stati state quale quali cosa come dove quando questo questa quello quella " +
                "della dello delle degli dalla dallo dalle dagli nella nello nelle negli sulla sullo sulle sugli " +
                "alla allo alle agli hanno viene essere suo sua suoi sue the and"
            ).split(' ').toSet()

        fun tokenize(text: String): List<String> =
            TOKEN.findAll(Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, ""))
                .map { it.value }.toList()

        /** The text to compare, also without a leading "A)" or "1.". */
        private fun keys(text: String): List<String> =
            listOf(text, text.replace(OPTION_LETTER, "")).map { tokenize(it).joinToString(" ") }
                .filter { it.isNotEmpty() }.distinct()

        private fun significant(tokens: List<String>) =
            tokens.filter { it.any(Char::isDigit) || it.length >= 3 && it !in STOPWORDS }.distinct()

        private fun split(notes: String): List<List<Line>> {
            val blocks = mutableListOf(mutableListOf<Line>())
            for (raw in notes.lines()) {
                val text = raw.replace(INVISIBLE, "").replace('\u00A0', ' ').trim()
                val bullet = BULLET.containsMatchIn(text)
                if ((text.isEmpty() || bullet) && blocks.last().isNotEmpty()) blocks += mutableListOf<Line>()
                if (text.isNotEmpty()) blocks.last() += Line(text.replace(BULLET, ""), bullet)
            }
            return blocks.filter { it.isNotEmpty() }
        }

        /** 0 unless most of the question is on screen, with all its numbers: 2001 and 2002 are different questions. */
        private fun score(question: List<String>, screen: Set<String>): Double {
            if (question.isEmpty()) return 0.0
            if (question.any { word -> word.any(Char::isDigit) && word !in screen }) return 0.0
            val found = question.count { word -> word in screen || screen.any { similar(word, it) } }
            val coverage = found.toDouble() / question.size
            return if (coverage >= 0.7) found * coverage else 0.0
        }

        // Same word with another ending: spagnolo/spagnola, capitale/capitali.
        private fun similar(a: String, b: String): Boolean =
            a.length >= 5 && b.length >= 5 && a.none(Char::isDigit) &&
                a.commonPrefixWith(b).length >= maxOf(4, maxOf(a.length, b.length) - 2)
    }
}
