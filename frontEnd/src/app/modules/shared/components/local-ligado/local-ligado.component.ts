import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges, inject } from '@angular/core';
import { Router } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { NegocioModel, NegocioService } from '../../services/negocio.service';
import { NegocioNuevoComponent } from 'src/app/modules/house/components/negocio-nuevo/negocio-nuevo.component';

// Tarjeta del local de un usuario (un usuario, maximo un local): muestra su
// nivel y cuota con acceso al detalle, o permite crearlo. Reutilizable en la
// ficha del usuario, la de casa o donde se necesite.
@Component({
  selector: 'app-local-ligado',
  templateUrl: './local-ligado.component.html',
  styleUrls: ['./local-ligado.component.css']
})
export class LocalLigadoComponent implements OnChanges {
  private readonly negocioService = inject(NegocioService);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);

  @Input() aguaUsuarioId: number | null = null;
  // El N° de usuario llega como numero o texto segun el modelo de origen.
  @Input() noUsuario: number | string | null = null;
  @Input() nombreUsuario = '';
  @Input() alias: string | null = null;
  // Casa donde se crea el local; sin ella el local necesita su punto en el mapa.
  @Input() casaId: number | null = null;
  @Output() localCambio = new EventEmitter<NegocioModel | null>();

  local: NegocioModel | null = null;

  ngOnChanges(c: SimpleChanges): void {
    if (c['aguaUsuarioId']) this.cargar();
  }

  // Se llama tambien desde fuera (ej. despues de guardar el uso del usuario).
  recargar(): void { this.cargar(); }

  private cargar(): void {
    if (!this.aguaUsuarioId) { this.local = null; return; }
    const id = this.aguaUsuarioId;
    this.negocioService.listar().subscribe({
      next: (r: any) => {
        this.local = (r?.data || []).find((n: NegocioModel) => n.aguaUsuarioId === id) || null;
        this.localCambio.emit(this.local);
      },
      error: () => this.local = null
    });
  }

  // El nivel sale del giro, donde se vende y la ocupacion DEL USUARIO: si falta algo no hay nivel.
  get faltanDatos(): boolean { return !!this.local?.cuota?.faltaInformacion; }

  get nivelTexto(): string {
    const c = this.local?.cuota;
    if (!c || c.faltaInformacion) return '';
    return c.sinServicio ? 'Sin servicio' : c.nivelEspecial ? 'Especial' : 'Nivel ' + c.nivelNombre;
  }

  abrir(): void {
    if (!this.local?.negocioId) return;
    this.router.navigate(['dashboard/negocioDetails'], { queryParams: { id: this.local.negocioId } });
  }

  crear(): void {
    if (!this.aguaUsuarioId) return;
    this.dialog.open(NegocioNuevoComponent, {
      width: '720px', maxWidth: '95vw',
      data: {
        casaId: this.casaId ?? undefined,
        casaTexto: '',
        usuarioInicial: { aguaUsuarioId: this.aguaUsuarioId, noUsuario: Number(this.noUsuario) || 0, nombre: this.nombreUsuario },
        nombreInicial: this.alias || this.nombreUsuario,
        usuarios: []
      }
    }).afterClosed().subscribe(ok => { if (ok) this.cargar(); });
  }
}
