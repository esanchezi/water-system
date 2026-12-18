import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { environment } from 'src/environments/environment';

const base_url = `${environment.apiUrl}/waterReceipt`;

// Reparto sugerido de un pago por prelación (Art. 22 Bis): multas más viejas,
// mantenimiento y luz año por año; lo que sobra va como adelanto de luz.
export interface PartidaCobroModel {
  tipo: 'MULTA' | 'MANTENIMIENTO' | 'LUZ' | 'LUZ_ADELANTO';
  concepto: string;
  descripcion?: string;
  anio?: number;
  cargoId?: number;
  conceptoId?: number;
  pendiente: number;
  // Solo luz: cuota anual y lo ya pagado antes de este pago (para saber qué meses cubre).
  cuotaAnual?: number;
  pagadoAntes?: number;
  aplicado: number;
  estado: 'COMPLETO' | 'PARCIAL' | 'PENDIENTE';
}

export interface CobroSugeridoModel {
  noUsuario: number;
  monto?: number;
  totalAdeudado: number;
  interesMoratorio: number;
  aplicadoTotal: number;
  sobrante: number;
  partidas: PartidaCobroModel[];
}

export interface SaldoPendienteModel {
  noUsuario: number;
  luzPorAnio: { [anio: string]: number };
  luzTotal: number;
  mantenimientoPorAnio: { [anio: string]: number };
  mantenimientoTotal: number;
  cargos: { concepto: string; descripcion?: string; saldo: number }[];
  cargosTotal: number;
  interesMoratorio: number;
  total: number;
}

@Injectable({
  providedIn: 'root'
})
export class ReceiptService {

  constructor(private http:HttpClient) { }

  getReceipt(){
    const endpoint = `${base_url}/`;
    return this.http.get(endpoint);
  }

  // Recibos activos en un rango de fechas (yyyy-MM-dd); vacío = sin límite.
  getReceiptPorRango(desde: string, hasta: string){
    const params: string[] = [];
    if (desde) params.push(`desde=${desde}`);
    if (hasta) params.push(`hasta=${hasta}`);
    const query = params.length ? `?${params.join('&')}` : '';
    return this.http.get(`${base_url}/filtrar${query}`);
  }

  saveReceipt(body:any){
    const endpoint = `${base_url}/`;
    return this.http.post(endpoint, body);
  }

  updateReceipt(id: number, body: any){
    const endpoint = `${base_url}/${id}`;
    return this.http.put(endpoint, body);
  }

  saveReceiptCancelled(body:any){
    const endpoint = `${base_url}/cancelled`;
    return this.http.post(endpoint, body);
  }

  getReceiptByNoFolioOrNoUser(no:any){
    const endpoint = `${base_url}/findByNoFolioOrNoUsuario/${no}`;
    return this.http.get(endpoint);
  }

  getReceiptByNoUser(noUser:any){
    const endpoint = `${base_url}/findByNoUsuario/${noUser}`;
    return this.http.get(endpoint);
  }

  // Búsqueda exacta por folio (no ambigua con número de usuario, a
  // diferencia de getReceiptByNoFolioOrNoUser) -- usada para alertar si un
  // folio ya fue capturado antes de guardar un recibo nuevo.
  getReceiptByFolioExacto(folio:any){
    const endpoint = `${base_url}/porFolio/${folio}`;
    return this.http.get(endpoint);
  }

  // Reparto de un pago por prelación; sin monto solo regresa lo adeudado.
  cobro(noUsuario: number, monto?: number){
    const query = monto != null ? `?monto=${monto}` : '';
    return this.http.get<CobroSugeridoModel>(`${environment.apiUrl}/cobro/${noUsuario}${query}`);
  }

  // Lo que el usuario todavía debe hoy (luz por año, mantenimiento y cargos),
  // para el pie del ticket.
  saldoUsuario(noUsuario: number){
    return this.http.get<SaldoPendienteModel>(`${environment.apiUrl}/saldoUsuario/${noUsuario}`);
  }

  // Siguiente folio del sistema (consecutivo desde 100,001).
  siguienteFolio(){
    return this.http.get<{ siguienteFolio: number }>(`${base_url}/siguienteFolio`);
  }

  exportReportReceipt(){
    const endpoint = `${base_url}/report`;
    return this.http.get(endpoint,{
      responseType:'blob'
    });
  }

}
