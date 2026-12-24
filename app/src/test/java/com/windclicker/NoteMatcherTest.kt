package com.windclicker

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteMatcherTest {
    private val pasted = """
        - Quale azzurra ha vinto l'oro olimpico in discesa libera a PyeongChang 2018?
        Sofia Goggia

        - Quale scrittore spagnolo ha creato "Don Chisciotte" della Mancia"?
        Miguel de Cervantes

        - Il Pad Thai è il piatto di noodles più famoso di quale cucina?
        Thailandese

        film che ha ottenuto nel 2017
        14 candidature agli Oscar

        La  La Land

        pinturicchio Del Piero
    """.trimIndent()

    private fun find(notes: String, vararg screen: String) =
        NoteMatcher(notes).find(screen.map { ScreenText(it) }).map { screen[it.index] }

    @Test fun `question and answer on two lines`() = assertEquals(
        listOf("Miguel de Cervantes"),
        find(pasted, "Quale scrittore spagnolo ha creato \"Don Chisciotte della Mancia\"?", "Federico García Lorca", "Miguel de Cervantes", "Lope de Vega"),
    )

    @Test fun `answer after an empty line`() = assertEquals(
        listOf("La La Land"),
        find(pasted, "Quale film ha ottenuto 14 candidature agli Oscar nel 2017?", "Moonlight", "La La Land", "Arrival"),
    )

    @Test fun `question and answer on one line`() = assertEquals(
        listOf("Del Piero"),
        find(pasted, "Quale calciatore era soprannominato Pinturicchio?", "Totti", "Del Piero", "Piero", "Baggio"),
    )

    @Test fun `answer of another question is not clicked`() = assertEquals(
        emptyList<String>(),
        find(pasted, "In quale cucina si usa il wasabi?", "Thailandese", "Giapponese", "Messicana"),
    )

    @Test fun `one line note needs its question`() = assertEquals(
        emptyList<String>(),
        find(pasted, "Chi ha segnato in finale nel 2006?", "Del Piero", "Materazzi"),
    )

    @Test fun `the right question wins over an answer without question`() = assertEquals(
        listOf("Thailandese"),
        find("$pasted\n\nGiapponese", "Il Pad Thai è il piatto di noodles più famoso di quale cucina?", "Giapponese", "Thailandese"),
    )

    @Test fun `answers alone, one per line`() = assertEquals(
        listOf("Sarabanda"),
        find("Nel 1976\nSarabanda\nDi Roma", "Come si chiamava il quiz musicale?", "Sarabanda", "Furore"),
    )

    @Test fun `two answers alone stay ambiguous`() = assertEquals(
        listOf("Sarabanda", "Di Roma"),
        find("Nel 1976\nSarabanda\nDi Roma", "Domanda?", "Sarabanda", "Di Roma").sortedDescending(),
    )

    @Test fun `answer alone found only in the question is not clicked`() = assertEquals(
        emptyList<String>(),
        find("Sarabanda", "Chi conduceva Sarabanda?", "Enrico Papi", "Amadeus"),
    )

    @Test fun `word inside a longer text still matches, but not part of a word`() = assertEquals(
        listOf("Torta al cacao"),
        find("cacao", "Torta al cacao", "cacaotto"),
    )

    @Test fun `different year is a different question`() = assertEquals(
        listOf("Juventus"),
        find("scudetto 2001 Roma\nscudetto 2002 Juventus", "Chi ha vinto lo scudetto nel 2002?", "Roma", "Juventus"),
    )

    @Test fun `questions and answers without empty lines`() = assertEquals(
        listOf("Parigi"),
        find("Capitale della Spagna?\nMadrid\nCapitale della Francia?\nParigi", "Qual è la capitale della Francia?", "Madrid", "Parigi"),
    )

    @Test fun `answer after the question mark`() = assertEquals(
        listOf("Parigi"),
        find("Capitale della Francia? Parigi", "Qual è la capitale della Francia?", "Madrid", "Parigi"),
    )

    @Test fun `option letters and accents are ignored`() = assertEquals(
        listOf("B) Perù"),
        find("- Dove si trova Machu Picchu?\nPeru", "Dove si trova Machu Picchu?", "A) Cile", "B) Perù"),
    )

    @Test fun `short question on its own line`() = assertEquals(
        listOf("Del Piero"),
        find("pinturicchio\nDel Piero\n\ndivin codino\nBaggio", "Chi era soprannominato Pinturicchio?", "Baggio", "Del Piero"),
    )

    @Test fun `notes that fit equally stay ambiguous`() = assertEquals(
        2,
        find("pinturicchio Del Piero\npinturicchio Raffaello", "Chi era Pinturicchio?", "Del Piero", "Raffaello").size,
    )

    @Test fun `negative numbers differ`() = assertEquals(listOf("-5"), find("-5", "5", "-5"))
}
