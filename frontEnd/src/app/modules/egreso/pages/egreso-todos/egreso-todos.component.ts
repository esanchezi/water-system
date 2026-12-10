import { Component, Input, OnInit, inject } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import Swal from 'sweetalert2';
import { NewGastoComponent } from '../../components/new-gasto/new-gasto.component';
import { EditarValeComponent } from '../../components/editar-vale/editar-vale.component';
import { WaterEgresoGastoListaModel } from 'src/app/modules/shared/models/WaterEgresoGasto.model';
import { ProyectoModel, ProyectoService } from 'src/app/modules/shared/services/proyecto.service';
import { WaterEgresoService } from 'src/app/modules/shared/services/water-egreso.service';

// Lista de TODOS los gastos (de vales, pendientes y vales de un solo
// pago), con filtros y total de lo filtrado. Solo consulta.
interface ValeGrupo {
  valeId: number; ids: number[]; descripcion: string; folio: string; fecha: string; categoria: string; proveedor: string;
  total: number; directo: boolean; lineas: WaterEgresoGastoListaModel[];
}

@Component({
  selector: 'app-egreso-todos',
  templateUrl: './egreso-todos.component.html'
})
export class EgresoTodosComponent implements OnInit {
  private readonly egresoService = inject(WaterEgresoService);
  private readonly dialog = inject(MatDialog);
  private readonly proyectoService = inject(ProyectoService);

  // Proyecto con el que abre el filtro (viene de la pestana Proyectos).
  @Input() proyectoInicial = '';

  proyectos: ProyectoModel[] = [];
  proyectoFiltro = '';       // '' todos | 'NONE' sin proyecto | id
  proyectoAsignar: number | null = null;
  seleccion = new Set<number>();

  todos: WaterEgresoGastoListaModel[] = [];
  cargando = false;

  anio = '';
  mes = '';
  categoria = '';
  situacion = '';
  texto = '';
  usuarioNo = '';

  pagina = 0;
  tamano = 25;

  readonly meses = ['Enero','Febrero','Marzo','Abril','Mayo','Junio','Julio','Agosto','Septiembre','Octubre','Noviembre','Diciembre'];

  // Listas para los filtros, derivadas de los datos.
  anios: number[] = [];
  categorias: string[] = [];

  // Vista agrupada (memoizada): pendientes de vale arriba y despues cada vale
  // con sus gastos desplegables.
  pendientes: WaterEgresoGastoListaModel[] = [];
  vales: ValeGrupo[] = [];
  abiertos = new Set<number>();

  // Resultado filtrado memoizado (no recalcular en cada ciclo de deteccion).
  filtrados: WaterEgresoGastoListaModel[] = [];
  totalFiltrado = 0;

  ngOnInit(): void {
    this.proyectoFiltro = this.proyectoInicial || '';
    this.proyectoService.listar().subscribe({ next: (r: any) => this.proyectos = r?.data || [], error: (e: any) => console.error(e) });
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.egresoService.getTodosLosGastos().subscribe({
      next: (resp: any) => {
        this.todos = resp?.data || [];
        this.anios = Array.from(new Set(this.todos.map(g => Number((g.fechaPago || '0').slice(0, 4))).filter(a => a > 2000))).sort((a, b) => b - a);
        this.categorias = Array.from(new Set(this.todos.map(g => g.conceptoNombre || 'Sin categoría'))).sort();
        this.cargando = false;
        this.filtrar();
      },
      error: (e: any) => { console.error(e); this.cargando = false; }
    });
  }

  filtrar(): void {
    const q = this.texto.trim().toLowerCase();
    const u = this.usuarioNo.trim();
    this.filtrados = this.todos.filter(g => {
      const f = g.fechaPago || '';
      if (this.anio && f.slice(0, 4) !== this.anio) return false;
      if (this.mes && Number(f.slice(5, 7)) !== Number(this.mes)) return false;
      if (this.categoria && (g.conceptoNombre || 'Sin categoría') !== this.categoria) return false;
      if (this.situacion && g.situacion !== this.situacion) return false;
      if (this.proyectoFiltro === 'NONE' && g.proyectoId) return false;
      if (this.proyectoFiltro && this.proyectoFiltro !== 'NONE' && String(g.proyectoId) !== this.proyectoFiltro) return false;
      if (u && !(g.usuarios || []).some(x => String(x.noUsuario) === u)) return false;
      if (q) {
        const blob = `${g.proveedor || ''} ${g.personaNombre || ''} ${g.descripcion || ''} ${g.valeFolio || ''} ${g.conceptoNombre || ''}`.toLowerCase();
        if (!blob.includes(q)) return false;
      }
      return true;
    });
    this.totalFiltrado = this.filtrados.reduce((s, g) => s + (g.monto || 0), 0);
    this.pagina = 0;
    this.armarGrupos();
  }

  private armarGrupos(): void {
    this.pendientes = this.filtrados.filter(g => g.situacion === 'PENDIENTE');
    const mapa = new Map<number, ValeGrupo>();
    for (const g of this.filtrados) {
      if (g.situacion === 'PENDIENTE' || g.valeId == null) continue;
      let v = mapa.get(g.valeId);
      if (!v) {
        v = { valeId: g.valeId, ids: [], descripcion: '', folio: g.valeFolio || '', fecha: g.fechaPago || '', categoria: g.conceptoNombre || 'Sin categoría',
              proveedor: g.proveedor || g.personaNombre || '', total: 0, directo: g.situacion === 'VALE_DIRECTO', lineas: [] };
        mapa.set(g.valeId, v);
      }
      v.ids.push(g.aguaEgresosId);
      if (!v.descripcion && g.valeDescripcion) v.descripcion = g.valeDescripcion;
      if (!v.proveedor && g.valeProveedor) v.proveedor = g.valeProveedor;
      v.total += g.monto || 0;
      if ((g.fechaPago || '') > v.fecha) v.fecha = g.fechaPago || '';
      if (v.categoria !== (g.conceptoNombre || 'Sin categoría')) v.categoria = 'Varias';
      if (g.situacion === 'EN_VALE') v.lineas.push(g);
    }
    this.vales = Array.from(mapa.values()).sort((a, b) => b.fecha.localeCompare(a.fecha));
  }

  // ---- Seleccion y asignacion en bloque a un proyecto ----
  alternarFila(g: WaterEgresoGastoListaModel): void {
    if (this.seleccion.has(g.aguaEgresosId)) this.seleccion.delete(g.aguaEgresosId); else this.seleccion.add(g.aguaEgresosId);
  }

  valeSeleccionado(v: ValeGrupo): boolean { return v.ids.length > 0 && v.ids.every(i => this.seleccion.has(i)); }

  alternarVale(v: ValeGrupo): void {
    const todos = this.valeSeleccionado(v);
    v.ids.forEach(i => todos ? this.seleccion.delete(i) : this.seleccion.add(i));
  }

  seleccionarFiltrados(): void { this.filtrados.forEach(g => this.seleccion.add(g.aguaEgresosId)); }
  limpiarSeleccion(): void { this.seleccion.clear(); }

  asignarSeleccion(quitar = false): void {
    const ids = Array.from(this.seleccion);
    if (!ids.length || (!quitar && !this.proyectoAsignar)) return;
    this.proyectoService.asignar(quitar ? null : this.proyectoAsignar, ids).subscribe({
      next: () => { this.seleccion.clear(); this.cargar(); },
      error: (e: any) => console.error(e)
    });
  }

  get valesPagina(): ValeGrupo[] {
    return this.vales.slice(this.pagina * this.tamano, (this.pagina + 1) * this.tamano);
  }

  alternar(v: ValeGrupo): void {
    if (this.abiertos.has(v.valeId)) this.abiertos.delete(v.valeId); else this.abiertos.add(v.valeId);
  }

  editarVale(v: ValeGrupo): void {
    this.egresoService.getById(v.valeId).subscribe({
      next: (resp: any) => {
        const vale = resp?.data?.[0];
        if (!vale) return;
        this.dialog.open(EditarValeComponent, { width: '720px', data: { vale } })
          .afterClosed().subscribe((r: any) => { if (r === 1) this.cargar(); });
      },
      error: (e: any) => console.error(e)
    });
  }

  limpiar(): void {
    this.anio = this.mes = this.categoria = this.situacion = this.texto = this.usuarioNo = this.proyectoFiltro = '';
    this.filtrar();
  }

  get hayFiltros(): boolean {
    return !!(this.anio || this.mes || this.categoria || this.situacion || this.texto || this.usuarioNo || this.proyectoFiltro);
  }

  get pagina_(): WaterEgresoGastoListaModel[] {
    return this.filtrados.slice(this.pagina * this.tamano, (this.pagina + 1) * this.tamano);
  }

  cambioPagina(e: PageEvent): void {
    this.pagina = e.pageIndex;
    this.tamano = e.pageSize;
  }

  // Editar: un gasto (pendiente o dentro de un vale) abre el formulario de gasto;
  // un vale de un solo pago abre la edicion del vale.
  editar(g: WaterEgresoGastoListaModel): void {
    if (g.situacion === 'VALE_DIRECTO') {
      this.egresoService.getById(g.aguaEgresosId).subscribe({
        next: (resp: any) => {
          const vale = resp?.data?.[0];
          if (!vale) return;
          this.dialog.open(EditarValeComponent, { width: '720px', data: { vale } })
            .afterClosed().subscribe((r: any) => { if (r === 1) this.cargar(); });
        },
        error: (e: any) => console.error(e)
      });
      return;
    }
    const gasto: any = {
      aguaEgresosId: g.aguaEgresosId, fechaPago: g.fechaPago, conceptoId: g.conceptoId, monto: g.monto,
      proveedor: g.proveedor, personaId: g.personaId, descripcion: g.descripcion,
      tipoComprobanteId: g.tipoComprobanteId, usuarios: g.usuarios
    };
    this.dialog.open(NewGastoComponent, { width: '700px', data: { gasto } })
      .afterClosed().subscribe((r: any) => { if (r === 1) this.cargar(); });
  }

  quitar(g: WaterEgresoGastoListaModel): void {
    if (g.situacion === 'VALE_DIRECTO') {
      Swal.fire({ icon: 'info', title: 'Es un vale de un solo pago', text: 'Para quitarlo, desactívalo desde la pestaña Vales.', confirmButtonText: 'Entendido' });
      return;
    }
    Swal.fire({
      icon: 'warning', title: 'Quitar gasto',
      text: g.situacion === 'EN_VALE' ? 'El gasto sale del vale y el total del vale se recalcula.' : 'El gasto pendiente se quita de la lista.',
      showCancelButton: true, confirmButtonText: 'Quitar', cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.egresoService.desactivarGasto(g.aguaEgresosId).subscribe({ next: () => this.cargar(), error: (e: any) => console.error(e) });
    });
  }

  situacionLabel(g: WaterEgresoGastoListaModel): string {
    if (g.situacion === 'PENDIENTE') return 'Pendiente de vale';
    return g.valeFolio ? `Vale ${g.valeFolio}` : 'Vale sin folio';
  }
}
