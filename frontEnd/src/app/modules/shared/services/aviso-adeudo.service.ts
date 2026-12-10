import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';
import { AvisoAdeudoAtencionModel, AvisoAdeudoEntregaModel, UsuarioManualAdeudoModel, UsuarioNoRegistradoModel } from '../models/AvisoAdeudo.model';

@Injectable({ providedIn: 'root' })
export class AvisoAdeudoService {

  private readonly http    = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/avisoAdeudo`;

  getCandidatos(): Observable<any> {
    return this.http.get(`${this.baseUrl}/candidatos`);
  }

  // Solo los candidatos de una calle -- para no calcular el adeudo de
  // TODOS los usuarios activos cada vez que se abre la pantalla (lento).
  // Se pide hasta que el usuario elige zona y calle.
  getCandidatosPorCalle(calleId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/candidatos/porCalle/${calleId}`);
  }

  getHistorial(): Observable<any> {
    return this.http.get(`${this.baseUrl}/historial`);
  }

  // Historial completo (activas + canceladas) de un usuario específico --
  // para el acordeón "Cartas generadas" en su ficha.
  getPorUsuario(aguaUsuarioId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/porUsuario/${aguaUsuarioId}`);
  }

  // Recalcula el estado ACTUAL de un solo usuario (no se confía en lo que
  // diga una fila vieja del historial) -- para el botón "Generar Segundo
  // aviso" directo desde el Primer aviso. Regresa el mismo shape que
  // getCandidatos()/getCandidatosPorCalle() (data: lista de 0 o 1 usuario).
  getCandidatoUnico(aguaUsuarioId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/candidatoUnico/${aguaUsuarioId}`);
  }

  // Se pide la respuesta completa (no solo el body): el PDF viene en el
  // cuerpo, pero los avisos -- usuarios omitidos por ya no tener adeudo, o
  // el motivo de un error -- van en headers propios, porque el cuerpo ya
  // está ocupado por el PDF (o vacío, en caso de error). Ver
  // AvisoAdeudoController.generar() en el backend.
  generar(
    aguaUsuarioIds: number[],
    tipoAviso: string,
    fechaPresentacion: string,
    noRegistrados: UsuarioNoRegistradoModel[] = [],
    usuariosManuales: UsuarioManualAdeudoModel[] = [],
    aguaConvenioIncumplidoId?: number
  ): Observable<HttpResponse<Blob>> {
    // El backend solo espera aguaUsuarioId/montoAdeudo/observacion/
    // calcularAutomatico -- se limpian los campos que solo son para mostrar
    // en la tabla del frontend (noUsuario, nombreCompleto).
    const usuariosManualesPayload = usuariosManuales.map(u => ({
      aguaUsuarioId: u.aguaUsuarioId,
      montoAdeudo: u.montoAdeudo,
      observacion: u.observacion,
      calcularAutomatico: u.calcularAutomatico
    }));
    return this.http.post(`${this.baseUrl}/generar`,
      { aguaUsuarioIds, tipoAviso, fechaPresentacion, noRegistrados, usuariosManuales: usuariosManualesPayload, aguaConvenioIncumplidoId }, {
      observe: 'response',
      responseType: 'blob'
    });
  }

  // Reimprime una carta ya generada (mismo folio, no crea ni cancela nada).
  // fechaPresentacion (opcional, "yyyy-MM-01"): nuevo mes si la carta aún no se entrega.
  reimprimir(avisoAdeudoId: number, fechaPresentacion?: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.baseUrl}/${avisoAdeudoId}/reimprimir`, {
      params: fechaPresentacion ? { fechaPresentacion } : {},
      observe: 'response',
      responseType: 'blob'
    });
  }

  // Segundo aviso de una persona SIN usuario en el sistema (desde su Primero).
  segundoNoRegistrado(avisoAdeudoId: number, fechaPresentacion: string): Observable<HttpResponse<Blob>> {
    return this.http.post(`${this.baseUrl}/${avisoAdeudoId}/segundoNoRegistrado`, { fechaPresentacion }, {
      observe: 'response',
      responseType: 'blob'
    });
  }

  // Qué carta procede a partir de un convenio incumplido (Primero, Segundo o ninguna).
  siguienteCartaConvenio(aguaConvenioId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/convenio/${aguaConvenioId}/siguienteCarta`);
  }

  // Liga la carta de una persona sin usuario (y las demás con su mismo nombre) a un usuario.
  vincularUsuario(avisoAdeudoId: number, aguaUsuarioId: number): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/vincularUsuario/${aguaUsuarioId}`, {});
  }

  // Corrige el nombre de una carta de persona sin usuario en el sistema.
  cambiarNombre(avisoAdeudoId: number, nombre: string, aplicarATodas: boolean): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/nombre`, { nombre, aplicarATodas });
  }

  // Liga una carta con un convenio ya existente del mismo usuario.
  ligarConvenio(avisoAdeudoId: number, aguaConvenioId: number): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/convenio/${aguaConvenioId}`, {});
  }

  marcarEntregada(avisoAdeudoId: number, datos: AvisoAdeudoEntregaModel): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/entregar`, datos);
  }

  // comentarioCancela es opcional -- sobre todo para dejar constancia del
  // motivo cuando se cancela porque la carta no fue entregada/recibida.
  // Reprograma el día de presentación de una carta ya generada -- el motivo
  // es obligatorio (queda como constancia junto con la fecha original).
  cambiarFechaPresentacion(avisoAdeudoId: number, fechaPresentacion: string, comentario: string): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/fechaPresentacion`, { fechaPresentacion, comentario });
  }

  cancelar(avisoAdeudoId: number, comentarioCancela?: string): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/cancelar`, { comentarioCancela });
  }

  reactivar(avisoAdeudoId: number): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/reactivar`, {});
  }

  // Cartas ya entregadas a este usuario que aún no se marcan como
  // atendidas -- para la alerta al consultar su ficha.
  getPendientesDeAtencion(aguaUsuarioId: number): Observable<any> {
    return this.http.get(`${this.baseUrl}/pendientesDeAtencion/${aguaUsuarioId}`);
  }

  marcarAtendida(avisoAdeudoId: number, datos: AvisoAdeudoAtencionModel): Observable<any> {
    return this.http.put(`${this.baseUrl}/${avisoAdeudoId}/atender`, datos);
  }
}
