// Draws window.PAGE (data.js, made by `tools/pages/pages.py build`): the header, the opening and then page.blocks, in order.
// Each block type is a function of `blocks` below, and any page may use any of them. The words here are the template's
// own; everything else is data.
{
  const page = window.PAGE;
  const words = {
    pt: {
      ask: "O que decidir", none: "Nada a decidir", before: "Antes", after: "Depois", both: "Lado a lado", marks: "Marcas",
      doubt: "Parece errado", commit: "Commit", date: "Data", example: "Página de exemplo.", dock: "Ir para o número",
      version: "Versão", image: "Imagem", close: "Fechar", enlarge: "Ampliar", swap: "Trocar para", to: "para",
      points: (n) => (n === 1 ? "1 ponto" : `${n} pontos`),
      doubts: (n) => (n === 1 ? "1 parece errado" : `${n} parecem errados`),
    },
    en: {
      ask: "To decide", none: "Nothing to decide", before: "Before", after: "After", both: "Side by side", marks: "Marks",
      doubt: "Looks wrong", commit: "Commit", date: "Date", example: "Example page.", dock: "Go to number",
      version: "Version", image: "Image", close: "Close", enlarge: "Enlarge", swap: "Switch to", to: "to",
      points: (n) => (n === 1 ? "1 point" : `${n} points`),
      doubts: (n) => (n === 1 ? "1 looks wrong" : `${n} look wrong`),
    },
  }[page.lang.split("-")[0]];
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
  // The little markup a text may use: `code`, **bold**, #123 for an issue or PR and [[2b]] for a number of the page.
  const rich = (text) =>
    String(text).split(/(`[^`]+`|\*\*[^*]+\*\*|#\d+\b|\[\[\d*[a-z]*\]\])/).map((part) => {
      if (/^`/.test(part)) return h("code", {}, part.slice(1, -1));
      if (/^\*\*/.test(part)) return h("b", {}, part.slice(2, -2));
      if (/^\[\[/.test(part)) return h("a", { href: `#n${parseInt(part.slice(2), 10)}` }, h("b", {}, part.slice(2, -2)));
      if (/^#\d/.test(part)) return h("a", { href: `${page.repo}/issues/${part.slice(1)}` }, part);
      return part;
    });
  const paragraphs = (text) => [text ?? []].flat().map((p) => h("p", {}, rich(p)));
  const list = (items) => items && h("ul.list", {}, items.map((it) => h("li", {}, h("span", {}, rich(it)))));

  // Everything with a number, in the order of the page, with the section it is in. The build gives the numbers.
  const numbered = [];
  {
    let group = null;
    const walk = (list) =>
      (list ?? []).forEach((block) => {
        if (block.type === "section") group = block;
        if (block.type === "item") {
          numbered.push({ ...block, group });
          walk([...(block.blocks ?? []), ...(block.beside ?? [])]);
        }
        if (block.type === "gallery" && block.numbered) for (const it of block.images) numbered.push({ ...it, group });
      });
    walk(page.blocks);
  }
  const inside = (it) => [...(it.blocks ?? []), ...(it.beside ?? [])];
  const thumbOf = (it) => it.src ?? inside(it).flatMap((block) => block.images ?? []).map((image) => image.src ?? image.after ?? image.before)[0];

  // Images of one block may differ in size, and an image may have changed size.
  const sizeOf = (block, i, side) => (side === "before" && block.images[i].sizeBefore) || block.images[i].size;
  // Marks and crops are in the pixels of the image. A place is one box, or a list with one box for each image.
  const placeOn = (place, i) => (Array.isArray(place?.[0]) || place?.[0] === null ? place[i] : place);
  const percent = (v, of) => `${(v / of) * 100}%`;
  const mark = (block, point, side, i) => {
    if (point.image != null && point.image !== i) return null;
    const at = placeOn(side === "before" && point.atBefore !== undefined ? point.atBefore : point.at, i);
    if (!at) return null;
    const [w, t] = sizeOf(block, i, side);
    // A narrow box in a wide image is small on the page, and so is its line. The build says where its number covers least.
    return h(cls("span.mark", w > t * 1.2 && at[2] < w * 0.1 && "tight", `to-${point.place?.[i] ?? "nw"}`), { style: { left: percent(at[0], w), top: percent(at[1], t), width: percent(at[2], w), height: percent(at[3], t) } }, h("b", {}, point.id));
  };
  const crop = (src, size, [x, y, w, t], caption) =>
    h("figure.crop", {}, caption && h("figcaption", {}, caption),
      h("div", { style: { "aspect-ratio": `${w} / ${t}` } },
        h("img", { src, alt: "", style: { width: percent(size[0], w), left: percent(-x, w), top: percent(-y, t) } })));
  const crops = (block, point, i) => {
    const at = placeOn(point.crop, point.image ?? i);
    if (!at) return null;
    const on = point.image ?? i;
    const image = block.images[on];
    const both = image.before && image.after && !point.only;
    const one = (side, box, caption) => crop(image[side] ?? image.src, sizeOf(block, on, side), box, caption);
    if (!both) return h("div.crops", {}, one(point.only ?? "after", at, point.only ? words[point.only] : block.images.length > 1 && image.label));
    return h(cls("div.crops", at[3] >= at[2] * 0.8 && "across"), {}, one("before", placeOn(point.cropBefore, on) ?? at, words.before), one("after", at, words.after));
  };
  const points = (block, i) =>
    block.points?.length &&
    h("ol.points", {}, block.points.map((point) =>
      h("li.point", {}, h("div", {}, h("span.tag", {}, point.id), h("div", {}, point.doubt && h("span.chip.bad", {}, words.doubt), point.in && h("span.chip.off", {}, point.in), paragraphs(point.text))), crops(block, point, i))));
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
  // An image alone, or every version of it side by side.
  const enlarge = (it) => {
    const all = it.images ?? [it];
    const wide = (image) => Math.max(image.size[0] / 2, 412);
    viewer.replaceChildren(h("button", { type: "button", "aria-label": words.close, onclick: () => viewer.close(), style: { "--w": `${all.reduce((sum, image) => sum + wide(image) + 18, 14)}px` } },
      h("span.chip.on", {}, words.close),
      it.images ? h("span.versions", {}, all.map((image) => h("span", { style: { "--of": wide(image) } }, h("span.chip", {}, image.label), img(image.src, image.label, image.size)))) : img(it.src, it.title ?? it.label ?? "", it.size)));
    viewer.showModal();
    viewer.scrollTop = 0;
  };

  // A name in code breaks between its words.
  const broken = (text) => rich(text).flatMap((part) => (typeof part === "string" ? part.split(/(?<=[a-z])(?=[A-Z])/).flatMap((word, i) => (i ? [h("wbr"), word] : [word])) : [part]));

  // Boxes and arrows that branch and join. Handwritten because a page loads nothing from other sites, and the libraries
  // that lay out graphs are many times the size of this whole template. It does what they do, in the usual four steps:
  // a row for each box, below all that point to it; an order in each row with few crossings; a place across the row
  // near what a box is joined to; and lines that go around the boxes, through a point kept for them in every row.
  const GAP = 14;
  function rowsOf(boxes, arrows) {
    const nodes = boxes.map((box) => ({ box, out: [], in: [] }));
    const byId = new Map(boxes.map((box, i) => [box.id, nodes[i]]));
    const edges = arrows.map((arrow) => ({ arrow, from: byId.get(arrow.from), to: byId.get(arrow.to) }));
    // An arrow back to something above it is laid out the other way round, and only its head tells.
    const state = new Map();
    const visit = (node) => {
      state.set(node, "open");
      for (const edge of edges.filter((it) => it.from === node && !it.back)) {
        if (state.get(edge.to) === "open") edge.back = true;
        else if (!state.has(edge.to)) visit(edge.to);
      }
      state.set(node, "done");
    };
    nodes.forEach((node) => state.has(node) || visit(node));
    for (const edge of edges) {
      [edge.top, edge.bottom] = edge.back ? [edge.to, edge.from] : [edge.from, edge.to];
      edge.top.out.push(edge);
      edge.bottom.in.push(edge);
    }
    const rowOf = (node) => (node.row ??= node.in.length ? Math.max(...node.in.map((edge) => rowOf(edge.top))) + 1 : 0);
    nodes.forEach(rowOf);
    for (const node of nodes) if (!node.in.length && node.out.length) node.row = Math.min(...node.out.map((edge) => edge.bottom.row)) - 1;
    // Rows of boxes and, between them, rows for the texts of the arrows. A line has a place in each row it crosses.
    const rows = Array.from({ length: Math.max(...nodes.map((node) => node.row)) * 2 + 1 }, () => []);
    for (const node of nodes) rows[(node.at = node.row * 2)].push(node);
    for (const edge of edges) {
      const crossed = Array.from({ length: edge.bottom.at - edge.top.at - 1 }, (_, i) => ({ edge, at: edge.top.at + 1 + i }));
      crossed[2 * Math.floor(crossed.length / 4)].label = edge.arrow.text;
      edge.path = [edge.top, ...crossed, edge.bottom];
      for (const place of crossed) rows[place.at].push(place);
      edge.path.forEach((place, i) => {
        if (i > 0) (place.up ??= []).push(edge.path[i - 1]);
        if (i < edge.path.length - 1) (place.down ??= []).push(edge.path[i + 1]);
      });
    }
    return { rows: ordered(rows), edges };
  }
  const mean = (list) => list.reduce((sum, it) => sum + it, 0) / list.length;
  function ordered(rows) {
    const index = (all) => all.forEach((row) => row.forEach((place, i) => { place.i = i; }));
    const crossings = (all) => {
      let count = 0;
      for (const row of all) {
        const lines = row.flatMap((place) => (place.down ?? []).map((next) => [place.i, next.i]));
        lines.forEach(([a, b], i) => lines.slice(i + 1).forEach(([c, d]) => { if ((a - c) * (b - d) < 0) count += 1; }));
      }
      return count;
    };
    // Each line in turn starts at one end of the rows it crosses: some crossings only go away when a whole line moves.
    const lines = [...new Set(rows.flat().filter((place) => place.edge).map((place) => place.edge))];
    const starts = [null, ...lines.flatMap((line) => [[line, -1], [line, 1]])];
    const first = rows.map((row) => [...row]);
    let best = first;
    let least = Infinity;
    for (const start of starts) {
      const now = first.map((row) => (start ? [...row].sort((a, b) => ((a.edge === start[0]) - (b.edge === start[0])) * start[1]) : [...row]));
      index(now);
      for (let turn = 0; turn <= 12 && least > 0; turn += 1) {
        const count = crossings(now);
        if (count < least) [least, best] = [count, now.map((row) => [...row])];
        const side = turn % 2 ? "down" : "up";
        for (const row of turn % 2 ? [...now].reverse() : now) {
          const wanted = new Map(row.map((place) => [place, place[side] ? mean(place[side].map((it) => it.i)) : place.i]));
          row.sort((a, b) => wanted.get(a) - wanted.get(b));
          row.forEach((place, i) => { place.i = i; });
        }
      }
    }
    index(best);
    return best;
  }
  // The centers nearest to the wanted ones that keep the order of a row and the space between its boxes.
  function settle(row, wanted) {
    let reach = 0;
    const offsets = row.map((place, i) => (reach += i ? (row[i - 1].w + place.w) / 2 + GAP : 0));
    const groups = [];
    row.forEach((place, i) => {
      let group = { sum: wanted[i] - offsets[i], n: 1 };
      while (groups.length && groups.at(-1).sum / groups.at(-1).n > group.sum / group.n) {
        const last = groups.pop();
        group = { sum: group.sum + last.sum, n: group.n + last.n };
      }
      groups.push(group);
    });
    const starts = groups.flatMap((group) => Array(group.n).fill(group.sum / group.n));
    row.forEach((place, i) => { place.x = starts[i] + offsets[i]; });
  }
  // A line that crosses several rows goes straight down as far as the boxes beside it leave room.
  function straighten(edge, rows) {
    const room = (place) => {
      const row = rows[place.at];
      const [left, right] = [row[place.i - 1], row[place.i + 1]];
      return [left ? left.x + (left.w + place.w) / 2 + GAP : -Infinity, right ? right.x - (right.w + place.w) / 2 - GAP : Infinity];
    };
    let run = [];
    let [from, to] = [-Infinity, Infinity];
    const end = () => {
      const x = Math.max(from, Math.min(to, mean(run.map((place) => place.x))));
      for (const place of run) place.x = x;
    };
    for (const place of edge.path.slice(1, -1)) {
      const [least, most] = room(place);
      if (run.length && Math.max(from, least) > Math.min(to, most)) {
        end();
        [run, from, to] = [[], -Infinity, Infinity];
      }
      run.push(place);
      [from, to] = [Math.max(from, least), Math.min(to, most)];
    }
    end();
  }
  function diagram(b) {
    const { rows, edges } = rowsOf(b.boxes, b.arrows);
    const places = rows.flat();
    for (const place of places) {
      // Wide enough for its arrows to come in and go out apart.
      const least = place.box && Math.max(44, Math.max(place.in.length, place.out.length) * 14);
      if (place.box) place.el = h(cls("div.box", place.box.tone), {}, h("b", { style: { "min-width": `${least}px` } }, broken(place.box.text)), place.box.note && h("small", {}, rich(place.box.note)));
      else if (place.label) place.el = h(cls("span.label", place.edge.arrow.tone), {}, h("span", {}, rich(place.label)));
    }
    const lines = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    const area = h("div.area", { "aria-hidden": "true" }, lines, places.map((place) => place.el));
    const name = (id) => b.boxes.find((box) => box.id === id).text;
    const root = h("figure.diagram", {}, b.title && h("figcaption", {}, rich(b.title)), h("div.scroll", {}, area),
      h("ul.said", {}, b.arrows.map((arrow) => h("li", {}, `${name(arrow.from)} ${words.to} ${name(arrow.to)}${arrow.text ? `: ${arrow.text}` : ""}`))));

    const draw = () => {
      const room = root.clientWidth;
      if (!room) return;
      const most = Math.max(...rows.map((row) => row.filter((place) => place.box).length));
      area.style.setProperty("--box", `${Math.max(92, Math.min(230, Math.floor((room - GAP * (most - 1)) / most)))}px`);
      for (const place of places) {
        if (place.el) place.el.style.height = "";
        place.w = place.el ? Math.ceil(place.el.getBoundingClientRect().width) : 6;
        place.h = place.el ? Math.ceil(place.el.getBoundingClientRect().height) : 0;
      }
      for (const row of rows) settle(row, row.map((_, i) => i));
      for (let turn = 0; turn < 24; turn += 1) {
        for (const row of turn % 2 ? [...rows].reverse() : rows) {
          settle(row, row.map((place) => {
            const near = [...(place.up ?? []), ...(place.down ?? [])];
            return near.length ? mean(near.map((it) => it.x)) : place.x;
          }));
        }
      }
      for (const edge of edges) straighten(edge, rows);
      const left = Math.min(...places.map((place) => place.x - place.w / 2));
      let y = 0;
      rows.forEach((row, i) => {
        const height = Math.max(0, ...row.map((place) => place.h));
        for (const place of row) Object.assign(place, { x: place.x - left, y, h: place.box ? height : place.h, row: height });
        y += height + (i < rows.length - 1 ? 17 : 0);
      });
      const width = Math.max(...places.map((place) => place.x + place.w / 2));
      Object.assign(area.style, { width: `${width}px`, height: `${y}px` });
      for (const { el, box, x, y: top, w, h: height, row } of places) {
        if (el) Object.assign(el.style, { left: `${x - w / 2}px`, top: `${top + (box ? 0 : (row - height) / 2)}px`, height: box ? `${height}px` : "" });
      }
      // Where each line leaves and enters: apart from the others of the same side, and straight when it can be.
      const ports = (place, side, next) => {
        const own = edges.filter((edge) => edge[side] === place).sort((a, c) => next(a).x - next(c).x);
        own.forEach((edge, i) => {
          const half = place.w / 2 - 16;
          edge[`${side}X`] = own.length === 1 ? Math.max(place.x - half, Math.min(place.x + half, next(edge).x)) : place.x - half + (2 * half * (i + 0.5)) / own.length;
        });
      };
      for (const place of places.filter((it) => it.box)) {
        ports(place, "top", (edge) => edge.path[1]);
        ports(place, "bottom", (edge) => edge.path.at(-2));
      }
      lines.setAttribute("viewBox", `0 0 ${width} ${y}`);
      lines.replaceChildren(...edges.map((edge) => {
        const crossed = edge.path.slice(1, -1);
        const stops = [[edge.topX, edge.top.y + edge.top.h], ...crossed.flatMap((it) => (it.row ? [[it.x, it.y], [it.x, it.y + it.row]] : [[it.x, it.y]])), [edge.bottomX, edge.bottom.y]];
        const [head, tail] = edge.back ? [stops[0], 1] : [stops.at(-1), -1];
        const line = stops.slice(1).reduce((d, [x, down], i) => {
          const [x0, y0] = stops[i];
          const middle = (y0 + down) / 2;
          return `${d}${x0 === x ? `V${down}` : `C${x0} ${middle} ${x} ${middle} ${x} ${down}`}`;
        }, `M${stops[0].join(" ")}`);
        const path = document.createElementNS("http://www.w3.org/2000/svg", "g");
        if (edge.arrow.tone) path.setAttribute("class", edge.arrow.tone);
        for (const d of [line, `M${head[0] - 6} ${head[1] + tail * 8}L${head[0]} ${head[1] + tail * 1.5}L${head[0] + 6} ${head[1] + tail * 8}`]) {
          const one = document.createElementNS("http://www.w3.org/2000/svg", "path");
          one.setAttribute("d", d);
          path.append(one);
        }
        return path;
      }));
    };
    let last = 0;
    new ResizeObserver(() => { if (root.clientWidth !== last) { last = root.clientWidth; draw(); } }).observe(root);
    document.fonts.ready.then(draw);
    return root;
  }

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
          b.facts && h("dl.facts", {}, b.facts.map(([name, text]) => h("div", {}, h("dt", {}, `${name}: `), h("dd", {}, Array.isArray(text) ? list(text) : rich(text)))))),
        h("div.in", {}, draw(b.beside ?? b.blocks))),

    // Images side by side: themes, sizes, states or variants of one thing.
    images: (b) => {
      const look = h(cls("div.look", layout(b, b.images.length)));
      look.append(h("div.stage.row", { style: { "--n": b.images.length, ...sizes(b) }, ...(b.images.length > 1 && { tabindex: 0, role: "group", "aria-label": words.image }) }, b.images.map((image, i) =>
        h("figure.shot", {}, h("figcaption", {}, h("span", {}, image.label)), h("div.pic", {}, img(image.src, image.alt ?? image.label ?? "", image.size), (b.points ?? []).map((point) => mark(b, point, "after", i)))))), points(b, 0) || "");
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
              img(image[side], "", sizeOf(b, state.image, side)), (b.points ?? []).map((point) => mark(b, point, side, state.image))));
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
          (it.number || it.title || it.text) && h("figcaption", {}, it.number && h("span.disc", {}, it.number), h("div", {}, it.title && h("b", {}, rich(it.title)), paragraphs(it.text)))))),

    code: (b) =>
      h("figure.code", {},
        h("figcaption", {}, b.path && h("a", { href: `${page.repo}/blob/${page.commit}/${b.path}#L${b.from}-L${b.from + b.code.length - 1}` }, h("code", {}, `${b.path.split("/").pop()}:${b.from}`)), b.path && b.note && " · ", b.note && rich(b.note)),
        h("pre", {}, b.code.map((line, i) => h("span", {}, h("i", {}, (b.from ?? 1) + i), line || " ")))),

    table: (b) => {
      // Numbers line up on the right, but for the first column, which names the row.
      const numeric = b.columns.map((_, i) => i > 0 && b.rows.every((row) => /^[−+]?[\d.,]*%?$/.test(row[i])));
      const cell = (tag, text, i) => h(cls(tag, numeric[i] && "num"), tag === "th" ? { scope: "col" } : {}, broken(text));
      return h("div.table", {}, h("table", {}, b.title && h("caption", {}, rich(b.title)),
        h("thead", {}, h("tr", {}, b.columns.map((text, i) => cell("th", text, i)))),
        h("tbody", {}, b.rows.map((row) => h("tr", {}, row.map((text, i) => cell("td", text, i)))))));
    },
    bars: (b) => {
      const top = Math.max(...b.bars.map((bar) => bar.value));
      return h("ul.bars", {}, b.bars.map((bar) => h("li", {}, h("b", {}, bar.label), h(cls("span.track", bar.tone), {}, h("i", { style: { width: percent(bar.value, top) } })), h("b", {}, bar.text ?? bar.value))));
    },
    steps: (b) => h("div.flow", {}, h("ol.steps", {}, b.steps.map((step) => h(cls("li", step.tone), {}, h("span", {}, rich(step.text ?? step)))))),
    diagram,
  };
  // Diagrams in a row, such as a before and an after, stand side by side where they fit.
  const draw = (list) =>
    (list ?? []).flatMap((block, i) => {
      if (block.type !== "diagram") return [blocks[block.type](block)];
      if (list[i - 1]?.type === "diagram") return [];
      const end = list.findIndex((other, at) => at > i && other.type !== "diagram");
      return [h("div.diagrams", {}, list.slice(i, end < 0 ? list.length : end).map(diagram))];
    });

  const header = () =>
    h("header", {},
      h("div", {},
        h("img", { src: "logo.svg", alt: "", width: 44, height: 44 }),
        h("div", {}, h("p.eyebrow", {}, page.kind), h("h1", {}, page.title)),
        h("dl", {},
          page.source && h("div", {}, h("dt", {}, page.source.kind), h("dd", {}, rich(`#${page.source.number}`))),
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
