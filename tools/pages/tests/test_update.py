import json
import tempfile
import unittest
from pathlib import Path

from pictures import BLUE, DAY, LARGE, NIGHT, RED, changed, full_disk

from folder import COMPARISON, read_comparison
from problem import Problem
from raster import Box
from update import Commits, compare_page, page_folder, start_page

ICON = Box(100, 500, 40, 40)


def recolored(name, color=RED):
    return changed(name, (ICON, color))


class Update(unittest.TestCase):
    """What the commands leave in the folders of the pages, one run after another."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.pages = Path(tmp.name)
        self.folder = self.pages / "7-before-after"

    def compared(self, *versions):
        return compare_page(self.folder, list(versions), [], Commits("1111111", "2222222", 7), "en")

    def saved(self):
        return read_comparison(self.folder)

    def data(self, page):
        return json.loads((self.pages / page / "page.json").read_text(encoding="utf-8"))

    def start(self, kind, page):
        return start_page(kind, page, self.pages, "abc1234", "en")

    def test_an_image_redrawn_inside_the_same_change_is_to_look_at_again(self):
        others = [recolored(f"AboutScreenshot{DAY}"), recolored(f"AboutScreenshot{NIGHT}")]
        self.compared(*others, recolored(f"About{LARGE}"))
        (change,) = self.saved().changes

        said = self.compared(*others, changed(f"About{LARGE}", (ICON, RED), (Box(110, 510, 9, 9), BLUE)))

        self.assertEqual([it.id for it in self.saved().changes], [change.id])
        self.assertIn("to look at: images/About-200.png\n", said)

    def test_a_typo_in_the_data_leaves_the_last_comparison_as_it_was(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        before = (self.folder / COMPARISON).read_bytes()
        (self.folder / "page.json").write_text('{"texts": {},}', encoding="utf-8")

        with self.assertRaisesRegex(Problem, "page.json is not valid JSON"):
            self.compared(recolored(f"NoticeScreenshot{DAY}"))

        self.assertEqual((self.folder / COMPARISON).read_bytes(), before)

    def test_a_full_disk_leaves_the_file_that_was_there(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        for name in ("page.json", COMPARISON):
            with self.subTest(name):
                before = (self.folder / name).read_bytes()

                with full_disk(name), self.assertRaises(OSError):
                    self.compared(recolored(f"NoticeScreenshot{DAY}"))

                self.assertEqual((self.folder / name).read_bytes(), before)

    def test_data_that_isnt_utf8_is_refused_and_left_as_it_was(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        written = '{"title": "Emoção"}'.encode("latin-1")
        (self.folder / "page.json").write_bytes(written)

        with self.assertRaisesRegex(Problem, "page.json is not UTF-8"):
            self.compared(recolored(f"NoticeScreenshot{DAY}"))

        self.assertEqual((self.folder / "page.json").read_bytes(), written)

    def test_a_cut_comparison_says_what_to_do(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        file = self.folder / COMPARISON
        file.write_bytes(file.read_bytes()[:50])

        with self.assertRaisesRegex(Problem, f"{COMPARISON} is damaged: delete it and run compare again"):
            self.compared(recolored(f"AboutScreenshot{DAY}"))

    def test_after_a_damaged_comparison_a_page_whose_images_no_longer_differ_gets_an_empty_one(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        (self.folder / COMPARISON).unlink()

        self.assertIn("No saved image differs", self.compared())

        self.assertEqual(self.saved().shots, [])

    def test_a_page_without_a_comparison_gets_none_when_nothing_differs(self):
        self.start("report", "7")
        self.folder = self.pages / "7-report"

        self.assertIn("No saved image differs", self.compared())

        self.assertIsNone(self.saved())

    def test_what_no_longer_differs_leaves_the_page(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        (change,) = self.saved().changes

        said = self.compared()

        self.assertIn("No saved image differs", said)
        self.assertIn(change.id, said)
        self.assertEqual(self.saved().shots, [])
        self.assertFalse((self.folder / "images").exists())

    def test_a_comparison_with_no_difference_starts_no_page(self):
        self.compared()

        self.assertFalse(self.folder.exists())

    def test_the_texts_already_written_stay(self):
        self.compared(recolored(f"AboutScreenshot{DAY}"))
        (change,) = self.saved().changes
        data = self.data("7-before-after")
        self.assertEqual(data["texts"], {"About": {"title": ""}, change.id: ""})
        data["texts"] = {"About": {"title": "Sobre"}, change.id: "Vermelho."}
        (self.folder / "page.json").write_text(json.dumps(data), encoding="utf-8")

        self.compared(recolored(f"AboutScreenshot{DAY}"), recolored(f"NoticeScreenshot{DAY}", BLUE))

        texts = self.data("7-before-after")["texts"]
        self.assertEqual(texts["About"], {"title": "Sobre"})
        self.assertEqual(texts[change.id], "Vermelho.")
        self.assertEqual(texts["Notice"], {"title": ""})

    def test_the_kinds_of_page_of_a_ticket_stand_side_by_side(self):
        self.start("mockup", "321")
        mockup = self.data("321-mockup")

        self.start("report", "321")
        compare_page(self.pages / "321-before-after", [recolored(f"A{DAY}")], [], Commits("1", "2", 321), "en")

        self.assertEqual({it.name for it in self.pages.iterdir()}, {"321-mockup", "321-report", "321-before-after"})
        self.assertEqual(self.data("321-mockup"), mockup)

    def test_a_page_that_is_there_is_left_alone_and_says_how_to_start_another(self):
        self.start("mockup", "321")

        with self.assertRaisesRegex(Problem, "new mockup 321-2"):
            self.start("mockup", "321")

        self.start("mockup", "321-2")
        with self.assertRaisesRegex(Problem, "new mockup 321-3$"):
            self.start("mockup", "321-2")

    def test_a_later_mockup_keeps_the_number_of_its_ticket(self):
        self.start("mockup", "321-2")

        data = self.data("321-2-mockup")
        self.assertEqual(data["source"]["number"], 321)
        self.assertEqual(data["name"], "#321 mockup 2")

    def test_a_page_without_a_ticket_asks_for_its_source(self):
        self.start("report", "architecture-2026-12-25")

        self.assertNotIn("source", self.data("architecture-2026-12-25-report"))

    def test_a_name_that_starts_with_a_date_is_no_ticket(self):
        for name in ("2026-12-25-audit", "2026-12-25", "20261225-audit"):
            with self.subTest(name):
                self.start("report", name)

                data = self.data(f"{name}-report")
                self.assertNotIn("source", data)
                self.assertNotIn("name", data)

    def test_a_name_that_leaves_the_folder_of_the_pages_or_that_windows_keeps_is_refused(self):
        for name in ("../a", "a/b", ".hidden", "", "321.", "con", "NUL.old", "com1"):
            with self.subTest(name), self.assertRaisesRegex(Problem, "can't be the name of a page"):
                page_folder(self.pages, name)

    def test_a_second_page_of_a_pull_request_has_a_title_of_its_own(self):
        names = {
            "350-before-after": None,
            "350-2-before-after": "#350 before and after 2",
            "icons": "#350 before and after icons",
        }
        for folder, name in names.items():
            with self.subTest(folder):
                versions = [recolored(f"AboutScreenshot{DAY}")]
                compare_page(self.pages / folder, versions, [], Commits("1111111", "2222222", 350), "en")

                data = self.data(folder)
                self.assertEqual(data["source"]["number"], 350)
                self.assertEqual(data.get("name"), name)


if __name__ == "__main__":
    unittest.main()
