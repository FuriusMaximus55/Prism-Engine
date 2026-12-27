/* Hero animation and the Effect Maker. Plain canvas, no dependencies. */
(function () {
  const still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  function glow(g, x, y, r, rgb, a) {
    const s = g.createRadialGradient(x, y, 0, x, y, r);
    s.addColorStop(0, `rgba(${rgb},${a})`);
    s.addColorStop(1, `rgba(${rgb},0)`);
    g.fillStyle = s;
    g.fillRect(x - r, y - r, r * 2, r * 2);
  }

  /* Runs frame(dt, ctx, width, height) while the canvas is on the page */
  function animate(canvas, frame) {
    const g = canvas.getContext("2d");
    let last = performance.now();
    function loop(now) {
      if (!canvas.isConnected) return;
      const dt = Math.min(0.05, (now - last) / 1000);
      last = now;
      const w = canvas.clientWidth, h = canvas.clientHeight, d = Math.min(2, window.devicePixelRatio || 1);
      if (w && canvas.width !== Math.round(w * d)) { canvas.width = Math.round(w * d); canvas.height = Math.round(h * d); }
      g.setTransform(d, 0, 0, d, 0, 0);
      g.clearRect(0, 0, w, h);
      frame(dt, g, w, h);
      requestAnimationFrame(loop);
    }
    requestAnimationFrame(loop);
  }

  function hero(canvas) {
    const colors = ["255,93,143", "255,179,71", "255,230,109", "74,222,128", "76,201,240", "139,92,246"];
    const bits = [];
    let t = 0;
    animate(canvas, (dt, g, w, h) => {
      t += dt;
      const wide = w > 620, cx = w * (wide ? 0.72 : 0.5), cy = h * (wide ? 0.52 : 0.8), s = Math.min(w, h) * (wide ? 0.24 : 0.2);
      g.globalCompositeOperation = "lighter";
      glow(g, cx, cy, s * 2.6, "90,60,200", 0.28);
      g.lineWidth = 3;
      g.strokeStyle = "rgba(255,255,255,.85)";
      const from = wide ? w * 0.48 : 0, beam = g.createLinearGradient(from, 0, cx - s * 0.45, 0);
      beam.addColorStop(0, "rgba(255,255,255,0)"); beam.addColorStop(1, "rgba(255,255,255,.9)");
      g.strokeStyle = beam;
      g.beginPath(); g.moveTo(from, cy + s * 0.3); g.lineTo(cx - s * 0.45, cy + s * 0.05); g.stroke();
      colors.forEach((c, i) => {
        g.strokeStyle = `rgba(${c},${0.45 + 0.2 * Math.sin(t * 2 + i)})`;
        g.beginPath(); g.moveTo(cx + s * 0.4, cy);
        g.lineTo(w, cy + (i - 3.4) * h * 0.075); g.stroke();
        if (bits.length < 420 && Math.random() < dt * 26) {
          const k = Math.random();
          bits.push({ x: cx + s * 0.4 + (w - cx) * k * 0.8, y: cy + (i - 3.4) * h * 0.075 * k * 0.8,
                      vx: 20 + Math.random() * 40, vy: (Math.random() - 0.5) * 30, age: 0, life: 1 + Math.random() * 1.5, c });
        }
      });
      g.lineWidth = 2.5;
      g.strokeStyle = "#fff";
      g.shadowColor = "#a78bfa"; g.shadowBlur = 24;
      g.beginPath(); g.moveTo(cx, cy - s); g.lineTo(cx + s * 0.95, cy + s * 0.65); g.lineTo(cx - s * 0.95, cy + s * 0.65);
      g.closePath(); g.stroke();
      g.shadowBlur = 0;
      for (let i = bits.length - 1; i >= 0; i--) {
        const p = bits[i];
        p.age += dt; p.x += p.vx * dt; p.y += p.vy * dt;
        if (p.age > p.life) { bits.splice(i, 1); continue; }
        glow(g, p.x, p.y, 7, p.c, 1 - p.age / p.life);
      }
      g.globalCompositeOperation = "source-over";
    });
  }

  /* ---------- Effect Maker ---------- */
  const BASE = { rate: 120, burst: 0, life: 1.2, size: 0.18, spread: 0.15, up: 1.5, random: 0.6, gravity: 0,
                 drag: 0, turbulence: 0, ring: 0, radial: 0, orbit: 0, glow: 1.2,
                 c1: "#ffffff", c2: "#ff8a20", c3: "#a01000" };
  const PRESETS = {
    "Campfire": { rate: 90, life: 1.1, size: 0.35, spread: 0.25, up: 1.4, random: 0.35, turbulence: 2 },
    "Fountain": { rate: 200, life: 1.6, size: 0.12, up: 5, random: 1.2, gravity: -8, c1: "#ffffff", c2: "#40b0ff", c3: "#1030a0" },
    "Explosion": { rate: 0, burst: 300, life: 1.1, size: 0.25, up: 0, random: 7, drag: 3, glow: 1.8, c1: "#fff6c0", c2: "#ff7020", c3: "#601000" },
    "Magic ring": { rate: 220, life: 1.2, size: 0.14, spread: 0.03, up: 0.5, random: 0.1, ring: 1.4, orbit: 140, c1: "#ffffff", c2: "#b060ff", c3: "#3010a0" },
    "Snow": { rate: 80, life: 3, size: 0.09, spread: 2, up: -0.4, random: 0.2, turbulence: 0.8, glow: 0.4, c1: "#ffffff", c2: "#d8f0ff", c3: "#90b0d0" },
    "Shockwave": { rate: 0, burst: 220, life: 0.8, size: 0.22, spread: 0.05, up: 0, random: 0.2, ring: 0.3, radial: 7, drag: 2, c1: "#ffffff", c2: "#40ffd0", c3: "#0060a0" }
  };
  const SLIDERS = [
    ["rate", "Flow", 0, 500, 5, "Particles per second"], ["burst", "Burst", 0, 600, 10, "Particles all at once"],
    ["life", "Life", 0.1, 4, 0.1, "Seconds each one lives"], ["size", "Size", 0.03, 0.8, 0.01, "Blocks"],
    ["spread", "Spread", 0, 3, 0.05, "Size of the birth area"], ["up", "Rise", -4, 8, 0.1, "Upward speed"],
    ["random", "Chaos", 0, 8, 0.1, "Random speed"], ["gravity", "Gravity", -15, 8, 0.5, "Negative pulls down"],
    ["drag", "Friction", 0, 6, 0.1, "Slows them down"], ["turbulence", "Swirl", 0, 8, 0.2, "Turbulence"],
    ["ring", "Ring", 0, 3, 0.1, "Born on a circle"], ["radial", "Outward", -4, 8, 0.2, "Speed away from the middle"],
    ["orbit", "Orbit", -360, 360, 10, "Degrees per second"], ["glow", "Glow", 0, 3, 0.1, "Bloom"]];

  function rgb(hex) { const n = parseInt(hex.slice(1), 16); return [n >> 16, (n >> 8) & 255, n & 255]; }

  function json(v) {
    const layer = { type: "sprites" };
    if (v.rate > 0) layer.rate = v.rate;
    if (v.burst > 0) layer.burst = v.burst;
    if (!v.rate && !v.burst) layer.rate = 1;
    layer.life = v.life;
    if (v.spread) layer.spread = v.spread;
    if (v.ring) layer.ring = v.ring;
    if (v.radial) layer.radial = v.radial;
    if (v.up) layer.velocity = [0, v.up, 0];
    if (v.random) layer.velocityRandom = v.random;
    if (v.gravity) layer.acceleration = [0, v.gravity, 0];
    if (v.drag) layer.drag = v.drag;
    if (v.turbulence) layer.turbulence = v.turbulence;
    if (v.orbit) layer.orbit = v.orbit;
    layer.size = [v.size, 0];
    layer.color = [v.c1, v.c2, v.c3 + "00"].map(c => c.toUpperCase());
    if (v.glow) layer.glow = v.glow;
    return JSON.stringify({ format: 1, duration: Math.max(2, Math.ceil(v.life)), loop: v.burst === 0,
                            anchor: { type: "world" }, layers: [layer] }, null, 2);
  }

  function maker(root) {
    const v = Object.assign({}, BASE, PRESETS.Campfire);
    const make = (tag, props, parent) => { const e = Object.assign(document.createElement(tag), props); if (parent) parent.appendChild(e); return e; };
    const presets = make("div", { className: "row" }, root);
    const grid = make("div", { className: "maker" }, root);
    const canvas = make("canvas", {}, grid);
    const panel = make("div", { className: "panel" }, grid);
    const inputs = {};
    SLIDERS.forEach(([key, label, min, max, step, help]) => {
      const row = make("label", { title: help }, panel);
      make("span", { textContent: label }, row);
      const input = make("input", { type: "range", min, max, step }, row);
      const out = make("span", {}, row);
      inputs[key] = [input, out];
      input.addEventListener("input", () => { v[key] = +input.value; refresh(); });
    });
    const colors = make("div", { className: "row" }, panel);
    make("span", { textContent: "Colors: start → middle → end " }, colors);
    ["c1", "c2", "c3"].forEach(key => {
      const input = make("input", { type: "color" }, colors);
      inputs[key] = [input];
      input.addEventListener("input", () => { v[key] = input.value; refresh(); });
    });
    const out = make("div", { className: "maker-out" }, root);
    const bar = make("div", { className: "row" }, out);
    make("span", { textContent: "File name:" }, bar);
    const name = make("input", { type: "text", value: "my_effect" }, bar);
    const download = make("button", { textContent: "⬇ Download .prism", type: "button" }, bar);
    const copy = make("button", { textContent: "Copy text", type: "button" }, bar);
    const command = make("p", {}, out);
    const code = make("pre", {}, out);
    const clean = () => name.value.toLowerCase().replace(/[^a-z0-9_]/g, "_") || "my_effect";
    let parts = [], owed = 0, clock = 0, burstDue = true;

    function refresh() {
      SLIDERS.forEach(([key]) => { inputs[key][0].value = v[key]; inputs[key][1].textContent = v[key]; });
      ["c1", "c2", "c3"].forEach(k => inputs[k][0].value = v[k]);
      code.textContent = json(v);
      command.innerHTML = `Save it as <code>prisms/myeffects/${clean()}.prism</code>, then type <code>/prism play myeffects:${clean()}</code>`;
    }
    name.addEventListener("input", refresh);
    Object.keys(PRESETS).forEach((label, i) => {
      const b = make("button", { textContent: label, type: "button", className: i ? "" : "on" }, presets);
      b.addEventListener("click", () => {
        Object.assign(v, BASE, PRESETS[label]);
        presets.querySelectorAll("button").forEach(x => x.classList.toggle("on", x === b));
        parts = []; clock = 0; burstDue = true; refresh();
      });
    });
    download.addEventListener("click", () => {
      const a = make("a", { href: URL.createObjectURL(new Blob([json(v)], { type: "application/json" })), download: clean() + ".prism" });
      a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 1000);
    });
    copy.addEventListener("click", () => navigator.clipboard.writeText(json(v)).then(
      () => { copy.textContent = "Copied ✓"; setTimeout(() => copy.textContent = "Copy text", 1500); },
      () => { copy.textContent = "Select the text below"; }));
    refresh();

    const rnd = () => Math.random() * 2 - 1;
    function spawn() {
      const a = Math.random() * Math.PI * 2;
      parts.push({ age: 0, seed: Math.random(),
        x: Math.cos(a) * v.ring + rnd() * v.spread, y: rnd() * v.spread, z: Math.sin(a) * v.ring + rnd() * v.spread,
        vx: Math.cos(a) * v.radial + rnd() * v.random, vy: v.up + rnd() * v.random, vz: Math.sin(a) * v.radial + rnd() * v.random });
    }
    animate(canvas, (dt, g, w, h) => {
      clock += dt;
      if (v.burst && (burstDue || clock > v.life + 0.6)) { for (let i = 0; i < v.burst; i++) spawn(); clock = 0; burstDue = false; }
      owed += v.rate * dt;
      while (owed >= 1 && parts.length < 2500) { spawn(); owed--; }
      owed %= 1;
      const unit = h / 7, cx = w / 2, cy = h * 0.7;
      const tone = [rgb(v.c1), rgb(v.c2), rgb(v.c3)];
      g.strokeStyle = "rgba(139,92,246,.18)";
      for (let r = 1; r <= 3; r++) { g.beginPath(); g.ellipse(cx, cy, r * unit, r * unit * 0.3, 0, 0, 7); g.stroke(); }
      g.globalCompositeOperation = "lighter";
      const keep = Math.exp(-v.drag * dt);
      for (let i = parts.length - 1; i >= 0; i--) {
        const p = parts[i];
        p.age += dt;
        if (p.age >= v.life) { parts.splice(i, 1); continue; }
        p.vx *= keep; p.vy = p.vy * keep + v.gravity * dt; p.vz *= keep;
        if (v.turbulence) {
          const t = p.age + p.seed * 2, push = v.turbulence * dt * 0.5, f = 2;
          p.vx += (Math.sin(p.y * f * 1.1 + t * 1.7) + Math.sin(p.z * f * 0.7 - t * 2.3)) * push;
          p.vy += (Math.sin(p.z * f * 1.3 + t * 2.1) + Math.sin(p.x * f * 0.9 - t * 1.3)) * push;
          p.vz += (Math.sin(p.x * f * 1.2 + t * 1.9) + Math.sin(p.y * f * 0.8 - t * 1.1)) * push;
        }
        p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt;
        if (v.orbit) {
          const a = v.orbit * Math.PI / 180 * dt, c = Math.cos(a), s = Math.sin(a), x = p.x, z = p.z;
          p.x = x * c - z * s; p.z = x * s + z * c;
        }
        const k = p.age / v.life, half = k < 0.5 ? 0 : 1, m = k * 2 - half;
        const mix = tone[half].map((c, n) => Math.round(c + (tone[half + 1][n] - c) * m));
        const alpha = k < 0.5 ? 1 : 2 - 2 * k;
        const persp = 1 + p.z * 0.06;
        const x = cx + p.x * unit * persp, y = cy - p.y * unit * persp + p.z * unit * 0.25;
        const r = Math.max(0.5, v.size * (1 - k) * unit * persp);
        glow(g, x, y, r, mix.join(), alpha * Math.min(0.6, 0.12 / v.size));
        if (v.glow) glow(g, x, y, r * 2.5, mix.join(), alpha * 0.08 * v.glow);
      }
      g.globalCompositeOperation = "source-over";
    });
  }

  function start() {
    document.querySelectorAll("canvas.prism-hero:not([data-on])").forEach(c => { c.dataset.on = 1; if (!still) hero(c); });
    document.querySelectorAll("#prism-maker:not([data-on])").forEach(e => { e.dataset.on = 1; maker(e); });
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", start);
  else start();
  window.PrismMaker = { json, BASE, PRESETS };
})();
