import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

const BASE = `${environment.apiUrl}/waterEgreso`;

@Injectable({
  providedIn: 'root'
})
export class WaterEgresoService {

  private readonly http = inject(HttpClient);

  getAll(): Observable<any> {
    return this.http.get(`${BASE}/`);
  }

  getById(id: number): Observable<any> {
    return this.http.get(`${BASE}/${id}`);
  }

  save(body: any): Observable<any> {
    return this.http.post(`${BASE}/`, body);
  }

  deactivate(id: number): Observable<any> {
    return this.http.put(`${BASE}/${id}/deactivate`, {});
  }

  // Actualiza (parcial) revisado/validadoFisico de un vale.
  marcar(id: number, body: { revisado?: boolean; validadoFisico?: boolean }): Observable<any> {
    return this.http.put(`${BASE}/${id}/marcar`, body);
  }

  // Lista plana de todos los gastos.
  getTodosLosGastos(): Observable<any> {
    return this.http.get(`${BASE}/gastos`);
  }

  // Gastos ligados a usuarios (reporte de cortes / ficha del usuario).
  getRelacionados(filtros: { desde?: string; hasta?: string; motivo?: string; aguaUsuarioId?: number } = {}): Observable<any> {
    const p = new URLSearchParams();
    Object.entries(filtros).forEach(([k, v]) => { if (v !== undefined && v !== null && v !== '') p.set(k, String(v)); });
    const q = p.toString();
    return this.http.get(`${BASE}/relacionados${q ? '?' + q : ''}`);
  }

  // Edita un vale ya emitido (cabecera).
  actualizarVale(id: number, body: any): Observable<any> {
    return this.http.put(`${BASE}/${id}`, body);
  }

  // Quita (desactiva) un gasto, pendiente o dentro de un vale.
  desactivarGasto(id: number): Observable<any> {
    return this.http.put(`${BASE}/gasto/${id}/deactivate`, {});
  }

  // Agrega un gasto directo a un vale ya emitido.
  crearGastoEnVale(valeId: number, body: any): Observable<any> {
    return this.http.post(`${BASE}/${valeId}/gasto`, body);
  }

  // Captura de un gasto suelto (todavía sin vale).
  crearGasto(body: any): Observable<any> {
    return this.http.post(`${BASE}/gasto`, body);
  }

  // Corrige un gasto que sigue pendiente (aún no incluido en un vale).
  actualizarGasto(id: number, body: any): Observable<any> {
    return this.http.put(`${BASE}/gasto/${id}`, body);
  }

  // Gastos sueltos pendientes de incluirse en un vale.
  getPendientes(): Observable<any> {
    return this.http.get(`${BASE}/pendientes`);
  }

  // Junta los gastos pendientes seleccionados en un solo vale.
  emitirVale(body: any): Observable<any> {
    return this.http.post(`${BASE}/emitir`, body);
  }

  // Fusiona varios vales ya emitidos en uno nuevo más grande.
  fusionarVales(body: any): Observable<any> {
    return this.http.post(`${BASE}/fusionar`, body);
  }
}
