import { WaterReceiptModel } from '../../models/WaterReceipt.model';
import { WaterUserModel } from '../../models/WaterUser.model';
import { SaldoPendienteModel } from '../../services/receipt.service';
import { CondonacionLuzModel, CorteUsuarioModel, ETIQUETA_MOTIVO_CONDONACION } from '../../models/AjusteLuz.model';
import { LOGO_TICKET } from '../recibo-ticket/recibo-ticket.logo';
import { escaparHtml } from '../../utils/imprimir';
import { domicilioDe, fecha, moneda } from './historial-recibos.html';

// Estilo extra del estado de cuenta (se suma a ESTILO_HISTORIAL).
export const ESTILO_ESTADO_CUENTA = `
  h2 { font-size: 13px; margin: 16px 0 6px; }
  tr.anio td { background: #e8e8e8; font-weight: bold; }
  tr.subtotal td { font-weight: bold; background: #f3f3f3; }
  .saldo-ok { margin: 6px 0; font-weight: bold; }
  .nota { margin-top: 6px; font-size: 10px; color: #444; }
`;

interface LineaPago { fecha: string; folio: number; concepto: string; detalle: string; anio?: number; monto: number; }

// Estado de cuenta del usuario: cada pago aplicado (fecha, folio, concepto y año
// al que se aplicó), agrupado por año del pago, y lo que debe hoy.
// periodo = año del pago, o null para todo el historial. Los recibos cancelados
// no cuentan. El saldo es siempre el de hoy, sin importar el periodo.
export interface AjustesEstadoCuenta { condonaciones: CondonacionLuzModel[]; cortes: CorteUsuarioModel[]; }

export function armarEstadoCuentaHtml(usuario: WaterUserModel, periodo: number | null,
                                      recibos: WaterReceiptModel[], saldo: SaldoPendienteModel | null,
                                      ajustes: AjustesEstadoCuenta = { condonaciones: [], cortes: [] }): string {
  const p = usuario.person;
  const nombre = [p?.nombre, p?.nombre2, p?.app, p?.apm].filter(Boolean).join(' ');

  const lineas: LineaPago[] = [];
  recibos
    .filter(r => (r.concepto || '').trim().toUpperCase() !== 'CANCELADO')
    .forEach(r => {
      const pagos = r.waterReceiptPayment || [];
      if (pagos.length === 0) {
        lineas.push({ fecha: String(r.fecha), folio: r.noFolio, concepto: r.concepto || '', detalle: '', monto: Number(r.total) || 0 });
      }
      pagos.forEach(l => lineas.push({
        fecha: String(r.fecha), folio: r.noFolio, concepto: l.concepto || '',
        detalle: l.cargoDescripcion || '', anio: l.anio || undefined, monto: Number(l.montoAplicado) || 0
      }));
    });
  lineas.sort((a, b) => a.fecha.localeCompare(b.fecha) || a.folio - b.folio);

  // Agrupa por año del pago con subtotal.
  const anios = [...new Set(lineas.map(l => l.fecha.substring(0, 4)))];
  let totalPagado = 0;
  const filas = anios.map(a => {
    const delAnio = lineas.filter(l => l.fecha.substring(0, 4) === a);
    const subtotal = delAnio.reduce((s, l) => s + l.monto, 0);
    totalPagado += subtotal;
    const cuerpo = delAnio.map(l => `<tr>
      <td>${escaparHtml(fecha(l.fecha))}</td>
      <td>${escaparHtml(l.folio)}</td>
      <td>${escaparHtml(l.concepto)}${l.detalle ? '<br><small>' + escaparHtml(l.detalle) + '</small>' : ''}</td>
      <td>${l.anio ? escaparHtml(l.anio) : ''}</td>
      <td class="num">${moneda(l.monto)}</td>
    </tr>`).join('');
    return `<tr class="anio"><td colspan="5">Pagos de ${escaparHtml(a)}</td></tr>${cuerpo}
      <tr class="subtotal"><td colspan="4">Subtotal ${escaparHtml(a)}</td><td class="num">${moneda(subtotal)}</td></tr>`;
  }).join('');

  const hoy = new Date();
  const emitido = `${String(hoy.getDate()).padStart(2, '0')}/${String(hoy.getMonth() + 1).padStart(2, '0')}/${hoy.getFullYear()}`;

  return `
    <div class="encabezado">
      <img src="${LOGO_TICKET}" alt="Logo">
      <div>
        <h1>Comité de Agua Potable "Los López"</h1>
        <p>Estado de cuenta ${periodo ? 'de pagos ' + periodo : '(todos los pagos)'}</p>
      </div>
    </div>
    <div class="datos">
      <span><b>Usuario:</b> ${escaparHtml(usuario.noUsuario)}</span>
      <span><b>Nombre:</b> ${escaparHtml(nombre)}</span>
      <span><b>Domicilio:</b> ${escaparHtml(domicilioDe(usuario))}</span>
    </div>

    ${armarCuotaHtml(usuario, periodo)}

    <h2>Pagos realizados</h2>
    <table>
      <thead><tr><th>Fecha</th><th>Folio</th><th>Concepto</th><th>Año aplicado</th><th class="num">Monto</th></tr></thead>
      <tbody>${filas || '<tr><td colspan="5">Sin pagos en este periodo.</td></tr>'}</tbody>
      <tfoot><tr><td colspan="4">Total pagado</td><td class="num">${moneda(totalPagado)}</td></tr></tfoot>
    </table>

    ${armarAjustesHtml(ajustes, periodo)}

    <h2>Saldo pendiente al ${emitido}</h2>
    ${armarSaldoHtml(saldo)}

    <p class="pie">Emitido el ${emitido}. Documento informativo generado por el sistema del comité; el saldo corresponde a la fecha de emisión.</p>`;
}

// Cuota que se cobra al usuario (categoría y monto por año). Con un periodo
// elegido muestra solo ese año; con todo el historial, los años con cuota capturada.
function armarCuotaHtml(usuario: WaterUserModel, periodo: number | null): string {
  const fee = usuario.fee;
  if (!fee) return '';
  const categoria = [fee.uso?.nombre, fee.userType?.nombre].filter(Boolean).join(' / ');
  const montos = (fee.amount || [])
    .filter(a => a.vigencia && Number(a.cuota) > 0 && (periodo == null || a.vigencia === periodo))
    .sort((a, b) => a.vigencia - b.vigencia);
  if (!categoria && montos.length === 0) return '';

  const filas = montos.map(a => `<tr><td>${escaparHtml(a.vigencia)}</td>
      <td class="num">${moneda(Number(a.cuota))}</td><td class="num">${moneda(Number(a.cuota) / 12)}</td></tr>`).join('');
  return `<h2>Cuota que se cobra${categoria ? ': ' + escaparHtml(categoria) : ''}</h2>
    ${filas ? `<table>
      <thead><tr><th>Año</th><th class="num">Cuota anual</th><th class="num">Equivale al mes</th></tr></thead>
      <tbody>${filas}</tbody></table>` : '<p class="nota">Sin monto de cuota capturado para este periodo.</p>'}`;
}

// Condonaciones (no son pagos) y cortes del servicio, para que el estado de cuenta
// explique por qué un año no genera adeudo.
function armarAjustesHtml(ajustes: AjustesEstadoCuenta, periodo: number | null): string {
  const condonaciones = ajustes.condonaciones.filter(c => c.estatus === 1 && (periodo == null || c.anio === periodo));
  const cortes = ajustes.cortes.filter(c => c.estatus === 1);
  if (!condonaciones.length && !cortes.length) return '';

  const filasCondonacion = condonaciones.map(c => {
    const que = c.tipo === 'MESES' ? `${c.meses} mes${c.meses === 1 ? '' : 'es'}`
      : (c.tipo === 'MONTO' ? moneda(Number(c.monto) || 0) : 'Todo el año');
    return `<tr><td>${escaparHtml(c.anio)}</td><td>Condonado: ${escaparHtml(que)}</td>
      <td>${escaparHtml(ETIQUETA_MOTIVO_CONDONACION[c.motivo] || c.motivo)}${c.observaciones ? ' -- ' + escaparHtml(c.observaciones) : ''}</td></tr>`;
  });
  const filasCorte = cortes.map(c => `<tr><td>${escaparHtml(fecha(c.fechaCorte))}</td>
      <td>Corte del servicio</td>
      <td>${c.fechaReconexion ? 'Reconectado el ' + escaparHtml(fecha(c.fechaReconexion)) : 'Sin reconexión (no se calcula cuota desde el mes siguiente)'}${c.motivo ? ' -- ' + escaparHtml(c.motivo) : ''}</td></tr>`);

  return `<h2>Condonaciones y cortes</h2>
    <table>
      <thead><tr><th>Año / fecha</th><th>Concepto</th><th>Detalle</th></tr></thead>
      <tbody>${[...filasCorte, ...filasCondonacion].join('')}</tbody>
    </table>
    <p class="nota">Una condonación no es un pago: no cuenta como ingreso.</p>`;
}

function armarSaldoHtml(saldo: SaldoPendienteModel | null): string {
  if (!saldo) return '<p class="nota">No se pudo consultar el saldo pendiente al emitir este documento.</p>';
  if (!(saldo.total > 0)) return '<p class="saldo-ok">Sin adeudo. ¡Al corriente!</p>';

  const filas: string[] = [];
  const porAnio = (mapa: { [anio: string]: number } | undefined, etiqueta: string) =>
    Object.entries(mapa || {})
      .map(([anio, monto]) => ({ anio, monto: Number(monto) || 0 }))
      .filter(f => f.monto > 0)
      .sort((a, b) => Number(a.anio) - Number(b.anio))
      .forEach(f => filas.push(`<tr><td>${etiqueta}</td><td>${escaparHtml(f.anio)}</td><td class="num">${moneda(f.monto)}</td></tr>`));

  (saldo.cargos || []).filter(c => c.saldo > 0).forEach(c => filas.push(
    `<tr><td>${escaparHtml(c.descripcion || c.concepto)}</td><td></td><td class="num">${moneda(c.saldo)}</td></tr>`));
  porAnio(saldo.mantenimientoPorAnio, 'Mantenimiento');
  porAnio(saldo.luzPorAnio, 'Aportación luz');

  return `<table>
      <thead><tr><th>Concepto</th><th>Año</th><th class="num">Pendiente</th></tr></thead>
      <tbody>${filas.join('')}</tbody>
      <tfoot><tr><td colspan="2">Total adeudado</td><td class="num">${moneda(saldo.total)}</td></tr></tfoot>
    </table>
    ${saldo.interesMoratorio > 0 ? '<p class="nota">No incluye el interés moratorio, que se calcula al día del pago.</p>' : ''}`;
}
