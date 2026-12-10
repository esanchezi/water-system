import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface AvisoGeneralModel {
  avisoGeneralId?: number;
  titulo: string;
  asunto?: string;
  texto?: string;
  fechaEmision?: string;
  estado?: string;            // ACTIVO | CERRADO
  totalEnterados?: number;
  totalUsuarios?: number;
  totalFotos?: number;
}

export interface AvisoGeneralFotoModel {
  fotoId: number;
  hojaNo?: number;
  nombreOriginal?: string;
  dateAdd?: string;
}

// Una fila por usuario (en un aviso) o por aviso (en la ficha del usuario).
export interface AvisoGeneralEnteradoModel {
  aguaUsuarioId: number;
  noUsuario: number;
  nombre: string;
  casaNoTexto?: string;
  calleNombre?: string;
  avisoGeneralId: number;
  tituloAviso: string;
  asuntoAviso?: string;
  estatusComite?: string;
  enterado: boolean;
  enteradoId?: number;
  fechaEnterado?: string;
  hojaNo?: number;
  renglonNo?: number;
  medio?: string;
  comentario?: string;
  folioRecibo?: number;
  estado?: string;            // REGISTRADO | ANULADO
  motivoAnulacion?: string;
}

export interface AvisoGeneralEnteradoRequest {
  noUsuario?: number;
  aguaUsuarioId?: number;
  fechaEnterado?: string;
  hojaNo?: number | null;
  renglonNo?: number | null;
  medio?: string;
  comentario?: string;
  folioRecibo?: number | null;
}

export const MEDIOS_ENTERADO = [
  { valor: 'HOJA_FIRMA', etiqueta: 'Hoja de firma' },
  { valor: 'RECIBO', etiqueta: 'Entregado con recibo' },
  { valor: 'CARTA_ENTREGADA', etiqueta: 'Carta entregada' },
  { valor: 'WHATSAPP', etiqueta: 'WhatsApp' },
  { valor: 'OTRO', etiqueta: 'Otro' }
];

@Injectable({ providedIn: 'root' })
export class AvisoGeneralService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/avisoGeneral`;

  listar(): Observable<any> { return this.http.get(this.baseUrl); }
  crear(a: AvisoGeneralModel): Observable<any> { return this.http.post(this.baseUrl, a); }
  actualizar(id: number, a: AvisoGeneralModel): Observable<any> { return this.http.put(`${this.baseUrl}/${id}`, a); }

  // Hojas de firma (fotos)
  subirFoto(id: number, archivo: File, hojaNo?: number | null): Observable<any> {
    const fd = new FormData();
    fd.append('archivo', archivo);
    if (hojaNo != null) fd.append('hojaNo', String(hojaNo));
    return this.http.post(`${this.baseUrl}/${id}/fotos`, fd);
  }
  listarFotos(id: number): Observable<any> { return this.http.get(`${this.baseUrl}/${id}/fotos`); }
  cambiarHoja(fotoId: number, hojaNo: number): Observable<any> {
    return this.http.put(`${this.baseUrl}/fotos/${fotoId}/hoja`, {}, { params: { hojaNo } });
  }
  eliminarFoto(fotoId: number): Observable<any> { return this.http.delete(`${this.baseUrl}/fotos/${fotoId}`); }
  getArchivoBlob(fotoId: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/fotos/${fotoId}/archivo`, { responseType: 'blob' });
  }

  // Enterados
  estadoUsuarios(id: number): Observable<any> { return this.http.get(`${this.baseUrl}/${id}/usuarios`); }
  registrarEnterado(id: number, req: AvisoGeneralEnteradoRequest): Observable<any> {
    return this.http.post(`${this.baseUrl}/${id}/enterados`, req);
  }
  anularEnterado(enteradoId: number, motivoAnulacion: string): Observable<any> {
    return this.http.put(`${this.baseUrl}/enterados/${enteradoId}/anular`, { motivoAnulacion });
  }
  alertasCasa(aguaUsuarioId: number): Observable<any> { return this.http.get(`${environment.apiUrl}/usuarioAlertas/${aguaUsuarioId}`); }
  porUsuario(aguaUsuarioId: number): Observable<any> { return this.http.get(`${this.baseUrl}/usuario/${aguaUsuarioId}`); }
}
