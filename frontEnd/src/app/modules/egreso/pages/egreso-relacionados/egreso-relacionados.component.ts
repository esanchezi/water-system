import { Component, OnInit, inject } from '@angular/core';
import { Router } from '@angular/router';
import { MOTIVOS_EGRESO_USUARIO, WaterEgresoRelacionadoModel } from 'src/app/modules/shared/models/WaterEgresoGasto.model';
import { WaterEgresoService } from 'src/app/modules/shared/services/water-egreso.service';

// Egresos ligados a usuarios (ej. cortes pagados a Brandy): por mes y motivo,
// con totales. Solo es consulta, no modifica nada.
@Component({
  selector: 'app-egreso-relacionados',
  templateUrl: './egreso-relacionados.component.html'
})
export class EgresoRelacionadosComponent implements OnInit {
  private readonly egresoService = inject(WaterEgresoService);
  private readonly router = inject(Router);

  readonly motivos = MOTIVOS_EGRESO_USUARIO;
  desde = '';
  hasta = '';
  motivo = '';
  filas: WaterEgresoRelacionadoModel[] = [];
  cargando = false;

  ngOnInit(): void {
    // Por default, el mes en curso.
    const hoy = new Date();
    const y = hoy.getFullYear();
    const m = String(hoy.getMonth() + 1).padStart(2, '0');
    this.desde = `${y}-${m}-01`;
    this.hasta = `${y}-${m}-${String(new Date(y, hoy.getMonth() + 1, 0).getDate()).padStart(2, '0')}`;
    this.motivo = 'CORTE';
    this.buscar();
  }

  buscar(): void {
    this.cargando = true;
    this.egresoService.getRelacionados({ desde: this.desde, hasta: this.hasta, motivo: this.motivo }).subscribe({
      next: (resp: any) => { this.filas = resp?.data || []; this.cargando = false; },
      error: (e: any) => { console.error(e); this.cargando = false; }
    });
  }

  get totalGastos(): number { return this.filas.reduce((s, f) => s + (f.monto || 0), 0); }
  get totalUsuarios(): number { return this.filas.reduce((s, f) => s + f.usuarios.length, 0); }

  motivoLabel(m?: string): string { return this.motivos.find(x => x.value === m)?.label || (m || ''); }

  verUsuario(aguaUsuarioId: number): void {
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }
}
