import { Component, OnInit, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import Swal from 'sweetalert2';
import { UserService } from '../../../shared/services/user.service';
import { AvisoComiteService } from '../../../shared/services/aviso-comite.service';
import { TIPOS_ENTREGA } from '../../../shared/models/AvisoAdeudo.model';
import { AvisoComiteModel, RESULTADOS_AVISO_COMITE } from '../../../shared/models/AvisoComite.model';
import { AvisoComiteEntregaDialogComponent } from '../../components/aviso-comite-entrega-dialog/aviso-comite-entrega-dialog.component';

// Control del "Aviso del Comité" (carta general: revisión de usuario, arreglos
// de toma, etc.). Se elige el usuario (autocomplete por N° de usuario/nombre),
// se captura asunto, motivo, resolución y un plazo opcional, y se descarga el
// PDF. Se puede generar varias veces por usuario; no genera cargo. Después de
// la entrega se da seguimiento: cumplió / no cumplió (procede corte).
@Component({
  selector: 'app-aviso-comite-list',
  templateUrl: './aviso-comite-list.component.html',
  styleUrls: ['./aviso-comite-list.component.css']
})
export class AvisoComiteListComponent implements OnInit {

  private readonly userService = inject(UserService);
  private readonly avisoComiteService = inject(AvisoComiteService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);

  tiposEntrega = TIPOS_ENTREGA;

  historialColumns: string[] = [
    'folioNotificacion', 'noUsuario', 'nombreUsuarioTitular', 'noCasaTexto', 'domicilioToma',
    'asunto', 'fechaLimite', 'dateAdd', 'entrega', 'seguimiento', 'acciones'
  ];

  // Autocomplete de usuario -- mismo patrón que "Usuario manual" en
  // AvisoAdeudoListComponent.
  usuarioSearchCtrl = new FormControl('');
  usuarioSearchResults: any[] = [];
  usuarioSeleccionado: { aguaUsuarioId: number; noUsuario: number; nombreCompleto: string } | null = null;

  asunto = 'Revisión de usuario';
  motivo = '';
  resolucion = '';
  fechaLimite: string | null = null;
  resultados = RESULTADOS_AVISO_COMITE;

  generando = false;

  historial: AvisoComiteModel[] = [];
  cargandoHistorial = false;
  mostrarCanceladas = false;

  // Buscar carta por folio dentro del historial.
  filtroFolio: number | string | null = null;

  get historialVisible(): AvisoComiteModel[] {
    // Con un folio escrito se busca entre TODAS (incluidas las canceladas).
    const folio = this.filtroFolio ? String(this.filtroFolio).trim() : '';
    if (folio) {
      return this.historial.filter(a => String(a.folioNotificacion ?? '').includes(folio));
    }
    return this.mostrarCanceladas ? this.historial : this.historial.filter(a => !a.cancelado);
  }

  get formularioValido(): boolean {
    return !!this.usuarioSeleccionado && this.asunto.trim().length > 0 && this.resolucion.trim().length > 0;
  }

  etiquetaTipoEntrega(valor: string | undefined): string {
    return this.tiposEntrega.find(t => t.valor === valor)?.etiqueta ?? valor ?? '';
  }

  // "dd/MM/yyyy" armado con puro texto -- ver mismo criterio en
  // AvisoAdeudoListComponent.formatearFechaNaive().
  formatearFechaNaive(fechaISO: string | undefined): string {
    if (!fechaISO) return '';
    const [anio, mes, dia] = fechaISO.substring(0, 10).split('-');
    return `${dia}/${mes}/${anio}`;
  }

  ngOnInit(): void {
    this.cargarHistorial();

    this.usuarioSearchCtrl.valueChanges.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      switchMap(term => {
        const value = typeof term === 'string' ? term.trim() : '';
        if (value.length < 2) return of([]);
        return this.userService.searchUsersByNumber(value);
      })
    ).subscribe({
      next: (results: any) => this.usuarioSearchResults = results || [],
      error: () => this.usuarioSearchResults = []
    });
  }

  displayUsuario = (usuario: { noUsuario: number; nombreCompleto: string }): string => {
    return usuario?.nombreCompleto ? `N° ${usuario.noUsuario} - ${usuario.nombreCompleto}` : '';
  };

  onUsuarioSeleccionado(event: MatAutocompleteSelectedEvent): void {
    this.usuarioSeleccionado = event.option.value;
  }

  // Link directo a la ficha completa del usuario -- se abre en pestaña
  // nueva (mismo criterio que el resto de avisos) para no perder lo que se
  // esté capturando en esta pantalla.
  irADetalleUsuario(aguaUsuarioId?: number): void {
    if (!aguaUsuarioId) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }

  private cargarHistorial(): void {
    this.cargandoHistorial = true;
    this.avisoComiteService.getHistorial().subscribe({
      next: (resp: any) => {
        this.cargandoHistorial = false;
        if (resp.metadata?.code === '00') {
          this.historial = resp.data || [];
        }
      },
      error: (e: any) => {
        this.cargandoHistorial = false;
        console.error(e);
      }
    });
  }

  generarAviso(): void {
    if (!this.formularioValido || !this.usuarioSeleccionado) {
      this.openSnackBar('Selecciona el usuario e indica el asunto y la resolución del Comité', 'Atención');
      return;
    }

    Swal.fire({
      title: `¿Generar Aviso del Comité?`,
      html: `N° ${this.usuarioSeleccionado.noUsuario} - ${this.usuarioSeleccionado.nombreCompleto}. Se le asigna folio consecutivo y queda registrado en el historial.`,
      icon: 'question',
      showCancelButton: true,
      confirmButtonText: 'Sí, generar',
      cancelButtonText: 'Cancelar'
    }).then(result => {
      if (!result.isConfirmed) return;
      this.confirmarGeneracion();
    });
  }

  private confirmarGeneracion(): void {
    this.generando = true;
    this.avisoComiteService.generar({
      aguaUsuarioId: this.usuarioSeleccionado!.aguaUsuarioId,
      asunto: this.asunto.trim(),
      motivo: this.motivo.trim(),
      resolucion: this.resolucion.trim(),
      fechaLimite: this.fechaLimite || null
    }).subscribe({
      next: (resp) => {
        this.generando = false;
        const blob = resp.body;
        if (!blob) {
          this.openSnackBar('No se recibió el PDF generado', 'Error');
          return;
        }
        this.descargarBlob(blob, 'aviso_comite.pdf');
        this.openSnackBar('Aviso generado correctamente', 'Éxito');

        this.usuarioSeleccionado = null;
        this.usuarioSearchCtrl.setValue('');
        this.asunto = 'Revisión de usuario';
        this.motivo = '';
        this.resolucion = '';
        this.fechaLimite = null;
        this.cargarHistorial();
      },
      error: (e: any) => {
        this.generando = false;
        console.error(e);
        const mensaje = e?.headers?.get?.('X-Error-Message') || 'No se pudo generar el aviso';
        this.openSnackBar(mensaje, 'Error');
      }
    });
  }

  registrarEntrega(aviso: AvisoComiteModel): void {
    const dialogRef = this.dialog.open(AvisoComiteEntregaDialogComponent, {
      width: '480px',
      data: { aviso }
    });
    dialogRef.afterClosed().subscribe((guardado: boolean) => {
      if (guardado) {
        this.openSnackBar('Entrega registrada', 'Éxito');
        this.cargarHistorial();
      }
    });
  }

  // Reabre el mismo dialog solo para consultar/agregar/quitar las fotos de
  // respaldo de una entrega ya registrada -- mismo patrón que Aviso de
  // Bomba/Cartas de adeudo.
  verEvidenciaFotografica(aviso: AvisoComiteModel): void {
    this.dialog.open(AvisoComiteEntregaDialogComponent, {
      width: '480px',
      data: { aviso, soloVerFotos: true }
    });
  }

  // Envuelve el texto seleccionado con ** ** (el PDF lo imprime en negrita).
  negrita(el: HTMLTextAreaElement, campo: 'motivo' | 'resolucion'): void {
    const ini = el.selectionStart ?? 0;
    const fin = el.selectionEnd ?? 0;
    if (ini === fin) {
      this.openSnackBar('Selecciona primero el texto que quieres en negrita', 'Atención');
      return;
    }
    const valor = this[campo];
    this[campo] = valor.substring(0, ini) + '**' + valor.substring(ini, fin) + '**' + valor.substring(fin);
  }

  reimprimirAviso(aviso: AvisoComiteModel): void {
    this.avisoComiteService.reimprimir(aviso.avisoComiteId).subscribe({
      next: (resp) => {
        if (!resp.body || resp.body.size === 0) {
          this.openSnackBar('No se pudo reimprimir el aviso', 'Error');
          return;
        }
        this.descargarBlob(resp.body, `aviso_comite_folio_${aviso.folioNotificacion}.pdf`);
      },
      error: (e: any) => {
        console.error(e);
        this.openSnackBar(e?.headers?.get?.('X-Error-Message') || 'No se pudo reimprimir el aviso', 'Error');
      }
    });
  }

  etiquetaResultado(valor: string | undefined): string {
    return this.resultados.find(r => r.valor === valor)?.etiqueta ?? valor ?? '';
  }

  // Seguimiento: marca si el usuario cumplió lo indicado, no cumplió u otro.
  registrarResultado(aviso: AvisoComiteModel): void {
    const opciones = this.resultados
      .map(r => `<option value="${r.valor}" ${r.valor === aviso.resultado ? 'selected' : ''}>${r.etiqueta}</option>`).join('');
    Swal.fire({
      title: `Seguimiento -- folio ${aviso.folioNotificacion}`,
      html:
        `<p style="font-size:0.9em">${aviso.noUsuario} - ${aviso.nombreUsuarioTitular}<br><b>${aviso.asunto || ''}</b></p>` +
        `<select id="swal-resultado" class="swal2-select" style="width:90%">${opciones}</select>` +
        `<textarea id="swal-coment" class="swal2-textarea" placeholder="Comentario (opcional)">${aviso.comentarioResultado || ''}</textarea>`,
      showCancelButton: true, confirmButtonText: 'Guardar', cancelButtonText: 'Cancelar', focusConfirm: false,
      preConfirm: () => ({
        resultado: (document.getElementById('swal-resultado') as HTMLSelectElement).value,
        comentario: (document.getElementById('swal-coment') as HTMLTextAreaElement).value.trim()
      })
    }).then(r => {
      if (!r.isConfirmed || !r.value) return;
      const v = r.value as { resultado: string; comentario: string };
      this.avisoComiteService.registrarResultado(aviso.avisoComiteId, v.resultado, v.comentario).subscribe({
        next: () => { this.openSnackBar('Seguimiento registrado', 'Éxito'); this.cargarHistorial(); },
        error: (e: any) => { console.error(e); this.openSnackBar('No se pudo registrar el seguimiento', 'Error'); }
      });
    });
  }

  cancelarAviso(aviso: AvisoComiteModel): void {
    Swal.fire({
      title: `¿Cancelar el folio ${aviso.folioNotificacion}?`,
      text: `${aviso.noUsuario} - ${aviso.nombreUsuarioTitular}. Se oculta del historial, pero se puede consultar con "Mostrar cancelados".`,
      icon: 'warning',
      showCancelButton: true,
      confirmButtonText: 'Sí, cancelar',
      cancelButtonText: 'No'
    }).then(result => {
      if (!result.isConfirmed) return;
      this.avisoComiteService.cancelar(aviso.avisoComiteId).subscribe({
        next: () => {
          this.openSnackBar('Aviso cancelado', 'Éxito');
          this.cargarHistorial();
        },
        error: (e: any) => {
          console.error(e);
          this.openSnackBar('No se pudo cancelar el aviso', 'Error');
        }
      });
    });
  }

  reactivarAviso(aviso: AvisoComiteModel): void {
    this.avisoComiteService.reactivar(aviso.avisoComiteId).subscribe({
      next: () => {
        this.openSnackBar('Aviso reactivado', 'Éxito');
        this.cargarHistorial();
      },
      error: (e: any) => {
        console.error(e);
        this.openSnackBar('No se pudo reactivar el aviso', 'Error');
      }
    });
  }

  private descargarBlob(blob: Blob, nombreArchivo: string): void {
    const url = URL.createObjectURL(blob);
    const enlace = document.createElement('a');
    enlace.href = url;
    enlace.download = nombreArchivo;
    enlace.click();
    URL.revokeObjectURL(url);
  }

  private openSnackBar(message: string, action: string): void {
    this.snackBar.open(message, action, { duration: 4000 });
  }
}
