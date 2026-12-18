import { Component, Inject, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, FormControl, FormGroup } from '@angular/forms';
import { Router } from '@angular/router';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of, Subscription } from 'rxjs';
import { debounceTime, distinctUntilChanged, switchMap } from 'rxjs/operators';
import Swal from 'sweetalert2';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { UserService } from 'src/app/modules/shared/services/user.service';
import { OpcionTarjeta } from 'src/app/modules/shared/components/selector-tarjetas/selector-tarjetas.component';
import { NegocioBaseUsuarioModel, NegocioCuotaModel, NegocioModel, NegocioService } from 'src/app/modules/shared/services/negocio.service';

export interface NegocioNuevoData {
  // Sin casaId = local suelto (ej. una carniceria sin casa): requiere punto en el mapa.
  casaId?: number | null;
  casaTexto?: string;
  // Ubicación de la casa: punto de partida del mapa del local.
  lat?: number | null;
  lng?: number | null;
  usuarios?: { aguaUsuarioId: number; noUsuario: number; nombre: string }[];
  // Si se edita un local ya registrado.
  negocioId?: number;
  // Convertir un usuario existente en negocio: llega precargado como responsable.
  usuarioInicial?: { aguaUsuarioId: number; noUsuario: number; nombre: string };
  nombreInicial?: string;
}

// Alta / edicion de un LOCAL o NEGOCIO. Pertenece a una casa (expediente);
// el usuario es opcional y, si lo tiene, ES LA FUENTE del giro, donde se vende
// y la ocupacion (se muestran en lectura, no se vuelven a preguntar). El nivel
// se sugiere en vivo con las reglas del servidor (una sola fuente de la regla).
@Component({
  selector: 'app-negocio-nuevo',
  templateUrl: './negocio-nuevo.component.html'
})
export class NegocioNuevoComponent implements OnInit, OnDestroy {

  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(MatDialogRef<NegocioNuevoComponent>);
  private readonly negocioService = inject(NegocioService);
  private readonly catalogService = inject(CatalogService);
  private readonly userService = inject(UserService);
  private readonly router = inject(Router);
  private readonly subs = new Subscription();

  constructor(@Inject(MAT_DIALOG_DATA) public data: NegocioNuevoData) { }

  form!: FormGroup;
  giros: CatalogOptionModel[] = [];
  niveles: any[] = [];
  cuota: NegocioCuotaModel | null = null;
  guardando = false;

  // ---- Punto propio del local (puede estar en otra calle que la casa) ----
  puntoLocal: google.maps.LatLngLiteral | null = null;
  mapaCentro: google.maps.LatLngLiteral = { lat: 21.0447844, lng: -101.5706873 };

  private casaPunto(): google.maps.LatLngLiteral {
    const lat = Number(this.data.lat), lng = Number(this.data.lng);
    return isFinite(lat) && isFinite(lng) && this.data.lat != null ? { lat, lng } : this.mapaCentro;
  }

  alternarOtroPunto(): void {
    if (this.f.otroPunto) {
      this.mapaCentro = this.casaPunto();
      // Arranca junto a la casa para arrastrarlo al local.
      if (!this.puntoLocal) this.puntoLocal = { ...this.mapaCentro };
    } else {
      this.puntoLocal = null;
    }
  }

  get sinCasa(): boolean { return !this.data.casaId; }

  moverPunto(e: google.maps.MapMouseEvent): void {
    if (e.latLng) this.puntoLocal = { lat: e.latLng.lat(), lng: e.latLng.lng() };
  }

  // Usuario del negocio (ya registrado como usuario).
  userSearchCtrl = new FormControl('');
  userSearchResults: any[] = [];
  usuario: { aguaUsuarioId: number; noUsuario: number; nombre: string } | null = null;
  // Datos del usuario (giro, donde se vende, ocupacion): se leen de su ficha.
  base: NegocioBaseUsuarioModel | null = null;

  ngOnInit(): void {
    this.form = this.fb.group({
      nombre: [''],
      tieneLocal: [null],
      otroPunto: [false],
      usoAgua: ['TIENE_BANO_O_LLAVE'],
      giroId: [null],
      tipoOcupacion: [null],
      abreDiario: [null],
      tamano: [null],
      conAjuste: [false],
      nivelAsignadoId: [null],
      montoEspecial: [null],
      motivoAjuste: ['']
    });

    this.catalogService.getOptionsByClave('NEGOCIO').subscribe({
      next: (o) => this.giros = [...o].filter(x => x.estatus === 1).sort((a, b) => a.nombre.localeCompare(b.nombre)),
      error: (e: any) => console.error(e)
    });
    this.negocioService.niveles().subscribe({
      next: (r: any) => this.niveles = (r?.data || []).filter((n: any) => n.vigencia === Math.max(...(r.data || []).map((x: any) => x.vigencia || 0))),
      error: (e: any) => console.error(e)
    });

    this.subs.add(this.userSearchCtrl.valueChanges.pipe(
      debounceTime(300), distinctUntilChanged(),
      switchMap(term => {
        const v = typeof term === 'string' ? term.trim() : '';
        return v.length < 2 ? of([]) : this.userService.searchUsersByNumber(v);
      })
    ).subscribe({
      next: (r: any) => this.userSearchResults = Array.isArray(r) ? r : (r?.data || []),
      error: () => this.userSearchResults = []
    }));

    if (!this.data.casaId && !this.data.negocioId) {
      // Local sin casa: su punto en el mapa es obligatorio.
      this.form.patchValue({ otroPunto: true }, { emitEvent: false });
      this.mapaCentro = this.casaPunto();
      this.puntoLocal = { ...this.mapaCentro };
    }
    if (this.data.negocioId) {
      this.cargarExistente(this.data.negocioId);
    } else if (this.data.usuarioInicial) {
      this.usuario = { ...this.data.usuarioInicial };
      this.form.patchValue({ nombre: this.data.nombreInicial || '' }, { emitEvent: false });
      this.cargarBase();
    }

    // Recalcula la sugerencia en vivo con cada respuesta.
    this.subs.add(this.form.valueChanges.pipe(debounceTime(200)).subscribe(() => this.recalcular()));
  }

  ngOnDestroy(): void { this.subs.unsubscribe(); }

  private cargarExistente(negocioId: number): void {
    this.negocioService.porId(negocioId).subscribe((r: any) => {
      const n: NegocioModel | undefined = r?.data?.[0];
      if (!n) return;
      if (n.aguaUsuarioId) {
        const known = (this.data.usuarios || []).find(x => x.aguaUsuarioId === n.aguaUsuarioId);
        this.usuario = known ? { ...known } : { aguaUsuarioId: n.aguaUsuarioId, noUsuario: n.usuarioNo || 0, nombre: n.usuarioNombre || '' };
        this.cargarBase();
      }
      const ajuste = n.montoEspecial != null || (n.nivelAsignadoId != null && n.nivelAsignadoId !== n.nivelSugeridoId);
      if (n.lat != null && n.lng != null) {
        this.puntoLocal = { lat: Number(n.lat), lng: Number(n.lng) };
        this.mapaCentro = { ...this.puntoLocal };
      }
      this.form.patchValue({
        nombre: n.nombre || '',
        otroPunto: n.lat != null && n.lng != null,
        tieneLocal: n.tieneLocal ?? null, usoAgua: n.usoAgua, giroId: n.giroId, tipoOcupacion: n.tipoOcupacion,
        abreDiario: n.abreDiario, tamano: n.tamano,
        conAjuste: ajuste, nivelAsignadoId: n.nivelAsignadoId, montoEspecial: n.montoEspecial, motivoAjuste: n.motivoAjuste || ''
      });
    });
  }

  // ---- Paso 1: nombre del local y usuario responsable (opcional) ----
  displayVacio = (): string => '';

  elegirUsuario(u: any): void {
    this.usuario = { aguaUsuarioId: u.aguaUsuarioId, noUsuario: u.noUsuario, nombre: u.nombreCompleto || '' };
    this.userSearchCtrl.setValue('', { emitEvent: false });
    this.userSearchResults = [];
    this.cargarBase();
  }

  // Abre la ficha del usuario en otra pestaña para marcarlo como negocio y capturar su giro.
  abrirFichaUsuario(): void {
    if (!this.usuario) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], { queryParams: { element: JSON.stringify({ usuarioId: this.usuario.aguaUsuarioId }) } });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }

  quitarUsuario(): void { this.usuario = null; this.base = null; this.recalcular(); }

  // Lee del usuario su giro, donde se vende y ocupacion, y los usa para el calculo.
  cargarBase(): void {
    if (!this.usuario) { this.base = null; return; }
    this.negocioService.baseUsuario(this.usuario.aguaUsuarioId).subscribe({
      next: (r: any) => {
        this.base = r?.data?.[0] || null;
        if (this.base) {
          this.form.patchValue({
            giroId: this.base.giroId ?? null,
            tieneLocal: this.base.tieneLocal ?? null,
            tipoOcupacion: this.base.tipoOcupacion ?? null
          }, { emitEvent: false });
        }
        this.recalcular();
      },
      error: () => { this.base = null; }
    });
  }

  // El usuario esta listo para ligarse: marcado como negocio, con giro, y sin otro local.
  get usuarioListo(): boolean {
    const b = this.base;
    return !!b && b.esNegocio && !!b.giroId && b.tieneLocal != null && (!b.habitaDomicilio || !!b.localEnDomicilio)
      && !(b.negocioIdExistente && b.negocioIdExistente !== this.data.negocioId);
  }

  // ---- Reglas de pantalla ----
  get f(): any { return this.form.value; }
  get sinAgua(): boolean { return this.f.usoAgua === 'NO_USA'; }
  get giroSel(): CatalogOptionModel | undefined { return this.giros.find(g => g.catalogoOpcionesId === this.f.giroId); }
  get grupoNombre(): string { return this.giroSel?.zonaNombre || ''; }
  get esEspecial(): boolean { return !!this.cuota?.nivelEspecial; }
  // El motivo es obligatorio con cuota especial o con nivel distinto al sugerido.
  get requiereMotivo(): boolean { return this.f.conAjuste || this.esEspecial; }
  get sugeridoOpcion(): any { return this.niveles.find(n => n.nivel?.catalogoOpcionesId === this.cuota?.nivelId); }

  // Opciones de las tarjetas (componente compartido app-selector-tarjetas).
  readonly opcionesDondeSeVende: OpcionTarjeta[] = [
    { valor: true, icono: 'storefront', titulo: 'Tiene local', detalle: 'En la calle' },
    { valor: false, icono: 'home_work', titulo: 'Desde la misma casa', detalle: 'Sin local aparte' }
  ];
  readonly opcionesUsoAgua: OpcionTarjeta[] = [
    { valor: 'TIENE_BANO_O_LLAVE', icono: 'water_drop', titulo: 'Tiene baño o llave' },
    { valor: 'COMPARTE_USUARIO', icono: 'people', titulo: 'Comparte con el usuario' },
    { valor: 'NO_USA', icono: 'block', titulo: 'No usa' }
  ];
  readonly opcionesOcupacion: OpcionTarjeta[] = [
    { valor: 'RENTADO', icono: 'key', titulo: 'Rentado' },
    { valor: 'USUARIO', icono: 'person', titulo: 'Del mismo usuario' }
  ];

  // Una tarjeta elegida actualiza el campo del formulario.
  elegir(campo: 'tieneLocal' | 'usoAgua' | 'tipoOcupacion', valor: any): void {
    this.form.patchValue({ [campo]: valor });
    if (campo === 'tieneLocal') this.onTieneLocalChange();
  }

  onTieneLocalChange(): void {
    // Si se vende desde la misma casa, lo normal es que sea del mismo usuario.
    if (this.f.tieneLocal === false && !this.f.tipoOcupacion) {
      this.form.patchValue({ tipoOcupacion: 'USUARIO' });
    }
  }

  private payload(): NegocioModel {
    const f = this.f;
    const ajuste = !!f.conAjuste;
    return {
      nombre: (f.nombre || '').trim(),
      aguaUsuarioId: this.usuario?.aguaUsuarioId ?? null,
      casaId: this.data.casaId ?? null,
      tieneLocal: f.tieneLocal,
      lat: f.otroPunto && this.puntoLocal ? this.puntoLocal.lat : null,
      lng: f.otroPunto && this.puntoLocal ? this.puntoLocal.lng : null,
      usoAgua: f.usoAgua,
      giroId: f.giroId,
      tipoOcupacion: f.tipoOcupacion,
      abreDiario: f.abreDiario,
      tamano: f.tamano,
      nivelAsignadoId: ajuste ? f.nivelAsignadoId : null,
      montoEspecial: ajuste ? f.montoEspecial : null,
      motivoAjuste: ajuste ? f.motivoAjuste : null
    };
  }

  recalcular(): void {
    const f = this.f;
    if (f.usoAgua !== 'NO_USA' && (!f.giroId || !f.tipoOcupacion)) { this.cuota = null; return; }
    this.negocioService.sugerir(this.payload()).subscribe({
      next: (r: any) => this.cuota = r?.data?.[0] || null,
      error: () => this.cuota = null
    });
  }

  get puedeGuardar(): boolean {
    if (!(this.f.nombre || '').trim() || !this.cuota || this.cuota.faltaInformacion || this.guardando) return false;
    if (this.usuario ? !this.usuarioListo : this.f.tieneLocal === null) return false;
    if (this.sinCasa && !this.puntoLocal) return false;
    if (this.requiereMotivo && !(this.f.motivoAjuste || '').trim()) return false;
    if (this.f.conAjuste && this.f.nivelAsignadoId == null && this.f.montoEspecial == null) return false;
    return true;
  }

  guardar(): void {
    if (!this.puedeGuardar) return;
    this.guardando = true;
    const body = this.payload();
    // El motivo tambien es obligatorio cuando el nivel es Especial.
    if (this.esEspecial && !body.motivoAjuste) body.motivoAjuste = this.f.motivoAjuste;
    const op$ = this.data.negocioId
      ? this.negocioService.actualizar(this.data.negocioId, body)
      : this.negocioService.crear(body);
    op$.subscribe({
      next: (r: any) => {
        this.guardando = false;
        const ok = r?.metadata?.[0]?.code === '00';
        if (ok) {
          const texto: string = r?.metadata?.[0]?.date || '';
          const aviso = texto.includes('Cuota del usuario') ? texto.substring(texto.indexOf('Cuota del usuario')) : '';
          if (aviso) Swal.fire({ icon: 'success', title: 'Local guardado', text: aviso, timer: 4000, showConfirmButton: true });
          this.dialogRef.close(true);
        } else {
          Swal.fire({ icon: 'error', title: 'No se pudo guardar', text: r?.metadata?.[0]?.date || 'Intenta de nuevo', confirmButtonText: 'Cerrar' });
        }
      },
      error: () => {
        this.guardando = false;
        Swal.fire({ icon: 'error', title: 'Error', text: 'Ocurrió un problema al guardar el local.', confirmButtonText: 'Cerrar' });
      }
    });
  }

  cancelar(): void { this.dialogRef.close(false); }
}
