import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';
import { AvisoComiteEntregaModel } from '../models/AvisoComite.model';

@Injectable({ providedIn: 'root' })
export class AvisoComiteService {

  private readonly http    = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/avisoComite`;

  getHistorial(): Observable<any> {
    return this.http.get(`${this.baseUrl}/historial`);
  }

  // Historial completo de un usuario específico -- para el acordeón
  // "Cartas generadas" en su ficha.
  getPorUsuario(aguaUsuarioId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/porUsuario/${aguaUsuarioId}`);
  }

  // El PDF viene en el cuerpo; el motivo de un error va en el header
  // X-Error-Message. Se genera de a uno, con su asunto, motivo y resolución.
  generar(datos: { aguaUsuarioId: number; asunto: string; motivo: string; resolucion: string; fechaLimite?: string | null }): Observable<HttpResponse<Blob>> {
    return this.http.post(`${this.baseUrl}/generar`, datos, { observe: 'response', responseType: 'blob' });
  }

  // Seguimiento: CUMPLIO | NO_CUMPLIO | OTRO (+ comentario opcional).
  registrarResultado(avisoComiteId: number, resultado: string, comentario?: string): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoComiteId}/resultado`, { resultado, comentario });
  }

  // Reimprime el PDF de un aviso ya generado (mismo folio).
  reimprimir(avisoComiteId: number): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.baseUrl}/${avisoComiteId}/reimprimir`, { observe: 'response', responseType: 'blob' });
  }

  marcarEntregada(avisoComiteId: number, datos: AvisoComiteEntregaModel): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoComiteId}/entregar`, datos);
  }

  cancelar(avisoComiteId: number): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoComiteId}/cancelar`, {});
  }

  reactivar(avisoComiteId: number): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoComiteId}/reactivar`, {});
  }
}
