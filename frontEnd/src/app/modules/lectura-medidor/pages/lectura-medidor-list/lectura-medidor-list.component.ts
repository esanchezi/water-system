import { Component, OnInit, ViewChild, inject } from '@angular/core';
import { MatPaginator } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableDataSource } from '@angular/material/table';
import Swal from 'sweetalert2';
import { LecturaMedidorService } from '../../../shared/services/lectura-medidor.service';
import { LecturaMedidorModel, MedidorUsuarioModel } from '../../../shared/models/LecturaMedidor.model';

// Captura de lecturas de medidor: usuario + fecha + lectura + foto.
// Se carga por rango de fechas (por default el año en curso).
@Component({
  selector: 'app-lectura-medidor-list',
  templateUrl: './lectura-medidor-list.component.html',
  styleUrls: ['./lectura-medidor-list.component.css']
})
export class LecturaMedidorListComponent implements OnInit {

  private readonly lecturaService = inject(LecturaMedidorService);
  private readonly snackBar = inject(MatSnackBar);

  columnas = ['fechaLectura', 'usuario', 'domicilioToma', 'lectura', 'consumo', 'consumoInicial', 'observaciones', 'acciones'];
  dataSource = new MatTableDataSource<LecturaMedidorModel>();

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  // Medidores instalados (de los Avisos de Instalación)
  columnasMedidores = ['usuario', 'domicilioToma', 'noSerieMedidor', 'lecturaInicial', 'ultima', 'acciones'];
  medidoresSource = new MatTableDataSource<MedidorUsuarioModel>();
  cargandoMedidores = false;
  medidorElegido: MedidorUsuarioModel | null = null;

  // Formulario
  fechaLectura = this.hoy();
  lectura = '';
  observaciones = '';
  foto: File | null = null;
  fotoPreview: string | null = null;
  editandoId: number | null = null;
  guardando = false;

  // Lista
  desde = `${new Date().getFullYear()}-01-01`;
  hasta = this.hoy();
  cargando = false;

  get formularioValido(): boolean {
    return (!!this.medidorElegido || !!this.editandoId) && !!this.fechaLectura && this.lectura.trim() !== '' && !this.lecturaInvalida;
  }

  // Los dígitos del medidor vienen juntos (negros = m³, 3 rojos = litros):
  // "00010201" -> 10.201 m³. Un número con punto decimal ya se toma como m³.
  private aM3(texto?: string | null): number | null {
    const t = (texto ?? '').trim().replace(/[\s|]/g, '');
    if (/^\d+$/.test(t)) return Number(t) / 1000;
    if (/^\d+\.\d+$/.test(t)) return Number(t);
    return null;
  }

  get lecturaM3(): number | null {
    return this.aM3(this.lectura);
  }

  get lecturaInvalida(): string {
    const t = this.lectura.trim();
    if (t !== '' && !/^\d{1,8}$/.test(t)) return 'Captura solo números, con todos los dígitos del medidor (hasta 8)';
    return '';
  }

  // Consumo desde la instalación: lectura capturada - lectura inicial del aviso.
  get consumoInicial(): number | null {
    const actual = this.lecturaM3;
    const inicial = this.aM3(this.medidorElegido?.lecturaInicial);
    return actual !== null && inicial !== null ? actual - inicial : null;
  }

  // Consumo contra la lectura anterior por fecha, en vivo mientras se captura.
  get consumoPrevio(): number | null {
    if (this.lecturaM3 === null || !this.fechaLectura) return null;
    const uid = this.medidorElegido?.aguaUsuarioId;
    if (!uid) return null;
    const previas = this.dataSource.data
      .filter(l => l.aguaUsuarioId === uid && l.lecturaMedidorId !== this.editandoId && l.lecturaM3 != null
        && l.fechaLectura.substring(0, 10) <= this.fechaLectura)
      .sort((a, b) => a.fechaLectura.localeCompare(b.fechaLectura) || a.lecturaMedidorId - b.lecturaMedidorId);
    if (previas.length === 0) return null;
    return (this.lecturaM3 as number) - (previas[previas.length - 1].lecturaM3 as number);
  }

  ngOnInit(): void {
    this.dataSource.filterPredicate = (l, filtro) => {
      const base = [l.noUsuario, l.nombreUsuario, l.domicilioToma, l.lectura, l.noSerieMedidor, l.observaciones]
        .filter(v => v != null && v !== '').join(' ').toLowerCase();
      return filtro.split(' ').filter(w => w).every(w => base.includes(w));
    };

    this.medidoresSource.filterPredicate = (m, filtro) => {
      const base = [m.noUsuario, m.nombreUsuario, m.domicilioToma, m.noSerieMedidor]
        .filter(v => v != null && v !== '').join(' ').toLowerCase();
      return filtro.split(' ').filter(w => w).every(w => base.includes(w));
    };
    this.cargarMedidores();
    this.cargar();
  }

  cargarMedidores(): void {
    this.cargandoMedidores = true;
    this.lecturaService.getMedidores().subscribe({
      next: (resp: any) => {
        this.cargandoMedidores = false;
        const ok = resp.metadata?.[0]?.code === '00' || resp.metadata?.code === '00';
        this.medidoresSource.data = ok ? (resp.data || []) : [];
      },
      error: (e) => {
        this.cargandoMedidores = false;
        console.error(e);
        this.snackBar.open('No se pudieron cargar los medidores', 'Error', { duration: 3000 });
      }
    });
  }

  buscarMedidor(texto: string): void {
    this.medidoresSource.filter = texto.trim().toLowerCase();
  }

  elegirMedidor(m: MedidorUsuarioModel): void {
    this.limpiarFormulario();
    this.medidorElegido = m;
    setTimeout(() => window.scrollTo({ top: document.body.scrollHeight / 4, behavior: 'smooth' }), 0);
  }

  private hoy(): string {
    const d = new Date();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    return `${d.getFullYear()}-${mm}-${dd}`;
  }

  formatearFecha(f?: string): string {
    if (!f) return '';
    const [a, m, d] = f.substring(0, 10).split('-');
    return `${d}/${m}/${a}`;
  }

  cargar(): void {
    this.cargando = true;
    this.lecturaService.listar(this.desde, this.hasta).subscribe({
      next: (resp: any) => {
        this.cargando = false;
        this.dataSource.data = resp.metadata?.[0]?.code === '00' || resp.metadata?.code === '00' ? (resp.data || []) : [];
        this.dataSource.paginator = this.paginator;
      },
      error: (e) => {
        this.cargando = false;
        console.error(e);
        this.snackBar.open('No se pudieron cargar las lecturas', 'Error', { duration: 3000 });
      }
    });
  }

  verTodo(): void {
    this.desde = '';
    this.hasta = '';
    this.cargar();
  }

  buscar(texto: string): void {
    this.dataSource.filter = texto.trim().toLowerCase();
    this.paginator?.firstPage();
  }

  onFotoElegida(event: Event): void {
    const archivo = (event.target as HTMLInputElement).files?.[0] ?? null;
    this.foto = archivo;
    if (this.fotoPreview) URL.revokeObjectURL(this.fotoPreview);
    this.fotoPreview = archivo ? URL.createObjectURL(archivo) : null;
  }

  guardar(): void {
    if (!this.formularioValido) return;
    this.guardando = true;
    const peticion = this.editandoId
      ? this.lecturaService.actualizar(this.editandoId, this.fechaLectura, this.lectura.trim(), '', this.observaciones, this.foto)
      : this.lecturaService.crear(this.medidorElegido!.aguaUsuarioId, this.fechaLectura, this.lectura.trim(),
          this.medidorElegido!.noSerieMedidor ?? '', this.observaciones, this.foto);
    peticion.subscribe({
      next: (resp: any) => {
        this.guardando = false;
        const ok = resp.metadata?.[0]?.code === '00' || resp.metadata?.code === '00';
        if (ok) {
          this.snackBar.open(this.editandoId ? 'Lectura actualizada' : 'Lectura registrada', 'Éxito', { duration: 3000 });
          this.limpiarFormulario();
          this.cargar();
          this.cargarMedidores();
        } else {
          this.snackBar.open('No se pudo guardar la lectura', 'Error', { duration: 3000 });
        }
      },
      error: (e) => {
        this.guardando = false;
        console.error(e);
        this.snackBar.open('Error al guardar la lectura', 'Error', { duration: 3000 });
      }
    });
  }

  editar(l: LecturaMedidorModel): void {
    this.editandoId = l.lecturaMedidorId;
    this.fechaLectura = l.fechaLectura?.substring(0, 10);
    this.lectura = l.lectura ?? '';
    this.medidorElegido = this.medidoresSource.data.find(m => m.aguaUsuarioId === l.aguaUsuarioId) ?? null;
    this.observaciones = l.observaciones ?? '';
    this.foto = null;
    this.fotoPreview = null;
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  cancelarEdicion(): void {
    this.limpiarFormulario();
  }

  private limpiarFormulario(): void {
    this.editandoId = null;
    this.medidorElegido = null;
    this.fechaLectura = this.hoy();
    this.lectura = '';
    this.observaciones = '';
    this.foto = null;
    if (this.fotoPreview) URL.revokeObjectURL(this.fotoPreview);
    this.fotoPreview = null;
  }

  // Agregar o reemplazar la foto de una lectura ya registrada, sin editarla.
  private lecturaParaFoto: LecturaMedidorModel | null = null;

  pedirFoto(l: LecturaMedidorModel, input: HTMLInputElement): void {
    this.lecturaParaFoto = l;
    input.value = '';
    input.click();
  }

  fotoDeFilaElegida(event: Event): void {
    const archivo = (event.target as HTMLInputElement).files?.[0];
    const l = this.lecturaParaFoto;
    if (!archivo || !l) return;
    this.lecturaService.guardarFoto(l.lecturaMedidorId, archivo).subscribe({
      next: () => {
        this.snackBar.open('Foto guardada', 'Éxito', { duration: 3000 });
        this.cargar();
      },
      error: () => this.snackBar.open('No se pudo guardar la foto', 'Error', { duration: 3000 })
    });
  }

  verFoto(l: LecturaMedidorModel): void {
    this.lecturaService.getFotoBlob(l.lecturaMedidorId).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        Swal.fire({
          title: `${l.noUsuario} - ${l.nombreUsuario}`,
          html: `<p style="font-size:0.9em">Lectura ${l.lectura} · ${this.formatearFecha(l.fechaLectura)}</p>` +
                `<img src="${url}" style="max-width:100%;max-height:70vh">`,
          width: 700,
          confirmButtonText: 'Cerrar',
          didClose: () => URL.revokeObjectURL(url)
        });
      },
      error: () => this.snackBar.open('No se pudo cargar la foto', 'Error', { duration: 3000 })
    });
  }

  eliminar(l: LecturaMedidorModel): void {
    Swal.fire({
      title: '¿Eliminar lectura?',
      text: `${l.noUsuario} - ${l.nombreUsuario}, lectura ${l.lectura} del ${this.formatearFecha(l.fechaLectura)}. Se borra también su foto.`,
      icon: 'warning',
      showCancelButton: true,
      confirmButtonText: 'Eliminar',
      cancelButtonText: 'Cancelar'
    }).then(r => {
      if (!r.isConfirmed) return;
      this.lecturaService.eliminar(l.lecturaMedidorId).subscribe({
        next: () => {
          this.snackBar.open('Lectura eliminada', 'Éxito', { duration: 3000 });
          this.cargar();
          this.cargarMedidores();
        },
        error: () => this.snackBar.open('No se pudo eliminar la lectura', 'Error', { duration: 3000 })
      });
    });
  }
}
