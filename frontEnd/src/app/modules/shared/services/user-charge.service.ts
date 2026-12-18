import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

const BASE = `${environment.apiUrl}/waterUserCharge`;

@Injectable({
  providedIn: 'root'
})
export class UserChargeService {

  private readonly http = inject(HttpClient);

  getChargesByUser(noUser: any): Observable<any> {
    return this.http.get(`${BASE}/${noUser}`);
  }

  getPendientesByUser(noUser: any): Observable<any> {
    return this.http.get(`${BASE}/${noUser}/pendientes`);
  }

  saveCharge(body: any): Observable<any> {
    return this.http.post(`${BASE}/`, body);
  }

  // Registra un abono (parcial o total) de un cargo ya existente.
  addPayment(aguaUsuarioCargoId: number, body: any): Observable<any> {
    return this.http.post(`${BASE}/${aguaUsuarioCargoId}/pagos`, body);
  }

  // Condona (total o parcial) el saldo de un cargo; observaciones obligatorias.
  addWaiver(aguaUsuarioCargoId: number, body: { monto: number | null; observaciones: string }): Observable<any> {
    return this.http.post(`${BASE}/${aguaUsuarioCargoId}/condonaciones`, body);
  }

  deactivateWaiver(condonacionId: number): Observable<any> {
    return this.http.put(`${BASE}/condonaciones/${condonacionId}/deactivate`, {});
  }

  // Todos los cargos (multas, recargos, etc.) de todos los usuarios de un
  // grupo -- para verlos juntos sin entrar usuario por usuario.
  getChargesByGrupo(grupoId: number): Observable<any> {
    return this.http.get(`${BASE}/grupo/${grupoId}`);
  }
}
