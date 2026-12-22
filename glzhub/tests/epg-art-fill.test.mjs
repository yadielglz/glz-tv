import { test } from "node:test";
import assert from "node:assert/strict";
import { compactProgrammeXml, fillMissingArt } from "../../scripts/build-master-epg.mjs";

const show = (channel, title, { icon = "", flags = "" } = {}) => compactProgrammeXml(
  `<programme start="20261222000000 +0000" stop="20261222010000 +0000" channel="${channel}"><title>${title}</title>${icon ? `<icon src="${icon}"/>` : ""}${flags}</programme>`,
  channel
);

test("a show without art takes the picture another channel has for the same title", () => {
  const { blocks, filled } = fillMissingArt([
    show("a", "Friends", { icon: "https://img/f.jpg?a=1&amp;b=2" }),
    show("b", "FRIENDS", { flags: "<new/><live/>" }),
    show("c", "Cold Case")
  ]);
  assert.equal(filled, 1);
  assert.ok(blocks[1].endsWith('<icon src="https://img/f.jpg?a=1&amp;b=2"/><new/><live/></programme>'), blocks[1]);
  assert.ok(!blocks[2].includes("<icon"), "no art anywhere: left alone");
});

test("the most used picture wins, and a show's own picture is kept", () => {
  const { blocks } = fillMissingArt([
    show("a", "Frasier", { icon: "https://img/rare.jpg" }),
    show("b", "Frasier", { icon: "https://img/usual.jpg" }),
    show("c", "Frasier", { icon: "https://img/usual.jpg" }),
    show("d", "Frasier")
  ]);
  assert.ok(blocks[0].includes("rare.jpg"));
  assert.ok(blocks[3].includes("usual.jpg"));
});

test("titles that unrelated broadcasts share are not filled in", () => {
  for (const title of ["News", "Local News", "News at 11", "Movie", "Paid Programming", "Noticias", "NBA Basketball", "Channel No Longer Available"]) {
    const { filled } = fillMissingArt([show("a", title, { icon: "https://img/x.jpg" }), show("b", title)]);
    assert.equal(filled, 0, title);
  }
});
