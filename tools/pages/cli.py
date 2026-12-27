"""The commands behind the pages agents make for the maintainer. pages.py runs this file."""

import argparse
import sys
from pathlib import Path

from problem import Problem
from system import INTERRUPTED, pages_folder, say_in_utf8, setup_with, too_old

ROOT = Path(__file__).resolve().parents[2]

# Before the imports, which an older Python can't read.
if too_old():
    sys.exit(too_old())

PACKAGES = ("numpy", "PIL")


def _is_of_packages(error):
    """Whether an import failed for want of the packages, or inside one that an install stopped halfway left."""
    names = [error.name or ""]
    at = error.__traceback__
    while at:
        names.append(at.tb_frame.f_globals.get("__name__", ""))
        at = at.tb_next
    return any(it.partition(".")[0] in PACKAGES for it in names)


try:
    from crops import Piece, sheet
    from page import Source, build, published
    from raster import Box, Raster
    from repo import Repo
    from update import Commits, compare_page, page_folder, page_name, start_page
except ImportError as error:
    if not _is_of_packages(error):
        raise
    sys.exit(f"tools/pages needs Pillow and NumPy: {setup_with('python', 'python3')}")
except KeyboardInterrupt:
    sys.exit(INTERRUPTED)

USAGE = """python tools/pages/pages.py <command>        python3 where there is no python

  setup                                installs what the other commands need, once per machine and after an update
  new <kind> <ticket> [--lang en]      starts a page of a kind, mockup or report, called <ticket>-<kind>
  compare <PR> [--lang en]             compares the saved images of a PR, open or merged, and starts its page,
                                       <PR>-before-after, or goes on with it
  compare <base>..<head> --page <page> the same for two commits; --page also puts a PR's comparison in another page
  look <page> <image> [x,y,w,h]        enlarges part of an image of the page, or shows it whole
  build <page>                         makes the page from its data
  published <page>                     notes that the page was published, for build to say what differs from it

<page> is a name such as 321-mockup, so a ticket has one page of each kind. A second one of the same kind takes
something after the number: new mockup 321-2 starts 321-2-mockup. A page about no ticket has a name in its place,
which may start with a date: 2026-12-25-audit is not of ticket 2026.
The folder of a page is $ATLAS_PAGES/<page>, by default ~/.cache/atlas-pages/<page>, outside every worktree."""


class Parser(argparse.ArgumentParser):
    def __init__(self, **options):
        super().__init__(allow_abbrev=False, **options)
        # Before the command or after it; without a default of its own, or the command's would replace a given one.
        self.add_argument("--lang", default=argparse.SUPPRESS)
        self.add_argument("--page", dest="into", default=argparse.SUPPRESS)

    def format_help(self):
        return f"{USAGE}\n"

    def error(self, message):
        raise Problem(f"{message}\n\n{USAGE}")


def parser():
    whole = Parser()
    whole.set_defaults(lang="pt-BR", into=None)
    commands = whole.add_subparsers(required=True, metavar="<command>")

    def command(run, *arguments, optional=()):
        own = commands.add_parser(run.__name__.removesuffix("_command"))
        own.set_defaults(run=run)
        for it in arguments:
            own.add_argument(it)
        for it in optional:
            own.add_argument(it, nargs="?")

    command(new_command, "kind", "ticket")
    command(compare_command, "what")
    command(look_command, "page", "image", optional=["place"])
    command(build_command, "page")
    command(published_command, "page")
    return whole


def main(arguments):
    if not arguments:
        raise Problem(USAGE)
    given = parser().parse_args(arguments)
    given.pages = pages_folder()
    given.run(given, Repo(ROOT))


def new_command(given, repo):
    print(start_page(given.kind, given.ticket, given.pages, repo.commit("HEAD"), given.lang))


def compare_command(given, repo):
    pr = None
    if given.what.isdecimal():
        pr = int(given.what)
        base, head = repo.commits_of(pr)
    elif ".." in given.what:
        base, head = map(repo.commit, given.what.split("..", 1))
    else:
        raise Problem(f"{given.what} is neither the number of a PR nor <base>..<head>")
    name = given.into or (pr and page_name("before-after", str(pr)))
    if not name:
        raise Problem("say which page this is for with --page")
    folder = page_folder(given.pages, name)
    versions, unchanged = repo.saved_images(base, head)
    print(compare_page(folder, versions, unchanged, Commits(base, head, pr), given.lang))


def look_command(given, repo):
    folder = page_folder(given.pages, given.page)
    file = folder / given.image
    if not file.is_file():
        raise Problem(f"no image at {file}")
    raster = Raster.read(file.read_bytes(), given.image)
    piece, name = Piece.whole(raster), file.stem
    if given.place is not None:
        box = Box.parse(given.place)
        if not box:
            raise Problem(f"a place is x,y,width,height, not {given.place}")
        if box.x >= raster.width or box.y >= raster.height:
            raise Problem(f"the image is {raster.width}x{raster.height}")
        box = box.grown(0, 0, raster.size)
        piece, name = Piece(raster, box), f"{name}-{box}".replace(",", "-")
    to = folder / f"look/{name}.png"
    to.parent.mkdir(parents=True, exist_ok=True)
    sheet([[piece]]).save(to)
    print(to)


def build_command(given, repo):
    folder = page_folder(given.pages, given.page)
    built = build(folder, Source(repo.root, repo.url(), repo.text))
    print(f"Page in {folder / 'page'}")
    print(f"Numbers: {', '.join(f'{number} {id}' for id, number in built.numbers.items()) or 'none'}")
    print(f"To publish: {', '.join(built.to_publish) or 'nothing'}")
    if built.to_remove:
        print(f"To remove: {', '.join(built.to_remove)}")
    if built.leaves_comparison_out:
        print('Not on the page: the comparison of its folder, which {"type": "comparison"} in its blocks would show')
    if built.missing:
        raise Problem(f"Not written yet: {', '.join(built.missing)}")


def published_command(given, repo):
    published(page_folder(given.pages, given.page))


def _said(error):
    """What to say of a file or a folder that the system refuses."""
    if isinstance(error, PermissionError):
        return f"{error.filename} can't be read or written: it is read-only, not yours or open in another program"
    return f"{error.filename}: {error.strerror}" if error.filename else str(error)


def run(arguments):
    say_in_utf8()
    try:
        main(arguments)
    except Problem as problem:
        sys.exit(str(problem))
    except OSError as error:
        sys.exit(_said(error))
    except KeyboardInterrupt:
        sys.exit(INTERRUPTED)


if __name__ == "__main__":
    run(sys.argv[1:])
