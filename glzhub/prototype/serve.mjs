import { createServer } from "node:http";
import { createReadStream } from "node:fs";
import { readFile, stat } from "node:fs/promises";
import ts from "typescript";

const port = Number(process.env.GLZ_PROTOTYPE_PORT || 8788);
const files = new Map([
  ["/", ["index.html", "text/html; charset=utf-8"]],
  ["/prototype.js", ["prototype.js", "text/javascript; charset=utf-8"]],
  ["/styles.css", ["styles.css", "text/css; charset=utf-8"]],
  ["/logo.png", ["../public/assets/glztv_logo_emblem.png", "image/png"]],
  ["/sample.mp4", ["../public/assets/glztv-ambient-wallpaper.mp4", "video/mp4"]]
]);
const engine = ts.transpileModule(await readFile(new URL("../src/channel-numbering.ts", import.meta.url), "utf8"), {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 }
}).outputText;

createServer(async (request, response) => {
  if (request.method !== "GET") return response.writeHead(405).end();
  const path = new URL(request.url, "http://127.0.0.1").pathname;
  response.setHeader("Cache-Control", "no-store");
  if (path === "/channel-numbering.js") {
    return response.writeHead(200, { "Content-Type": "text/javascript; charset=utf-8" }).end(engine);
  }
  const file = files.get(path);
  if (!file) return response.writeHead(404).end();
  const url = new URL(file[0], import.meta.url);
  const { size } = await stat(url);
  const headers = { "Content-Type": file[1], "Content-Length": size };
  const range = path === "/sample.mp4" && request.headers.range?.match(/^bytes=(\d+)-(\d*)$/);
  if (range) {
    const start = Number(range[1]);
    const end = Math.min(range[2] ? Number(range[2]) : size - 1, size - 1);
    if (start > end) return response.writeHead(416, { "Content-Range": `bytes */${size}` }).end();
    response.writeHead(206, { ...headers, "Content-Range": `bytes ${start}-${end}/${size}`, "Content-Length": end - start + 1 });
    createReadStream(url, { start, end }).pipe(response);
  } else {
    response.writeHead(200, headers);
    createReadStream(url).pipe(response);
  }
}).listen(port, "127.0.0.1", () => console.log(`GLZ Hub prototype at http://127.0.0.1:${port}`));
