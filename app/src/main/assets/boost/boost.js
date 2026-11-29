/* Personalizar un sitio (como los Boosts de Arc): pide a Liquid lo que elegiste para este sitio y lo aplica */
(async () => {
  let r;
  try {
    r = await browser.runtime.sendNativeMessage("liquid", { host: location.hostname.replace(/^www\./, "") });
  } catch (e) { return; }
  if (r && r.cookies) quitarCookies();
  if (!r || !r.activo) return;
  let css = "";
  if (r.fuente) css += `html, body, body *:not(i):not([class*="icon"]):not([class*="Icon"]) { font-family: ${r.fuente} !important; }`;
  if (r.texto && r.texto !== 100) css += `html { font-size: ${r.texto}% !important; } body { zoom: ${r.texto / 100}; }`;
  if (r.filtro) css += `html { filter: ${r.filtro} !important; }`;
  if (r.ocultarFijos) css += `[aria-modal="true"][class*="cookie"], [id*="cookie-banner"], [class*="cookie-banner"] { display: none !important; }`;
  const st = document.createElement("style");
  st.textContent = css;
  (document.head || document.documentElement).appendChild(st);
  if (r.ocultarFijos) {
    /* Quita las barras y avisos que se quedan pegados al subir y bajar */
    const quitar = () => {
      document.querySelectorAll("body *").forEach((el) => {
        const s = getComputedStyle(el);
        if ((s.position === "fixed" || s.position === "sticky") && el.offsetHeight < innerHeight * 0.5) el.style.setProperty("display", "none", "important");
      });
    };
    addEventListener("load", () => { quitar(); setTimeout(quitar, 1500); });
  }
})();


/* Quitar los avisos de cookies solo (como Arc): busca el botón de rechazar o "solo necesarias" y lo toca;
   si no hay, cierra el aviso */
function quitarCookies() {
  const textos = /^(rechazar( todo| todas)?|rechazar cookies|no aceptar|solo (las )?(necesarias|esenciales)|usar solo (las )?necesarias|reject( all)?|decline( all)?|only (necessary|essential)|necessary only|deny|refuse( all)?|continuar sin aceptar|continue without accepting)$/i;
  const selectores = ["#onetrust-reject-all-handler", ".ot-pc-refuse-all-handler", "#CybotCookiebotDialogBodyButtonDecline", "#didomi-notice-disagree-button", ".didomi-continue-without-agreeing", "[data-testid='uc-deny-all-button']", ".cmpboxbtnno", "#truste-consent-required", ".qc-cmp2-summary-buttons button[mode='secondary']", "button[aria-label*='Reject' i]", "button[aria-label*='Rechazar' i]"];
  let intentos = 0;
  const probar = () => {
    intentos++;
    for (const s of selectores) { const b = document.querySelector(s); if (b && b.offsetParent !== null) { b.click(); return true; } }
    const botones = document.querySelectorAll("button, a[role='button'], [role='button'], input[type='button']");
    for (const b of botones) {
      const t = (b.innerText || b.value || "").trim().replace(/\s+/g, " ");
      if (t.length < 40 && textos.test(t) && b.offsetParent !== null) { b.click(); return true; }
    }
    return false;
  };
  const vigilar = () => {
    if (probar() || intentos > 12) return;
    setTimeout(vigilar, 700);
  };
  if (document.readyState === "loading") addEventListener("DOMContentLoaded", vigilar); else vigilar();
}
