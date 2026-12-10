import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

const BASE = `${environment.apiUrl}/waterAgreement`;

@Injectable({
  providedIn: 'root'
})
export class AgreementService {

  private readonly http = inject(HttpClient);

  getAll(): Observable<any> {
    return this.http.get(`${BASE}/`);
  }

  getByNoUser(noUser: any): Observable<any> {
    return this.http.get(`${BASE}/${noUser}`);
  }

  // Estatus manual del convenio (Activo / Cumplido / Incumplido / Cancelado...).
  cambiarEstatus(aguaConvenioId: number, estatusConvenioId: number, comentarioEstatus?: string, fechaEstatus?: string): Observable<any> {
    return this.http.put(`${BASE}/${aguaConvenioId}/estatus`, { estatusConvenioId, comentarioEstatus, fechaEstatus });
  }

  actualizar(aguaConvenioId: number, body: any): Observable<any> {
    return this.http.put(`${BASE}/${aguaConvenioId}`, body);
  }

  save(body: any): Observable<any> {
    return this.http.post(`${BASE}/`, body);
  }
}
