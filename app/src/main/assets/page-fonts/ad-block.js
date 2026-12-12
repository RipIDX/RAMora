"use strict";
// Bundled basic network filter. It intentionally leaves top-level navigation alone.
const adHosts = new Set([
  "doubleclick.net", "googlesyndication.com", "googleadservices.com",
  "adservice.google.com", "ads.yahoo.com", "ads.pubmatic.com",
  "adnxs.com", "adsrvr.org", "advertising.com", "amazon-adsystem.com",
  "casalemedia.com", "criteo.com", "criteo.net", "openx.net",
  "rubiconproject.com", "smartadserver.com", "taboola.com", "outbrain.com",
  "moatads.com", "adfox.ru", "an.yandex.ru", "ad.mail.ru", "adriver.ru",
  "admitad.com", "adform.net", "bidswitch.net", "bidr.io"
]);
function blockedHost(host) {
  for (let part = host; part.includes("."); part = part.slice(part.indexOf(".") + 1)) {
    if (adHosts.has(part)) return true;
  }
  return false;
}
browser.webRequest.onBeforeRequest.addListener(request => {
  if (request.type === "main_frame") return {};
  try { return {cancel: blockedHost(new URL(request.url).hostname.toLowerCase())}; }
  catch (_) { return {}; }
}, {urls: ["http://*/*", "https://*/*"]}, ["blocking"]);
