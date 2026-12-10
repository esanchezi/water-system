import { Component, Input, OnChanges, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AvisoGeneralEnteradoModel, AvisoGeneralService, MEDIOS_ENTERADO } from '../../../shared/services/aviso-general.service';

// Ficha del usuario: todos los avisos generales y si ya se enteró de cada
// uno (fecha, hoja y renglón de respaldo). Permite registrar el enterado
// eligiendo el aviso, con la hoja y el renglón de la hoja de firmas.
@Component({
  selector: 'app-usuario-avisos-generales',
  templateUrl: './usuario-avisos-generales.component.html'
})
export class UsuarioAvisosGeneralesComponent implements OnChanges {

  @Input() aguaUsuarioId: number | undefined;

  private readonly service = inject(AvisoGeneralService);
  private readonly snackBar = inject(MatSnackBar);

  medios = MEDIOS_ENTERADO;
  columnas = ['titulo', 'estado', 'fecha', 'hoja', 'renglon', 'recibo', 'obs'];
  filas: AvisoGeneralEnteradoModel[] = [];
  cargando = false;

  avisoId: number | null = null;
  fecha = new Date().toISOString().substring(0, 10);
  hojaNo: number | null = null;
  renglonNo: number | null = null;
  medio = 'HOJA_FIRMA';
  folioRecibo: number | null = null;
  comentario = '';

  ngOnChanges(): void {
    this.cargar();
  }

  get pendientes(): AvisoGeneralEnteradoModel[] {
    return this.filas.filter(f => !f.enterado);
  }

  cargar(): void {
    if (!this.aguaUsuarioId) return;
    this.cargando = true;
    this.service.porUsuario(this.aguaUsuarioId).subscribe({
      next: (resp: any) => {
        this.cargando = false;
        this.filas = resp.metadata?.code === '00' ? (resp.data || []) : [];
        if (!this.avisoId && this.pendientes.length > 0) this.avisoId = this.pendientes[0].avisoGeneralId;
      },
      error: () => { this.cargando = false; }
    });
  }

  registrar(): void {
    if (!this.avisoId || !this.aguaUsuarioId) return;
    this.service.registrarEnterado(this.avisoId, {
      aguaUsuarioId: this.aguaUsuarioId, fechaEnterado: this.fecha,
      hojaNo: this.hojaNo, renglonNo: this.renglonNo, medio: this.medio,
      folioRecibo: this.folioRecibo, comentario: this.comentario.trim() || undefined
    }).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.code === '00') {
          this.snackBar.open('Enterado registrado', 'Éxito', { duration: 3000 });
          this.avisoId = null;
          this.folioRecibo = null;
          this.comentario = '';
          this.cargar();
        } else {
          this.snackBar.open(resp.metadata?.detail || 'No se pudo registrar', 'Error', { duration: 4000 });
        }
      },
      error: (e: any) => this.snackBar.open(e?.error?.metadata?.detail || 'No se pudo registrar el enterado', 'Error', { duration: 4000 })
    });
  }
}
