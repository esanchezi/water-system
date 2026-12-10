import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export type TipoPunto = 'ESCUELA' | 'POZO' | 'TEMPLO' | 'JARDIN';

export interface PuntoReferenciaModel {
  puntoId?: number;
  tipo: TipoPunto;
  nombre?: string;
  lat: number;
  lng: number;
}

// Puntos de referencia del mapa (agua_punto_referencia): escuela, pozo, templo, jardin.
@Injectable({ providedIn: 'root' })
export class PuntoReferenciaService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/puntoReferencia`;

  listar(): Observable<any> { return this.http.get(this.baseUrl); }
  crear(p: Partial<PuntoReferenciaModel>): Observable<any> { return this.http.post(this.baseUrl, p); }
  actualizar(id: number, p: Partial<PuntoReferenciaModel>): Observable<any> { return this.http.put(`${this.baseUrl}/${id}`, p); }
  eliminar(id: number): Observable<any> { return this.http.put(`${this.baseUrl}/${id}/deactivate`, {}); }
}
