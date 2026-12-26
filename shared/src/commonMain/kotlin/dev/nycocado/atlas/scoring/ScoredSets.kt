package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardLibrary
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.GenePool

// The sets whose every scoring card has its rule; a game's cards come only from these.
val scoredSets: Set<String> = setOf("classic")

val CardLibrary.scoredGenePools: List<GenePool>
    get() = cards.orEmpty().filterIsInstance<GenePool>().filter { it.set in scoredSets }

val CardLibrary.scoredCatastrophes: List<Catastrophe>
    get() = cards.orEmpty().filterIsInstance<Catastrophe>().filter { it.set in scoredSets }

// For what the screens say of them, in release order.
val CardLibrary.scoredSetNames: List<String>
    get() = setsToChoose.filter { it.id in scoredSets }.map { it.name }
