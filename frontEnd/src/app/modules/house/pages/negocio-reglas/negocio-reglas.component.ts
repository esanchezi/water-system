import { Component, inject, OnInit } from '@angular/core';
import Swal from 'sweetalert2';
import { NegocioService } from 'src/app/modules/shared/services/negocio.service';

// Administración de la cuota de negocios: monto mensual de cada nivel y la
// regla que decide el nivel (grupo + frecuencia + tamaño -> rentado / usuario).
@Component({
  selector: 'app-negocio-reglas',
  templateUrl: './negocio-reglas.component.html'
})
export class NegocioReglasComponent implements OnInit {
  private readonly negocioService = inject(NegocioService);

  niveles: any[] = [];
  reglas: any[] = [];
  cargando = true;

  ngOnInit(): void { this.cargar(); }

  cargar(): void {
    this.cargando = true;
    this.negocioService.niveles().subscribe({
      next: (r: any) => {
        const data: any[] = r?.data || [];
        const vig = Math.max(0, ...data.map(x => x.vigencia || 0));
        this.niveles = data.filter(x => x.vigencia === vig);
      },
      error: () => this.niveles = []
    });
    this.negocioService.reglas().subscribe({
      next: (r: any) => {
        this.reglas = [...(r?.data || [])].sort((a, b) =>
          (a.grupo?.nombre || '').localeCompare(b.grupo?.nombre || ''));
        this.cargando = false;
      },
      error: () => { this.reglas = []; this.cargando = false; }
    });
  }

  etiquetaNivel(n: any): string {
    return n?.nombre === 'E' ? 'Especial' : `Nivel ${n?.nombre}`;
  }

  frecuenciaTexto(f: string): string {
    return f === 'DIARIO' ? 'Abre diario' : f === 'NO_DIARIO' ? 'No abre diario' : '—';
  }

  tamanoTexto(t: string): string {
    return t === 'CHICO' ? 'Chico' : t === 'GRANDE' ? 'Grande' : '—';
  }

  guardarMonto(n: any): void {
    const v = n.montoMensual === '' || n.montoMensual == null ? null : Number(n.montoMensual);
    this.negocioService.actualizarNivel(n.nivelCuotaMontoId, v).subscribe({
      next: () => Swal.fire({ icon: 'success', title: 'Monto actualizado', timer: 1200, showConfirmButton: false }),
      error: () => Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo guardar el monto.', confirmButtonText: 'Cerrar' })
    });
  }

  cambiarRegla(r: any, campo: 'nivelRentado' | 'nivelUsuario', nivelId: number): void {
    const body = campo === 'nivelRentado' ? { nivelRentadoId: nivelId } : { nivelUsuarioId: nivelId };
    this.negocioService.actualizarRegla(r.reglaId, body).subscribe({
      next: () => Swal.fire({ icon: 'success', title: 'Regla actualizada', timer: 1200, showConfirmButton: false }),
      error: () => { Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo guardar la regla.', confirmButtonText: 'Cerrar' }); this.cargar(); }
    });
  }
}
