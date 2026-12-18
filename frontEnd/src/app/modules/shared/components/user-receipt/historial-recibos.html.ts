import { WaterReceiptModel } from '../../models/WaterReceipt.model';
import { WaterUserModel } from '../../models/WaterUser.model';
import { LOGO_TICKET } from '../recibo-ticket/recibo-ticket.logo';
import { escaparHtml } from '../../utils/imprimir';

// Hoja carta con TODOS los recibos de un usuario en un año: el soporte en
// papel del expediente (en vez de guardar los tickets sueltos).
export const ESTILO_HISTORIAL = `
  @page { size: letter; margin: 15mm; }
  body { font-family: Arial, Helvetica, sans-serif; font-size: 11px; color: #000; }
  .encabezado { display: flex; align-items: center; gap: 12px; border-bottom: 2px solid #000; padding-bottom: 8px; margin-bottom: 10px; }
  .encabezado img { height: 18mm; width: auto; image-rendering: pixelated; }
  .encabezado h1 { font-size: 16px; margin: 0; }
  .encabezado p { margin: 2px 0 0; font-size: 11px; }
  .datos { margin-bottom: 10px; }
  .datos span { margin-right: 18px; }
  table { width: 100%; border-collapse: collapse; }
  th, td { border: 1px solid #555; padding: 4px 6px; text-align: left; vertical-align: top; }
  th { background: #e8e8e8; }
  td.num, th.num { text-align: right; white-space: nowrap; }
  tfoot td { font-weight: bold; background: #f3f3f3; }
  .pie { margin-top: 12px; font-size: 10px; color: #444; }
  tr { page-break-inside: avoid; }
`;

export function fecha(f?: string): string {
  if (!f) return '';
  const [anio, mes, dia] = String(f).substring(0, 10).split('-');
  return `${dia}/${mes}/${anio}`;
}

export function moneda(n: number): string {
  return n.toLocaleString('es-MX', { style: 'currency', currency: 'MXN' });
}

// Calle y número de la dirección del usuario; el número de casa del padrón va aparte.
export function domicilioDe(usuario: WaterUserModel): string {
  return [usuario.adress?.calle || usuario.calleNombre, usuario.adress?.numero ? '#' + usuario.adress.numero : '',
    usuario.casaNoTexto ? '(Casa No. ' + usuario.casaNoTexto + ')' : ''].filter(Boolean).join(' ');
}

export function armarHistorialHtml(usuario: WaterUserModel, anio: number | null, recibos: WaterReceiptModel[]): string {
  const p = usuario.person;
  const nombre = [p?.nombre, p?.nombre2, p?.app, p?.apm].filter(Boolean).join(' ');
  const domicilio = domicilioDe(usuario);

  // Más viejo primero, para leerlo como estado de cuenta.
  const ordenados = [...recibos].sort((a, b) =>
    String(a.fecha).localeCompare(String(b.fecha)) || a.noFolio - b.noFolio);

  const filas = ordenados.map(r => {
    const detalle = (r.waterReceiptPayment || [])
      .map(l => `${escaparHtml(l.concepto)}${l.anio ? ' ' + l.anio : ''} ${moneda(Number(l.montoAplicado) || 0)}`)
      .join('<br>');
    return `<tr>
      <td>${escaparHtml(r.noFolio)}</td>
      <td>${escaparHtml(fecha(r.fecha))}</td>
      <td>${escaparHtml(r.concepto)}</td>
      <td>${detalle}</td>
      <td class="num">${moneda(Number(r.total) || 0)}</td>
    </tr>`;
  }).join('');

  const total = ordenados.reduce((s, r) => s + (Number(r.total) || 0), 0);
  const hoy = new Date();
  const emitido = `${String(hoy.getDate()).padStart(2, '0')}/${String(hoy.getMonth() + 1).padStart(2, '0')}/${hoy.getFullYear()}`;

  return `
    <div class="encabezado">
      <img src="${LOGO_TICKET}" alt="Logo">
      <div>
        <h1>Comité de Agua Potable "Los López"</h1>
        <p>${anio ? 'Historial de recibos de pago ' + anio : 'Historial completo de recibos de pago'}</p>
      </div>
    </div>
    <div class="datos">
      <span><b>Usuario:</b> ${escaparHtml(usuario.noUsuario)}</span>
      <span><b>Nombre:</b> ${escaparHtml(nombre)}</span>
      <span><b>Domicilio:</b> ${escaparHtml(domicilio)}</span>
    </div>
    <table>
      <thead><tr><th>Folio</th><th>Fecha</th><th>Concepto</th><th>Detalle del pago</th><th class="num">Total</th></tr></thead>
      <tbody>${filas || '<tr><td colspan="5">Sin recibos en este periodo.</td></tr>'}</tbody>
      <tfoot><tr><td colspan="4">${anio ? 'Total pagado en ' + anio : 'Total pagado'} (${ordenados.length} recibo${ordenados.length === 1 ? '' : 's'})</td><td class="num">${moneda(total)}</td></tr></tfoot>
    </table>
    <p class="pie">Emitido el ${emitido}. Documento de soporte generado por el sistema del comité.</p>`;
}
