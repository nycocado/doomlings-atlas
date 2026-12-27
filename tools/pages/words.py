"""What the commands write on a page by themselves, in its language. page.js has the words of the template."""

from dataclasses import dataclass

from problem import Problem


@dataclass(frozen=True)
class Words:
    screens: str
    changed: str
    changed_hint: str
    new: str
    other_new: str
    new_hint: str
    gone: str
    gone_hint: str
    chip_changed: str
    chip_new: str
    chip_gone: str
    light: str
    dark: str
    also: str
    same_as: str
    renamed: str
    moved_down: str
    moved_up: str
    all: str
    nothing: str
    columns: list[str]
    not_shown: str
    not_checked: str
    findings: str
    kinds: dict[str, str]
    # Not from strftime, which writes them in the language of the machine.
    months: str

    def date(self, day):
        return f"{day.day} {self.months.split()[day.month - 1]} {day.year}"

    def variant(self, name):
        """The name of the variant of an image: its theme and font scale, or the preview's own name for it."""
        return " ".join({"light": self.light, "dark": self.dark}.get(it, it) for it in name.split(" "))

    @staticmethod
    def of(language):
        if not language.strip():
            raise Problem('"lang" is empty: write a language, such as pt-BR or en')
        words = {"pt": PORTUGUESE, "en": ENGLISH}.get(language.partition("-")[0])
        if not words:
            raise Problem(f"no words for the language {language}: add them to words.py and to page.js")
        return words


PORTUGUESE = Words(
    screens="Telas",
    changed="O que mudou",
    changed_hint="Clique ou toque numa imagem para trocar entre antes e depois no mesmo lugar.",
    new="Telas novas",
    other_new="Outras telas novas",
    new_hint="Clique ou toque numa imagem para ampliar e ver todas as versões dela.",
    gone="Telas que saíram",
    gone_hint="Como eram antes.",
    chip_changed="Mudou",
    chip_new="Nova",
    chip_gone="Saiu",
    light="Claro",
    dark="Escuro",
    also="Também em",
    same_as="Mesma mudança de",
    renamed="Antes se chamava",
    moved_down="O que vem depois desceu {} px, sem outra mudança.",
    moved_up="O que vem depois subiu {} px, sem outra mudança.",
    all="Todas as imagens do PR",
    nothing="Nenhuma imagem guardada está diferente.",
    columns=["Tela", "Onde ver", "Mudaram", "Novas", "Saíram", "Iguais"],
    not_shown="O que as imagens não mostram",
    not_checked="O que não foi verificado",
    findings="Problemas",
    kinds={"before-after": "Antes e depois", "mockup": "Mockup", "report": "Relatório"},
    months="jan fev mar abr mai jun jul ago set out nov dez",
)

ENGLISH = Words(
    screens="Screens",
    changed="What changed",
    changed_hint="Click or tap an image to switch between before and after in place.",
    new="New screens",
    other_new="Other new screens",
    new_hint="Click or tap an image to enlarge it and see all its versions.",
    gone="Screens that are gone",
    gone_hint="As they were before.",
    chip_changed="Changed",
    chip_new="New",
    chip_gone="Gone",
    light="Light",
    dark="Dark",
    also="Also in",
    same_as="Same change as",
    renamed="Used to be called",
    moved_down="What follows moved {} px down, with no other change.",
    moved_up="What follows moved {} px up, with no other change.",
    all="All the images of the PR",
    nothing="No saved image is different.",
    columns=["Screen", "Where to see it", "Changed", "New", "Gone", "Equal"],
    not_shown="What the images don't show",
    not_checked="What wasn't checked",
    findings="Findings",
    kinds={"before-after": "Before and after", "mockup": "Mockup", "report": "Report"},
    months="Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec",
)
