"use strict";

const navigation = new Map();
const text = "body,h1,h2,h3,h4,h5,h6,p,li,dt,dd,blockquote,figcaption,caption,legend,summary,label";
const excluded = [
  "pre *", "code *", "kbd *", "samp *", "svg *", "math *",
  '[class*="icon" i]', '[class*="icon" i] *',
  '[aria-hidden="true"]', '[aria-hidden="true"] *',
  '[role="img"]', '[role="img"] *'
].join(",");

browser.webNavigation.onCommitted.addListener(async ({tabId, frameId}) => {
  const key = tabId + ":" + frameId;
  const request = {};
  navigation.set(key, request);
  try {
    const font = await browser.runtime.sendNativeMessage("ramoraPageFonts", "page-font");
    if (font === false || navigation.get(key) !== request) return;

    const embedded = typeof font === "string" &&
      /^data:font\/(ttf|otf);base64,[A-Za-z0-9+/=]+$/.test(font);
    const fontFace = embedded
      ? '@font-face { font-family: "RAMora Page Font"; src: url("' + font + '"); }'
      : "";
    const families = embedded ? '"RAMora Page Font", system-ui, sans-serif' : "system-ui, sans-serif";
    const code = fontFace + " :is(" + text + "):not(" + excluded +
      ") { font-family: " + families + " !important; }";
    await browser.tabs.insertCSS(tabId, {frameId, code, cssOrigin: "user", runAt: "document_start"});
  } catch (error) {
    // A document can disappear while Firefox is loading its stylesheet.
    if (navigation.get(key) === request) console.debug("RAMora page font:", error.message);
  } finally {
    if (navigation.get(key) === request) navigation.delete(key);
  }
}, {url: [{schemes: ["http", "https"]}]});
