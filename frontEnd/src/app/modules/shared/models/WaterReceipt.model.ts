
import { WaterUserModel } from './WaterUser.model';

export interface WaterReceiptModel {
  aguaReciboId: number;
  noFolio: number;
  fecha: string;
  observaciones: string;
  concepto: string;
  total: number;
  habitaDomicilio: boolean;
  tieneToma: boolean;
  email: string;
  waterUser: WaterUserModel;
  waterReceiptPayment:WaterReceiptPaymentModel[];
  // A qué cargos (Aviso, Mantenimiento, Multa...) se aplicó este recibo.
  cargosAplicados?: CargoAplicadoModel[];
  // Convenio al que se ligó el recibo (si aplica).
  aguaConvenioId?: number;
}

export interface CargoAplicadoModel {
  aguaUsuarioCargoId: number;
  concepto?: string;
  descripcion?: string;
  montoAplicado: number;
}

export interface WaterReceiptPaymentModel {
  aguaReciboPagoId: number;
  montoRecibido: number;
  montoAplicado: number;
  concepto: string;
  anio: number;
  fechaPago: string;
  tipoPagoId?: number;
  cargoALiquidarId?: number;
  cargoDescripcion?: string;
}
