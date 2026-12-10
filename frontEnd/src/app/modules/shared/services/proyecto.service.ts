import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface ProyectoModel {
  proyectoId?: number;
  nombre: string;
  descripcion?: string;
  terminado?: boolean;
}

// Proyectos / obras a los que se asignan gastos (agua_proyecto). Informativo.
@Injectable({ providedIn: 'root' })
export class ProyectoService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/proyecto`;

  listar(): Observable<any> { return this.http.get(this.baseUrl); }
  crear(p: ProyectoModel): Observable<any> { return this.http.post(this.baseUrl, p); }
  actualizar(id: number, p: ProyectoModel): Observable<any> { return this.http.put(`${this.baseUrl}/${id}`, p); }
  eliminar(id: number): Observable<any> { return this.http.put(`${this.baseUrl}/${id}/deactivate`, {}); }
  // proyectoId null/0 = quitar el proyecto a esos gastos.
  asignar(proyectoId: number | null, egresoIds: number[]): Observable<any> {
    return this.http.put(`${this.baseUrl}/asignar`, { proyectoId: proyectoId || 0, egresoIds });
  }
}
