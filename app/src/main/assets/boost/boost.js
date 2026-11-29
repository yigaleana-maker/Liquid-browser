/* Personalizar un sitio (como los Boosts de Arc): pide a Liquid lo que elegiste para este sitio y lo aplica */
(async () => {
  let r;
  try {
    r = await browser.runtime.sendNativeMessage("liquid", { host: location.hostname.replace(/^www\./, "") });
  } catch (e) { return; }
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
