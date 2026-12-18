import { Component, ElementRef, Inject, OnInit, ViewChild, ViewEncapsulation, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { WaterReceiptModel } from '../../models/WaterReceipt.model';
import { CatalogService } from '../../services/catalog.service';
import { ESTILO_TICKET } from './recibo-ticket.estilos';
import { LOGO_TICKET } from './recibo-ticket.logo';
import { imprimirEnIframe } from '../../utils/imprimir';
import { ConfiguracionService } from '../../services/configuracion.service';
import { CLAVE_TELEFONO_COMITE, ConfiguracionModel } from '../../models/Configuracion.model';
import { SaldoPendienteModel } from '../../services/receipt.service';
import { AgreementService } from '../../services/agreement.service';

// Catálogo "Tipo pago" (mismo id que usan la captura y el listado de recibos).
const CATALOGO_TIPO_PAGO_ID = 4;

export interface ReciboTicketData {
  recibo: WaterReceiptModel;
  // true = reimpresión de un recibo ya entregado: el ticket sale marcado
  // "COPIA" para que no se confunda con el original.
  copia?: boolean;
  // Respaldo cuando el recibo recién guardado no trae la persona completa.
  nombreUsuario?: string;
  // Solo en el ORIGINAL (no en copias): avisos generales que el usuario tenía
  // pendientes y se le entregan con este recibo, y lo que aún debe después
  // de este pago.
  avisos?: { titulo: string; texto?: string }[];
  saldo?: SaldoPendienteModel | null;
  // Convenio / acuerdo hecho al cobrar este recibo. Si no viene y el recibo
  // está ligado a uno, se consulta (así también sale en las reimpresiones).
  convenio?: ConvenioTicket | null;
}

export interface ConvenioTicket { fechaCompromiso?: string; adeudo?: number | null; comentario?: string; }

interface LineaTicket { concepto: string; anio?: number; monto: number; cargo?: string; }

// Vista previa + impresión del recibo en papel térmico de 80 mm.
// Se abre como diálogo: MatDialog.open(ReciboTicketComponent, { data: { recibo, copia } }).
@Component({
  selector: 'app-recibo-ticket',
  templateUrl: './recibo-ticket.component.html',
  styleUrls: ['./recibo-ticket.component.css'],
  styles: [ESTILO_TICKET],
  // Sin encapsulamiento: el mismo CSS se inyecta tal cual en el iframe de impresión.
  encapsulation: ViewEncapsulation.None
})
export class ReciboTicketComponent implements OnInit {

  private readonly dialogRef = inject(MatDialogRef<ReciboTicketComponent>);
  private readonly catalogService = inject(CatalogService);
  private readonly configuracionService = inject(ConfiguracionService);
  private readonly agreementService = inject(AgreementService);

  readonly logo = LOGO_TICKET;
  contacto = '';

  @ViewChild('ticket') ticket!: ElementRef<HTMLElement>;

  recibo: WaterReceiptModel;
  copia: boolean;
  private nombreRespaldo: string;
  avisos: { titulo: string; texto?: string }[];
  saldo: SaldoPendienteModel | null;
  convenio: ConvenioTicket | null;
  tiposPago = new Map<number, string>();

  constructor(@Inject(MAT_DIALOG_DATA) data: ReciboTicketData) {
    this.recibo = data.recibo;
    this.copia = !!data.copia;
    this.nombreRespaldo = data.nombreUsuario || '';
    // En una copia no se reimprimen avisos ni saldo: el saldo de hoy no es el
    // que había al momento del cobro y los avisos ya se entregaron.
    this.avisos = this.copia ? [] : (data.avisos || []);
    this.saldo = this.copia ? null : (data.saldo || null);
    this.convenio = data.convenio || null;
  }

  // [año, monto] ordenado, solo montos mayores a cero.
  filas(mapa?: { [anio: string]: number }): { anio: string; monto: number }[] {
    return Object.entries(mapa || {})
      .map(([anio, monto]) => ({ anio, monto: Number(monto) || 0 }))
      .filter(f => f.monto > 0)
      .sort((a, b) => Number(a.anio) - Number(b.anio));
  }

  get debeAlgo(): boolean {
    return !!this.saldo && this.saldo.total > 0;
  }

  ngOnInit(): void {
    // Teléfono / contacto del comité (Configuración): si no está capturado, el
    // encabezado sale sin esa línea.
    this.configuracionService.getAll().subscribe({
      next: (resp: any) => {
        this.contacto = ((resp?.data ?? []) as ConfiguracionModel[])
          .find(c => c.clave === CLAVE_TELEFONO_COMITE)?.valor?.trim() || '';
      },
      error: () => { /* el ticket sale igual sin contacto */ }
    });
    this.cargarConvenio();
    this.catalogService.getOptions(CATALOGO_TIPO_PAGO_ID).subscribe({
      next: (opts) => this.tiposPago = new Map(opts.map(o => [o.catalogoOpcionesId, o.nombre])),
      error: () => { /* sin catálogo el ticket sale igual, solo sin el tipo de pago */ }
    });
  }

  // Recibo ligado a un convenio y sin los datos a la mano (reimpresión): se
  // busca entre los convenios del usuario.
  private cargarConvenio(): void {
    const convenioId = this.recibo.aguaConvenioId;
    const noUsuario = this.recibo.waterUser?.noUsuario;
    if (this.convenio || !convenioId || !noUsuario) return;
    this.agreementService.getByNoUser(noUsuario).subscribe({
      next: (resp: any) => {
        const c = ((resp?.data ?? []) as any[]).find(x => x.aguaConvenioId === convenioId);
        if (c) {
          this.convenio = {
            fechaCompromiso: c.fechaCompromisoPagoStr || c.fechaCompromisoPago,
            adeudo: c.adeudo,
            comentario: c.comentario
          };
        }
      },
      error: () => { /* el ticket sale igual sin el convenio */ }
    });
  }

  // yyyy-mm-dd -> dd/mm/yyyy; si ya viene formateada se deja igual.
  fechaCorta(f?: string): string {
    const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(f || '');
    return m ? `${m[3]}/${m[2]}/${m[1]}` : (f || '');
  }

  get esCancelado(): boolean {
    return (this.recibo.concepto || '').trim().toUpperCase() === 'CANCELADO';
  }

  get nombreUsuario(): string {
    const p = this.recibo.waterUser?.person;
    return [p?.nombre, p?.nombre2, p?.app, p?.apm].filter(Boolean).join(' ') || this.nombreRespaldo;
  }

  // Domicilio del usuario: calle y número de su dirección (p. ej. "Principal #205").
  get domicilio(): string {
    const u = this.recibo.waterUser;
    if (!u) return '';
    const calle = u.adress?.calle || u.calleNombre || '';
    const numero = u.adress?.numero ? '#' + u.adress.numero : '';
    return [calle, numero].filter(Boolean).join(' ');
  }

  // Número de casa del padrón de casas (distinto del número del domicilio).
  get casa(): string {
    return this.recibo.waterUser?.casaNoTexto || '';
  }

  get fecha(): string {
    const f = this.recibo.fecha;
    if (!f) return '';
    const [anio, mes, dia] = String(f).substring(0, 10).split('-');
    return `${dia}/${mes}/${anio}`;
  }

  get lineas(): LineaTicket[] {
    return (this.recibo.waterReceiptPayment || []).map(p => ({
      concepto: p.concepto,
      anio: p.anio,
      monto: Number(p.montoAplicado) || 0,
      cargo: p.cargoDescripcion || undefined
    }));
  }

  get tipoPago(): string {
    const ids = [...new Set((this.recibo.waterReceiptPayment || []).map(p => p.tipoPagoId).filter((i): i is number => i != null))];
    return ids.map(i => this.tiposPago.get(i)).filter(Boolean).join(', ');
  }

  get total(): number {
    return Number(this.recibo.total) || this.lineas.reduce((s, l) => s + l.monto, 0);
  }

  // Imprime SOLO el ticket (no toda la app): se escribe en un iframe oculto
  // con el mismo CSS de la vista previa y se manda a imprimir desde ahí.
  imprimir(): void {
    const contenido = this.ticket?.nativeElement?.outerHTML;
    if (!contenido) return;
    imprimirEnIframe(`Recibo ${this.recibo.noFolio}`, contenido, ESTILO_TICKET);
  }

  cerrar(): void {
    this.dialogRef.close();
  }
}
