import { Component, OnInit, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import Swal from 'sweetalert2';
import {
  AvisoGeneralEnteradoModel, AvisoGeneralFotoModel, AvisoGeneralModel, AvisoGeneralService, MEDIOS_ENTERADO
} from '../../../shared/services/aviso-general.service';

// Avisos generales (un mismo comunicado para todos los usuarios, ej. "Reglas
// de cobro 2027") con su soporte: fotos de las hojas de firma de enterado y
// el registro por usuario de quién ya se enteró (fecha, hoja y renglón).
@Component({
  selector: 'app-avisos-generales',
  templateUrl: './avisos-generales.component.html',
  styleUrls: ['./avisos-generales.component.css']
})
export class AvisosGeneralesComponent implements OnInit {

  private readonly service = inject(AvisoGeneralService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly router = inject(Router);

  medios = MEDIOS_ENTERADO;
  columnasAvisos = ['titulo', 'asunto', 'fechaEmision', 'estado', 'enterados', 'hojas'];
  columnasUsuarios = ['noUsuario', 'nombre', 'estatusComite', 'estado', 'fecha', 'hoja', 'renglon', 'acciones'];

  avisos: AvisoGeneralModel[] = [];
  seleccionado: AvisoGeneralModel | null = null;
  formulario: AvisoGeneralModel = { titulo: '' };
  esNuevo = false;

  // Hojas de firma
  fotos: AvisoGeneralFotoModel[] = [];
  fotoUrls: { [id: number]: string } = {};
  hojaNuevaNo: number | null = null;
  subiendo = false;

  // Enterados
  usuarios: AvisoGeneralEnteradoModel[] = [];
  filtroEstado: '' | 'ENTERADOS' | 'PENDIENTES' = '';
  filtroTexto = '';
  captura = { noUsuario: null as number | null, fechaEnterado: new Date().toISOString().substring(0, 10),
              hojaNo: null as number | null, renglonNo: null as number | null, medio: 'HOJA_FIRMA',
              folioRecibo: null as number | null };

  ngOnInit(): void {
    this.cargarAvisos();
  }

  cargarAvisos(seleccionarId?: number): void {
    this.service.listar().subscribe({
      next: (resp: any) => {
        this.avisos = resp.metadata?.code === '00' ? (resp.data || []) : [];
        const id = seleccionarId ?? this.seleccionado?.avisoGeneralId;
        if (id) {
          const a = this.avisos.find(x => x.avisoGeneralId === id);
          if (a) this.seleccionar(a);
        }
      },
      error: () => this.aviso('No se pudieron cargar los avisos', 'Error')
    });
  }

  nuevo(): void {
    this.esNuevo = true;
    this.seleccionado = null;
    this.formulario = { titulo: '', asunto: '', texto: '', fechaEmision: new Date().toISOString().substring(0, 10) };
    this.fotos = [];
    this.usuarios = [];
  }

  seleccionar(a: AvisoGeneralModel): void {
    this.esNuevo = false;
    this.seleccionado = a;
    this.formulario = { ...a };
    this.cargarFotos();
    this.cargarUsuarios();
  }

  guardar(): void {
    if (!this.formulario.titulo?.trim()) {
      this.aviso('Indica el título del aviso', 'Atención');
      return;
    }
    const peticion = this.esNuevo
      ? this.service.crear(this.formulario)
      : this.service.actualizar(this.seleccionado!.avisoGeneralId!, this.formulario);
    peticion.subscribe({
      next: (resp: any) => {
        if (resp.metadata?.code === '00') {
          this.aviso(this.esNuevo ? 'Aviso creado' : 'Aviso actualizado', 'Éxito');
          const id = resp.data?.[0]?.avisoGeneralId;
          this.esNuevo = false;
          this.cargarAvisos(id);
        } else {
          this.aviso(resp.metadata?.detail || 'No se pudo guardar', 'Error');
        }
      },
      error: (e: any) => this.aviso(e?.error?.metadata?.detail || 'No se pudo guardar el aviso', 'Error')
    });
  }

  cambiarEstado(estado: 'ACTIVO' | 'CERRADO'): void {
    this.formulario.estado = estado;
    this.guardar();
  }

  // ------------------------------------------------------- hojas de firma

  cargarFotos(): void {
    if (!this.seleccionado?.avisoGeneralId) return;
    this.service.listarFotos(this.seleccionado.avisoGeneralId).subscribe({
      next: (resp: any) => {
        this.fotos = resp.metadata?.code === '00' ? (resp.data || []) : [];
        this.fotos.forEach(f => {
          if (this.fotoUrls[f.fotoId]) return;
          this.service.getArchivoBlob(f.fotoId).subscribe({
            next: (blob: Blob) => this.fotoUrls[f.fotoId] = URL.createObjectURL(blob),
            error: (e: any) => console.error('Error al cargar la hoja', e)
          });
        });
      },
      error: (e: any) => console.error(e)
    });
  }

  subirFoto(event: Event): void {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0];
    if (!archivo || !this.seleccionado?.avisoGeneralId) return;
    this.subiendo = true;
    this.service.subirFoto(this.seleccionado.avisoGeneralId, archivo, this.hojaNuevaNo).subscribe({
      next: () => {
        this.subiendo = false;
        input.value = '';
        this.hojaNuevaNo = this.hojaNuevaNo != null ? this.hojaNuevaNo + 1 : null;
        this.cargarFotos();
        this.cargarAvisos();
      },
      error: () => {
        this.subiendo = false;
        input.value = '';
        this.aviso('No se pudo subir la hoja', 'Error');
      }
    });
  }

  editarHoja(f: AvisoGeneralFotoModel): void {
    Swal.fire({
      title: 'Número de hoja', input: 'number', inputValue: f.hojaNo ?? '', showCancelButton: true,
      confirmButtonText: 'Guardar', cancelButtonText: 'Cancelar',
      inputValidator: (v) => (!v ? 'Indica el número de hoja' : undefined)
    }).then(r => {
      if (!r.isConfirmed) return;
      this.service.cambiarHoja(f.fotoId, Number(r.value)).subscribe({
        next: () => this.cargarFotos(),
        error: () => this.aviso('No se pudo actualizar la hoja', 'Error')
      });
    });
  }

  eliminarFoto(f: AvisoGeneralFotoModel): void {
    Swal.fire({
      icon: 'warning', title: 'Eliminar hoja', text: '¿Confirmas eliminar esta foto de respaldo?',
      showCancelButton: true, confirmButtonText: 'Eliminar', cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.service.eliminarFoto(f.fotoId).subscribe({
        next: () => {
          if (this.fotoUrls[f.fotoId]) { URL.revokeObjectURL(this.fotoUrls[f.fotoId]); delete this.fotoUrls[f.fotoId]; }
          this.cargarFotos();
          this.cargarAvisos();
        },
        error: () => this.aviso('No se pudo eliminar la hoja', 'Error')
      });
    });
  }

  verFoto(f: AvisoGeneralFotoModel): void {
    const url = this.fotoUrls[f.fotoId];
    if (url) window.open(url, '_blank');
  }

  // --------------------------------------------------------- enterados

  cargarUsuarios(): void {
    if (!this.seleccionado?.avisoGeneralId) return;
    this.service.estadoUsuarios(this.seleccionado.avisoGeneralId).subscribe({
      next: (resp: any) => this.usuarios = resp.metadata?.code === '00' ? (resp.data || []) : [],
      error: () => this.aviso('No se pudo cargar la lista de usuarios', 'Error')
    });
  }

  get usuariosVisibles(): AvisoGeneralEnteradoModel[] {
    const t = this.filtroTexto.trim().toLowerCase();
    return this.usuarios.filter(u => {
      if (this.filtroEstado === 'ENTERADOS' && !u.enterado) return false;
      if (this.filtroEstado === 'PENDIENTES' && u.enterado) return false;
      if (!t) return true;
      return String(u.noUsuario).includes(t) || (u.nombre || '').toLowerCase().includes(t);
    });
  }

  get totalEnterados(): number { return this.usuarios.filter(u => u.enterado).length; }

  // Captura rápida: se teclea el no. de usuario de cada renglón de la hoja.
  registrarCaptura(): void {
    if (!this.seleccionado?.avisoGeneralId || !this.captura.noUsuario) {
      this.aviso('Indica el número de usuario', 'Atención');
      return;
    }
    if (this.captura.medio === 'RECIBO' && !this.captura.folioRecibo) {
      this.aviso('Indica el folio del recibo con el que se entregó', 'Atención');
      return;
    }
    this.registrar({ noUsuario: this.captura.noUsuario, fechaEnterado: this.captura.fechaEnterado,
      hojaNo: this.captura.hojaNo, renglonNo: this.captura.renglonNo, medio: this.captura.medio,
      folioRecibo: this.captura.medio === 'RECIBO' ? this.captura.folioRecibo : null }, true);
  }

  registrarDesdeFila(u: AvisoGeneralEnteradoModel): void {
    this.captura.noUsuario = u.noUsuario;
    this.captura.renglonNo = u.renglonNo ?? this.captura.renglonNo;
    this.registrarCaptura();
  }

  private registrar(req: any, avanzarRenglon: boolean): void {
    this.service.registrarEnterado(this.seleccionado!.avisoGeneralId!, req).subscribe({
      next: (resp: any) => {
        if (resp.metadata?.code === '00') {
          this.aviso(`Enterado registrado: ${resp.data?.[0]?.noUsuario} - ${resp.data?.[0]?.nombre}`, 'Éxito');
          this.captura.noUsuario = null;
          this.captura.folioRecibo = null;
          if (avanzarRenglon && this.captura.renglonNo != null) this.captura.renglonNo += 1;
          this.cargarUsuarios();
          this.cargarAvisos();
        } else {
          this.aviso(resp.metadata?.detail || 'No se pudo registrar', 'Error');
        }
      },
      error: (e: any) => this.aviso(e?.error?.metadata?.detail || 'No se pudo registrar el enterado', 'Error')
    });
  }

  anular(u: AvisoGeneralEnteradoModel): void {
    if (!u.enteradoId) return;
    Swal.fire({
      title: `Anular enterado de ${u.noUsuario} - ${u.nombre}`, input: 'text', inputPlaceholder: 'Motivo (opcional)',
      showCancelButton: true, confirmButtonText: 'Anular', cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.service.anularEnterado(u.enteradoId!, r.value || '').subscribe({
        next: () => { this.cargarUsuarios(); this.cargarAvisos(); },
        error: () => this.aviso('No se pudo anular', 'Error')
      });
    });
  }

  irADetalleUsuario(aguaUsuarioId: number): void {
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }

  // Lista de pendientes para mandar el recordatorio por WhatsApp.
  exportarPendientes(): void {
    const pendientes = this.usuarios.filter(u => !u.enterado);
    const filas = [['No. usuario', 'Nombre'], ...pendientes.map(u => [String(u.noUsuario), u.nombre])];
    const csv = '\uFEFF' + filas.map(f => f.map(c => `"${(c || '').replace(/"/g, '""')}"`).join(',')).join('\n');
    const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = `pendientes_${(this.seleccionado?.titulo || 'aviso').replace(/\s+/g, '_')}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  }

  etiquetaMedio(valor?: string): string {
    return this.medios.find(m => m.valor === valor)?.etiqueta ?? valor ?? '';
  }

  private aviso(mensaje: string, accion: string): void {
    this.snackBar.open(mensaje, accion, { duration: 4000 });
  }
}
