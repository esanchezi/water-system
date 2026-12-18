import { Component, Input, ViewChild, inject } from '@angular/core';
import { MatPaginator } from '@angular/material/paginator';
import { MatTableDataSource } from '@angular/material/table';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ReceiptService } from '../../services/receipt.service';
import { WaterReceiptModel } from '../../models/WaterReceipt.model';
import { WaterUserModel } from '../../models/WaterUser.model';
import { CatalogData, CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { NewReceiptComponent } from 'src/app/modules/receipt/components/new-receipt/new-receipt.component';
import { ReciboTicketComponent } from '../recibo-ticket/recibo-ticket.component';
import { imprimirEnIframe } from '../../utils/imprimir';
import { armarHistorialHtml, ESTILO_HISTORIAL } from './historial-recibos.html';
import { armarEstadoCuentaHtml, ESTILO_ESTADO_CUENTA } from './estado-cuenta.html';
import { catchError, forkJoin, of } from 'rxjs';
import { AjusteLuzService } from '../../services/ajuste-luz.service';

@Component({
  selector: 'app-user-receipt',
  templateUrl: './user-receipt.component.html',
  styleUrls: ['./user-receipt.component.css']
})
export class UserReceiptComponent {
  @Input() usuario!: WaterUserModel;

  filters = {
    concepto: '',
    anio: ''
  };

  displayColumns: string[] = [
    'noFolio', 'fecha', 'concepto', 'total','observaciones',
    'conceptoPayment', 'montoRecibido', 'montoAplicado', 'anio', 'acciones'
  ];

  dataSource = new MatTableDataSource<any>();

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  private readonly receiptService = inject(ReceiptService);
  private readonly ajusteLuzService = inject(AjusteLuzService);
  private readonly dialog = inject(MatDialog);
  private readonly snackBar = inject(MatSnackBar);

  // Abre el mismo formulario de "Agregar recibo" que usa el módulo de
  // Pagos, pero con el usuario ya cargado (se conoce desde esta ficha) --
  // solo falta capturar el folio y el resto del recibo. Ver
  // NewReceiptComponent.usuarioBloqueado.
  agregarRecibo(): void {
    if (!this.usuario) {
      return;
    }
    const persona = this.usuario.person;
    const nombreCompleto = [persona?.nombre, persona?.nombre2, persona?.app, persona?.apm]
      .filter(Boolean).join(' ');
    const dialogRef = this.dialog.open(NewReceiptComponent, {
      width: '1200px',
      data: {
        usuarioPreseleccionado: {
          noUsuario: Number(this.usuario.noUsuario),
          nombreCompleto,
          aguaUsuarioId: this.usuario.aguaUsuarioId
        }
      }
    });

    dialogRef.afterClosed().subscribe((result: any) => {
      if (result === 1) {
        this.snackBar.open('Recibo agregado', 'Éxito', { duration: 3000 });
        this.getReceipt();
      } else if (result === 2) {
        this.snackBar.open('No se pudo guardar el recibo', 'Error', { duration: 3000 });
      }
    });
  }

  // Editar el recibo al que pertenece la fila: abre el mismo formulario de
  // Pagos, prellenado con todo el recibo (folio, fecha, montos aplicados...).
  editarRecibo(row: any): void {
    if (!row?.recibo) return;
    const dialogRef = this.dialog.open(NewReceiptComponent, {
      width: '1200px',
      data: { receipt: row.recibo }
    });

    dialogRef.afterClosed().subscribe((result: any) => {
      if (result === 1) {
        this.snackBar.open('Recibo actualizado', 'Éxito', { duration: 3000 });
        this.getReceipt();
      } else if (result === 2) {
        this.snackBar.open('No se pudo actualizar el recibo', 'Error', { duration: 3000 });
      }
    });
  }

  // Periodo del historial que se imprime en hoja carta: un año o 'todo' (todos
  // los recibos del usuario). Por default, el año en curso.
  periodoHistorial: number | 'todo' = new Date().getFullYear();

  // Años con recibos (más reciente primero) para elegir; siempre incluye el actual.
  get aniosHistorial(): number[] {
    const anios = new Set<number>([new Date().getFullYear()]);
    (this.dataSource.data as any[]).forEach(fila => {
      const a = Number(String(fila.recibo?.fecha || '').substring(0, 4));
      if (a) anios.add(a);
    });
    return [...anios].sort((a, b) => b - a);
  }

  // Hoja carta con los recibos del usuario de ese año, o todos -- el soporte en
  // papel para el expediente, pensado para imprimirse una vez al año.
  imprimirHistorial(): void {
    if (!this.usuario) return;
    const periodo = this.periodoHistorial;
    const recibos = this.recibosDelPeriodo(periodo);
    if (recibos.length === 0) {
      this.snackBar.open(periodo === 'todo' ? 'El usuario no tiene recibos para imprimir' : `No hay recibos de ${periodo} para imprimir`, 'OK', { duration: 3000 });
      return;
    }
    const etiqueta = periodo === 'todo' ? 'completo' : String(periodo);
    imprimirEnIframe(`Historial ${this.usuario.noUsuario} - ${etiqueta}`,
      armarHistorialHtml(this.usuario, periodo === 'todo' ? null : periodo, recibos), ESTILO_HISTORIAL);
  }

  // Estado de cuenta en hoja carta: pagos con fecha por año (según el periodo
  // elegido) y el saldo pendiente de hoy.
  imprimirEstadoCuenta(): void {
    if (!this.usuario) return;
    const periodo = this.periodoHistorial;
    const recibos = this.recibosDelPeriodo(periodo);
    if (recibos.length === 0) {
      this.snackBar.open(periodo === 'todo' ? 'El usuario no tiene pagos para el estado de cuenta' : `No hay pagos de ${periodo} para el estado de cuenta`, 'OK', { duration: 3000 });
      return;
    }
    // Si falla alguna consulta, el documento sale igual (con un aviso en el saldo o
    // sin la sección de condonaciones y cortes).
    forkJoin({
      saldo: this.receiptService.saldoUsuario(Number(this.usuario.noUsuario)).pipe(catchError(() => of(null))),
      condonaciones: this.ajusteLuzService.condonaciones(this.usuario.noUsuario).pipe(catchError(() => of(null))),
      cortes: this.ajusteLuzService.cortes(this.usuario.noUsuario).pipe(catchError(() => of(null)))
    }).subscribe(({ saldo, condonaciones, cortes }) => {
      const etiqueta = periodo === 'todo' ? 'completo' : String(periodo);
      imprimirEnIframe(`Estado de cuenta ${this.usuario.noUsuario} - ${etiqueta}`,
        armarEstadoCuentaHtml(this.usuario, periodo === 'todo' ? null : periodo, recibos, saldo,
          { condonaciones: (condonaciones as any)?.data ?? [], cortes: (cortes as any)?.data ?? [] }),
        ESTILO_HISTORIAL + ESTILO_ESTADO_CUENTA);
    });
  }

  // Recibos únicos del periodo (la tabla trae una fila por línea de pago).
  private recibosDelPeriodo(periodo: number | 'todo'): WaterReceiptModel[] {
    const porId = new Map<number, WaterReceiptModel>();
    (this.dataSource.data as any[]).forEach(fila => {
      const r: WaterReceiptModel = fila.recibo;
      if (r && (periodo === 'todo' || String(r.fecha).substring(0, 4) === String(periodo))) porId.set(r.aguaReciboId, r);
    });
    return [...porId.values()];
  }

  // Vista previa del ticket de 80 mm del recibo de la fila (sale como COPIA).
  reimprimir(row: any): void {
    if (!row?.recibo) return;
    this.dialog.open(ReciboTicketComponent, {
      width: '420px',
      data: { recibo: row.recibo, copia: true }
    });
  }

  getReceipt() {
    if (!this.usuario) return;

    this.receiptService.getReceiptByNoUser(this.usuario.noUsuario)
      .subscribe({
        next: (resp: any) => this.processReceiptResponse(resp)
      });
  }

  private processReceiptResponse(resp: any) {
    const flatData: any[] = [];
    if (resp.metadata[0].code == "00") {
      let listUser = resp.data;

      listUser.forEach((recibo: WaterReceiptModel) => {
        recibo.waterReceiptPayment.forEach(pago => {
          flatData.push({
            ...pago,
            fechaPago: recibo.fecha,
            noFolio: recibo.noFolio,
            conceptoReceipt: recibo.concepto,
            observaciones: recibo.observaciones,
            total: recibo.total,
            waterUser: recibo.waterUser,
            recibo
          });
        });
      });

      this.dataSource = new MatTableDataSource<any>(flatData);
      this.dataSource.paginator = this.paginator;

      this.dataSource.filterPredicate = (data: any, filter: string) => {
        const searchTerms = JSON.parse(filter);
        const matchConcepto = !searchTerms.concepto || data.concepto?.toLowerCase().includes(searchTerms.concepto);
        const matchAnio = !searchTerms.anio || data.anio?.toString().includes(searchTerms.anio);

        return matchConcepto && matchAnio;
      };

      // Recalcular totales al cargar (sin filtro aplicado todavía)
      this.calcularTotales(flatData);
    }
  }

  applyFilters(): void {
    this.dataSource.filter = JSON.stringify(this.filters);
    // Los totales deben reflejar solo lo que está visible según los filtros activos
    this.calcularTotales(this.dataSource.filteredData);
  }

  // Total al pie de la tabla — se recalcula con cada filtro para ver
  // fácilmente lo aportado por el usuario según lo que esté visible.
  // Solo "Monto Aplicado": el total de "Monto Recibido" se quitó porque
  // puede confundir (un mismo recibo puede aplicarse a varios conceptos).
  totalMontoAplicado = 0;

  private calcularTotales(rows: any[]): void {
    this.totalMontoAplicado = rows.reduce((acc, r) => acc + (Number(r.montoAplicado) || 0), 0);
  }

  applyAnioFilter(event: Event): void {
    this.filters.anio = (event.target as HTMLInputElement).value.trim().toLowerCase();
    this.applyFilters();
  }

  applyConceptoFilter(event: Event): void {
    this.filters.concepto = (event.target as HTMLInputElement).value.trim().toLowerCase();
    this.applyFilters();
  }
}