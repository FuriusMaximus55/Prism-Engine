/* Small helpers over the written pages. Without JavaScript every page is still complete. */
(function () {
  const el = (tag, props, parent) => {
    const e = Object.assign(document.createElement(tag), props);
    if (parent) parent.appendChild(e);
    return e;
  };

  /* ---------- Home: a file that explains itself ---------- */
  // Each line is [text] or [text, title, explanation, page]
  const EXAMPLES = {
    "Explosion": [
      ['{'],
      ['  "format": 1,', "format", "Version of the file format. It is always 1.", "effects/file/#root"],
      ['  "duration": 1.5,', "duration", "Length of one cycle in seconds. From 0.05 to 600.", "effects/file/#root"],
      ['  "anchor": {"type": "world"},', "anchor", "The effect stays where it was cast. It can also follow an entity or its hand.", "effects/file/#anchor"],
      ['  "layers": ['],
      ['    {"type": "sprites",', "sprites", "A layer of particles. An effect stacks up to 24 layers.", "effects/particles/"],
      ['     "burst": 260, "life": 1,', "burst and life", "260 particles born at once, each living 1 second.", "effects/particles/#emission"],
      ['     "velocityRandom": 8, "drag": 3,', "movement", "They fly off in random directions and air friction stops them.", "effects/particles/#movement"],
      ['     "size": [0.3, 0],', "size", "In blocks, at birth and at death. Here they shrink to nothing.", "effects/particles/#appearance"],
      ['     "color": ["#FFF6C0", "#FF7020", "#40000000"],', "color", "From birth to death. The last two digits of the third one are opacity: it fades out.", "effects/common/#appearance"],
      ['     "glow": 1.8},', "glow", "Bloom around the particles, from 0 to 4.", "effects/common/#appearance"],
      ['    {"type": "distort", "mode": "wave", "radius": [0.5, 7]},', "distort", "A shockwave that bends the picture, growing from 0.5 to 7 blocks.", "effects/world/#distort"],
      ['    {"type": "shake", "strength": 3, "life": 0.5},', "shake", "Shakes the camera of players nearby for half a second.", "effects/feedback/#shake"],
      ['    {"type": "sound", "sound": "minecraft:entity.generic.explode"}', "sound", "Any sound of the game or of a mod.", "effects/feedback/#sound"],
      ['  ]'], ['}']
    ],
    "Magic circle": [
      ['{'],
      ['  "format": 1,', "format", "Version of the file format. It is always 1.", "effects/file/#root"],
      ['  "duration": 4, "loop": true,', "duration and loop", "A 4 second cycle that starts again until you remove it.", "effects/file/#root"],
      ['  "anchor": {"type": "world"},', "anchor", "The effect stays where it was cast.", "effects/file/#anchor"],
      ['  "layers": ['],
      ['    {"type": "sprites",', "sprites", "A layer of particles.", "effects/particles/"],
      ['     "rate": 220, "life": 1.2,', "rate and life", "220 particles per second, each living 1.2 seconds.", "effects/particles/#emission"],
      ['     "ring": 1.5, "orbit": 140,', "ring and orbit", "Born on a circle of 1.5 blocks and turning around it at 140 degrees per second.", "effects/particles/#movement"],
      ['     "color": ["#FFFFFF", "#B060FF", "#3010A000"]},', "color", "White at birth, then violet, then transparent.", "effects/common/#appearance"],
      ['    {"type": "mesh", "shape": "ring",', "mesh", "A flat 3D ring under the particles.", "effects/ribbons/#mesh"],
      ['     "radius": [1.5, 1.5], "spin": 90}', "radius and spin", "Same radius from start to end, turning 90 degrees per second.", "effects/ribbons/#mesh"],
      ['  ]'], ['}']
    ],
    "Sword trail": [
      ['{'],
      ['  "format": 1,', "format", "Version of the file format. It is always 1.", "effects/file/#root"],
      ['  "duration": 5, "loop": true,', "duration and loop", "Keeps running until you remove it.", "effects/file/#root"],
      ['  "anchor": {"type": "hand"},', "anchor", "Follows the hand of whoever carries the effect.", "effects/file/#anchor"],
      ['  "bind": {"hold": "item", "items": ["#minecraft:swords"]},', "bind", "Appears by itself on anyone holding a sword.", "effects/file/#bind"],
      ['  "layers": ['],
      ['    {"type": "trail",', "trail", "A ribbon left behind as the hand moves.", "effects/ribbons/#trail"],
      ['     "life": 0.45, "width": [0.45, 0],', "life and width", "The tail lasts 0.45 seconds and narrows from 0.45 blocks to nothing.", "effects/ribbons/#trail"],
      ['     "color": ["#FFFFFF", "#FF4FD8", "#5A2BFF00"]}', "color", "From white through pink to transparent violet.", "effects/common/#appearance"],
      ['  ]'], ['}']
    ]
  };

  function anatomy(root) {
    const tabs = el("div", { className: "anatomy-tabs" }, root);
    const file = el("div", { className: "anatomy-file" }, root);
    const note = el("div", { className: "anatomy-note" }, root);
    note.setAttribute("aria-live", "polite");

    function explain(line, button) {
      file.querySelectorAll("button").forEach(b => b.setAttribute("aria-pressed", b === button));
      note.textContent = "";
      el("strong", { textContent: line[1] }, note);
      el("p", { textContent: line[2] }, note);
      el("a", { textContent: "All its options", href: line[3] }, note);
    }
    function show(name, tab) {
      tabs.querySelectorAll("button").forEach(b => b.setAttribute("aria-pressed", b === tab));
      file.textContent = "";
      let first = true;
      EXAMPLES[name].forEach(line => {
        const row = el(line.length > 1 ? "button" : "div", { textContent: line[0] }, file);
        if (line.length < 2) return;
        row.type = "button";
        row.addEventListener("click", () => explain(line, row));
        // Open on the first layer, the line that says most
        if (first && line[1] !== "format" && line[0].includes('"type":') && !line[0].includes('"anchor"')) {
          first = false;
          explain(line, row);
        }
      });
    }
    Object.keys(EXAMPLES).forEach((name, i) => {
      const tab = el("button", { type: "button", textContent: name }, tabs);
      tab.addEventListener("click", () => show(name, tab));
      if (!i) show(name, tab);
    });
  }

  /* ---------- Reference: field tables become a filterable list ---------- */
  function fieldLists(page) {
    const lists = [];
    page.querySelectorAll("table").forEach(table => {
      const head = [...table.querySelectorAll("thead th")].map(th => th.textContent.trim());
      const at = name => head.indexOf(name);
      if (at("Type") < 0 || at("Default") < 0 || at("What it does") < 0) return;
      const list = el("dl", { className: "fieldlist" });
      table.querySelectorAll("tbody tr").forEach(tr => {
        const cell = name => (at(name) < 0 ? "" : tr.children[at(name)].innerHTML.trim());
        const row = el("div", {}, list);
        const term = el("dt", { innerHTML: tr.children[0].innerHTML }, row);
        el("span", { innerHTML: cell("Type") }, term);
        const body = el("dd", { innerHTML: cell("What it does") }, row);
        const facts = el("p", {}, body);
        const fallback = cell("Default");
        if (fallback === "required") el("b", { textContent: "Required" }, facts);
        else if (fallback) el("span", { innerHTML: "Default " + fallback }, facts);
        if (cell("Allowed")) el("span", { innerHTML: "Allowed " + cell("Allowed") }, facts);
      });
      (table.closest(".md-typeset__scrollwrap") || table).replaceWith(list);
      lists.push(list);
    });
    return lists;
  }

  /* A search box that hides what does not match, and the headings left with nothing under them */
  function filter(page, label, items, lists) {
    const bar = el("div", { className: "filter" });
    const input = el("input", { type: "search", placeholder: label }, bar);
    input.setAttribute("aria-label", label);
    const count = el("span", {}, bar);
    count.setAttribute("aria-live", "polite");
    page.querySelector("h1").after(bar);
    input.addEventListener("input", () => {
      const words = input.value.toLowerCase().split(/\s+/).filter(Boolean);
      let shown = 0;
      items.forEach(item => {
        const text = item.textContent.toLowerCase();
        item.hidden = !words.every(w => text.includes(w));
        if (!item.hidden) shown++;
      });
      count.textContent = words.length ? shown + (shown === 1 ? " match" : " matches") : "";
      // While searching, only the matches and their headings stay
      page.classList.toggle("filtering", words.length > 0);
      page.querySelectorAll(":scope > h2, :scope > h3").forEach(h => {
        let next = h.nextElementSibling, alive = false;
        while (next && !/^H[12]$/.test(next.tagName) && !(h.tagName === "H3" && next.tagName === "H3")) {
          if (lists.some(list => list === next || next.contains(list))
              && items.some(i => !i.hidden && next.contains(i))) alive = true;
          if (items.includes(next) && !next.hidden) alive = true;
          next = next.nextElementSibling;
        }
        h.hidden = words.length > 0 && !alive;
      });
    });
  }

  function openLinked() {
    const target = location.hash && document.getElementById(decodeURIComponent(location.hash.slice(1)));
    if (target && target.tagName === "DETAILS") { target.open = true; target.scrollIntoView(); }
  }

  function start() {
    const page = document.querySelector(".md-content__inner");
    if (!page || page.dataset.on) return;
    page.dataset.on = 1;
    const example = page.querySelector(".anatomy");
    if (example) anatomy(example);
    const blocks = [...page.querySelectorAll("details.block")];
    if (blocks.length) {
      filter(page, "Search blocks, for example noise or swirl", blocks, blocks);
    } else {
      const lists = fieldLists(page);
      const rows = lists.flatMap(list => [...list.children]);
      if (rows.length > 9) filter(page, "Filter the fields of this page", rows, lists);
    }
    openLinked();
    window.addEventListener("hashchange", openLinked);
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start);
  else start();
  window.PrismExamples = EXAMPLES;
})();
