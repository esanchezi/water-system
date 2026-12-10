import { Component, Inject, OnInit } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TIPOS_ENTREGA } from '../../../shared/models/AvisoAdeudo.model';
import { AvisoMedidorEntregaModel, AvisoMedidorModel } from '../../../shared/models/AvisoMedidor.model';
import { AvisoMedidorFotoModel } from '../../../shared/models/AvisoMedidorFoto.model';
import { AvisoMedidorService } from '../../../shared/services/aviso-medidor.service';
import { AvisoMedidorFotoService } from '../../../shared/services/aviso-medidor-foto.service';
import Swal from 'sweetalert2';

export interface AvisoMedidorEntregaDialogData {
  aviso: AvisoMedidorModel;
  // true cuando se reabre este mismo dialog SOLO para consultar (y en su
  // caso agregar/quitar) las fotos de respaldo de una entrega YA
  // registrada -- ver AvisoBombaEntregaDialogComponent, mismo patrón.
  soloVerFotos?: boolean;
}

// Captura la sección "RAZÓN DE NOTIFICACIÓN" de la carta física de Aviso de
// Instalación de Medidor -- mismo shape/opciones que
// AvisoBombaEntregaDialogComponent (reutiliza TIPOS_ENTREGA), incluyendo
// fotos de respaldo cuando no se encontró a nadie o se negaron a firmar.
@Component({
  selector: 'app-aviso-medidor-entrega-dialog',
  templateUrl: './aviso-medidor-entrega-dialog.component.html',
  styleUrls: ['./aviso-medidor-entrega-dialog.component.css']
})
export class AvisoMedidorEntregaDialogComponent implements OnInit {

  tiposEntrega = TIPOS_ENTREGA;

  tipoEntrega = '';
  fechaEntrega = new Date().toISOString().substring(0, 10);
  nombreReceptor = '';
  parentescoReceptor = '';
  nombreNotificador = 'Elizabeth Sánchez';
  nombreTestigo1 = '';
  nombreTestigo2 = '';
  comentarioEntrega = '';

  guardando = false;
  error = '';

  // Fotos de respaldo (cuando no se encontró al usuario o se negó a firmar)
  fotos: AvisoMedidorFotoModel[] = [];
  fotoUrls: { [fotoId: number]: string } = {};
  subiendoFoto = false;

  get requiereFotos(): boolean {
    return this.tipoEntrega === 'NO_ENCONTRADO' || this.tipoEntrega === 'SE_NEGO' || this.data.soloVerFotos === true;
  }

  get requiereReceptor(): boolean {
    return this.tipoEntrega === 'OTRA_PERSONA';
  }

  get requiereTestigos(): boolean {
    return this.tipoEntrega === 'SE_NEGO' || this.tipoEntrega === 'NO_ENCONTRADO';
  }

  get formularioValido(): boolean {
    if (!this.tipoEntrega || !this.nombreNotificador.trim()) return false;
    if (this.requiereReceptor && (!this.nombreReceptor.trim() || !this.parentescoReceptor.trim())) return false;
    if (this.requiereTestigos && !this.nombreTestigo1.trim()) return false;
    return true;
  }

  constructor(
    public dialogRef: MatDialogRef<AvisoMedidorEntregaDialogComponent>,
    private readonly avisoMedidorService: AvisoMedidorService,
    private readonly avisoMedidorFotoService: AvisoMedidorFotoService,
    @Inject(MAT_DIALOG_DATA) public data: AvisoMedidorEntregaDialogData
  ) { }

  ngOnInit(): void {
    this.cargarFotos();
  }

  private cargarFotos(): void {
    this.avisoMedidorFotoService.listarPorAviso(this.data.aviso.avisoMedidorId).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.code !== '00') return;
        this.fotos = resp.data || [];
        this.fotos.forEach(f => {
          if (this.fotoUrls[f.fotoId]) return;
          this.avisoMedidorFotoService.getArchivoBlob(f.fotoId).subscribe({
            next: (blob: Blob) => this.fotoUrls[f.fotoId] = URL.createObjectURL(blob),
            error: (e: any) => console.error('Error al cargar foto', e)
          });
        });
      },
      error: (e: any) => console.error('Error al consultar fotos de la entrega', e)
    });
  }

  subirFoto(event: Event): void {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0];
    if (!archivo) return;
    this.subiendoFoto = true;
    this.avisoMedidorFotoService.subirFoto(this.data.aviso.avisoMedidorId, archivo).subscribe({
      next: () => {
        this.subiendoFoto = false;
        input.value = '';
        this.cargarFotos();
      },
      error: (e: any) => {
        this.subiendoFoto = false;
        input.value = '';
        console.error(e);
        Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo subir la foto.', confirmButtonText: 'Cerrar' });
      }
    });
  }

  eliminarFoto(foto: AvisoMedidorFotoModel): void {
    Swal.fire({
      icon: 'warning',
      title: 'Eliminar foto',
      text: '¿Confirmas eliminar esta foto de respaldo?',
      showCancelButton: true,
      confirmButtonText: 'Eliminar',
      cancelButtonText: 'Cancelar'
    }).then(result => {
      if (!result.isConfirmed) return;
      this.avisoMedidorFotoService.eliminarFoto(foto.fotoId).subscribe({
        next: () => {
          if (this.fotoUrls[foto.fotoId]) {
            URL.revokeObjectURL(this.fotoUrls[foto.fotoId]);
            delete this.fotoUrls[foto.fotoId];
          }
          this.cargarFotos();
        },
        error: (e: any) => {
          console.error(e);
          Swal.fire({ icon: 'error', title: 'Error', text: 'No se pudo eliminar la foto.', confirmButtonText: 'Cerrar' });
        }
      });
    });
  }

  guardar(): void {
    if (!this.formularioValido) return;
    this.guardando = true;
    this.error = '';

    const datos: AvisoMedidorEntregaModel = {
      tipoEntrega: this.tipoEntrega,
      nombreReceptor: this.requiereReceptor ? this.nombreReceptor.trim() : undefined,
      parentescoReceptor: this.requiereReceptor ? this.parentescoReceptor.trim() : undefined,
      nombreNotificador: this.nombreNotificador.trim(),
      nombreTestigo1: this.nombreTestigo1.trim() || undefined,
      nombreTestigo2: this.nombreTestigo2.trim() || undefined,
      comentarioEntrega: this.comentarioEntrega.trim() || undefined,
      // Se manda "naive" (sin Z ni offset) a propósito -- mismo criterio
      // que el resto de los diálogos de entrega, para que no se corra un
      // día al guardarla/mostrarla de vuelta.
      fechaEntrega: this.fechaEntrega ? this.fechaEntrega + 'T00:00:00' : undefined
    };

    this.avisoMedidorService.marcarEntregada(this.data.aviso.avisoMedidorId, datos).subscribe({
      next: () => {
        this.guardando = false;
        this.dialogRef.close(true);
      },
      error: (e: any) => {
        this.guardando = false;
        this.error = 'No se pudo registrar la entrega, intenta de nuevo.';
        console.error(e);
      }
    });
  }

  cancelar(): void {
    this.dialogRef.close(false);
  }
}
