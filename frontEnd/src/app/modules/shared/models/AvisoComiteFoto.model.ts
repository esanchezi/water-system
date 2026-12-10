// Foto de respaldo de la entrega de un aviso de instalación de comite --
// ej. cuando no se encontró al usuario o se negó a firmar. Ver
// AvisoComiteFotoEntity en el backend.
export interface AvisoComiteFotoModel {
  fotoId: number;
  nombreArchivo?: string;
  nombreOriginal?: string;
  contentType?: string;
  avisoComiteId?: number;
  dateAdd?: string;
}
