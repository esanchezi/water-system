export interface LecturaMedidorModel {
  lecturaMedidorId: number;
  aguaUsuarioId: number;
  noUsuario: number;
  nombreUsuario: string;
  domicilioToma?: string;
  fechaLectura: string;
  lectura: string;
  noSerieMedidor?: string;
  observaciones?: string;
  tieneFoto: boolean;
  dateAdd?: string;
  lecturaM3?: number;
  fechaLecturaAnterior?: string;
  lecturaAnteriorM3?: number;
  consumoM3?: number;
  lecturaInicialM3?: number;
  consumoDesdeInicialM3?: number;
  diasDesdeAnterior?: number;
  consumoDiarioM3?: number;
  alerta?: string;
}

export interface MedidorUsuarioModel {
  aguaUsuarioId: number;
  noUsuario: number;
  nombreUsuario: string;
  domicilioToma?: string;
  folioAvisoMedidor?: number;
  fechaInstalacion?: string;
  noSerieMedidor?: string;
  lecturaInicial?: string;
  ultimaLectura?: string;
  fechaUltimaLectura?: string;
  totalLecturas: number;
}
