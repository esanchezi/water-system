// Un Aviso del Comité ya generado (histórico) -- snapshot de lo que se
// imprimió: asunto, motivo, resolución, plazo y resultado del seguimiento.
export interface AvisoComiteModel {
  avisoComiteId: number;
  folioNotificacion: number;
  aguaUsuarioId?: number;
  noUsuario: number;
  nombreUsuarioTitular: string;
  noCasa?: number;
  noCasaTexto?: string;
  domicilioToma?: string;
  asunto?: string;
  motivo?: string;
  resolucion?: string;
  fechaLimite?: string;
  // Seguimiento: null = pendiente | CUMPLIO | NO_CUMPLIO | OTRO
  resultado?: string;
  fechaResultado?: string;
  comentarioResultado?: string;
  plazoVencido?: boolean;
  dateAdd: string;

  cancelado?: boolean;

  // Registro de entrega -- ver AvisoComiteEntregaModel/TIPOS_ENTREGA.
  entregado?: boolean;
  fechaEntrega?: string;
  tipoEntrega?: string;
  nombreReceptor?: string;
  parentescoReceptor?: string;
  nombreNotificador?: string;
  nombreTestigo1?: string;
  nombreTestigo2?: string;
  comentarioEntrega?: string;
}

export interface AvisoComiteEntregaModel {
  tipoEntrega: string;
  nombreReceptor?: string;
  parentescoReceptor?: string;
  nombreNotificador?: string;
  nombreTestigo1?: string;
  nombreTestigo2?: string;
  comentarioEntrega?: string;
  fechaEntrega?: string;
}

export const RESULTADOS_AVISO_COMITE = [
  { valor: 'CUMPLIO', etiqueta: 'Cumplió' },
  { valor: 'NO_CUMPLIO', etiqueta: 'No cumplió (procede corte o lo que aplique)' },
  { valor: 'OTRO', etiqueta: 'Otro' }
];
