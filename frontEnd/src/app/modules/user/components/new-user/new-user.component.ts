import { Component, Inject, OnInit, Optional, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { FeeModel } from 'src/app/modules/shared/models/Fee.model';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { FeeService } from 'src/app/modules/shared/services/fee.service';
import { UserService } from 'src/app/modules/shared/services/user.service';
import { PreregistroUsuarioService } from 'src/app/modules/shared/services/preregistro-usuario.service';

// Cuando se abre "copiando" a otro usuario ya existente (mismo domicilio,
// otro integrante de la familia con su propia toma/cuenta): se prellenan
// datos personales y domicilio, pero N° Usuario, Cuota y Observaciones se
// quedan en blanco porque son justo lo que cambia entre uno y otro.
//
// Cuando se abre desde "convertir a usuario" de un preregistro: se prellena
// el nombre capturado en el preregistro (tal cual, sin separar en
// nombre/apellidos porque ahí solo se guardó como texto libre), y al
// guardar exitosamente se enlaza automáticamente esta casa al usuario nuevo
// y se marca el preregistro como convertido -- todo en un solo paso, sin
// que la usuaria tenga que anotar el N° de usuario a mano después.
export interface NewUserDialogData {
  copyFrom?: any;
  preregistroId?: number;
  casaIdDestino?: number;
  nombrePrellenado?: string;
  // Se llama con el usuario recién creado (ej. para ligarle cartas ya entregadas).
  onCreado?: (usuario: any) => void;
}

@Component({
  selector: 'app-new-user',
  templateUrl: './new-user.component.html',
  styleUrls: ['./new-user.component.css']
})
export class NewUserComponent implements OnInit {

  public userForm!: FormGroup;
  private readonly dialogRef      = inject(MatDialogRef);
  private readonly fb             = inject(FormBuilder);
  private readonly catalogService = inject(CatalogService);
  private readonly feeService     = inject(FeeService);
  private readonly userService    = inject(UserService);
  private readonly preregistroService = inject(PreregistroUsuarioService);

  constructor(@Optional() @Inject(MAT_DIALOG_DATA) public data: NewUserDialogData) { }

  listFee: FeeModel[]           = [];

  // Catálogos por clave — sin IDs hardcodeados
  secciones:     CatalogOptionModel[] = [];
  frecuencias:   CatalogOptionModel[] = [];
  estatusPago:   CatalogOptionModel[] = [];
  estatusComites: CatalogOptionModel[] = [];
  // Usuario con corte: N de usuario 10001+ y estatus de Comite "corte".
  conCorte = false;

  onCorteChange(checked: boolean): void {
    this.conCorte = checked;
    if (checked) {
      this.userService.getSiguienteNoUsuarioCorte().subscribe({
        next: (n: number) => this.userForm.patchValue({ noUsuario: n }),
        error: (e: any) => console.error(e)
      });
    } else {
      this.userForm.patchValue({ noUsuario: '' });
      this.sugerirNoUsuario();
    }
  }

  private get estatusCorteId(): number | null {
    const o = this.estatusComites.find(e => /corte/i.test(e.nombre));
    return o ? o.catalogoOpcionesId : null;
  }

  // Catálogo de calles (catálogo id 15, mismo que usa Nueva casa), filtrado
  // por la Sección elegida. "calle" es un select amarrado directo a este
  // catálogo (ya no texto libre) -- el catálogo se completó y se normalizó
  // el dato existente en `direccion.calle` para que coincidiera exacto
  // (ver auditoría de sept. 2026 con Ely). Si en el futuro se abre una
  // calle nueva, hay que darla de alta primero en Catálogos.
  calles:           CatalogOptionModel[] = [];
  callesFiltradas:  CatalogOptionModel[] = [];

  private readonly anioActual = new Date().getFullYear();
  private readonly ID_FRECUENCIA_DEFAULT = '54';
  private readonly ID_SECCION_DEFAULT   = '1';

  ngOnInit(): void {
    this.initForm();
    this.loadCatalogs();
    this.getAmounts();
    this.aplicarCopia();
    this.aplicarPrellenadoPreregistro();
    this.sugerirNoUsuario();
  }

  // N° de usuario sugerido: el último registrado + 1 (sin contar 10000 o más).
  private sugerirNoUsuario(): void {
    if (this.userForm.get('noUsuario')?.value) return;
    this.userService.getSiguienteNoUsuario().subscribe({
      next: (n: number) => {
        if (!this.userForm.get('noUsuario')?.value) this.userForm.patchValue({ noUsuario: n });
      },
      error: (e: any) => console.error(e)
    });
  }

  private initForm(): void {
    this.userForm = this.fb.group({
      fkIdCuota:          [null, Validators.required],
      fkFrecuenciaPagoId: [this.ID_FRECUENCIA_DEFAULT, Validators.required],
      estatusPagoId:      [''],
      noUsuario:          ['', Validators.required],
      alias:              [''],
      // Sin default a "true" a propósito -- que se marque explícitamente,
      // así no se activa el censo/uso solo por crear el usuario.
      habitaDomicilio:    [false, Validators.required],
      tieneToma:          [false, Validators.required],
      observaciones:      [''],
      email:              [''],
      nombre:             ['', Validators.required],
      nombre2:            [''],
      app:                ['', Validators.required],
      apm:                [''],
      fkIdSeccion:        [this.ID_SECCION_DEFAULT, Validators.required],
      calle:              ['', Validators.required],
      numero:             [''],
      referencia:         [''],
      entreCalle1:        [''],
    });
  }

  get esCopia(): boolean {
    return !!this.data?.copyFrom;
  }

  // Copia datos personales, domicilio y demás datos del usuario "fuente"
  // (viene de details/{usuarioId}) a este formulario -- todo excepto
  // N° Usuario, Cuota y Observaciones, que se dejan en blanco a propósito
  // porque son justo lo que cambia entre uno y otro usuario de la misma casa.
  private aplicarCopia(): void {
    const u = this.data?.copyFrom;
    if (!u) return;

    this.userForm.patchValue({
      fkFrecuenciaPagoId: u.frecuenciaPagoId ?? this.ID_FRECUENCIA_DEFAULT,
      estatusPagoId:      u.estatusPagoId ?? '',
      habitaDomicilio:    u.habitaDomicilio ?? false,
      tieneToma:          u.tieneToma ?? false,
      email:              u.email ?? '',
      nombre:             u.nombre ?? '',
      nombre2:            u.nombre2 ?? '',
      app:                u.app ?? '',
      apm:                u.apm ?? '',
      fkIdSeccion:        u.seccionId ?? this.ID_SECCION_DEFAULT,
      calle:              u.calle ?? '',
      numero:             u.numero ?? '',
      referencia:         u.referencia ?? '',
      entreCalle1:        u.entrecalle1 ?? '',
    });
  }

  get esConversionPreregistro(): boolean {
    return !!this.data?.preregistroId;
  }

  // El preregistro solo guarda "nombre" como texto libre (no separado en
  // nombre/apellidos), así que aquí solo se prellena el primer campo -- la
  // usuaria completa/corrige el resto al capturar.
  private aplicarPrellenadoPreregistro(): void {
    if (!this.data?.nombrePrellenado) return;
    // Se separa el nombre completo: los dos últimos son apellidos, el resto nombre(s).
    const partes = this.data.nombrePrellenado.trim().split(/\s+/);
    if (partes.length >= 3) {
      this.userForm.patchValue({
        nombre: partes.slice(0, partes.length - 2).join(' '),
        app: partes[partes.length - 2],
        apm: partes[partes.length - 1]
      });
    } else if (partes.length === 2) {
      this.userForm.patchValue({ nombre: partes[0], app: partes[1] });
    } else {
      this.userForm.patchValue({ nombre: partes[0] ?? '' });
    }
  }

  private loadCatalogs(): void {
    this.catalogService.getOptionsByClave('SECCIONES_COLONIA').subscribe({
      next: (opts) => this.secciones = opts,
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptionsByClave('FRECUENCIA_PAGO').subscribe({
      next: (opts) => this.frecuencias = opts,
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptionsByClave('ESTATUS_COMITES').subscribe({
      next: (opts) => this.estatusComites = opts,
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptionsByClave('ESTATUS_PAGO').subscribe({
      next: (opts) => this.estatusPago = opts,
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptions(15).subscribe({
      next: (opts) => {
        this.calles = [...opts].sort((a, b) => a.nombre.localeCompare(b.nombre));
        this.onSeccionChange(this.userForm.get('fkIdSeccion')?.value ?? null);
      },
      error: (e: any) => console.error(e)
    });
  }

  // Filtra el catálogo de calles por la Sección elegida (mismo catálogo y
  // mismo criterio -- zonaId -- que usa Nueva casa).
  onSeccionChange(seccionId: number | string | null): void {
    const id = seccionId != null ? Number(seccionId) : null;
    this.callesFiltradas = id != null
      ? this.calles.filter(c => c.zonaId === id)
      : this.calles;
  }

  // Se selecciona la categoría de cuota (uso + tipo de usuario), no un monto de
  // un año en particular — el monto vigente se resuelve por año en cuota_monto.
  private getAmounts(): void {
    this.feeService.getFeeAmount().subscribe({
      next: (v: any) => { this.listFee = v.data; },
      error: (e: any) => console.error(e)
    });
  }

  // Monto de referencia para el año actual (o el más reciente disponible si no
  // hay uno registrado todavía para este año).
  montoVigente(fee: FeeModel): number | null {
    if (!fee.amount?.length) return null;
    const exacto = fee.amount.find(a => a.vigencia === this.anioActual);
    if (exacto) return exacto.cuota;
    return [...fee.amount].sort((a, b) => b.vigencia - a.vigencia)[0]?.cuota ?? null;
  }

  onSave(): void {
    if (this.userForm.invalid) return;
    const data = this.prepareUserData();
    this.saveUserData(data);
  }

  onCancel(): void {
    this.dialogRef.close(false);
  }

  private prepareUserData(): any {
    const f = this.userForm.value;
    return {
      cuotaId:         f.fkIdCuota,
      frecuenciaPagoId: f.fkFrecuenciaPagoId,
      estatusPagoId:   f.estatusPagoId || null,
      estatusComiteId: this.conCorte ? this.estatusCorteId : null,
      noUsuario:       f.noUsuario,
      alias:           f.alias,
      habitaDomicilio: f.habitaDomicilio,
      tieneToma:       f.tieneToma,
      observaciones:   f.observaciones,
      email:           f.email,
      person: {
        nombre:  f.nombre,
        nombre2: f.nombre2,
        app:     f.app,
        apm:     f.apm,
      },
      adress: {
        seccionId:   f.fkIdSeccion,
        calle:       f.calle,
        numero:      f.numero,
        referencia:  f.referencia,
        entreCalle1: f.entreCalle1,
      }
    };
  }

  private saveUserData(data: any): void {
    this.userService.saveUser(data).subscribe({
      next: (usuarioCreado: any) => {
        this.data?.onCreado?.(usuarioCreado);
        // Si viene de "convertir a usuario" de un preregistro: enlazamos la
        // casa y marcamos el preregistro como convertido antes de cerrar,
        // para que quede en un solo paso (la usuaria no tiene que anotar
        // el N° de usuario a mano).
        if (this.esConversionPreregistro && usuarioCreado?.aguaUsuarioId) {
          this.enlazarConversionPreregistro(usuarioCreado.aguaUsuarioId);
        } else {
          this.dialogRef.close(true);
        }
      },
      error: () => this.dialogRef.close(false)
    });
  }

  private enlazarConversionPreregistro(aguaUsuarioId: number): void {
    const casaId = this.data.casaIdDestino;
    const preregistroId = this.data.preregistroId!;

    const marcarConvertido = () => {
      this.preregistroService.marcarConvertido(preregistroId, aguaUsuarioId).subscribe({
        next: () => this.dialogRef.close(true),
        // El usuario ya se creó correctamente aunque falle el enlace del
        // preregistro -- no bloqueamos el cierre por esto, solo se quedaría
        // el preregistro como pendiente para enlazar después.
        error: () => this.dialogRef.close(true)
      });
    };

    if (casaId) {
      this.userService.assignHouse(aguaUsuarioId, casaId).subscribe({
        next: () => marcarConvertido(),
        error: () => marcarConvertido()
      });
    } else {
      marcarConvertido();
    }
  }
}
