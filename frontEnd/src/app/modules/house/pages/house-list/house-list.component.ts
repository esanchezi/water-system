import { Component, inject, OnInit, ViewChild } from '@angular/core';
import { MatPaginator } from '@angular/material/paginator';
import { MatTableDataSource } from '@angular/material/table';
import { ActivatedRoute, Router } from '@angular/router';
import { WaterHouseModel } from 'src/app/modules/shared/models/WaterUser.model';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { HouseService } from 'src/app/modules/shared/services/house.service';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { MatDialog } from '@angular/material/dialog';
import { PreregistroUsuarioService } from 'src/app/modules/shared/services/preregistro-usuario.service';
import { HouseNewComponent } from '../house-new/house-new.component';

@Component({
  selector: 'app-house-list',
  templateUrl: './house-list.component.html',
  styleUrls: ['./house-list.component.css']
})
export class HouseListComponent implements OnInit {

  private readonly router        = inject(Router);
  private readonly route         = inject(ActivatedRoute);
  private readonly houseService  = inject(HouseService);
  private readonly catalogService = inject(CatalogService);
  private readonly dialog        = inject(MatDialog);
  private readonly preregistroService = inject(PreregistroUsuarioService);
  // Preregistrados (personas reportadas sin alta) por casa, solo pendientes.
  preregistrosPorCasa = new Map<number, any[]>();

  preregistros(casaId: number): any[] { return this.preregistrosPorCasa.get(casaId) || []; }

  private cargarPreregistros(): void {
    this.preregistroService.getAll().subscribe({
      next: (resp: any) => {
        const m = new Map<number, any[]>();
        for (const p of (resp?.data || [])) {
          if (p.estatus !== 1) continue;
          const l = m.get(p.casaId) || [];
          l.push(p);
          m.set(p.casaId, l);
        }
        this.preregistrosPorCasa = m;
      },
      error: (e: any) => console.error(e)
    });
  }

  // 0 = Lista, 1 = Mapa
  pestana = 0;

  filters = { calleId: '', seccionId: '', lado: '', nombre: '', casaNo: '' };
  // Para que los <mat-select> de Sección/Calle reflejen visualmente el
  // reset cuando se vuelve a elegir "Todas" en Sección (sin esto, el
  // mat-select se queda mostrando la calle elegida antes aunque el filtro
  // interno sí se haya limpiado).
  seccionSeleccionada: number | null = null;
  calleSeleccionada: number | null = null;

  readonly lados = [
    { value: 'D', label: 'Derecho' },
    { value: 'I', label: 'Izquierdo' }
  ];

  secciones: CatalogOptionModel[] = [];
  private todasLasCalles: CatalogOptionModel[] = [];
  callesDeSeccion: CatalogOptionModel[] = [];
  // Para poder filtrar la tabla por sección aunque no se elija una calle
  // en particular (calleId -> zonaId de esa calle).
  private zonaPorCalleId = new Map<number, number>();

  displayColumns: string[] = ['casaId', 'calleId', 'casaNo', 'lado', 'nombre', 'usuarios', 'actions'];
  // Casas con su lista de usuarios desplegada (debajo de la fila).
  expandidas = new Set<number>();
  esDetalle = (_index: number, row: WaterHouseModel): boolean => this.expandidas.has(row.casaId);

  toggleUsuarios(casa: WaterHouseModel): void {
    if (this.expandidas.has(casa.casaId)) {
      this.expandidas.delete(casa.casaId);
    } else {
      this.expandidas.add(casa.casaId);
    }
    // Se vuelve a evaluar qué filas muestran detalle.
    this.dataSource.data = [...this.dataSource.data];
  }

  // Muestra/oculta los usuarios de todas las casas de la página actual.
  get todasExpandidas(): boolean {
    const visibles = this.dataSource.filteredData;
    return visibles.length > 0 && visibles.every(c => this.expandidas.has(c.casaId));
  }

  toggleTodas(): void {
    const visibles = [...this.dataSource.filteredData];
    const todas = visibles.length > 0 && visibles.every(c => this.expandidas.has(c.casaId));
    visibles.forEach(c => todas ? this.expandidas.delete(c.casaId) : this.expandidas.add(c.casaId));
    this.dataSource.data = [...this.dataSource.data];
  }

  nombreUsuario(u: any): string {
    const p = u?.person;
    return p ? [p.nombre, p.nombre2, p.app, p.apm].filter(Boolean).join(' ') : '';
  }

  // Ficha completa del usuario, en pestaña nueva para no perder esta lista.
  verUsuario(u: any): void {
    if (!u?.aguaUsuarioId) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: u.aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }
  dataSource = new MatTableDataSource<WaterHouseModel>();

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  ngOnInit(): void {
    if (this.route.snapshot.queryParamMap.get('tab') === 'mapa') this.pestana = 1;
    this.getListHouse();
    this.cargarPreregistros();
    this.cargarSeccionesYCalles();
  }

  private cargarSeccionesYCalles(): void {
    this.catalogService.getOptionsByClave('SECCIONES_COLONIA').subscribe({
      next: (opts) => this.secciones = [...opts].sort((a, b) => a.nombre.localeCompare(b.nombre)),
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptions(15).subscribe({
      next: (opts) => {
        this.todasLasCalles = [...opts].sort((a, b) => a.nombre.localeCompare(b.nombre));
        this.callesDeSeccion = this.todasLasCalles;
        this.zonaPorCalleId = new Map(
          opts.filter(c => c.zonaId != null).map(c => [c.catalogoOpcionesId, c.zonaId as number])
        );
      },
      error: (e: any) => console.error(e)
    });
  }

  getListHouse(): void {
    this.houseService.getListWaterHouse().subscribe({
      next: (resp) => this.processListWaterHouseResponse(resp),
      error: (e: any) => console.error(e)
    });
  }

  // Casa abierta en la pestaña Detalle.
  casaSel: WaterHouseModel | null = null;

  edit(element: WaterHouseModel): void {
    this.casaSel = element;
    this.pestana = 2;
  }

  // Desde el mapa: abre la casa en la pestaña Detalle.
  abrirDetalle(casaId: number): void {
    const c = this.dataSource.data.find(x => x.casaId === casaId);
    if (c) { this.edit(c); return; }
    // La casa es nueva (o cambio) y la lista aun no la trae: se recarga y se abre.
    this.houseService.getListWaterHouse().subscribe({
      next: (resp) => {
        this.processListWaterHouseResponse(resp);
        const n = this.dataSource.data.find(x => x.casaId === casaId);
        if (n) this.edit(n);
      },
      error: (e: any) => console.error(e)
    });
  }

  processListWaterHouseResponse(resp: any): void {
    if (resp.metadata.code === '00') {
      const data: WaterHouseModel[] = resp.data;
      this.dataSource = new MatTableDataSource<WaterHouseModel>(data);
      this.dataSource.paginator = this.paginator;
      this.dataSource.filterPredicate = (row: any, filter: string) => {
        const searchTerms = JSON.parse(filter);
        const matchCalle   = !searchTerms.calleId   || String(row.calleId) === String(searchTerms.calleId);
        const matchSeccion = !searchTerms.seccionId ||
          String(this.zonaPorCalleId.get(row.calleId)) === String(searchTerms.seccionId);
        const matchLado    = !searchTerms.lado    || row.lado === searchTerms.lado;
        const matchNombre  = !searchTerms.nombre  || row.nombre?.toLowerCase().includes(searchTerms.nombre);
        const matchCasaNo  = !searchTerms.casaNo  || String(row.casaNo ?? '') === String(searchTerms.casaNo);
        return matchCalle && matchSeccion && matchLado && matchNombre && matchCasaNo;
      };
    }
  }

  addHouse(): void {
    this.dialog.open(HouseNewComponent, {
      width: '1100px',
      maxWidth: '95vw',
    }).afterClosed().subscribe(result => {
      if (result) this.getListHouse();
    });
  }

  applyFilters(): void {
    this.dataSource.filter = JSON.stringify(this.filters);
  }

  // Al elegir Sección se filtra el dropdown de Calle a solo las de esa
  // sección, y también se filtra la tabla por sección (aunque no se elija
  // una calle en particular) para poder ver "todas las casas de La Barca".
  applySeccionFilter(seccionId: number | null): void {
    this.seccionSeleccionada = seccionId;
    this.calleSeleccionada = null;
    this.filters.seccionId = seccionId != null ? String(seccionId) : '';
    this.filters.calleId = '';
    this.callesDeSeccion = seccionId != null
      ? this.todasLasCalles.filter(c => c.zonaId === seccionId)
      : this.todasLasCalles;
    this.applyFilters();
  }

  applyCalleFilter(calleId: number | null): void {
    this.calleSeleccionada = calleId;
    this.filters.calleId = calleId != null ? String(calleId) : '';
    this.applyFilters();
  }

  applyLadoFilter(lado: string | null): void {
    this.filters.lado = lado ?? '';
    this.applyFilters();
  }

  ladoLabel(lado: string): string {
    return this.lados.find(l => l.value === lado)?.label ?? lado ?? '';
  }

  applyCasaNoFilter(event: Event): void {
    this.filters.casaNo = (event.target as HTMLInputElement).value.trim();
    this.applyFilters();
  }

  applyNombreFilter(event: Event): void {
    this.filters.nombre = (event.target as HTMLInputElement).value.trim().toLowerCase();
    this.applyFilters();
  }
}
