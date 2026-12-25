// Draws window.PAGE (data.js): the header, the opening and then page.blocks, in order. Each block type is a function of
// `blocks` below, and any page may use any of them. The words here are the template's own; everything else is data.
{
  const page = window.PAGE;
  const words = {
    ask: "O que decidir", none: "Nada a decidir", before: "Antes", after: "Depois", both: "Lado a lado", marks: "Marcas",
    doubt: "Parece errado", commit: "Commit", date: "Data", example: "Página de exemplo.", dock: "Ir para o número",
    version: "Versão", image: "Imagem", close: "Fechar", enlarge: "Ampliar", swap: "Trocar para",
    points: (n) => (n === 1 ? "1 ponto" : `${n} pontos`),
    doubts: (n) => (n === 1 ? "1 parece errado" : `${n} parecem errados`),
  };
  const phone = matchMedia("(max-width: 639px)").matches;

  // Element builder: text goes in as text, never as markup.
  const h = (tag, props, ...kids) => {
    const [name, ...classes] = tag.split(".");
    const el = document.createElement(name || "div");
    if (classes.length) el.className = classes.join(" ");
    for (const [key, value] of Object.entries(props ?? {})) {
      if (value == null || value === false) continue;
      if (key.startsWith("on")) el.addEventListener(key.slice(2), value);
      else if (key === "style") for (const [p, v] of Object.entries(value)) v != null && el.style.setProperty(p, v);
      else el.setAttribute(key, value);
    }
    el.append(...kids.flat(9).filter((kid) => kid != null && kid !== false));
    return el;
  };
  const cls = (...names) => names.filter(Boolean).join(".");
  // The little markup a text may use: `code`, **bold** and #123 for an issue or PR.
  const rich = (text) =>
    String(text).split(/(`[^`]+`|\*\*[^*]+\*\*|#\d+\b)/).map((part) => {
      if (/^`/.test(part)) return h("code", {}, part.slice(1, -1));
      if (/^\*\*/.test(part)) return h("b", {}, part.slice(2, -2));
      if (/^#\d/.test(part)) return h("a", { href: `${page.repo}/issues/${part.slice(1)}` }, part);
      return part;
    });
  const paragraphs = (text) => [text ?? []].flat().map((p) => h("p", {}, rich(p)));
  const list = (items) => items && h("ul.list", {}, items.map((it) => h("li", {}, h("span", {}, rich(it)))));

  // Numbers follow the order of the page: 1, 2, 3 for items and gallery images, 1a, 1b for the points of an item.
  const numbered = [];
  {
    let group = null;
    const walk = (list, item) =>
      (list ?? []).forEach((block) => {
        if (block.type === "section") group = block;
        if (block.type === "item") {
          block.number = numbered.push({ ...block, group, block });
          walk([...(block.blocks ?? []), ...(block.beside ?? [])], block);
        }
        if (block.type === "gallery" && block.numbered) for (const it of block.images) it.number = numbered.push({ ...it, group, block: it });
        (block.points ?? []).forEach((point, i) => { point.id = `${item?.number ?? ""}${String.fromCharCode(97 + i)}`; });
      });
    walk(page.blocks);
    numbered.forEach((it, i) => { it.number = i + 1; });
  }
  const inside = (it) => [...(it.blocks ?? []), ...(it.beside ?? [])];
  const thumbOf = (it) => it.src ?? inside(it).flatMap((block) => block.images ?? []).map((image) => image.src ?? image.after ?? image.before)[0];

  // Marks and crops are in the pixels of the image. A place is one box, or a list with one box for each image.
  const placeOn = (place, i) => (Array.isArray(place?.[0]) || place?.[0] === null ? place[i] : place);
  const percent = (v, of) => `${(v / of) * 100}%`;
  const mark = (block, point, side, i) => {
    if (point.image != null && point.image !== i) return null;
    const at = placeOn(side === "before" && point.atBefore !== undefined ? point.atBefore : point.at, i);
    if (!at) return null;
    const [w, t] = block.size;
    // A narrow box in a wide image is small on the page: its number goes beside it, clear of the next box.
    return h(cls("span.mark", w > t * 1.2 && at[2] < w * 0.1 && "tight"), { style: { left: percent(at[0], w), top: percent(at[1], t), width: percent(at[2], w), height: percent(at[3], t) } }, h("b", {}, point.id));
  };
  const crop = (block, src, [x, y, w, t], caption) =>
    h("figure.crop", {}, caption && h("figcaption", {}, caption),
      h("div", { style: { "aspect-ratio": `${w} / ${t}` } },
        h("img", { src, alt: "", style: { width: percent(block.size[0], w), left: percent(-x, w), top: percent(-y, t) } })));
  const crops = (block, point, i) => {
    const at = placeOn(point.crop, point.image ?? i);
    if (!at) return null;
    const image = block.images[point.image ?? i];
    if (!image.before || !image.after || point.only)
      return h("div.crops", {}, crop(block, image[point.only] ?? image.src ?? image.after ?? image.before, at, point.only ? words[point.only] : block.images.length > 1 && image.label));
    return h(cls("div.crops", at[3] >= at[2] * 0.8 && "across"), {}, crop(block, image.before, at, words.before), crop(block, image.after, at, words.after));
  };
  const points = (block, i) =>
    block.points?.length &&
    h("ol.points", {}, block.points.map((point) =>
      h("li.point", {}, h("div", {}, h("span.tag", {}, point.id), h("div", {}, point.doubt && h("span.chip.bad", {}, words.doubt), paragraphs(point.text))), crops(block, point, i))));
  const layout = (block, count) => (block.size[0] > block.size[1] * 1.2 ? "wide" : count < 3 && block.points?.length ? "beside" : "below");
  // On a phone, an image of a wide window keeps a readable size and scrolls sideways in its row.
  // Opened alone on a computer, an image of a phone's width doesn't grow past what is comfortable to read.
  const sizes = (block) => (block.size[0] > 1200 ? { "--large": "720px", "--single": "1fr" } : { "--large": "100%", "--single": "760px" });
  const img = (src, alt, [width, height]) => h("img", { src, alt, width, height });
  const toggle = (on, press) => h("button.toggle", { type: "button", "aria-pressed": String(on), "data-key": "marks", onclick: press }, words.marks);
  const segmented = (label, key, options, chosen, choose) =>
    h("div.seg", { role: "group", "aria-label": label }, options.map(([value, text]) =>
      h("button", { type: "button", "aria-pressed": String(value === chosen), "data-key": `${key} ${value}`, onclick: () => choose(value) }, text)));

  const viewer = h("dialog", { "aria-label": words.image });
  const enlarge = (it) => {
    viewer.replaceChildren(h("button", { type: "button", "aria-label": words.close, onclick: () => viewer.close(), style: { "--w": `${Math.max(it.size[0] / 2, 412) + 32}px` } }, h("span.chip.on", {}, words.close), img(it.src, it.title ?? it.label ?? "", it.size)));
    viewer.showModal();
    viewer.scrollTop = 0;
  };

  const blocks = {
    section: (b) => h("div.section.text", {}, h("h2", {}, rich(b.title)), paragraphs(b.text)),
    text: (b) => h("section.text", {}, b.title && h("h3", {}, rich(b.title)), paragraphs(b.text), list(b.list)),
    note: (b) => h("section.note", {}, h("div.text", {}, b.title && h("h2", {}, rich(b.title)), paragraphs(b.text), list(b.list))),

    index: (b) => {
      const thumbs = numbered.some(thumbOf);
      const link = (it, ...inner) => h("li", {}, h("a", { href: `#n${it.number}` }, h(cls("span.disc", it.tone), {}, it.number), inner));
      const line = (it) => {
        const all = inside(it).flatMap((block) => block.points ?? []);
        const doubts = all.filter((point) => point.doubt).length;
        const about = [it.chip?.text, all.length > 0 && words.points(all.length)].filter(Boolean).join(" · ");
        return h("span", {}, h("b", {}, rich(it.title)), about && h("small.muted", {}, about), doubts > 0 && h("small.bad", {}, words.doubts(doubts)));
      };
      if (thumbs) return h("nav.index", { "aria-label": b.title }, h("h2", {}, b.title), h("ol", {}, numbered.map((it) => link(it, h("img", { src: thumbOf(it), alt: "", loading: "lazy" }), line(it)))));
      const groups = [...new Set(numbered.map((it) => it.group))];
      return h("nav.index", { "aria-label": b.title }, h("h2", {}, b.title), h("div.toc", {}, groups.map((group) =>
        h("div", {}, group && h("h3", {}, group.title), h("ol", {}, numbered.filter((it) => it.group === group).map((it) => link(it, h("span", {}, rich(it.title)))))))));
    },

    item: (b) =>
      h(cls("article.item", b.card && "sticker.card", b.card && b.tone === "bad" && "up", b.beside && "split"), { id: `n${b.number}`, "data-number": b.number },
        h("div.say", {},
          h("div.head", {}, h(cls("span.disc", b.tone), {}, b.number), h("div", {}, h(b.card ? "h3" : "h2", {}, rich(b.title)), b.chip && h(cls("span.chip", b.chip.tone), {}, b.chip.text), b.source && h("code.muted", {}, b.source))),
          b.text && h("div.text", {}, paragraphs(b.text)),
          b.beside && draw(b.blocks),
          b.facts && h("dl.facts", {}, b.facts.map(([name, text]) => h("div", {}, h("dt", {}, `${name}: `), h("dd", {}, rich(text)))))),
        h("div.in", {}, draw(b.beside ?? b.blocks))),

    // Images side by side: themes, sizes, states or variants of one thing.
    images: (b) => {
      const look = h(cls("div.look", layout(b, b.images.length)));
      look.append(h("div.stage.row", { style: { "--n": b.images.length, ...sizes(b) }, ...(b.images.length > 1 && { tabindex: 0, role: "group", "aria-label": words.image }) }, b.images.map((image, i) =>
        h("figure.shot", {}, h("figcaption", {}, h("span", {}, image.label)), h("div.pic", {}, img(image.src, image.alt ?? image.label ?? "", b.size), (b.points ?? []).map((point) => mark(b, point, "after", i)))))), points(b, 0) || "");
      if (!b.points?.some((point) => point.at)) return look;
      const press = (event) => event.currentTarget.setAttribute("aria-pressed", String(!look.classList.toggle("no-marks")));
      return h("div", {}, h("div.controls", {}, toggle(true, press)), look);
    },

    // Two versions of the same images, side by side or flipped in place by the buttons or by a tap on the image.
    pair: (b) => {
      const state = { view: phone ? "after" : "both", image: 0, marks: true };
      const controls = h("div.controls");
      const look = h(cls("div.look", layout(b, 2)));
      const other = { before: "after", after: "before" };
      const update = (change, key) => {
        Object.assign(state, change);
        const left = look.querySelector(".stage")?.scrollLeft ?? 0;
        const image = b.images[state.image];
        const single = state.view !== "both";
        controls.replaceChildren(
          segmented(words.version, "view", [["both", words.both], ["before", words.before], ["after", words.after]], state.view, (view) => update({ view }, `view ${view}`)),
          b.images.length > 1 ? segmented(words.image, "image", b.images.map((it, i) => [i, it.label]), state.image, (i) => update({ image: i }, `image ${i}`)) : "",
          b.points?.length ? toggle(state.marks, () => update({ marks: !state.marks }, "marks")) : "");
        const shot = (side) => {
          const to = single ? other[side] : side;
          return h(`figure.shot.${side}`, {}, h("figcaption", {}, h("span", {}, words[side])),
            h("button.pic", { type: "button", "data-key": `pic ${side}`, "aria-label": `${words[side]}. ${words.swap} ${words[to]}`, onclick: () => update({ view: to }, `pic ${to}`) },
              img(image[side], "", b.size), (b.points ?? []).map((point) => mark(b, point, side, state.image))));
        };
        look.classList.toggle("no-marks", !state.marks);
        look.replaceChildren(h(cls("div.stage.pair", single && "single"), { "data-view": state.view, style: { ...sizes(b) } }, shot("before"), shot("after")), points(b, state.image) || "");
        look.firstChild.scrollLeft = left;
        // Redrawing drops the control that was pressed: its new copy takes the focus.
        if (key) [controls, look].map((el) => el.querySelector(`[data-key="${key}"]`)).find(Boolean)?.focus({ preventScroll: true });
      };
      update({});
      return h("div", {}, controls, look);
    },

    gallery: (b) =>
      h("div.gallery", { style: { "--cell": b.cell ? `${b.cell}px` : null } }, b.images.map((it) =>
        h("figure.shot", { id: it.number && `n${it.number}`, "data-number": it.number },
          h("button.pic", { type: "button", "aria-label": `${words.enlarge}: ${it.title ?? ""}`, onclick: () => enlarge(it) }, img(it.src, "", it.size)),
          h("figcaption", {}, it.number && h("span.disc", {}, it.number), h("div", {}, h("b", {}, rich(it.title)), paragraphs(it.text)))))),

    code: (b) =>
      h("figure.code", {},
        h("figcaption", {}, b.path && h("a", { href: `${page.repo}/blob/${page.commit}/${b.path}#L${b.from}-L${b.from + b.code.length - 1}` }, h("code", {}, `${b.path.split("/").pop()}:${b.from}`)), b.path && b.note && " · ", b.note && rich(b.note)),
        h("pre", {}, b.code.map((line, i) => h("span", {}, h("i", {}, (b.from ?? 1) + i), line || " ")))),

    table: (b) => {
      // Numbers line up on the right, but for the first column, which names the row.
      const numeric = b.columns.map((_, i) => i > 0 && b.rows.every((row) => /^[−+]?[\d.,]*%?$/.test(row[i])));
      const cell = (tag, text, i) => h(cls(tag, numeric[i] && "num"), tag === "th" ? { scope: "col" } : {}, rich(text));
      return h("div.table", {}, h("table", {}, b.title && h("caption", {}, rich(b.title)),
        h("thead", {}, h("tr", {}, b.columns.map((text, i) => cell("th", text, i)))),
        h("tbody", {}, b.rows.map((row) => h("tr", {}, row.map((text, i) => cell("td", text, i)))))));
    },
    bars: (b) => {
      const top = Math.max(...b.bars.map((bar) => bar.value));
      return h("ul.bars", {}, b.bars.map((bar) => h("li", {}, h("b", {}, bar.label), h(cls("span.track", bar.tone), {}, h("i", { style: { width: percent(bar.value, top) } })), h("b", {}, bar.text ?? bar.value))));
    },
    steps: (b) => h("div.flow", {}, h("ol.steps", {}, b.steps.map((step) => h(cls("li", step.tone), {}, h("span", {}, rich(step.text ?? step)))))),
  };
  const draw = (list) => (list ?? []).map((block) => blocks[block.type](block));

  const header = () =>
    h("header", {},
      h("div", {},
        h("img", { src: "logo.svg", alt: "", width: 44, height: 44 }),
        h("div", {}, h("p.eyebrow", {}, page.kind), h("h1", {}, page.title)),
        h("dl", {},
          h("div", {}, h("dt", {}, page.source.kind), h("dd", {}, rich(`#${page.source.number}`))),
          h("div", {}, h("dt", {}, words.commit), h("dd", {}, h("a", { href: `${page.repo}/commit/${page.commit}` }, h("code", {}, page.commit)))),
          h("div", {}, h("dt", {}, words.date), h("dd", {}, page.date)))),
      h("div.band", { "aria-hidden": "true" }, h("i"), h("i"), h("i"), h("i")));
  const info = () => {
    const svg = h("span");
    svg.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><g fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><circle cx="12" cy="12" r="9.5"/><path d="M12 11.5v5M12 7.5v.1"/></g></svg>';
    return svg.firstChild;
  };
  const opening = () =>
    h("section.opening", {},
      h("div.sticker", {}, h("h2", {}, rich(page.summary.title)), paragraphs(page.summary.text), draw(page.summary.blocks)),
      h("div.sticker.up.ask", {}, h("span", {}, words.ask), h("h2", {}, rich(page.decision?.title ?? words.none)), paragraphs(page.decision?.text),
        page.decision?.answer && h("p.answer", {}, rich(page.decision.answer))));

  const docked = numbered.length > 2;
  const dock = docked && h("nav.dock", { "aria-label": words.dock }, numbered.map(({ number }) => h("a", { href: `#n${number}` }, number)));
  document.body.append(header(),
    h(cls("div.page", docked && "docked"), {}, dock,
      h("main", {}, page.example && h("p.example", {}, info(), h("span", {}, h("b", {}, words.example), " ", rich(page.example))), opening(), draw(page.blocks))),
    viewer);

  // The dock marks the number being read: the last one whose top has passed a third of the window.
  if (docked) {
    const parts = [...document.querySelectorAll("[data-number]")];
    const links = [...dock.children];
    let current = -1;
    const follow = () => {
      const now = parts.findLastIndex((part) => part.getBoundingClientRect().top <= innerHeight / 3);
      if (now === current) return;
      links[current]?.removeAttribute("aria-current");
      links[now]?.setAttribute("aria-current", "true");
      current = now;
      const link = links[Math.max(now, 0)];
      dock.scrollTo({ left: link.offsetLeft - dock.clientWidth / 2 + 22, top: link.offsetTop - dock.clientHeight / 2 + 22, behavior: "instant" });
    };
    addEventListener("scroll", follow, { passive: true });
    addEventListener("resize", follow);
    follow();
  }
  // The numbers exist only now, so an address that names one has to be followed again.
  if (location.hash) document.getElementById(location.hash.slice(1))?.scrollIntoView({ behavior: "instant" });
}
