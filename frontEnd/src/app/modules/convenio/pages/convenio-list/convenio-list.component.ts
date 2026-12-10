import { Component, OnInit, ViewChild, inject } from '@angular/core';
import { MatPaginator } from '@angular/material/paginator';
import { MatTableDataSource } from '@angular/material/table';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarRef, SimpleSnackBar } from '@angular/material/snack-bar';
import { WaterAgreementModel } from 'src/app/modules/shared/models/WaterAgreement.model';
import { AgreementService } from 'src/app/modules/shared/services/agreement.service';
import { NewConvenioComponent } from '../../components/new-convenio/new-convenio.component';
import { AvisoAdeudoService } from 'src/app/modules/shared/services/aviso-adeudo.service';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import Swal from 'sweetalert2';

@Component({
  selector: 'app-convenio-list',
  templateUrl: './convenio-list.component.html',
  styleUrls: ['./convenio-list.component.css']
})
export class ConvenioListComponent implements OnInit {

  private readonly agreementService = inject(AgreementService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly avisoAdeudoService = inject(AvisoAdeudoService);
  private readonly catalogService = inject(CatalogService);
  public dialog = inject(MatDialog);

  displayColumns: string[] = ['noFolio', 'fechaStr', 'noUsuario', 'nombreUsuario', 'motivo', 'adeudo', 'fechaCompromisoPagoStr', 'montoCondonadoTotal', 'origen', 'seguimiento', 'estatusConvenio', 'acciones'];
  dataSource = new MatTableDataSource<WaterAgreementModel>();

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  // Filtro por seguimiento ('' = todos).
  filtroSeguimiento = '';
  private todos: WaterAgreementModel[] = [];
  opcionesSeguimiento = [
    { valor: 'INCUMPLIDO', etiqueta: 'Incumplido (venció sin recibos)' },
    { valor: 'PAGO_TARDIO', etiqueta: 'Pagó tarde' },
    { valor: 'PAGO_EN_PLAZO', etiqueta: 'Pagó en plazo' },
    { valor: 'VIGENTE', etiqueta: 'Vigente' },
    { valor: 'SIN_COMPROMISO', etiqueta: 'Sin fecha comprometida' }
  ];

  etiquetaSeguimiento(estado?: string): string {
    return this.opcionesSeguimiento.find(o => o.valor === estado)?.etiqueta ?? '';
  }

  colorSeguimiento(estado?: string): string {
    switch (estado) {
      case 'INCUMPLIDO': return '#c62828';
      case 'PAGO_TARDIO': return '#e65100';
      case 'PAGO_EN_PLAZO': return '#2e7d32';
      case 'VIGENTE': return '#1565c0';
      default: return '#616161';
    }
  }

  // Por default no se muestran los convenios ya Cumplidos ni Cancelados.
  mostrarCerrados = false;
  // Búsqueda por número de usuario o nombre.
  filtroTexto = '';
  opcionesEstatus: CatalogOptionModel[] = [];

  // Convenio de un SEGUNDO aviso que ya incumplió: no procede otra carta, procede el corte.
  procedeCorte(c: WaterAgreementModel): boolean {
    const incumplido = c.estadoSeguimiento === 'INCUMPLIDO' || (c.estatusConvenio?.nombre || '').toLowerCase() === 'incumplido';
    return c.cartaOrigenTipo === 'SEGUNDO' && incumplido && !this.esCerrado(c);
  }

  esCerrado(c: WaterAgreementModel): boolean {
    const n = (c.estatusConvenio?.nombre || '').toLowerCase();
    return n === 'cumplido' || n === 'cancelado';
  }

  nombreEstatus(c: WaterAgreementModel): string {
    return c.estatusConvenio?.nombre || 'Activo';
  }

  aplicarFiltro(): void {
    let lista = this.filtroSeguimiento
      ? this.todos.filter(c => c.estadoSeguimiento === this.filtroSeguimiento)
      : this.todos;
    if (!this.mostrarCerrados) lista = lista.filter(c => !this.esCerrado(c));
    const q = this.filtroTexto.trim().toLowerCase();
    if (q) {
      lista = lista.filter(c => String(c.noUsuario).includes(q) || (c.nombreUsuario || '').toLowerCase().includes(q));
    }
    this.dataSource = new MatTableDataSource<WaterAgreementModel>(lista);
    this.dataSource.paginator = this.paginator;
  }

  textoRecibos(c: WaterAgreementModel): string {
    const r = c.recibosPosteriores || [];
    if (r.length === 0) return 'Sin recibos posteriores';
    const ultimo = r[r.length - 1];
    return `${r.length} recibo(s), $${(c.totalRecibosPosteriores ?? 0).toFixed(2)} · último folio ${ultimo.noFolio} (${ultimo.fecha})`;
  }

  ngOnInit(): void {
    this.getAgreements();
    this.catalogService.getOptionsByClave('ESTATUS_CONVENIO').subscribe({
      next: (opts) => this.opcionesEstatus = opts,
      error: (e: any) => console.error(e)
    });
  }

  // ---------------------------------------------------------------- acciones
  // Recibos del convenio en una sola lista: el que lo originó/ligó + los posteriores.
  recibosDelConvenio(c: WaterAgreementModel): any[] {
    const mapa = new Map<number, any>();
    (c.recibosLigados || []).forEach(r => mapa.set(r.noFolio, { ...r, origen: true }));
    (c.recibosPosteriores || []).forEach(r => { if (!mapa.has(r.noFolio)) mapa.set(r.noFolio, { ...r, origen: false }); });
    return [...mapa.values()].sort((x, y) => String(x.fecha).localeCompare(String(y.fecha)) || x.noFolio - y.noFolio);
  }

  abonado(c: WaterAgreementModel): number {
    return this.recibosDelConvenio(c).reduce((t, r) => t + (r.total ?? 0), 0);
  }

  verRecibos(c: WaterAgreementModel): void {
    const recibos = this.recibosDelConvenio(c);
    const abonado = this.abonado(c);
    const money = (n: number) => '$' + n.toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    const filas = recibos.map(r => {
      const nota = r.origen ? 'Recibo del convenio'
        : (c.fechaCompromisoPagoStr ? (r.dentroDePlazo ? 'En plazo' : '<b style="color:#c62828">Fuera de plazo</b>') : '');
      return `<tr><td style="padding:4px 10px">${r.noFolio}</td><td style="padding:4px 10px">${r.fecha}</td>` +
             `<td style="padding:4px 10px;text-align:right">${money(r.total ?? 0)}</td><td style="padding:4px 10px">${nota}</td></tr>`;
    }).join('');
    const tabla = recibos.length
      ? `<table style="margin:auto"><tr><th>Folio</th><th>Fecha</th><th style="text-align:right">Total</th><th>Nota</th></tr>${filas}` +
        `<tr style="border-top:1px solid #999"><td colspan="2" style="padding:4px 10px"><b>Total abonado</b></td>` +
        `<td style="padding:4px 10px;text-align:right"><b>${money(abonado)}</b></td><td></td></tr></table>`
      : '<p style="color:#777">Sin recibos</p>';
    const resumen = c.adeudo != null
      ? `<p><b>Adeudo:</b> ${money(c.adeudo)} &nbsp; <b>Abonado:</b> ${money(abonado)} &nbsp; ` +
        `<b>Resta:</b> ${money(Math.max(c.adeudo - abonado, 0))}</p>`
      : '<p style="color:#777">Sin adeudo capturado en el convenio</p>';
    Swal.fire({
      title: 'Recibos del convenio',
      width: 640,
      html: resumen + tabla + (c.fechaCompromisoPagoStr ? `<p style="margin-top:12px">Compromiso de pago: ${c.fechaCompromisoPagoStr}</p>` : '')
    });
  }


  cambiarEstatus(c: WaterAgreementModel): void {
    if (this.opcionesEstatus.length === 0) {
      this.openSnackBar('No hay estatus de convenio en el catálogo', 'Error');
      return;
    }
    const opciones = this.opcionesEstatus
      .map(o => `<option value="${o.catalogoOpcionesId}" ${o.catalogoOpcionesId === c.estatusConvenio?.catalogoOpcionesId ? 'selected' : ''}>${o.nombre}</option>`)
      .join('');
    Swal.fire({
      title: `Estatus del convenio -- ${c.noUsuario} - ${c.nombreUsuario}`,
      html:
        `<select id="swal-estatus" class="swal2-select" style="width:80%">${opciones}</select>` +
        `<input id="swal-fecha" type="date" class="swal2-input" value="${new Date().toISOString().substring(0, 10)}" title="Fecha del cambio de estatus">` +
        `<textarea id="swal-comentario" class="swal2-textarea" placeholder="Comentario (opcional) -- ej. no se presentó, pagó parcial"></textarea>`,
      showCancelButton: true, confirmButtonText: 'Guardar', cancelButtonText: 'Cancelar', focusConfirm: false,
      preConfirm: () => ({
        estatusId: Number((document.getElementById('swal-estatus') as HTMLSelectElement).value),
        comentario: (document.getElementById('swal-comentario') as HTMLTextAreaElement).value.trim(),
        fecha: (document.getElementById('swal-fecha') as HTMLInputElement).value
      })
    }).then(r => {
      if (!r.isConfirmed || !r.value) return;
      const v = r.value as { estatusId: number; comentario: string; fecha: string };
      this.agreementService.cambiarEstatus(c.aguaConvenioId, v.estatusId, v.comentario, v.fecha || undefined).subscribe({
        next: (resp: any) => {
          if (resp.metadata?.[0]?.code === '00' || resp.metadata?.code === '00') {
            this.openSnackBar('Estatus actualizado', 'Éxito');
            this.getAgreements();
          } else {
            this.openSnackBar('No se pudo actualizar el estatus', 'Error');
          }
        },
        error: () => this.openSnackBar('No se pudo actualizar el estatus', 'Error')
      });
    });
  }

  // Genera la carta que procede por incumplimiento del convenio (Primero o
  // Segundo según las cartas que ya tenga); la carta menciona el convenio.
  generarCarta(c: WaterAgreementModel): void {
    if (!c.aguaUsuarioId) return;
    this.avisoAdeudoService.siguienteCartaConvenio(c.aguaConvenioId).subscribe({
      next: (resp: any) => {
        const r = resp?.data?.[0];
        if (!r) { this.openSnackBar('No se pudo calcular la carta', 'Error'); return; }
        if (!r.tipoAviso) {
          Swal.fire('No procede otra carta', r.mensaje, 'info');
          return;
        }
        this.pedirMesYGenerar(c, r.tipoAviso, r.mensaje);
      },
      error: () => this.openSnackBar('No se pudo calcular la carta', 'Error')
    });
  }

  private pedirMesYGenerar(c: WaterAgreementModel, tipo: string, mensaje: string): void {
    const etiqueta = tipo === 'SEGUNDO' ? 'Segundo aviso' : 'Primer aviso';
    Swal.fire({
      title: `${etiqueta} por incumplimiento de convenio`,
      html: `${c.noUsuario} - ${c.nombreUsuario}<br><small>${mensaje}</small><br><br>Mes en que debe presentarse en el Comité (el día se captura al entregar):`,
      input: 'select', inputOptions: this.inputOptionsMes(), inputValue: this.mesActual,
      showCancelButton: true, confirmButtonText: 'Generar', cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed || !r.value) return;
      this.avisoAdeudoService.generar([c.aguaUsuarioId!], tipo, r.value + '-01', [], [], c.aguaConvenioId).subscribe({
        next: (resp) => {
          const omitidos = resp.headers?.get?.('X-Usuarios-Omitidos');
          if (!resp.body || resp.body.size === 0) {
            Swal.fire('No se generó la carta', omitidos ? 'El usuario ya no tiene adeudo de luz pendiente.' : 'No se pudo generar la carta.', 'info');
            return;
          }
          const url = URL.createObjectURL(resp.body);
          const a = document.createElement('a');
          a.href = url; a.download = `${tipo === 'SEGUNDO' ? 'segundo' : 'primer'}_aviso_${c.noUsuario}.pdf`; a.click();
          URL.revokeObjectURL(url);
          this.openSnackBar(`${etiqueta} generado`, 'Éxito');
          this.getAgreements();
        },
        error: (e: any) => this.openSnackBar(e?.headers?.get?.('X-Error-Message') || 'No se pudo generar la carta', 'Error')
      });
    });
  }

  // Liga un convenio (ej. el que nació en un recibo) a una carta del usuario:
  // la carta queda cerrada por convenio y el convenio sabe de qué ciclo viene.
  ligarACarta(c: WaterAgreementModel): void {
    if (!c.aguaUsuarioId) return;
    this.avisoAdeudoService.getPorUsuario(c.aguaUsuarioId).subscribe({
      next: (resp: any) => {
        const cartas = (resp?.data || []).filter((a: any) => !a.cancelada && !a.aguaConvenioId);
        if (cartas.length === 0) {
          Swal.fire('Sin cartas por ligar', 'Este usuario no tiene cartas activas sin convenio.', 'info');
          return;
        }
        const opciones: { [k: string]: string } = {};
        cartas.forEach((a: any) => {
          opciones[a.avisoAdeudoId] = `Folio ${a.folioNotificacion} -- ${a.tipoAviso === 'SEGUNDO' ? 'Segundo' : 'Primer'} aviso${a.entregado ? ' (entregada)' : ' (sin entregar)'}`;
        });
        Swal.fire({
          title: 'Ligar convenio a una carta', html: `${c.noUsuario} - ${c.nombreUsuario}`,
          input: 'select', inputOptions: opciones, inputPlaceholder: 'Elige la carta',
          showCancelButton: true, confirmButtonText: 'Ligar', cancelButtonText: 'Cancelar',
          inputValidator: (v) => (!v ? 'Elige una carta' : undefined)
        }).then(r => {
          if (!r.isConfirmed || !r.value) return;
          this.avisoAdeudoService.ligarConvenio(Number(r.value), c.aguaConvenioId).subscribe({
            next: (rr: any) => {
              const ok = rr?.metadata?.[0]?.code === '00' || rr?.metadata?.code === '00';
              this.openSnackBar(ok ? 'Convenio ligado a la carta' : 'No se pudo ligar', ok ? 'Éxito' : 'Error');
              if (ok) this.getAgreements();
            },
            error: () => this.openSnackBar('No se pudo ligar el convenio', 'Error')
          });
        });
      },
      error: () => this.openSnackBar('No se pudieron consultar las cartas del usuario', 'Error')
    });
  }

  // Meses para elegir en español (el selector nativo sale en inglés).
  get mesActual(): string {
    const d = new Date();
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  }

  private inputOptionsMes(): { [valor: string]: string } {
    const nombres = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];
    const o: { [valor: string]: string } = {};
    const hoy = new Date();
    for (let i = 0; i < 12; i++) {
      const d = new Date(hoy.getFullYear(), hoy.getMonth() + i, 1);
      o[`${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`] = `${nombres[d.getMonth()]} de ${d.getFullYear()}`;
    }
    return o;
  }

  getAgreements(): void {
    this.agreementService.getAll().subscribe({
      next: (resp: any) => this.processResponse(resp),
      error: (e: any) => console.error(e)
    });
  }

  private processResponse(resp: any): void {
    if (resp.metadata[0].code !== '00') return;
    this.todos = resp.data;
    this.aplicarFiltro();
  }

  openNewConvenioDialog(): void {
    const dialogRef = this.dialog.open(NewConvenioComponent, {
      width: '900px'
    });

    dialogRef.afterClosed().subscribe((result: any) => {
      if (result === 1) {
        this.openSnackBar('Convenio registrado', 'Éxito');
        this.getAgreements();
      } else if (result === 2) {
        this.openSnackBar('Error al guardar el convenio', 'Error');
      }
    });
  }

  // Renegociar un convenio (ej. incumplió, pero se acuerda una nueva fecha):
  // se redefine la fecha comprometida (y, si cambió, el adeudo), el estatus
  // pasa a "Renegociado" (o "Activo" si ese estatus aún no existe en el
  // catálogo) y se deja constancia en el comentario con la fecha anterior.
  // El convenio es el mismo: no se crea otro ni se pierden sus recibos.
  renegociar(c: WaterAgreementModel): void {
    const hoy = new Date().toISOString().substring(0, 10);
    Swal.fire({
      title: `Renegociar convenio -- ${c.noUsuario} - ${c.nombreUsuario}`,
      html:
        `<p style="font-size:0.9em">Compromiso actual: <b>${c.fechaCompromisoPagoStr || '--'}</b>` +
        `${c.adeudo != null ? ' · Adeudo: <b>$' + c.adeudo + '</b>' : ''}</p>` +
        `<input id="swal-nueva-fecha" type="date" class="swal2-input" min="${hoy}" title="Nueva fecha comprometida de pago">` +
        `<input id="swal-nuevo-adeudo" type="number" min="0" class="swal2-input" placeholder="Nuevo adeudo (opcional)">` +
        `<textarea id="swal-motivo-reneg" class="swal2-textarea" placeholder="Motivo / lo acordado (obligatorio)"></textarea>`,
      showCancelButton: true, confirmButtonText: 'Renegociar', cancelButtonText: 'Cancelar', focusConfirm: false,
      preConfirm: () => {
        const fecha = (document.getElementById('swal-nueva-fecha') as HTMLInputElement).value;
        const adeudo = (document.getElementById('swal-nuevo-adeudo') as HTMLInputElement).value;
        const motivo = (document.getElementById('swal-motivo-reneg') as HTMLTextAreaElement).value.trim();
        if (!fecha || !motivo) {
          Swal.showValidationMessage('Indica la nueva fecha y el motivo');
          return false;
        }
        return { fecha, adeudo: adeudo !== '' ? Number(adeudo) : null, motivo };
      }
    }).then(r => {
      if (!r.isConfirmed || !r.value) return;
      const v = r.value as { fecha: string; adeudo: number | null; motivo: string };
      const nombreEst = (o: CatalogOptionModel) => (o.nombre || '').toLowerCase();
      const estatus = this.opcionesEstatus.find(o => nombreEst(o) === 'renegociado')
        || this.opcionesEstatus.find(o => nombreEst(o) === 'activo');
      const body = {
        noFolio: c.noFolio, fecha: c.fecha, motivo: c.motivo, comentario: c.comentario,
        adeudo: v.adeudo ?? c.adeudo, fechaCompromisoPago: v.fecha
      };
      this.agreementService.actualizar(c.aguaConvenioId, body).subscribe({
        next: () => {
          const detalle = `Renegociado: compromiso ${c.fechaCompromisoPagoStr || '--'} -> ${v.fecha}`
            + (v.adeudo != null ? `, adeudo ${c.adeudo ?? '--'} -> ${v.adeudo}` : '') + `. ${v.motivo}`;
          if (!estatus) {
            this.openSnackBar('Convenio renegociado', 'Éxito');
            this.getAgreements();
            return;
          }
          this.agreementService.cambiarEstatus(c.aguaConvenioId, estatus.catalogoOpcionesId, detalle, hoy).subscribe({
            next: () => { this.openSnackBar('Convenio renegociado', 'Éxito'); this.getAgreements(); },
            error: () => { this.openSnackBar('Fecha actualizada, pero no se pudo cambiar el estatus', 'Error'); this.getAgreements(); }
          });
        },
        error: () => this.openSnackBar('No se pudo renegociar el convenio', 'Error')
      });
    });
  }

  editarConvenio(c: WaterAgreementModel): void {
    const dialogRef = this.dialog.open(NewConvenioComponent, { width: '900px', data: { convenio: c } });
    dialogRef.afterClosed().subscribe((result: any) => {
      if (result === 3) {
        this.openSnackBar('Convenio actualizado', 'Éxito');
        this.getAgreements();
      } else if (result === 2) {
        this.openSnackBar('Error al actualizar el convenio', 'Error');
      }
    });
  }

  openSnackBar(message: string, action: string): MatSnackBarRef<SimpleSnackBar> {
    return this.snackBar.open(message, action, { duration: 2000 });
  }
}
