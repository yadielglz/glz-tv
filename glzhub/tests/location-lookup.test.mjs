import test from "node:test";
import assert from "node:assert/strict";
import { parseLocationQuery, geocodeLocation, isPuertoRicoZip } from "../public/tv/tv.js";

test("ZIP codes are parsed, with PR ZIPs flagged", () => {
  assert.deepEqual(parseLocationQuery("33844"), { zip: "33844", name: "", country: "US", state: "" });
  assert.deepEqual(parseLocationQuery("00901"), { zip: "00901", name: "", country: "PR", state: "" });
  assert.deepEqual(parseLocationQuery("Haines City, FL 33844"), { zip: "33844", name: "Haines City", country: "US", state: "Florida" });
  assert.equal(parseLocationQuery("33844-1234").zip, "33844");
  assert.ok(isPuertoRicoZip("00725") && isPuertoRicoZip("00602") && !isPuertoRicoZip("00802") && !isPuertoRicoZip("33844"));
});

test("Puerto Rico and US state suffixes become geocoder filters", () => {
  assert.deepEqual(parseLocationQuery("San Juan, PR"), { zip: "", name: "San Juan", country: "PR", state: "" });
  assert.deepEqual(parseLocationQuery("Ponce, Puerto Rico"), { zip: "", name: "Ponce", country: "PR", state: "" });
  assert.deepEqual(parseLocationQuery("Orlando, FL"), { zip: "", name: "Orlando", country: "US", state: "Florida" });
  assert.deepEqual(parseLocationQuery("Kissimmee, Florida"), { zip: "", name: "Kissimmee", country: "US", state: "Florida" });
  assert.deepEqual(parseLocationQuery("Haines City"), { zip: "", name: "Haines City", country: "", state: "" });
});

function fakeFetch(routes) {
  const calls = [];
  const fn = async (url) => {
    calls.push(url);
    const hit = routes.find(([pattern]) => url.includes(pattern));
    return hit ? { ok: true, json: async () => hit[1] } : { ok: false, json: async () => ({}) };
  };
  fn.calls = calls;
  return fn;
}

test("a PR ZIP asks Open-Meteo with countryCode=PR first", async () => {
  const f = fakeFetch([["name=00901&count=5&language=en&format=json&countryCode=PR", { results: [{ name: "San Juan", latitude: 18.46, longitude: -66.1, admin1: "Puerto Rico", country_code: "PR" }] }]]);
  const place = await geocodeLocation("00901", f);
  assert.equal(place.name, "San Juan");
  assert.equal(place.country_code, "PR");
  assert.equal(f.calls.length, 1);
});

test("a ZIP falls back to Zippopotam when Open-Meteo has nothing", async () => {
  const f = fakeFetch([["zippopotam.us/us/33844", { places: [{ "place name": "Haines City", latitude: "28.11", longitude: "-81.62", state: "Florida", "state abbreviation": "FL" }] }]]);
  const place = await geocodeLocation("33844", f);
  assert.deepEqual(place, { name: "Haines City", latitude: 28.11, longitude: -81.62, admin1: "Florida", country_code: "US" });
});

test("'San Juan, PR' is filtered to Puerto Rico, and state picks the right US city", async () => {
  const pr = fakeFetch([["name=San%20Juan&count=10&language=en&format=json&countryCode=PR", { results: [{ name: "San Juan", latitude: 18.46, longitude: -66.1, admin1: "Puerto Rico", country_code: "PR" }] }]]);
  assert.equal((await geocodeLocation("San Juan, PR", pr)).latitude, 18.46);
  const fl = fakeFetch([["name=Kissimmee&count=10", { results: [
    { name: "Kissimmee", latitude: 1, longitude: 1, admin1: "Texas", country_code: "US" },
    { name: "Kissimmee", latitude: 28.29, longitude: -81.41, admin1: "Florida", country_code: "US" }
  ] }]]);
  assert.equal((await geocodeLocation("Kissimmee, FL", fl)).latitude, 28.29);
});
