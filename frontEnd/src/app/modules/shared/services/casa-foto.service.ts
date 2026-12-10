import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface CasaFotoModel {
  fotoId: number;
  casaId: number;
  nombreOriginal?: string;
  fechaFoto?: string;   // yyyy-MM-dd
  nota?: string;
  dateAdd?: string;
}

// Fotos físicas de la casa con historial (agua_casa_foto).
@Injectable({ providedIn: 'root' })
export class CasaFotoService {

  private readonly http    = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/casaFoto`;

  subir(casaId: number, archivo: File, fechaFoto?: string, nota?: string): Observable<any> {
    const fd = new FormData();
    fd.append('archivo', archivo);
    if (fechaFoto) fd.append('fechaFoto', fechaFoto);
    if (nota) fd.append('nota', nota);
    return this.http.post(`${this.baseUrl}/${casaId}`, fd);
  }

  listar(casaId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/${casaId}`);
  }

  cancelar(fotoId: number): Observable<any> {
    return this.http.delete(`${this.baseUrl}/foto/${fotoId}`);
  }

  // El endpoint pide JWT: se trae como blob y se convierte a URL local.
  getArchivoBlob(fotoId: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/foto/${fotoId}/archivo`, { responseType: 'blob' });
  }
}
