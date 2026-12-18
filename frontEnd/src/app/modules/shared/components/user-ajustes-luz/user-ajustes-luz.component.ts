import { Component, Input, OnChanges, inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import {
  CondonacionLuzModel, CorteUsuarioModel, ETIQUETA_MOTIVO_CONDONACION, ETIQUETA_TIPO_CONDONACION,
  MotivoCondonacion, TipoCondonacion
} from '../../models/AjusteLuz.model';
import { AjusteLuzService } from '../../services/ajuste-luz.service';

// Panel de la ficha del usuario: cortes del servicio y condonaciones de luz.
//  - Corte: desde el mes siguiente no se calcula cuota (el año del corte se cobra
//    proporcional a los meses transcurridos) y la deuda anterior queda congelada.
//  - Condonación: año completo, algunos meses o un monto; el año queda como
//    "condonado" (no como pagado).
// Lo mínimo que necesita del usuario (sirve tanto el modelo de listado como el de detalle).
export interface UsuarioAjusteLuz {
  noUsuario: number | string;
  aguaUsuarioId: number;
  esNegocio?: boolean;
  localRentadoPorUsuario?: boolean;
}

@Component({
  selector: 'app-user-ajustes-luz',
  templateUrl: './user-ajustes-luz.component.html',
  styles: [`
    .tabla-ajustes { width: 100%; border-collapse: collapse; margin: 8px 0 16px; }
    .tabla-ajustes th, .tabla-ajustes td { text-align: left; padding: 6px 10px; border-bottom: 1px solid rgba(0,0,0,.12); }
  `]
})
export class UserAjustesLuzComponent implements OnChanges {

  @Input() usuario!: UsuarioAjusteLuz;

  private readonly fb = inject(FormBuilder);
  private readonly service = inject(AjusteLuzService);
  private readonly snackBar = inject(MatSnackBar);

  condonaciones: CondonacionLuzModel[] = [];
  cortes: CorteUsuarioModel[] = [];
  reconexion: { [corteId: number]: string } = {};

  readonly etiquetaTipo = ETIQUETA_TIPO_CONDONACION;
  readonly etiquetaMotivo = ETIQUETA_MOTIVO_CONDONACION;
  readonly tipos = Object.keys(ETIQUETA_TIPO_CONDONACION) as TipoCondonacion[];
  readonly motivos = Object.keys(ETIQUETA_MOTIVO_CONDONACION) as MotivoCondonacion[];

  formCondonacion = this.fb.group({
    anio: [new Date().getFullYear(), [Validators.required, Validators.min(2000)]],
    tipo: ['ANIO_COMPLETO' as TipoCondonacion, Validators.required],
    meses: [null as number | null],
    monto: [null as number | null],
    motivo: ['OTRO' as MotivoCondonacion, Validators.required],
    observaciones: ['']
  });

  formCorte = this.fb.group({
    fechaCorte: ['', Validators.required],
    motivo: ['']
  });

  ngOnChanges(): void {
    if (this.usuario?.noUsuario) this.cargar();
  }

  // "Negocio sin renta" solo aplica a negocios cuyo local no se renta.
  get aplicaNegocioSinRenta(): boolean {
    return !!this.usuario?.esNegocio && !this.usuario?.localRentadoPorUsuario;
  }

  get tipoElegido(): TipoCondonacion {
    return this.formCondonacion.value.tipo as TipoCondonacion;
  }

  get puedeGuardarCondonacion(): boolean {
    const f = this.formCondonacion.value;
    if (this.formCondonacion.invalid) return false;
    if (f.tipo === 'MESES') return !!f.meses && f.meses >= 1 && f.meses <= 12;
    if (f.tipo === 'MONTO') return !!f.monto && f.monto > 0;
    return true;
  }

  get corteAbierto(): boolean {
    return this.cortes.some(c => c.estatus === 1 && !c.fechaReconexion);
  }

  textoCondonado(c: CondonacionLuzModel): string {
    if (c.tipo === 'MESES') return `${c.meses} mes${c.meses === 1 ? '' : 'es'}`;
    if (c.tipo === 'MONTO') return `$${c.monto}`;
    return 'Todo el año';
  }

  cargar(): void {
    const noUsuario = this.usuario.noUsuario;
    this.service.condonaciones(noUsuario).subscribe({
      next: (r: any) => this.condonaciones = r?.data ?? [],
      error: () => this.snackBar.open('No se pudieron cargar las condonaciones', 'OK', { duration: 3000 })
    });
    this.service.cortes(noUsuario).subscribe({
      next: (r: any) => this.cortes = r?.data ?? [],
      error: () => this.snackBar.open('No se pudieron cargar los cortes', 'OK', { duration: 3000 })
    });
  }

  guardarCondonacion(): void {
    if (!this.puedeGuardarCondonacion) return;
    const f = this.formCondonacion.value;
    this.service.crearCondonacion(this.usuario.aguaUsuarioId, {
      anio: Number(f.anio),
      tipo: f.tipo as TipoCondonacion,
      meses: f.tipo === 'MESES' ? Number(f.meses) : null,
      monto: f.tipo === 'MONTO' ? Number(f.monto) : null,
      motivo: f.motivo as MotivoCondonacion,
      observaciones: f.observaciones || undefined
    }).subscribe({
      next: (r: any) => {
        this.condonaciones = r?.data ?? [];
        this.formCondonacion.patchValue({ meses: null, monto: null, observaciones: '' });
        this.snackBar.open('Condonación registrada', 'OK', { duration: 3000 });
      },
      error: (e) => this.snackBar.open(e?.error?.metadata?.[0]?.description || 'No se pudo registrar la condonación', 'OK', { duration: 4000 })
    });
  }

  bajaCondonacion(c: CondonacionLuzModel): void {
    if (!confirm(`¿Dar de baja la condonación de ${c.anio}? El año volverá a generar adeudo.`)) return;
    this.service.bajaCondonacion(c.condonacionId).subscribe({
      next: (r: any) => this.condonaciones = r?.data ?? [],
      error: () => this.snackBar.open('No se pudo dar de baja', 'OK', { duration: 3000 })
    });
  }

  guardarCorte(): void {
    if (this.formCorte.invalid) return;
    const f = this.formCorte.value;
    this.service.crearCorte(this.usuario.aguaUsuarioId, { fechaCorte: f.fechaCorte as string, motivo: f.motivo || undefined }).subscribe({
      next: (r: any) => {
        this.cortes = r?.data ?? [];
        this.formCorte.reset({ fechaCorte: '', motivo: '' });
        this.snackBar.open('Corte registrado', 'OK', { duration: 3000 });
      },
      error: (e) => this.snackBar.open(e?.error?.metadata?.[0]?.description || 'No se pudo registrar el corte', 'OK', { duration: 4000 })
    });
  }

  reconectar(c: CorteUsuarioModel): void {
    const fecha = this.reconexion[c.corteId];
    if (!fecha) return;
    this.service.reconectar(c.corteId, fecha).subscribe({
      next: (r: any) => this.cortes = r?.data ?? [],
      error: (e) => this.snackBar.open(e?.error?.metadata?.[0]?.description || 'No se pudo registrar la reconexión', 'OK', { duration: 4000 })
    });
  }

  bajaCorte(c: CorteUsuarioModel): void {
    if (!confirm('¿Dar de baja este corte? Se volverá a calcular la cuota de esos meses.')) return;
    this.service.bajaCorte(c.corteId).subscribe({
      next: (r: any) => this.cortes = r?.data ?? [],
      error: () => this.snackBar.open('No se pudo dar de baja', 'OK', { duration: 3000 })
    });
  }
}
