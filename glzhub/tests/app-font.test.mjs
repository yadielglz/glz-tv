import test from "node:test";
import assert from "node:assert/strict";
import { APP_FONTS, appFontById, applyAppFont } from "../public/tv/tv.js";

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

test("five fonts, Barlow first and the fallback", () => {
  assert.deepEqual(APP_FONTS.map((f) => f.id), ["barlow", "archivo", "saira", "robotoflex", "redhat"]);
  assert.equal(appFontById("nope").id, "barlow");
});

test("Barlow keeps today's look and loads nothing extra", () => {
  const doc = fakeDoc();
  applyAppFont("barlow", doc);
  assert.match(doc.props["--font-display"], /^"Barlow Condensed"/);
  assert.match(doc.props["--font-sans"], /^"Inter"/);
  assert.equal(doc.props["--font-display-stretch"], "normal");
  assert.equal(doc.links.length, 0);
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
