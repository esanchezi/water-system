import { Component, Inject, OnInit, Optional, inject } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { CatalogData, CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { ReceiptService } from 'src/app/modules/shared/services/receipt.service';

import { debounceTime, distinctUntilChanged } from 'rxjs/operators';
import { UserService } from 'src/app/modules/shared/services/user.service';
import { WaterUserAnnualPaymentService } from 'src/app/modules/shared/services/water-user-annual-payment.service';
import { AvisoAdeudoService } from 'src/app/modules/shared/services/aviso-adeudo.service';
import { AvisoAdeudoModel } from 'src/app/modules/shared/models/AvisoAdeudo.model';
import { AgreementService } from 'src/app/modules/shared/services/agreement.service';
import { WaterAgreementModel } from 'src/app/modules/shared/models/WaterAgreement.model';
import { UserChargeService } from 'src/app/modules/shared/services/user-charge.service';
import { WaterUserChargeModel } from 'src/app/modules/shared/models/WaterUserCharge.model';
import { AvisoGeneralEnteradoModel, AvisoGeneralService } from 'src/app/modules/shared/services/aviso-general.service';
import Swal from 'sweetalert2';

// Cuando se abre para EDITAR (data.receipt trae el recibo completo, tal cual
// lo devuelve el backend con todas sus líneas de montoAplicado), el
// formulario se prellena con todo y "Guardar" hace un PUT en vez de un POST.
//
// Cuando se abre desde la ficha de un usuario (ej. "Detalle pagos"), ya se
// sabe quién es -- data.usuarioPreseleccionado trae { noUsuario,
// nombreCompleto, aguaUsuarioId } y el campo de usuario se prellena y se
// bloquea, para que solo haga falta capturar el folio y el resto del
// recibo. aguaUsuarioId es opcional (para no romper llamadores viejos) pero
// hace falta para poder consultar sus avisos de adeudo pendientes de cobro.
export interface NewReceiptDialogData {
  receipt?: any;
  usuarioPreseleccionado?: { noUsuario: number; nombreCompleto: string; aguaUsuarioId?: number };
}

@Component({
  selector: 'app-new-receipt',
  templateUrl: './new-receipt.component.html',
  styleUrls: ['./new-receipt.component.css']
})
export class NewReceiptComponent implements OnInit {

  public receiptForm!: FormGroup;

  private readonly dialogRef = inject(MatDialogRef);
  private readonly fb = inject(FormBuilder);
  private readonly catalogService = inject(CatalogService);
  private readonly receiptService = inject(ReceiptService);
  private readonly usuarioService = inject(UserService);
  private readonly annualPaymentService = inject(WaterUserAnnualPaymentService);
  private readonly avisoAdeudoService = inject(AvisoAdeudoService);
  private readonly userChargeService = inject(UserChargeService);
  private readonly agreementService = inject(AgreementService);

  conceptos: CatalogOptionModel[] = [];
  usuariosFiltrados: any[] = [];
  usuarioSeleccionado: any;
  years = [2021, 2022, 2023, 2024, 2025, 2026];

  // Cartas de adeudo ya entregadas al usuario seleccionado que aún no se
  // marcan como atendidas -- se muestran como checklist para poder
  // vincularlas de una vez a este mismo recibo (ver onSave()/
  // vincularAvisosSeleccionados()), sin tener que ir después a la ficha del
  // usuario a marcarlas "atendida" con el folio a mano.
  avisosPendientes: AvisoAdeudoModel[] = [];
  // Avisos generales (periodicidad de pago, reglas...) que el usuario aún no firma/recibe.
  private readonly avisoGeneralService = inject(AvisoGeneralService);
  avisosGenerales: AvisoGeneralEnteradoModel[] = [];
  avisosGeneralesSel = new Set<number>();

  toggleAvisoGeneral(id: number): void {
    if (this.avisosGeneralesSel.has(id)) this.avisosGeneralesSel.delete(id); else this.avisosGeneralesSel.add(id);
  }

  private cargarAvisosGenerales(aguaUsuarioId?: number): void {
    this.avisosGenerales = [];
    this.avisosGeneralesSel = new Set();
    if (!aguaUsuarioId) return;
    this.avisoGeneralService.porUsuario(aguaUsuarioId).subscribe({
      next: (resp: any) => {
        this.avisosGenerales = resp.metadata?.code === '00' ? (resp.data || []).filter((a: any) => !a.enterado) : [];
      },
      error: () => { this.avisosGenerales = []; }
    });
  }

  private snapshotGenerales(): { usuarioId?: number; folio?: number; ids: number[]; fecha: string } {
    return {
      usuarioId: this.usuarioSeleccionado?.aguaUsuarioId,
      folio: Number(this.receiptForm.get('noFolio')?.value) || undefined,
      ids: [...this.avisosGeneralesSel],
      fecha: String(this.receiptForm.get('fecha')?.value || '').slice(0, 10) || new Date().toISOString().slice(0, 10)
    };
  }

  private registrarGenerales(g: { usuarioId?: number; folio?: number; ids: number[]; fecha: string }): void {
    if (!g.usuarioId || g.ids.length === 0) return;
    g.ids.forEach(avisoId => {
      this.avisoGeneralService.registrarEnterado(avisoId, {
        aguaUsuarioId: g.usuarioId, fechaEnterado: g.fecha, medio: 'RECIBO', folioRecibo: g.folio,
        comentario: 'Entregado con el recibo ' + (g.folio ?? '')
      }).subscribe({ error: (e: any) => console.error('No se pudo registrar el aviso general ' + avisoId, e) });
    });
  }
  avisosSeleccionados: Set<number> = new Set();

  // Años que el usuario seleccionado YA tiene marcados como pagados (de
  // cualquier recibo anterior) -- se muestran junto al checkbox de cada año
  // para poder validar de un vistazo antes de marcar otro, sin tener que
  // salirse del formulario a revisar el historial del usuario.
  aniosPagadosUsuario: Set<number> = new Set();

  // Detalle del recibo más reciente del usuario seleccionado (folio, fecha,
  // concepto, total) -- solo para consulta visual mientras se captura un
  // recibo nuevo, no se usa para nada del guardado.
  ultimoRecibo: any = null;

  // Cargos pendientes (Mantenimiento, Aviso, Multa, etc.) del usuario
  // seleccionado, con saldo > 0 -- pedido explícito de Ely (sept. 2026):
  // en vez de que el sistema adivine automáticamente a qué cargo
  // corresponde un pago por su concepto/año (ya nos equivocamos una vez
  // con el ID de "Mtto"), cada línea de monto aplicado trae un select
  // opcional para ligarla explícitamente a uno de estos cargos. Si no se
  // elige ninguno, el pago se captura igual, sin afectar ningún cargo.
  cargosPendientes: WaterUserChargeModel[] = [];

  // "Convenio / acuerdo" (opcional): muchas veces el acuerdo se anota
  // informalmente al cobrar, pero no deja de ser un convenio. '' = ninguno,
  // 'NUEVO' = crear uno con este comentario, o el id de un convenio ya
  // existente del usuario (se agrega este recibo y el comentario a ese).
  conveniosUsuario: WaterAgreementModel[] = [];
  convenioAccion: string | number = '';
  convenioComentario = '';
  convenioFechaCompromiso = '';
  convenioAdeudo: number | null = null;
  // Carta del usuario a la que se liga el convenio (para poder generar la 2da si incumple).
  cartasLigables: AvisoAdeudoModel[] = [];
  cartaConvenioId: number | null = null;
  // Al editar: convenio al que ya quedó ligado este recibo.
  convenioLigadoId: number | null = null;
  // Al editar: cuánto de cada cargo ya se aplicó con ESTE recibo (cargoId -> monto).
  aplicadoEnEsteRecibo = new Map<number, number>();

  // Si trae valor, "Guardar" edita ese recibo (PUT) en vez de crear uno
  // nuevo; también cambia el comportamiento de cierre del diálogo (editar
  // sí cierra al terminar, capturar uno nuevo se queda abierto para seguir).
  editandoReciboId: number | null = null;

  catalogData: CatalogData = {
    cat1: [],
    cat2: [],
    cat3: [],
    cat4: [],
    cat5: [],
    cat6: []
  };

  constructor(@Optional() @Inject(MAT_DIALOG_DATA) public data: NewReceiptDialogData) { }

  get esEdicion(): boolean {
    return this.editandoReciboId != null;
  }

  // Cuando viene de la ficha de un usuario ya no tiene caso dejar el
  // diálogo abierto para "seguir capturando" (siempre sería el mismo
  // usuario) -- ver onSave().
  get usuarioBloqueado(): boolean {
    return !!this.data?.usuarioPreseleccionado;
  }

  ngOnInit(): void {
    this.initForm();
    this.getCatalogs();

    if (this.data?.receipt) {
      this.cargarRecibo(this.data.receipt);
    } else if (this.data?.usuarioPreseleccionado) {
      this.preseleccionarUsuario(this.data.usuarioPreseleccionado);
      this.addMonto();
    } else {
      this.addMonto();
    }

    this.montoAplicadoArray.valueChanges.subscribe(() => {
      this.updateMontoRecibido();
    });

    this.initUsuarioAutocomplete();
  }

  // Prellena el formulario completo (incluyendo todas las líneas de monto
  // aplicado) a partir de un recibo ya guardado, para poder modificarlo.
  private cargarRecibo(receipt: any): void {
    this.editandoReciboId = receipt.aguaReciboId;
    this.convenioLigadoId = receipt.aguaConvenioId ?? null;
    if (this.convenioLigadoId) this.convenioAccion = this.convenioLigadoId;

    const primerPago = receipt.waterReceiptPayment?.[0];
    const persona = receipt.waterUser?.person;
    const nombreCompleto = [persona?.nombre, persona?.nombre2, persona?.app, persona?.apm]
      .filter(Boolean).join(' ');
    this.usuarioSeleccionado = receipt.waterUser
      ? { noUsuario: receipt.waterUser.noUsuario, nombreCompleto, aguaUsuarioId: receipt.waterUser.aguaUsuarioId }
      : null;
    this.cargarAvisosGenerales(receipt.waterUser?.aguaUsuarioId);
    this.cargarAniosPagados(receipt.waterUser?.noUsuario);
    this.cargarCargosPendientes(receipt.waterUser?.noUsuario);

    this.receiptForm.patchValue({
      noUsuario: this.usuarioSeleccionado,
      noFolio: receipt.noFolio,
      fecha: receipt.fecha,
      observaciones: receipt.observaciones,
      concepto: receipt.concepto,
      comiteId: primerPago?.comiteId ?? '',
      tipoPagoId: primerPago?.tipoPagoId ?? '',
      fechaPago: primerPago?.fechaPago ? String(primerPago.fechaPago).slice(0, 16) : '',
      montoRecibido: primerPago?.montoRecibido ?? receipt.total ?? 0,
      estatusComite: receipt.waterUser?.estatusComiteId ?? '',
      estatusPago: receipt.waterUser?.estatusPagoId ?? '',
    }, { emitEvent: false });

    const pagos = receipt.waterReceiptPayment?.length ? receipt.waterReceiptPayment : [{}];
    pagos.forEach((pago: any) => {
      this.montoAplicadoArray.push(this.fb.group({
        montoAplicado: [pago.montoAplicado ?? 0, Validators.required],
        conceptoIdM: [pago.conceptoId ?? '', Validators.required],
        anio: [pago.anio ?? '', Validators.required],
        // Se preselecciona al cargar los cargos del usuario (ver
        // cargarCargosPendientes), según lo que este recibo ya liquidó.
        cargoALiquidarId: [pago.cargoALiquidarId ?? null]
      }));
    });
  }

  // Ya se conoce al usuario (se abrió desde su ficha) -- se prellena el
  // campo y se bloquea para que no se pueda cambiar por accidente, no hace
  // falta usar el buscador.
  private preseleccionarUsuario(usuario: { noUsuario: number; nombreCompleto: string; aguaUsuarioId?: number }): void {
    this.usuarioSeleccionado = usuario;
    this.cargarAniosPagados(usuario?.noUsuario);
    this.cargarAvisosPendientes(usuario?.aguaUsuarioId);
    this.cargarUltimoRecibo(usuario?.noUsuario);
    this.cargarCargosPendientes(usuario?.noUsuario);
    this.receiptForm.patchValue({ noUsuario: usuario }, { emitEvent: false });
    this.receiptForm.get('noUsuario')?.disable();
  }

  // Avisos de adeudo (Primer/Segundo) ya entregados a este usuario que
  // siguen sin marcarse como atendidos -- normalmente porque aún no se
  // capturaba el recibo que los liquida, que es justo lo que se está
  // haciendo ahora mismo en este formulario.
  // Al elegir un convenio YA existente que está ligado a una carta, no se
  // vuelve a ligar a otra (ej. el de un Segundo aviso): se limpia la carta.
  get convenioYaLigadoACarta(): AvisoAdeudoModel | WaterAgreementModel | null {
    if (typeof this.convenioAccion !== 'number') return null;
    const c = this.conveniosUsuario.find(x => x.aguaConvenioId === this.convenioAccion);
    return c && c.folioAvisoOrigen ? c : null;
  }

  // Al capturar un recibo nuevo, si el usuario tiene un convenio abierto (no
  // Cumplido ni Cancelado) queda elegido el más reciente; se puede cambiar a
  // "Ninguno" o a otro. No se toca al editar un recibo ya guardado.
  private preseleccionarConvenio(): void {
    if (this.esEdicion || this.convenioAccion !== '') return;
    const abierto = this.conveniosUsuario.find(c => {
      const n = (c.estatusConvenio?.nombre || '').toLowerCase();
      return n !== 'cumplido' && n !== 'cancelado';
    });
    if (abierto) {
      this.convenioAccion = abierto.aguaConvenioId;
      this.onConvenioChange();
    }
  }

  onConvenioChange(): void {
    if (this.convenioYaLigadoACarta) {
      this.cartaConvenioId = null;
    } else if (this.cartaConvenioId == null && this.cartasLigables.length > 0) {
      this.cartaConvenioId = this.cartasLigables[0].avisoAdeudoId;
    }
  }

  private cargarAvisosPendientes(aguaUsuarioId?: number): void {
    this.cargarAvisosGenerales(aguaUsuarioId);
    this.avisosPendientes = [];
    this.avisosSeleccionados = new Set();
    this.cartasLigables = [];
    this.cartaConvenioId = null;
    if (!aguaUsuarioId) return;

    // Cartas del usuario que aún pueden ligarse a un convenio (activas y sin
    // atender); por default queda elegida la más reciente.
    this.avisoAdeudoService.getPorUsuario(aguaUsuarioId).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.code !== '00') return;
        const todas: AvisoAdeudoModel[] = resp.data || [];
        // Un Primer aviso ya superado por un Segundo posterior no se ofrece:
        // la carta vigente es la más reciente.
        const superada = (a: AvisoAdeudoModel) => a.tipoAviso === 'PRIMERO'
          && todas.some(b => b.tipoAviso === 'SEGUNDO' && !b.cancelada && b.aguaUsuarioId === a.aguaUsuarioId
                             && b.folioNotificacion > a.folioNotificacion);
        this.cartasLigables = todas.filter(a => !a.cancelada && !a.aguaConvenioId && !a.atendido && !superada(a));
        this.cartaConvenioId = this.cartasLigables.length > 0 ? this.cartasLigables[0].avisoAdeudoId : null;
      },
      error: (e: any) => console.error(e)
    });

    this.avisoAdeudoService.getPendientesDeAtencion(aguaUsuarioId).subscribe({
      next: (resp: any) => {
        // metadata viene como objeto plano ({code, message, detail}), no
        // como arreglo -- ver BaseRestResponse.java. AvisoAdeudoRestResponse
        // sigue ese mismo patrón (a diferencia de otros servicios de este
        // módulo, como WaterUserAnnualPaymentService, cuyo backend sí
        // envuelve metadata en un arreglo).
        if (resp.metadata?.code !== '00') return;
        this.avisosPendientes = resp.data || [];
      },
      error: (e: any) => console.error(e)
    });
  }

  // Cargos con saldo pendiente del usuario seleccionado -- para el select
  // "Cargo a liquidar" de cada línea de monto aplicado.
  private cargarCargosPendientes(noUsuario: any): void {
    this.cargosPendientes = [];
    this.conveniosUsuario = [];
    if (!noUsuario) return;

    this.agreementService.getByNoUser(noUsuario).subscribe({
      next: (resp: any) => {
        this.conveniosUsuario = resp?.data || [];
        this.preseleccionarConvenio();
      },
      error: () => this.conveniosUsuario = []
    });

    this.userChargeService.getChargesByUser(noUsuario).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.[0]?.code !== '00') return;
        const cargos: WaterUserChargeModel[] = resp.data || [];
        // Al editar, también se listan los cargos que ESTE recibo ya
        // liquidó (aunque su saldo ya sea 0) y se preseleccionan en la
        // línea que corresponde por monto, para ver con qué se aplicó.
        const idRecibo = this.editandoReciboId;
        const aplicadoAqui = (c: WaterUserChargeModel) => (c.pagos || [])
          .filter(p => idRecibo != null && p.reciboId === idRecibo)
          .reduce((suma, p) => suma + (p.montoAplicado ?? 0), 0);
        this.cargosPendientes = cargos.filter(c => (c.saldo ?? 0) > 0 || aplicadoAqui(c) > 0);
        this.aplicadoEnEsteRecibo = new Map(
          cargos.map(c => [c.aguaUsuarioCargoId, aplicadoAqui(c)] as [number, number]).filter(([, m]) => m > 0));
        if (idRecibo != null) {
          const usadas = new Set<number>();
          this.aplicadoEnEsteRecibo.forEach((monto, cargoId) => {
            const idx = this.montoAplicadoArray.controls.findIndex((g, i) =>
              !usadas.has(i) && !g.get('cargoALiquidarId')?.value && Number(g.get('montoAplicado')?.value) === monto);
            if (idx >= 0) {
              usadas.add(idx);
              this.montoAplicadoArray.at(idx).patchValue({ cargoALiquidarId: cargoId }, { emitEvent: false });
            }
          });
        }
      },
      error: (e: any) => console.error(e)
    });
  }

  toggleAviso(avisoAdeudoId: number): void {
    if (this.avisosSeleccionados.has(avisoAdeudoId)) {
      this.avisosSeleccionados.delete(avisoAdeudoId);
    } else {
      this.avisosSeleccionados.add(avisoAdeudoId);
    }
  }

  // Tras guardar el recibo exitosamente, marca como atendido (PAGADO) cada
  // aviso que se haya marcado en el checklist, vinculando el folio recién
  // capturado -- reusa el mismo endpoint que ya usa la ficha de usuario
  // para marcar atendida una carta, no se duplica lógica de validación.
  private vincularAvisosSeleccionados(folioParaVincular?: number, avisosParaVincular?: Set<number>): void {
    const folio = folioParaVincular ?? (Number(this.receiptForm.get('noFolio')?.value) || undefined);
    const avisos = avisosParaVincular ?? this.avisosSeleccionados;
    if (!avisos || avisos.size === 0) return;

    avisos.forEach(avisoAdeudoId => {
      this.avisoAdeudoService.marcarAtendida(avisoAdeudoId, {
        resultadoAtencion: 'PAGADO',
        folioReciboVinculado: folio
      }).subscribe({
        error: (e: any) => console.error('No se pudo vincular el aviso ' + avisoAdeudoId, e)
      });
    });
  }

  private initUsuarioAutocomplete(): void {
    this.receiptForm.get('noUsuario')?.valueChanges
      .pipe(
        debounceTime(300),
        distinctUntilChanged()
      )
      .subscribe(value => {

        if (!value || typeof value !== 'string') return;

        this.usuarioService.searchUsersByNumber(value)
          .subscribe((resp: any) => {
            this.usuariosFiltrados = resp;
          });
      });
  }

  displayUsuario(user: any): string {
    return user ? `${user.noUsuario} - ${user.nombreCompleto}` : '';
  }

  // Los años marcados como pagados NUNCA deben arrastrarse de un recibo a
  // otro: es preferible no marcar un año que marcar uno pagado que no lo es.
  private limpiarAniosMarcados(): void {
    this.aniosPagadosArray.controls.forEach(c => c.setValue(false, { emitEvent: false }));
  }

  onUsuarioSelected(user: any): void {
    if (!this.esEdicion) this.limpiarAniosMarcados();
    this.usuarioSeleccionado = user;
    this.cargarAniosPagados(user?.noUsuario);
    // user viene del autocomplete (AguaUsuarioSearchDTO), que ya trae
    // aguaUsuarioId -- no hace falta una consulta aparte para tenerlo.
    this.cargarAvisosPendientes(user?.aguaUsuarioId);
    this.cargarUltimoRecibo(user?.noUsuario);
    this.cargarCargosPendientes(user?.noUsuario);
  }

  // Último recibo capturado a este usuario (folio, fecha, concepto, total)
  // -- solo para consultarlo de un vistazo mientras se captura uno nuevo, ej.
  // para comparar montos o evitar capturar el mismo concepto dos veces.
  // Reusa findByNoUsuario, que ya viene ordenado más reciente primero.
  private cargarUltimoRecibo(noUsuario: any): void {
    this.ultimoRecibo = null;
    if (!noUsuario) return;

    this.receiptService.getReceiptByNoUser(noUsuario).subscribe({
      next: (resp: any) => {
        // WaterReceiptRestResponse extiende RestResponse (no BaseRestResponse)
        // -- aquí metadata sí es un arreglo, como en WaterUserAnnualPaymentService.
        if (resp.metadata?.[0]?.code !== '00') return;
        this.ultimoRecibo = (resp.data || [])[0] || null;
      },
      // 404 = el usuario aún no tiene recibos -- no es un error real, solo
      // significa que no hay nada que mostrar.
      error: () => { this.ultimoRecibo = null; }
    });
  }

  // Consulta qué años ya tiene pagados el usuario seleccionado, para
  // mostrarlo junto al checkbox de "Años liquidados con este recibo" y
  // poder validar de un vistazo (evita marcar dos veces el mismo año o
  // saltarse uno sin darte cuenta).
  private cargarAniosPagados(noUsuario: any): void {
    this.aniosPagadosUsuario = new Set();
    if (!noUsuario) return;

    this.annualPaymentService.getByNoUser(noUsuario).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.[0]?.code !== '00') return;
        this.aniosPagadosUsuario = new Set((resp.data || []).map((p: any) => p.anio));
      },
      error: (e: any) => console.error(e)
    });
  }

  displayUser(user: any): string {
    return user ? `${user.noUsuario} - ${user.nombreCompleto}` : '';
  }

  onChange(event: Event) {
    const newValue = (event.target as HTMLInputElement).value;
    if (!newValue) return;
    const fechaFormateada = newValue + " 00:00";
    this.receiptForm.get('fechaPago')?.setValue(fechaFormateada);
  }

  private initForm(): void {
    this.receiptForm = this.fb.group({
      noUsuario: ['', Validators.required],
      conceptoId: ['', Validators.required],
      noFolio: ['', Validators.required],
      fecha: ['', Validators.required],
      observaciones: ['', Validators.required],
      concepto: ['', Validators.required],
      comiteId: ['', Validators.required],
      tipoPagoId: [''],
      fechaPago: [''],
      montoRecibido: [0, Validators.required],
      montoAplicado: ['', Validators.required],
      anio: ['', Validators.required],
      estatusComite: ['', Validators.required],
      estatusPago: ['', Validators.required],
      conceptoIdM: ['', Validators.required],
      montoAplicadoArray: this.fb.array([]),
      aniosPagadosArray: this.fb.array(
        this.years.map(() => this.fb.control(false))
      ),
    });
  }

  get montoAplicadoArray(): FormArray {
    return this.receiptForm.get('montoAplicadoArray') as FormArray;
  }

  get aniosPagadosArray(): FormArray {
    return this.receiptForm.get('aniosPagadosArray') as FormArray;
  }
  addMonto(): void {
    const montoGroup = this.fb.group({
      montoAplicado: [0, Validators.required],
      conceptoIdM: ['', Validators.required],
      anio: ['', Validators.required],
      // Opcional -- a qué cargo pendiente (si alguno) liquida esta línea.
      cargoALiquidarId: [null]
    });
    this.montoAplicadoArray.push(montoGroup);
  }

  removeMonto(index: number): void {
    this.montoAplicadoArray.removeAt(index);
    this.updateMontoRecibido();
  }

  onSave(): void {
    // Al editar no aplica alertar por folio duplicado: es el mismo recibo
    // que ya existe con ese folio, no uno nuevo.
    if (this.esEdicion) {
      this.guardarRecibo();
      return;
    }

    const folio = Number(this.receiptForm.get('noFolio')?.value) || 0;
    this.verificarFolioDuplicado(folio, () => this.guardarRecibo());
  }

  // Si el folio que se está por guardar ya existe en otro recibo, avisa
  // antes de continuar -- pedido explícito de Ely para no duplicar folios
  // por error. No bloquea el guardado (puede haber casos legítimos, ej.
  // folios repetidos entre comités distintos), solo pide confirmar.
  private verificarFolioDuplicado(folio: number, continuar: () => void): void {
    if (!folio) { continuar(); return; }

    this.receiptService.getReceiptByFolioExacto(folio).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.[0]?.code !== '00') { continuar(); return; }
        const existente = (resp.data || [])[0];
        if (!existente) { continuar(); return; }

        const persona = existente.waterUser?.person;
        const nombre = [persona?.nombre, persona?.nombre2, persona?.app, persona?.apm].filter(Boolean).join(' ');
        Swal.fire({
          icon: 'warning',
          title: `El folio ${folio} ya fue capturado`,
          html: `Corresponde a ${existente.waterUser?.noUsuario ?? '--'}`
            + (nombre ? ` - ${nombre}` : '')
            + `, fecha ${existente.fecha ? String(existente.fecha).slice(0, 10) : '--'}, `
            + `total $${existente.total ?? '--'}.<br><br>¿Deseas guardarlo de todas formas?`,
          showCancelButton: true,
          confirmButtonText: 'Guardar de todas formas',
          cancelButtonText: 'Cancelar',
          confirmButtonColor: '#d33'
        }).then(result => {
          if (result.isConfirmed) continuar();
        });
      },
      // 404 = no existe ningún recibo con ese folio todavía -- es el caso
      // normal, no bloquea el guardado. Un error de red tampoco debe
      // impedir capturar el recibo.
      error: () => continuar()
    });
  }

  private guardarRecibo(): void {
    const data = this.prepareUserData();
    const gen = this.snapshotGenerales();

    // Editar un recibo ya existente es una acción puntual: se guarda y se
    // cierra el diálogo (a diferencia de capturar uno nuevo, que se queda
    // abierto para seguir con el siguiente).
    if (this.esEdicion) {
      this.receiptService.updateReceipt(this.editandoReciboId!, data).subscribe({
        next: () => {
          this.vincularAvisosSeleccionados();
          this.registrarGenerales(gen);
          this.dialogRef.close(1);
        },
        error: () => this.dialogRef.close(2)
      });
      return;
    }

    if (this.usuarioBloqueado) {
      // Un recibo a la vez para este usuario -- se guarda y se cierra,
      // a diferencia del flujo general de "Pagos" que se queda abierto
      // para capturar varios recibos de usuarios distintos seguidos.
      this.receiptService.saveReceipt(data).subscribe({
        next: () => {
          this.vincularAvisosSeleccionados();
          this.registrarGenerales(gen);
          this.dialogRef.close(1);
        },
        error: () => this.dialogRef.close(2)
      });
      return;
    }

    // Se toma una foto de qué avisos quedaron marcados ANTES de limpiar el
    // formulario para el siguiente recibo (más abajo) -- si se leyera
    // this.avisosSeleccionados directo dentro del next() de guardado, para
    // cuando la respuesta llegue ya se habría vaciado.
    this.saveReceiptData(data, Number(this.receiptForm.get('noFolio')?.value) || undefined, new Set(this.avisosSeleccionados), gen);

    const newFolio = Number(this.receiptForm.get('noFolio')?.value) || 0;
    this.receiptForm.get('noFolio')?.setValue(newFolio + 1);

    // Limpia el usuario para el siguiente recibo -- folio, fecha, comité,
    // tipo de pago, etc. se quedan igual porque casi siempre se repiten,
    // pero el usuario SIEMPRE cambia de un recibo a otro.
    this.receiptForm.get('noUsuario')?.setValue('');
    this.usuarioSeleccionado = null;
    this.avisosPendientes = [];
    this.avisosSeleccionados = new Set();
    this.avisosGenerales = [];
    this.avisosGeneralesSel = new Set();
    this.ultimoRecibo = null;
    this.cargosPendientes = [];
    this.conveniosUsuario = [];
    this.convenioAccion = '';
    this.convenioComentario = '';
    this.convenioFechaCompromiso = '';
    this.convenioAdeudo = null;
    this.cartasLigables = [];
    this.cartaConvenioId = null;
    this.limpiarAniosMarcados();
  }

  onCancel(): void {
    this.dialogRef.close();
  }

  private getCatalogs(): void {
    this.getOptionsById(2, 'cat1', 'concepto');
    this.getOptionsById(3, 'cat2', 'comite');
    this.getOptionsById(4, 'cat3', 'Tipo Pago');
    this.getOptionsById(12, 'cat4', 'estatusComite');
    this.getOptionsById(13, 'cat5', 'estatusPago');
  }

  private getOptionsById(id: any, property: keyof CatalogData, catalogType: string): void {
    this.catalogService.getCatalogById(id)
      .subscribe({
        next: (v: any) => {
          this.catalogData[property] = v.data[0].options;
        },
        error: (e) => console.error(e),
        complete: () => console.info(`Obtención de ${catalogType} completada`)
      });
  }

  private prepareUserData(): any {

    let waterReceiptPayments =
      this.receiptForm.get('montoAplicadoArray')?.value.map((monto: any) => ({
        comiteId: this.receiptForm.get('comiteId')?.value,
        tipoPagoId: this.receiptForm.get('tipoPagoId')?.value,
        conceptoId: monto.conceptoIdM,
        fechaPagoStr: this.formatearFechaParaBackend(this.receiptForm.get('fechaPago')?.value),
        montoRecibido: this.receiptForm.get('montoRecibido')?.value,
        montoAplicado: monto.montoAplicado,
        anio: monto.anio,
        cargoALiquidarId: monto.cargoALiquidarId || null,
      }));

    const aniosPagados = this.obtenerAniosMarcados();

    return {
      conceptoId: 6,
      noFolio: this.receiptForm.get('noFolio')?.value,
      fechaStr: this.receiptForm.get('fecha')?.value,
      observaciones: this.receiptForm.get('observaciones')?.value,
      concepto: this.receiptForm.get('concepto')?.value,
      total: this.receiptForm.get('montoRecibido')?.value,
      aniosPagados: aniosPagados,
      aguaConvenioId: typeof this.convenioAccion === 'number' ? this.convenioAccion : null,
      crearConvenio: this.convenioAccion === 'NUEVO',
      convenioComentario: this.convenioComentario.trim() || null,
      avisoAdeudoIdConvenio: this.convenioAccion !== '' && !this.convenioYaLigadoACarta ? this.cartaConvenioId : null,
      convenioAdeudo: this.convenioAccion !== '' && this.convenioAdeudo != null ? this.convenioAdeudo : null,
      convenioFechaCompromiso: this.convenioAccion !== '' && this.convenioFechaCompromiso ? this.convenioFechaCompromiso : null,
      waterReceiptPayment: waterReceiptPayments,
      waterUser: {
        noUsuario: this.usuarioSeleccionado?.noUsuario,
        estatusComiteId: this.receiptForm.get('estatusComite')?.value,
        estatusPagoId: this.receiptForm.get('estatusPago')?.value,
      }
    };
  }

  private saveReceiptData(data: any, folioParaVincular?: number, avisosParaVincular?: Set<number>, gen?: { usuarioId?: number; folio?: number; ids: number[]; fecha: string }): void {
    this.receiptService.saveReceipt(data)
      .subscribe({
        next: () => {
          console.info('Guardado exitoso');
          this.vincularAvisosSeleccionados(folioParaVincular, avisosParaVincular);
          if (gen) this.registrarGenerales(gen);
        },
        error: () => console.error('Error al guardar'),
        complete: () => console.info('Proceso completado')
      });
  }

  updateMontoRecibido(): void {
    const total = this.montoAplicadoArray.controls.reduce((acc, control) => {
      const value = Number(control.get('montoAplicado')?.value) || 0;
      return acc + value;
    }, 0);

    this.receiptForm.get('montoRecibido')?.setValue(total, { emitEvent: false });
  }

  private formatearFechaParaBackend(fecha: string): string {

    if (!fecha) return fecha;
    if (fecha.includes('T')) {
      return fecha.replace('T', ' ');
    }
    return fecha;
  }

  private obtenerAniosMarcados(): number[] {
    return this.aniosPagadosArray.controls
      .map((control, index) =>
        control.value ? this.years[index] : null
      )
      .filter((value): value is number => value !== null);
  }
}
