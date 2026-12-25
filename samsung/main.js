// GLZ TV for Samsung TVs: the web player (tv.glztech.com) in a frame. Samsung gives its own functions (remote keys,
// leaving, the screensaver) only to pages inside the app, so this page does those and the player asks for them.
var SITE = "https://tv.glztech.com";
var KEYS = ["ChannelUp", "ChannelDown", "ChannelList", "MediaPlayPause", "MediaPlay", "MediaPause", "MediaStop", "Guide", "Info"];
var BACK = 10009;
var frame = null;

function leave() {
  try { tizen.application.getCurrentApplication().exit(); } catch (error) { /* Not on a TV. */ }
}

function say(message, hint) {
  document.getElementById("message").textContent = message;
  document.getElementById("hint").textContent = hint || "";
}

function screensaver(on) {
  try {
    webapis.appcommon.setScreenSaver(webapis.appcommon.AppCommonScreenSaverState[on ? "SCREEN_SAVER_ON" : "SCREEN_SAVER_OFF"]);
  } catch (error) { /* Not on a TV. */ }
}

// The keys go to the page that has the focus: keep that the player.
function focusPlayer() {
  if (frame && document.activeElement !== frame) frame.focus();
}

function openPlayer() {
  frame = document.createElement("iframe");
  frame.allow = "autoplay; fullscreen; encrypted-media";
  frame.src = SITE + "/?app=samsung";
  if (window.innerWidth > 1280) { // The TV didn't follow the viewport line in index.html.
    frame.style.transformOrigin = "0 0";
    frame.style.transform = "scale(" + window.innerWidth / 1280 + ")";
  }
  frame.onload = focusPlayer;
  document.body.appendChild(frame);
  setInterval(focusPlayer, 1000);
}

// A frame doesn't tell when a site can't be reached, so ask first. Right after the TV turns on, Wi-Fi may need a moment.
function start(attempt) {
  fetch(SITE + "/", { mode: "no-cors", cache: "no-store" }).then(openPlayer, function () {
    if (attempt > 1) say("GLZ TV can't connect", "Check the TV's internet connection. Trying again on its own.");
    setTimeout(function () { start(attempt + 1); }, 3000);
  });
}

KEYS.forEach(function (key) {
  try { tizen.tvinputdevice.registerKey(key); } catch (error) { /* This remote doesn't have it. */ }
});
window.addEventListener("message", function (event) {
  if (event.origin !== SITE || !event.data) return;
  if (event.data.glztv === "exit") leave();
  if (event.data.glztv === "playing") screensaver(false);
  if (event.data.glztv === "idle") screensaver(true);
});
document.addEventListener("keydown", function (event) {
  if (event.keyCode === BACK) leave(); // Only before the player is up; after that the player gets the keys.
});
start(1);
