import { Component, inject, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import Swal from 'sweetalert2';
import { HouseService } from 'src/app/modules/shared/services/house.service';
import { NegocioModel, NegocioService } from 'src/app/modules/shared/services/negocio.service';
import { NegocioNuevoComponent } from '../../components/negocio-nuevo/negocio-nuevo.component';

// Detalle de un local o negocio: estado de pago, cuota, datos y ubicacion.
@Component({
  selector: 'app-negocio-details',
  templateUrl: './negocio-details.component.html'
})
export class NegocioDetailsComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly negocioService = inject(NegocioService);
  private readonly houseService = inject(HouseService);

  negocio: NegocioModel | null = null;
  cargando = true;
  center: google.maps.LatLngLiteral = { lat: 21.0447844, lng: -101.5706873 };
  punto: google.maps.LatLngLiteral | null = null;
  enCasa = false;
  private casa: any = null;

  ngOnInit(): void {
    this.route.queryParams.subscribe(p => { if (p['id']) this.cargar(Number(p['id'])); });
  }

  cargar(id: number): void {
    this.cargando = true;
    this.negocioService.porId(id).subscribe({
      next: (r: any) => {
        this.negocio = r?.data?.[0] || null;
        this.cargando = false;
        if (this.negocio) this.ubicar(this.negocio);
      },
      error: () => { this.negocio = null; this.cargando = false; }
    });
  }

  private ubicar(n: NegocioModel): void {
    if (n.lat != null && n.lng != null) {
      this.punto = { lat: Number(n.lat), lng: Number(n.lng) };
      this.center = { ...this.punto };
      this.enCasa = false;
    } else if (n.casaId) {
      this.enCasa = true;
      this.houseService.getWaterHouseById(n.casaId).subscribe((r: any) => {
        this.casa = r?.data?.[0];
        if (this.casa?.lat != null) {
          this.punto = { lat: Number(this.casa.lat), lng: Number(this.casa.lng) };
          this.center = { ...this.punto };
        }
      });
    }
  }

  get estado(): { texto: string; color: string; fondo: string } {
    const n = this.negocio;
    switch (n?.estadoPago) {
      case 'DEBE': return { texto: 'Adeudo $' + Number(n.adeudoResponsable || 0).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }), color: '#c62828', fondo: '#ffcdd2' };
      case 'AL_CORRIENTE': return { texto: 'Al corriente', color: '#2e7d32', fondo: '#c8e6c9' };
      case 'BAJA': return { texto: 'Responsable en baja', color: '#757575', fondo: '#eeeeee' };
      case 'NO_APLICA': return { texto: 'No aplica pago', color: '#616161', fondo: '#eeeeee' };
      default: return { texto: 'Sin usuario asignado', color: '#616161', fondo: '#eeeeee' };
    }
  }

  textoUso(v?: string | null): string {
    return v === 'TIENE_BANO_O_LLAVE' ? 'Tiene baño o llave' : v === 'COMPARTE_USUARIO' ? 'Comparte con el usuario' : v === 'NO_USA' ? 'No usa agua del comité' : '—';
  }

  volver(): void { this.router.navigate(['dashboard/negocioList']); }

  editar(): void {
    const n = this.negocio;
    if (!n) return;
    this.dialog.open(NegocioNuevoComponent, {
      width: '720px', maxWidth: '95vw',
      data: { casaId: n.casaId ?? undefined, casaTexto: n.casaId ? `${n.calleNombre || ''} #${n.casaTexto || ''}`.trim() : '', negocioId: n.negocioId, lat: this.casa?.lat ?? n.lat, lng: this.casa?.lng ?? n.lng, usuarios: [] }
    }).afterClosed().subscribe(ok => { if (ok && n.negocioId) this.cargar(n.negocioId); });
  }

  baja(): void {
    const n = this.negocio;
    if (!n?.negocioId) return;
    Swal.fire({ icon: 'warning', title: 'Dar de baja el local', text: 'Se quita su cuota por nivel. La casa y el usuario no se borran.', showCancelButton: true, confirmButtonText: 'Dar de baja', cancelButtonText: 'Cancelar' })
      .then(res => { if (res.isConfirmed) this.negocioService.desactivar(n.negocioId!).subscribe(() => this.volver()); });
  }

  verCasa(): void {
    const id = this.negocio?.casaId;
    if (!id) return;
    this.houseService.getWaterHouseById(id).subscribe((r: any) => {
      const casa = r?.data?.[0];
      if (casa) this.router.navigate(['dashboard/houseDetails'], { queryParams: { element: JSON.stringify(casa) } });
    });
  }

  verResponsable(): void {
    const id = this.negocio?.aguaUsuarioId;
    if (!id) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], { queryParams: { element: JSON.stringify({ usuarioId: id }) } });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }
}
