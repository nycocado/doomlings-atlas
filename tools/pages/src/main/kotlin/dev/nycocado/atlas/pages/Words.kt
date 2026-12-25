package dev.nycocado.atlas.pages

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the commands write on a page by themselves, in its language. page.js has the words of the template. */
class Words(
    val screens: String,
    val changed: String,
    val changedHint: String,
    val new: String,
    val otherNew: String,
    val newHint: String,
    val gone: String,
    val goneHint: String,
    val chipChanged: String,
    val chipNew: String,
    val chipGone: String,
    val light: String,
    val dark: String,
    val also: String,
    val sameAs: String,
    val renamed: String,
    val movedDown: String,
    val movedUp: String,
    val all: String,
    val nothing: String,
    val columns: List<String>,
    val notShown: String,
    val notChecked: String,
    val findings: String,
    val kinds: Map<String, String>,
    private val dates: String,
    private val locale: Locale,
) {
    fun date(day: LocalDate): String = DateTimeFormatter.ofPattern(dates, locale).format(day).replace(".", "")

    /** The name of the variant of an image: its theme and font scale, or the preview's own name for it. */
    fun variant(name: String) = name.split(" ").joinToString(" ") { mapOf("light" to light, "dark" to dark)[it] ?: it }

    companion object {
        private val PORTUGUESE =
            Words(
                screens = "Telas",
                changed = "O que mudou",
                changedHint = "Clique ou toque numa imagem para trocar entre antes e depois no mesmo lugar.",
                new = "Telas novas",
                otherNew = "Outras telas novas",
                newHint = "Clique ou toque numa imagem para ampliar e ver todas as versões dela.",
                gone = "Telas que saíram",
                goneHint = "Como eram antes.",
                chipChanged = "Mudou",
                chipNew = "Nova",
                chipGone = "Saiu",
                light = "Claro",
                dark = "Escuro",
                also = "Também em",
                sameAs = "Mesma mudança de",
                renamed = "Antes se chamava",
                movedDown = "O que vem depois desceu %s px, sem outra mudança.",
                movedUp = "O que vem depois subiu %s px, sem outra mudança.",
                all = "Todas as imagens do PR",
                nothing = "Nenhuma imagem guardada está diferente.",
                columns = listOf("Tela", "Onde ver", "Mudaram", "Novas", "Saíram", "Iguais"),
                notShown = "O que as imagens não mostram",
                notChecked = "O que não foi verificado",
                findings = "Problemas",
                kinds = mapOf("before-after" to "Antes e depois", "mockup" to "Mockup", "report" to "Relatório"),
                dates = "d MMM yyyy",
                locale = Locale.forLanguageTag("pt-BR"),
            )
        private val ENGLISH =
            Words(
                screens = "Screens",
                changed = "What changed",
                changedHint = "Click or tap an image to switch between before and after in place.",
                new = "New screens",
                otherNew = "Other new screens",
                newHint = "Click or tap an image to enlarge it and see all its versions.",
                gone = "Screens that are gone",
                goneHint = "As they were before.",
                chipChanged = "Changed",
                chipNew = "New",
                chipGone = "Gone",
                light = "Light",
                dark = "Dark",
                also = "Also in",
                sameAs = "Same change as",
                renamed = "Used to be called",
                movedDown = "What follows moved %s px down, with no other change.",
                movedUp = "What follows moved %s px up, with no other change.",
                all = "All the images of the PR",
                nothing = "No saved image is different.",
                columns = listOf("Screen", "Where to see it", "Changed", "New", "Gone", "Equal"),
                notShown = "What the images don't show",
                notChecked = "What wasn't checked",
                findings = "Findings",
                kinds = mapOf("before-after" to "Before and after", "mockup" to "Mockup", "report" to "Report"),
                dates = "d MMM yyyy",
                locale = Locale.ENGLISH,
            )

        fun of(language: String): Words =
            when (language.substringBefore('-')) {
                "pt" -> PORTUGUESE
                "en" -> ENGLISH
                else -> throw Problem("no words for the language $language: add them to Words.kt and to page.js")
            }
    }
}
