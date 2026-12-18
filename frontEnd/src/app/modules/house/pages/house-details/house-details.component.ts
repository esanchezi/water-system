import { OpcionBuscable } from 'src/app/modules/shared/components/select-buscable/select-buscable.component';
import { Component, EventEmitter, NgZone, inject, Input, OnChanges, OnInit, Output, SimpleChanges, ViewChild } from '@angular/core';
import { GoogleMap } from '@angular/google-maps';
import { ActivatedRoute, Router } from '@angular/router';
import { FormBuilder, FormControl, FormGroup, Validators } from '@angular/forms';
import { WaterHouseModel, WaterUserModel } from 'src/app/modules/shared/models/WaterUser.model';
import { MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { HouseService } from 'src/app/modules/shared/services/house.service';
import { UserService } from 'src/app/modules/shared/services/user.service';
import { PreregistroUsuarioService } from 'src/app/modules/shared/services/preregistro-usuario.service';
import { PREREGISTRO_ESTATUS_PENDIENTE, PreregistroUsuarioModel } from 'src/app/modules/shared/models/PreregistroUsuario.model';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { MatDialog } from '@angular/material/dialog';
import { NewUserComponent } from '../../../user/components/new-user/new-user.component';
import { AvisoResponsablePagoService } from 'src/app/modules/shared/services/aviso-responsable-pago.service';
import { AvisoResponsablePagoModel } from 'src/app/modules/shared/models/AvisoResponsablePago.model';
import { debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import { CasaFotoModel, CasaFotoService } from 'src/app/modules/shared/services/casa-foto.service';
import Swal from 'sweetalert2';
import { NegocioModel, NegocioService } from 'src/app/modules/shared/services/negocio.service';
import { NegocioNuevoComponent } from '../../components/negocio-nuevo/negocio-nuevo.component';

interface UserSearchResult {
  aguaUsuarioId: number;
  noUsuario: number;
  nombreCompleto: string;
}

@Component({
  selector: 'app-house-details',
  templateUrl: './house-details.component.html',
  styleUrls: ['./house-details.component.css']
})
export class HouseDetailsComponent implements OnInit, OnChanges {

  // Modo embebido (pestaña Detalle de Casas): la casa llega por @Input en vez de por la URL.
  @Input() casaInput?: WaterHouseModel;
  @Output() guardado = new EventEmitter<void>();
  get embebido(): boolean { return !!this.casaInput; }

  ngOnChanges(ch: SimpleChanges): void {
    if (ch['casaInput'] && this.casaInput) {
      this.waterHouse = { ...this.casaInput };
      this.listPreregistro = [];
      this.historialResponsablePago = [];
      this.fotosCasa = [];
      this.configurarMapa();
      this.inicializarUsuarios();
      this.cargarAdeudoCasa();
      // El mapa ya existe (pestaña Detalle): se aplica la vista de la nueva casa.
      if (this.panorama) {
        if (this.waterHouse.svPano) this.abrirVistaGuardada(); else this.panorama.setVisible(false);
      }
    }
  }

  private readonly activatedRoute = inject(ActivatedRoute);
  private readonly router         = inject(Router);
  private readonly zone           = inject(NgZone);
  private readonly casaFotoService = inject(CasaFotoService);

  // ---- Fotos físicas de la casa (con historial) ----
  fotosCasa: CasaFotoModel[] = [];
  fotoUrls: Record<number, string> = {};
  nuevaFotoFecha = new Date().toISOString().slice(0, 10);
  nuevaFotoNota = '';
  subiendoFoto = false;

  cargarFotosCasa(): void {
    if (!this.waterHouse?.casaId) return;
    this.casaFotoService.listar(this.waterHouse.casaId).subscribe({
      next: (resp: any) => {
        this.fotosCasa = resp?.data || [];
        this.fotosCasa.forEach(f => {
          if (this.fotoUrls[f.fotoId]) return;
          this.casaFotoService.getArchivoBlob(f.fotoId).subscribe({
            next: (b: Blob) => this.fotoUrls[f.fotoId] = URL.createObjectURL(b),
            error: (e: any) => console.error('Error al cargar foto', e)
          });
        });
      },
      error: (e: any) => console.error('Error al consultar fotos de la casa', e)
    });
  }

  subirFotoCasa(event: Event): void {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0];
    if (!archivo || !this.waterHouse?.casaId) return;
    this.subiendoFoto = true;
    this.casaFotoService.subir(this.waterHouse.casaId, archivo, this.nuevaFotoFecha, this.nuevaFotoNota).subscribe({
      next: () => {
        this.subiendoFoto = false;
        this.nuevaFotoNota = '';
        input.value = '';
        this.cargarFotosCasa();
      },
      error: (e: any) => {
        this.subiendoFoto = false;
        input.value = '';
        Swal.fire({ icon: 'error', title: 'No se pudo subir la foto', text: e?.error?.metadata?.[0]?.message || '', confirmButtonText: 'Cerrar' });
      }
    });
  }

  cancelarFotoCasa(f: CasaFotoModel): void {
    Swal.fire({
      icon: 'question', title: 'Cancelar foto', text: 'La foto sale del historial visible (el archivo se conserva). ¿Continuar?',
      showCancelButton: true, confirmButtonText: 'Cancelar foto', cancelButtonText: 'Cerrar'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.casaFotoService.cancelar(f.fotoId).subscribe({ next: () => this.cargarFotosCasa(), error: (e: any) => console.error(e) });
    });
  }

  verFotoCasa(f: CasaFotoModel): void {
    const url = this.fotoUrls[f.fotoId];
    if (!url) return;
    Swal.fire({ imageUrl: url, imageAlt: 'Foto de la casa', title: f.fechaFoto || '', text: f.nota || '', width: 900, showConfirmButton: false, showCloseButton: true });
  }

  // Regresa a la lista de Casas, o directo a su pestaña Mapa.
  volverACasas(alMapa: boolean): void {
    this.router.navigate(['dashboard/houseList'], alMapa ? { queryParams: { tab: 'mapa' } } : {});
  }
  private readonly houseService   = inject(HouseService);
  private readonly userService    = inject(UserService);
  private readonly preregistroService = inject(PreregistroUsuarioService);
  private readonly catalogService = inject(CatalogService);
  private readonly avisoResponsablePagoService = inject(AvisoResponsablePagoService);
  private readonly fb             = inject(FormBuilder);
  private readonly dialog         = inject(MatDialog);

  waterHouse!: WaterHouseModel;
  listWaterUser: WaterUserModel[] = [];

  // Gente que vive en la casa pero aún no es un usuario de agua formal.
  listPreregistro: PreregistroUsuarioModel[] = [];
  readonly PREREGISTRO_PENDIENTE = PREREGISTRO_ESTATUS_PENDIENTE;
  preregistroForm: FormGroup = this.fb.group({
    nombre:          ['', Validators.required],
    telefono:        [''],
    observaciones:   [''],
    motivoPendiente: [''],
    // Negocio que nunca va a tener su propio usuario (ej. tiendita
    // atendida por el usuario del domicilio) pero que sí se cuenta en el
    // censo de negocios.
    esNegocio:       [false],
    giroNegocioId:   [null],
    motivoNoUsuarioId: [null],
    // Deuda aproximada -- estimación manual, no hay cargos reales todavía
    // porque esta persona no es usuario formal.
    deudaAportaciones:   [null],
    deudaMultasRecargos: [null],
    deudaObservaciones:  ['']
  });
  girosNegocio: CatalogOptionModel[] = [];
  opcionesGiro: OpcionBuscable[] = [];
  motivosNoUsuario: CatalogOptionModel[] = [];

  readonly DEFAULT_COORDS: google.maps.LatLngLiteral = {
    lat: 21.04386,
    lng: -101.56864
  };

  center!: google.maps.LatLngLiteral;
  markerPosition!: google.maps.LatLngLiteral;
  zoom = 18;
  ubicacionModificada = false;

  // ---- Vista de calle (Street View) ----
  enVistaCalle = false;
  private panorama?: google.maps.StreetViewPanorama;

  onMapInit(map: google.maps.Map): void {
    this.panorama = map.getStreetView();
    this.panorama.addListener('visible_changed', () => {
      // El listener nativo de Google corre fuera de la zona de Angular: sin esto la
      // franja de botones no aparecia hasta que otra cosa disparaba la deteccion.
      this.zone.run(() => { this.enVistaCalle = !!this.panorama?.getVisible(); });
    });
    // Si la casa ya tiene una vista guardada, el mapa abre directamente en ella.
    if (this.waterHouse?.svPano) this.abrirVistaGuardada();
  }

  abrirVistaGuardada(): void {
    const h = this.waterHouse;
    if (!this.panorama || !h?.svPano) return;
    this.panorama.setPano(h.svPano);
    this.panorama.setPov({ heading: h.svHeading ?? 0, pitch: h.svPitch ?? 0 });
    this.panorama.setZoom(h.svZoom ?? 1);
    this.panorama.setVisible(true);
  }

  // Pone el marcador ~12 m al frente de la camara (hacia donde se ve).
  marcarCasaEnVista(): void {
    const pos = this.panorama?.getPosition();
    if (!pos || !this.panorama) return;
    const dist = 12;                       // metros
    const R = 6378137;
    const br = (this.panorama.getPov().heading || 0) * Math.PI / 180;
    const lat1 = pos.lat() * Math.PI / 180;
    const lng1 = pos.lng() * Math.PI / 180;
    const lat2 = Math.asin(Math.sin(lat1) * Math.cos(dist / R) + Math.cos(lat1) * Math.sin(dist / R) * Math.cos(br));
    const lng2 = lng1 + Math.atan2(Math.sin(br) * Math.sin(dist / R) * Math.cos(lat1), Math.cos(dist / R) - Math.sin(lat1) * Math.sin(lat2));
    this.markerPosition = { lat: lat2 * 180 / Math.PI, lng: lng2 * 180 / Math.PI };
    this.ubicacionModificada = true;
  }

  guardarVistaCalle(): void {
    if (!this.waterHouse || !this.panorama) return;
    const pov = this.panorama.getPov();
    const sv = {
      svPano: this.panorama.getPano(),
      svHeading: pov.heading,
      svPitch: pov.pitch,
      svZoom: this.panorama.getZoom()
    };
    this.guardarUbicacion(sv);
  }

  // Ficha del usuario en pestaña nueva, para no perder la casa que se esta viendo.
  verUsuario(u: any): void {
    if (!u?.aguaUsuarioId) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: u.aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }

  // Agregar usuario existente a esta casa (por N° de usuario, con autocompletado por nombre)
  userSearchCtrl = new FormControl('');
  userSearchResults: UserSearchResult[] = [];

  // Si el censo de personas está habilitado para cada usuario de la casa
  // (según la clasificación de uso capturada en app-user-uso) -- se
  // actualiza en vivo con cada cambio, no depende de recargar la página.
  censoHabilitadoPorUsuario = new Map<number, boolean>();

  // Historial de avisos de responsables de pago de esta casa -- se carga
  // bajo demanda al abrir el acordeón (mismo patrón que preregistro).
  historialResponsablePago: AvisoResponsablePagoModel[] = [];
  cargandoHistorialResponsablePago = false;

  ngOnInit(): void {
    this.activatedRoute.queryParams.subscribe(params => {
      if (this.casaInput) return;
      if (params?.['element']) {
        this.waterHouse = JSON.parse(params['element']);
      }
      this.configurarMapa();
      this.inicializarUsuarios();
      this.cargarAdeudoCasa();
    });

    this.catalogService.getOptionsByClave('NEGOCIO').subscribe({
      next: (opts) => {
        this.girosNegocio = opts;
        this.opcionesGiro = opts.map(g => ({ valor: g.catalogoOpcionesId, etiqueta: g.nombre }));
      },
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptionsByClave('MOTIVO_NOUSUARIO').subscribe({
      next: (opts) => this.motivosNoUsuario = opts,
      error: (e: any) => console.error(e)
    });

    this.userSearchCtrl.valueChanges.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      switchMap(term => {
        const value = typeof term === 'string' ? term.trim() : '';
        if (value.length < 2) return of([]);
        return this.userService.searchUsersByNumber(value);
      })
    ).subscribe({
      next: (results: UserSearchResult[]) => this.userSearchResults = results || [],
      error: () => this.userSearchResults = []
    });
  }

  // Texto mostrado en el input del autocomplete al seleccionar un usuario
  displayUser = (user: UserSearchResult): string => {
    return user?.nombreCompleto ? `N° ${user.noUsuario} - ${user.nombreCompleto}` : '';
  };

  onUserSelected(event: MatAutocompleteSelectedEvent): void {
    const user: UserSearchResult = event.option.value;
    if (!user?.aguaUsuarioId || !this.waterHouse?.casaId) return;

    Swal.fire({ title: 'Agregando usuario...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
    this.userService.assignHouse(user.aguaUsuarioId, this.waterHouse.casaId).subscribe({
      next: (resp: any) => {
        const added = resp?.data?.[0];
        if (added) {
          this.listWaterUser = [...this.listWaterUser, added];
          this.recalcularUsuariosVisibles();
        }
        this.limpiarBusquedaUsuario();
        Swal.fire({ icon: 'success', title: 'Usuario agregado', text: `Se asignó a ${user.nombreCompleto} a esta casa.`, confirmButtonText: 'Aceptar' });
      },
      error: (e: any) => {
        this.limpiarBusquedaUsuario();
        Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo agregar el usuario a la casa.', confirmButtonText: 'Cerrar' });
        console.error('Error al asignar casa', e);
      }
    });
  }

  // Limpia el campo de búsqueda de usuario y las opciones del autocomplete
  limpiarBusquedaUsuario(): void {
    this.userSearchCtrl.setValue('');
    this.userSearchResults = [];
  }

  // Permite reubicar el marcador de la casa haciendo click o arrastrando el pin
  onMapClick(event: google.maps.MapMouseEvent): void {
    if (!event.latLng) return;
    this.markerPosition = { lat: event.latLng.lat(), lng: event.latLng.lng() };
    this.ubicacionModificada = true;
  }

  onMarkerDragEnd(event: google.maps.MapMouseEvent): void {
    if (!event.latLng) return;
    this.markerPosition = { lat: event.latLng.lat(), lng: event.latLng.lng() };
    this.ubicacionModificada = true;
  }

  // Reubica el marcador usando el GPS del dispositivo (útil cuando la
  // ubicación guardada quedó mal capturada y hay que corregirla parado
  // frente a la casa, en vez de buscarla a mano en el mapa).
  obteniendoGps = false;

  onUsarUbicacionGps(): void {
    if (!navigator.geolocation) {
      Swal.fire({ icon: 'error', title: 'No disponible', text: 'Este dispositivo/navegador no soporta GPS.', confirmButtonText: 'Cerrar' });
      return;
    }
    this.obteniendoGps = true;
    navigator.geolocation.getCurrentPosition(
      (position) => {
        this.obteniendoGps = false;
        this.markerPosition = { lat: position.coords.latitude, lng: position.coords.longitude };
        this.center = this.markerPosition;
        this.zoom = 19;
        this.ubicacionModificada = true;
      },
      (error) => {
        this.obteniendoGps = false;
        const mensaje = error.code === error.PERMISSION_DENIED
          ? 'Debes permitir el acceso a tu ubicación para usar esta opción.'
          : 'No se pudo obtener tu ubicación GPS. Intenta de nuevo.';
        Swal.fire({ icon: 'error', title: 'No se pudo obtener la ubicación', text: mensaje, confirmButtonText: 'Cerrar' });
      },
      { enableHighAccuracy: true, timeout: 15000 }
    );
  }

  guardarUbicacion(extra: any = {}): void {
    if (!this.waterHouse) return;
    const data = {
      ...extra,
      casaNo:        this.waterHouse.casaNo,
      nombre:        this.waterHouse.nombre,
      observaciones: this.waterHouse.observaciones,
      lado:          this.waterHouse.lado,
      tipo:          this.waterHouse.tipo,
      calleId:       this.waterHouse.calleId,
      lat:           this.markerPosition.lat,
      lng:           this.markerPosition.lng
    };
    Swal.fire({ title: 'Guardando ubicación...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
    this.houseService.updateWaterHouse(this.waterHouse.casaId, data).subscribe({
      next: () => {
        this.waterHouse.lat = this.markerPosition.lat;
        this.waterHouse.lng = this.markerPosition.lng;
        this.center = this.markerPosition;
        this.ubicacionModificada = false;
        Object.assign(this.waterHouse, extra);
        Swal.fire({ icon: 'success', title: extra.svPano ? 'Vista guardada' : 'Ubicación actualizada', confirmButtonText: 'Aceptar' });
      },
      error: () => Swal.fire({ icon: 'error', title: 'Error', text: 'Ocurrió un problema al guardar la ubicación.', confirmButtonText: 'Cerrar' })
    });
  }

  @ViewChild(GoogleMap) private mapa?: GoogleMap;

  // El mapa se arma con el panel cerrado o en otra pestaña (tamaño 0), asi que al
  // mostrarlo hay que avisarle el nuevo tamaño y volver a centrarlo en la casa.
  recentrarMapa(): void {
    setTimeout(() => {
      const m = this.mapa?.googleMap;
      if (!m) return;
      google.maps.event.trigger(m, 'resize');
      m.setCenter(this.markerPosition);
    }, 150);
  }

  // ---- Adeudo de la casa (encabezado) ----
  adeudoCasa: { adeudoTotal: number; alCorriente: boolean; usuarios: any[] } | null = null;

  // Estado de pago de cada usuario de la casa para su encabezado: rojo con adeudo,
  // verde al corriente, gris en baja o sin dato.
  // Desglose del adeudo (luz, cargos y multas, mantenimiento) para el tooltip.
  desgloseAdeudo(user: any): string {
    const a = this.adeudoCasa?.usuarios?.find((x: any) => x.aguaUsuarioId === user?.aguaUsuarioId);
    if (!a || a.baja) return '';
    const f = (n: number) => '$' + Number(n || 0).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    return `Aportación de luz: ${f(a.luz)}\nCargos y multas: ${f(a.cargos)}\nMantenimiento: ${f(a.mantenimiento)}\nTotal: ${f(a.adeudoTotal)}`;
  }

  estadoUsuario(user: any): { texto: string; color: string; fondo: string; fila: string } {
    const a = this.adeudoCasa?.usuarios?.find((x: any) => x.aguaUsuarioId === user?.aguaUsuarioId);
    if (!a) return { texto: '', color: 'transparent', fondo: 'transparent', fila: '' };
    if (a.baja) return { texto: 'Baja', color: '#757575', fondo: '#eeeeee', fila: '#eeeeee' };
    if (a.adeudoTotal > 0) return { texto: 'Adeudo $' + Number(a.adeudoTotal).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }), color: '#c62828', fondo: '#ffebee', fila: '#ffcdd2' };
    return { texto: 'Al corriente', color: '#2e7d32', fondo: '#e8f5e9', fila: '#c8e6c9' };
  }

  private cargarAdeudoCasa(): void {
    this.adeudoCasa = null;
    const id = this.waterHouse?.casaId;
    if (!id) return;
    this.houseService.getAdeudoCasa(id).subscribe({
      next: (r: any) => this.adeudoCasa = r?.data?.[0] || null,
      error: (e: any) => console.error('No se pudo consultar el adeudo de la casa', e)
    });
  }

  private configurarMapa(): void {
    const lat = this.waterHouse?.lat ?? this.DEFAULT_COORDS.lat;
    const lng = this.waterHouse?.lng ?? this.DEFAULT_COORDS.lng;
    this.center = { lat, lng };
    this.markerPosition = { lat, lng };
    this.recentrarMapa();
  }

  // ---- Negocios de la casa ----
  private readonly negocioService = inject(NegocioService);
  negocios: NegocioModel[] = [];
  // Usuarios que se listan arriba: los que son responsables de un local se ven dentro de su local.
  usuariosVisibles: WaterUserModel[] = [];

  private recalcularUsuariosVisibles(): void {
    const ligados = new Set(this.negocios.map(n => n.aguaUsuarioId).filter((x): x is number => !!x));
    this.usuariosVisibles = this.listWaterUser.filter(u => !ligados.has(u.aguaUsuarioId));
  }

  usuarioDeNegocio(n: NegocioModel): any {
    return n.aguaUsuarioId ? this.listWaterUser.find(u => u.aguaUsuarioId === n.aguaUsuarioId) : null;
  }

  esPrimerLocalDeUsuario(n: NegocioModel): boolean {
    return this.negocios.find(x => x.aguaUsuarioId === n.aguaUsuarioId)?.negocioId === n.negocioId;
  }

  cargarNegocios(): void {
    const id = this.waterHouse?.casaId;
    if (!id) return;
    this.negocioService.porCasa(id).subscribe({
      next: (r: any) => { this.negocios = r?.data || []; this.recalcularUsuariosVisibles(); },
      error: () => { this.negocios = []; this.recalcularUsuariosVisibles(); }
    });
  }

  nombreUsuario(aguaUsuarioId?: number): string {
    const u: any = this.listWaterUser.find(x => x.aguaUsuarioId === aguaUsuarioId);
    if (!u) return `Usuario ${aguaUsuarioId}`;
    return `N° ${u.noUsuario} - ${[u.person?.nombre, u.person?.nombre2, u.person?.app, u.person?.apm].filter(Boolean).join(' ')}`;
  }

  private abrirNegocio(negocioId?: number, usuario?: any): void {
    if (!this.waterHouse?.casaId) return;
    this.dialog.open(NegocioNuevoComponent, {
      width: '720px', maxWidth: '95vw',
      data: {
        casaId: this.waterHouse.casaId,
        casaTexto: `#${this.waterHouse.casaNo ?? ''}`,
        lat: (this.waterHouse as any).lat, lng: (this.waterHouse as any).lng,
        negocioId,
        usuarioInicial: usuario ? { aguaUsuarioId: usuario.aguaUsuarioId, noUsuario: usuario.noUsuario, nombre: this.nombreCorto(usuario) } : undefined,
        nombreInicial: usuario ? (usuario.alias || this.nombreCorto(usuario)) : undefined,
        usuarios: this.listWaterUser.map((u: any) => ({
          aguaUsuarioId: u.aguaUsuarioId, noUsuario: u.noUsuario,
          nombre: [u.person?.nombre, u.person?.app].filter(Boolean).join(' ')
        }))
      }
    }).afterClosed().subscribe(ok => { if (ok) this.cargarNegocios(); });
  }

  agregarNegocio(): void { this.abrirNegocio(); }

  // Un usuario ya dado de alta que en realidad es un negocio: se abre el formulario con el usuario precargado.
  convertirEnNegocio(user: any): void { this.abrirNegocio(undefined, user); }

  private nombreCorto(u: any): string {
    return [u.person?.nombre, u.person?.nombre2, u.person?.app, u.person?.apm].filter(Boolean).join(' ');
  }

  // Color de la fila del local, igual que los usuarios: rojo debe, verde al corriente, gris baja o sin usuario.
  estadoNegocio(n: NegocioModel): { texto: string; color: string; fondo: string; fila: string } {
    switch (n.estadoPago) {
      case 'DEBE': return { texto: 'Adeudo $' + Number(n.adeudoResponsable || 0).toLocaleString('es-MX', { minimumFractionDigits: 2, maximumFractionDigits: 2 }), color: '#c62828', fondo: '#ffebee', fila: '#ffcdd2' };
      case 'AL_CORRIENTE': return { texto: 'Al corriente', color: '#2e7d32', fondo: '#e8f5e9', fila: '#c8e6c9' };
      case 'BAJA': return { texto: 'Baja', color: '#757575', fondo: '#eeeeee', fila: '#eeeeee' };
      case 'NO_APLICA': return { texto: 'No aplica pago', color: '#616161', fondo: '#eeeeee', fila: '#eeeeee' };
      default: return { texto: 'Sin usuario asignado', color: '#616161', fondo: '#eeeeee', fila: '#eeeeee' };
    }
  }

  verDetalleNegocio(n: NegocioModel): void {
    this.router.navigate(['dashboard/negocioDetails'], { queryParams: { id: n.negocioId } });
  }

  verResponsable(n: NegocioModel): void {
    if (n.aguaUsuarioId) this.verUsuario({ aguaUsuarioId: n.aguaUsuarioId } as any);
  }
  editarNegocio(n: NegocioModel): void { this.abrirNegocio(n.negocioId); }

  bajaNegocio(n: NegocioModel): void {
    if (!n.negocioId) return;
    Swal.fire({
      icon: 'warning', title: 'Dar de baja el local',
      text: 'Se quita su cuota por nivel. La casa y el usuario no se borran.',
      showCancelButton: true, confirmButtonText: 'Dar de baja', cancelButtonText: 'Cancelar'
    }).then(res => {
      if (!res.isConfirmed) return;
      this.negocioService.desactivar(n.negocioId!).subscribe({
        next: () => this.cargarNegocios(),
        error: () => Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo dar de baja el negocio.', confirmButtonText: 'Cerrar' })
      });
    });
  }

  private inicializarUsuarios(): void {
    this.listWaterUser = this.waterHouse?.listWaterUser || [];
    this.recalcularUsuariosVisibles();
    this.cargarNegocios();
  }

  trackByUser(index: number, user: WaterUserModel): number {
    return user.aguaUsuarioId;
  }

  onUsoCambio(user: WaterUserModel, evt: { esUsoDomestico: boolean; esUsoNegocio: boolean }): void {
    this.censoHabilitadoPorUsuario.set(user.aguaUsuarioId, evt.esUsoDomestico);
  }

  censoHabilitado(user: WaterUserModel): boolean {
    return this.censoHabilitadoPorUsuario.get(user.aguaUsuarioId) ?? false;
  }

  // Quita al usuario de esta casa sin borrarlo -- útil cuando se agregó
  // por error o el usuario ya no vive/atiende este domicilio.
  onQuitarUsuario(user: WaterUserModel): void {
    Swal.fire({
      icon: 'warning',
      title: 'Quitar usuario de la casa',
      text: `¿Confirmas quitar a ${user.person?.nombre || 'este usuario'} de esta casa? El usuario no se borra, solo se desvincula.`,
      showCancelButton: true,
      confirmButtonText: 'Quitar',
      cancelButtonText: 'Cancelar'
    }).then((result) => {
      if (!result.isConfirmed) return;
      this.userService.unassignHouse(user.aguaUsuarioId).subscribe({
        next: () => {
          this.listWaterUser = this.listWaterUser.filter(u => u.aguaUsuarioId !== user.aguaUsuarioId);
          this.recalcularUsuariosVisibles();
          Swal.fire({ icon: 'success', title: 'Usuario desvinculado', confirmButtonText: 'Aceptar' });
        },
        error: (e: any) => {
          console.error(e);
          Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo quitar el usuario de la casa.', confirmButtonText: 'Cerrar' });
        }
      });
    });
  }

  getPreregistros(): void {
    if (!this.waterHouse?.casaId) return;
    this.preregistroService.getByCasaId(this.waterHouse.casaId).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.[0]?.code === '00') {
          this.listPreregistro = resp.data || [];
        }
      },
      error: (e: any) => console.error('Error al cargar preregistros', e)
    });
  }

  onSavePreregistro(): void {
    if (this.preregistroForm.invalid || !this.waterHouse?.casaId) return;
    this.preregistroService.create(this.waterHouse.casaId, this.preregistroForm.value).subscribe({
      next: (resp: any) => {
        this.listPreregistro = resp.data || [];
        this.preregistroForm.reset();
      },
      error: (e: any) => {
        console.error(e);
        Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo agregar el preregistro.', confirmButtonText: 'Cerrar' });
      }
    });
  }

  // Abre el formulario normal de "Nuevo usuario", prellenado con el nombre
  // capturado en el preregistro. Al guardar exitosamente, esta casa y el
  // preregistro quedan enlazados automáticamente al usuario nuevo -- no
  // hace falta anotar el N° de usuario a mano ni abrir el alta por
  // separado.
  onConvertirAUsuario(item: PreregistroUsuarioModel): void {
    const dialogRef = this.dialog.open(NewUserComponent, {
      width: '900px',
      data: {
        preregistroId: item.preregistroId,
        casaIdDestino: this.waterHouse.casaId,
        nombrePrellenado: item.nombre
      }
    });
    dialogRef.afterClosed().subscribe((result: any) => {
      if (result === true) {
        Swal.fire({ icon: 'success', title: 'Usuario creado', text: 'Se enlazó a esta casa y el preregistro quedó marcado como convertido.', confirmButtonText: 'Aceptar' });
        this.getPreregistros();
      }
    });
  }

  onMarcarDescartado(item: PreregistroUsuarioModel): void {
    Swal.fire({
      title: 'Descartar preregistro',
      text: '¿Por qué ya no se va a convertir en usuario? (opcional)',
      input: 'text',
      inputLabel: 'Motivo',
      showCancelButton: true,
      confirmButtonText: 'Descartar',
      cancelButtonText: 'Cancelar'
    }).then((result) => {
      if (!result.isConfirmed) return;
      this.preregistroService.marcarDescartado(item.preregistroId, result.value).subscribe({
        next: () => this.getPreregistros(),
        error: (e: any) => {
          console.error(e);
          Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo descartar el registro.', confirmButtonText: 'Cerrar' });
        }
      });
    });
  }

  getHistorialResponsablePago(): void {
    if (!this.waterHouse?.casaId) return;
    this.cargandoHistorialResponsablePago = true;
    this.avisoResponsablePagoService.getHistorialPorCasa(this.waterHouse.casaId).subscribe({
      next: (resp: any) => {
        this.cargandoHistorialResponsablePago = false;
        if (resp.metadata?.code === '00') {
          this.historialResponsablePago = resp.data || [];
        }
      },
      error: (e: any) => {
        this.cargandoHistorialResponsablePago = false;
        console.error('Error al cargar historial de responsables de pago', e);
      }
    });
  }

  // Manda a la pantalla completa del módulo con la casa ya preseleccionada
  // (por queryParam) para armar/gestionar el aviso -- evita duplicar aquí
  // todo el formulario de personas.
  irAGenerarAvisoResponsablePago(): void {
    if (!this.waterHouse?.casaId) return;
    this.router.navigate(['dashboard/avisoResponsablePago'], {
      queryParams: { casaId: this.waterHouse.casaId }
    });
  }

  save(updatedHouse: WaterHouseModel): void {
    this.houseService.updateWaterHouse(updatedHouse.casaId, updatedHouse).subscribe({
      next: () => {
        Swal.fire({
          icon: 'success',
          title: 'Guardado correctamente',
          text: 'La información se actualizó.',
          confirmButtonText: 'Aceptar'
        });
        this.guardado.emit();
      },
      error: (e: any) => console.error('Error al actualizar casa', e)
    });
  }
}
