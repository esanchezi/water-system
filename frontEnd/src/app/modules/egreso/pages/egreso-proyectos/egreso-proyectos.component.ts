import { Component, EventEmitter, OnInit, Output, inject } from '@angular/core';
import Swal from 'sweetalert2';
import { WaterEgresoGastoListaModel } from 'src/app/modules/shared/models/WaterEgresoGasto.model';
import { ProyectoModel, ProyectoService } from 'src/app/modules/shared/services/proyecto.service';
import { WaterEgresoService } from 'src/app/modules/shared/services/water-egreso.service';

interface ProyectoFila extends ProyectoModel {
  gastos: number; total: number; desde: string; hasta: string;
}

// Catalogo de proyectos con lo gastado en cada uno y cuanto falta por clasificar.
@Component({
  selector: 'app-egreso-proyectos',
  templateUrl: './egreso-proyectos.component.html'
})
export class EgresoProyectosComponent implements OnInit {
  private readonly proyectoService = inject(ProyectoService);
  private readonly egresoService = inject(WaterEgresoService);

  @Output() verGastos = new EventEmitter<string>();

  filas: ProyectoFila[] = [];
  sinProyecto = { gastos: 0, total: 0 };
  conProyecto = { gastos: 0, total: 0 };
  cargando = false;

  editando: ProyectoModel | null = null;

  ngOnInit(): void { this.cargar(); }

  cargar(): void {
    this.cargando = true;
    this.proyectoService.listar().subscribe({
      next: (rp: any) => {
        const proyectos: ProyectoModel[] = rp?.data || [];
        this.egresoService.getTodosLosGastos().subscribe({
          next: (rg: any) => {
            const gastos: WaterEgresoGastoListaModel[] = rg?.data || [];
            this.filas = proyectos.map(p => {
              const g = gastos.filter(x => x.proyectoId === p.proyectoId);
              const fechas = g.map(x => x.fechaPago || '').filter(Boolean).sort();
              return { ...p, gastos: g.length, total: g.reduce((s, x) => s + (x.monto || 0), 0),
                       desde: fechas[0] || '', hasta: fechas[fechas.length - 1] || '' };
            });
            const con = gastos.filter(x => x.proyectoId);
            const sin = gastos.filter(x => !x.proyectoId);
            this.conProyecto = { gastos: con.length, total: con.reduce((s, x) => s + (x.monto || 0), 0) };
            this.sinProyecto = { gastos: sin.length, total: sin.reduce((s, x) => s + (x.monto || 0), 0) };
            this.cargando = false;
          },
          error: () => this.cargando = false
        });
      },
      error: () => this.cargando = false
    });
  }

  get pctClasificado(): number {
    const t = this.conProyecto.total + this.sinProyecto.total;
    return t ? Math.round(this.conProyecto.total / t * 100) : 0;
  }

  nuevo(): void { this.editando = { nombre: '', descripcion: '', terminado: false }; }
  editar(p: ProyectoModel): void { this.editando = { proyectoId: p.proyectoId, nombre: p.nombre, descripcion: p.descripcion, terminado: p.terminado }; }
  cancelar(): void { this.editando = null; }

  guardar(): void {
    const p = this.editando;
    if (!p || !p.nombre.trim()) return;
    const obs = p.proyectoId ? this.proyectoService.actualizar(p.proyectoId, p) : this.proyectoService.crear(p);
    obs.subscribe({ next: () => { this.editando = null; this.cargar(); }, error: (e: any) => console.error(e) });
  }

  eliminar(p: ProyectoFila): void {
    Swal.fire({
      icon: 'warning', title: 'Eliminar proyecto',
      text: p.gastos ? `Sus ${p.gastos} gasto(s) quedan sin proyecto (los gastos no se borran).` : 'El proyecto se elimina.',
      showCancelButton: true, confirmButtonText: 'Eliminar', cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.proyectoService.eliminar(p.proyectoId!).subscribe({ next: () => this.cargar(), error: (e: any) => console.error(e) });
    });
  }

  ver(id: string): void { this.verGastos.emit(id); }
}
