import { Component, inject, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import Swal from 'sweetalert2';
import { FeeService } from 'src/app/modules/shared/services/fee.service';

interface CuotaPendiente {
  cuotaId: number;
  nombre: string;
  usuarios: number;
  ultimoAnio?: number | null;
  ultimoMonto?: number | null;
  esNivel: boolean;
  // Captura
  monto: number | null;
  incluir: boolean;
}

// Apertura de año: el adeudo, los avisos y los deudores usan el monto de la
// cuota del año exacto; una cuota sin monto del año nuevo no genera adeudo.
// Aqui se mantiene (o cambia) el monto de cada cuota que se ocupa.
@Component({
  selector: 'app-cuota-anio',
  templateUrl: './cuota-anio.component.html'
})
export class CuotaAnioComponent implements OnInit {
  private readonly feeService = inject(FeeService);

  anio = new Date().getFullYear();
  anios: number[] = [];
  filas: CuotaPendiente[] = [];
  cargando = true;
  guardando = false;

  private readonly route = inject(ActivatedRoute);

  ngOnInit(): void {
    const hoy = new Date().getFullYear();
    this.anios = [hoy, hoy + 1];
    // Desde la alerta de inicio llega con el año a configurar.
    const pedido = Number(this.route.snapshot.queryParamMap.get('anio'));
    if (this.anios.includes(pedido)) this.anio = pedido;
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.feeService.pendientesAnio(this.anio).subscribe({
      next: (r: any) => {
        this.filas = (r?.data || []).map((d: any) => ({
          ...d,
          monto: d.ultimoMonto ?? null,
          incluir: d.ultimoMonto != null
        }));
        this.cargando = false;
      },
      error: () => { this.filas = []; this.cargando = false; }
    });
  }

  get seleccionadas(): CuotaPendiente[] { return this.filas.filter(f => f.incluir && f.monto != null && f.monto >= 0); }

  mantenerTodas(): void {
    this.filas.forEach(f => { f.monto = f.ultimoMonto ?? f.monto; f.incluir = f.monto != null; });
  }

  guardar(): void {
    const items = this.seleccionadas.map(f => ({ cuotaId: f.cuotaId, monto: f.monto as number }));
    if (!items.length) return;
    Swal.fire({
      icon: 'question', title: `Guardar montos del ${this.anio}`,
      text: `Se registrará el monto del ${this.anio} de ${items.length} cuota(s). Desde ese momento generan adeudo del año.`,
      showCancelButton: true, confirmButtonText: 'Guardar', cancelButtonText: 'Cancelar'
    }).then(res => {
      if (!res.isConfirmed) return;
      this.guardando = true;
      this.feeService.aplicarAnio(this.anio, items).subscribe({
        next: (r: any) => {
          this.guardando = false;
          if (r?.metadata?.[0]?.code === '00') { this.cargar(); }
          else Swal.fire({ icon: 'error', title: 'No se pudo guardar', text: r?.metadata?.[0]?.date || 'Intenta de nuevo' });
        },
        error: () => { this.guardando = false; Swal.fire({ icon: 'error', title: 'Error', text: 'Ocurrió un problema al guardar.' }); }
      });
    });
  }
}
