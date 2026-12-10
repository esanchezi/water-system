import { Component, Inject, inject, NgZone, OnInit, Optional } from '@angular/core';
import { FormBuilder, FormControl, FormGroup, Validators } from '@angular/forms';
import { forkJoin, of } from 'rxjs';
import { debounceTime, distinctUntilChanged, switchMap } from 'rxjs/operators';
import { UserService } from 'src/app/modules/shared/services/user.service';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { WaterHouseModel } from 'src/app/modules/shared/models/WaterUser.model';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { HouseService } from 'src/app/modules/shared/services/house.service';

@Component({
  selector: 'app-house-new-user',
  templateUrl: './house-new.component.html',
  styleUrls: ['./house-new.component.css']
})
export class HouseNewComponent implements OnInit {

  private readonly catalogService = inject(CatalogService);
  private readonly houseService   = inject(HouseService);
  private readonly fb             = inject(FormBuilder);
  private readonly dialogRef      = inject(MatDialogRef<HouseNewComponent>);
  private readonly zone           = inject(NgZone);
  private readonly userService    = inject(UserService);

  // ---- Usuarios a ligar a la casa al darla de alta ----
  userSearchCtrl = new FormControl('');
  userSearchResults: any[] = [];
  usuariosLigados: any[] = [];

  displayVacio = (): string => '';

  agregarUsuario(u: any): void {
    if (u?.aguaUsuarioId && !this.usuariosLigados.some(x => x.aguaUsuarioId === u.aguaUsuarioId)) {
      this.usuariosLigados = [...this.usuariosLigados, u];
    }
    this.userSearchCtrl.setValue('', { emitEvent: false });
    this.userSearchResults = [];
  }

  quitarUsuario(u: any): void {
    this.usuariosLigados = this.usuariosLigados.filter(x => x.aguaUsuarioId !== u.aguaUsuarioId);
  }

  // ---- Vista de calle (Street View) ----
  enVistaCalle = false;
  vistaGuardada = false;
  private sv: { svPano: string; svHeading: number; svPitch: number; svZoom: number } | null = null;
  private panorama?: google.maps.StreetViewPanorama;

  onMapInit(map: google.maps.Map): void {
    this.panorama = map.getStreetView();
    this.panorama.addListener('visible_changed', () => {
      this.zone.run(() => { this.enVistaCalle = !!this.panorama?.getVisible(); });
    });
  }

  // Pone el marcador ~12 m al frente de la camara (hacia donde se ve).
  marcarCasaEnVista(): void {
    const pos = this.panorama?.getPosition();
    if (!pos || !this.panorama) return;
    const dist = 12, R = 6378137;
    const br = (this.panorama.getPov().heading || 0) * Math.PI / 180;
    const lat1 = pos.lat() * Math.PI / 180, lng1 = pos.lng() * Math.PI / 180;
    const lat2 = Math.asin(Math.sin(lat1) * Math.cos(dist / R) + Math.cos(lat1) * Math.sin(dist / R) * Math.cos(br));
    const lng2 = lng1 + Math.atan2(Math.sin(br) * Math.sin(dist / R) * Math.cos(lat1), Math.cos(dist / R) - Math.sin(lat1) * Math.sin(lat2));
    this.setUbicacion(lat2 * 180 / Math.PI, lng2 * 180 / Math.PI);
  }

  // Recuerda la vista actual; se guarda junto con la casa al pulsar Guardar.
  guardarVistaCalle(): void {
    if (!this.panorama) return;
    const pov = this.panorama.getPov();
    this.sv = { svPano: this.panorama.getPano(), svHeading: pov.heading, svPitch: pov.pitch, svZoom: this.panorama.getZoom() };
    this.vistaGuardada = true;
  }

  onMarkerDragEnd(event: google.maps.MapMouseEvent): void {
    if (event.latLng) this.setUbicacion(event.latLng.lat(), event.latLng.lng());
  }

  private setUbicacion(lat: number, lng: number): void {
    this.markerPosition = { lat, lng };
    this.form.patchValue({ lat, lng });
  }

  constructor(@Optional() @Inject(MAT_DIALOG_DATA) private data: { lat?: number; lng?: number } | null) { }

  waterHouse!: WaterHouseModel;
  form!: FormGroup;

  // Catálogo id 15 = Calle. Se carga completo una sola vez y luego se
  // filtra en el cliente según la Sección elegida (cada calle puede tener
  // una sección asignada desde Catálogos -- ver zonaId en CatalogOptionModel).
  secciones: CatalogOptionModel[] = [];
  private todasLasCalles: CatalogOptionModel[] = [];
  callesDeSeccion: CatalogOptionModel[] = [];

  readonly lados = [
    { value: 'D', label: 'Derecho' },
    { value: 'I', label: 'Izquierdo' }
  ];

  // Mapa default (León, Los López)
  center           = { lat: 21.0447844, lng: -101.5706873 };
  zoom             = 15;
  markerPosition   = { lat: 21.0447844, lng: -101.5706873 };

  ngOnInit(): void {
    this.form = this.fb.group({
      casaId:        [null],
      seccionId:     [null, Validators.required],
      calleId:       [{ value: null, disabled: true }, Validators.required],
      casaNo:        [null, Validators.required],
      nombre:        [''],
      lado:          [''],
      tipo:          ['CASA'],
      sinToma:       [false],
      observaciones: [''],
      lat:           [this.center.lat],
      lng:           [this.center.lng]
    });
    this.userSearchCtrl.valueChanges.pipe(
      debounceTime(300), distinctUntilChanged(),
      switchMap(term => {
        const v = typeof term === 'string' ? term.trim() : '';
        return v.length < 2 ? of([]) : this.userService.searchUsersByNumber(v);
      })
    ).subscribe({
      next: (r: any) => this.userSearchResults = Array.isArray(r) ? r : (r?.data || []),
      error: () => this.userSearchResults = []
    });
    if (this.data?.lat != null && this.data?.lng != null) {
      // Viene del mapa: la ubicacion ya fue elegida ahi.
      this.setUbicacion(this.data.lat, this.data.lng);
      this.center = { lat: this.data.lat, lng: this.data.lng };
      this.zoom = 19;
    } else {
      this.usarUbicacionActual();
    }
    this.cargarSeccionesYCalles();
  }

  private cargarSeccionesYCalles(): void {
    this.catalogService.getOptionsByClave('SECCIONES_COLONIA').subscribe({
      next: (opts) => this.secciones = [...opts].sort((a, b) => a.nombre.localeCompare(b.nombre)),
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptions(15).subscribe({
      next: (opts) => this.todasLasCalles = opts,
      error: (e: any) => console.error(e)
    });
  }

  // Primero se elige la Sección; la Calle solo se habilita y se llena
  // hasta entonces, filtrada a las calles que ya tienen esa sección
  // asignada (desde Catálogos -- Calle -> Zona/Sección).
  onSeccionChange(seccionId: number | null): void {
    this.form.patchValue({ calleId: null });
    if (!seccionId) {
      this.callesDeSeccion = [];
      this.form.get('calleId')?.disable();
      return;
    }
    this.callesDeSeccion = this.todasLasCalles
      .filter(c => c.zonaId === seccionId)
      .sort((a, b) => a.nombre.localeCompare(b.nombre));
    this.form.get('calleId')?.enable();
  }

  // Una casa nueva nunca tiene ubicación guardada todavía, así que en vez de
  // arrancar siempre en el centro fijo (León, Los López), intentamos usar la
  // ubicación real del dispositivo -- útil cuando se está dando de alta la
  // casa estando físicamente ahí (ej. desde la tablet). Si el navegador no
  // soporta geolocalización o el usuario no da permiso, se deja el centro
  // por default sin interrumpir el flujo.
  private usarUbicacionActual(): void {
    if (!('geolocation' in navigator)) return;
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const ubicacionActual = { lat: pos.coords.latitude, lng: pos.coords.longitude };
        this.center = ubicacionActual;
        this.markerPosition = ubicacionActual;
        this.form.patchValue(ubicacionActual);
      },
      (err) => console.warn('No se pudo obtener la ubicación actual', err),
      { enableHighAccuracy: true, timeout: 8000 }
    );
  }

  onMapClick(event: google.maps.MapMouseEvent): void {
    if (event.latLng) {
      this.markerPosition = {
        lat: event.latLng.lat(),
        lng: event.latLng.lng()
      };
      this.form.patchValue({
        lat: this.markerPosition.lat,
        lng: this.markerPosition.lng
      });
    }
  }

  save(): void {
    if (this.form.invalid) return;
    // seccionId es solo un filtro en pantalla para llegar a la calle
    // correcta -- agua_casa no guarda sección, así que no se manda.
    const { seccionId, ...payload }: any = { ...this.form.getRawValue(), ...(this.sv || {}) };
    this.houseService.addHouse(payload).subscribe({
      next: (resp: any) => {
        const casaId = resp?.data?.[0]?.casaId ?? resp?.casaId;
        if (!casaId || !this.usuariosLigados.length) { this.dialogRef.close(true); return; }
        // La casa ya quedo creada; se ligan los usuarios elegidos.
        forkJoin(this.usuariosLigados.map(u => this.userService.assignHouse(u.aguaUsuarioId, casaId))).subscribe({
          next: () => this.dialogRef.close(true),
          error: (e: any) => { console.error('Casa creada, pero no se pudieron ligar los usuarios', e); this.dialogRef.close(true); }
        });
      },
      error: (e: any) => console.error('Error al crear casa', e)
    });
  }

  cancel(): void {
    this.dialogRef.close(false);
  }
}
