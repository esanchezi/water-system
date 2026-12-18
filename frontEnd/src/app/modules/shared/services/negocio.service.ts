import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface NegocioCuotaModel {
  sinServicio: boolean;
  faltaInformacion: boolean;
  pideFrecuencia: boolean;
  pideTamano: boolean;
  grupoId?: number | null;
  grupoNombre?: string | null;
  nivelId?: number | null;
  nivelNombre?: string | null;
  nivelOrden?: number | null;
  nivelEspecial: boolean;
  mensual?: number | null;
  anual?: number | null;
  nivelConApoyoNombre?: string | null;
  mensualConApoyo?: number | null;
  nivelSinApoyoNombre?: string | null;
  mensualSinApoyo?: number | null;
  apoyoAplicado: boolean;
  cuotaEspecial: boolean;
  detalle?: string | null;
}

// Lo que el usuario ya dice de su negocio (el usuario es la fuente de giro, donde se vende y ocupacion).
export interface NegocioBaseUsuarioModel {
  aguaUsuarioId: number;
  noUsuario?: number | null;
  nombre?: string | null;
  esNegocio: boolean;
  giroId?: number | null;
  giroNombre?: string | null;
  grupoNombre?: string | null;
  tieneLocal?: boolean | null;
  localEnDomicilio?: boolean;
  habitaDomicilio?: boolean;
  tipoOcupacion?: string | null;   // RENTADO | USUARIO
  negocioIdExistente?: number | null;
  negocioNombreExistente?: string | null;
}

export interface NegocioModel {
  negocioId?: number;
  nombre?: string;               // nombre o referencia del local
  aguaUsuarioId?: number | null; // usuario responsable (opcional)
  usuarioNombre?: string | null;
  usuarioNo?: number | null;
  calleId?: number | null;
  casaNo?: number | null;
  lado?: string | null;
  estadoPago?: 'DEBE' | 'AL_CORRIENTE' | 'BAJA' | 'SIN_USUARIO' | 'NO_APLICA' | null;
  adeudoResponsable?: number | null;
  casaId?: number | null;
  calleNombre?: string | null;
  casaTexto?: string | null;
  giroNombre?: string | null;
  usoAgua?: string | null;       // TIENE_BANO_O_LLAVE | COMPARTE_USUARIO | NO_USA
  giroId?: number | null;
  tieneLocal?: boolean | null;   // true = local en la calle; false = se vende desde la casa
  tipoOcupacion?: string | null; // RENTADO | USUARIO
  abreDiario?: boolean | null;
  tamano?: string | null;        // CHICO | GRANDE
  nivelSugeridoId?: number | null;
  nivelAsignadoId?: number | null;
  lat?: number | null;           // punto propio del local en el mapa (null = en la casa)
  lng?: number | null;
  montoEspecial?: number | null;
  motivoAjuste?: string | null;
  cuota?: NegocioCuotaModel;
}

// Negocios = usuarios con es_negocio = 1; aquí viven sus datos de cuota.
@Injectable({ providedIn: 'root' })
export class NegocioService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/negocio`;

  baseUsuario(aguaUsuarioId: number): Observable<any> { return this.http.get(`${this.baseUrl}/usuario/${aguaUsuarioId}/base`); }
  sugerir(n: NegocioModel): Observable<any> { return this.http.post(`${this.baseUrl}/sugerir`, n); }
  listar(): Observable<any> { return this.http.get(this.baseUrl); }
  porId(id: number): Observable<any> { return this.http.get(`${this.baseUrl}/${id}`); }
  crear(n: NegocioModel): Observable<any> { return this.http.post(this.baseUrl, n); }
  actualizar(id: number, n: NegocioModel): Observable<any> { return this.http.put(`${this.baseUrl}/${id}`, n); }
  desactivar(id: number): Observable<any> { return this.http.put(`${this.baseUrl}/${id}/deactivate`, {}); }
  porCasa(casaId: number): Observable<any> { return this.http.get(`${this.baseUrl}/casa/${casaId}`); }
  mapa(): Observable<any> { return this.http.get(`${this.baseUrl}/mapa`); }
  niveles(): Observable<any> { return this.http.get(`${this.baseUrl}/niveles`); }
  actualizarNivel(id: number, montoMensual: number | null): Observable<any> { return this.http.put(`${this.baseUrl}/niveles/${id}`, { montoMensual }); }
  reglas(): Observable<any> { return this.http.get(`${this.baseUrl}/reglas`); }
  actualizarRegla(id: number, body: { nivelRentadoId?: number; nivelUsuarioId?: number }): Observable<any> { return this.http.put(`${this.baseUrl}/reglas/${id}`, body); }
}
