import { OpcionBuscable } from '../select-buscable/select-buscable.component';
import { Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges, ViewChild, inject } from '@angular/core';
import { FormBuilder, FormGroup } from '@angular/forms';
import Swal from 'sweetalert2';

import { CatalogOptionModel } from '../../models/Catalog.model';
import { WaterUserModel } from '../../models/WaterUser.model';
import { CatalogService } from '../../services/catalog.service';
import { UserService } from '../../services/user.service';
import { OpcionTarjeta } from '../selector-tarjetas/selector-tarjetas.component';
import { LocalLigadoComponent } from '../local-ligado/local-ligado.component';

// Clasificación de "uso" de un usuario/toma -- extraído de details-user
// para poder reutilizarlo también en la ficha de casa (house-details),
// donde antes no existía forma de capturar esto sin salir a la ficha
// completa del usuario. Guarda con un endpoint chico (updateUso) que
// solo toca estos campos, sin arriesgar pisar noUsuario/alias/cuota/etc.
//
// Árbol de clasificación:
// 1. Estatus de la toma -- si "Sin conexión", no se pregunta nada más.
// 2/3. Si está conectada, se pregunta habita domicilio / es renta.
// 4. Si habita domicilio -> uso doméstico automático, no se pregunta negocio.
// 6. Si es renta -> sí se pregunta doméstico/negocio (puede ser cualquiera).
// 5/7. Doméstico -> habilita censo de personas (ver usoCambio, lo escucha el padre).
// 8. Negocio -> habilita "censo de negocio" (giro + tamaño, aquí mismo).
@Component({
  selector: 'app-user-uso',
  templateUrl: './user-uso.component.html',
  styleUrls: ['./user-uso.component.css']
})
export class UserUsoComponent implements OnInit, OnChanges {
  @Input() usuario!: WaterUserModel;
  // La ficha completa del usuario trae su propio Guardar: ahi se oculta el de aqui.
  @Input() mostrarGuardar = true;
  // Casa del usuario (para crear su local ahi); si no llega, se toma del usuario.
  @Input() casaId: number | null = null;

  // El padre (ej. house-details) escucha esto para decidir si habilita
  // el acordeón de Censo de personas para este mismo usuario.
  @Output() usoCambio = new EventEmitter<{ esUsoDomestico: boolean; esUsoNegocio: boolean }>();
  // Valores capturados (para quien tenga su propio formulario, ej. la ficha completa del usuario).
  @Output() valoresCambio = new EventEmitter<Record<string, any>>();

  private readonly fb = inject(FormBuilder);
  private readonly catalogService = inject(CatalogService);
  private readonly userService = inject(UserService);

  form: FormGroup = this.fb.group({});
  estatusToma: CatalogOptionModel[] = [];
  girosNegocio: CatalogOptionModel[] = [];
  // Giros para la lista con búsqueda: "Ferretería · BAJO" (nombre y grupo).
  opcionesGiro: OpcionBuscable[] = [];

  ngOnInit(): void {
    const v = this.valoresDe(this.usuario);
    this.form = this.fb.group({
      fkEstatusTomaId: [v.fkEstatusTomaId],
      tieneToma: [v.tieneToma],
      habitaDomicilio: [v.habitaDomicilio],
      inmuebleRenta: [v.inmuebleRenta],
      inmuebleSinHabitar: [v.inmuebleSinHabitar],
      // Sin default: null significa "todavía no se elige", para no
      // confundir "sin contestar" con "confirmado doméstico".
      esNegocio: [v.esNegocio],
      giroNegocioId: [v.giroNegocioId],
      tieneLocal: [v.tieneLocal],
      localEnDomicilio: [v.localEnDomicilio],
      localRentadoPorUsuario: [v.localRentadoPorUsuario]
    });

    this.catalogService.getOptionsByClave('ESTATUS_TOMA').subscribe({
      next: (opts) => this.estatusToma = opts,
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptionsByClave('NEGOCIO').subscribe({
      next: (opts) => {
        this.girosNegocio = opts;
        this.opcionesGiro = opts.map(g => ({
          valor: g.catalogoOpcionesId,
          etiqueta: g.zonaNombre ? `${g.nombre} · ${g.zonaNombre}` : g.nombre
        }));
      },
      error: (e: any) => console.error(e)
    });

    this.emitUso();
    this.form.valueChanges.subscribe(() => this.emitUso());
  }

  // La ficha primero recibe al usuario con lo poco que trae el listado y, cuando
  // llega el detalle completo, cambia el objeto: si no se vuelve a leer, la toma,
  // la ocupación y el uso se quedan en blanco.
  ngOnChanges(cambios: SimpleChanges): void {
    if (cambios['usuario'] && !cambios['usuario'].firstChange && this.form?.controls?.['esNegocio']) {
      this.form.patchValue(this.valoresDe(this.usuario));
    }
  }

  private valoresDe(u: WaterUserModel | undefined) {
    return {
      fkEstatusTomaId: u?.estatusToma?.catalogoOpcionesId || (u as any)?.estatusTomaId || null,
      tieneToma: u?.tieneToma || false,
      habitaDomicilio: u?.habitaDomicilio || false,
      inmuebleRenta: u?.inmuebleRenta || false,
      inmuebleSinHabitar: u?.inmuebleSinHabitar || false,
      esNegocio: u?.esNegocio ?? null,
      giroNegocioId: u?.giroNegocioId || null,
      tieneLocal: u?.tieneLocal || false,
      localEnDomicilio: (u as any)?.localEnDomicilio || false,
      localRentadoPorUsuario: u?.localRentadoPorUsuario || false
    };
  }

  get tomaSinConexion(): boolean {
    const id = Number(this.form.value.fkEstatusTomaId);
    if (!id) return false;
    const nombre = (this.estatusToma.find(e => e.catalogoOpcionesId === id)?.nombre || '').trim().toLowerCase();
    return nombre === 'sin conexión' || nombre === 'sin conexion';
  }

  @ViewChild('localLigado') localLigado?: LocalLigadoComponent;

  // ---- Opciones de las tarjetas (componente app-selector-tarjetas) ----
  readonly opcionesToma: OpcionTarjeta[] = [
    { valor: true, icono: 'water_drop', titulo: 'Tiene toma', detalle: 'Conectada a la red del comité' },
    { valor: false, icono: 'block', titulo: 'Sin toma', detalle: 'No tiene toma propia' }
  ];
  readonly opcionesOcupacion: OpcionTarjeta[] = [
    { valor: 'HABITA', icono: 'home', titulo: 'Habita aquí', detalle: 'El usuario vive en el domicilio' },
    { valor: 'RENTA', icono: 'key', titulo: 'Es renta', detalle: 'Lo ocupa un tercero, no habita el usuario' },
    { valor: 'SIN_HABITAR', icono: 'foundation', titulo: 'Sin habitar', detalle: 'En construcción o vacío' }
  ];
  readonly opcionesUso: OpcionTarjeta[] = [
    { valor: false, icono: 'water_drop', titulo: 'Doméstico', detalle: 'Casa, familia, censo de personas' },
    { valor: true, icono: 'storefront', titulo: 'Negocio', detalle: 'Tienda, comida, taller, local' }
  ];
  readonly opcionesDondeSeVende: OpcionTarjeta[] = [
    { valor: true, icono: 'storefront', titulo: 'Local en la calle', detalle: 'Espacio físico dedicado' },
    { valor: 'CASA', icono: 'other_houses', titulo: 'Local en la casa', detalle: 'Local aparte donde vive el usuario' },
    { valor: false, icono: 'home_work', titulo: 'Desde la casa', detalle: 'Sin local aparte' }
  ];

  // Habita aquí / es renta / sin habitar son excluyentes; tocar la tarjeta elegida la
  // quita (queda sin contestar: los tres en falso).
  get ocupacion(): 'HABITA' | 'RENTA' | 'SIN_HABITAR' | null {
    const f = this.form.value;
    return f.habitaDomicilio ? 'HABITA' : f.inmuebleRenta ? 'RENTA' : f.inmuebleSinHabitar ? 'SIN_HABITAR' : null;
  }

  elegirOcupacion(o: 'HABITA' | 'RENTA' | 'SIN_HABITAR' | null): void {
    this.form.patchValue({
      habitaDomicilio: o === 'HABITA',
      inmuebleRenta: o === 'RENTA',
      inmuebleSinHabitar: o === 'SIN_HABITAR'
    });
  }

  elegirToma(tieneToma: boolean): void { this.form.patchValue({ tieneToma }); }

  elegirUso(esNegocio: boolean): void { this.form.patchValue({ esNegocio }); }

  // Tres respuestas sobre dónde se vende: true = local en la calle, 'CASA' = local
  // aparte dentro del domicilio donde vive, false = desde la casa sin local aparte.
  get dondeSeVende(): boolean | 'CASA' {
    const f = this.form.value;
    if (!f.tieneLocal) return false;
    return f.localEnDomicilio ? 'CASA' : true;
  }

  elegirDondeSeVende(valor: boolean | 'CASA' | null): void {
    this.form.patchValue({ tieneLocal: valor === true || valor === 'CASA', localEnDomicilio: valor === 'CASA' });
  }

  // Grupo del giro elegido (BAJO, MEDIO, COMIDA...).
  get grupoGiro(): string {
    const id = this.form.value.giroNegocioId;
    return this.girosNegocio.find(g => g.catalogoOpcionesId === id)?.zonaNombre || '';
  }

  // Nombre corto del usuario para el local que se cree desde aqui.
  get nombreUsuario(): string {
    const u: any = this.usuario;
    return [u?.person?.nombre ?? u?.nombre, u?.person?.app ?? u?.app].filter(Boolean).join(' ');
  }

  // esNegocio puede ser null ("todavía no se elige") en la rama de renta --
  // solo cuenta como doméstico o negocio cuando se elige explícitamente,
  // para no dar por hecho una respuesta que nadie confirmó.
  get esUsoDomestico(): boolean {
    const f = this.form.value;
    if (f.habitaDomicilio) return true;
    if (f.inmuebleRenta) return f.esNegocio === false;
    return false;
  }

  // Negocio: no depende de habitaDomicilio/inmuebleRenta -- basta con que
  // esté marcado explícitamente, ya sea junto con habitar el domicilio, en
  // la rama de renta (vía el radio), o solo, sin habitar ni ser renta.
  get esUsoNegocio(): boolean {
    return this.form.value.esNegocio === true;
  }

  private emitUso(): void {
    this.usoCambio.emit({ esUsoDomestico: this.esUsoDomestico, esUsoNegocio: this.esUsoNegocio });
    this.valoresCambio.emit(this.form.value);
  }

  onGuardar(): void {
    if (!this.usuario?.aguaUsuarioId) return;
    const f = this.form.value;
    const body = {
      estatusTomaId: f.fkEstatusTomaId || null,
      tieneToma: f.tieneToma,
      habitaDomicilio: f.habitaDomicilio,
      inmuebleRenta: f.inmuebleRenta,
      inmuebleSinHabitar: f.inmuebleSinHabitar,
      esNegocio: f.esNegocio,
      giroNegocioId: f.giroNegocioId || null,
      tieneLocal: f.tieneLocal,
      localEnDomicilio: f.tieneLocal && f.localEnDomicilio,
      localRentadoPorUsuario: f.localRentadoPorUsuario
    };

    Swal.fire({ title: 'Guardando...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
    this.userService.updateUso(this.usuario.aguaUsuarioId, body).subscribe({
      next: () => {
        this.localLigado?.recargar(); // el nivel del local depende de estos datos
        Swal.fire({ icon: 'success', title: 'Guardado correctamente', confirmButtonText: 'Aceptar' });
      },
      error: (e: any) => {
        console.error(e);
        Swal.fire({ icon: 'error', title: 'Error', text: 'Ocurrió un problema al guardar.', confirmButtonText: 'Cerrar' });
      }
    });
  }
}
