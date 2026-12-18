import { AdressModel } from "./Adress.model";
import { CatalogOptionModel } from "./Catalog.model";
import { FeeModel } from "./Fee.model";
import { PersonModel } from "./Person.model";

export interface WaterUserModel{
    aguaUsuarioId: number;
    id: number;
    fkIdCuota: number;
    fkFrecuenciaPagoId: number;
    fkEstatusTomaId: number;
    fee:FeeModel;
    estatusPago:CatalogOptionModel;
    estatusComite:CatalogOptionModel;
    estatusToma:CatalogOptionModel;
    frecuenciaPago:CatalogOptionModel;
    noUsuario : string;
    habitaDomicilio: boolean;
    tieneToma: boolean;
    inmuebleRenta: boolean;
    inmuebleSinHabitar?: boolean;
    esNegocio?: boolean;
    giroNegocioId?: number;
    giroNegocioNombre?: string;
    tieneLocal?: boolean;
    localEnDomicilio?: boolean;
    localRentadoPorUsuario?: boolean;
    tipoUsuarioId?: number;
    tipoUsuarioNombre?: string;
    esTiendaAbarrotes?: boolean;
    negocioAtendidoPorUsuario?: boolean;
    negocioGrande?: boolean;
    alias?: string;
    email: string;
    observaciones: string;
    casaNo: number;
    casaNoTexto?: string;
    calleNombre?: string;
    person : PersonModel;
    adress : AdressModel;
  }

  export interface WaterUserBasicModel{
    noUsuario: number;
    usuarioId: number;
    personaId: number;
    direccionId: number;
    casaId: number;
    nombre: string;
    nombre2?: string;
    app: string;
    apm: string;
    alias?: string;
    direccion: string;
    casa: string;
    calleId: number;
    casaNo: number;
    calleNombre: string;
    calleTexto: string;
    numeroTexto: string;
    // Sección capturada en la dirección (para calles repetidas entre secciones).
    seccionTextoId?: number;
    casaLado?: string;
  }

  export interface WaterUserDetailModel{
    noUsuario: number;
    alias?: string;
    usuarioId: number;
    aguaUsuarioId: number;
    personaId: number;
    direccionId: number;
    seccionId: number;
    casaId: number;
    nombre: string;
    app: string;
    apm: string;
    direccion: string;
    casaNombre: string;
    frecuenciaPagoId: number;
    estatusPagoId: number;
    estatusComiteId: number;
    estatusTomaId: number;
    esNegocio?: boolean;
    giroNegocioId?: number;
    giroNegocioNombre?: string;
    tieneLocal?: boolean;
    localEnDomicilio?: boolean;
    localRentadoPorUsuario?: boolean;
    tipoUsuarioId?: number;
    tipoUsuarioNombre?: string;
    esTiendaAbarrotes?: boolean;
    negocioAtendidoPorUsuario?: boolean;
    negocioGrande?: boolean;
  }
  
  export interface UserAutocompleteModel {
    idUsuario: number;
    noUsuario: number;
    nombre: string;
  }

  export interface WaterHouseModel {
    casaId: number;
    calleId: number;
    casaNo: number;
    nombre: string;
    calle: string;
    lado: string;
    tipo?: string; // CASA | TERRENO
    sinToma?: boolean | null;
    svPano?: string | null;
    svHeading?: number | null;
    svPitch?: number | null;
    svZoom?: number | null;
    observaciones: string;
    lat: number; // coordenada en grados decimales
    lng: number; // coordenada en grados decimales
    listWaterUser: WaterUserModel[];
  }

   export interface WaterGroupModel {
    grupoId: number;
    nombre: string;
    observaciones: string;
    listWaterUser: [];
  }