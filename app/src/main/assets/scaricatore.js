/*
 * Scaricatore di cedolini e CU dalla pagina "Documenti Retributivi" del portale.
 * Gira dentro la finestra del portale dell'app Ferromicon, dopo che l'utente ha fatto il login.
 * Percorre: Cedolino/CU -> anno -> mese -> "Apri documento", intercetta il PDF e lo passa all'app
 * (oggetto "Ponte"), che lo salva in <cartella>/<anno>/<mm Mese>/ oppure <cartella>/<anno>/.
 * Nessun dato personale e nessuna password passano da qui: si leggono solo i pulsanti della pagina.
 */
(() => {
  if (window.__dl) return;
  const A = window.Ponte;
  const PAUSA = 2000, ATTESA_DOC = 20000, PARTE = 300000; // PARTE: multiplo di 3, per il base64
  const MESI = ["Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno", "Luglio",
                "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre", "13esima", "14esima"];
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  const norm = s => (s || "").replace(/\s+/g, " ").trim().toLowerCase();
  const log = (t, cls) => A.log(String(t), cls || "");
  const stato = t => A.stato(String(t));

  /* ---------- ricerca dei pulsanti (pagina, iframe, shadow DOM aperti) ---------- */
  const radici = () => {
    const out = [document];
    document.querySelectorAll("iframe").forEach(f => { try { if (f.contentDocument) out.push(f.contentDocument); } catch (e) {} });
    return out;
  };
  function* elementi(r) { for (const e of r.querySelectorAll("*")) { yield e; if (e.shadowRoot) yield* elementi(e.shadowRoot); } }
  const tutti = () => radici().flatMap(r => [...elementi(r)]);
  const visibile = e => { const r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
  const testoProprio = e => e.tagName === "INPUT" ? e.value : [...e.childNodes].filter(n => n.nodeType === 3).map(n => n.textContent).join("");
  const cliccabile = e => e.closest("button, a, [role=button], input, [onclick]") || e;
  const trova = testo => {
    const t = norm(testo);
    const c = tutti().filter(e => visibile(e) && norm(testoProprio(e)) === t);
    return c.length ? cliccabile(c.find(e => cliccabile(e) !== e) || c[0]) : null;
  };
  const aspettaChe = async (fn, ms = 10000) => {
    const fine = Date.now() + ms; let v;
    while (!(v = fn()) || (Array.isArray(v) && !v.length)) { if (Date.now() > fine) return v; await sleep(300); }
    return v;
  };
  const clicca = async testo => {
    const el = await aspettaChe(() => trova(testo), 8000);
    if (!el) { log("Non trovo il pulsante: " + testo, "ko"); return false; }
    el.scrollIntoView({ block: "center" }); el.click(); await sleep(PAUSA); return true;
  };
  const anniVisibili = () => [...new Set(tutti().filter(e => visibile(e) && /^(19|20)\d{2}$/.test(norm(testoProprio(e)))).map(e => norm(testoProprio(e))))].sort();

  /* ---------- intercettazione del PDF ---------- */
  let catturato = null, inAttesa = false;
  const segna = c => { if (inAttesa && !catturato) catturato = c; };
  const isPdf = ct => /pdf|octet-stream/i.test(ct || "");
  const patch = w => {
    try {
      const oOpen = w.open.bind(w);
      w.open = (u, ...a) => { if (!inAttesa) return oOpen(u, ...a); segna({ url: new URL(u, location.href).href }); return null; };
      const oFetch = w.fetch.bind(w);
      w.fetch = async (...a) => { const r = await oFetch(...a); if (inAttesa && isPdf(r.headers.get("content-type"))) r.clone().blob().then(b => segna({ blob: b })); return r; };
      const X = w.XMLHttpRequest.prototype, oSend = X.send;
      X.send = function (...a) {
        this.addEventListener("load", () => { try {
          if (inAttesa && isPdf(this.getResponseHeader("content-type")))
            segna({ blob: this.response instanceof Blob ? this.response : new Blob([this.response], { type: "application/pdf" }) });
        } catch (e) {} });
        return oSend.apply(this, a);
      };
      w.document.addEventListener("click", e => {
        const a = e.target.closest && e.target.closest("a[href]");
        if (!a || !inAttesa) return;
        if (/^(blob:|data:)|\.pdf|download|\.ashx|_layouts|\/api\//i.test(a.href)) { e.preventDefault(); segna({ url: a.href }); }
      }, true);
    } catch (e) {}
  };
  patch(window);
  document.querySelectorAll("iframe").forEach(f => { try { patch(f.contentWindow); } catch (e) {} });
  if (window.navigation) navigation.addEventListener("navigate", e => {
    if (inAttesa && e.cancelable && !e.hashChange && !e.downloadRequest) { e.preventDefault(); segna({ url: e.destination.url }); }
  });
  const oCOU = URL.createObjectURL.bind(URL);
  URL.createObjectURL = o => { if (o instanceof Blob) segna({ blob: o }); return oCOU(o); };

  /* ---------- salvataggio tramite l'app ---------- */
  const inviaBlob = async (blob, perc, nome) => {
    const id = String(Date.now()) + Math.random().toString(36).slice(2, 6);
    const buf = new Uint8Array(await blob.arrayBuffer());
    for (let i = 0; i < buf.length; i += PARTE) {
      const fetta = buf.subarray(i, i + PARTE);
      let s = "";
      for (let j = 0; j < fetta.length; j += 8192) s += String.fromCharCode.apply(null, fetta.subarray(j, j + 8192));
      A.parte(id, btoa(s));
    }
    return A.fine(id, perc.join("/"), nome);
  };
  const salva = async (c, nome, perc) => {
    if (c.nativo) { if (!A.salvaScaricoNativo(perc.join("/"), nome)) throw new Error("il file non è un PDF"); return; }
    let blob = c.blob;
    if (!blob) {
      const r = await fetch(c.url, { credentials: "include" });
      if (!r.ok) throw new Error("HTTP " + r.status);
      blob = await r.blob();
      if (!isPdf(r.headers.get("content-type") || blob.type)) throw new Error("il portale non ha restituito un PDF");
    }
    if (!(await inviaBlob(blob, perc, nome))) throw new Error("il file non è un PDF");
  };

  const conti = { ok: 0, gia: 0, ko: [] };
  let fermato = false, inCorso = false;
  const aggiorna = () => stato(`Scaricati ${conti.ok} · già presenti ${conti.gia} · mancanti ${conti.ko.length}`);
  const esiste = (perc, nome) => A.esiste(perc.join("/"), nome);

  const apriESalva = async (nome, perc) => {
    if (esiste(perc, nome)) { conti.gia++; aggiorna(); return; }
    catturato = null; A.azzeraScaricoNativo(); inAttesa = true;
    const ok = await clicca("Apri documento");
    const fine = Date.now() + ATTESA_DOC;
    while (ok && !catturato && Date.now() < fine) {
      if (A.scaricoNativo()) catturato = { nativo: true };
      else await sleep(250);
    }
    inAttesa = false;
    if (!catturato) { conti.ko.push(nome); log("⚠ nessun documento: " + nome, "ko"); aggiorna(); return; }
    try { await salva(catturato, nome, perc); conti.ok++; log("✓ " + perc.join("/") + "/" + nome, "ok"); }
    catch (err) { conti.ko.push(nome); log("⚠ " + nome + ": " + err.message, "ko"); }
    aggiorna(); await sleep(800);
  };

  /* ---------- giro completo ---------- */
  async function avvia(opz) {
    if (inCorso) return;
    const tipi = [];
    if (opz.cedolini) tipi.push("Cedolino");
    if (opz.cu) tipi.push("CU");
    if (!tipi.length) { stato("Scegli almeno Cedolini o CU."); A.finito(0, 0, 0, false); return; }
    // Periodo scelto: anno e mese di inizio e di fine (13esima = mese 13 e 14esima = mese 14, dopo dicembre)
    const dentro = (anno, mese) => {
      if (opz.tutto) return true;
      const k = anno * 100 + mese;
      return k >= opz.daAnno * 100 + opz.daMese && k <= opz.aAnno * 100 + opz.aMese;
    };
    const annoDentro = anno => opz.tutto || (anno >= opz.daAnno && anno <= opz.aAnno);
    // La pagina può essere ancora in caricamento: si aspetta fino a 20 secondi prima di arrendersi
    stato("Cerco i pulsanti dei documenti…");
    if (!(await aspettaChe(() => trova(tipi[0]) || trova("Apri documento"), 20000))) {
      stato("Non trovo i pulsanti dei documenti. Nella finestra deve vedersi \"Tipo di documento\" con Cedolino e CU. Poi premi di nuovo Avvia.");
      // Per capire dove si è bloccato: indirizzo (senza parametri), titolo e testi dei pulsanti visibili
      try {
        log("Pagina: " + location.host + location.pathname, "ko");
        log("Titolo: " + document.title + " · frame: " + document.querySelectorAll("iframe").length, "ko");
        const visti = [...new Set(tutti().filter(e => e.matches && e.matches("button, a, [role=button], input[type=button], input[type=submit]") && visibile(e))
          .map(e => norm(testoProprio(e) || e.getAttribute("aria-label") || "")).filter(t => t && t.length <= 30))].slice(0, 25);
        log("Pulsanti visibili: " + (visti.length ? visti.join(" | ") : "nessuno"), "ko");
      } catch (e) { log("Diagnosi non riuscita: " + e.message, "ko"); }
      A.finito(0, 0, 0, false); return;
    }
    inCorso = true; fermato = false; conti.ok = 0; conti.gia = 0; conti.ko = [];
    try {
      for (const tipo of tipi) {
        if (fermato) break;
        if (!(await clicca(tipo))) continue;
        const anni = (await aspettaChe(anniVisibili, 10000) || []).filter(a => annoDentro(+a));
        log(`${tipo}: ${anni.length ? anni.join(", ") : "nessun anno trovato"}`);
        for (const anno of anni) {
          if (fermato) break;
          await clicca(anno);
          if (tipo === "Cedolino") {
            await aspettaChe(() => MESI.some(m => trova(m)), 8000);
            for (const mese of MESI.filter(m => trova(m))) {
              if (fermato) break;
              const n = String(MESI.indexOf(mese) + 1).padStart(2, "0");
              if (!dentro(+anno, +n)) continue; // 13esima = 13, 14esima = 14: seguono dicembre dello stesso anno
              const perc = [anno, `${n} ${mese}`], nome = `Cedolino_${anno}_${n}_${mese}.pdf`;
              if (esiste(perc, nome)) { conti.gia++; aggiorna(); continue; }
              await clicca(mese);
              await apriESalva(nome, perc);
            }
          } else {
            await apriESalva(`${tipo}_${anno}.pdf`, [anno]);
          }
        }
      }
    } catch (e) {
      log("Errore: " + e.message, "ko");
    } finally {
      inCorso = false;
      A.finito(conti.ok, conti.gia, conti.ko.length, fermato);
    }
  }

  window.__dl = {
    avvia: opz => { avvia(opz); },
    ferma: () => { fermato = true; stato("Mi fermo dopo il documento in corso…"); }
  };
})();
