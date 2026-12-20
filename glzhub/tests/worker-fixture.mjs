import { readFileSync } from 'node:fs';
import ts from 'typescript';

const transpile = (s) => ts.transpileModule(s, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const uri = (s) => 'data:text/javascript;base64,' + Buffer.from(s).toString('base64');
const youtubeUri = uri(transpile(readFileSync(new URL('../src/youtube.ts', import.meta.url), 'utf8')));
const syncUri = uri(transpile(readFileSync(new URL('../src/subscriber-sync.ts', import.meta.url), 'utf8')));
const guideUri = uri(transpile(readFileSync(new URL('../src/roku-guide.ts', import.meta.url), 'utf8')));
const numberingUri = uri(transpile(readFileSync(new URL('../src/channel-numbering.ts', import.meta.url), 'utf8')));
const webTvUri = uri(transpile(readFileSync(new URL('../src/web-tv.ts', import.meta.url), 'utf8')).replace('"./youtube"', JSON.stringify(youtubeUri)).replace('"./subscriber-sync"', JSON.stringify(syncUri)));
const capacityUri = uri(transpile(readFileSync(new URL('../src/stream-capacity.ts', import.meta.url), 'utf8')));
const leasesUri = uri(transpile(readFileSync(new URL('../src/stream-leases.ts', import.meta.url), 'utf8'))
  .replace('"./web-tv"', JSON.stringify(webTvUri))
  .replace('"./stream-capacity"', JSON.stringify(capacityUri)));
const workerSource = transpile(readFileSync(new URL('../src/index.ts', import.meta.url), 'utf8')).replace('"./youtube"', JSON.stringify(youtubeUri))
  .replace('"./roku-guide"', JSON.stringify(guideUri))
  .replace('"./channel-numbering"', JSON.stringify(numberingUri))
  .replace('"./subscriber-sync"', JSON.stringify(syncUri))
  .replace('"./web-tv"', JSON.stringify(webTvUri))
  .replace('"./stream-capacity"', JSON.stringify(capacityUri))
  .replace('"./stream-leases"', JSON.stringify(leasesUri));
export const workerModule = await import(uri(workerSource));
