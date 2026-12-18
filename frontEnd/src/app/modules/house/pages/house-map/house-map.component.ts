import { Component, EventEmitter, inject, Input, NgZone, OnInit, Output, ViewChild } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { HouseNewComponent } from '../house-new/house-new.component';
import { NegocioNuevoComponent } from '../../components/negocio-nuevo/negocio-nuevo.component';
import { GoogleMap, MapInfoWindow, MapMarker } from '@angular/google-maps';
import { CasaFotoService } from 'src/app/modules/shared/services/casa-foto.service';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import Swal from 'sweetalert2';
import { NegocioService } from 'src/app/modules/shared/services/negocio.service';
import { PuntoReferenciaModel, PuntoReferenciaService, TipoPunto } from 'src/app/modules/shared/services/punto-referencia.service';
import { environment } from 'src/environments/environment';

interface MapaCasa {
  casaId: number;
  casaTexto: string;
  nombre?: string;
  calle?: string;
  calleId?: number;
  lado?: string;
  lat: number;
  lng: number;
  debe: boolean;
  estado: 'DEBE' | 'CORRIENTE' | 'SIN_USUARIO' | 'TERRENO';
  corte?: boolean;
  sinToma?: boolean;
  tipo?: 'CASA' | 'TERRENO' | 'LOCAL' | 'INSTITUCION';
  sinTomaTotal?: boolean;
  negocios?: number;
  negociosEnCasa?: number;
  fotoActualId?: number;
  fotoActualFecha?: string;
  pendientesRegistro: { nombre: string; tipo: 'PREREGISTRO' | 'PROPUESTO' }[];
  adeudoTotal: number;
  usuarios: { aguaUsuarioId: number; noUsuario: number; nombre: string; personaId?: number; estatusComite?: string; corte?: boolean; baja?: boolean; tieneToma?: boolean; grupoId?: number; grupoNombre?: string; adeudoTotal: number }[];
}

// Mapa de casas: rojo = algún usuario de la casa con adeudo de luz,
// verde = todos al corriente. Solo casas con coordenadas y con usuarios.
@Component({
  selector: 'app-house-map',
  templateUrl: './house-map.component.html'
})
export class HouseMapComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly catalogService = inject(CatalogService);
  private readonly casaFotoService = inject(CasaFotoService);
  private readonly negocioService = inject(NegocioService);

  // Miniaturas de la foto actual de cada casa (se cargan al abrir el globo).
  fotoUrls: Record<number, string> = {};

  private cargarFoto(c: MapaCasa): void {
    if (!c.fotoActualId || this.fotoUrls[c.fotoActualId]) return;
    const id = c.fotoActualId;
    this.casaFotoService.getArchivoBlob(id).subscribe({
      next: (b: Blob) => this.fotoUrls[id] = URL.createObjectURL(b),
      error: (e: any) => console.error('Error al cargar foto de la casa', e)
    });
  }

  // ---- Filtros Sección / Calle / Lado ----
  readonly lados = [{ value: 'D', label: 'Derecho' }, { value: 'I', label: 'Izquierdo' }];
  secciones: CatalogOptionModel[] = [];
  private todasLasCalles: CatalogOptionModel[] = [];
  callesDeSeccion: CatalogOptionModel[] = [];
  private zonaPorCalleId = new Map<number, number>();
  seccionSel: number | null = null;
  calleSel: number | null = null;
  ladoSel: string | null = null;

  private cargarCatalogos(): void {
    this.catalogService.getOptionsByClave('SECCIONES_COLONIA').subscribe({
      next: (o) => this.secciones = [...o].sort((a, b) => a.nombre.localeCompare(b.nombre)),
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptions(15).subscribe({
      next: (o) => {
        this.todasLasCalles = [...o].sort((a, b) => a.nombre.localeCompare(b.nombre));
        this.callesDeSeccion = this.todasLasCalles;
        this.zonaPorCalleId = new Map(o.filter(c => c.zonaId != null).map(c => [c.catalogoOpcionesId, c.zonaId as number]));
      },
      error: (e: any) => console.error(e)
    });
  }

  cambiaSeccion(id: number | null): void {
    this.seccionSel = id;
    this.calleSel = null;
    this.callesDeSeccion = id != null ? this.todasLasCalles.filter(c => c.zonaId === id) : this.todasLasCalles;
    this.refrescar();
  }
  cambiaCalle(id: number | null): void { this.calleSel = id; this.refrescar(); }
  cambiaLado(l: string | null): void { this.ladoSel = l; this.refrescar(); }

  limpiarUbicacion(): void {
    this.seccionSel = null; this.calleSel = null; this.ladoSel = null;
    this.callesDeSeccion = this.todasLasCalles;
    this.refrescar();
  }

  private refrescar(): void {
    this._k = '';
    this.infoWindow?.close();
    this.fijada = false;
    const v = this.visibles;
    if (v.length && (this.seccionSel != null || this.calleSel != null || this.ladoSel)) {
      const b = new google.maps.LatLngBounds();
      v.forEach(c => b.extend({ lat: c.lat, lng: c.lng }));
      this.map?.fitBounds(b, 60);
    }
  }

  private pasaUbicacion(c: MapaCasa): boolean {
    if (this.calleSel != null && c.calleId !== this.calleSel) return false;
    if (this.seccionSel != null && this.zonaPorCalleId.get(c.calleId as number) !== this.seccionSel) return false;
    if (this.ladoSel && c.lado !== this.ladoSel) return false;
    return true;
  }

  @Output() verCasa = new EventEmitter<number>();
  @Output() casaCreada = new EventEmitter<void>();
  private readonly zone = inject(NgZone);

  // El clic viene del globo de Google: se entra a la zona de Angular para que la pestaña cambie.
  abrirCasa(casaId: number): void {
    this.zone.run(() => this.verCasa.emit(casaId));
  }

  // ---- Nuevo negocio desde la barra: se elige la casa y se abre el diálogo ----
  eligiendoCasaNegocio = false;
  negocioCasaCtrl = new FormControl('');
  casasNegocio: MapaCasa[] = [];
  displayVacio = (): string => '';

  private initBusquedaNegocio = (() => {
    setTimeout(() => this.negocioCasaCtrl.valueChanges.subscribe(v => {
      const t = this.norm(typeof v === 'string' ? v : '');
      if (t.length < 1) { this.casasNegocio = []; return; }
      const palabras = t.split(/\s+/).filter(Boolean);
      this.casasNegocio = this.casas.filter(c => {
        const texto = this.norm(`${c.calle || ''} ${c.casaTexto} ${c.nombre || ''} ${c.usuarios.map(u => u.nombre + ' ' + u.noUsuario).join(' ')}`);
        return palabras.every(p => texto.includes(p));
      }).slice(0, 15);
    }));
    return true;
  })();

  elegirCasaNegocio(c: MapaCasa): void {
    this.cancelarNegocio();
    this.center = { lat: c.lat, lng: c.lng };
    this.zoom = 19;
    this.agregarNegocio(c);
  }

  cancelarNegocio(): void {
    this.eligiendoCasaNegocio = false;
    this.negocioCasaCtrl.setValue('', { emitEvent: false });
    this.casasNegocio = [];
  }

  // Alta de negocio ligado a la casa seleccionada (el globo de Google vive fuera de Angular: zone.run).
  agregarNegocio(c: MapaCasa): void {
    this.zone.run(() => {
      this.dialog.open(NegocioNuevoComponent, {
        width: '720px', maxWidth: '95vw',
        data: {
          casaId: c.casaId,
          casaTexto: `${c.calle || ''} #${c.casaTexto}`.trim(),
          lat: c.lat, lng: c.lng,
          usuarios: c.usuarios.filter(u => !u.baja).map(u => ({ aguaUsuarioId: u.aguaUsuarioId, noUsuario: u.noUsuario, nombre: u.nombre }))
        }
      }).afterClosed().subscribe(ok => {
        if (ok) {
          this.cargarCasas();
          Swal.fire({ icon: 'success', title: 'Negocio guardado', timer: 1500, showConfirmButton: false });
        }
      });
    });
  }

  @ViewChild(MapInfoWindow) infoWindow!: MapInfoWindow;
  @ViewChild(GoogleMap) map!: GoogleMap;

  center: google.maps.LatLngLiteral = { lat: 21.0454893, lng: -101.5753507 };
  zoom = 16;
  mapOptions: google.maps.MapOptions = { mapTypeControl: true, zoomControl: true, streetViewControl: true };

  casas: MapaCasa[] = [];
  filtro: 'TODAS' | 'DEBEN' | 'CORRIENTE' | 'SIN_USUARIO' | 'PENDIENTES' | 'TERRENOS' | 'CORTES' | 'SIN_TOMA' | 'NEGOCIOS' | 'INSTITUCIONES' = 'TODAS';
  cargando = true;
  errorMapa = '';
  seleccionada: MapaCasa | null = null;

  // Silueta de casa, roja o verde.
  private iconos: Record<string, google.maps.Icon> = {};

  // Pin de mapa con casita adentro (techo, puerta y ventana), rojo o verde.
  private crearIcono(color: string, pendiente: boolean, sinToma: boolean = false, lote: boolean = false, negocio: boolean = false, local: boolean = false, institucion: boolean = false): google.maps.Icon {
    const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="40" height="52" viewBox="0 0 40 52">' +
      '<defs><filter id="s" x="-30%" y="-30%" width="160%" height="160%"><feDropShadow dx="0" dy="1.5" stdDeviation="1.5" flood-opacity="0.35"/></filter></defs>' +
      `<path filter="url(#s)" d="M20 2C10.6 2 3 9.4 3 18.6 3 30.5 20 48 20 48s17-17.5 17-29.4C37 9.4 29.4 2 20 2z" fill="${color}" stroke="#ffffff" stroke-width="2"/>` +
      '<circle cx="20" cy="18.5" r="12.5" fill="#ffffff"/>' +
      (institucion
        // Espacio publico / institucion (escuela, kinder): edificio con fronton y columnas.
        ? `<path d="M20 8.5l9.5 4.5H10.5z" fill="${color}"/><rect x="11.5" y="14" width="2.6" height="9" fill="${color}"/><rect x="16.7" y="14" width="2.6" height="9" fill="${color}"/><rect x="21.9" y="14" width="2.6" height="9" fill="${color}"/><rect x="26" y="14" width="2.6" height="9" fill="${color}"/><rect x="10" y="24" width="20" height="2.4" fill="${color}"/>`
        : local
        // Local / negocio (no es casa): tiendita en el color del estado de pago.
        ? `<path d="M11.5 15l2-5.5h13l2 5.5z" fill="${color}"/><rect x="12.5" y="15.5" width="15" height="10" fill="${color}"/><rect x="17.5" y="19.5" width="5" height="6" fill="#ffffff"/>`
        : lote
        // Terreno con toma: el lote (cuadro punteado y cerca) en el color del estado.
        ? `<rect x="10.5" y="11" width="19" height="15" fill="#ffffff" stroke="${color}" stroke-width="1.8" stroke-dasharray="3 2"/>` +
          `<path d="M13 22l3-4 3 3 3-5 5 6z" fill="${color}" opacity=".7"/>`
        : `<path d="M20 9.5 9.5 18.5h3V27h15v-8.5h3z" fill="${color}"/>` +
          '<rect x="17.5" y="20.5" width="5" height="6.5" rx="0.8" fill="#ffffff"/>' +
          '<rect x="22.5" y="8.5" width="3" height="5" fill="#ffffff"/>') +
      (pendiente ? '<circle cx="31" cy="9" r="8" fill="#ff9800" stroke="#ffffff" stroke-width="2"/><text x="31" y="13" text-anchor="middle" font-size="11" font-weight="bold" font-family="Arial" fill="#ffffff">!</text>' : '') +
      // Sin toma: insignia azul con gota tachada, abajo a la izquierda.
      (sinToma ? '<circle cx="9" cy="32" r="8" fill="#0277bd" stroke="#ffffff" stroke-width="2"/><path d="M9 26.5c-2.4 3-3.6 4.6-3.6 6.2a3.6 3.6 0 007.2 0c0-1.6-1.2-3.2-3.6-6.2z" fill="#ffffff"/><path d="M4.5 37.5l9-11" stroke="#0277bd" stroke-width="3" stroke-linecap="round"/><path d="M4.5 37.5l9-11" stroke="#ffffff" stroke-width="1.3" stroke-linecap="round"/>' : '') +
      // Negocio: insignia morada con tiendita, abajo a la derecha.
      (negocio ? '<circle cx="32" cy="34" r="9" fill="#6a1b9a" stroke="#ffffff" stroke-width="2"/><path d="M27 31l1.2-3.5h7.6L37 31z" fill="#ffffff"/><rect x="27.5" y="31.5" width="9" height="6" fill="#ffffff"/><rect x="30.5" y="33.5" width="3" height="4" fill="#6a1b9a"/>' : '') +
      '</svg>';
    return {
      url: 'data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(svg),
      scaledSize: new google.maps.Size(36, 47),
      anchor: new google.maps.Point(18, 46)
    };
  }

  // Terreno sin toma: pin arena con lote (cuadro de linea punteada y cerca).
  private crearIconoTerreno(): google.maps.Icon {
    const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="40" height="52" viewBox="0 0 40 52">' +
      '<path d="M20 2C10.6 2 3 9.4 3 18.6 3 30.5 20 48 20 48s17-17.5 17-29.4C37 9.4 29.4 2 20 2z" fill="#c9a66b" stroke="#ffffff" stroke-width="2"/>' +
      '<circle cx="20" cy="18.5" r="12.5" fill="#ffffff"/>' +
      '<rect x="10.5" y="11" width="19" height="15" fill="#f3e6c8" stroke="#8d6e3f" stroke-width="1.6" stroke-dasharray="3 2"/>' +
      '<path d="M13 22l3-4 3 3 3-5 5 6z" fill="#8d6e3f" opacity=".55"/>' +
      '</svg>';
    return {
      url: 'data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(svg),
      scaledSize: new google.maps.Size(32, 42),
      anchor: new google.maps.Point(16, 41)
    };
  }

  icono(c: MapaCasa): google.maps.Icon {
    if (c.tipo === 'LOCAL' || c.tipo === 'INSTITUCION') {
      const inst = c.tipo === 'INSTITUCION';
      const col = c.corte ? '#111111' : c.estado === 'DEBE' ? '#d32f2f' : c.estado === 'CORRIENTE' ? '#2e7d32' : '#757575';
      const kl = c.tipo + col + ((c.pendientesRegistro || []).length > 0);
      return this.iconos[kl] ??= this.crearIcono(col, (c.pendientesRegistro || []).length > 0, false, false, false, !inst, inst);
    }
    const lote = c.tipo === 'TERRENO';
    // Terreno sin toma (sin usuarios, o sus usuarios no tienen toma): lote arena.
    if (c.estado === 'TERRENO' || (lote && c.sinTomaTotal)) return this.iconos['terreno'] ??= this.crearIconoTerreno();
    // Casa sin toma: casita cafe.
    // Con toma: casita (o lote si es terreno) en negro/rojo/verde segun corte, adeudo o al corriente.
    const sinTomaCasa = !lote && !!c.sinTomaTotal;
    const color = sinTomaCasa ? '#8d6e3f'
      : c.corte ? '#111111' : c.estado === 'DEBE' ? '#d32f2f' : c.estado === 'CORRIENTE' ? '#2e7d32' : '#757575';
    const pend = (c.pendientesRegistro || []).length > 0;
    const st = false;   // sin insignia: el SIN TOMA de cada usuario se ve en el globo
    const neg = (c.negociosEnCasa || 0) > 0 && (c.tipo as string) !== 'LOCAL';
    const k = color + pend + st + lote + neg;
    return this.iconos[k] ??= this.crearIcono(color, pend, st, lote, neg);
  }

  // ---- Búsqueda por persona o grupo (cuántas tomas paga) ----
  busqueda = '';
  seleccion: { tipo: 'PERSONA' | 'GRUPO'; id: number; nombre: string } | null = null;

  private norm(s: string): string {
    return (s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
  }

  // Lista memoizada: si fuera un getter, cada ciclo de deteccion crearia
  // objetos nuevos y el autocompletar recrearia las opciones (se perdia el clic).
  opciones: { tipo: 'PERSONA' | 'GRUPO'; id: number; nombre: string; tomas: number }[] = [];

  private calcularOpciones(): { tipo: 'PERSONA' | 'GRUPO'; id: number; nombre: string; tomas: number }[] {
    const q = this.norm(this.busqueda.trim());
    if (q.length < 2) return [];
    const personas = new Map<number, { nombre: string; tomas: number }>();
    const grupos = new Map<number, { nombre: string; tomas: number }>();
    for (const c of this.casas) {
      for (const u of c.usuarios) {
        if (u.personaId != null && this.norm(u.nombre).includes(q)) {
          const p = personas.get(u.personaId) || { nombre: u.nombre, tomas: 0 };
          p.tomas++; personas.set(u.personaId, p);
        }
        if (u.grupoId != null && u.grupoNombre && this.norm(u.grupoNombre).includes(q)) {
          const g = grupos.get(u.grupoId) || { nombre: u.grupoNombre, tomas: 0 };
          g.tomas++; grupos.set(u.grupoId, g);
        }
      }
    }
    return [
      ...[...grupos].map(([id, v]) => ({ tipo: 'GRUPO' as const, id, nombre: v.nombre, tomas: v.tomas })),
      ...[...personas].map(([id, v]) => ({ tipo: 'PERSONA' as const, id, nombre: v.nombre, tomas: v.tomas }))
    ].slice(0, 30);
  }

  elegir(o: { tipo: 'PERSONA' | 'GRUPO'; id: number; nombre: string }): void {
    this.seleccion = { tipo: o.tipo, id: o.id, nombre: o.nombre };
    this.tomasSeleccion = this.calcularTomas();
    this.infoWindow?.close();
    this.fijada = false;
    const v = this.visibles;
    if (v.length) {
      const b = new google.maps.LatLngBounds();
      v.forEach(c => b.extend({ lat: c.lat, lng: c.lng }));
      this.map?.fitBounds(b, 60);
    }
  }

  mostrar = (o: any): string => (o && typeof o === 'object') ? (o.tipo === 'GRUPO' ? 'Grupo: ' : '') + o.nombre : (o || '');

  onBusqueda(v: any): void {
    if (typeof v === 'string') {
      this.busqueda = v;
      if (this.seleccion) { this.seleccion = null; this.tomasSeleccion = []; } // al editar el texto se quita el filtro
      this.opciones = this.calcularOpciones();
    } else if (v) {
      this.busqueda = this.mostrar(v);
    }
  }

  limpiarSeleccion(): void {
    this.seleccion = null;
    this.tomasSeleccion = [];
    this.busqueda = '';
    this.opciones = [];
  }

  private coincide(u: MapaCasa['usuarios'][0]): boolean {
    if (!this.seleccion) return false;
    return this.seleccion.tipo === 'GRUPO' ? u.grupoId === this.seleccion.id : u.personaId === this.seleccion.id;
  }

  // Tomas (usuarios registrados) de la persona/grupo elegido.
  tomasSeleccion: { noUsuario: number; nombre: string; casa: string; adeudo: number; aguaUsuarioId: number }[] = [];

  private calcularTomas(): { noUsuario: number; nombre: string; casa: string; adeudo: number; aguaUsuarioId: number }[] {
    const r: any[] = [];
    for (const c of this.casas) {
      for (const u of c.usuarios) {
        if (this.coincide(u)) r.push({ aguaUsuarioId: u.aguaUsuarioId, noUsuario: u.noUsuario, nombre: u.nombre, casa: `${c.calle || ''} #${c.casaTexto}`, adeudo: u.adeudoTotal });
      }
    }
    return r.sort((a, b) => a.noUsuario - b.noUsuario);
  }
  get adeudoSeleccion(): number { return this.tomasSeleccion.reduce((s, x) => s + (x.adeudo || 0), 0); }

  // visibles: se recalcula solo cuando cambia filtro/seleccion (evita arrays nuevos en cada ciclo)
  private _k = '';
  private _v: MapaCasa[] = [];
  get visibles(): MapaCasa[] {
    const k = this.filtro + '|' + this.seccionSel + '|' + this.calleSel + '|' + this.ladoSel + '|' + (this.seleccion ? this.seleccion.tipo + this.seleccion.id : '') + '|' + this.casas.length;
    if (k !== this._k) { this._k = k; this._v = this.calcularVisibles(); }
    return this._v;
  }

  private calcularVisibles(): MapaCasa[] {
    return this.casas.filter(c => {
      if (this.seleccion && !c.usuarios.some(u => this.coincide(u))) return false;
      if (!this.pasaUbicacion(c)) return false;
      switch (this.filtro) {
        case 'DEBEN': return c.estado === 'DEBE';
        case 'CORRIENTE': return c.estado === 'CORRIENTE';
        case 'SIN_USUARIO': return c.estado === 'SIN_USUARIO';
        case 'SIN_TOMA': return this.esCasaSinToma(c);
        case 'CORTES': return !!c.corte;
        case 'INSTITUCIONES': return c.tipo === 'INSTITUCION';
        case 'NEGOCIOS': return c.tipo === 'LOCAL';   // solo locales: casas marcadas como Local (los demas locales salen como pin aparte)
        case 'TERRENOS': return this.esTerreno(c);
        case 'PENDIENTES': return (c.pendientesRegistro || []).length > 0;
        default: return true;
      }
    });
  }
  get totalDeben(): number { return this.casas.filter(c => c.estado === 'DEBE').length; }
  get totalCorriente(): number { return this.casas.filter(c => c.estado === 'CORRIENTE').length; }
  // Sin toma = solo casas (no terrenos) sin toma: marcadas asi o con todos sus usuarios sin toma.
  private esCasaSinToma(c: MapaCasa): boolean { return c.tipo !== 'TERRENO' && c.estado !== 'TERRENO' && !!c.sinTomaTotal; }
  private esTerreno(c: MapaCasa): boolean { return c.tipo === 'TERRENO' || c.estado === 'TERRENO'; }
  get totalSinToma(): number { return this.casas.filter(c => this.esCasaSinToma(c)).length; }
  private get idsCasasLocal(): Set<number> { return new Set(this.casas.filter(c => c.tipo === 'LOCAL').map(c => c.casaId)); }
  get totalNegocios(): number { return this.casas.filter(c => c.tipo === 'LOCAL').length + this.negociosPines.length; }

  // Locales que se dibujan aparte: todos menos los que viven en una casa que ya es de tipo Local (esa ya tiene su pin).
  private get negociosPines(): any[] {
    const locales = this.idsCasasLocal;
    return this.negociosMapa.filter(n => !(n.enCasa && locales.has(n.casaId)));
  }

  // Pines de locales: con el filtro Negocios se ven todos; en los demas filtros solo los que tienen punto propio
  // (los de dentro de la casa se ven como insignia en ella).
  private _nk = '';
  private _nv: any[] = [];
  get negociosVisibles(): any[] {
    const k = this.filtro + '|' + this.verNegocios + '|' + this.negociosMapa.length + '|' + this.casas.length;
    if (k !== this._nk) {
      this._nk = k;
      this._nv = this.filtro === 'NEGOCIOS' ? this.negociosPines
        : (this.verNegocios && this.filtro !== 'INSTITUCIONES') ? this.negociosMapa.filter(n => !n.enCasa) : [];
    }
    return this._nv;
  }
  get totalInstituciones(): number { return this.casas.filter(c => c.tipo === 'INSTITUCION').length; }
  get totalCortes(): number { return this.casas.filter(c => c.corte).length; }
  get totalTerrenos(): number { return this.casas.filter(c => this.esTerreno(c)).length; }
  get totalSinUsuario(): number { return this.casas.filter(c => c.estado === 'SIN_USUARIO').length; }
  get totalPendientes(): number { return this.casas.filter(c => (c.pendientesRegistro || []).length > 0).length; }

  // ---- Alta de casa desde el mapa: se coloca un marcador y luego abre el formulario ----
  private readonly dialog = inject(MatDialog);
  colocandoCasa = false;
  nuevaCasaPos: google.maps.LatLngLiteral = { lat: 0, lng: 0 };

  iniciarAltaCasa(): void {
    this.editandoPuntos = false;
    this.infoWindow?.close();
    const c = this.map?.getCenter();
    this.nuevaCasaPos = c ? { lat: c.lat(), lng: c.lng() } : { ...this.center };
    this.colocandoCasa = true;
  }

  cancelarAltaCasa(): void { this.colocandoCasa = false; }

  moverNuevaCasa(ev: google.maps.MapMouseEvent): void {
    if (ev.latLng) this.nuevaCasaPos = { lat: ev.latLng.lat(), lng: ev.latLng.lng() };
  }

  continuarAltaCasa(): void {
    const pos = this.nuevaCasaPos;
    this.colocandoCasa = false;
    this.dialog.open(HouseNewComponent, { width: '1100px', maxWidth: '95vw', data: { lat: pos.lat, lng: pos.lng } })
      .afterClosed().subscribe(ok => { if (ok) { this.cargarCasas(); this.casaCreada.emit(); } });
  }

  // ---- Puntos de referencia (escuela, pozo, templo, jardin) ----
  private readonly puntoService = inject(PuntoReferenciaService);
  puntos: PuntoReferenciaModel[] = [];
  verPuntos = true;
  editandoPuntos = false;

  readonly tiposPunto: { value: TipoPunto; label: string; color: string }[] = [
    { value: 'ESCUELA', label: 'Escuela', color: '#1565c0' },
    { value: 'POZO', label: 'Pozo', color: '#00838f' },
    { value: 'TEMPLO', label: 'Templo', color: '#6a1b9a' },
    { value: 'JARDIN', label: 'Jardín / parque', color: '#388e3c' }
  ];

  private iconosPunto: Record<string, google.maps.Icon> = {};

  iconoPunto(tipo: TipoPunto): google.maps.Icon {
    return this.iconosPunto[tipo] ??= this.crearIconoPunto(tipo);
  }

  private crearIconoPunto(tipo: TipoPunto): google.maps.Icon {
    const color = this.tiposPunto.find(t => t.value === tipo)?.color || '#455a64';
    const glifo: Record<TipoPunto, string> = {
      ESCUELA: `<path d="M17 6 6 13h22z" fill="#fff"/><rect x="9" y="14" width="16" height="12" fill="#fff"/><rect x="15" y="18" width="4" height="8" fill="${color}"/><rect x="11" y="16.5" width="3" height="3" fill="${color}"/><rect x="20" y="16.5" width="3" height="3" fill="${color}"/>`,
      POZO: `<path d="M17 6C13 12 9.5 15.5 9.5 20a7.5 7.5 0 0015 0c0-4.5-3.5-8-7.5-14z" fill="#fff"/><path d="M13 21a4 4 0 004 4" stroke="${color}" stroke-width="2" fill="none" stroke-linecap="round"/>`,
      TEMPLO: `<rect x="16" y="4" width="2" height="8" fill="#fff"/><rect x="13.5" y="6.5" width="7" height="2" fill="#fff"/><path d="M17 13 8 19v8h18v-8z" fill="#fff"/><rect x="15" y="21" width="4" height="6" rx="2" fill="${color}"/>`,
      JARDIN: `<circle cx="17" cy="14" r="8" fill="#fff"/><rect x="15.5" y="20" width="3" height="8" fill="#fff"/>`
    };
    const svg = '<svg xmlns="http://www.w3.org/2000/svg" width="34" height="34" viewBox="0 0 34 34">' +
      `<rect x="1.5" y="1.5" width="31" height="31" rx="9" fill="${color}" stroke="#ffffff" stroke-width="2.5"/>` +
      glifo[tipo] + '</svg>';
    return {
      url: 'data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(svg),
      scaledSize: new google.maps.Size(30, 30),
      anchor: new google.maps.Point(15, 15),
      labelOrigin: new google.maps.Point(15, 40)
    };
  }

  etiquetaPunto(p: PuntoReferenciaModel): google.maps.MarkerLabel | string {
    return p.nombre ? { text: p.nombre, color: '#263238', fontSize: '11px', fontWeight: 'bold' } : '';
  }

  private cargarPuntos(): void {
    this.puntoService.listar().subscribe({
      next: (r: any) => this.puntos = (r?.data || []).map((p: any) => ({ ...p, lat: Number(p.lat), lng: Number(p.lng) })),
      error: (e: any) => console.error('No se pudieron cargar los puntos de referencia', e)
    });
  }

  private formularioPunto(titulo: string, actual?: PuntoReferenciaModel, conEliminar = false) {
    const opciones = this.tiposPunto.map(t => `<option value="${t.value}" ${actual?.tipo === t.value ? 'selected' : ''}>${t.label}</option>`).join('');
    return Swal.fire({
      title: titulo,
      html: `<select id="pt-tipo" class="swal2-select" style="display:flex;margin:8px auto">${opciones}</select>` +
            `<input id="pt-nombre" class="swal2-input" placeholder="Nombre (ej. Escuela Benito Juárez)" value="${(actual?.nombre || '').replace(/"/g, '&quot;')}">`,
      focusConfirm: false,
      showCancelButton: true,
      showDenyButton: conEliminar,
      confirmButtonText: 'Guardar',
      denyButtonText: 'Eliminar',
      cancelButtonText: 'Cancelar',
      preConfirm: () => ({
        tipo: (document.getElementById('pt-tipo') as HTMLSelectElement).value as TipoPunto,
        nombre: (document.getElementById('pt-nombre') as HTMLInputElement).value.trim()
      })
    });
  }

  // Con "Editar puntos" activo, un clic en el mapa agrega un punto nuevo.
  clicMapa(ev: google.maps.MapMouseEvent): void {
    if (!this.editandoPuntos || !ev.latLng) return;
    const lat = ev.latLng.lat(), lng = ev.latLng.lng();
    this.formularioPunto('Nuevo punto de referencia').then(r => {
      if (!r.isConfirmed) return;
      this.puntoService.crear({ ...r.value, lat, lng }).subscribe({
        next: () => this.cargarPuntos(),
        error: (e: any) => console.error(e)
      });
    });
  }

  clicPunto(p: PuntoReferenciaModel): void {
    if (!this.editandoPuntos) return;
    this.formularioPunto('Editar punto', p, true).then(r => {
      if (r.isConfirmed) {
        this.puntoService.actualizar(p.puntoId!, r.value).subscribe({ next: () => this.cargarPuntos(), error: (e: any) => console.error(e) });
      } else if (r.isDenied) {
        this.puntoService.eliminar(p.puntoId!).subscribe({ next: () => this.cargarPuntos(), error: (e: any) => console.error(e) });
      }
    });
  }

  moverPunto(p: PuntoReferenciaModel, ev: google.maps.MapMouseEvent): void {
    if (!ev.latLng) return;
    const lat = ev.latLng.lat(), lng = ev.latLng.lng();
    this.puntoService.actualizar(p.puntoId!, { lat, lng }).subscribe({
      next: () => { p.lat = lat; p.lng = lng; },
      error: (e: any) => console.error(e)
    });
  }

  // Permite abrir el mapa ya filtrado (p. ej. 'NEGOCIOS' desde Locales y negocios).
  @Input() filtroInicial: HouseMapComponent['filtro'] | null = null;

  ngOnInit(): void {
    if (this.filtroInicial) this.filtro = this.filtroInicial;
    this.cargarCatalogos();
    this.cargarPuntos();
    this.cargarCasas();
  }

  private centrado = false;

  // ---- Negocios con punto propio (el local está en otra calle que la casa) ----
  verNegocios = true;
  negociosMapa: any[] = [];
  negociosPorCasaId: Record<number, any[]> = {};
  private iconosNegocio: Record<string, google.maps.Icon> = {};

  private cargarNegociosMapa(): void {
    this.negocioService.mapa().subscribe({
      next: (r: any) => {
        this.negociosMapa = (r?.data || []).map((n: any) => ({ ...n, lat: Number(n.lat), lng: Number(n.lng) }));
        const por: Record<number, any[]> = {};
        for (const n of this.negociosMapa) { (por[n.casaId] ||= []).push(n); }
        this.negociosPorCasaId = por;
      },
      error: () => { this.negociosMapa = []; this.negociosPorCasaId = {}; }
    });
  }

  iconoDeNegocio(estado?: string): google.maps.Icon {
    const color = estado === 'DEBE' ? '#d32f2f' : estado === 'AL_CORRIENTE' ? '#2e7d32' : estado === 'BAJA' || estado === 'SIN_USUARIO' || estado === 'NO_APLICA' ? '#757575' : '#6a1b9a';
    return this.iconosNegocio[color] ??= {
      url: 'data:image/svg+xml;charset=UTF-8,' + encodeURIComponent(
        '<svg xmlns="http://www.w3.org/2000/svg" width="40" height="52" viewBox="0 0 40 52">' +
        '<path d="M20 2C10.6 2 3 9.4 3 18.6 3 30.5 20 48 20 48s17-17.5 17-29.4C37 9.4 29.4 2 20 2z" fill="' + color + '" stroke="#ffffff" stroke-width="2"/>' +
        '<circle cx="20" cy="18.5" r="12.5" fill="#ffffff"/>' +
        '<path d="M11.5 15l2-5.5h13l2 5.5z" fill="' + color + '"/><rect x="12.5" y="15.5" width="15" height="10" fill="' + color + '"/>' +
        '<rect x="17.5" y="19.5" width="5" height="6" fill="#ffffff"/></svg>'),
      scaledSize: new google.maps.Size(34, 44),
      anchor: new google.maps.Point(17, 43)
    };
  }

  // Globo propio del local (no el de la casa): datos del negocio y enlaces a su detalle.
  negocioSel: any = null;

  verNegocio(n: any): void {
    this.zone.run(() => this.router.navigate(['dashboard/negocioDetails'], { queryParams: { id: n.negocioId } }));
  }

  abrirNegocio(marker: MapMarker, n: any): void {
    this.fijada = true;
    this.seleccionada = null;
    this.negocioSel = n;
    this.abrirGlobo(marker);
  }

  cargarCasas(): void {
    this.cargarNegociosMapa();
    this.cargando = true;
    this.errorMapa = '';
    this.http.get<any>(`${environment.apiUrl}/mapaCasas`).subscribe({
      next: (resp) => {
        const meta = resp?.metadata?.[0];
        if (meta && meta.code !== '00') this.errorMapa = (meta.date || meta.message || 'El servidor devolvio un error al armar el mapa') + ' (revisa el log del backend)';
        this.casas = (resp?.data || []).map((c: any) => ({ ...c, lat: Number(c.lat), lng: Number(c.lng) }));
        if (this.casas.length && !this.centrado) {
          this.centrado = true;
          this.center = {
            lat: this.casas.reduce((s, c) => s + c.lat, 0) / this.casas.length,
            lng: this.casas.reduce((s, c) => s + c.lng, 0) / this.casas.length
          };
        }
        this.cargando = false;
      },
      error: (e: any) => { console.error(e); this.errorMapa = 'No se pudo consultar /mapaCasas (revisa que el backend este reiniciado)'; this.cargando = false; }
    });
  }

  // Al pasar el cursor se muestra la lista de usuarios; al hacer clic queda
  // fija (para poder usar el link Detalle).
  fijada = false;

  // Vista de calle (Street View): los marcadores de las casas se siguen viendo
  // y el globo se abre sobre el panorama.
  private panorama?: google.maps.StreetViewPanorama;
  enVistaCalle = false;
  private temporizador: any;

  onMapInit(map: google.maps.Map): void {
    this.panorama = map.getStreetView();
    this.panorama.addListener('visible_changed', () => {
      this.zone.run(() => {
        this.enVistaCalle = !!this.panorama?.getVisible();
        this.infoWindow?.close();
        if (this.enVistaCalle) { this.fijada = true; this.casaAlFrente(); }
        else { this.fijada = false; this.seleccionada = null; }
      });
    });
    // Al moverse o girar en la vista de calle se muestra la casa que queda al frente.
    const cambio = () => {
      clearTimeout(this.temporizador);
      this.temporizador = setTimeout(() => this.zone.run(() => this.casaAlFrente()), 350);
    };
    this.panorama.addListener('position_changed', cambio);
    this.panorama.addListener('pov_changed', cambio);
  }

  // Casa mas cercana (hasta 45 m) dentro del campo de vision de la camara.
  private casaAlFrente(): void {
    if (!this.panorama?.getVisible()) return;
    const pos = this.panorama.getPosition();
    if (!pos) return;
    const heading = this.panorama.getPov().heading || 0;
    const R = 6378137, rad = Math.PI / 180;
    let mejor: MapaCasa | null = null, mejorPuntaje = Infinity;
    for (const c of this.visibles) {
      const dLat = (c.lat - pos.lat()) * rad, dLng = (c.lng - pos.lng()) * rad;
      const x = dLng * Math.cos(pos.lat() * rad) * R, y = dLat * R;
      const dist = Math.hypot(x, y);
      if (dist > 45) continue;
      const rumbo = (Math.atan2(x, y) / rad + 360) % 360;
      const dif = Math.abs(((rumbo - heading + 540) % 360) - 180);
      if (dif > 55) continue;
      const puntaje = dist + dif * 0.4;
      if (puntaje < mejorPuntaje) { mejorPuntaje = puntaje; mejor = c; }
    }
    if (mejor && mejor.casaId !== this.seleccionada?.casaId) {
      this.seleccionada = mejor;
      this.cargarFoto(mejor);
    } else if (!mejor) {
      this.seleccionada = null;
    }
  }

  cerrarTarjeta(): void { this.seleccionada = null; }

  private abrirGlobo(marker: MapMarker): void {
    // En vista de calle no se usa el globo de Google: la tarjeta lo reemplaza.
    if (this.panorama?.getVisible()) return;
    this.infoWindow.open(marker);
  }

  hover(marker: MapMarker, c: MapaCasa): void {
    if (this.fijada || this.enVistaCalle) return;
    this.negocioSel = null;
    this.seleccionada = c;
    this.cargarFoto(c);
    this.abrirGlobo(marker);
  }

  salir(): void {
    if (!this.fijada) this.infoWindow.close();
  }

  abrir(marker: MapMarker, c: MapaCasa): void {
    this.negocioSel = null;
    this.fijada = true;
    this.seleccionada = c;
    this.cargarFoto(c);
    this.abrirGlobo(marker);
  }

  cerrado(): void { this.fijada = false; this.negocioSel = null; }

  verUsuario(aguaUsuarioId: number): void {
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }
}
