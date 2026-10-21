import { Component, OnInit, ViewChild, inject } from '@angular/core';
import { MatPaginator } from '@angular/material/paginator';
import { MatTableDataSource } from '@angular/material/table';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarRef, SimpleSnackBar } from '@angular/material/snack-bar';
import { WaterAgreementModel } from 'src/app/modules/shared/models/WaterAgreement.model';
import { AgreementService } from 'src/app/modules/shared/services/agreement.service';
import { NewConvenioComponent } from '../../components/new-convenio/new-convenio.component';

@Component({
  selector: 'app-convenio-list',
  templateUrl: './convenio-list.component.html',
  styleUrls: ['./convenio-list.component.css']
})
export class ConvenioListComponent implements OnInit {

  private readonly agreementService = inject(AgreementService);
  private readonly snackBar = inject(MatSnackBar);
  public dialog = inject(MatDialog);

  displayColumns: string[] = ['noFolio', 'fechaStr', 'noUsuario', 'nombreUsuario', 'motivo', 'adeudo', 'fechaCompromisoPagoStr', 'montoCondonadoTotal', 'origen', 'seguimiento', 'estatusConvenio'];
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

  aplicarFiltro(): void {
    const lista = this.filtroSeguimiento
      ? this.todos.filter(c => c.estadoSeguimiento === this.filtroSeguimiento)
      : this.todos;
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

  openSnackBar(message: string, action: string): MatSnackBarRef<SimpleSnackBar> {
    return this.snackBar.open(message, action, { duration: 2000 });
  }
}
