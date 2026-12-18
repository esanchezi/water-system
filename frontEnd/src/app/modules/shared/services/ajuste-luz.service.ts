import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';
import { CondonacionLuzCreateModel } from '../models/AjusteLuz.model';

const BASE_CONDONACION = `${environment.apiUrl}/condonacionLuz`;
const BASE_CORTE = `${environment.apiUrl}/corteUsuario`;

// Condonaciones de luz y cortes del servicio de un usuario.
@Injectable({
  providedIn: 'root'
})
export class AjusteLuzService {

  private readonly http = inject(HttpClient);

  condonaciones(noUser: any): Observable<any> {
    return this.http.get(`${BASE_CONDONACION}/${noUser}`);
  }

  crearCondonacion(aguaUsuarioId: number, body: CondonacionLuzCreateModel): Observable<any> {
    return this.http.post(`${BASE_CONDONACION}/${aguaUsuarioId}`, body);
  }

  bajaCondonacion(condonacionId: number): Observable<any> {
    return this.http.put(`${BASE_CONDONACION}/${condonacionId}/deactivate`, {});
  }

  cortes(noUser: any): Observable<any> {
    return this.http.get(`${BASE_CORTE}/${noUser}`);
  }

  crearCorte(aguaUsuarioId: number, body: { fechaCorte: string; motivo?: string }): Observable<any> {
    return this.http.post(`${BASE_CORTE}/${aguaUsuarioId}`, body);
  }

  reconectar(corteId: number, fechaReconexion: string): Observable<any> {
    return this.http.put(`${BASE_CORTE}/${corteId}/reconectar`, { fechaReconexion });
  }

  bajaCorte(corteId: number): Observable<any> {
    return this.http.put(`${BASE_CORTE}/${corteId}/deactivate`, {});
  }
}
