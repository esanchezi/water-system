// Manda a imprimir SOLO un fragmento de HTML (no toda la app): lo escribe en
// un iframe oculto con su propio CSS y llama a print() desde ahí.
export function imprimirEnIframe(titulo: string, html: string, css: string): void {
  const iframe = document.createElement('iframe');
  iframe.style.cssText = 'position:fixed;right:0;bottom:0;width:0;height:0;border:0;';
  document.body.appendChild(iframe);

  const doc = iframe.contentWindow?.document;
  if (!doc) { iframe.remove(); return; }
  doc.open();
  doc.write(`<!DOCTYPE html><html><head><meta charset="utf-8"><title>${escaparHtml(titulo)}</title>`
    + `<style>${css} html,body{margin:0;padding:0;}</style></head><body>${html}</body></html>`);
  doc.close();

  // Con document.write el evento load puede haberse disparado ya al cerrar el
  // documento, así que no se depende de él: se espera un instante a que el
  // iframe pinte y se imprime. Se retira después de dar tiempo al diálogo de
  // impresión (algunos navegadores cancelan si se elimina de inmediato).
  setTimeout(() => {
    iframe.contentWindow?.focus();
    iframe.contentWindow?.print();
    setTimeout(() => iframe.remove(), 2000);
  }, 300);
}

export function escaparHtml(texto: unknown): string {
  return String(texto ?? '')
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
}
