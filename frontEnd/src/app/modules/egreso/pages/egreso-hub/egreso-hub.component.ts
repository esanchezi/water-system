import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

// Pantalla unica de Egresos con pestanas, en el orden del proceso:
// 1) capturar gastos del mes, 2) emitir el vale que los junta,
// 3) consultar vales, 4) egresos ligados a usuarios (cortes, etc.).
@Component({
  selector: 'app-egreso-hub',
  templateUrl: './egreso-hub.component.html',
  styleUrls: ['./egreso-hub.component.css']
})
export class EgresoHubComponent {
  private readonly route = inject(ActivatedRoute);

  // 0 Gastos | 1 Vales | 2 Todos | 3 Proyectos | 4 Historial | 5 Por usuario  (?tab=vales|todos|proyectos|historial|usuarios)
  proyectoFiltro = '';

  verGastosProyecto(id: string): void {
    this.proyectoFiltro = id;
    this.pestana = 2;
  }

  pestana = ({ gastos: 0, vales: 1, todos: 2, proyectos: 3, historial: 4, usuarios: 5 } as Record<string, number>)[
    this.route.snapshot.queryParamMap.get('tab') || 'gastos'] ?? 0;
}
