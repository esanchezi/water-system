import { Component, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { CartaFolioModel, CartaFolioService } from '../../../shared/services/carta-folio.service';
import { TIPOS_ENTREGA } from '../../../shared/models/AvisoAdeudo.model';

// Busca un folio en todos los tipos de carta: a quién se le generó y si ya
// se entregó (con quién y cuándo).
@Component({
  selector: 'app-buscar-folio',
  templateUrl: './buscar-folio.component.html',
  styleUrls: ['./buscar-folio.component.css']
})
export class BuscarFolioComponent {

  private readonly cartaFolioService = inject(CartaFolioService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly router = inject(Router);

  columnas = ['tipo', 'folio', 'usuario', 'domicilio', 'generada', 'entrega'];
  folio: number | null = null;
  folioBuscado: number | null = null;
  soloEntregadas = false;
  buscando = false;
  buscado = false;
  private encontradas: CartaFolioModel[] = [];
  visibles: CartaFolioModel[] = [];

  buscar(): void {
    if (!this.folio) return;
    this.buscando = true;
    this.folioBuscado = this.folio;
    this.cartaFolioService.buscar(this.folio).subscribe({
      next: (resp: any) => {
        this.buscando = false;
        this.buscado = true;
        const ok = resp.metadata?.[0]?.code === '00' || resp.metadata?.code === '00';
        this.encontradas = ok ? (resp.data || []) : [];
        this.filtrar();
      },
      error: () => {
        this.buscando = false;
        this.snackBar.open('No se pudo buscar el folio', 'Error', { duration: 3000 });
      }
    });
  }

  filtrar(): void {
    this.visibles = this.soloEntregadas ? this.encontradas.filter(c => c.entregada) : this.encontradas;
  }

  etiquetaEntrega(valor?: string): string {
    return TIPOS_ENTREGA.find(t => t.valor === valor)?.etiqueta ?? valor ?? '';
  }

  irADetalleUsuario(aguaUsuarioId?: number): void {
    if (!aguaUsuarioId) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }
}
