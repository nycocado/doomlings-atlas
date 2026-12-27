import itertools
import json
import tempfile
import unittest
from dataclasses import replace
from pathlib import Path
from unittest import mock

from pictures import (
    BLUE,
    DAY,
    LARGE,
    RED,
    WEBPS,
    changed,
    exif,
    fill,
    full_disk,
    gone,
    new,
    photo,
    png,
    rows,
    screen,
    stopped_at,
    version,
)

from comparison import compare
from comparison_blocks import Texts, comparison_blocks, unaccounted
from crops import crop_around
from folder import read_comparison, save_comparison, save_images
from number_places import Mark, number_places
from page import Source, build, published
from problem import Problem
from raster import Box, Raster, Size
from update import Commits, compare_page
from words import Words

ROOT = Path(__file__).resolve().parents[3]
CODE = "one\n    two\n        three\n    four\nfive\n"
HOME = str(Path.home())

COMPARISON = {"type": "comparison"}


def of_type(blocks, kind):
    return [it for it in blocks if it["type"] == kind]


def item_of(blocks, source):
    (item,) = [it for it in blocks if it.get("source") == source]
    return item


def to_look_at(said):
    (line,) = [it for it in said.splitlines() if it.startswith("  to look at: ")]
    return set(line.partition(": ")[2].split(", "))


class PageTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        self.source = Source(ROOT, "https://github.com/a/b", lambda commit, path: CODE)

    def page(self, *blocks, **more):
        data = {"kind": "report", "title": "A title", "commit": "abc1234", "summary": {"title": "The end"}}
        self.write("page.json", json.dumps({**data, "source": {}, **more, "blocks": list(blocks)}))

    def write(self, name, content):
        file = self.folder / name
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(content if isinstance(content, bytes) else content.encode())

    def build(self):
        return build(self.folder, self.source)

    def built(self):
        self.build()
        return json.loads(
            (self.folder / "page/data.js").read_text(encoding="utf-8").removeprefix("window.PAGE = ").rstrip(";\n")
        )

    def blocks(self):
        return self.built()["blocks"]

    def assert_problem(self, *words):
        with self.assertRaises(Problem) as raised:
            self.build()
        for word in words:
            self.assertIn(word, str(raised.exception))
        return str(raised.exception)

    def save(self, comparison, versions):
        save_images(comparison, versions, self.folder)
        save_comparison(comparison, self.folder)

    def comparison(self):
        """A comparison of one changed screen, seen in another too, and two new ones."""
        icons = [(Box(100, 500, 40, 40), RED), (Box(100, 100, 40, 40), RED)]
        versions = [
            changed(f"About{DAY}", *icons),
            changed(f"AboutUpdate{DAY}", *icons),
            version(None, f"dir/Score{DAY}", after=screen(*icons)),
            version(None, f"dir/Token{DAY}", after=screen(*icons)),
        ]
        comparison = replace(compare(versions), base="1111111", head="2222222", pr=7)
        self.save(comparison, versions)
        return comparison

    def ids(self):
        return [it.id for it in self.comparison().changes]


class ComparisonOnThePage(PageTest):
    def compared(self, versions, unchanged=(), **texts):
        """The blocks of the page of a comparison."""
        comparison = compare(versions, [f"dir/{it}" for it in unchanged])
        self.save(replace(comparison, base="1111111", head="2222222"), versions)
        self.page(COMPARISON, texts=texts)
        return self.blocks()

    def recolored(self, name):
        return changed(name, (Box(100, 500, 40, 40), RED))

    def test_a_comparison_shows_each_change_once_and_counts_every_image(self):
        first, second = self.ids()
        texts = {"About": {"title": "The About screen"}, first: "First.", second: "Second."}
        self.page(COMPARISON, texts={**texts, "Score": {"title": "The score"}, "Token": {"title": "A token"}})

        blocks = self.blocks()

        (item,) = of_type(blocks, "item")
        self.assertEqual(item["number"], 1)
        self.assertEqual([it["id"] for it in item["blocks"][0]["points"]], ["1a", "1b"])
        self.assertEqual(item["facts"][0][1], "AboutUpdate")
        (gallery,) = of_type(blocks, "gallery")
        self.assertEqual([it["number"] for it in gallery["images"]], [2, 3])
        (table,) = of_type(blocks, "table")
        self.assertEqual(table["rows"][-1], ["**Total**", "", "2", "2"])

    def test_a_change_without_text_is_named(self):
        first, second = self.ids()
        self.page(COMPARISON, texts={"About": {"title": "About"}, first: "First.", "Score": {"title": ""}})

        self.assertEqual(self.build().missing, [second, "Score.title", "Token.title"])

    def test_one_text_can_cover_several_changes(self):
        self.page(COMPARISON, texts={" ".join(self.ids()): "Both."})

        (item,) = of_type(self.blocks(), "item")
        (point,) = item["blocks"][0]["points"]
        self.assertEqual(point["text"], "Both.")
        self.assertEqual(point["at"][0], [100, 100, 40, 440])

    def test_a_text_for_a_change_that_is_gone_is_a_problem(self):
        self.comparison()
        self.page(COMPARISON, texts={"About-0000": "Old."})

        self.assert_problem("About-0000")

    def test_a_new_screen_with_points_is_shown_whole(self):
        self.comparison()
        point = {"text": "Cut off", "doubt": True, "at": [10, 700, 200, 50]}
        self.page(COMPARISON, texts={"Score": {"title": "The score", "points": [point]}})

        items = of_type(self.blocks(), "item")

        self.assertEqual([it["number"] for it in items], [1, 2])
        self.assertEqual(items[1]["blocks"][0]["points"][0]["id"], "2a")

    def test_a_new_variant_of_a_screen_whose_change_is_shown_elsewhere_is_on_the_page(self):
        names = [f"Dock{DAY}", f"DockLarge{DAY}", "Dock_Dark_d19fbf1f_0.png"]

        item = item_of(self.compared([*map(self.recolored, names), new(f"DockLarge{LARGE}")]), "DockLarge")

        self.assertEqual(item["blocks"][0]["images"][0]["src"], "img/DockLarge-200.png")
        self.assertIn("[[1]]", str(item["facts"]))

    def test_variants_that_came_and_went_are_on_the_page(self):
        blocks = self.compared(
            [
                new(f"Renamed{DAY}"),
                new(f"Extra{LARGE}"),
                gone("Renamed_Day_b29dc7a7_0.png"),
                changed(f"Extra{DAY}"),
            ]
        )

        self.assertEqual(
            [it["src"] for it in item_of(blocks, "Renamed")["blocks"][0]["images"]],
            ["img/Renamed-light.png", "img/Renamed-day-before.png"],
        )
        self.assertEqual(item_of(blocks, "Extra")["blocks"][0]["images"][0]["src"], "img/Extra-200.png")

    def test_a_screen_that_only_gains_or_loses_a_variant_is_neither_new_nor_gone(self):
        blocks = self.compared([new(f"About{LARGE}"), gone(f"Notice{LARGE}")], [f"About{DAY}", f"Notice{DAY}"])

        self.assertEqual(of_type(blocks, "gallery"), [])
        self.assertEqual(item_of(blocks, "About")["chip"]["text"], "Mudou")
        self.assertEqual(item_of(blocks, "Notice")["blocks"][0]["images"][0]["label"], "200% · Saiu")

    def test_a_new_variant_of_a_changed_screen_can_have_points(self):
        point = {"text": "Cut", "image": "200%", "at": [9, 9, 50, 50]}
        versions = [self.recolored(f"About{DAY}"), new(f"About{LARGE}")]

        pair, images = item_of(self.compared(versions, About={"title": "A", "points": [point]}), "About")["blocks"]

        self.assertEqual([it["image"] for it in images["points"]], [0])
        self.assertEqual([it["id"] for it in pair["points"]], ["1a"])
        self.assertEqual([it["id"] for it in images["points"]], ["1b"])

    def test_a_point_of_a_screen_written_as_plain_text_is_named_with_its_place(self):
        for points, place in ((["Cut"], "points[0]: an object"), ("Cut", "points: a list")):
            with self.subTest(place), self.assertRaises(Problem) as raised:
                self.compared([new(f"About{DAY}")], About={"title": "A", "points": points})

            self.assertIn(f"texts.About.{place} goes here", str(raised.exception))

    def test_points_that_have_no_image_to_be_on_are_a_problem(self):
        with self.assertRaisesRegex(Problem, r"texts\.About\.points"):
            self.compared([self.recolored(f"About{DAY}")], About={"title": "A", "points": [{"text": "Cut"}]})

    def test_an_image_of_the_comparison_that_is_nowhere_on_the_page_is_named(self):
        comparison = self.comparison()
        blocks = comparison_blocks(comparison, Texts({}), Words.of("en"))
        self.assertEqual(unaccounted(comparison, blocks), [])

        self.assertEqual(
            sorted(unaccounted(comparison, of_type(blocks, "table"))),
            [
                "images/About-light-before.png",
                "images/About-light.png",
                "images/AboutUpdate-light-before.png",
                "images/AboutUpdate-light.png",
                "images/Score-light.png",
                "images/Token-light.png",
            ],
        )

    def test_a_build_stops_at_an_image_of_the_comparison_that_the_page_leaves_out(self):
        self.comparison()
        self.page(COMPARISON)

        with mock.patch("page.comparison_blocks", lambda *it: of_type(comparison_blocks(*it), "table")):
            self.assert_problem("the page neither shows nor names", "images/Score-light.png")

    def test_a_change_inside_what_moved_is_enlarged_where_it_was_and_where_it_is(self):
        before = rows(screen((Box(20, 40, 360, 60), BLUE)), 140, 5)
        after = fill(rows(screen((Box(20, 40, 360, 90), BLUE)), 170, 5), Box(300, 380, 40, 40), RED)
        name = f"dir/About{DAY}"

        (pair,) = item_of(self.compared([version(name, name, before, after)]), "About")["blocks"]

        point = next(it for it in pair["points"] if it["at"] == [[300, 380, 40, 40]])
        self.assertEqual(point["atBefore"], [[300, 350, 40, 40]])
        self.assertEqual(point["crop"], [[190, 341, 210, 118]])
        self.assertEqual(point["cropBefore"], [[190, 311, 210, 118]])

    def test_a_compare_that_stops_anywhere_is_as_before_or_says_to_run_it_again(self):
        def changed_to(color):
            return [changed(f"{it}Screenshot{DAY}", (Box(100, 500, 40, 40), color)) for it in ("About", "Dock")]

        def run(color):
            return compare_page(self.folder, changed_to(color), [], Commits("1111111", "2222222", 7), "en")

        def files():
            found = (it for it in self.folder.rglob("*") if it.is_file())
            return {it.relative_to(self.folder).as_posix(): it.read_bytes() for it in found if "page" not in it.parts}

        for old in (None, RED):
            with tempfile.TemporaryDirectory() as folder:
                self.folder = Path(folder, "7-before-after")
                if old:
                    run(old)
                before, said = files(), run(BLUE)
                after = files()
            for stop in itertools.count(1):
                with self.subTest(old=old, stop=stop), tempfile.TemporaryDirectory() as folder:
                    self.folder = Path(folder, "7-before-after")
                    if old:
                        run(old)
                    with stopped_at(stop) as writes:
                        try:
                            run(BLUE)
                        except KeyboardInterrupt:
                            pass
                    if len(writes) < stop:
                        break
                    if not old or files() != before:
                        self.assert_problem("run compare again" if old else "compare first")

                    again = run(BLUE)

                    self.assertEqual(files(), after)
                    for change in read_comparison(self.folder).changes:
                        self.assertIn(change.id, again)
                    if old:
                        # After a stop, also the images that are the same as before.
                        self.assertLessEqual(to_look_at(said), to_look_at(again))
            self.assertGreater(stop, 5)

    def test_a_cut_comparison_says_what_to_do(self):
        self.comparison()
        self.page(COMPARISON)
        for cut in ('{"shots":[', "{}", "[]"):
            with self.subTest(cut):
                self.write("comparison.json", cut)

                self.assert_problem("comparison.json is damaged: delete it and run compare again")

    def test_a_page_written_by_hand_builds_beside_a_comparison(self):
        self.comparison()
        self.page({"type": "gallery", "images": [{"src": "images/Score-light.png"}]})

        self.assertEqual(self.blocks()[0]["images"][0]["src"], "img/Score-light.png")

    def test_a_page_written_by_hand_builds_with_the_empty_texts_that_compare_leaves(self):
        self.page({"type": "text", "text": "By hand."})
        compare_page(self.folder, [self.recolored(f"About{DAY}")], [], Commits("1111111", "2222222"), "en")
        self.assertIn("texts", json.loads((self.folder / "page.json").read_text(encoding="utf-8")))

        self.assertTrue(self.build().leaves_comparison_out)
        self.assertEqual(self.blocks()[0]["text"], "By hand.")

        self.page(COMPARISON)
        self.assertFalse(self.build().leaves_comparison_out)

    def test_a_written_text_of_a_comparison_that_the_page_doesnt_show_is_a_problem(self):
        self.comparison()
        nothing = {"type": "text", "text": "Nothing."}
        self.page(nothing, texts={"Score": {"title": ""}, "About": {"title": "The About screen"}})
        self.assert_problem('no comparison block on the page for the text of "About"')

        self.page(nothing, texts={"Score": {"title": None, "full": True}})
        self.assertTrue(self.build().leaves_comparison_out)

    def test_the_index_of_a_comparison_is_at_the_top_of_the_page(self):
        self.comparison()
        self.page({"type": "section", "title": "By hand"}, {"type": "item", "title": "One"}, COMPARISON)

        types = [it["type"] for it in self.blocks()]

        self.assertEqual(types[:5], ["index", "section", "item", "section", "item"])
        self.assertEqual(types.count("index"), 1)

    def test_a_page_with_an_index_of_its_own_keeps_only_that_one(self):
        self.comparison()
        self.page({"type": "text", "text": "First."}, {"type": "index", "title": "Mine"}, COMPARISON)

        blocks = self.blocks()

        self.assertEqual([it["title"] for it in of_type(blocks, "index")], ["Mine"])
        self.assertEqual(blocks[1]["type"], "index")

    def test_an_index_inside_another_block_is_the_pages_own_too(self):
        self.comparison()
        index = {"type": "index", "title": "Mine"}
        item = {"type": "item", "title": "One"}
        pages = {
            "in an item": ([{**item, "blocks": [index]}, COMPARISON], {}),
            "beside an item in an item": ([{**item, "blocks": [{**item, "beside": [index]}]}, COMPARISON], {}),
            "in the summary": ([COMPARISON], {"summary": {"title": "The end", "blocks": [index]}}),
        }
        for place, (blocks, more) in pages.items():
            with self.subTest(place):
                self.page(*blocks, **more)

                self.assertEqual(json.dumps(self.built()).count('"type": "index"'), 1)

    def test_a_comparison_inside_an_item_is_a_problem(self):
        self.comparison()
        self.page(COMPARISON, {"type": "item", "title": "A", "blocks": [COMPARISON]})

        self.assert_problem("blocks[1].blocks[0]")

    def test_a_comparison_with_nothing_left_says_so(self):
        self.save(replace(compare([]), base="1111111", head="2222222"), [])
        self.page(COMPARISON)

        self.assertEqual([it["type"] for it in self.blocks()], ["text"])

    def test_a_doubt_without_words_is_named(self):
        first, second = self.ids()
        texts = {"About": {"title": "About"}, first: {"text": "", "doubt": True}, second: "Second."}
        score = {"title": "Score", "points": [{"text": ""}]}
        self.page(COMPARISON, texts={**texts, "Score": score, "Token": {"title": "Token"}})

        self.assertEqual(self.build().missing, [first, "Score.points[0].text"])


class Data(PageTest):
    def test_a_text_refers_to_a_number_by_id(self):
        one, two = {"type": "item", "title": "One"}, {"type": "item", "id": "two", "title": "Two"}
        self.page(one, two, decision={"title": "Is [[two]] worth it?"})

        self.assertEqual(self.built()["decision"]["title"], "Is [[2]] worth it?")

    def test_a_reference_to_nothing_is_a_problem(self):
        self.page({"type": "text", "text": "See [[nowhere]]"})

        self.assert_problem("nowhere")

    def test_code_comes_from_the_commit_without_its_indentation(self):
        self.page({"type": "code", "path": "a/B.kt", "lines": "2-4", "note": "why"})

        (code,) = self.blocks()

        self.assertEqual(code["code"], ["two", "    three", "four"])
        self.assertEqual(code["from"], 2)

    def test_code_past_the_end_of_the_file_is_a_problem(self):
        self.page({"type": "code", "path": "a/B.kt", "lines": "4-9"})

        self.assert_problem("a/B.kt has 5 lines, not 4-9")

    def test_brackets_in_code_are_code(self):
        self.source = replace(self.source, read=lambda commit, path: 'if [[ -z "$TAG" ]]; then\n')
        self.page({"type": "code", "path": "a.sh", "lines": "1"})

        self.assertEqual(self.blocks()[0]["code"], ['if [[ -z "$TAG" ]]; then'])

    def test_code_without_its_lines_is_a_problem(self):
        for wrong in ({"path": "a/B.kt"}, {"lines": "1-2"}, {"note": "why"}, {"path": "", "lines": ""}):
            with self.subTest(wrong):
                self.page({"type": "code", **wrong})

                self.assert_problem("blocks[0]")

    def test_arrows_name_their_boxes(self):
        box = {"id": "vm", "text": "GameViewModel", "tone": "on"}
        arrows = ["Screen -> vm: reads", {"from": "vm", "to": "File", "tone": "bad"}]
        self.page({"type": "diagram", "boxes": [box], "arrows": arrows})

        (diagram,) = self.blocks()

        self.assertEqual([it["text"] for it in diagram["boxes"]], ["GameViewModel", "Screen", "File"])
        self.assertEqual(diagram["arrows"][0], {"from": "Screen", "to": "vm", "text": "reads"})

    def test_an_arrow_from_a_box_to_itself_is_a_problem(self):
        self.page({"type": "diagram", "arrows": ["a -> a: again"]})

        self.assert_problem("itself")

    def test_a_mistake_in_the_data_is_named_with_its_place(self):
        self.page({"type": "item", "title": "One", "blocks": [{"type": "tabel"}]})
        self.assert_problem("blocks[0].blocks[0]")

        self.page({"type": "note", "title": "One", "lists": []})
        self.assert_problem("lists")

        self.page({"type": "table", "columns": ["A", "B"], "rows": [["1"]]})
        self.assert_problem("blocks[0].rows[0]")

    def test_a_mistake_beside_an_item_or_in_the_summary_is_named_too(self):
        wrong = {"type": "tabel"}
        self.page({"type": "item", "title": "One", "beside": [wrong]})
        self.assert_problem("blocks[0].beside[0]: no block of type")

        self.page(summary={"title": "The end", "blocks": [wrong]})
        self.assert_problem("summary.blocks[0]: no block of type")

    def test_a_key_that_is_missing_is_named(self):
        self.page({"type": "section", "text": "No title."})
        self.assert_problem('blocks[0]: "title" is missing')

        self.write("page.json", '{"kind": "report", "title": "A", "blocks": []}')
        self.assert_problem('"summary" is missing')

    def test_a_tone_that_doesnt_exist_is_named(self):
        for tone, said in (("red", '"red"'), (None, "null")):
            with self.subTest(said):
                self.page({"type": "item", "title": "One", "tone": tone})

                self.assert_problem(f"blocks[0]: {said} is not a tone, only bad, on, off")

    def test_data_saved_with_a_byte_order_mark_is_read(self):
        self.page({"type": "text", "text": "Emoção"})
        self.write("page.json", b"\xef\xbb\xbf" + (self.folder / "page.json").read_bytes())

        self.assertEqual(self.blocks()[0]["text"], "Emoção")

    def test_a_line_break_written_inside_a_text_is_part_of_it(self):
        self.page({"type": "text", "text": "One BREAK two"})
        self.write("page.json", (self.folder / "page.json").read_text(encoding="utf-8").replace(" BREAK ", "\n"))

        self.assertEqual(self.blocks()[0]["text"], "One\ntwo")

    def test_a_field_left_empty_is_to_write_and_has_no_default(self):
        self.page(commit="", name="", date="", description="")

        self.assertEqual(self.build().missing, ["commit", "name", "date", "description"])

        self.assertEqual((self.built()["commit"], self.built()["date"]), ("", ""))
        html = (self.folder / "page/index.html").read_text(encoding="utf-8")
        self.assertIn("<title></title>", html)
        self.assertIn('<meta name="claude:search" content="">', html)

        self.page(lang="")
        self.assert_problem('"lang" is empty')

    def test_code_isnt_read_without_the_commit_it_is_read_at(self):
        self.page({"type": "code", "path": "a.kt", "lines": "1"}, commit="")

        self.assert_problem('"commit" is not written', "a.kt")

    def test_what_is_not_of_the_right_kind_is_named_with_its_place(self):
        self.write("a.png", png(screen()))
        image = {"src": "a.png"}

        def points(points):
            return {"type": "images", "images": [image], "points": points}

        wrong = [
            (points(["Cut"]), "blocks[0].points[0]: an object goes here"),
            (points("Cut"), "blocks[0].points: a list goes here"),
            (points({"text": "Cut"}), "blocks[0].points: a list goes here"),
            (points(None), "blocks[0].points: a list goes here"),
            (points([{"text": "Cut", "image": [0]}]), "blocks[0].points[0]: image is the label"),
            (points([{"text": "Cut", "only": ""}]), "blocks[0].points[0]: only is before or after"),
            ({"type": "gallery", "images": [{"src": 5}]}, "no image at 5"),
            ({"type": "gallery", "images": ["a.png"]}, "blocks[0].images[0]: an object goes here"),
            (
                {"type": "gallery", "images": [{**image, "images": ["a.png"]}]},
                "blocks[0].images[0].images[0]: an object goes here",
            ),
            ({"type": "diagram", "arrows": ["a -> b"], "boxes": ["a"]}, "blocks[0].boxes[0]: an object goes here"),
        ]
        for block, problem in wrong:
            with self.subTest(problem):
                self.page(block)
                self.assert_problem(problem)

        self.page(texts="Cut")
        self.assert_problem("texts: an object goes here")

    def test_a_fact_is_a_name_and_a_text_or_a_list_of_texts(self):
        def facts(facts):
            self.page({"type": "item", "title": "One", "facts": facts})

        facts([["Where", "Score"], ["Steps", ["One", "Two"]]])
        self.assertEqual(self.blocks()[0]["facts"][1][1][1], "Two")

        wrong = [
            '["Where","Score","Compendium"]',
            '["Where"]',
            '["Where",[]]',
            '["Where",["One",["Two"]]]',
            '["Where",{"text":"One"}]',
            '[["Where"],"One"]',
            '"Where"',
        ]
        for fact in wrong:
            with self.subTest(fact):
                facts([["Good", "One"], json.loads(fact)])

                self.assert_problem("blocks[0].facts[1]: a fact is", fact)
        facts("Where")
        self.assert_problem("blocks[0].facts: a list goes here")

    def test_a_path_of_this_machine_is_refused(self):
        self.page({"type": "text", "text": f"See {HOME}/notes"})

        self.assert_problem(HOME)

    def test_a_page_says_what_it_is_about_or_that_it_is_about_nothing(self):
        data = {"kind": "report", "title": "A", "commit": "abc1234", "summary": {"title": "B"}, "blocks": []}
        self.write("page.json", json.dumps(data))
        (missing,) = self.build().missing
        self.assertIn("source", missing)

        self.page(source={})
        self.assertEqual(self.build().missing, [])
        self.assertNotIn("source", self.built())

    def test_a_mockup_is_published_with_what_it_was_drawn_from(self):
        self.page(kind="mockup")
        (missing,) = self.build().missing
        self.assertIn("drawing", missing)

        self.write("drawing/mockup.html", "<p>16px</p>")
        self.write("drawing/fonts/a.ttf", "font")
        built = self.build()

        self.assertEqual(built.missing, [])
        self.assertEqual((self.folder / "page/drawing/mockup.html").read_text(encoding="utf-8"), "<p>16px</p>")
        self.assertIn("drawing/fonts/a.ttf", built.to_publish)

    def test_a_path_of_this_machine_in_the_drawing_is_refused(self):
        self.page()
        for home in (HOME, Path.home().as_posix()):
            with self.subTest(home):
                self.write("drawing/mockup.html", f"<img src='{home}/a.png'>")

                self.assert_problem("drawing/mockup.html")

    def test_a_home_with_an_accented_capital_is_refused_however_it_is_written(self):
        home = Path("/home/Élia")
        for written in ("/home/Élia/a.png", "/HOME/ÉLIA/a.png", "/home/élia/a.png"):
            with self.subTest(written), mock.patch("page.Path.home", return_value=home):
                self.page({"type": "text", "text": written})

                self.assert_problem("a path of this machine is in the data")

    def test_type_and_spacing_come_from_the_tokens(self):
        self.page()
        self.build()

        css = (self.folder / "page/tokens.css").read_text(encoding="utf-8")

        self.assertIn("--space-4: 16px;", css)
        self.assertIn("--title-lg: 600 22px/28px var(--font-display);", css)
        self.assertIn("--shadow-sticker: 3px 3px 0 light-dark(#23173b, #d9cfee);", css)

    def test_a_build_says_what_is_not_published_yet(self):
        def gallery(*names):
            self.page({"type": "gallery", "images": [{"src": f"{it}.png"} for it in names]})

        for name in "abc":
            self.write(f"{name}.png", png(screen()))
        gallery("a", "b")
        self.assertIn("img/a.png", self.build().to_publish)
        published(self.folder)

        gallery("a", "c")
        self.build()
        # Building again before publishing loses nothing.
        built = self.build()

        self.assertEqual(set(built.to_publish), {"data.js", "img/c.png"})
        self.assertEqual(built.to_remove, ["img/b.png"])

    def test_a_full_disk_leaves_what_was_published_as_it_was(self):
        self.page()
        self.build()
        published(self.folder)
        before = (self.folder / "published.json").read_bytes()

        with full_disk("published.json"), self.assertRaises(OSError):
            published(self.folder)

        self.assertEqual((self.folder / "published.json").read_bytes(), before)

    def test_a_cut_list_of_what_was_published_says_what_to_do(self):
        self.page()
        for cut in ('{"data.js":"12', "[]"):
            with self.subTest(cut):
                self.write("published.json", cut)

                self.assert_problem("published.json is damaged: delete it, and build lists every file to publish")


class Images(PageTest):
    def test_images_are_copied_with_their_size(self):
        self.write("shots/a-light.png", png(screen()))
        self.page({"type": "images", "images": [{"label": "Light", "src": "shots/a-light.png"}]})

        (image,) = self.blocks()[0]["images"]

        self.assertEqual(image["src"], "img/shots/a-light.png")
        self.assertEqual(image["size"], [400, 800])
        self.assertTrue((self.folder / "page/img/shots/a-light.png").is_file())

    def test_a_webp_image_goes_wherever_an_image_does(self):
        points = [{"at": [10, 50, 10, 10], "crop": True, "text": "A."}]
        for name, content in WEBPS.items():
            with self.subTest(name):
                self.write(name, content)
                self.page(
                    {"type": "images", "images": [{"src": name}], "points": points},
                    {"type": "pair", "images": [{"before": name, "after": name}], "points": points},
                    {"type": "gallery", "images": [{"src": name, "images": [{"src": name}]}]},
                )

                blocks = self.blocks()

                self.assertEqual([it["images"][0]["size"] for it in blocks], [[40, 80]] * 3)
                self.assertEqual(blocks[1]["images"][0]["before"], f"img/{name}")
                self.assertEqual((self.folder / f"page/img/{name}").read_bytes(), content)
        self.assertEqual(Raster.read(WEBPS["lossless.webp"], "").pixels[55, 15], RED)

    def test_a_mark_is_enlarged_when_it_is_on_one_image_or_asks_for_it(self):
        for name in ("light", "dark"):
            self.write(f"{name}.png", png(screen()))
        images = [{"label": "Light", "src": "light.png"}, {"label": "Dark", "src": "dark.png"}]
        asked = [{}, {"crop": True}, {"image": "dark"}, {"image": "dark", "crop": False}]
        points = [{**it, "at": [100, 100, 40, 40], "text": "A."} for it in asked]
        block = {"type": "images", "images": images, "points": points}
        self.page({"type": "item", "title": "A", "blocks": [block]})

        shown = self.blocks()[0]["blocks"][0]["points"]

        self.assertEqual(["crop" in it for it in shown], [False, True, True, False])
        self.assertEqual([it is not None for it in shown[1]["crop"]], [True, True])
        self.assertEqual([it is not None for it in shown[2]["crop"]], [False, True])

    def test_an_image_without_its_file_yet_is_said_so(self):
        self.page({"type": "gallery", "images": [{"src": ""}]})

        self.assert_problem("an image has no file yet")

    def test_a_path_only_windows_reads_as_one_is_refused_everywhere(self):
        self.write("images/a.png", png(screen()))
        for path, said in (
            ("images\\a.png", "write its folders with /"),
            ("C:/a.png", "goes beside page.json"),
            ("C:a.png", "goes beside page.json"),
        ):
            with self.subTest(path):
                self.page({"type": "gallery", "images": [{"src": path}]})

                self.assert_problem(said)

    def test_two_images_that_only_differ_in_case_have_the_same_name(self):
        self.write("About.png", png(screen()))
        self.write("images/about.png", png(screen((Box(1, 1, 9, 9), RED))))
        self.page({"type": "gallery", "images": [{"src": "About.png"}, {"src": "images/about.png"}]})

        self.assert_problem("have the same name")

    def test_an_image_whose_name_changes_only_in_case_is_published_under_the_new_one(self):
        self.write("About.png", png(screen()))
        self.page({"type": "gallery", "images": [{"src": "About.png"}]})
        self.build()
        published(self.folder)
        (self.folder / "About.png").rename(self.folder / "about.png")
        self.page({"type": "gallery", "images": [{"src": "about.png"}]})

        built = self.build()

        self.assertEqual([it.name for it in (self.folder / "page/img").iterdir()], ["about.png"])
        self.assertEqual((built.to_remove, "img/about.png" in built.to_publish), (["img/About.png"], True))

    def test_what_the_system_leaves_in_a_folder_is_no_part_of_the_page(self):
        self.page()
        left = (".DS_Store", "Thumbs.db", "desktop.ini")
        for name in left:
            self.write(f"drawing/{name}", "left")
        self.build()
        for name in left:
            self.write(f"page/img/{name}", "left")
        published(self.folder)

        kept = json.loads((self.folder / "published.json").read_text(encoding="utf-8"))
        self.assertFalse([it for it in kept if it.endswith(left)])
        self.assertEqual(self.build().to_remove, [])

    def test_an_image_outside_the_folder_is_refused(self):
        self.write("a.png", png(screen()))
        for path in (str(self.folder / "a.png"), f"../{self.folder.name}/a.png"):
            with self.subTest(path):
                self.page({"type": "gallery", "images": [{"src": path}]})

                self.assert_problem("beside page.json")

    def test_images_with_similar_paths_stay_apart(self):
        other = png(screen((Box(0, 0, 9, 9), RED)))
        self.write("light/score.png", png(screen()))
        self.write("light-score.png", other)
        self.page({"type": "gallery", "images": [{"src": "light/score.png"}, {"src": "light-score.png"}]})
        self.assertEqual(len({it["src"] for it in self.blocks()[0]["images"]}), 2)

        self.write("a.png", png(screen()))
        self.write("images/a.png", other)
        self.page({"type": "gallery", "images": [{"src": "a.png"}, {"src": "images/a.png"}]})
        self.assert_problem("images/a.png")

    def test_a_damaged_image_is_named(self):
        damaged = {
            "cut.png": png(screen())[:60],
            "cut.webp": WEBPS["lossless.webp"][:30],
            "cut-lossy.webp": WEBPS["lossy.webp"][:40],
            "text.png": b"not an image",
            "half.jpg": photo()[:-40],
            "without its end.jpg": photo()[:-2],
        }
        for name, content in damaged.items():
            with self.subTest(name):
                self.write(name, content)
                self.page({"type": "gallery", "images": [{"src": name}]})

                self.assertNotIn("None", self.assert_problem(name))

    def test_a_photo_that_is_turned_only_when_shown_is_refused(self):
        self.page({"type": "gallery", "images": [{"src": "photo.jpg"}]})
        # 0 and 9 mean nothing, and the last one has the Exif of another image after its own end.
        for shown in (photo(0), photo(1), photo(9), photo(), photo() + photo(6)):
            self.write("photo.jpg", shown)
            self.build()

        for turned in range(2, 9):
            with self.subTest(turned):
                self.write("photo.jpg", photo(turned))
                self.assert_problem("photo.jpg", "upright")

        # Chrome shows a WebP as it is saved, whatever its Exif says.
        self.write("photo.jpg", WEBPS["lossless.webp"] + exif(6))
        self.build()


class Points(PageTest):
    def pair(self, **point):
        for name in ("old", "new"):
            self.write(f"{name}.png", png(screen()))
        images = [{"label": "Light", "before": "old.png", "after": "new.png"}]
        self.page({"type": "pair", "images": images, "points": [{"text": "A.", **point}]})
        return self.blocks()[0]["points"][0]

    def test_no_two_points_of_a_page_have_the_same_letter(self):
        self.write("a.png", png(screen()))
        images = {"type": "images", "images": [{"src": "a.png"}], "points": [{"text": "x"}, {"text": "y"}]}
        item = {"type": "item", "title": "t", "blocks": [images, images], "beside": [images]}
        self.page(images, item, images, item)

        blocks = self.blocks()

        def ids(*blocks):
            return [point["id"] for block in blocks for point in block["points"]]

        self.assertEqual(ids(blocks[0]), ["a", "b"])
        self.assertEqual(ids(blocks[2]), ["c", "d"])
        for at, number in ((1, "1"), (3, "2")):
            inside = blocks[at]["blocks"] + blocks[at]["beside"]
            self.assertEqual(ids(*inside), [f"{number}{it}" for it in "abcdef"])

    def test_a_point_on_one_side_of_a_pair_is_not_marked_on_the_other(self):
        after = self.pair(at=[10, 10, 50, 50], only="after")
        self.assertEqual((after["at"], after["atBefore"]), ([[10, 10, 50, 50]], [None]))

        before = self.pair(at=[10, 10, 50, 50], only="before")
        self.assertEqual((before["at"], before["atBefore"]), ([None], [[10, 10, 50, 50]]))

    def test_a_place_that_moved_is_enlarged_where_it_was(self):
        point = self.pair(at=[20, 700, 100, 40], atBefore=[20, 100, 100, 40], image="Light")

        for key, place in (("crop", Box(20, 700, 100, 40)), ("cropBefore", Box(20, 100, 100, 40))):
            crop = crop_around(place, Size(400, 800))
            self.assertEqual(point[key], [[crop.x, crop.y, crop.width, crop.height]])

    def test_a_point_with_fewer_places_than_images_is_a_problem(self):
        self.write("a.png", png(screen()))
        images = [{"label": "A", "src": "a.png"}, {"label": "B", "src": "a.png"}]
        self.page({"type": "images", "images": images, "points": [{"text": "A.", "at": [[1, 1, 9, 9]]}]})

        self.assert_problem("1 places for 2 images")

    def test_a_number_moves_away_from_the_text_it_would_cover(self):
        mark = Box(100, 400, 40, 40)
        busy = screen((mark, BLUE))
        # Text above, to the right and below the mark: only its left is free.
        for x in range(100, 400, 4):
            fill(busy, Box(x, 200, 2, 190), RED)
            fill(busy, Box(x, 450, 2, 150), RED)
            if x > 145:
                fill(busy, Box(x, 390, 2, 60), RED)

        self.assertEqual(number_places([Mark([(busy, mark)])]), ["left"])

    def test_the_numbers_of_two_marks_side_by_side_dont_cover_each_other(self):
        shown = screen()
        marks = [Mark([(shown, it)]) for it in (Box(100, 400, 20, 20), Box(130, 400, 20, 20))]

        self.assertEqual(len(set(number_places(marks))), 2)

    def test_a_number_is_not_between_its_mark_and_the_one_below(self):
        # A line under the usual place of the second number, as thin as the edge of a card.
        shown = screen((Box(20, 275, 360, 3), RED))
        places = [Box(30, 100, 340, 160), Box(30, 290, 340, 200), Box(50, 510, 300, 100)]

        self.assertIn(number_places([Mark([(shown, it)]) for it in places])[1], ("nw", "ne", "above"))


if __name__ == "__main__":
    unittest.main()
