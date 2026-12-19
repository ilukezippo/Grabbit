/*
 * Runs inside Grabbit's hidden WebView on a real www.youtube.com page. Produces a "proof of origin"
 * token (poToken) the way a real browser does, bound to this page's visitorData, so YouTube serves
 * the video instead of answering "Sign in to confirm you're not a bot". Uses the open-source
 * bgutils-js (bg.bundle.js) for the BotGuard steps. Reports back through the GrabbitPOT bridge.
 */
(async function () {
  const REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"; // YouTube's web PO-token request key
  const fail = (m) => { try { GrabbitPOT.fail(String(m)); } catch (e) {} };
  try {
    const BG = window.GrabbitBG;
    if (!BG) return fail("bundle missing");

    // visitorData: read it from the page YouTube itself set up, so the token binds to the same id.
    let visitorData = null;
    try { visitorData = window.ytcfg && ytcfg.get("INNERTUBE_CONTEXT").client.visitorData; } catch (e) {}
    if (!visitorData) { const m = document.documentElement.innerHTML.match(/"visitorData":"([^"]+)"/); if (m) visitorData = decodeURIComponent(JSON.parse('"' + m[1] + '"')); }
    if (!visitorData) return fail("no visitorData");

    const challenge = await BG.getChallenge({ requestKey: REQUEST_KEY, fetchFunction: (u, o) => fetch(u, o) });
    const js = challenge.interpreterJavascript && challenge.interpreterJavascript.privateDoNotAccessOrElseSafeScriptWrappedValue;
    if (!js) return fail("no interpreter");
    (0, eval)(js); // defines the BotGuard VM under challenge.globalName

    const webPoSignalOutput = [];
    const client = await BG.BotGuardClient.create({ globalName: challenge.globalName, globalObject: window, program: challenge.program });
    const botguardResponse = await client.snapshot({ webPoSignalOutput });

    const itRes = await fetch(BG.buildURL("GenerateIT", false), { method: "POST", headers: BG.getHeaders(), body: JSON.stringify([REQUEST_KEY, botguardResponse]) });
    if (!itRes.ok) return fail("GenerateIT " + itRes.status);
    const itData = await itRes.json();
    const integrityToken = itData[0];
    if (!integrityToken) return fail("no integrity token");
    const ttl = Number(itData[1]) || 0;

    const minter = await BG.WebPoMinter.create({ integrityToken }, webPoSignalOutput);
    const poToken = await minter.mintAsWebsafeString(visitorData);
    if (!poToken) return fail("mint failed");

    GrabbitPOT.done(JSON.stringify({ poToken: poToken, visitorData: visitorData, ttlSeconds: ttl }));
  } catch (e) {
    fail((e && e.message) || e);
  }
})();
