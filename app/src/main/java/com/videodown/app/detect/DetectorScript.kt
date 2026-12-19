package com.videodown.app.detect

/**
 * JavaScript injected at the start of every page and frame.
 *
 * It looks for <video> elements (their sources, size, duration, whether they play) and for
 * links to video files, then posts a JSON summary to the app through the "VideoDown"
 * message channel. It only reads the page; it never changes it.
 *
 * Message: {"frame": url, "title": str, "image": og:image url, "videos": [{"sources":[{"url","type","label"}],
 *           "w","h","duration","playing","poster"}], "links": [{"url","text"}]}
 */
object DetectorScript {
    const val CHANNEL = "VideoDown"

    const val RESCAN = "window.__vdScan && window.__vdScan(true);"

    val JS = """
(function () {
  if (window.__vdInstalled) return;
  window.__vdInstalled = true;
  var channel = window.$CHANNEL;
  if (!channel || !channel.postMessage) return;

  var VIDEO_FILE = /\.(mp4|m4v|webm|mov|m3u8|mpd)(\?|#|$)/i;
  var last = "";
  var timer = null;

  function abs(u) {
    if (!u) return null;
    try { var x = new URL(u, location.href).href; return /^https?:/i.test(x) ? x : null; }
    catch (e) { return null; }
  }
  function attr(el, names) {
    for (var i = 0; i < names.length; i++) {
      var v = el.getAttribute(names[i]);
      if (v) return String(v).slice(0, 40);
    }
    return "";
  }

  function scan(force) {
    var videos = [];
    var vids = document.querySelectorAll("video");
    for (var i = 0; i < vids.length && i < 20; i++) {
      var v = vids[i];
      var sources = [];
      var seen = {};
      function add(u, type, label) {
        u = abs(u);
        if (!u || seen[u]) return;
        seen[u] = 1;
        sources.push({ url: u, type: type || "", label: label || "" });
      }
      add(v.currentSrc, "", "");
      add(v.getAttribute("src"), v.getAttribute("type"), "");
      var ss = v.querySelectorAll("source");
      for (var j = 0; j < ss.length; j++) {
        add(ss[j].getAttribute("src"), ss[j].getAttribute("type"),
            attr(ss[j], ["label", "size", "res", "data-quality", "data-res", "title"]));
      }
      videos.push({
        sources: sources,
        w: v.videoWidth || 0,
        h: v.videoHeight || 0,
        duration: isFinite(v.duration) ? v.duration : (v.duration === Infinity ? -1 : 0),
        poster: abs(v.getAttribute("poster")) || "",
        playing: !v.paused && !v.ended
      });
    }

    var links = [];
    var as = document.querySelectorAll("a[href]");
    for (var k = 0; k < as.length && links.length < 30; k++) {
      var href = as[k].getAttribute("href");
      if (!href || !VIDEO_FILE.test(href)) continue;
      var u = abs(href);
      if (u) links.push({ url: u, text: (as[k].textContent || "").trim().slice(0, 40) });
    }

    var og = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
    var ogImage = og ? (abs(og.getAttribute("content")) || "") : "";

    var msg = JSON.stringify({ frame: location.href, title: document.title || "", image: ogImage, videos: videos, links: links });
    if (msg !== last || force) {
      last = msg;
      try { channel.postMessage(msg); } catch (e) {}
    }
  }

  function later() {
    if (timer) clearTimeout(timer);
    timer = setTimeout(function () { timer = null; scan(false); }, 600);
  }

  window.__vdScan = scan;
  ["loadedmetadata", "play", "playing"].forEach(function (ev) {
    document.addEventListener(ev, later, true);
  });
  document.addEventListener("DOMContentLoaded", later);
  window.addEventListener("load", later);
  try {
    new MutationObserver(later).observe(document, { childList: true, subtree: true, attributes: true, attributeFilter: ["src"] });
  } catch (e) {}
})();
""".trimIndent()
}
