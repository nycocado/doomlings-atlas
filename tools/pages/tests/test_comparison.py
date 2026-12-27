import unittest

from pictures import BLUE, DAY, GRAYS, LARGE, NIGHT, RED, changed, gone, new, screen, version

from comparison import Status, compare, pairs
from raster import Box

ICON = Box(100, 500, 40, 40)
OTHER = Box(10, 10, 80, 30)


def recolored(name, at=ICON, color=RED):
    return changed(name, (at, color))


class Compare(unittest.TestCase):
    def test_the_same_change_in_both_themes_and_at_200_is_one_change_of_one_screen(self):
        comparison = compare(
            [
                recolored(f"AboutScreenshot{DAY}"),
                recolored(f"AboutScreenshot{NIGHT}", color=BLUE),
                recolored(f"About{LARGE}", at=Box(140, 560, 60, 60)),
            ]
        )

        (change,) = comparison.changes
        self.assertEqual(change.screen, "About")
        self.assertEqual([comparison.shots[it.shot].variant for it in change.places], ["light", "dark", "200%"])
        self.assertEqual([it.name for it in comparison.screens], ["About"])

    def test_the_same_change_in_many_screens_is_one_change_of_one_of_them(self):
        names = ["CompendiumUpdate", "Compendium", "CompendiumPortuguese"]

        comparison = compare([recolored(f"{it}Screenshot{DAY}") for it in names])

        (change,) = comparison.changes
        self.assertEqual(change.screen, "Compendium")
        self.assertEqual(
            [it.name for it in comparison.also_in(change)],
            ["CompendiumPortuguese", "CompendiumUpdate"],
        )
        self.assertEqual([it.name for it in comparison.screens if it.changes], ["Compendium"])
        self.assertEqual(len(comparison.shots), 3)

    def test_the_same_change_drawn_half_a_pixel_aside_is_still_the_same(self):
        def soft(name, x, edge):
            return changed(name, (Box(x, 500, 40, 40), RED), (Box(x, 500, 1, 40), edge))

        comparison = compare([soft(f"AboutScreenshot{DAY}", 100, GRAYS[8]), soft(f"NoticeScreenshot{DAY}", 160, RED)])

        self.assertEqual(len(comparison.changes), 1)

    def test_different_words_of_the_same_size_are_not_joined(self):
        def word(name, *letters):
            return changed(name, *((Box(100 + it, 500, 4, 30), RED) for it in letters))

        comparison = compare(
            [word(f"AboutScreenshot{DAY}", 0, 10, 30, 46), word(f"NoticeScreenshot{DAY}", 0, 16, 36, 46)]
        )

        self.assertEqual(len(comparison.changes), 2)

    def test_a_change_at_almost_the_same_place_in_both_themes_is_one(self):
        # Taller in the dark, where there is another change too, so neither the look nor the order says they are one.
        for height, count in ((79, 2), (80, 3)):
            with self.subTest(height):
                dark = changed(f"AboutScreenshot{NIGHT}", (OTHER, BLUE), (Box(100, 500, 40, height), BLUE))

                comparison = compare([recolored(f"AboutScreenshot{DAY}"), dark])

                self.assertEqual(len(comparison.changes), count)

    def test_two_screens_that_only_differ_in_case_have_files_of_their_own(self):
        comparison = compare([recolored(f"AboutScreenshot{DAY}"), recolored(f"ABOUTScreenshot{DAY}")])

        files = [file for shot in comparison.shots for file in shot.files]
        self.assertEqual(len({it.lower() for it in files}), len(files), files)

    def test_different_changes_are_not_joined(self):
        comparison = compare([recolored(f"AboutScreenshot{DAY}"), recolored(f"NoticeScreenshot{DAY}", at=OTHER)])

        self.assertEqual([it.screen for it in comparison.changes], ["About", "Notice"])

    def test_a_screen_with_its_own_change_lists_only_that_one(self):
        both = changed(f"NoticeScreenshot{DAY}", (ICON, RED), (OTHER, BLUE))

        comparison = compare([recolored(f"AboutScreenshot{DAY}"), both])

        # The screen with the most changes shows them all, so the other one has nothing of its own.
        self.assertEqual([it.screen for it in comparison.changes], ["Notice", "Notice"])
        also = [screen.name for change in comparison.changes for screen in comparison.also_in(change)]
        self.assertEqual(also, ["About"])

    def test_new_and_gone_screens_are_listed_with_every_image(self):
        comparison = compare(
            [new(f"ScoreScreenshot{DAY}"), new(f"ScoreScreenshot{NIGHT}"), gone(f"OldScreenshot{DAY}")]
        )

        self.assertEqual(
            {screen.name: [comparison.shots[it].status for it in screen.shots] for screen in comparison.screens},
            {"Old": [Status.GONE], "Score": [Status.NEW, Status.NEW]},
        )

    def test_equal_pixels_are_no_change_but_stay_accounted_for(self):
        comparison = compare([changed(f"AScreenshot{DAY}")])

        self.assertEqual([it.status for it in comparison.shots], [Status.SAME])
        self.assertEqual(comparison.changes, [])

    def test_an_image_with_another_hash_is_the_same_preview(self):
        versions = pairs(
            ["dir/AboutScreenshot_f5130058_0.png", f"dir/OldNameScreenshot{DAY}", f"dir/GoneScreenshot{DAY}"],
            ["dir/AboutScreenshot_54eb4331_0.png", f"dir/NewNameScreenshot{DAY}", f"dir/AddedScreenshot{DAY}"],
            renames={f"dir/OldNameScreenshot{DAY}": f"dir/NewNameScreenshot{DAY}"},
        )

        self.assertEqual(
            versions,
            [
                ("dir/AboutScreenshot_f5130058_0.png", "dir/AboutScreenshot_54eb4331_0.png"),
                (f"dir/OldNameScreenshot{DAY}", f"dir/NewNameScreenshot{DAY}"),
                (f"dir/GoneScreenshot{DAY}", None),
                (None, f"dir/AddedScreenshot{DAY}"),
            ],
        )

    def test_a_screen_that_was_renamed_says_its_old_name(self):
        old, renamed = f"dir/OldNameScreenshot{DAY}", f"dir/NewNameScreenshot{DAY}"

        comparison = compare([version(old, renamed, screen(), screen((ICON, RED)))])

        self.assertEqual([(it.screen, it.renamed_from) for it in comparison.shots], [("NewName", "OldName")])

    def test_an_id_stays_the_same_when_only_another_change_comes_before_it(self):
        (alone,) = compare([recolored(f"AboutScreenshot{DAY}")]).changes
        second = compare([changed(f"AboutScreenshot{DAY}", (ICON, RED), (OTHER, BLUE))]).changes[1]

        self.assertEqual(second.id, alone.id)

    def test_an_id_never_changes(self):
        # From the first version of the tool, in Kotlin: the texts already written are under ids like this one.
        (change,) = compare([recolored(f"AboutScreenshot{DAY}")]).changes

        self.assertEqual(change.id, "About-f6ee")

    def test_variants_that_did_not_change_are_named(self):
        comparison = compare([recolored(f"AboutScreenshot{DAY}")], unchanged=[f"dir/AboutScreenshot{NIGHT}"])

        self.assertEqual([it.unchanged for it in comparison.screens], [["dark"]])

    def test_previews_with_the_same_name_in_two_files_are_two_screens(self):
        comparison = compare(
            [new(f"CardTestKt/AboutScreenshot{DAY}"), new(f"GameTestKt/AboutScreenshot{DAY}")],
            unchanged=[f"dir/GameTestKt/AboutScreenshot{NIGHT}"],
        )

        self.assertEqual([it.name for it in comparison.screens], ["CardTestKt.About", "GameTestKt.About"])
        self.assertEqual([it.unchanged for it in comparison.screens], [[], ["dark"]])
        self.assertEqual(len({it.after_file for it in comparison.shots}), 2)

    def test_folders_with_the_same_name_are_told_apart_by_the_ones_around_them(self):
        comparison = compare(
            [new(f"cards/ScreenTestKt/AboutScreenshot{DAY}"), new(f"game/ScreenTestKt/AboutScreenshot{DAY}")]
        )

        self.assertEqual(
            [it.name for it in comparison.screens],
            ["cards.ScreenTestKt.About", "game.ScreenTestKt.About"],
        )

    def test_variants_that_only_the_hash_tells_apart_have_a_file_each(self):
        comparison = compare([new(f"AboutScreenshot{DAY}"), new("AboutScreenshot_Light_ffffffff_0.png")])

        self.assertEqual([it.name for it in comparison.screens], ["About"])
        self.assertEqual(len({it.after_file for it in comparison.shots}), 2)


if __name__ == "__main__":
    unittest.main()
