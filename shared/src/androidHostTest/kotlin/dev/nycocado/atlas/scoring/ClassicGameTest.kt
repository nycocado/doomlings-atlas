package dev.nycocado.atlas.scoring

import dev.nycocado.atlas.card.CardAssets
import dev.nycocado.atlas.card.CardColor.Blue
import dev.nycocado.atlas.card.CardColor.Green
import dev.nycocado.atlas.card.CardColor.Purple
import dev.nycocado.atlas.card.Catastrophe
import dev.nycocado.atlas.card.Trait
import dev.nycocado.atlas.card.decodeCards
import kotlin.test.Test
import kotlin.test.assertEquals

// Invented Classic games scored end to end on the real card data, each score worked out by hand from the printed cards
// and the rulesheet's order: World's End, face values, Drop of Life and compass stars.
class ClassicGameTest {
    private val classic = decodeCards(CardAssets.cardsJson).filter { it.set == "classic" }
    private val traits = classic.filterIsInstance<Trait>()
    private val catastrophes = classic.filterIsInstance<Catastrophe>().associateBy { it.name }

    // By name, or by the id's last part for Kidney and Swarm, which have several cards.
    private fun card(key: String) =
        traits.singleOrNull { it.id == "classic/traits/$key" } ?: traits.single { it.name == key }

    private fun player(
        name: String,
        vararg pile: String,
        genePoolSize: Int,
        choices: Choices = Choices(),
    ) = Player(name, pile.map(::card), emptyList(), genePoolSize, 0, choices)

    // The rules a game must follow: each card in one place only and at most 2 dominants per pile.
    private fun game(
        catastropheNames: List<String>,
        vararg players: Player,
    ): FinishedGame {
        val ids = players.flatMap { it.pile }.map { it.id }
        require(ids.size == ids.toSet().size) { "a card is in two places: $ids" }
        require(players.all { player -> player.pile.count { it.dominant } <= 2 }) { "a pile has more than 2 dominants" }
        return FinishedGame(players.toList(), catastropheNames.map(catastrophes::getValue))
    }

    private fun List<List<PlayerScore>>.names() = map { group -> group.map { it.player.name } }

    @Test
    fun threePlayersEndOnIceAge() {
        val game =
            game(
                listOf("Mega Tsunami", "Pulse Event", "Ice Age"),
                player("Ana", "Apex Predator", "kidney", "kidney-2", "Antlers", "Bark", "Altruistic", genePoolSize = 6),
                player("Ben", "Pack Behavior", "Overgrowth", "Leaves", "Trunk", "Blubber", genePoolSize = 4),
                player(
                    "Cy",
                    "Sentience",
                    "Adorable",
                    "Big Ears",
                    "Fangs",
                    genePoolSize = 5,
                    choices = Choices(sentience = Purple),
                ),
            )
        val scores = game.score()

        // Ana: Ice Age -4 (Apex Predator, 2 Kidneys, Antlers). Faces 4 + 3 + 2 = 9. Apex Predator +4 (6 traits against
        // 5), each Kidney 2, Altruistic 6. -4 + 9 + 4 + 4 + 6 = 19.
        // Ben: no red. Faces 3 - 1 + 1 + 1 + 4 = 8. Pack Behavior 2 (4 greens, 1 blue), Overgrowth 4. 14.
        // Cy: Ice Age -2 (Sentience, Fangs). Faces 2 + 4 + 1 + 1 = 8. Sentience on purple 2. 8.
        assertEquals(listOf(19, 14, 8), scores.map { it.score })
        assertEquals(listOf(listOf("Ana"), listOf("Ben"), listOf("Cy")), ranking(scores).names())
    }

    @Test
    fun fourPlayersEndOnThePrepperChoice() {
        val game =
            game(
                listOf("Ice Age", "Super Volcano", "Grey Goo"),
                player(
                    "Ana",
                    "Prepper",
                    "Viral",
                    "swarm",
                    "swarm-2",
                    "Gratitude",
                    genePoolSize = 3,
                    choices = Choices(viral = Blue, prepper = catastrophes.getValue("Super Volcano")),
                ),
                player(
                    "Ben",
                    "Faith",
                    "Blubber",
                    "Scutes",
                    "Egg Clusters",
                    "swarm-3",
                    "Mindful",
                    genePoolSize = 5,
                    choices = Choices(faith = FaithChange(Blue, Green)),
                ),
                player("Cy", "Immunity", "Automimicry", "Costly Signaling", "Confusion", "Flight", genePoolSize = 5),
                player("Di", "Tiny", "Echolocation", "Gills", genePoolSize = 5),
            )
        val scores = game.score()

        // Prepper ends on Super Volcano, -1 for each blue trait; Grey Goo, the 3rd, would take 5 from Ben.
        // Ana: no blue. Faces 2 + 2 = 4. Each Swarm 3 (3 in all piles), Gratitude 2 (purple, green). 4 + 6 + 2 = 12.
        // Ben: Faith turns his blues green, so Super Volcano, Egg Clusters and Viral count 0. Faces 4 + 4 + 3 - 1 = 10.
        // Swarm 3, Mindful 2 (Faith, itself). 15.
        // Cy: Super Volcano -4 (Immunity, Automimicry, Costly Signaling, Flight). Faces 4 - 1 - 2 - 2 + 2 = 1. Immunity 6
        // (3 negative face values), Viral -4. -4 + 1 + 6 - 4 = -1.
        // Di: Super Volcano -3. Faces 17 + 4 + 1 = 22. Tiny -3, Viral -3. 13.
        assertEquals(listOf(12, 15, -1, 13), scores.map { it.score })
        assertEquals(listOf(listOf("Ben"), listOf("Di"), listOf("Ana"), listOf("Cy")), ranking(scores).names())
    }

    @Test
    fun sixPlayersEndOnAiTakeoverWithDenialAndATie() {
        val game =
            game(
                listOf("Overpopulation", "The Big One", "AI Takeover"),
                player(
                    "Ana",
                    "Denial",
                    "Altruistic",
                    "Mindful",
                    "Fear",
                    genePoolSize = 7,
                    choices = Choices(denial = true),
                ),
                player("Ben", "Optimistic Nihilism", "Flatulence", "Just", "Antlers", genePoolSize = 5),
                player("Cy", "Gratitude", "Bark", "Adorable", "Quick", genePoolSize = 2),
                player("Di", "Random Fertilization", "kidney", "Delicious", genePoolSize = 8),
                player("Ed", "Heroic", "Symbiosis", "Blubber", "Fangs", genePoolSize = 4),
                player("Fi", "Introspective", "Doting", "Self-Awareness", genePoolSize = 1),
            )
        val scores = game.score()

        // AI Takeover: each non-dominant colorless trait is worth 2, its rule ignored.
        // Ana: Denial ignored it. Faces 4 + 1 = 5, Altruistic 7, Mindful 4 (Denial, Altruistic, itself, Fear). 16.
        // Ben: Flatulence and Just 2 each; Optimistic Nihilism, dominant, keeps its 4. 4 + 4 + 3 = 11.
        // Cy: Gratitude 2, no color count. 2 + 2 + 4 + 2 = 10.
        // Di: Delicious 2. Random Fertilization 8, Kidney 1. 11.
        // Ed: no colorless. Faces 7 + 3 + 4 + 1 = 15, Symbiosis 2 (lowest color: 1 trait). 17.
        // Fi: all 3 colorless, 6.
        assertEquals(listOf(16, 11, 10, 11, 17, 6), scores.map { it.score })
        assertEquals(
            listOf(listOf("Ed"), listOf("Ana"), listOf("Ben", "Di"), listOf("Cy"), listOf("Fi")),
            ranking(scores).names(),
        )
        // The table breaks the tie its own way: Di before Ben.
        assertEquals(
            listOf(listOf("Ed"), listOf("Ana"), listOf("Di"), listOf("Ben"), listOf("Cy"), listOf("Fi")),
            ranking(scores, tieOrder = listOf(3, 1)).names(),
        )
    }
}
