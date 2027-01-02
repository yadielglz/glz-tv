#!/usr/bin/env node
/**
 * GLZ TV Master EPG Pre-Compiler
 *
 * Downloads fresh multi-source XMLTV feeds (CableRebel, epgshare01 US2 / US_LOCALS1 /
 * US_SPORTS1 / MX1 / CA2 / UK1 / ES1, with vcicio fallback), trims to a compact
 * [now - 2h, now + 24h] window, runs multi-candidate programme-aware smart matching
 * against the Starlite Big Source M3U catalog, and emits a compact gzipped master
 * XMLTV file (~2–4 MB gz) that Cloudflare Workers and every device can parse in
 * milliseconds with zero 503 CPU timeouts.
 */

import { writeFileSync, mkdirSync } from "node:fs";
import { dirname } from "node:path";
import { gzipSync } from "node:zlib";

// Best data first: a channel is taken whole from the first source that has it. CableRebel is last because about a
// third of its channels carry several schedules on top of each other, and others are hours off (WFTV by 5).
export const MASTER_EPG_SOURCES = [
  { id: "us2", url: "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz", priority: 1 },
  { id: "us_sports1", url: "https://epgshare01.online/epgshare01/epg_ripper_US_SPORTS1.xml.gz", priority: 2 },
  { id: "us_locals1", url: "https://epgshare01.online/epgshare01/epg_ripper_US_LOCALS1.xml.gz", priority: 3 },
  { id: "mx1", url: "https://epgshare01.online/epgshare01/epg_ripper_MX1.xml.gz", priority: 4 },
  // Only for Ecuavisa as it airs in Ecuador; US2 has just Ecuavisa International.
  { id: "ec1", url: "https://epgshare01.online/epgshare01/epg_ripper_EC1.xml.gz", priority: 5, onlyKept: true },
  { id: "ca2", url: "https://epgshare01.online/epgshare01/epg_ripper_CA2.xml.gz", priority: 6 },
  { id: "es1", url: "https://epgshare01.online/epgshare01/epg_ripper_ES1.xml.gz", priority: 7 },
  { id: "uk1", url: "https://epgshare01.online/epgshare01/epg_ripper_UK1.xml.gz", priority: 8 },
  { id: "cablerebel", url: "https://storage.cablerebel.com/eee/files/utc.xml.gz", priority: 9 }
];

export const FALLBACK_US_SOURCE = {
  id: "vcicio",
  url: "https://vcicio.github.io/US-EPG/merged_epg.xml.gz",
  priority: 10
};

export const BIG_SOURCE_M3U_URL =
  process.env.GLZ_BIG_SOURCE_M3U_URL || "https://starlite.best/api/list/mygbb8/167848/m3u8/livetv";

const WINDOW_PAST_MS = 2 * 3600_000;
const WINDOW_FUTURE_MS = 24 * 3600_000;
const MAX_SOURCE_AGE_MS = 7 * 24 * 3600_000;

const EPG_FEED_NOISE_TOKENS = new Set([
  "hd", "fhd", "uhd", "sd", "4k", "hevc", "h265", "h264", "raw", "vip", "60fps",
  "east", "eastern", "west", "western", "pacific", "central", "mountain",
  "est", "pst", "cst", "mst", "et", "pt", "dt", "dt1", "dt2", "dt3", "dt4",
  "tv1", "tv2", "tv3", "us1", "us2", "us3", "uk1", "uk2", "ca1", "ca2",
  "x2", "x3", "x4", "hd2", "sd2", "fhd2",
  "feed", "feeds", "satellite", "cable", "television", "broadcasting",
  "national", "nat", "alt", "alternate", "backup", "overflow", "stream", "live",
  "1080p", "720p", "480p", "50fps", "30fps"
]);

const EPG_COUNTRY_TOKENS = new Set([
  "us", "usa", "uk", "gb", "ca", "can", "pr", "mx", "mex", "es", "au", "nz",
  "de", "fr", "it", "pt", "br", "ar", "cl", "co", "pe", "ve", "do", "latam"
]);

const EPG_FOREIGN_COUNTRY_CODES = new Set([
  "de", "fr", "it", "nl", "pl", "pt", "br", "tr", "ru", "se", "no", "dk", "fi",
  "at", "ch", "be", "gr", "cz", "hu", "ro", "bg", "hr", "rs", "sk", "si", "ua",
  "il", "ae", "sa", "eg", "jp", "kr", "cn", "in", "za", "au", "nz", "uk", "gb", "ie"
]);

const EPG_AMERICAS_SPANISH_CODES = new Set([
  "mx", "es", "ar", "cl", "co", "pe", "ve", "do", "gt", "hn", "sv", "ni", "cr", "pa", "ec", "bo", "py", "uy", "latam"
]);

const EPG_FOREIGN_LANGS = new Set([
  "de", "fr", "it", "nl", "pl", "pt", "tr", "ru", "sv", "no", "da", "fi",
  "el", "cs", "hu", "ro", "bg", "hr", "sr", "sk", "sl", "uk", "he", "ar", "ja", "ko", "zh"
]);

// Canonical alias map for major US / PR / Latino networks where upstream EPG IDs diverge from M3U names/tvg-ids
const NETWORK_CANONICAL_ALIASES = new Map([
  ["aande", "ae"],
  ["ae", "ae"],
  ["aetv", "ae"],
  ["amc", "amc"],
  ["amcpresents", "amc"],
  ["amcplus", "amc"],
  ["cbscbs", "wcbs"],
  ["cbsparent", "wcbs"],
  ["cbs", "wcbs"],
  ["nbcpacific", "knbc"],
  ["nbc", "wnbc"],
  ["abc", "wabc"],
  ["abcnational", "wabc"],
  ["fox", "wnyw"],
  ["cw", "wpix"],
  ["thecw", "wpix"],
  ["pbs", "wnet"],
  ["eentertainment", "e"],
  ["e", "e"],
  ["mgm", "mgmplus"],
  ["mgmplus", "mgmplus"],
  ["epix", "mgmplus"],
  ["epix2", "mgmplusmarquee"],
  ["mgmplusmarquee", "mgmplusmarquee"],
  ["epixhits", "mgmplushits"],
  ["mgmplushits", "mgmplushits"],
  ["epixdrivein", "mgmplusdrivein"],
  ["mgmplusdrivein", "mgmplusdrivein"],
  ["metvplus", "metvplus"],
  ["metv", "metv"],
  ["metvtoons", "metvtoons"],
  ["cspan", "cspan"],
  ["cspan2", "cspan2"],
  ["cspan3", "cspan3"],
  ["tlnovelas", "univisiontlnovelas"],
  ["univisiontlnovelas", "univisiontlnovelas"],
  ["wapa", "wapa"],
  ["wapatv", "wapa"],
  ["wapaamerica", "wapaamerica"],
  ["megatv", "megatv"],
  ["mega", "megatv"],
  ["telemundo", "telemundo"],
  ["univision", "univision"],
  ["unimas", "unimas"],
  ["galavision", "galavision"],
  ["foxweather", "foxweather"],
  ["foxnews", "foxnews"],
  ["foxbusiness", "foxbusiness"],
  ["foxsports1", "fs1"],
  ["fs1", "fs1"],
  ["foxsports2", "fs2"],
  ["fs2", "fs2"],
  ["cbsnews", "cbsnews"],
  ["cbssports", "cbssportsnetwork"],
  ["cbssportsnetwork", "cbssportsnetwork"],
  ["nbcsports", "nbcsports"],
  ["nflnetwork", "nflnetwork"],
  ["nflredzone", "nflredzone"],
  ["nbatv", "nbatv"],
  ["mlbnetwork", "mlbnetwork"],
  ["nhlnetwork", "nhlnetwork"],
  ["tennis", "tennischannel"],
  ["tennischannel", "tennischannel"],
  ["golf", "golfchannel"],
  ["golfchannel", "golfchannel"],
  ["history", "history"],
  ["historychannel", "history"],
  ["syfy", "syfy"],
  ["scifi", "syfy"],
  ["comedycentral", "comedycentral"],
  ["cartoonnetwork", "cartoonnetwork"],
  ["nick", "nickelodeon"],
  ["nickelodeon", "nickelodeon"],
  ["nickjr", "nickjr"],
  ["disney", "disneychannel"],
  ["disneychannel", "disneychannel"],
  ["disneyjr", "disneyjunior"],
  ["disneyjunior", "disneyjunior"],
  ["disneyxd", "disneyxd"],
  ["food", "foodnetwork"],
  ["foodnetwork", "foodnetwork"],
  ["travel", "travelchannel"],
  ["travelchannel", "travelchannel"],
  ["weather", "weatherchannel"],
  ["theweatherchannel", "weatherchannel"],
  ["weatherchannel", "weatherchannel"],
  ["weathernation", "weathernation"],
  ["investigationdiscovery", "investigationdiscovery"],
  ["id", "investigationdiscovery"],
  ["lifetimemovie", "lmn"],
  ["lifetimemovies", "lmn"],
  ["lifetimemovienetwork", "lmn"],
  ["lmn", "lmn"],
  ["lifetimerealwomen", "lifetimerealwomen"],
  ["hallmark", "hallmarkchannel"],
  ["hallmarkchannel", "hallmarkchannel"],
  ["hallmarkmystery", "hallmarkmystery"],
  ["hallmarkmoviesmysteries", "hallmarkmystery"],
  ["paramount", "paramountnetwork"],
  ["paramountnetwork", "paramountnetwork"],
  ["mtv", "mtv"],
  ["mtvmusic", "mtv"],
  ["mtvclassic", "mtvclassic"],
  ["mtv2", "mtv2"],
  ["mtv2music", "mtv2"],
  ["cmt", "cmt"],
  ["cmtmusic", "cmtmusic"],
  ["bet", "bet"],
  ["bether", "bether"],
  ["betgospel", "betgospel"],
  ["betjams", "betjams"],
  ["betsoul", "betsoul"],
  ["usanetwork", "usa"],
  ["usa", "usa"],
  ["tnt", "tnt"],
  ["tbs", "tbs"],
  ["fx", "fx"],
  ["fxx", "fxx"],
  ["fxm", "fxm"],
  ["fxmovie", "fxm"],
  ["hbo", "hbo"],
  ["hbo2", "hbo2"],
  ["hbosignature", "hbosignature"],
  ["hbofamily", "hbofamily"],
  ["hbocomedy", "hbocomedy"],
  ["hbozone", "hbozone"],
  ["hbolatino", "hbolatino"],
  ["showtime", "showtime"],
  ["paramountwithshowtime", "showtime"],
  ["cinemax", "cinemax"],
  ["moremax", "moremax"],
  ["actionmax", "actionmax"],
  ["cinemaxaction", "actionmax"],
  ["thrillermax", "thrillermax"],
  ["moviemax", "moviemax"],
  ["5starmax", "5starmax"],
  ["fivestarmax", "5starmax"],
  ["starz", "starz"],
  ["starzencore", "starzencore"],
  ["indieplex", "indieplex"],
  ["retroplex", "retroplex"],
  ["movieplex", "movieplex"],
  ["ion", "ion"],
  ["ionplus", "ionplus"],
  ["ionmystery", "ionmystery"],
  ["dabl", "dabl"],
  ["buzzr", "buzzr"],
  ["bounce", "bounce"],
  ["grit", "grit"],
  ["laff", "laff"],
  ["cozi", "cozitv"],
  ["cozitv", "cozitv"],
  ["antenna", "antennatv"],
  ["antennatv", "antennatv"],
  ["charge", "charge"],
  ["comet", "comet"],
  ["heroesicons", "heroesandicons"],
  ["heroesandicons", "heroesandicons"],
  ["starttv", "starttv"],
  ["storytelevision", "storytelevision"],
  ["catchycomedy", "catchycomedy"],
  ["decades", "catchycomedy"],
  ["fetv", "fetv"],
  ["familyentertainment", "fetv"],
  ["ctn", "ctn"],
  ["ctnchristian", "ctn"],
  ["christian", "ctn"],
  ["ewtn", "ewtn"],
  ["ewtneternalword", "ewtn"],
  ["eternalword", "ewtn"],
  ["insp", "insp"],
  ["up", "uptv"],
  ["uptv", "uptv"],
  ["greatamericanfamily", "greatamericanfamily"],
  ["gaf", "greatamericanfamily"],
  ["reelz", "reelz"],
  ["reelzchannel", "reelz"],
  ["ovation", "ovation"],
  ["sundance", "sundancetv"],
  ["sundancetv", "sundancetv"],
  ["ifc", "ifc"],
  ["tcm", "tcm"],
  ["turnerclassicmovies", "tcm"],
  ["fyi", "fyi"],
  ["vice", "vicetv"],
  ["vicetv", "vicetv"],
  ["trutv", "trutv"],
  ["pop", "pop"],
  ["poptv", "pop"],
  ["own", "own"],
  ["oprahwinfreynetwork", "own"],
  ["wetv", "wetv"],
  ["oxygen", "oxygen"],
  ["bravo", "bravo"],
  ["tlc", "tlc"],
  ["hgtv", "hgtv"],
  ["homeandgarden", "hgtv"],
  ["magnolia", "magnolianetwork"],
  ["magnolianetwork", "magnolianetwork"],
  ["diynetwork", "magnolianetwork"],
  ["discovery", "discovery"],
  ["discoverychannel", "discovery"],
  ["discoverylife", "discoverylife"],
  ["discoveryfamily", "discoveryfamily"],
  ["science", "sciencechannel"],
  ["sciencechannel", "sciencechannel"],
  ["animalplanet", "animalplanet"],
  ["natgeo", "nationalgeographic"],
  ["nationalgeographic", "nationalgeographic"],
  ["natgeowild", "nationalgeographicwild"],
  ["nationalgeographicwild", "nationalgeographicwild"],
  ["smithsonian", "smithsonianchannel"],
  ["smithsonianchannel", "smithsonianchannel"],
  ["americanheroes", "americanheroeschannel"],
  ["americanheroeschannel", "americanheroeschannel"],
  ["ahc", "americanheroeschannel"],
  ["destinationamerica", "destinationamerica"],
  ["motortrend", "motortrend"],
  ["bbcamerica", "bbcamerica"],
  ["bbcworldnews", "bbcnews"],
  ["bbcnews", "bbcnews"],
  ["cnn", "cnn"],
  ["cnninternational", "cnninternational"],
  ["cnnenespanol", "cnnenespanol"],
  ["cnnespanol", "cnnenespanol"],
  ["cnnespaol", "cnnenespanol"],
  ["hln", "hln"],
  ["msnbc", "msnbc"],
  ["cnbc", "cnbc"],
  ["cnbcworld", "cnbcworld"],
  ["bloomberg", "bloomberg"],
  ["bloombergbusiness", "bloomberg"],
  ["baynews9", "baynews9"],
  ["spectrumbaynews9tampa", "baynews9"],
  ["newsmax", "newsmax"],
  ["newsnation", "newsnation"],
  ["cheddarnews", "cheddarnews"],
  ["cheddar", "cheddarnews"],
  ["courttv", "courttv"],
  ["lawcrime", "lawandcrime"],
  ["lawandcrime", "lawandcrime"],
  ["gsn", "gameshownetwork"],
  ["gameshownetwork", "gameshownetwork"],
  ["gameshowcentral", "gameshowcentral"],
  ["boomerang", "boomerang"],
  ["universalkids", "universalkids"],
  ["pbskids", "pbskids"],
  ["freeform", "freeform"],
  ["tvland", "tvland"],
  ["logo", "logotv"],
  ["logotv", "logotv"],
  ["fuse", "fuse"],
  ["axstv", "axstv"],
  ["axs", "axstv"],
  ["aspire", "aspiretv"],
  ["aspiretv", "aspiretv"],
  ["cleo", "cleotv"],
  ["cleotv", "cleotv"],
  ["tvone", "tvone"],
  ["revolt", "revolt"],
  ["espn", "espn"],
  ["espn2", "espn2"],
  ["espnu", "espnu"],
  ["espnews", "espnews"],
  ["espnnews", "espnews"],
  ["discoveryfamilia", "discoveryfamilia"],
  ["canaldiscoveryworldlatinoamerica", "discoveryworld"],
  ["discoveryfamiliaenespanol", "discoveryfamilia"],
  ["espndeportes", "espndeportes"],
  ["secnetwork", "secnetwork"],
  ["accnetwork", "accnetwork"],
  ["bigtennetwork", "bigtennetwork"],
  ["btn", "bigtennetwork"],
  ["yesnetwork", "yesnetwork"],
  ["nesn", "nesn"],
  ["sny", "sny"],
  ["snysportsnetnewyork", "sny"],
  ["sportsnetpittsburgh", "sportsnetpittsburgh"],
  ["attsportsnetpittsburgh", "sportsnetpittsburgh"],
  ["msg", "msg"],
  ["masn", "masn"],
  ["marqueesportsnetwork", "marqueesportsnetwork"],
  ["tudn", "tudn"],
  ["foxdeportes", "foxdeportes"],
  ["beinsports", "beinsports"],
  ["beinsports1", "beinsports"],
  ["beinsportsusa", "beinsports"],
  ["beinsportsespanol", "beinsportsespanol"],
  ["beinsportsenespanol", "beinsportsespanol"],
  ["beinsportenespanol", "beinsportsespanol"],
  ["goltv", "goltv"],
  ["outdoor", "outdoorchannel"],
  ["outdoorchannel", "outdoorchannel"],
  ["sportsman", "sportsmanchannel"],
  ["sportsmanchannel", "sportsmanchannel"],
  ["pursuit", "pursuitchannel"],
  ["mavtv", "mavtv"]
]);

// Names the Hub knows a channel by when its source spells it differently.
const EXTRA_NAMES = new Map([
  ["espnews", "ESPN News"],
  ["discoveryfamilia", "Discovery Familia"],
  ["discoveryworld", "Discovery World"],
  ["sny", "SNY"]
]);

// Kept from the locals file even when CableRebel doesn't list them (it comes and goes).
const ALWAYS_KEPT_STATIONS = new Set(["wapa", "wipr", "wkaq", "wlii"]);

const NON_CALLSIGN_TOKENS = new Set([
  "west", "with", "wild", "wise", "word", "work", "wide", "wind", "wine", "wing", "wire", "wish",
  "kids", "king", "kino", "kiss", "know", "kool", "kpop", "kwik", "news", "plus", "live", "free",
  "east", "gold", "star", "show", "home", "life", "love", "food", "auto", "film", "hits", "jazz",
  "rock", "soul", "club", "play", "game", "cine", "tele", "info", "arte", "mega", "real", "best",
  "good", "high", "main", "more", "next", "only", "open", "peak", "pure", "true", "zero", "zone",
  "world", "woman", "women", "watch", "water", "wheel", "white", "whole"
]);

const KNOWN_3_LETTER_CALLSIGNS = new Set([
  "wgn", "wor", "wpix", "kttv", "ktla", "kabc", "kcbs", "knbc", "wabc", "wcbs", "wnbc", "wnyw",
  "wttw", "wmaq", "wbbm", "wls", "wfld", "wtxf", "wpvi", "kyw", "wcau", "whdh", "wbz", "wcvb",
  "wfx", "wfxr", "wfxv", "wtae", "kdka", "wpxi", "wpgb", "kgo", "kpix", "kntv", "ktvu", "khou",
  "kprc", "ktrk", "kriv", "wfaa", "kxas", "ktvt", "kdfw", "wsb", "wxia", "wgcl", "waga", "wplg",
  "wfor", "wtvj", "wsvn", "wftv", "wkmg", "wesh", "wofl", "wfla", "wtvt", "wfts", "wtsp",
  "wapa", "wkaq", "wlii", "wipr", "wor", "ksl", "kiro", "komo", "king", "kcpq", "kGW", "koin",
  "katu", "kptv", "kmgh", "kcnc", "kusa", "kdvr", "knxv", "kpho", "kpnx", "ksaz", "ktnv", "klas",
  "ksnv", "kvvu", "wdiv", "wxyz", "wwj", "wjbk", "wjw", "wkyc", "wews", "woio", "wcco", "kstp",
  "kare", "kmsp", "wusa", "wrc", "wjla", "wttg", "wbal", "wjz", "wmar", "wbff", "wtvr", "wric",
  "wwbt", "wrlh", "wtkr", "wavy", "wvec", "wvbt"
]);

const CALLSIGN_RE = /\b([wk][a-z]{2,3})(?:[-.\s]?(dt|cd|ld|tv|lp|ca|d))?(?:[-.\s]?(\d{1,2})|\b)?/gi;
const CALLSIGN_SPINOFF_RE = /\b(america|nacional|internacional|international|latino|deportes|world|news|plus|extra|max|hd2|24\/7)\b/i;

function normalizeCountryCode(raw) {
  const c = String(raw || "").trim().toLowerCase();
  if (c === "usa") return "us";
  if (c === "gb") return "uk";
  if (c === "sv") return "se";
  if (c === "da") return "dk";
  if (c === "el") return "gr";
  if (c === "cs") return "cz";
  if (c === "sr") return "rs";
  if (c === "sl") return "si";
  if (c === "he") return "il";
  if (c === "ja") return "jp";
  if (c === "ko") return "kr";
  if (c === "zh") return "cn";
  return c;
}

export function extractEpgCountryCode(epgId, block = "") {
  const trimmed = String(epgId || "").trim();
  if (trimmed) {
    const tail = trimmed.match(/\.([a-z]{2}|usa|latam)(?:_?[a-z0-9]+)?$/i);
    if (tail) {
      const code = normalizeCountryCode(tail[1]);
      if (code === "us" || code === "pr" || code === "ca" || EPG_FOREIGN_COUNTRY_CODES.has(code) || EPG_AMERICAS_SPANISH_CODES.has(code)) {
        return code;
      }
    }
    const lead = trimmed.match(/^([a-z]{2}|usa|latam)\s*[:|\-]/i);
    if (lead) {
      const code = normalizeCountryCode(lead[1]);
      if (code === "us" || code === "pr" || code === "ca" || EPG_FOREIGN_COUNTRY_CODES.has(code) || EPG_AMERICAS_SPANISH_CODES.has(code)) {
        return code;
      }
    }
  }
  if (block) {
    const m = block.match(/<display-name[^>]*\blang=["']([a-z]{2})/i);
    if (m) {
      const lang = m[1].toLowerCase();
      if (EPG_FOREIGN_LANGS.has(lang)) return normalizeCountryCode(lang);
    }
  }
  return "";
}

export function extractBroadcastCallsigns(raw) {
  const text = String(raw || "").trim();
  if (!text) return [];
  const hasSpinoff = CALLSIGN_SPINOFF_RE.test(text);
  const found = new Set();
  CALLSIGN_RE.lastIndex = 0;
  let m;
  while ((m = CALLSIGN_RE.exec(text)) !== null) {
    const base = m[1].toLowerCase();
    const broadcastSuffix = m[2] || "";
    const sub = m[3] || "";
    if (NON_CALLSIGN_TOKENS.has(base)) continue;
    if (hasSpinoff && !broadcastSuffix && base !== "wapa") continue;
    if (base.length === 3 && !broadcastSuffix && !KNOWN_3_LETTER_CALLSIGNS.has(base)) continue;
    if (sub && sub !== "1") {
      found.add(`${base}${sub}`);
    } else {
      found.add(base);
      if (sub === "1") found.add(`${base}1`);
    }
  }
  return [...found];
}

export function canonicalShortEpgKeys(raw) {
  let text = String(raw || "").trim();
  if (!text) return { strict: "", relaxed: "", alias: "" };
  if (/[^\x00-\x7f]/.test(text)) {
    text = text.normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  }
  text = text
    .replace(/&amp;/gi, "&")
    .replace(/\+/g, " plus ")
    .replace(/^(?:ch\.?\s*)?\d+\s*[·.\-:|\s]\s*/i, "")
    .replace(/^(?:us|usa|uk|ca|pr|mx|es|latam)\s*[:|\-]\s*/i, "")
    .replace(/\.(?:us|usa|uk|ca|pr|mx|es|au|nz|de|fr|it|latam)(?:_?[a-z0-9]+)?$/i, "")
    .replace(/\b([a-z])\s*&\s*([a-z])\b/gi, "$1$2")
    .replace(/([a-z])([A-Z])/g, "$1 $2")
    .replace(/([A-Z]+)([A-Z][a-z])/g, "$1 $2");

  const rawTokens = text
    .toLowerCase()
    .split(/[^a-z0-9]+/)
    .filter(Boolean);
  if (!rawTokens.length) return { strict: "", relaxed: "", alias: "" };

  const kept = [];
  for (let i = 0; i < rawTokens.length; i++) {
    const tok = rawTokens[i];
    if (EPG_FEED_NOISE_TOKENS.has(tok)) continue;
    if (i > 0 && EPG_COUNTRY_TOKENS.has(tok)) continue;
    if (i === 0 && EPG_COUNTRY_TOKENS.has(tok) && rawTokens.length > 1 && tok !== "usa") continue;
    kept.push(tok);
  }
  const core = kept.length ? kept : rawTokens;
  const strict = core.join("");

  let relaxedTokens = [...core];
  while (relaxedTokens.length > 1 && /^(?:channel|network|tv)$/.test(relaxedTokens[relaxedTokens.length - 1])) {
    const candidate = relaxedTokens.slice(0, -1).join("");
    if (candidate.length >= 2) relaxedTokens = relaxedTokens.slice(0, -1);
    else break;
  }
  const relaxed = relaxedTokens.join("");
  const alias = NETWORK_CANONICAL_ALIASES.get(strict) || NETWORK_CANONICAL_ALIASES.get(relaxed) || "";
  return { strict, relaxed, alias };
}

export function fastExtractAttr(str, from, to, attrName) {
  const dq = `${attrName}="`;
  const sq = `${attrName}='`;
  let searchFrom = from;
  while (searchFrom < to) {
    let idx = str.indexOf(dq, searchFrom);
    let quote = '"';
    if (idx === -1 || idx >= to) {
      idx = str.indexOf(sq, searchFrom);
      quote = "'";
    }
    if (idx === -1 || idx >= to) return "";
    if (idx > from && str.charCodeAt(idx - 1) > 32) {
      searchFrom = idx + attrName.length + 2;
      continue;
    }
    const valStart = idx + attrName.length + 2;
    const valEnd = str.indexOf(quote, valStart);
    if (valEnd === -1 || valEnd > to) return "";
    return str.slice(valStart, valEnd).trim();
  }
  return "";
}

function fastExtractDisplayNames(block) {
  const out = [];
  let pos = 0;
  const len = block.length;
  while (pos < len) {
    const start = block.indexOf("<display-name", pos);
    if (start === -1) break;
    const openEnd = block.indexOf(">", start + 13);
    if (openEnd === -1) break;
    const close = block.indexOf("</display-name>", openEnd + 1);
    if (close === -1) break;
    const txt = block.slice(openEnd + 1, close).trim();
    if (txt) out.push(txt);
    pos = close + 15;
  }
  return out;
}

function parseXmltvStampMs(raw) {
  const m = String(raw || "").trim().match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?(?:\s*(Z|UTC|GMT|[+-]\d{2}(?::?\d{2})?))?/i);
  if (!m) return 0;
  const baseUtc = Date.UTC(+m[1], +m[2] - 1, +m[3], +m[4], +m[5], +(m[6] || 0));
  const tzRaw = (m[7] || "").trim().toUpperCase();
  if (!tzRaw || tzRaw === "Z" || tzRaw === "UTC" || tzRaw === "GMT") return baseUtc;
  const sign = tzRaw.startsWith("-") ? -1 : 1;
  const digits = tzRaw.slice(1).replace(":", "");
  const offHours = Number(digits.slice(0, 2)) || 0;
  const offMins = digits.length >= 4 ? (Number(digits.slice(2, 4)) || 0) : 0;
  return baseUtc - sign * (offHours * 60 + offMins) * 60_000;
}

/**
 * One channel's programme blocks with exact repeats removed, or none at all when what is left is several
 * schedules on top of each other: nobody can tell which one is right. The Hub has the same check
 * (`isStackedSchedule` in roku-guide.ts and app.js).
 */
export function cleanSchedule(blocks) {
  const seen = new Set();
  const kept = [];
  for (const block of blocks) {
    const limit = block.indexOf(">");
    const start = parseXmltvStampMs(fastExtractAttr(block, 0, limit, "start"));
    const stop = parseXmltvStampMs(fastExtractAttr(block, 0, limit, "stop"));
    const key = `${start}|${extractFirstTagText(block, "title")}`;
    if (seen.has(key)) continue;
    seen.add(key);
    kept.push({ block, start, stop });
  }
  kept.sort((a, b) => a.start - b.start);
  let end = 0;
  let overlaps = 0;
  for (const p of kept) {
    if (end - p.start > 5 * 60_000) overlaps++;
    end = Math.max(end, p.stop);
  }
  return overlaps > kept.length * 0.1 ? [] : kept.map((p) => p.block);
}

function formatXmltvUtc(ms) {
  const d = new Date(ms);
  const pad = (n) => String(n).padStart(2, "0");
  return `${d.getUTCFullYear()}${pad(d.getUTCMonth() + 1)}${pad(d.getUTCDate())}${pad(d.getUTCHours())}${pad(d.getUTCMinutes())}${pad(d.getUTCSeconds())} +0000`;
}

function escapeXml(str) {
  return String(str || "")
    .replace(/[\x00-\x08\x0B\x0C\x0E-\x1F]/g, "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function decodeXmlEntities(str) {
  return String(str || "").replace(/&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos);/g, (m, code) => {
    if (code === "amp") return "&";
    if (code === "lt") return "<";
    if (code === "gt") return ">";
    if (code === "quot") return '"';
    if (code === "apos") return "'";
    const num = code.startsWith("#x") || code.startsWith("#X")
      ? parseInt(code.slice(2), 16)
      : parseInt(code.slice(1), 10);
    if (!Number.isFinite(num) || num < 0x20 && num !== 0x09 && num !== 0x0A && num !== 0x0D) return "";
    if (num > 0x10FFFF || (num >= 0xD800 && num <= 0xDFFF)) return "";
    try { return String.fromCodePoint(num); } catch { return ""; }
  });
}

export function sanitizeXmlText(raw, maxLen = 0) {
  let plain = decodeXmlEntities(raw).replace(/[\x00-\x08\x0B\x0C\x0E-\x1F]/g, "").trim();
  if (!plain) return "";
  if (maxLen > 0 && plain.length > maxLen) {
    // Avoid splitting a UTF-16 surrogate pair when truncating
    let end = maxLen;
    const code = plain.charCodeAt(end - 1);
    if (code >= 0xD800 && code <= 0xDBFF) end--;
    plain = plain.slice(0, end).trimEnd();
  }
  return escapeXml(plain);
}

function extractFirstTagText(block, tagName) {
  const start = block.indexOf(`<${tagName}`);
  if (start === -1) return "";
  const openEnd = block.indexOf(">", start + tagName.length + 1);
  if (openEnd === -1 || block[openEnd - 1] === "/") return "";
  const close = block.indexOf(`</${tagName}>`, openEnd + 1);
  if (close === -1) return "";
  return block.slice(openEnd + 1, close).trim();
}

export function compactProgrammeXml(rawBlock, channelId) {
  const openEnd = rawBlock.indexOf(">");
  if (openEnd === -1) return "";
  const rawStart = fastExtractAttr(rawBlock, 0, openEnd, "start");
  const rawStop = fastExtractAttr(rawBlock, 0, openEnd, "stop");
  const startMs = parseXmltvStampMs(rawStart);
  const stopMs = parseXmltvStampMs(rawStop);
  if (!startMs || !stopMs || stopMs <= startMs) return "";
  const start = formatXmltvUtc(startMs);
  const stop = formatXmltvUtc(stopMs);
  const title = sanitizeXmlText(extractFirstTagText(rawBlock, "title"));
  if (!title) return "";
  const subTitle = sanitizeXmlText(extractFirstTagText(rawBlock, "sub-title"));
  const desc = sanitizeXmlText(extractFirstTagText(rawBlock, "desc"), 260);
  const category = sanitizeXmlText(extractFirstTagText(rawBlock, "category"));
  const iconIdx = rawBlock.indexOf("<icon");
  let iconSrc = "";
  if (iconIdx !== -1) {
    const iconEnd = rawBlock.indexOf(">", iconIdx + 5);
    if (iconEnd !== -1) {
      const candidate = decodeXmlEntities(fastExtractAttr(rawBlock, iconIdx + 5, iconEnd, "src")).trim();
      if (/^https?:\/\//i.test(candidate)) iconSrc = candidate;
    }
  }
  const isNew = rawBlock.includes("<new") || rawBlock.includes("<premiere");
  const isLive = rawBlock.includes("<live");

  let out = `<programme start="${start}" stop="${stop}" channel="${sanitizeXmlText(channelId)}"><title>${title}</title>`;
  if (subTitle) out += `<sub-title>${subTitle}</sub-title>`;
  if (desc) out += `<desc>${desc}</desc>`;
  if (category) out += `<category>${category}</category>`;
  if (iconSrc) out += `<icon src="${escapeXml(iconSrc)}"/>`;
  if (isNew) out += `<new/>`;
  if (isLive) out += `<live/>`;
  out += `</programme>`;
  return out;
}

// Titles many unrelated broadcasts share: art from one of them would be wrong on the others.
const GENERIC_TITLES = /^(?:(?:local |morning |evening |late |world )?news(?: at .*)?|movie|film|cine|pel[ií]cula|paid program(?:ming)?|infomercials?|programming|to be announced|tba|off air|sign off|no (?:data|information|program).*|live|sports?|music|weather|special|channel no longer available|.* (?:basketball|football|baseball|hockey|soccer)|programaci[oó]n.*|noticias|noticiero)$/i;

const artKey = (title) => title.toLowerCase().replace(/\s+/g, " ").trim();

/**
 * Gives programmes without a picture the one another channel has for the same title (the most used one
 * when there are several). Takes and returns blocks made by compactProgrammeXml.
 */
export function fillMissingArt(blocks) {
  const byTitle = new Map();
  const parts = blocks.map((block) => {
    const key = artKey(extractFirstTagText(block, "title"));
    const icon = /<icon src="([^"]+)"\/>/.exec(block)?.[1] || "";
    if (key && icon && !GENERIC_TITLES.test(key)) {
      if (!byTitle.has(key)) byTitle.set(key, new Map());
      const counts = byTitle.get(key);
      counts.set(icon, (counts.get(icon) || 0) + 1);
    }
    return { block, key, icon };
  });
  const best = new Map();
  for (const [key, counts] of byTitle) best.set(key, [...counts].reduce((a, b) => (b[1] > a[1] ? b : a))[0]);
  let filled = 0;
  const out = parts.map(({ block, key, icon }) => {
    const art = icon ? "" : best.get(key);
    if (!art) return block;
    filled++;
    // Same place compactProgrammeXml puts it: before the flags.
    const at = block.search(/(?:<new\/>)?(?:<live\/>)?<\/programme>$/);
    return `${block.slice(0, at)}<icon src="${art}"/>${block.slice(at)}`;
  });
  return { blocks: out, filled };
}

async function openDecompressedStream(url, nowMs) {
  const controller = new AbortController();
  let connectTimer = setTimeout(() => controller.abort(new Error("connect timeout")), 20000);
  const totalTimer = setTimeout(() => controller.abort(new Error("stream read timeout")), 90000);
  try {
    const res = await fetch(url, {
      headers: { "user-agent": "GLZ-Hub-MasterEPG/2.0", accept: "application/xml,text/xml,application/gzip,*/*" },
      signal: controller.signal
    });
    clearTimeout(connectTimer);
    connectTimer = null;
    if (!res.ok || !res.body) throw new Error(`HTTP ${res.status}`);
    const lastMod = res.headers.get("last-modified");
    if (lastMod) {
      const ts = Date.parse(lastMod);
      if (Number.isFinite(ts) && ts > 0 && nowMs - ts > MAX_SOURCE_AGE_MS) {
        try { await res.body.cancel(); } catch {}
        throw new Error(`stale (${lastMod})`);
      }
    }
    const reader = res.body.getReader();
    const first = await reader.read();
    if (first.done || !first.value) {
      reader.releaseLock();
      throw new Error("empty stream");
    }
    const firstChunk = first.value;
    const isGzip = firstChunk.length >= 2 && firstChunk[0] === 0x1f && firstChunk[1] === 0x8b;
    const byteStream = new ReadableStream({
      start(ctrl) { ctrl.enqueue(firstChunk); },
      async pull(ctrl) {
        const next = await reader.read();
        if (next.done) ctrl.close();
        else if (next.value) ctrl.enqueue(next.value);
      },
      cancel(reason) { return reader.cancel(reason); }
    });
    const plain = isGzip ? byteStream.pipeThrough(new DecompressionStream("gzip")) : byteStream;
    return {
      textStream: plain.pipeThrough(new TextDecoderStream("utf-8")),
      cleanup: () => {
        if (connectTimer) clearTimeout(connectTimer);
        clearTimeout(totalTimer);
      }
    };
  } catch (err) {
    if (connectTimer) clearTimeout(connectTimer);
    clearTimeout(totalTimer);
    throw err;
  }
}

async function parseStarliteCatalog(m3uUrl) {
  let text = "";
  let lastErr = null;
  for (let attempt = 1; attempt <= 3; attempt++) {
    try {
      const res = await fetch(m3uUrl, {
        headers: {
          "user-agent": "Mozilla/5.0 (compatible; GLZ-TV/1.51; +https://glzhub.glztech.com)",
          accept: "audio/x-mpegurl,text/plain,*/*"
        },
        signal: AbortSignal.timeout(45000)
      });
      if (!res.ok) throw new Error(`M3U HTTP ${res.status}`);
      text = await res.text();
      if (text.includes("#EXTINF")) break;
      throw new Error("M3U response had no #EXTINF lines");
    } catch (err) {
      lastErr = err;
      if (attempt < 3) {
        console.warn(`[EPG] Starlite M3U attempt ${attempt} failed (${err.message}); retrying in ${attempt * 2}s...`);
        await new Promise((r) => setTimeout(r, attempt * 2000));
      }
    }
  }
  if (!text.includes("#EXTINF")) {
    throw lastErr || new Error("Failed to load Big Source M3U");
  }
  const items = [];
  const seen = new Set();
  for (const line of text.split(/\r?\n/)) {
    if (!line.startsWith("#EXTINF")) continue;
    const tvgId = (line.match(/tvg-id="([^"]*)"/i) || [])[1]?.trim() || "";
    const group = (line.match(/group-title="([^"]*)"/i) || [])[1]?.trim() || "";
    const logo = (line.match(/tvg-logo="([^"]*)"/i) || [])[1]?.trim() || "";
    const title = line.split(",").slice(1).join(",").trim();
    if (!tvgId && !title) continue;
    // Focus master alias expansion on channels users actually watch (skip noisy PPV event placeholders without real EPG)
    if (/\(Events\)$/i.test(group)) continue;
    const dedupKey = (tvgId || title).toLowerCase();
    if (seen.has(dedupKey)) continue;
    seen.add(dedupKey);
    items.push({ id: dedupKey, tvgId, title, group, logo });
  }
  return items;
}

function buildTargetIndex(items) {
  const byExactId = new Map();
  const byStrict = new Map();
  const byRelaxed = new Map();
  const byAlias = new Map();
  const byCallsign = new Map();
  const byTitleStrict = new Map();

  const add = (map, key, t) => {
    if (!key || key.length < 2) return;
    let list = map.get(key);
    if (!list) { list = []; map.set(key, list); }
    if (!list.includes(t)) list.push(t);
  };

  const targets = items.map((item) => {
    const combined = `${item.tvgId} ${item.title} ${item.group}`;
    const explicitCountry = extractEpgCountryCode(item.tvgId) || extractEpgCountryCode(item.title);
    const prefersWest = /\b(west|western|pacific)\b/i.test(`${item.tvgId} ${item.title}`);
    const allowLatino = EPG_AMERICAS_SPANISH_CODES.has(explicitCountry) ||
      explicitCountry === "pr" ||
      /\b(latino|spanish|espanol|español|mexico|puerto\s*rico|deportes|univision|telemundo|unimas|galavision|caracol|rcn|azteca|televisa|pasiones|estrella|wapa|teleonce|mega\s*tv)\b/i.test(combined);
    const allowInternational = EPG_FOREIGN_COUNTRY_CODES.has(explicitCountry) ||
      /\b(uk|canada|spain|germany|france|italy|russia|turkey|greece|arabic|portuguese|brazil|romania|ex-yu|international|internacional|bbc|rai|tve|dw)\b/i.test(combined);
    const target = { ...item, explicitCountry, prefersWest, allowLatino, allowInternational };

    if (item.tvgId) {
      add(byExactId, item.tvgId.toLowerCase(), target);
      const k = canonicalShortEpgKeys(item.tvgId);
      add(byStrict, k.strict, target);
      add(byRelaxed, k.relaxed, target);
      if (k.alias) add(byAlias, k.alias, target);
      for (const cs of extractBroadcastCallsigns(item.tvgId)) add(byCallsign, cs, target);
    }
    if (item.title) {
      const tk = canonicalShortEpgKeys(item.title);
      add(byTitleStrict, tk.strict, target);
      add(byRelaxed, tk.relaxed, target);
      if (tk.alias) add(byAlias, tk.alias, target);
      for (const cs of extractBroadcastCallsigns(item.title)) add(byCallsign, cs, target);
    }
    return target;
  });

  return { targets, byExactId, byStrict, byRelaxed, byAlias, byCallsign, byTitleStrict };
}

function isCountryAllowed(epgCountry, target, tier) {
  if (tier >= 5 || !epgCountry) return true;
  if (target.explicitCountry) {
    if (epgCountry === target.explicitCountry) return true;
    if ((target.explicitCountry === "us" || target.explicitCountry === "pr") && (epgCountry === "us" || epgCountry === "pr")) return true;
    if (EPG_FOREIGN_COUNTRY_CODES.has(epgCountry)) return false;
    if (EPG_AMERICAS_SPANISH_CODES.has(epgCountry) && !target.allowLatino && !target.allowInternational) return false;
    return true;
  }
  if (EPG_FOREIGN_COUNTRY_CODES.has(epgCountry)) return target.allowInternational;
  if (EPG_AMERICAS_SPANISH_CODES.has(epgCountry)) return target.allowLatino || target.allowInternational;
  return true;
}

function scoreFeedPreference(epgId, displayNames, target, epgCountry) {
  const combined = `${epgId} ${displayNames.join(" ")}`.toLowerCase();
  let score = 0;
  if (target.explicitCountry && epgCountry === target.explicitCountry) score += 300;
  else if (epgCountry === "us" || epgCountry === "pr") score += 250;
  else if (EPG_FOREIGN_COUNTRY_CODES.has(epgCountry)) score -= 250;
  else if (EPG_AMERICAS_SPANISH_CODES.has(epgCountry) && !target.allowLatino) score -= 180;
  const isWest = /\b(west|western|pacific)\b/.test(combined);
  const isEast = /\b(east|eastern)\b/.test(combined);
  if (target.prefersWest) {
    if (isWest) score += 16;
    if (isEast) score -= 10;
  } else {
    if (isEast) score += 10;
    if (isWest) score -= 16;
  }
  if (/\b(alternate|alt|backup|overflow)\b/.test(combined)) score -= 12;
  if (/\b(hd|fhd)\b/.test(combined)) score += 4;
  return score;
}

/**
 * Streams a single upstream XMLTV URL, keeping:
 * 1. Top 5 candidate epgKeys per Starlite target (so empty-schedule stubs never steal matches!)
 * 2. Passthrough channels that `keepChannel` accepts
 *    so custom non-Starlite channels also live in the master EPG.
 */
async function streamProcessFeed(source, index, completedTargetIds, keepChannel, nowMs) {
  const { textStream, cleanup } = await openDecompressedStream(source.url, nowMs);
  const reader = textStream.getReader();

  const windowStart = nowMs - WINDOW_PAST_MS;
  const windowEnd = nowMs + WINDOW_FUTURE_MS;

  // Map<targetId, Map<epgKey, { tier, score, epgRawId, displayNames, progs: [] }>>
  const candidatesByTarget = new Map();
  // Map<epgKey, Set<targetId>>
  const epgKeyToTargets = new Map();
  // Optional passthrough for compact feeds (so non-Starlite custom playlists also match)
  const passthroughChannels = new Map(); // epgKey -> { id, displayNames, progs: [] }

  let buffer = "";

  const processChannelBlock = (block) => {
    const openEnd = block.indexOf(">");
    const epgRawId = fastExtractAttr(block, 0, openEnd === -1 ? block.length : openEnd, "id");
    const epgKey = epgRawId.toLowerCase();
    if (!epgKey) return;
    if (source.onlyKept && !keepChannel?.(epgRawId)) return;
    const displayNames = fastExtractDisplayNames(block);

    if (keepChannel?.(epgRawId) && !passthroughChannels.has(epgKey)) {
      passthroughChannels.set(epgKey, { id: epgRawId, displayNames, progs: [] });
    }

    const hits = new Map();
    const offer = (list, tier) => {
      if (!list) return;
      for (const t of list) {
        if (completedTargetIds.has(t.id)) continue;
        const prev = hits.get(t) ?? 0;
        if (tier > prev) hits.set(t, tier);
      }
    };

    offer(index.byExactId.get(epgKey), 5);
    const idKeys = canonicalShortEpgKeys(epgRawId);
    if (idKeys.strict) {
      offer(index.byStrict.get(idKeys.strict), 4);
      offer(index.byTitleStrict.get(idKeys.strict), 2);
    }
    if (idKeys.alias) {
      offer(index.byAlias.get(idKeys.alias), 4);
    }
    const callsigns = new Set(extractBroadcastCallsigns(epgRawId));
    for (const dn of displayNames) {
      for (const cs of extractBroadcastCallsigns(dn)) callsigns.add(cs);
    }
    for (const cs of callsigns) offer(index.byCallsign.get(cs), 3);

    if (idKeys.relaxed) {
      offer(index.byRelaxed.get(idKeys.relaxed), 2);
    }
    for (const dn of displayNames) {
      const dk = canonicalShortEpgKeys(dn);
      if (dk.strict) {
        offer(index.byStrict.get(dk.strict), 3);
        offer(index.byTitleStrict.get(dk.strict), 2);
      }
      if (dk.alias) offer(index.byAlias.get(dk.alias), 3);
      if (dk.relaxed) offer(index.byRelaxed.get(dk.relaxed), 1);
    }

    if (!hits.size) return;
    const epgCountry = extractEpgCountryCode(epgRawId, block);

    for (const [target, tier] of hits.entries()) {
      if (!isCountryAllowed(epgCountry, target, tier)) continue;
      const score = tier * 100 + scoreFeedPreference(epgRawId, displayNames, target, epgCountry);
      let candMap = candidatesByTarget.get(target.id);
      if (!candMap) {
        candMap = new Map();
        candidatesByTarget.set(target.id, candMap);
      }
      const prev = candMap.get(epgKey);
      if (prev && prev.score >= score) continue;

      // Keep top 5 candidates per target so an empty-schedule stub never drops a live feed!
      if (!prev && candMap.size >= 5) {
        let worstKey = null;
        let worstScore = Infinity;
        for (const [k, v] of candMap.entries()) {
          if (v.score < worstScore) { worstScore = v.score; worstKey = k; }
        }
        if (score <= worstScore) continue;
        candMap.delete(worstKey);
        epgKeyToTargets.get(worstKey)?.delete(target.id);
      }

      candMap.set(epgKey, { tier, score, epgRawId, displayNames, progs: [] });
      let set = epgKeyToTargets.get(epgKey);
      if (!set) { set = new Set(); epgKeyToTargets.set(epgKey, set); }
      set.add(target.id);
    }
  };

  const processProgrammeBlock = (block, epgKey) => {
    const targetsSet = epgKeyToTargets.get(epgKey);
    const passEntry = passthroughChannels.get(epgKey);
    if ((!targetsSet || !targetsSet.size) && !passEntry) return;

    const openEnd = block.indexOf(">");
    const limit = openEnd === -1 ? block.length : openEnd;
    const startMs = parseXmltvStampMs(fastExtractAttr(block, 0, limit, "start"));
    const stopMs = parseXmltvStampMs(fastExtractAttr(block, 0, limit, "stop"));
    if (stopMs > 0 && stopMs < windowStart) return;
    if (startMs > 0 && startMs > windowEnd) return;

    const trimmed = block.trim();
    if (passEntry) {
      const compact = compactProgrammeXml(trimmed, passEntry.id);
      if (compact) passEntry.progs.push(compact);
    }
    if (targetsSet) {
      for (const targetId of targetsSet) {
        const cand = candidatesByTarget.get(targetId)?.get(epgKey);
        if (cand) cand.progs.push(trimmed);
      }
    }
  };

  const drain = (isFinal) => {
    let pos = 0;
    const len = buffer.length;
    let nextCh = buffer.indexOf("<channel", 0);
    let nextPr = buffer.indexOf("<programme", 0);
    while (pos < len) {
      if (nextCh !== -1 && nextCh < pos) nextCh = buffer.indexOf("<channel", pos);
      if (nextPr !== -1 && nextPr < pos) nextPr = buffer.indexOf("<programme", pos);
      let startIdx = -1;
      let kind = null;
      if (nextCh !== -1 && (nextPr === -1 || nextCh < nextPr)) {
        startIdx = nextCh; kind = "channel";
      } else if (nextPr !== -1) {
        startIdx = nextPr; kind = "programme";
      }
      if (startIdx === -1) {
        pos = isFinal ? len : Math.max(pos, len - 32);
        break;
      }
      pos = startIdx;
      if (kind === "channel") {
        const tagEnd = buffer.indexOf(">", pos);
        if (tagEnd === -1) break;
        if (buffer[tagEnd - 1] === "/") {
          processChannelBlock(buffer.slice(pos, tagEnd + 1));
          pos = tagEnd + 1;
          continue;
        }
        const closeIdx = buffer.indexOf("</channel>", tagEnd);
        if (closeIdx === -1) break;
        processChannelBlock(buffer.slice(pos, closeIdx + 10));
        pos = closeIdx + 10;
      } else {
        const tagEnd = buffer.indexOf(">", pos);
        if (tagEnd === -1) break;
        const closeIdx = buffer.indexOf("</programme>", tagEnd);
        if (closeIdx === -1) break;
        const rawCh = fastExtractAttr(buffer, pos + 10, tagEnd, "channel");
        if (rawCh) {
          const k = rawCh.toLowerCase();
          if (epgKeyToTargets.has(k) || passthroughChannels.has(k)) {
            processProgrammeBlock(buffer.slice(pos, closeIdx + 12), k);
          }
        }
        pos = closeIdx + 12;
      }
    }
    if (pos > 0) buffer = pos >= len ? "" : buffer.slice(pos);
  };

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        buffer += value;
        drain(false);
      }
    }
    drain(true);
  } finally {
    cleanup();
    try { reader.releaseLock(); } catch {}
  }

  let stacked = 0;
  const clean = (entry) => {
    const had = entry.progs.length;
    entry.progs = cleanSchedule(entry.progs);
    if (had && !entry.progs.length) stacked++;
  };
  for (const entry of passthroughChannels.values()) clean(entry);
  for (const candMap of candidatesByTarget.values()) for (const cand of candMap.values()) clean(cand);
  if (stacked) console.log(`[EPG] ${source.id}: ignored ${stacked} schedules with programmes on top of each other`);

  // Pick the best candidate WITH ACTUAL PROGRAMMES for each matched target
  const bestByTarget = new Map();
  for (const [targetId, candMap] of candidatesByTarget.entries()) {
    let winner = null;
    for (const cand of candMap.values()) {
      if (cand.progs.length === 0) continue;
      if (!winner || cand.score > winner.score || (cand.score === winner.score && cand.progs.length > winner.progs.length)) {
        winner = cand;
      }
    }
    if (winner) bestByTarget.set(targetId, winner);
  }

  return { bestByTarget, passthroughChannels };
}

export async function buildMasterEpg({
  outXmlGz = "dist/glz-master-epg.xml.gz",
  outManifest = "dist/epg-manifest.json",
  nowMs = Date.now()
} = {}) {
  const tStart = Date.now();
  console.log(`[EPG] Fetching Starlite Big Source catalog: ${BIG_SOURCE_M3U_URL}`);
  const starliteItems = await parseStarliteCatalog(BIG_SOURCE_M3U_URL).catch((err) => {
    console.warn(`[EPG] Warning: could not fetch Big Source M3U (${err.message}); continuing with passthrough feeds.`);
    return [];
  });
  console.log(`[EPG] Loaded ${starliteItems.length} unique non-event Big Source channels`);

  const index = buildTargetIndex(starliteItems);
  const finalByTarget = new Map();
  const completedTargetIds = new Set();
  const passthroughMaster = new Map();
  const sourceReports = [];
  const coveredNames = new Set();
  /** What identifies a channel across sources: its callsigns, or else its network name, per coast. */
  const stationNames = (p) => {
    // Whole words only: "discovery.world" is not a station called WORL.
    const callsigns = extractBroadcastCallsigns(p.id)
      .filter((c) => new RegExp(`(?:^|[^a-z])${c}(?:dt|cd|ld|tv)?(?![a-z])`, "i").test(p.id));
    if (callsigns.length) return callsigns;
    const { strict, alias } = canonicalShortEpgKeys(p.id);
    const coast = /pacific|west/i.test(p.id) ? "west" : "";
    return [strict, alias].filter(Boolean).map((k) => k + coast);
  };

  let us2Ok = false;
  let usLocalsOk = false;

  const sourcesToRun = [...MASTER_EPG_SOURCES];

  for (const source of sourcesToRun) {
    const t0 = Date.now();
    // From the big locals file only each station's main channel, not thousands of rural subchannels.
    const keepChannel = {
      us2: () => true,
      us_sports1: () => true,
      us_locals1: (id) => /^[KW][A-Z]{2,3}-(?:DT|CD)\.us_locals1$/.test(id),
      mx1: (id) => EXTRA_NAMES.has(canonicalShortEpgKeys(id).alias),
      ec1: (id) => /^Canal\.Ecuavisa\.\(Ecuador\)/i.test(id),
      cablerebel: () => true
    }[source.id];
    try {
      const { bestByTarget, passthroughChannels } = await streamProcessFeed(
        source,
        index,
        completedTargetIds,
        keepChannel,
        nowMs
      );
      if (source.id === "us2") us2Ok = true;
      if (source.id === "us_locals1") usLocalsOk = true;

      let added = 0;
      for (const [targetId, entry] of bestByTarget.entries()) {
        const prev = finalByTarget.get(targetId);
        if (!prev || entry.tier > prev.tier || (entry.tier === prev.tier && entry.score > prev.score)) {
          finalByTarget.set(targetId, { ...entry, sourceId: source.id });
          if (!prev) added++;
        }
        const active = finalByTarget.get(targetId);
        if (active && active.progs.length > 0 && active.tier >= 3) {
          completedTargetIds.add(targetId);
        }
      }

      // CableRebel lists the stations people watch; of the thousands in the locals file, only those are kept.
      if (source.id === "cablerebel") {
        const listed = new Set([...passthroughChannels.values()].flatMap((p) => extractBroadcastCallsigns(p.id)));
        for (const c of ALWAYS_KEPT_STATIONS) listed.add(c);
        for (const [k, p] of passthroughMaster) {
          if (k.endsWith(".us_locals1") && !extractBroadcastCallsigns(p.id).some((c) => listed.has(c))) passthroughMaster.delete(k);
        }
      }

      let passAdded = 0;
      for (const [k, p] of passthroughChannels.entries()) {
        // CableRebel only fills gaps: a second copy of a channel could win the match in the Hub.
        const names = source.id === "cablerebel" ? stationNames(p) : [];
        if (p.progs.length > 0 && !passthroughMaster.has(k) && !names.some((n) => coveredNames.has(n))) {
          passthroughMaster.set(k, p);
          passAdded++;
        }
      }

      for (const p of passthroughMaster.values()) for (const n of stationNames(p)) coveredNames.add(n);

      const elapsed = ((Date.now() - t0) / 1000).toFixed(1);
      console.log(`[EPG] ✓ ${source.id}: +${added} newly matched (${finalByTarget.size}/${starliteItems.length} total) · +${passAdded} passthrough · ${elapsed}s`);
      sourceReports.push({ id: source.id, ok: true, added, passthrough: passAdded, elapsedSec: Number(elapsed) });
    } catch (err) {
      const elapsed = ((Date.now() - t0) / 1000).toFixed(1);
      console.warn(`[EPG] ✗ ${source.id}: ${err.message} (${elapsed}s)`);
      sourceReports.push({ id: source.id, ok: false, error: err.message, elapsedSec: Number(elapsed) });
    }
  }

  // Fallback to vcicio only if epgshare01 US2 or US_LOCALS1 failed
  if (!us2Ok || !usLocalsOk) {
    const t0 = Date.now();
    try {
      const { bestByTarget } = await streamProcessFeed(FALLBACK_US_SOURCE, index, completedTargetIds, null, nowMs);
      let added = 0;
      for (const [targetId, entry] of bestByTarget.entries()) {
        const prev = finalByTarget.get(targetId);
        if (!prev || entry.tier > prev.tier) {
          finalByTarget.set(targetId, { ...entry, sourceId: FALLBACK_US_SOURCE.id });
          if (!prev) added++;
        }
      }
      const elapsed = ((Date.now() - t0) / 1000).toFixed(1);
      console.log(`[EPG] ✓ fallback ${FALLBACK_US_SOURCE.id}: +${added} newly matched (${elapsed}s)`);
      sourceReports.push({ id: FALLBACK_US_SOURCE.id, ok: true, added, elapsedSec: Number(elapsed) });
    } catch (err) {
      console.warn(`[EPG] ✗ fallback ${FALLBACK_US_SOURCE.id}: ${err.message}`);
      sourceReports.push({ id: FALLBACK_US_SOURCE.id, ok: false, error: err.message });
    }
  }

  // Emit compact master XMLTV:
  // 1) All matched Starlite targets under their exact Starlite tvg-id (100% Tier-5 exact match in GLZ Hub!)
  // 2) All remaining active passthrough channels (for custom non-Starlite playlists)
  const emittedChannels = new Map();
  const channelBlocks = [];
  const programmeBlocks = [];

  for (const target of index.targets) {
    const entry = finalByTarget.get(target.id);
    if (!entry || !entry.progs.length) continue;
    const canonId = target.tvgId || entry.epgRawId;
    const canonKey = canonId.toLowerCase();
    if (emittedChannels.has(canonKey)) continue;
    emittedChannels.set(canonKey, true);

    const names = [...new Set([target.title, ...entry.displayNames].map((n) => decodeXmlEntities(n).trim()).filter(Boolean))].slice(0, 3);
    const dnXml = names.map((n) => `<display-name>${escapeXml(n)}</display-name>`).join("");
    channelBlocks.push(`<channel id="${sanitizeXmlText(canonId)}">${dnXml}</channel>`);
    for (const rawProg of entry.progs) {
      const compact = compactProgrammeXml(rawProg, canonId);
      if (compact) programmeBlocks.push(compact);
    }
  }

  for (const [k, p] of passthroughMaster.entries()) {
    if (emittedChannels.has(k) || !p.progs.length) continue;
    emittedChannels.set(k, true);
    const names = [...new Set(p.displayNames.map((n) => decodeXmlEntities(n).trim()).filter(Boolean))].slice(0, 2);
    const extraName = EXTRA_NAMES.get(canonicalShortEpgKeys(p.id).alias);
    if (extraName && !names.includes(extraName)) names.push(extraName);
    const dnXml = names.map((n) => `<display-name>${escapeXml(n)}</display-name>`).join("");
    channelBlocks.push(`<channel id="${sanitizeXmlText(p.id)}">${dnXml}</channel>`);
    for (const compact of p.progs) programmeBlocks.push(compact);
  }

  if (programmeBlocks.length === 0) {
    throw new Error("Master EPG build produced 0 programmes — aborting publish!");
  }

  const art = fillMissingArt(programmeBlocks);
  console.log(`[EPG] Art filled in by title for ${art.filled} programmes`);

  const xml = `<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="GLZ TV Master Pre-Compiled EPG" generator-info-url="https://glzhub.glztech.com">\n${channelBlocks.join("\n")}\n${art.blocks.join("\n")}\n</tv>\n`;
  if (/&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)/.test(xml) || /[\x00-\x08\x0B\x0C\x0E-\x1F]/.test(xml)) {
    throw new Error("Master EPG XML validation failed: malformed entity or illegal control character detected!");
  }
  const gz = gzipSync(Buffer.from(xml, "utf8"), { level: 9 });

  // Group coverage breakdown for transparency
  const groupStats = {};
  for (const target of index.targets) {
    const g = target.group || "Other";
    if (!groupStats[g]) groupStats[g] = { total: 0, matched: 0 };
    groupStats[g].total++;
    if (finalByTarget.has(target.id)) groupStats[g].matched++;
  }

  mkdirSync(dirname(outXmlGz), { recursive: true });
  writeFileSync(outXmlGz, gz);

  const manifest = {
    generatedAt: new Date(nowMs).toISOString(),
    windowHours: { past: WINDOW_PAST_MS / 3600_000, future: WINDOW_FUTURE_MS / 3600_000 },
    totalChannels: channelBlocks.length,
    totalProgrammes: programmeBlocks.length,
    artFilledByTitle: art.filled,
    starliteMatched: finalByTarget.size,
    starliteTotal: starliteItems.length,
    xmlBytes: Buffer.byteLength(xml, "utf8"),
    gzipBytes: gz.length,
    elapsedSec: Number(((Date.now() - tStart) / 1000).toFixed(1)),
    sources: sourceReports,
    topGroups: Object.fromEntries(
      ["US", "US Local", "Sports", "News", "Movies", "Kids", "Latino", "Entertainment", "Documentary", "Canada", "UK"]
        .filter((g) => groupStats[g])
        .map((g) => [g, groupStats[g]])
    )
  };
  writeFileSync(outManifest, JSON.stringify(manifest, null, 2) + "\n");

  console.log("[EPG] DONE:", JSON.stringify(manifest, null, 2));
  return manifest;
}

if (import.meta.url === `file://${process.argv[1]}`) {
  buildMasterEpg({
    outXmlGz: process.argv[2] || "dist/glz-master-epg.xml.gz",
    outManifest: process.argv[3] || "dist/epg-manifest.json"
  }).catch((err) => {
    console.error("[EPG] FATAL:", err);
    process.exit(1);
  });
}
