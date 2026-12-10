import { Component, inject, OnInit } from '@angular/core';
import { FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ReceiptService } from 'src/app/modules/shared/services/receipt.service';

@Component({
  selector: 'app-receipt-cancelled',
  templateUrl: './receipt-cancelled.component.html',
  styleUrls: ['./receipt-cancelled.component.css']
})
export class ReceiptCancelledComponent implements OnInit{

  private readonly receiptService = inject(ReceiptService);
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(MatDialogRef<ReceiptCancelledComponent>);
  private readonly snackBar = inject(MatSnackBar);

  public receiptForm!: FormGroup;

  ngOnInit(): void {
    this.initForm();
  }

   private initForm(): void {
      this.receiptForm = this.fb.group({
        noFolio: ['',Validators.required],
        // Por default el día de hoy (formato yyyy-MM-dd, el que espera el backend).
        fecha: [this.hoy(), Validators.required],
      });
    }

  onSave(){
    if (this.receiptForm.invalid) {
      this.snackBar.open('Indica el folio y la fecha', 'Atención', { duration: 3000 });
      return;
    }
    let data ={
      noFolio: this.receiptForm.get('noFolio')?.value,
      fechaStr: this.receiptForm.get('fecha')?.value,
    }
    this.saveReceiptCancelledData(data);
  }

  onCancel(){
    this.dialogRef.close();
  }

  // Fecha local de hoy como yyyy-MM-dd (sin convertir a UTC, para no adelantar/atrasar el día).
  private hoy(): string {
    const d = new Date();
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }


  private saveReceiptCancelledData(data: any): void {
    this.receiptService.saveReceiptCancelled(data)
      .subscribe({
        // Al cerrar con 1, la lista avisa "Folio cancelado registrado" y se recarga.
        next: () => this.dialogRef.close(1),
        error: (e: any) => {
          console.error(e);
          this.snackBar.open('No se pudo registrar el folio cancelado (¿ya existe ese folio?)', 'Error', { duration: 4000 });
        }
      });
  }

}
