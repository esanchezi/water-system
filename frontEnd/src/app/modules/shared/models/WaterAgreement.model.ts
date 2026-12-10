import { CatalogOptionModel } from "./Catalog.model";

export interface WaterAgreementChargeModel {
  aguaConvenioCargoId: number;
  aguaConvenioId: number;
  aguaUsuarioCargoId: number;
  conceptoCargo: string;
  montoCargo: number;
  montoCondonado: number;
}

export interface ReciboConvenioModel {
  noFolio: number;
  fecha: string;
  total: number;
  dentroDePlazo: boolean;
}

export interface WaterAgreementModel {
  aguaConvenioId: number;
  aguaUsuarioId?: number;
  noFolio: number;
  noUsuario: number;
  nombreUsuario: string;
  casaNoTexto?: string;
  calleNombre?: string;
  fecha: string;
  fechaStr: string;
  motivo: string;
  comentario: string;
  adeudo: number;
  fechaCompromisoPago: string;
  fechaCompromisoPagoStr: string;
  origen?: string;
  folioAvisoOrigen?: number;
  cartaOrigenTipo?: string;
  cicloFolio?: number;
  cicloNumero?: number;
  estatusConvenioId: number;
  estatusConvenio: CatalogOptionModel;
  cargos: WaterAgreementChargeModel[];
  montoCondonadoTotal: number;
  // Seguimiento: recibos capturados después de la fecha del convenio.
  recibosPosteriores?: ReciboConvenioModel[];
  recibosLigados?: ReciboConvenioModel[];
  totalRecibosPosteriores?: number;
  estadoSeguimiento?: 'SIN_COMPROMISO' | 'VIGENTE' | 'PAGO_EN_PLAZO' | 'PAGO_TARDIO' | 'INCUMPLIDO';
  detalleSeguimiento?: string;
}
