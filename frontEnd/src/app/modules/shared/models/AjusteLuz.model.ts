// Condonaciones de la aportación de luz y cortes del servicio de un usuario.
// Una condonación NO es un pago: el año queda como "condonado".

export type TipoCondonacion = 'ANIO_COMPLETO' | 'MESES' | 'MONTO';
export type MotivoCondonacion = 'CORTE' | 'NEGOCIO_SIN_RENTA' | 'OTRO';

export interface CondonacionLuzModel {
  condonacionId: number;
  anio: number;
  tipo: TipoCondonacion;
  meses?: number | null;
  monto?: number | null;
  motivo: MotivoCondonacion;
  observaciones?: string;
  fecha?: string;
  estatus: number;
}

export interface CondonacionLuzCreateModel {
  anio: number;
  tipo: TipoCondonacion;
  meses?: number | null;
  monto?: number | null;
  motivo: MotivoCondonacion;
  observaciones?: string;
  fecha?: string;
}

export interface CorteUsuarioModel {
  corteId: number;
  fechaCorte: string;
  fechaReconexion?: string | null;
  motivo?: string;
  estatus: number;
}

export const ETIQUETA_TIPO_CONDONACION: Record<TipoCondonacion, string> = {
  ANIO_COMPLETO: 'Año completo',
  MESES: 'Meses',
  MONTO: 'Monto'
};

export const ETIQUETA_MOTIVO_CONDONACION: Record<MotivoCondonacion, string> = {
  CORTE: 'Corte del servicio',
  NEGOCIO_SIN_RENTA: 'Negocio sin renta',
  OTRO: 'Otro'
};
