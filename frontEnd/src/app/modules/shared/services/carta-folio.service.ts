import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface CartaFolioModel {
  tipo: string;
  folio: number;
  aguaUsuarioId?: number;
  noUsuario?: number;
  nombre?: string;
  domicilio?: string;
  fechaGenerada?: string;
  cancelada: boolean;
  entregada: boolean;
  fechaEntrega?: string;
  tipoEntrega?: string;
  nombreReceptor?: string;
  nombreNotificador?: string;
}

@Injectable({ providedIn: 'root' })
export class CartaFolioService {
  private readonly http = inject(HttpClient);

  buscar(folio: number): Observable<any> {
    return this.http.get(`${environment.apiUrl}/cartaFolio/${folio}`);
  }
}
