import { Component, inject, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import Swal from 'sweetalert2';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { HouseService } from 'src/app/modules/shared/services/house.service';
import { NegocioModel, NegocioService } from 'src/app/modules/shared/services/negocio.service';
import { NegocioNuevoComponent } from '../../components/negocio-nuevo/negocio-nuevo.component';

// Locales y negocios: todos en una lista con su estado de pago y cuota;
// el detalle y la edicion se abren desde aqui.
@Component({
  selector: 'app-negocio-list',
  templateUrl: './negocio-list.component.html'
})
export class NegocioListComponent implements OnInit {
  private readonly negocioService = inject(NegocioService);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly catalogService = inject(CatalogService);
  private readonly houseService = inject(HouseService);

  todos: NegocioModel[] = [];
  filtrados: NegocioModel[] = [];
  cargando = true;
  busqueda = '';
  estado: '' | 'DEBE' | 'AL_CORRIENTE' | 'SIN_USUARIO' | 'NO_APLICA' = '';
  grupo = '';
  grupos: string[] = [];

  // Pestanas Lista / Mapa y filtros de seccion y calle (igual que en Casas).
  pestana = 0;
  secciones: CatalogOptionModel[] = [];
  private todasLasCalles: CatalogOptionModel[] = [];
  callesDeSeccion: CatalogOptionModel[] = [];
  private zonaPorCalleId = new Map<number, number>();
  seccionSel: number | null = null;
  calleSel: number | null = null;

  ngOnInit(): void {
    this.cargar();
    this.catalogService.getOptionsByClave('SECCIONES_COLONIA').subscribe({
      next: (o) => this.secciones = [...o].sort((a, b) => a.nombre.localeCompare(b.nombre)),
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptions(15).subscribe({
      next: (o) => {
        this.todasLasCalles = [...o].sort((a, b) => a.nombre.localeCompare(b.nombre));
        this.callesDeSeccion = this.todasLasCalles;
        this.zonaPorCalleId = new Map(o.filter(c => c.zonaId != null).map(c => [c.catalogoOpcionesId, c.zonaId as number]));
      },
      error: (e: any) => console.error(e)
    });
  }

  cambiaSeccion(id: number | null): void {
    this.seccionSel = id;
    this.calleSel = null;
    this.callesDeSeccion = id != null ? this.todasLasCalles.filter(c => c.zonaId === id) : this.todasLasCalles;
    this.filtrar();
  }

  limpiarUbicacion(): void {
    this.seccionSel = null; this.calleSel = null;
    this.callesDeSeccion = this.todasLasCalles;
    this.filtrar();
  }

  // Desde el mapa: abre el detalle de la casa.
  abrirCasa(casaId: number): void {
    this.houseService.getWaterHouseById(casaId).subscribe((r: any) => {
      const casa = r?.data?.[0];
      if (casa) this.router.navigate(['dashboard/houseDetails'], { queryParams: { element: JSON.stringify(casa) } });
    });
  }

  cargar(): void {
    this.cargando = true;
    this.negocioService.listar().subscribe({
      next: (r: any) => {
        this.todos = r?.data || [];
        this.grupos = [...new Set(this.todos.map(n => n.cuota?.grupoNombre).filter((g): g is string => !!g))].sort();
        this.filtrar();
        this.cargando = false;
      },
      error: () => { this.todos = []; this.filtrados = []; this.cargando = false; }
    });
  }

  private norm(t: string): string {
    return (t || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  }

  filtrar(): void {
    const q = this.norm(this.busqueda.trim());
    this.filtrados = this.todos.filter(n => {
      if (this.estado === 'DEBE' && n.estadoPago !== 'DEBE') return false;
      if (this.estado === 'AL_CORRIENTE' && n.estadoPago !== 'AL_CORRIENTE') return false;
      if (this.estado === 'SIN_USUARIO' && n.estadoPago !== 'SIN_USUARIO') return false;
      if (this.estado === 'NO_APLICA' && n.estadoPago !== 'NO_APLICA') return false;
      if (this.grupo && n.cuota?.grupoNombre !== this.grupo) return false;
      if (this.calleSel != null && n.calleId !== this.calleSel) return false;
      if (this.seccionSel != null && (n.calleId == null || this.zonaPorCalleId.get(n.calleId) !== this.seccionSel)) return false;
      if (!q) return true;
      return this.norm(`${n.nombre || ''} ${n.usuarioNombre || ''} ${n.calleNombre || ''} ${n.casaTexto || ''} ${n.giroNombre || ''}`).includes(q);
    }).sort((a, b) =>
      // Ordenados por casa: calle, numero, lado; los locales sin casa al final.
      (a.casaId ? 0 : 1) - (b.casaId ? 0 : 1)
      || (a.calleNombre || '').localeCompare(b.calleNombre || '')
      || (a.casaNo ?? 0) - (b.casaNo ?? 0)
      || (a.lado || '').localeCompare(b.lado || '')
      || (a.nombre || '').localeCompare(b.nombre || ''));
  }

  cuenta(e: string): number { return this.todos.filter(n => n.estadoPago === e).length; }

  estadoVista(n: NegocioModel): { texto: string; color: string; fondo: string; fila: string } {
    switch (n.estadoPago) {
      case 'DEBE': return { texto: 'Adeudo $' + Number(n.adeudoResponsable || 0).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }), color: '#c62828', fondo: '#ffebee', fila: '#ffebee' };
      case 'AL_CORRIENTE': return { texto: 'Al corriente', color: '#2e7d32', fondo: '#e8f5e9', fila: '#f1f8f1' };
      case 'BAJA': return { texto: 'Baja', color: '#757575', fondo: '#eeeeee', fila: '#f5f5f5' };
      case 'NO_APLICA': return { texto: 'No aplica pago', color: '#616161', fondo: '#eeeeee', fila: '#f5f5f5' };
      default: return { texto: 'Sin usuario asignado', color: '#616161', fondo: '#eeeeee', fila: '#f5f5f5' };
    }
  }

  nivelTexto(n: NegocioModel): string {
    const c = n.cuota;
    if (!c) return '';
    return c.sinServicio ? 'Sin servicio' : c.nivelEspecial ? 'Especial' : 'Nivel ' + c.nivelNombre;
  }

  nuevoSinCasa(): void {
    this.dialog.open(NegocioNuevoComponent, { width: '720px', maxWidth: '95vw', data: { usuarios: [] } })
      .afterClosed().subscribe(ok => { if (ok) this.cargar(); });
  }

  abrir(n: NegocioModel): void {
    this.router.navigate(['dashboard/negocioDetails'], { queryParams: { id: n.negocioId } });
  }

  editar(n: NegocioModel, ev?: Event): void {
    ev?.stopPropagation();
    this.dialog.open(NegocioNuevoComponent, {
      width: '720px', maxWidth: '95vw',
      data: { casaId: n.casaId ?? undefined, casaTexto: n.casaId ? `${n.calleNombre || ''} #${n.casaTexto || ''}`.trim() : '', negocioId: n.negocioId, usuarios: [] }
    }).afterClosed().subscribe(ok => { if (ok) this.cargar(); });
  }

  baja(n: NegocioModel, ev?: Event): void {
    ev?.stopPropagation();
    Swal.fire({ icon: 'warning', title: 'Dar de baja el local', text: 'Se quita su cuota por nivel. La casa y el usuario no se borran.', showCancelButton: true, confirmButtonText: 'Dar de baja', cancelButtonText: 'Cancelar' })
      .then(res => { if (res.isConfirmed) this.negocioService.desactivar(n.negocioId!).subscribe(() => this.cargar()); });
  }
}
