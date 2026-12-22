import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { APP_FONTS, APP_LOOKS, appFontById, applyAppFont, applyAppLook } from "../public/tv/tv.js";

function fakeDoc() {
  const props = {};
  const links = [];
  return {
    props, links,
    documentElement: { style: { setProperty: (k, v) => { props[k] = v; } } },
    getElementById: (id) => links.find((el) => el.id === id) || null,
    createElement: () => ({}),
    head: { appendChild: (el) => links.push(el) }
  };
}

test("five fonts, Red Hat Display is the default and the fallback", () => {
  assert.deepEqual(APP_FONTS.map((f) => f.id).sort(), ["archivo", "barlow", "redhat", "robotoflex", "saira"]);
  assert.equal(appFontById("nope").id, "redhat");
  assert.equal(appFontById(undefined).id, "redhat");
});

test("Barlow is still there for whoever picked it", () => {
  const doc = fakeDoc();
  applyAppFont("barlow", doc);
  assert.match(doc.props["--font-display"], /^"Barlow Condensed"/);
  assert.match(doc.props["--font-sans"], /^"Inter"/);
  assert.equal(doc.props["--font-display-stretch"], "normal");
});

test("Archivo uses its width axis for the condensed role and loads once", () => {
  const doc = fakeDoc();
  applyAppFont("archivo", doc);
  applyAppFont("archivo", doc);
  assert.match(doc.props["--font-display"], /^"Archivo"/);
  assert.equal(doc.props["--font-display-stretch"], "75%");
  assert.equal(doc.links.length, 1);
  assert.match(doc.links[0].href, /fonts\.googleapis\.com\/css2\?family=Archivo:wdth,wght@75\.\.100/);
});

test("themes: Caribe is the default, Night is the other, and both set every color", () => {
  const attrs = {};
  const doc = { documentElement: { setAttribute: (k, v) => { attrs[k] = v; } } };
  assert.deepEqual(APP_LOOKS.map((l) => l.id), ["caribe", "night"]);
  assert.equal(applyAppLook("night", doc).id, "night");
  assert.equal(attrs["data-look"], "night");
  assert.equal(applyAppLook("nope", doc).id, "caribe");

  const css = readFileSync(new URL("../public/tv/tv.css", import.meta.url), "utf8");
  const night = css.slice(css.indexOf(':root[data-look="night"]'));
  const block = night.slice(0, night.indexOf("}"));
  for (const name of ["--bg-obsidian", "--bg-deep", "--bg-surface", "--bg-surface-hover", "--bar", "--divider", "--live-red", "--text-primary", "--text-secondary", "--text-muted"]) {
    assert.ok(block.includes(`${name}:`), `Night should set ${name}`);
  }
});
