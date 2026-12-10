import { Component, Inject, OnInit, inject, Optional } from '@angular/core';
import { FormArray, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { debounceTime, distinctUntilChanged } from 'rxjs/operators';
import { CatalogOptionModel } from 'src/app/modules/shared/models/Catalog.model';
import { WaterUserChargeModel } from 'src/app/modules/shared/models/WaterUserCharge.model';
import { AgreementService } from 'src/app/modules/shared/services/agreement.service';
import { CatalogService } from 'src/app/modules/shared/services/catalog.service';
import { UserChargeService } from 'src/app/modules/shared/services/user-charge.service';
import { UserService } from 'src/app/modules/shared/services/user.service';

// Cuando se abre desde la ficha de usuario ya se manda el usuario, y no
// hace falta el autocomplete (mismo patrón que AssemblyNewAttendanceComponent).
export interface NewConvenioDialogData {
  noUsuario?: number;
  nombreUsuario?: string;
  // Cuando el convenio nace de una carta de adeudo: se liga y se cierra la carta.
  avisoAdeudoId?: number;
  // Valores sugeridos (editables) tomados de la carta.
  adeudo?: number;
  motivo?: string;
  fechaCompromisoPago?: string;
  // Si viene, el diálogo EDITA este convenio.
  convenio?: any;
}

@Component({
  selector: 'app-new-convenio',
  templateUrl: './new-convenio.component.html',
  styleUrls: ['./new-convenio.component.css']
})
export class NewConvenioComponent implements OnInit {

  private readonly fb = inject(FormBuilder);
  private readonly agreementService = inject(AgreementService);
  private readonly userChargeService = inject(UserChargeService);
  private readonly userService = inject(UserService);
  private readonly catalogService = inject(CatalogService);

  public convenioForm!: FormGroup;
  usuariosFiltrados: any[] = [];
  usuarioSeleccionado: any;
  cargosPendientes: WaterUserChargeModel[] = [];
  estatusConvenio: CatalogOptionModel[] = [];

  constructor(
    public dialogRef: MatDialogRef<NewConvenioComponent>,
    @Optional() @Inject(MAT_DIALOG_DATA) public data: NewConvenioDialogData | null
  ) { }

  ngOnInit(): void {
    this.convenioForm = this.fb.group({
      noUsuario:            ['', Validators.required],
      noFolio:              [''], // opcional: no todos los convenios llevan folio del talonario
      fecha:                ['', Validators.required],
      motivo:               ['', Validators.required],
      comentario:           [''],
      adeudo:               ['', Validators.required],
      fechaCompromisoPago:  [''],
      estatusConvenioId:    [''],
      lineasArray:          this.fb.array([])
    });

    this.catalogService.getOptionsByClave('ESTATUS_CONVENIO').subscribe({
      next: (opts) => this.estatusConvenio = opts,
      error: (e: any) => console.error(e)
    });

    const dialogData = this.data;
    const edit = dialogData?.convenio;
    if (edit) {
      this.usuarioSeleccionado = { noUsuario: edit.noUsuario, nombreCompleto: edit.nombreUsuario };
      this.convenioForm.get('noUsuario')?.setValue(edit.noUsuario);
      this.convenioForm.patchValue({
        noFolio: edit.noFolio ?? '',
        fecha: edit.fecha ? String(edit.fecha).substring(0, 10) : '',
        motivo: edit.motivo ?? '',
        comentario: edit.comentario ?? '',
        adeudo: edit.adeudo ?? '',
        fechaCompromisoPago: edit.fechaCompromisoPago ? String(edit.fechaCompromisoPago).substring(0, 10) : ''
      });
      this.convenioForm.get('adeudo')?.clearValidators();
      this.convenioForm.get('adeudo')?.updateValueAndValidity();
    } else if (dialogData?.noUsuario) {
      // Ya viene el usuario desde la ficha de usuario: se salta el autocomplete.
      this.usuarioSeleccionado = { noUsuario: dialogData.noUsuario, nombreCompleto: dialogData.nombreUsuario };
      this.convenioForm.get('noUsuario')?.setValue(dialogData.noUsuario);
      this.loadCargosPendientes(dialogData.noUsuario);
      this.convenioForm.patchValue({
        fecha: new Date().toISOString().substring(0, 10),
        adeudo: dialogData.adeudo ?? '',
        motivo: dialogData.motivo ?? '',
        fechaCompromisoPago: dialogData.fechaCompromisoPago ?? ''
      });
    } else {
      this.initUsuarioAutocomplete();
    }
  }

  private initUsuarioAutocomplete(): void {
    this.convenioForm.get('noUsuario')?.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged())
      .subscribe(value => {
        if (!value || typeof value !== 'string') return;
        this.userService.searchUsersByNumber(value).subscribe((resp: any) => {
          this.usuariosFiltrados = resp;
        });
      });
  }

  displayUsuario(user: any): string {
    return user ? `${user.noUsuario} - ${user.nombreCompleto}` : '';
  }

  onUsuarioSelected(user: any): void {
    this.usuarioSeleccionado = user;
    this.loadCargosPendientes(user.noUsuario);
  }

  get lineasArray(): FormArray {
    return this.convenioForm.get('lineasArray') as FormArray;
  }

  private loadCargosPendientes(noUsuario: number): void {
    this.lineasArray.clear();
    this.userChargeService.getPendientesByUser(noUsuario).subscribe({
      next: (resp: any) => {
        if (resp.metadata[0].code !== '00') return;
        this.cargosPendientes = resp.data;
        this.cargosPendientes.forEach(cargo => {
          this.lineasArray.push(this.fb.group({
            aguaUsuarioCargoId: [cargo.aguaUsuarioCargoId],
            concepto:           [cargo.concepto?.nombre],
            saldo:              [cargo.saldo],
            montoCondonado:     [0]
          }));
        });
      },
      error: (e: any) => console.error(e)
    });
  }

  get esEdicion(): boolean { return !!this.data?.convenio; }

  onSave(): void {
    const form = this.convenioForm.value;
    if (this.esEdicion) {
      this.agreementService.actualizar(this.data!.convenio.aguaConvenioId, {
        noFolio: form.noFolio || null,
        fecha: form.fecha,
        motivo: form.motivo,
        comentario: form.comentario,
        adeudo: form.adeudo === '' || form.adeudo == null ? null : form.adeudo,
        fechaCompromisoPago: form.fechaCompromisoPago || null
      }).subscribe({
        next: () => this.dialogRef.close(3),
        error: () => this.dialogRef.close(2)
      });
      return;
    }
    const cargos = (form.lineasArray as any[])
      .filter(l => Number(l.montoCondonado) > 0)
      .map(l => ({ aguaUsuarioCargoId: l.aguaUsuarioCargoId, montoCondonado: l.montoCondonado }));

    const data = {
      noUsuario:            this.usuarioSeleccionado?.noUsuario,
      noFolio:              form.noFolio || null,
      fecha:                form.fecha,
      motivo:               form.motivo,
      comentario:           form.comentario,
      adeudo:               form.adeudo,
      fechaCompromisoPago:  form.fechaCompromisoPago || null,
      estatusConvenioId:    form.estatusConvenioId || null,
      avisoAdeudoId:        this.data?.avisoAdeudoId ?? null,
      cargos
    };

    this.agreementService.save(data).subscribe({
      next: () => this.dialogRef.close(1),
      error: () => this.dialogRef.close(2)
    });
  }

  onCancel(): void {
    this.dialogRef.close();
  }
}
