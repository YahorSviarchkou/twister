/*
 * Twister docs viewer.
 * Reads manifest.json, lists documents and renders them by type:
 *   md      - Markdown (fenced ```mermaid blocks are rendered as diagrams)
 *   html    - standalone HTML artifact in a sandboxed iframe (keeps its own interactivity)
 *   mermaid - a .mmd diagram source
 *   board   - a whiteboard snapshot (board.json), rendered by board.js
 * Routing uses the URL hash: #<doc-id> or #<doc-id>/<heading>.
 */
(function () {
  "use strict";

  const state = {
    manifest: null, bundles: null, messages: null, locale: "en", docs: [],
    byId: new Map(), byPath: new Map(), texts: new Map(), pendingTexts: new Map(), current: null, revision: 0,
  };
  const $ = (sel) => document.querySelector(sel);
  const docsRoot = new URL(".", location.href);

  // ---------- theme ----------
  function storedTheme() {
    try { return localStorage.getItem("tw-docs-theme"); } catch (e) { return null; }
  }
  function applyTheme(theme) {
    if (theme) document.documentElement.setAttribute("data-theme", theme);
    else document.documentElement.removeAttribute("data-theme");
  }
  function isDark() {
    const t = document.documentElement.getAttribute("data-theme");
    if (t) return t === "dark";
    return window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
  }
  applyTheme(storedTheme());
  $("#theme-toggle").addEventListener("click", () => {
    const next = isDark() ? "light" : "dark";
    applyTheme(next);
    try { localStorage.setItem("tw-docs-theme", next); } catch (e) { /* storage unavailable */ }
    if (state.current) show(state.current.id, { keepScroll: true });
  });

  // ---------- language ----------
  function preferredLocale() {
    const fromUrl = new URL(location.href).searchParams.get("lang");
    if (fromUrl === "en" || fromUrl === "ru") return fromUrl;
    try { return localStorage.getItem("tw-docs-language") === "ru" ? "ru" : "en"; }
    catch (_) { return "en"; }
  }
  function applyLocale(locale, remember = false) {
    state.locale = locale;
    state.messages = state.bundles[locale];
    document.documentElement.lang = locale;
    $("#language").value = locale;
    $("#language").setAttribute("aria-label", state.messages.language);
    $("#sections").setAttribute("aria-label", state.messages.sectionsLabel);
    $("#search").placeholder = state.messages.searchPlaceholder;
    $("#search").title = state.messages.searchHint;
    $("#theme-toggle").title = state.messages.themeHint;
    for (const element of document.querySelectorAll("[data-i18n]")) {
      element.textContent = state.messages[element.dataset.i18n];
    }
    if (remember) {
      const url = new URL(location.href);
      url.searchParams.set("lang", locale);
      history.replaceState(null, "", url);
      try { localStorage.setItem("tw-docs-language", locale); } catch (_) { /* storage unavailable */ }
    }
    const catalog = state.messages.documents || {};
    state.docs = state.manifest.docs.map((d) => {
      const translation = catalog[d.id];
      const selected = { ...d, ...translation };
      const originalLang = d.lang || "en";
      const translated = selected.path !== d.path;
      return {
        ...selected,
        lang: translated ? locale : originalLang,
        originalLanguage: d.lang,
        translated,
        typeLabel: d.section === "adr" ? "ADR" : state.messages.types[d.type] || d.type,
        status: state.messages.statuses[d.status] || d.status,
        tags: (d.tags || []).map((tag) => state.messages.tags[tag] || tag),
      };
    });
    state.byId.clear();
    for (const d of state.docs) state.byId.set(d.id, d);
    route();
    preloadText();
  }

  // ---------- helpers ----------
  function esc(s) {
    return String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  }
  function readText(path) {
    if (state.texts.has(path)) return Promise.resolve(state.texts.get(path));
    if (!state.pendingTexts.has(path)) {
      const promise = fetchText(path).then((text) => {
        state.texts.set(path, text);
        return text;
      }).finally(() => state.pendingTexts.delete(path));
      state.pendingTexts.set(path, promise);
    }
    return state.pendingTexts.get(path);
  }
  async function fetchText(path) {
    const res = await fetch(path, { cache: "no-cache" });
    if (!res.ok) throw new Error(path + " (HTTP " + res.status + ")");
    return res.text();
  }
  function setBody(html) {
    const body = $("#doc-body");
    body.innerHTML = html;
    return body;
  }
  function showError(err) {
    setBody(`<div class="error"><b>${esc(state.messages?.documentError || "Twister docs")}</b><br>${esc(err.message || err)}</div>`);
  }

  // ---------- mermaid ----------
  // Diagrams use Mermaid's "base" theme fed from the page's CSS variables, so both themes share one palette.
  let mermaidSeq = 0;
  function mermaidVars() {
    const css = getComputedStyle(document.documentElement);
    const v = (name) => css.getPropertyValue(name).trim();
    const dark = isDark();
    const ink = v("--ink"), muted = v("--muted"), line = v("--line"), surface = v("--surface"), sunken = v("--sunken");
    const node = v("--b-white"), stroke = v("--b-stroke");
    return {
      darkMode: dark, background: surface, fontFamily: v("--font-body"), fontSize: "14px",
      primaryColor: node, primaryTextColor: ink, primaryBorderColor: stroke, mainBkg: node,
      secondaryColor: v("--b-blue"), tertiaryColor: sunken, lineColor: muted, textColor: ink,
      nodeBorder: stroke, nodeTextColor: ink, titleColor: ink,
      clusterBkg: sunken, clusterBorder: line, edgeLabelBackground: surface,
      actorBkg: node, actorBorder: stroke, actorTextColor: ink, actorLineColor: stroke,
      signalColor: muted, signalTextColor: ink, sequenceNumberColor: surface,
      labelBoxBkgColor: sunken, labelBoxBorderColor: stroke, labelTextColor: ink, loopTextColor: ink,
      noteBkgColor: v("--b-yellow"), noteBorderColor: stroke, noteTextColor: ink,
      activationBkgColor: sunken, activationBorderColor: stroke,
      stateLabelColor: ink, stateBorder: stroke, transitionColor: muted, transitionLabelColor: ink,
      labelBackgroundColor: surface, compositeBackground: sunken, altBackground: sunken, specialStateColor: muted,
    };
  }
  function initMermaid() {
    if (!window.mermaid) return;
    window.mermaid.initialize({
      startOnLoad: false,
      securityLevel: "strict",
      theme: "base",
      themeVariables: mermaidVars(),
      flowchart: { htmlLabels: true, curve: "basis" },
      sequence: { mirrorActors: false, showSequenceNumbers: true },
    });
  }
  // Diagram sources pick colours for the light theme (classDef / style). In the dark theme they are swapped
  // for their dark pairs; the fills mirror the whiteboard palette in style.css.
  const DARK_PAIRS = {
    "#ffffff": "#23272e", "#f4f5f7": "#20242a", "#eef0f3": "#20242a",
    "#d4e4fb": "#1f3150", "#d5f0de": "#1f3a2a", "#fdf0b4": "#4a4220", "#fbd9c4": "#4d3324",
    "#f9d4e2": "#4a2734", "#e5dbfb": "#33285a", "#dcefee": "#17302f",
    "#5c6470": "#9aa2ad", "#9aa3ad": "#4a515c", "#b9c0ca": "#4a515c", "#3a6fc4": "#5b8fe0",
    "#136b6e": "#3aa5a4", "#16191d": "#e6e8eb",
  };
  function adaptColors(code) {
    if (!isDark()) return code;
    return code.replace(/\b(fill|stroke|color)(\s*:\s*)(#[0-9a-fA-F]{6})\b/g,
      (m, prop, sep, hex) => prop + sep + (DARK_PAIRS[hex.toLowerCase()] || hex));
  }
  async function renderMermaid(code, target) {
    initMermaid();
    const id = "mmd-" + (++mermaidSeq);
    const { svg } = await window.mermaid.render(id, adaptColors(code));
    target.innerHTML = svg;
  }

  // ---------- top bar ----------
  // Each manifest section is a tab; a tab with several documents opens a dropdown menu.
  let openMenu = null;
  function sectionTitle(id) {
    const s = state.manifest.sections.find((x) => x.id === id);
    return state.messages.sections[id] || s?.title || id;
  }
  function docLink(d, withSection) {
    const active = state.current && state.current.id === d.id ? " active" : "";
    const lang = d.lang !== state.locale ? d.lang.toUpperCase() : "";
    const meta = [withSection ? sectionTitle(d.section) : d.typeLabel, d.status, d.date, lang].filter(Boolean).join(" · ");
    return `<a class="doc-link${active}" href="#${esc(d.id)}"><span class="t">${esc(d.title)}</span><span class="m">${esc(meta)}</span></a>`;
  }
  function renderNav() {
    openMenu = null;
    const parts = [];
    for (const section of state.manifest.sections) {
      const docs = state.docs.filter((d) => d.section === section.id);
      if (!docs.length) continue;
      const title = esc(sectionTitle(section.id));
      const active = state.current && state.current.section === section.id ? " active" : "";
      if (docs.length === 1) {
        parts.push(`<div class="sec"><a class="sec-btn${active}" href="#${esc(docs[0].id)}">${title}</a></div>`);
        continue;
      }
      parts.push(`<div class="sec">
        <button type="button" class="sec-btn${active}" aria-haspopup="true" aria-expanded="false">${title}<span class="count">${docs.length}</span><span class="caret" aria-hidden="true">▾</span></button>
        <div class="menu" hidden>${docs.map((d) => docLink(d)).join("")}</div>
      </div>`);
    }
    $("#sections").innerHTML = parts.join("");
  }
  function closeSectionMenu() {
    if (!openMenu) return;
    openMenu.menu.hidden = true;
    openMenu.btn.setAttribute("aria-expanded", "false");
    openMenu = null;
  }
  function closeSearch() { $("#search-results").hidden = true; }
  function closeMenus() { closeSectionMenu(); closeSearch(); }
  function toggleSectionMenu(btn) {
    const wasOpen = openMenu && openMenu.btn === btn;
    closeMenus();
    if (wasOpen) return;
    const menu = btn.nextElementSibling;
    menu.hidden = false;
    btn.setAttribute("aria-expanded", "true");
    openMenu = { btn, menu };
    // Keep the menu inside the window when the tab is near the right edge.
    menu.style.left = "";
    menu.style.right = "";
    if (getComputedStyle(btn.parentElement).position === "relative" && menu.getBoundingClientRect().right > window.innerWidth - 8) {
      menu.style.left = "auto";
      menu.style.right = "0";
    }
  }
  function renderSearch(value) {
    const q = (value || "").trim().toLowerCase();
    const box = $("#search-results");
    if (!q) { box.hidden = true; return; }
    closeSectionMenu();
    const docs = state.docs.filter((d) => matches(d, q));
    const empty = state.messages.noResults.replace("{query}", () => q);
    box.innerHTML = docs.map((d) => docLink(d, true)).join("") || `<div class="empty">${esc(empty)}</div>`;
    box.hidden = false;
  }
  function setupTopbar() {
    const sections = $("#sections");
    const search = $("#search");
    sections.addEventListener("click", (ev) => {
      const btn = ev.target.closest("button.sec-btn");
      if (btn) toggleSectionMenu(btn);
      else if (ev.target.closest("a")) closeMenus();
    });
    // Menubar behaviour: while one menu is open, hovering another tab switches to it.
    sections.addEventListener("mouseover", (ev) => {
      const btn = ev.target.closest("button.sec-btn");
      if (openMenu && btn && btn !== openMenu.btn) toggleSectionMenu(btn);
    });
    search.addEventListener("input", (e) => renderSearch(e.target.value));
    search.addEventListener("focus", (e) => renderSearch(e.target.value));
    search.addEventListener("keydown", (e) => {
      if (e.key !== "Enter") return;
      const first = $("#search-results a.doc-link");
      if (!first) return;
      location.hash = first.getAttribute("href");
      closeMenus();
      search.blur();
    });
    $("#search-results").addEventListener("click", (ev) => { if (ev.target.closest("a")) closeMenus(); });
    document.addEventListener("click", (ev) => { if (!ev.target.closest(".sec, .search")) closeMenus(); });
    document.addEventListener("keydown", (ev) => {
      if (ev.key === "Escape") { closeMenus(); return; }
      const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement?.tagName);
      if (ev.key === "/" && !typing) { ev.preventDefault(); search.focus(); search.select(); }
    });
    // Clicks inside an HTML artifact iframe do not reach this document; focus leaving the window closes menus.
    window.addEventListener("blur", closeMenus);
  }
  function matches(d, q) {
    if (!q) return true;
    const hay = [d.title, d.description, d.tags.join(" "), state.texts.get(d.path) || ""].join(" ").toLowerCase();
    return q.split(/\s+/).every((w) => hay.includes(w));
  }
  // ---------- document header ----------
  function renderHead(d) {
    $("#doc-head").hidden = false;
    $("#doc-title").textContent = d.title;
    const chips = [];
    chips.push(`<span class="chip">${esc(d.typeLabel)}</span>`);
    if (d.date) chips.push(`<span class="chip">${esc(d.date)}</span>`);
    if (d.status) chips.push(`<span class="chip">${esc(d.status)}</span>`);
    if (d.originalLanguage || d.lang !== state.locale) {
      const messages = state.messages;
      const template = d.originalLanguage
        ? (d.translated ? messages.translatedFrom : messages.originalLanguage)
        : messages.availableLanguage;
      const label = template.replace("{lang}", (d.originalLanguage || d.lang).toUpperCase());
      chips.push(`<span class="chip lang">${esc(label)}</span>`);
    }
    for (const t of d.tags || []) chips.push(`<span class="chip">#${esc(t)}</span>`);
    $("#doc-meta").innerHTML = chips.join("");
    const actions = [];
    if (d.source) actions.push(`<a class="btn" href="${esc(d.source)}" target="_blank" rel="noopener">${esc(state.messages.liveOriginal)}</a>`);
    actions.push(`<a class="btn" href="${esc(d.path)}" target="_blank" rel="noopener">${esc(state.messages.openFile)}</a>`);
    $("#doc-actions").innerHTML = actions.join("");
  }

  // ---------- renderers ----------
  function slug(heading) {
    return heading.trim().toLowerCase().replace(/[^\p{L}\p{N}_ -]/gu, "").replace(/\s/g, "-");
  }
  function docHash(id, heading) {
    return "#" + id + (heading ? "/" + encodeURIComponent(heading) : "");
  }
  function decode(value) {
    try { return decodeURIComponent(value); }
    catch (_) { return value; }
  }
  function prepareMarkdown(article, d) {
    const ids = new Set(Array.from(article.querySelectorAll("[id]"), (element) => element.id));
    for (const heading of article.querySelectorAll("h1, h2, h3, h4, h5, h6")) {
      if (heading.id) continue;
      const base = slug(heading.textContent);
      let id = base;
      for (let index = 1; ids.has(id); index++) id = base + "-" + index;
      heading.id = id;
      ids.add(id);
    }
    const sourceUrl = new URL(d.path, docsRoot);
    for (const link of article.querySelectorAll("a[href]")) {
      const href = link.getAttribute("href");
      if (href.startsWith("#")) {
        link.setAttribute("href", docHash(d.id, decode(href.slice(1))));
        continue;
      }
      if (/^(https?:|mailto:)/i.test(href)) { link.target = "_blank"; link.rel = "noopener"; continue; }
      const url = new URL(href, sourceUrl);
      const target = !url.search && state.byPath.get(url.origin + url.pathname);
      link.setAttribute("href", target ? docHash(target, decode(url.hash.slice(1))) : url.href);
    }
    for (const image of article.querySelectorAll("img[src]")) {
      image.src = new URL(image.getAttribute("src"), sourceUrl).href;
    }
  }
  async function renderMarkdown(d, text) {
    const html = window.marked.parse(text, { gfm: true });
    const article = setBody(`<article class="md" lang="${d.lang}">${html}</article>`).firstElementChild;
    prepareMarkdown(article, d);
    // mermaid code blocks
    const blocks = article.querySelectorAll("pre > code.language-mermaid");
    const diagramError = state.messages.diagramError;
    for (const code of blocks) {
      const holder = document.createElement("div");
      holder.className = "mermaid";
      code.parentElement.replaceWith(holder);
      try { await renderMermaid(code.textContent, holder); }
      catch (e) { holder.innerHTML = `<div class="error">${esc(diagramError)} ${esc(e.message || e)}</div>`; }
    }
  }

  async function renderHtml(d) {
    setBody(`<iframe class="frame" title="${esc(d.title)}" src="${esc(d.path)}"
      sandbox="allow-scripts allow-popups allow-popups-to-escape-sandbox"></iframe>`);
  }

  async function renderMermaidDoc(d, code) {
    const messages = state.messages;
    const body = setBody(`<div class="diagram-wrap">
      <div class="diagram-tools">
        <button class="btn" data-z="out" type="button" aria-label="${esc(messages.zoomOut)}">−</button>
        <button class="btn" data-z="in" type="button" aria-label="${esc(messages.zoomIn)}">+</button>
        <button class="btn" data-z="fit" type="button" aria-label="${esc(messages.resetZoom)}">100%</button>
        <button class="btn" data-z="src" type="button">${esc(messages.diagramSource)}</button>
        <span class="hint">${esc(d.description || "")}</span>
      </div>
      <div class="diagram" lang="${d.lang}"></div>
      <div class="diagram-src"><pre><code>${esc(code)}</code></pre></div>
    </div>`);
    const tools = body.querySelector(".diagram-tools");
    const source = body.querySelector(".diagram-src");
    const holder = body.querySelector(".diagram");
    try { await renderMermaid(code, holder); }
    catch (e) { holder.innerHTML = `<div class="error">${esc(messages.diagramError)} ${esc(e.message || e)}</div>`; return; }
    let zoom = 1;
    const svg = holder.querySelector("svg");
    const apply = () => { if (svg) { svg.style.transform = `scale(${zoom})`; svg.style.maxWidth = zoom === 1 ? "100%" : "none"; } };
    tools.addEventListener("click", (ev) => {
      const z = ev.target.getAttribute("data-z");
      if (z === "in") zoom = Math.min(4, zoom * 1.25);
      if (z === "out") zoom = Math.max(0.3, zoom / 1.25);
      if (z === "fit") zoom = 1;
      if (z === "src") source.classList.toggle("open");
      apply();
    });
  }

  function renderBoard(d, text) {
    const data = JSON.parse(text);
    const body = setBody("");
    window.TwBoard.render(body, data, state.messages.board, d.lang);
  }

  const RENDERERS = { md: renderMarkdown, html: renderHtml, mermaid: renderMermaidDoc, board: renderBoard };

  // ---------- navigation ----------
  async function show(id, opts) {
    const d = state.byId.get(id) || state.byId.get(state.manifest.home);
    if (!d) return;
    const revision = ++state.revision;
    state.current = d;
    document.title = `${d.title} · ${state.messages.siteTitle}`;
    renderHead(d);
    renderNav();
    closeSearch();
    const body = $("#doc-body");
    const scrollTop = opts?.keepScroll ? body.scrollTop : 0;
    if (!opts?.keepScroll) setBody("");
    try {
      const text = d.type === "html" ? null : await readText(d.path);
      if (revision !== state.revision) return;
      await RENDERERS[d.type](d, text);
      if (revision !== state.revision) return;
      body.scrollTop = scrollTop;
      if (opts?.heading) document.getElementById(opts.heading)?.scrollIntoView();
    } catch (e) {
      if (revision === state.revision) showError(e);
    }
  }

  function route() {
    const [id, heading = ""] = location.hash.slice(1).split("/", 2);
    show(decode(id) || state.manifest.home, { heading: decode(heading) });
  }

  function preloadText() {
    const paths = state.docs.filter((d) => d.type === "md" || d.type === "mermaid").map((d) => d.path);
    Promise.allSettled(paths.map(readText)).then(() => {
      if (!$("#search-results").hidden) renderSearch($("#search").value);
    });
  }
  async function boot() {
    try {
      const [manifest, en, ru] = await Promise.all([
        fetchText("manifest.json"), fetchText("i18n/messages.en.json"), fetchText("i18n/messages.ru.json"),
      ].map((promise) => promise.then(JSON.parse)));
      state.manifest = manifest;
      state.bundles = { en, ru };
    } catch (e) {
      showError(e);
      return;
    }
    for (const d of state.manifest.docs) {
      const paths = [d.path, ...Object.values(state.bundles).map((bundle) => bundle.documents?.[d.id]?.path)];
      for (const path of paths.filter(Boolean)) state.byPath.set(new URL(path, docsRoot).href, d.id);
    }
    setupTopbar();
    $("#language").addEventListener("change", (event) => applyLocale(event.target.value, true));
    window.addEventListener("hashchange", route);
    applyLocale(preferredLocale());
  }

  boot();
})();
