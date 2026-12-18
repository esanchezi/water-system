import { Component, EventEmitter, Input, OnChanges, OnInit, Output, SimpleChanges, ViewChild, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MatPaginator } from '@angular/material/paginator';
import { MatTableDataSource } from '@angular/material/table';
import Swal from 'sweetalert2';

import { CatalogOptionModel } from '../../models/Catalog.model';
import { WaterUserChargeModel } from '../../models/WaterUserCharge.model';
import { WaterUserModel } from '../../models/WaterUser.model';
import { CatalogService } from '../../services/catalog.service';
import { UserChargeService } from '../../services/user-charge.service';
import { ValorGeneralService } from '../../services/valor-general.service';
import { CLAVES_VALOR_GENERAL, ValorGeneralModel } from '../../models/ValorGeneral.model';

// Cargos / multas de un usuario -- extraído de details-user para poder
// reutilizarlo también en la ficha de casa (house-details), igual que ya
// se hizo con UserReceiptComponent, UserCensoComponent y UserUsoComponent.
@Component({
  selector: 'app-user-charges',
  templateUrl: './user-charges.component.html',
  styleUrls: ['./user-charges.component.css']
})
export class UserChargesComponent implements OnInit, OnChanges {
  @Input() usuario!: WaterUserModel;
  // Avisa al contenedor cada vez que se cargan los cargos (ej. para su banner
  // de saldo pendiente).
  @Output() cargosCargados = new EventEmitter<WaterUserChargeModel[]>();

  private readonly fb = inject(FormBuilder);
  private readonly catalogService = inject(CatalogService);
  private readonly userChargeService = inject(UserChargeService);
  private readonly valorGeneralService = inject(ValorGeneralService);

  // Valores generales (multa por falta de pago, corte/reconexión, aviso,
  // válvulas) para sugerir el monto vigente al elegir uno de esos conceptos.
  private valoresGenerales: ValorGeneralModel[] = [];

  chargeForm: FormGroup = this.fb.group({});
  paymentForm: FormGroup = this.fb.group({});
  waiverForm: FormGroup = this.fb.group({});

  displayColumnsCharge: string[] = ['concepto', 'descripcion', 'monto', 'fechaStr', 'montoPagado', 'montoCondonado', 'saldo', 'estatusPago', 'asamblea'];
  dataSourceCharge = new MatTableDataSource<WaterUserChargeModel>();

  conceptosCargo: CatalogOptionModel[] = [];

  totalMonto = 0;
  totalPagado = 0;
  totalCondonado = 0;
  totalSaldo = 0;

  @ViewChild(MatPaginator) paginatorCharge!: MatPaginator;

  ngOnInit(): void {
    this.chargeForm = this.fb.group({
      conceptoId: ['', Validators.required],
      monto: ['', Validators.required],
      fecha: ['', Validators.required],
      descripcion: [''],
      comentario: [''],
      aprobadoAsamblea: [false],
      fechaAsamblea: ['']
    });
    this.paymentForm = this.fb.group({
      aguaUsuarioCargoId: ['', Validators.required],
      noFolio: ['', Validators.required],
      montoAplicado: ['', Validators.required]
    });

    this.waiverForm = this.fb.group({
      aguaUsuarioCargoId: ['', Validators.required],
      monto: [''],
      observaciones: ['', [Validators.required, Validators.pattern(/\S/)]]
    });

    this.catalogService.getOptionsByClave('CONCEPTO_CARGO_EXTRA').subscribe({
      next: (opts) => this.conceptosCargo = opts,
      error: (e: any) => console.error(e)
    });

    this.valorGeneralService.getAll().subscribe({
      next: (resp: any) => { if (resp.metadata?.[0]?.code === '00') this.valoresGenerales = resp.data || []; },
      error: (e: any) => console.error(e)
    });

    this.getCharges();
  }

  // La ficha primero recibe al usuario con lo del listado y luego lo
  // reemplaza por el detalle; se recargan los cargos cuando cambia.
  ngOnChanges(changes: SimpleChanges): void {
    if (changes['usuario'] && !changes['usuario'].firstChange) this.getCharges();
  }

  // Si el concepto elegido es uno de los valores generales, sugiere el monto
  // vigente del año en curso -- solo si el campo está vacío, para no pisar un
  // monto escrito a mano (la multa de válvulas es un rango, el configurado es
  // solo referencia).
  onConceptoCargoChange(conceptoId: number): void {
    const concepto = this.conceptosCargo.find(c => c.catalogoOpcionesId === conceptoId);
    if (!concepto || this.chargeForm.value.monto) return;
    const claveMatch = CLAVES_VALOR_GENERAL.find(cv => cv.nombre === concepto.nombre);
    if (!claveMatch) return;
    const anioActual = new Date().getFullYear();
    const vigente = this.valoresGenerales
      .filter(v => v.clave === claveMatch.clave && v.vigencia <= anioActual)
      .sort((a, b) => b.vigencia - a.vigencia)[0];
    if (vigente) this.chargeForm.patchValue({ monto: vigente.monto });
  }

  getCharges(): void {
    if (!this.usuario?.noUsuario) return;
    this.userChargeService.getChargesByUser(this.usuario.noUsuario).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.[0]?.code === '00') {
          const dataCharge: WaterUserChargeModel[] = resp.data || [];
          this.dataSourceCharge = new MatTableDataSource<WaterUserChargeModel>(dataCharge);
          this.dataSourceCharge.paginator = this.paginatorCharge;
          this.calculateChargeTotals(dataCharge);
          this.cargosCargados.emit(dataCharge);
        }
      },
      error: (e: any) => console.error(e)
    });
  }

  private calculateChargeTotals(dataCharge: WaterUserChargeModel[]): void {
    this.totalMonto = dataCharge.reduce((acc, c) => acc + (Number(c.monto) || 0), 0);
    this.totalPagado = dataCharge.reduce((acc, c) => acc + (Number(c.montoPagado) || 0), 0);
    this.totalCondonado = dataCharge.reduce((acc, c) => acc + (Number(c.montoCondonado) || 0), 0);
    this.totalSaldo = dataCharge.reduce((acc, c) => acc + (Number(c.saldo) || 0), 0);
  }

  onSaveCharge(): void {
    if (this.chargeForm.invalid || !this.usuario?.noUsuario) return;
    const form = this.chargeForm.value;
    const data = {
      noUsuario: this.usuario.noUsuario,
      conceptoId: form.conceptoId,
      descripcion: form.descripcion,
      monto: form.monto,
      fecha: form.fecha,
      comentario: form.comentario,
      aprobadoAsamblea: !!form.aprobadoAsamblea,
      fechaAsamblea: form.aprobadoAsamblea ? form.fechaAsamblea : null
    };
    Swal.fire({ title: 'Guardando...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
    this.userChargeService.saveCharge(data).subscribe({
      next: () => {
        Swal.fire({ icon: 'success', title: 'Cargo registrado', confirmButtonText: 'Aceptar' });
        this.chargeForm.reset();
        this.getCharges();
      },
      error: () => Swal.fire({ icon: 'error', title: 'Error', text: 'Ocurrió un problema al guardar el cargo.', confirmButtonText: 'Cerrar' })
    });
  }

  // Un cargo puede saldarse en uno o varios abonos, cada uno con su propio
  // folio de recibo. Esto se puede llamar varias veces hasta que saldo=0.
  onAddPayment(): void {
    if (this.paymentForm.invalid) return;
    const form = this.paymentForm.value;
    const data = {
      noFolio: form.noFolio,
      montoAplicado: form.montoAplicado
    };
    Swal.fire({ title: 'Guardando...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
    this.userChargeService.addPayment(form.aguaUsuarioCargoId, data).subscribe({
      next: () => {
        Swal.fire({ icon: 'success', title: 'Abono registrado', confirmButtonText: 'Aceptar' });
        this.paymentForm.reset();
        this.getCharges();
      },
      error: () => Swal.fire({ icon: 'error', title: 'Error', text: 'Ocurrió un problema al registrar el abono. Verifica que el folio exista.', confirmButtonText: 'Cerrar' })
    });
  }

  // Cargos con saldo pendiente (los únicos que se pueden condonar).
  get cargosConSaldo(): WaterUserChargeModel[] {
    return this.dataSourceCharge.data.filter(c => !c.pagado);
  }

  get saldoCargoACondonar(): number {
    const id = this.waiverForm.get('aguaUsuarioCargoId')?.value;
    return this.dataSourceCharge.data.find(c => c.aguaUsuarioCargoId === id)?.saldo ?? 0;
  }

  // Condona el saldo de un cargo sin convenio: baja el saldo, no es ingreso.
  // Monto vacío = todo el saldo. Observaciones obligatorias.
  onAddWaiver(): void {
    if (this.waiverForm.invalid) return;
    const form = this.waiverForm.value;
    const monto = form.monto === '' || form.monto == null ? null : Number(form.monto);
    const texto = monto == null ? `todo el saldo (${this.saldoCargoACondonar.toFixed(2)})` : `$${monto.toFixed(2)}`;
    Swal.fire({
      icon: 'warning',
      title: 'Condonar cargo',
      text: `Se condonará ${texto}. El cargo bajará su saldo y no contará como ingreso.`,
      showCancelButton: true,
      confirmButtonText: 'Condonar',
      cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed) return;
      Swal.fire({ title: 'Guardando...', allowOutsideClick: false, didOpen: () => Swal.showLoading() });
      this.userChargeService.addWaiver(form.aguaUsuarioCargoId, { monto, observaciones: form.observaciones.trim() }).subscribe({
        next: () => {
          Swal.fire({ icon: 'success', title: 'Cargo condonado', confirmButtonText: 'Aceptar' });
          this.waiverForm.reset();
          this.getCharges();
        },
        error: (e: any) => Swal.fire({
          icon: 'error', title: 'Error',
          text: e?.error?.metadata?.[0]?.message || 'Ocurrió un problema al condonar el cargo.',
          confirmButtonText: 'Cerrar'
        })
      });
    });
  }

  onCancelWaiver(condonacionId: number): void {
    Swal.fire({
      icon: 'question', title: 'Cancelar condonación',
      text: 'El monto condonado regresará al saldo del cargo.',
      showCancelButton: true, confirmButtonText: 'Cancelar condonación', cancelButtonText: 'Volver'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.userChargeService.deactivateWaiver(condonacionId).subscribe({
        next: () => this.getCharges(),
        error: () => Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo cancelar la condonación.', confirmButtonText: 'Cerrar' })
      });
    });
  }
}
