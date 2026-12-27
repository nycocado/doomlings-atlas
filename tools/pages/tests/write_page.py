"""Writes the texts of a page that `new report` started, with a saved image of the app: what pages.yml builds."""

import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]


def write_page(folder):
    image = min((ROOT / "app/src/screenshotTestDebug/reference").rglob("AboutScreenshot*.png"))
    (folder / "images").mkdir(exist_ok=True)
    shutil.copyfile(image, folder / "images/About.png")

    file = folder / "page.json"
    data = json.loads(file.read_text(encoding="utf-8"))
    points = [{"text": "Emoção", "at": [100, 200, 300, 80]}]
    code = {"type": "code", "path": "README.md", "lines": "1-3", "note": "Código"}
    data |= {
        "title": "Verificação",
        "date": "27 dez 2026",
        "source": {},
        "summary": {"title": "Está tudo aqui", "text": "Ação, coração → [[about]]"},
        "blocks": [
            {
                "type": "item",
                "title": "Tela",
                "id": "about",
                "blocks": [{"type": "images", "images": [{"src": "images/About.png"}], "points": points}],
                "beside": [code],
            }
        ],
    }
    data.pop("decision", None)
    file.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    write_page(Path(sys.argv[1]))
