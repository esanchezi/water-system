import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

@Injectable({ providedIn: 'root' })
export class LecturaMedidorService {

  private readonly http    = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/lecturaMedidor`;

  // Usuarios con medidor instalado (según su Aviso de Instalación) + última lectura.
  getMedidores(): Observable<any> {
    return this.http.get(`${this.baseUrl}/medidores`);
  }

  listar(desde?: string, hasta?: string): Observable<any> {
    let params = new HttpParams();
    if (desde) params = params.set('desde', desde);
    if (hasta) params = params.set('hasta', hasta);
    return this.http.get(this.baseUrl, { params });
  }

  private armarForm(fechaLectura: string, lectura: string, noSerieMedidor: string,
                    observaciones: string, foto: File | null): FormData {
    const fd = new FormData();
    fd.append('fechaLectura', fechaLectura);
    fd.append('lectura', lectura);
    fd.append('noSerieMedidor', noSerieMedidor ?? '');
    fd.append('observaciones', observaciones ?? '');
    if (foto) fd.append('foto', foto);
    return fd;
  }

  crear(aguaUsuarioId: number, fechaLectura: string, lectura: string, noSerieMedidor: string,
        observaciones: string, foto: File | null): Observable<any> {
    const fd = this.armarForm(fechaLectura, lectura, noSerieMedidor, observaciones, foto);
    fd.append('aguaUsuarioId', String(aguaUsuarioId));
    return this.http.post(this.baseUrl, fd);
  }

  actualizar(id: number, fechaLectura: string, lectura: string, noSerieMedidor: string,
             observaciones: string, foto: File | null): Observable<any> {
    return this.http.put(`${this.baseUrl}/${id}`,
      this.armarForm(fechaLectura, lectura, noSerieMedidor, observaciones, foto));
  }

  // Agrega o reemplaza solo la foto de una lectura ya registrada.
  guardarFoto(id: number, foto: File): Observable<any> {
    const fd = new FormData();
    fd.append('foto', foto);
    return this.http.put(`${this.baseUrl}/${id}/foto`, fd);
  }

  eliminar(id: number): Observable<any> {
    return this.http.delete(`${this.baseUrl}/${id}`);
  }

  // El endpoint pide JWT: la foto se baja como blob, no con [src] directo.
  getFotoBlob(id: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/${id}/foto`, { responseType: 'blob' });
  }
}
