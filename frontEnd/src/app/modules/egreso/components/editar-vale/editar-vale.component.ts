import { Component, Inject, OnInit, inject } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { WaterEgresoModel } from 'src/app/modules/shared/models/WaterEgreso.model';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { WaterEgresoService } from 'src/app/modules/shared/services/water-egreso.service';

export interface EditarValeDialogData {
  vale: WaterEgresoModel;
}

// Edita los datos de un vale ya emitido (fecha, folio, comprobante, categoria,
// proveedor, descripcion, justificacion). Si el vale tiene gastos adentro, su
// monto es la suma de ellos (se edita cada gasto en Todos los gastos); solo un
// vale de un solo pago permite cambiar el monto aqui.
@Component({
  selector: 'app-editar-vale',
  templateUrl: './editar-vale.component.html'
})
export class EditarValeComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly catalogService = inject(CatalogService);
  private readonly egresoService = inject(WaterEgresoService);

  form!: FormGroup;
  conceptos: CatalogOptionModel[] = [];
  tiposComprobante: CatalogOptionModel[] = [];
  guardando = false;
  error = '';

  constructor(
    public dialogRef: MatDialogRef<EditarValeComponent>,
    @Inject(MAT_DIALOG_DATA) public data: EditarValeDialogData
  ) { }

  get sinLineas(): boolean { return !(this.data.vale.lineas || []).length; }

  ngOnInit(): void {
    const v = this.data.vale;
    this.form = this.fb.group({
      fechaPago: [v.fechaPago || '', Validators.required],
      fechaCompra: [v.fechaCompra || ''],
      tipoComprobanteId: [v.tipoComprobanteId || ''],
      conceptoId: [v.conceptoId || ''],
      noFolio: [v.noFolio || ''],
      proveedor: [v.proveedor || ''],
      descripcion: [v.descripcion || ''],
      justificacion: [v.justificacion || ''],
      monto: [v.monto]
    });
    this.catalogService.getOptionsByClave('CONCEPTOS_EGRESO').subscribe({ next: o => this.conceptos = o, error: e => console.error(e) });
    this.catalogService.getOptionsByClave('TIPO_COMPROBANTE_EGRESO').subscribe({ next: o => this.tiposComprobante = o, error: e => console.error(e) });
  }

  guardar(): void {
    if (this.form.invalid) return;
    const f = this.form.value;
    this.guardando = true;
    this.error = '';
    this.egresoService.actualizarVale(this.data.vale.aguaEgresosId!, {
      fechaPago: f.fechaPago,
      fechaCompra: f.fechaCompra || null,
      tipoComprobanteId: f.tipoComprobanteId || null,
      conceptoId: f.conceptoId || null,
      noFolio: f.noFolio || null,
      proveedor: f.proveedor || null,
      personaId: this.data.vale.personaId || null,
      descripcion: f.descripcion || null,
      justificacion: f.justificacion || null,
      monto: this.sinLineas ? f.monto : null
    }).subscribe({
      next: () => this.dialogRef.close(1),
      error: (e: any) => { this.guardando = false; this.error = e?.error?.metadata?.[0]?.message || 'No se pudo guardar el vale.'; }
    });
  }
}
