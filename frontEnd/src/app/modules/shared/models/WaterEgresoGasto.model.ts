// Usuario ligado a un gasto (ej. cortes pagados): solo referencia.
export interface EgresoUsuarioModel {
  aguaUsuarioId: number;
  noUsuario?: number;
  nombre?: string;
  motivo?: string;   // CORTE | RECONEXION | REVISION | OTRO
  monto?: number | null;
  nota?: string;
}

export const MOTIVOS_EGRESO_USUARIO = [
  { value: 'CORTE', label: 'Corte' },
  { value: 'RECONEXION', label: 'Reconexión' },
  { value: 'REVISION', label: 'Revisión de toma' },
  { value: 'OTRO', label: 'Otro' }
];

export interface WaterEgresoRelacionadoModel {
  aguaEgresosId: number;
  fechaPago?: string;
  conceptoNombre?: string;
  proveedor?: string;
  personaNombre?: string;
  descripcion?: string;
  noFolio?: string;
  monto: number;
  usuarios: EgresoUsuarioModel[];
}

export interface WaterEgresoGastoModel {
  usuarios?: EgresoUsuarioModel[];
  aguaEgresosId?: number;
  fechaPago: string;
  fechaPagoStr?: string;
  conceptoId: number;
  conceptoNombre?: string;
  monto: number;
  descripcion?: string;
  proveedor?: string;
  personaId?: number;
  personaNombre?: string;
  // Opcional: si el gasto ya tiene su propia nota/factura/remisión. Si se
  // deja vacío, es justo el tipo de gasto que se agrupa en un "Vale caja".
  tipoComprobanteId?: number;
  tipoComprobanteNombre?: string;
  proyectoId?: number | null;
}

export interface WaterEgresoEmitirModel {
  fechaPago: string;
  tipoComprobanteId?: number;
  noFolio?: string;
  descripcion?: string;
  justificacion?: string;
  conceptoId?: number;
  gastoIds: number[];
  valeIds?: number[];
}

// Fila de la lista completa de gastos (lineas de vales, pendientes y vales directos).
export interface WaterEgresoGastoListaModel {
  aguaEgresosId: number;
  fechaPago?: string;
  conceptoId?: number;
  conceptoNombre?: string;
  personaId?: number;
  tipoComprobanteId?: number;
  proveedor?: string;
  personaNombre?: string;
  descripcion?: string;
  tipoComprobanteNombre?: string;
  monto: number;
  situacion: 'PENDIENTE' | 'EN_VALE' | 'VALE_DIRECTO';
  proyectoId?: number;
  proyectoNombre?: string;
  valeId?: number;
  valeFolio?: string;
  valeDescripcion?: string;
  valeProveedor?: string;
  usuarios: EgresoUsuarioModel[];
}
