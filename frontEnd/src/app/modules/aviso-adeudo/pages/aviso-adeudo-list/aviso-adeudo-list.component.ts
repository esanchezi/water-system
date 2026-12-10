import { Component, OnInit, ViewChild, inject } from '@angular/core';
import { Router } from '@angular/router';
import { FormControl } from '@angular/forms';
import { SelectionModel } from '@angular/cdk/collections';
import { MatDialog } from '@angular/material/dialog';
import { MatPaginator } from '@angular/material/paginator';
import { MatTableDataSource } from '@angular/material/table';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatAutocompleteSelectedEvent } from '@angular/material/autocomplete';
import { debounceTime, distinctUntilChanged, forkJoin, Observable, of, switchMap } from 'rxjs';
import Swal from 'sweetalert2';
import { AgreementService } from '../../../shared/services/agreement.service';
import { WaterAgreementModel } from '../../../shared/models/WaterAgreement.model';
import { NewConvenioComponent } from '../../../convenio/components/new-convenio/new-convenio.component';
import { AvisoAdeudoService } from '../../../shared/services/aviso-adeudo.service';
import { CatalogService } from '../../../shared/services/catalog.service';
import { UserService } from '../../../shared/services/user.service';
import { CatalogOptionModel } from '../../../shared/models/Catalog.model';
import {
  AdeudoLuzUsuarioModel,
  AvisoAdeudoAtencionModel,
  AvisoAdeudoModel,
  RESULTADOS_ATENCION,
  TIPOS_AVISO,
  TIPOS_ENTREGA_ADEUDO,
  UsuarioManualAdeudoModel,
  UsuarioNoRegistradoModel
} from '../../../shared/models/AvisoAdeudo.model';
import { NewUserComponent } from '../../../user/components/new-user/new-user.component';
import { AvisoAdeudoEntregaDialogComponent } from '../../components/aviso-adeudo-entrega-dialog/aviso-adeudo-entrega-dialog.component';
import { AvisoAdeudoAtencionDialogComponent } from '../../../shared/components/aviso-adeudo-atencion-dialog/aviso-adeudo-atencion-dialog.component';

// Catálogo de calles -- mismo id que ya usa el módulo de Usuarios/Casas
// para la cascada Zona (Sección) -> Calle.
const CATALOGO_CALLES_ID = 15;

// Sentinela para "Todas las calles" en el select de Calle -- distinto de
// `null` (que significa "todavía no elegiste nada"). Al elegir esto se
// vuelve a calcular el adeudo de TODOS los usuarios activos (lento, pero
// necesario para encontrar usuarios sin calle de catálogo asignada en su
// casa, que de otro modo nunca aparecerían bajo ninguna calle).
const TODAS_LAS_CALLES = -1;

// Estatus del Comité (catálogo) que marca a un usuario como dado de baja.
// Por default estos NO se muestran en la lista (no tiene caso mandarles
// carta de adeudo), pero siguen viniendo del backend para poder verlos si
// se elige explícitamente ese estatus en el filtro.
const ESTATUS_DADO_DE_BAJA_ID = 102;

// Igual que dado de baja: si el estatus del Comité contiene "corte" (ej.
// "Corte", "Con corte"), tampoco se muestra por default en candidatos --
// ya se le cortó el servicio, no tiene caso seguir mandándole avisos hasta
// que se reconecte. Se compara por texto (no por id, no lo tenemos
// hardcodeado) para no depender del id exacto del catálogo.
function esEstatusCorte(nombre: string | null | undefined): boolean {
  return !!nombre && nombre.toLowerCase().includes('corte');
}

// Mismo criterio -- si el estatus del Comité contiene "validar usuario"
// (pedido de Ely), tampoco se muestra por default: su situación todavía
// no está confirmada, no tiene caso mandarle carta de adeudo hasta que se
// valide.
function esEstatusValidarUsuario(nombre: string | null | undefined): boolean {
  return !!nombre && nombre.toLowerCase().includes('validar usuario');
}

@Component({
  selector: 'app-aviso-adeudo-list',
  templateUrl: './aviso-adeudo-list.component.html',
  styleUrls: ['./aviso-adeudo-list.component.css']
})
export class AvisoAdeudoListComponent implements OnInit {

  private readonly avisoAdeudoService = inject(AvisoAdeudoService);
  private readonly agreementService = inject(AgreementService);
  private readonly catalogService = inject(CatalogService);
  private readonly userService = inject(UserService);
  private readonly snackBar = inject(MatSnackBar);
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);

  displayColumns: string[] = [
    'select', 'calleNombre', 'casaNo', 'noUsuario', 'nombreCompleto', 'estatusComiteNombre',
    'periodosAdeudadosTexto', 'adeudoTotal', 'noFolioUltimoPago', 'fechaUltimoPago', 'ultimoAviso'
  ];

  historialColumns: string[] = [
    'seleccionSegundo', 'folioNotificacion', 'tipoAviso', 'noUsuario', 'nombreUsuarioTitular', 'adeudoTotal',
    'fechaPresentacion', 'entrega', 'atencion', 'acciones'
  ];

  // Checkboxes del historial para generar el Segundo aviso en lote -- solo
  // aplica a Primeros avisos "Pendiente de cobro" (entregado, sin atender,
  // sin un Segundo posterior ya generado), el mismo criterio que ya usa la
  // leyenda de esa columna y el botón individual "Generar Segundo".
  avisosSeleccionadosSegundo: Set<number> = new Set();

  resultadosAtencion = RESULTADOS_ATENCION;

  dataSource = new MatTableDataSource<AdeudoLuzUsuarioModel>();
  selection = new SelectionModel<AdeudoLuzUsuarioModel>(true, []);

  tiposAviso = TIPOS_AVISO;
  tipoAviso: string = 'PRIMERO';
  // Fecha completa (día+mes+año) en la que debe presentarse en el Comité --
  // se pide siempre antes de generar, para llenar "Debe presentarse el día
  // ___ de ___ de 20__" de la carta. Antes solo se pedía el día (1-31) y se
  // asumía el mes/año actual, lo cual salía mal si se generaba a fin de mes
  // para una cita el mes siguiente.
  fechaPresentacion: string | null = null; // ahora solo el MES: "yyyy-MM" (el día se captura al entregar)

  get mesActualStr(): string { return this.hoyStr.substring(0, 7); }

  // Meses para elegir (el selector nativo de mes sale en el idioma del
  // navegador, no en español): el mes actual y los 11 siguientes, más el
  // valor ya guardado si no está en la lista.
  // Se memoiza por "incluir": se usa directo en el template (*ngFor), y si
  // devolviera un arreglo nuevo en cada ciclo de detección de cambios, el
  // mat-select recrearía las opciones sin parar y la pantalla se congelaría
  // (pasaba al elegir calle, justo cuando aparece este selector).
  private opcionesMesCache = new Map<string, { valor: string; etiqueta: string }[]>();

  opcionesMes(incluir?: string): { valor: string; etiqueta: string }[] {
    const key = `${this.mesActualStr}|${incluir ?? ''}`;
    let r = this.opcionesMesCache.get(key);
    if (!r) {
      r = this.calcularOpcionesMes(incluir);
      this.opcionesMesCache.set(key, r);
    }
    return r;
  }

  private calcularOpcionesMes(incluir?: string): { valor: string; etiqueta: string }[] {
    const [a, m] = this.mesActualStr.split('-').map(Number);
    const lista: { valor: string; etiqueta: string }[] = [];
    for (let i = 0; i < 12; i++) {
      const d = new Date(a, m - 1 + i, 1);
      lista.push(this.opcionMes(d.getFullYear(), d.getMonth() + 1));
    }
    if (incluir && !lista.some(o => o.valor === incluir)) {
      const [ai, mi] = incluir.split('-').map(Number);
      lista.unshift(this.opcionMes(ai, mi));
    }
    return lista;
  }

  private opcionMes(anio: number, mes: number): { valor: string; etiqueta: string } {
    const nombres = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'];
    return { valor: `${anio}-${String(mes).padStart(2, '0')}`, etiqueta: `${nombres[mes - 1]} de ${anio}` };
  }

  // Para los diálogos de SweetAlert (input 'select').
  inputOptionsMes(incluir?: string): { [valor: string]: string } {
    const o: { [valor: string]: string } = {};
    this.opcionesMes(incluir).forEach(x => o[x.valor] = x.etiqueta);
    return o;
  }

  // Fecha de hoy en formato "yyyy-MM-dd" (naive, sin hora) -- se usa como
  // mínimo permitido en los selectores de fecha de presentación, para no
  // dejar elegir una fecha ya pasada (Ely lo pidió: septiembre 2026).
  readonly hoyStr = new Date().toISOString().substring(0, 10);

  // Cascada Zona -> Calle -- calcular el adeudo es pesado (recorre varios
  // años para cada usuario), así que ya no se calcula para TODOS los
  // usuarios activos al entrar a la pantalla. Se espera a que elijan zona
  // y calle, y solo entonces se piden -- y calculan -- los candidatos de
  // esa calle (mismo patrón de catálogos que ya usa el módulo de Usuarios).
  zonas: CatalogOptionModel[] = [];
  private todasLasCalles: CatalogOptionModel[] = [];
  calles: CatalogOptionModel[] = [];
  zonaIdSeleccionada: number | null = null;
  calleIdSeleccionada: number | null = null;

  casaFiltro = '';

  // Filtro por estatus del Comité -- para identificar de un vistazo a
  // quiénes ya tienen corte (mismo patrón que ya usa Deudores).
  estatusComiteFiltro = '';
  estatusComiteOpciones: string[] = [];

  // Filtros ajustables sobre quién sale como candidato (pedido de Ely,
  // sept. 2026, v8 de la carta) -- antes el backend descartaba de una vez
  // a quien hubiera abonado algo hace menos de 3 meses, sin importar
  // cuánto debiera. Ahora el backend manda a TODOS los que deben algo de
  // Luz (con mesesSinPagoLuz calculado), y estos 3 filtros deciden aquí
  // quién se ve -- se pueden aflojar cuando haga falta sin pedir un
  // cambio de código. Los valores por default (3 meses, sin mínimo de
  // adeudo, sin exigir "nunca antes") reproducen el comportamiento que
  // había antes, para no sorprender con una lista distinta de la noche a
  // la mañana.
  mesesSinAbonarMinFiltro: number | null = 3;
  adeudoMinimoFiltro: number | null = null;
  soloSinCartaPreviaFiltro = false;

  cargando = false;
  generando = false;
  // true en cuanto se elige una calle al menos una vez -- para distinguir
  // "todavía no has buscado" de "ya buscaste y no hay candidatos".
  yaSeBusco = false;

  totalAdeudoSeleccionado = 0;

  // Personas SIN usuario en el sistema (censo en proceso) -- se agregan a
  // mano (solo nombre + dirección opcional) y se generan junto con los
  // usuarios seleccionados de la tabla, con la cuota fija anual del
  // backend. No tienen calle/casa/estatus, así que se muestran aparte en
  // vez de mezclarse con las filas de la tabla de candidatos.
  noRegistrados: UsuarioNoRegistradoModel[] = [];
  nuevoNoRegistradoNombre = '';
  nuevoNoRegistradoDireccion = '';

  // Usuarios YA registrados que no salieron como candidatos (o cuyo
  // cálculo automático no aplica -- ej. Ely reportó un usuario cuya cuenta
  // se "juntó" con la de su hija, así que el saldo de Luz calculado solo
  // queda en $0) pero a los que igual se les quiere generar la carta, con
  // el monto de adeudo capturado a mano. Se buscan por N° de usuario/nombre
  // (mismo autocomplete que ya se usa en la ficha de la casa).
  usuariosManuales: UsuarioManualAdeudoModel[] = [];
  manualUserSearchCtrl = new FormControl('');
  manualUserSearchResults: { aguaUsuarioId: number; noUsuario: number; nombreCompleto: string }[] = [];
  manualUsuarioSeleccionado: { aguaUsuarioId: number; noUsuario: number; nombreCompleto: string } | null = null;
  nuevoManualMonto: number | null = null;
  nuevoManualObservacion = '';
  // true (default) = el adeudo se calcula automático con AdeudoLuzService
  // igual que un candidato normal -- solo se usa esta búsqueda porque es
  // más rápido encontrarlo por nombre/número que en la tabla de candidatos
  // filtrada por calle. false = capturar el monto 100% a mano (caso real
  // donde el cálculo automático no aplica).
  nuevoManualCalcularAutomatico = true;

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  // Historial de avisos ya generados -- para no tener que adivinar quién
  // ya recibió un primer/segundo aviso.
  historial: AvisoAdeudoModel[] = [];
  cargandoHistorial = false;
  // Las canceladas se ocultan por default (mismo patrón que los usuarios
  // dados de baja en candidatos), pero se pueden consultar con este toggle.
  mostrarCanceladas = false;
  // Igual que mostrarCanceladas, pero para las que ya están "cerradas" --
  // ver esCerrado() -- pedido de Ely: con tantas cartas generadas, ya es
  // difícil revisar a mano las que de verdad siguen abiertas si se mezclan
  // con las que ya se pagaron o que ya tienen Segundo aviso. Las que están
  // en Convenio NUNCA se ocultan aquí (ver esCerrado()), aunque ya estén
  // "atendidas" -- siguen necesitando seguimiento hasta que se cumpla o se
  // incumpla el convenio.
  mostrarCerradas = false;
  // Solo usuarios con 2+ ciclos de cobro (reincidentes).
  soloReincidentes = false;
  tiposEntrega = TIPOS_ENTREGA_ADEUDO;

  // Filtros del historial por estatus -- pedido de Ely: con muchas cartas
  // generadas, ya es complicado revisar a mano, así que se puede acotar la
  // tabla por el estatus de las columnas "Entrega" y "Cobro/Atención" (los
  // mismos estados que ya se muestran ahí, ver estadoEntrega()/
  // estadoAtencion()). '' = sin filtrar (todas).
  filtroEntrega = '';
  filtroAtencion = '';

  opcionesFiltroEntrega: { valor: string; etiqueta: string }[] = [
    { valor: 'PENDIENTE', etiqueta: 'Pendiente' },
    { valor: 'ENTREGADA', etiqueta: 'Entregada' },
  ];

  opcionesFiltroAtencion: { valor: string; etiqueta: string }[] = [
    { valor: 'VENCIDO', etiqueta: 'Vencido -- procede corte' },
    { valor: 'VENCIDO_PROCEDE_SEGUNDO', etiqueta: 'Vencido -- procede Segundo aviso' },
    { valor: 'PENDIENTE_COBRO', etiqueta: 'Pendiente de cobro' },
    { valor: 'PAGADO', etiqueta: 'Pagado' },
    { valor: 'CONDONADO', etiqueta: 'Condonado' },
    { valor: 'CONVENIO', etiqueta: 'Convenio de pago' },
    { valor: 'OTRO', etiqueta: 'Otro' },
    { valor: 'SUPERADO', etiqueta: 'Ya tiene Segundo aviso' },
  ];

  // Mismo criterio que ya usa la columna "Entrega" en el template.
  estadoEntrega(aviso: AvisoAdeudoModel): string {
    return aviso.entregado ? 'ENTREGADA' : 'PENDIENTE';
  }

  // Mismo criterio que ya usa la columna "Cobro/Atención" en el template --
  // null cuando ni siquiera se ha entregado (esa carta se filtra por
  // filtroEntrega, no por filtroAtencion). "VENCIDO" (procede corte, Art.
  // 19/20) es exclusivo del SEGUNDO aviso vencido -- ver procedeCorte().
  // Un PRIMER aviso vencido NO implica corte todavía: lo que procede ahí es
  // generar el Segundo aviso (corrección pedida por Ely, oct. 2026 -- antes
  // se marcaba "procede corte" también para el Primero, lo cual era
  // incorrecto). Ver procedeSegundoAviso().
  estadoAtencion(aviso: AvisoAdeudoModel): string | null {
    if (!aviso.entregado) return null;
    if (aviso.atendido) return aviso.resultadoAtencion || 'OTRO';
    if (this.tieneSegundoPosterior(aviso)) return 'SUPERADO';
    if (this.procedeCorte(aviso)) return 'VENCIDO';
    if (this.procedeSegundoAviso(aviso)) return 'VENCIDO_PROCEDE_SEGUNDO';
    return 'PENDIENTE_COBRO';
  }

  // Segundo aviso entregado y sin atender, cuyo Primero del mismo ciclo quedó
  // como "No se encontró a persona alguna": procede un 3er aviso (último) SIN
  // costo, a decisión del Comité. Por ahora solo se marca (no se genera solo).
  procedeTercerAviso(a: AvisoAdeudoModel): boolean {
    if (a.tipoAviso !== 'SEGUNDO' || a.cancelada || !a.entregado || a.atendido || !a.aguaUsuarioId) return false;
    const primero = this.historial
      .filter(x => x.aguaUsuarioId === a.aguaUsuarioId && x.tipoAviso === 'PRIMERO' && !x.cancelada
        && x.folioNotificacion < a.folioNotificacion)
      .sort((x, y) => y.folioNotificacion - x.folioNotificacion)[0];
    return !!primero && primero.tipoEntrega === 'NO_ENCONTRADO';
  }

  // "Cerrado" = ya no necesita seguimiento: se pagó/condonó/resolvió como
  // "otro" (atendido con un resultado que no es CONVENIO), o ya tiene un
  // Segundo aviso posterior (el seguimiento sigue con ese, no con este).
  // Un CONVENIO nunca cuenta como cerrado aquí -- aunque ya esté marcado
  // como atendido, sigue siendo relevante verlo: mientras no venza la
  // fecha comprometida se está cumpliendo, y en cuanto vence sin regularizar
  // se incumplió el convenio, lo cual amerita seguimiento de nuevo (pedido
  // explícito de Ely).
  esCerrado(aviso: AvisoAdeudoModel): boolean {
    if (this.tieneSegundoPosterior(aviso)) return true;
    // Un convenio con convenio formal ligado ya se sigue desde el módulo de
    // Convenios, así que la carta se cierra; sin esa liga sigue visible.
    return !!aviso.atendido && (aviso.resultadoAtencion !== 'CONVENIO' || !!aviso.aguaConvenioId);
  }

  // Buscar carta por folio dentro del historial.
  filtroFolio: number | string | null = null;
  // Buscar por nombre o número de usuario.
  filtroUsuario = '';

  get historialVisible(): AvisoAdeudoModel[] {
    // Con un folio escrito se busca entre TODAS (canceladas y cerradas incluidas).
    const folio = this.filtroFolio ? String(this.filtroFolio).trim() : '';
    const palabras = this.filtroUsuario.toLowerCase().split(' ').filter(w => w.length > 0);
    if (folio || palabras.length) {
      return this.historial.filter(a => {
        if (folio && !String(a.folioNotificacion ?? '').includes(folio)) return false;
        const base = `${a.noUsuario ?? ''} ${a.nombreUsuarioTitular ?? ''}`.toLowerCase();
        return palabras.every(p => base.includes(p));
      });
    }
    let lista = this.mostrarCanceladas ? this.historial : this.historial.filter(a => !a.cancelada);
    // La regla de "ocultar cerradas" solo aplica cuando no se está
    // filtrando explícitamente por un estatus de atención puntual -- si Ely
    // elige "Pagado" a propósito en el filtro de abajo, debe verlos aunque
    // el toggle "Mostrar cerradas" siga apagado.
    if (!this.mostrarCerradas && !this.filtroAtencion && !this.soloReincidentes) {
      lista = lista.filter(a => !this.esCerrado(a));
    }
    if (this.soloReincidentes) {
      lista = lista.filter(a => (a.totalCiclos ?? 0) > 1);
    }
    if (this.filtroEntrega) {
      lista = lista.filter(a => this.estadoEntrega(a) === this.filtroEntrega);
    }
    if (this.filtroAtencion) {
      lista = lista.filter(a => this.estadoAtencion(a) === this.filtroAtencion);
    }
    return lista;
  }

  // true si este Primer aviso ya quedó superado por un Segundo aviso
  // ACTIVO generado después, para el mismo usuario -- ya no tiene caso
  // cancelarlo ni volver a generarle el Segundo desde aquí (ver leyenda y
  // botones ocultos en el historial). Se calcula por folio consecutivo
  // (mayor = más reciente), no por fecha, porque es el mismo criterio que
  // ya usa el folio para todo lo demás en este módulo.
  // Link directo a la ficha completa del usuario -- misma convención que ya
  // usan Personas y Deudores (details-user vuelve a pedir todos los datos
  // con solo el usuarioId, no hace falta mandar nada más). Se abre en una
  // pestaña NUEVA (en vez de navegar en la misma) -- pedido de Ely: así no
  // se pierde el filtro/selección/scroll de la tabla de candidatos o del
  // historial que estaba revisando.
  irADetalleUsuario(aguaUsuarioId?: number): void {
    if (!aguaUsuarioId) return;
    const urlTree = this.router.createUrlTree(['dashboard/detailsUser'], {
      queryParams: { element: JSON.stringify({ usuarioId: aguaUsuarioId }) }
    });
    window.open(window.location.pathname + '#' + this.router.serializeUrl(urlTree), '_blank');
  }

  // Si solo se conoce el mes (día por definir), la carta vence hasta el
  // último día de ese mes.
  fechaLimitePresentacion(aviso: AvisoAdeudoModel): string {
    const f = (aviso.fechaPresentacion || '').substring(0, 10);
    if (!f || !aviso.diaPresentacionPendiente) return f;
    const [anio, mes] = f.split('-').map(Number);
    const ultimo = new Date(anio, mes, 0).getDate();
    return `${f.substring(0, 8)}${String(ultimo).padStart(2, '0')}`;
  }

  // "octubre de 2026 (día por definir)" mientras no se capture el día.
  textoFechaPresentacion(aviso: AvisoAdeudoModel): string {
    if (!aviso.fechaPresentacion) return '--';
    if (!aviso.diaPresentacionPendiente) return this.formatearFechaNaive(aviso.fechaPresentacion);
    const [anio, mes] = aviso.fechaPresentacion.substring(0, 10).split('-').map(Number);
    const nombre = new Date(anio, mes - 1, 1).toLocaleDateString('es-MX', { month: 'long' });
    return `${nombre} de ${anio} (día por definir)`;
  }

  tieneSegundoPosterior(aviso: AvisoAdeudoModel): boolean {
    if (aviso.tipoAviso !== 'PRIMERO') return false;
    // Persona sin usuario: el Segundo queda ligado por folioAvisoOrigen.
    if (!aviso.aguaUsuarioId) {
      return this.historial.some(a => a.tipoAviso === 'SEGUNDO'
        && a.folioAvisoOrigen === aviso.folioNotificacion && !a.cancelada);
    }
    return this.historial.some(a =>
      a.tipoAviso === 'SEGUNDO'
      && a.aguaUsuarioId === aviso.aguaUsuarioId
      && a.folioNotificacion > aviso.folioNotificacion
      && !a.cancelada
    );
  }

  // Mismo criterio que la leyenda "Pendiente de cobro" de la columna
  // Cobro/Atención -- un Primer aviso ya entregado, sin marcar como
  // atendido, y que no haya quedado superado por un Segundo posterior.
  puedeGenerarSegundo(aviso: AvisoAdeudoModel): boolean {
    return !aviso.cancelada && !!aviso.aguaUsuarioId && aviso.tipoAviso === 'PRIMERO' && !!aviso.entregado
      && !aviso.atendido && !this.tieneSegundoPosterior(aviso);
  }

  // Ya pasó la fecha en que debía presentarse, la carta ya se entregó y
  // sigue sin atenderse (sin pago/convenio) -- ya procede el corte
  // (Art. 19/20). Esto SOLO aplica al SEGUNDO aviso: un Primer aviso vencido
  // no autoriza el corte por sí solo, lo que procede ahí es generar el
  // Segundo aviso (ver procedeSegundoAviso()) -- corrección explícita de
  // Ely, oct. 2026, antes esto no distinguía tipoAviso.
  procedeCorte(aviso: AvisoAdeudoModel): boolean {
    return aviso.tipoAviso === 'SEGUNDO'
      && !aviso.cancelada
      && !!aviso.entregado
      && !aviso.atendido
      && !!aviso.fechaPresentacion
      && this.fechaLimitePresentacion(aviso) < this.hoyStr;
  }

  // Un PRIMER aviso ya venció (pasó su fecha de presentación) sin atenderse
  // y todavía no se le genera un Segundo aviso -- lo que procede es generar
  // ese Segundo, no el corte (el corte es Art. 19/20, exclusivo del
  // Segundo aviso vencido, ver procedeCorte()).
  procedeSegundoAviso(aviso: AvisoAdeudoModel): boolean {
    return aviso.tipoAviso === 'PRIMERO'
      && !!aviso.aguaUsuarioId
      && !aviso.cancelada
      && !!aviso.entregado
      && !aviso.atendido
      && !this.tieneSegundoPosterior(aviso)
      && !!aviso.fechaPresentacion
      && this.fechaLimitePresentacion(aviso) < this.hoyStr;
  }

  toggleSeleccionSegundo(avisoAdeudoId: number): void {
    if (this.avisosSeleccionadosSegundo.has(avisoAdeudoId)) {
      this.avisosSeleccionadosSegundo.delete(avisoAdeudoId);
    } else {
      this.avisosSeleccionadosSegundo.add(avisoAdeudoId);
    }
  }

  etiquetaTipoEntrega(valor: string | undefined): string {
    return this.tiposEntrega.find(t => t.valor === valor)?.etiqueta ?? valor ?? '';
  }

  etiquetaResultadoAtencion(valor: string | undefined): string {
    return this.resultadosAtencion.find(r => r.valor === valor)?.etiqueta ?? valor ?? '';
  }

  // "dd/MM/yyyy" armado con puro texto (substring de la parte de fecha del
  // ISO string), en vez del date pipe de Angular -- fechaEntrega es una
  // fecha "naive" (sin zona horaria, ver aviso-adeudo-entrega-dialog), y el
  // date pipe la interpreta según la zona del navegador, lo que podía
  // mostrar un día antes del que realmente se eligió.
  formatearFechaNaive(fechaISO: string | undefined): string {
    if (!fechaISO) return '';
    const [anio, mes, dia] = fechaISO.substring(0, 10).split('-');
    return `${dia}/${mes}/${anio}`;
  }

  // Igual que formatearFechaNaive pero agregando la hora ("hh:mm") -- para
  // fechaEntrega, que sí se captura con hora (ver
  // AvisoAdeudoEntregaDialogComponent, campo "Hora de entrega"), replicando
  // el mismo formato "el día ___ siendo las ___ horas" de la carta física.
  formatearFechaHoraNaive(fechaISO: string | undefined): string {
    if (!fechaISO) return '';
    const fecha = this.formatearFechaNaive(fechaISO);
    const hora = fechaISO.substring(11, 16);
    return hora ? `${fecha} ${hora}` : fecha;
  }

  ngOnInit(): void {
    this.loadZonasYCalles();

    this.manualUserSearchCtrl.valueChanges.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      switchMap(term => {
        const value = typeof term === 'string' ? term.trim() : '';
        if (value.length < 2) return of([]);
        return this.userService.searchUsersByNumber(value);
      })
    ).subscribe({
      next: (results: any) => this.manualUserSearchResults = results || [],
      error: () => this.manualUserSearchResults = []
    });
  }

  // Texto mostrado en el input del autocomplete al seleccionar un usuario
  // (mismo criterio que ya se usa en la ficha de la casa).
  displayManualUsuario = (usuario: { noUsuario: number; nombreCompleto: string }): string => {
    return usuario?.nombreCompleto ? `N° ${usuario.noUsuario} - ${usuario.nombreCompleto}` : '';
  };

  onManualUsuarioSeleccionado(event: MatAutocompleteSelectedEvent): void {
    this.manualUsuarioSeleccionado = event.option.value;
  }

  private loadZonasYCalles(): void {
    this.catalogService.getOptionsByClave('SECCIONES_COLONIA').subscribe({
      next: (opts) => this.zonas = [...opts].sort((a, b) => a.nombre.localeCompare(b.nombre)),
      error: (e: any) => console.error(e)
    });
    this.catalogService.getOptions(CATALOGO_CALLES_ID).subscribe({
      next: (opts) => {
        this.todasLasCalles = [...opts].sort((a, b) => a.nombre.localeCompare(b.nombre));
        this.calles = this.todasLasCalles;
      },
      error: (e: any) => console.error(e)
    });
  }

  // Al elegir zona se filtra el dropdown de Calle a solo las de esa zona
  // (mismo patrón que en Usuarios), y se limpian la calle y los resultados
  // que se hubieran cargado antes.
  onZonaChange(zonaId: number | null): void {
    this.zonaIdSeleccionada = zonaId;
    this.calleIdSeleccionada = null;
    this.calles = zonaId != null
      ? this.todasLasCalles.filter(c => c.zonaId === zonaId)
      : this.todasLasCalles;
    this.limpiarResultados();
  }

  onCalleChange(calleId: number | null): void {
    this.calleIdSeleccionada = calleId;
    if (calleId === TODAS_LAS_CALLES) {
      this.cargarCandidatos(this.avisoAdeudoService.getCandidatos());
    } else if (calleId != null) {
      this.cargarCandidatos(this.avisoAdeudoService.getCandidatosPorCalle(calleId));
    } else {
      this.limpiarResultados();
    }
  }

  private limpiarResultados(): void {
    this.yaSeBusco = false;
    this.dataSource = new MatTableDataSource<AdeudoLuzUsuarioModel>();
    this.estatusComiteFiltro = '';
    this.estatusComiteOpciones = [];
    this.mesesSinAbonarMinFiltro = 3;
    this.adeudoMinimoFiltro = null;
    this.soloSinCartaPreviaFiltro = false;
    this.selection.clear();
    this.actualizarTotalSeleccionado();
  }

  // Compartido entre "una calle" y "todas las calles" -- solo cambia el
  // observable de dónde vienen los datos.
  private cargarCandidatos(fuente: Observable<any>): void {
    this.cargando = true;
    this.yaSeBusco = true;
    this.selection.clear();
    fuente.subscribe({
      next: (resp: any) => {
        this.cargando = false;
        if (resp.metadata?.code === '00') {
          const data: AdeudoLuzUsuarioModel[] = resp.data || [];
          this.dataSource = new MatTableDataSource<AdeudoLuzUsuarioModel>(data);
          this.dataSource.paginator = this.paginator;
          this.dataSource.filterPredicate = (row: AdeudoLuzUsuarioModel, filter: string) => {
            const f = JSON.parse(filter);
            const matchCasa = !f.casa || String(row.casaNo ?? '').includes(f.casa);
            // Si no se eligió un estatus específico, se ocultan los dados
            // de baja, los que ya tienen corte y los de "validar usuario"
            // por default -- solo aparecen si se filtra justo por ese
            // estatus.
            const matchEstatus = f.estatus
              ? row.estatusComiteNombre === f.estatus
              : row.estatusComiteId !== ESTATUS_DADO_DE_BAJA_ID
                && !esEstatusCorte(row.estatusComiteNombre)
                && !esEstatusValidarUsuario(row.estatusComiteNombre);
            // Filtros ajustables (ver comentario en mesesSinAbonarMinFiltro):
            // meses sin abonar mínimo, adeudo mínimo, y "solo sin carta
            // previa" -- los 3 son opcionales (null/vacío = sin restringir).
            const matchMesesSinAbonar = f.mesesSinAbonarMin == null
              || (row.mesesSinPagoLuz ?? 0) >= f.mesesSinAbonarMin;
            const matchAdeudoMinimo = f.adeudoMinimo == null
              || (row.adeudoTotal ?? 0) >= f.adeudoMinimo;
            const matchSinCartaPrevia = !f.soloSinCartaPrevia || !row.ultimoTipoAviso;
            return matchCasa && matchEstatus && matchMesesSinAbonar && matchAdeudoMinimo && matchSinCartaPrevia;
          };

          this.estatusComiteOpciones = [...new Set(
            data.map(d => d.estatusComiteNombre).filter((v): v is string => !!v)
          )].sort();

          this.applyFilters();
        } else {
          this.openSnackBar(resp?.metadata?.message || 'No se pudieron cargar los candidatos', 'Error');
        }
        this.actualizarTotalSeleccionado();
      },
      error: (e: any) => {
        this.cargando = false;
        console.error(e);
        this.openSnackBar('No se pudieron cargar los candidatos', 'Error');
      }
    });
  }

  private recargarCandidatosActuales(): void {
    if (this.calleIdSeleccionada === TODAS_LAS_CALLES) {
      this.cargarCandidatos(this.avisoAdeudoService.getCandidatos());
    } else if (this.calleIdSeleccionada != null) {
      this.cargarCandidatos(this.avisoAdeudoService.getCandidatosPorCalle(this.calleIdSeleccionada));
    }
  }

  private cargarHistorial(): void {
    this.cargandoHistorial = true;
    this.avisosSeleccionadosSegundo.clear();
    this.avisoAdeudoService.getHistorial().subscribe({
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

  toggleHistorial(abierto: boolean): void {
    if (abierto && this.historial.length === 0) {
      this.cargarHistorial();
    }
  }

  registrarEntrega(aviso: AvisoAdeudoModel): void {
    const dialogRef = this.dialog.open(AvisoAdeudoEntregaDialogComponent, {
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

  // Reabre el mismo dialog de entrega, pero en modo solo-consulta (no se
  // vuelve a capturar la entrega, ver AvisoAdeudoEntregaDialogComponent) --
  // es la única forma de ver las fotos de respaldo después de haberlas
  // subido, ya que el botón "Marcar como entregada" desaparece en cuanto
  // entregado = true.
  verEvidenciaFotografica(aviso: AvisoAdeudoModel): void {
    this.dialog.open(AvisoAdeudoEntregaDialogComponent, {
      width: '480px',
      data: { aviso, soloVerFotos: true }
    });
  }

  // Abre el dialog para capturar cómo se resolvió (pagado/condonado/
  // convenio/otro) + comentario opcional + folio del recibo opcional, y
  // marca el aviso como atendido con esos datos. Mismo dialog que usa la
  // alerta de la ficha de usuario (ver AvisoAdeudoAtencionDialogComponent).
  marcarAtendida(aviso: AvisoAdeudoModel): void {
    const dialogRef = this.dialog.open(AvisoAdeudoAtencionDialogComponent, {
      width: '420px',
      data: { avisos: [aviso] }
    });
    dialogRef.afterClosed().subscribe((datos: AvisoAdeudoAtencionModel | null) => {
      if (!datos) return;
      this.avisoAdeudoService.marcarAtendida(aviso.avisoAdeudoId, datos).subscribe({
        next: () => {
          this.openSnackBar('Marcado como atendido', 'Éxito');
          this.cargarHistorial();
        },
        error: (e: any) => {
          console.error(e);
          const mensaje = e?.error?.metadata?.message || 'No se pudo marcar como atendido';
          this.openSnackBar(mensaje, 'Error');
        }
      });
    });
  }

  // Igual que marcarAtendida(), pero para un aviso que YA tenía una
  // atención capturada -- el dialog se abre precargado con lo que ya había
  // (ver AvisoAdeudoAtencionDialogComponent.esEdicion) para poder corregir
  // o actualizar, ej. el usuario incumplió el convenio y se renegoció una
  // fecha nueva de compromiso, sin tener que volver a capturar todo desde
  // cero. El backend ya soporta llamarse otra vez sobre el mismo aviso
  // (AvisoAdeudoService.marcarAtendida() sobreescribe los datos).
  editarAtencion(aviso: AvisoAdeudoModel): void {
    const dialogRef = this.dialog.open(AvisoAdeudoAtencionDialogComponent, {
      width: '420px',
      data: { avisos: [aviso] }
    });
    dialogRef.afterClosed().subscribe((datos: AvisoAdeudoAtencionModel | null) => {
      if (!datos) return;
      this.avisoAdeudoService.marcarAtendida(aviso.avisoAdeudoId, datos).subscribe({
        next: () => {
          this.openSnackBar('Atención actualizada', 'Éxito');
          this.cargarHistorial();
        },
        error: (e: any) => {
          console.error(e);
          const mensaje = e?.error?.metadata?.message || 'No se pudo actualizar la atención';
          this.openSnackBar(mensaje, 'Error');
        }
      });
    });
  }

  // Pide el motivo de la cancelación (opcional, pero pedido explícito de
  // Ely) -- sobre todo útil cuando se cancela porque la carta NO fue
  // entregada/recibida (se negaron, no encontraron a nadie, etc.), para no
  // perder ese contexto una vez que el aviso queda oculto del historial.
  // Reprograma el día de presentación (ej. cartas ya firmadas que no
  // alcanzaron a entregarse). La carta impresa conserva la fecha original,
  // por eso se pide motivo y se avisa que hay que corregirla en el papel.
  // Reimprime la carta con el MISMO folio (no genera uno nuevo ni cancela),
  // con la fecha de presentación vigente.
  // Persona que no estaba en el sistema y ya apareció: se liga a un usuario
  // existente o se da de alta desde aquí, y sus cartas (mismo nombre) quedan
  // relacionadas a ese usuario.
  vincularUsuario(aviso: AvisoAdeudoModel): void {
    Swal.fire({
      title: `Folio ${aviso.folioNotificacion} -- ${aviso.nombreUsuarioTitular}`,
      html: 'Esta persona no tiene usuario en el sistema. Se ligarán a su usuario esta carta y las demás con el mismo nombre, y se crearán sus cargos de aviso.',
      showCancelButton: true,
      showDenyButton: true,
      confirmButtonText: 'Ya tiene usuario: buscarlo',
      denyButtonText: 'Dar de alta usuario nuevo',
      cancelButtonText: 'Cancelar'
    }).then(r => {
      if (r.isConfirmed) this.buscarUsuarioParaVincular(aviso);
      else if (r.isDenied) this.altaUsuarioYVincular(aviso);
    });
  }

  private buscarUsuarioParaVincular(aviso: AvisoAdeudoModel): void {
    Swal.fire({
      title: 'Número de usuario',
      input: 'number',
      inputAttributes: { min: '1' },
      showCancelButton: true,
      confirmButtonText: 'Buscar',
      cancelButtonText: 'Cancelar',
      inputValidator: (v) => (!v ? 'Indica el número de usuario' : undefined),
      preConfirm: (valor) => this.userService.searchUsersByNumber(String(valor)).toPromise()
        .then((lista: any[]) => {
          const u = (lista || []).find(x => String(x.noUsuario) === String(valor));
          if (!u) { Swal.showValidationMessage('No se encontró ese número de usuario'); return false; }
          return u;
        })
        .catch(() => { Swal.showValidationMessage('No se pudo buscar el usuario'); return false; })
    }).then(r => {
      if (!r.isConfirmed || !r.value) return;
      const u: any = r.value;
      Swal.fire({
        title: '¿Ligar al usuario?',
        html: `<b>${u.noUsuario} - ${u.nombreCompleto}</b><br>Se ligarán las cartas de "${aviso.nombreUsuarioTitular}" a este usuario y se crearán sus cargos de aviso.`,
        icon: 'question', showCancelButton: true, confirmButtonText: 'Ligar', cancelButtonText: 'Cancelar'
      }).then(c => { if (c.isConfirmed) this.ligarAUsuario(aviso, u.aguaUsuarioId); });
    });
  }

  private altaUsuarioYVincular(aviso: AvisoAdeudoModel): void {
    this.dialog.open(NewUserComponent, {
      width: '900px',
      data: {
        nombrePrellenado: aviso.nombreUsuarioTitular,
        onCreado: (usuario: any) => {
          if (usuario?.aguaUsuarioId) this.ligarAUsuario(aviso, usuario.aguaUsuarioId);
        }
      }
    });
  }

  private ligarAUsuario(aviso: AvisoAdeudoModel, aguaUsuarioId: number): void {
    this.avisoAdeudoService.vincularUsuario(aviso.avisoAdeudoId, aguaUsuarioId).subscribe({
      next: (resp: any) => {
        const ok = resp.metadata?.code === '00';
        this.openSnackBar(ok ? (resp.metadata?.detail || 'Cartas vinculadas') : (resp.metadata?.detail || 'No se pudo vincular'),
          ok ? 'Éxito' : 'Error');
        if (ok) this.cargarHistorial();
      },
      error: (e: any) => {
        console.error(e);
        this.openSnackBar(e?.error?.metadata?.detail || 'No se pudo vincular la carta', 'Error');
      }
    });
  }

  // Corrige el nombre de una persona sin usuario en el sistema.
  cambiarNombre(aviso: AvisoAdeudoModel): void {
    Swal.fire({
      title: `Corregir nombre -- folio ${aviso.folioNotificacion}`,
      html:
        `<input id="swal-nombre" class="swal2-input" value="${(aviso.nombreUsuarioTitular || '').replace(/"/g, '&quot;')}" placeholder="Nombre completo">` +
        `<label style="font-size:0.9em;display:block;margin-top:8px;"><input id="swal-todas" type="checkbox" checked> ` +
        `Aplicar también a las demás cartas sin usuario con el mismo nombre</label>` +
        `<p style="font-size:0.8em;color:#856404">Las cartas ya impresas conservan el nombre anterior: reimprímelas si hace falta.</p>`,
      showCancelButton: true, confirmButtonText: 'Guardar', cancelButtonText: 'Cancelar', focusConfirm: false,
      preConfirm: () => {
        const nombre = (document.getElementById('swal-nombre') as HTMLInputElement).value.trim();
        if (!nombre) { Swal.showValidationMessage('Escribe el nombre'); return false; }
        return { nombre, todas: (document.getElementById('swal-todas') as HTMLInputElement).checked };
      }
    }).then(r => {
      if (!r.isConfirmed || !r.value) return;
      const v = r.value as { nombre: string; todas: boolean };
      this.avisoAdeudoService.cambiarNombre(aviso.avisoAdeudoId, v.nombre, v.todas).subscribe({
        next: (resp: any) => {
          this.openSnackBar(resp?.metadata?.[0]?.message || resp?.metadata?.message || 'Nombre actualizado', 'Éxito');
          this.cargarHistorial();
        },
        error: (e: any) => {
          console.error(e);
          this.openSnackBar(e?.error?.metadata?.detail || e?.error?.metadata?.message || 'No se pudo cambiar el nombre', 'Error');
        }
      });
    });
  }

  reimprimirAviso(aviso: AvisoAdeudoModel): void {
    // Si todavía no se entrega, se reimprime porque algo cambió: se ofrece
    // ajustar el mes de presentación (el día se captura al entregar).
    if (!aviso.entregado && aviso.diaPresentacionPendiente) {
      Swal.fire({
        title: `Reimprimir folio ${aviso.folioNotificacion}`,
        html: 'La carta aún no se entrega. Confirma o cambia el mes de presentación:',
        input: 'select',
        inputOptions: this.inputOptionsMes((aviso.fechaPresentacion || '').substring(0, 7) || undefined),
        inputValue: (aviso.fechaPresentacion || '').substring(0, 7) || this.mesActualStr,
        showCancelButton: true,
        confirmButtonText: 'Reimprimir',
        cancelButtonText: 'Cancelar',
        inputValidator: (value) => {
          if (!value) return 'Indica el mes';
          if (value < this.mesActualStr) return 'El mes no puede ser anterior al actual';
          return undefined;
        }
      }).then(r => {
        if (r.isConfirmed && r.value) this.descargarReimpresion(aviso, r.value + '-01');
      });
      return;
    }
    this.descargarReimpresion(aviso);
  }

  private descargarReimpresion(aviso: AvisoAdeudoModel, fechaPresentacion?: string): void {
    this.avisoAdeudoService.reimprimir(aviso.avisoAdeudoId, fechaPresentacion).subscribe({
      next: (resp) => {
        if (resp.body) {
          this.descargarBlob(resp.body, `aviso_folio_${aviso.folioNotificacion}.pdf`);
        }
        this.cargarHistorial();
      },
      error: (e) => {
        console.error(e);
        this.openSnackBar(e.headers?.get('X-Error-Message') || 'No se pudo reimprimir la carta', 'Error');
      }
    });
  }

  // Convenio de una carta: se crea uno NUEVO capturando lo acordado (adeudo,
  // fecha comprometida, condonaciones...), o se liga uno que el usuario ya
  // tenga. Al quedar ligado, la carta se cierra y el seguimiento se hace
  // desde Convenios.
  convenioDeCarta(aviso: AvisoAdeudoModel): void {
    if (!aviso.noUsuario) return;
    this.agreementService.getByNoUser(aviso.noUsuario).subscribe({
      next: (resp: any) => {
        const convenios: WaterAgreementModel[] = resp?.data || [];
        const opciones: { [k: string]: string } = { nuevo: 'Crear convenio nuevo' };
        convenios.forEach(c => {
          const folio = c.noFolio ? `folio ${c.noFolio}` : `#${c.aguaConvenioId}`;
          opciones['c' + c.aguaConvenioId] =
            `Ligar convenio existente: ${folio} · ${c.fechaStr} · adeudo ${c.adeudo ?? ''}` +
            (c.fechaCompromisoPagoStr ? ` · compromiso ${c.fechaCompromisoPagoStr}` : '');
        });
        Swal.fire({
          title: `Convenio -- folio ${aviso.folioNotificacion}`,
          html: `<p style="font-size:0.9em">${aviso.noUsuario} - ${aviso.nombreUsuarioTitular}</p>`,
          input: 'select',
          inputOptions: opciones,
          inputValue: 'nuevo',
          showCancelButton: true,
          confirmButtonText: 'Continuar',
          cancelButtonText: 'Cancelar'
        }).then(r => {
          if (!r.isConfirmed || !r.value) return;
          if (r.value === 'nuevo') {
            this.abrirConvenioNuevo(aviso);
          } else {
            const convenioId = Number(String(r.value).substring(1));
            this.avisoAdeudoService.ligarConvenio(aviso.avisoAdeudoId, convenioId).subscribe({
              next: () => {
                this.openSnackBar('Carta ligada al convenio', 'Éxito');
                this.cargarHistorial();
              },
              error: (e: any) => this.openSnackBar(e?.error?.metadata?.message || 'No se pudo ligar el convenio', 'Error')
            });
          }
        });
      },
      error: () => this.openSnackBar('No se pudieron consultar los convenios del usuario', 'Error')
    });
  }

  private abrirConvenioNuevo(aviso: AvisoAdeudoModel): void {
    const tipo = aviso.tipoAviso === 'SEGUNDO' ? 'Segundo aviso' : 'Primer aviso';
    const dialogRef = this.dialog.open(NewConvenioComponent, {
      width: '900px',
      data: {
        noUsuario: aviso.noUsuario,
        nombreUsuario: aviso.nombreUsuarioTitular,
        avisoAdeudoId: aviso.avisoAdeudoId,
        adeudo: aviso.adeudoTotal,
        motivo: `Convenio de pago -- ${tipo} de adeudo, folio ${aviso.folioNotificacion}`,
        fechaCompromisoPago: aviso.fechaCompromiso?.substring(0, 10)
      }
    });
    dialogRef.afterClosed().subscribe((result: any) => {
      if (result === 1) {
        this.openSnackBar('Convenio registrado y carta cerrada', 'Éxito');
        this.cargarHistorial();
      } else if (result === 2) {
        this.openSnackBar('No se pudo registrar el convenio', 'Error');
      }
    });
  }

  cambiarFechaPresentacion(aviso: AvisoAdeudoModel): void {
    const definiendoDia = aviso.diaPresentacionPendiente === true;
    const actual = aviso.fechaPresentacion ? this.formatearFechaNaive(aviso.fechaPresentacion) : '--';
    Swal.fire({
      title: `${definiendoDia ? 'Definir día de presentación' : 'Cambiar fecha de presentación'} -- folio ${aviso.folioNotificacion}`,
      html:
        `<p style="font-size:0.9em">${aviso.noUsuario} - ${aviso.nombreUsuarioTitular}<br>${definiendoDia ? 'Mes de presentación' : 'Fecha actual'}: <b>${definiendoDia ? this.textoFechaPresentacion(aviso) : actual}</b></p>` +
        `<input id="swal-fecha" type="date" class="swal2-input" min="${this.hoyStr}">` +
        (definiendoDia ? '' :
          `<textarea id="swal-motivo" class="swal2-textarea" placeholder="Motivo (obligatorio) -- ej. no se alcanzó a entregar"></textarea>` +
          `<p style="font-size:0.8em;color:#856404">La carta ya impresa conserva la fecha anterior: corrígela a mano (con tu firma/iniciales) o reimprímela antes de entregarla.</p>`),
      showCancelButton: true,
      confirmButtonText: 'Guardar',
      cancelButtonText: 'Cancelar',
      focusConfirm: false,
      preConfirm: () => {
        const fecha = (document.getElementById('swal-fecha') as HTMLInputElement).value;
        const motivo = definiendoDia ? '' : (document.getElementById('swal-motivo') as HTMLTextAreaElement).value.trim();
        if (!fecha || (!definiendoDia && !motivo)) {
          Swal.showValidationMessage(definiendoDia ? 'Indica el día' : 'Indica la nueva fecha y el motivo');
          return false;
        }
        return { fecha, motivo };
      }
    }).then(result => {
      if (!result.isConfirmed || !result.value) return;
      const { fecha, motivo } = result.value as { fecha: string; motivo: string };
      this.avisoAdeudoService.cambiarFechaPresentacion(aviso.avisoAdeudoId, fecha, motivo).subscribe({
        next: (resp: any) => {
          if (resp.metadata?.code === '00') {
            this.openSnackBar('Fecha de presentación actualizada', 'Éxito');
            this.cargarHistorial();
          } else {
            this.openSnackBar(resp.metadata?.message || 'No se pudo cambiar la fecha', 'Error');
          }
        },
        error: (e: any) => {
          console.error(e);
          this.openSnackBar('No se pudo cambiar la fecha', 'Error');
        }
      });
    });
  }

  cancelarAviso(aviso: AvisoAdeudoModel): void {
    Swal.fire({
      title: `¿Cancelar el folio ${aviso.folioNotificacion}?`,
      html: `${aviso.noUsuario} - ${aviso.nombreUsuarioTitular}. Se oculta del historial, pero se puede consultar con "Mostrar canceladas".`,
      icon: 'warning',
      input: 'textarea',
      inputPlaceholder: 'Motivo (opcional) -- ej. "No fue entregada, se negaron a recibir" o "No fue entregada, no se encontró a nadie"',
      showCancelButton: true,
      confirmButtonText: 'Sí, cancelar',
      cancelButtonText: 'No'
    }).then(result => {
      if (!result.isConfirmed) return;
      const comentario = (result.value || '').trim() || undefined;
      this.avisoAdeudoService.cancelar(aviso.avisoAdeudoId, comentario).subscribe({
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

  reactivarAviso(aviso: AvisoAdeudoModel): void {
    this.avisoAdeudoService.reactivar(aviso.avisoAdeudoId).subscribe({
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

  applyCasaFilter(event: Event): void {
    this.casaFiltro = (event.target as HTMLInputElement).value;
    this.applyFilters();
  }

  applyEstatusComiteFilter(): void {
    this.applyFilters();
  }

  applyCandidatosAjustablesFilter(): void {
    this.applyFilters();
  }

  private applyFilters(): void {
    this.dataSource.filter = JSON.stringify({
      casa: this.casaFiltro.trim(),
      estatus: this.estatusComiteFiltro,
      mesesSinAbonarMin: this.mesesSinAbonarMinFiltro,
      adeudoMinimo: this.adeudoMinimoFiltro,
      soloSinCartaPrevia: this.soloSinCartaPreviaFiltro
    });
  }

  // Texto para la columna "Último aviso" -- ayuda a llevar el control de
  // a quién ya le toca el Segundo aviso (su Primero ya se entregó y sigue
  // debiendo, por eso sigue en esta lista de candidatos).
  etiquetaUltimoAviso(row: AdeudoLuzUsuarioModel): string {
    // Compromiso de pago (convenio) -- se antepone/agrega al resto del
    // texto normal en vez de reemplazarlo, para no perder de vista si ya
    // se le entregó algún aviso antes del convenio.
    const compromiso = row.enConvenioVigente
      ? ` -- en convenio (compromiso ${this.formatearFechaNaive(row.fechaCompromisoConvenio)})`
      : '';

    if (!row.ultimoTipoAviso) {
      return 'Sin avisos previos' + compromiso;
    }
    const tipo = row.ultimoTipoAviso === 'SEGUNDO' ? 'Segundo aviso' : 'Primer aviso';
    if (!row.ultimoAvisoEntregado) {
      return `${tipo} (aún no entregado)` + compromiso;
    }
    const fecha = row.ultimoAvisoFechaEntrega ? new Date(row.ultimoAvisoFechaEntrega).toLocaleDateString('es-MX') : '';
    if (row.enConvenioVigente) {
      return `${tipo} entregado ${fecha}` + compromiso;
    }
    return row.requiereSegundoAviso
      ? `${tipo} entregado ${fecha} -- falta Segundo aviso`
      : `${tipo} entregado ${fecha}`;
  }

  // ============================================================
  // Selección múltiple (checkboxes) -- patrón estándar de Angular
  // Material con SelectionModel sobre los datos YA filtrados visibles,
  // para que "seleccionar todos" no marque de golpe filas ocultas por el
  // filtro de N° de casa.
  isAllSelected(): boolean {
    const visibles = this.dataSource.filteredData;
    return visibles.length > 0 && visibles.every(row => this.selection.isSelected(row));
  }

  masterToggle(): void {
    if (this.isAllSelected()) {
      this.dataSource.filteredData.forEach(row => this.selection.deselect(row));
    } else {
      this.dataSource.filteredData.forEach(row => this.selection.select(row));
    }
    this.actualizarTotalSeleccionado();
  }

  toggleFila(row: AdeudoLuzUsuarioModel): void {
    this.selection.toggle(row);
    this.actualizarTotalSeleccionado();
  }

  private actualizarTotalSeleccionado(): void {
    this.totalAdeudoSeleccionado = this.selection.selected.reduce((acc, r) => acc + (Number(r.adeudoTotal) || 0), 0);
  }

  // Agrega una persona sin usuario en el sistema a la lista que se genera
  // junto con los seleccionados de la tabla. Solo el nombre es obligatorio.
  agregarNoRegistrado(): void {
    const nombre = this.nuevoNoRegistradoNombre.trim();
    if (!nombre) {
      this.openSnackBar('Escribe el nombre de la persona', 'Atención');
      return;
    }
    this.noRegistrados.push({
      nombre,
      direccion: this.nuevoNoRegistradoDireccion.trim() || undefined
    });
    this.nuevoNoRegistradoNombre = '';
    this.nuevoNoRegistradoDireccion = '';
  }

  quitarNoRegistrado(index: number): void {
    this.noRegistrados.splice(index, 1);
  }

  // Agrega un usuario YA registrado (elegido del autocomplete) con un monto
  // de adeudo capturado a mano -- para casos donde no salió como candidato
  // o el cálculo automático no aplica (ej. cuenta juntada con la de otro
  // familiar). Se valida que no se repita el mismo usuario dos veces en la
  // lista.
  agregarUsuarioManual(): void {
    if (!this.manualUsuarioSeleccionado) {
      this.openSnackBar('Busca y elige el usuario primero', 'Atención');
      return;
    }
    if (!this.nuevoManualCalcularAutomatico && (!this.nuevoManualMonto || this.nuevoManualMonto <= 0)) {
      this.openSnackBar('Captura el monto que debe', 'Atención');
      return;
    }
    if (this.usuariosManuales.some(u => u.aguaUsuarioId === this.manualUsuarioSeleccionado!.aguaUsuarioId)) {
      this.openSnackBar('Ese usuario ya está en la lista', 'Atención');
      return;
    }

    this.usuariosManuales.push({
      aguaUsuarioId: this.manualUsuarioSeleccionado.aguaUsuarioId,
      noUsuario: this.manualUsuarioSeleccionado.noUsuario,
      nombreCompleto: this.manualUsuarioSeleccionado.nombreCompleto,
      montoAdeudo: this.nuevoManualCalcularAutomatico ? undefined : this.nuevoManualMonto!,
      observacion: this.nuevoManualObservacion.trim() || undefined,
      calcularAutomatico: this.nuevoManualCalcularAutomatico
    });

    this.manualUsuarioSeleccionado = null;
    this.manualUserSearchCtrl.setValue('');
    this.manualUserSearchResults = [];
    this.nuevoManualMonto = null;
    this.nuevoManualObservacion = '';
  }

  quitarUsuarioManual(index: number): void {
    this.usuariosManuales.splice(index, 1);
  }

  generarCartas(): void {
    const totalAGenerar = this.selection.selected.length + this.noRegistrados.length + this.usuariosManuales.length;
    if (totalAGenerar === 0) {
      this.openSnackBar('Selecciona al menos un usuario, agrega una persona no registrada, o un usuario con monto manual', 'Atención');
      return;
    }

    if (!this.fechaPresentacion) {
      this.openSnackBar('Indica el mes en que debe presentarse a pagar antes de generar', 'Atención');
      return;
    }

    if (this.fechaPresentacion < this.mesActualStr) {
      this.openSnackBar('El mes de presentación no puede ser anterior al mes actual', 'Atención');
      return;
    }

    const etiquetaTipo = this.tiposAviso.find(t => t.valor === this.tipoAviso)?.etiqueta ?? 'aviso';

    // Control de Primer/Segundo aviso: si va a generar un Primer aviso
    // pero alguno de los seleccionados YA tiene un Primer aviso entregado
    // (le toca el Segundo, no repetir el Primero), se lo advierte antes de
    // generar -- no bloquea, por si de verdad quiere reimprimir el Primero.
    let advertencia = '';
    if (this.tipoAviso === 'PRIMERO') {
      const yaRequierenSegundo = this.selection.selected.filter(r => r.requiereSegundoAviso);
      if (yaRequierenSegundo.length > 0) {
        const nombres = yaRequierenSegundo.map(r => `${r.noUsuario} - ${r.nombreCompleto}`).join(', ');
        advertencia = `<br><br><strong style="color:#c62828">Atención:</strong> ${nombres} ya recibieron su Primer aviso -- `
          + `según el control, les toca el Segundo aviso, no repetir el Primero.`;
      }
    }

    // Convenio vigente: si va a generar un Segundo aviso para alguien con
    // un convenio activo sin vencer, se lo advierte -- el sistema ya no lo
    // marca como "requiere Segundo aviso" mientras esté en ese plazo, pero
    // no bloquea la generación por si de verdad se quiere generar de todas
    // formas (ej. incumplió otra parte del convenio).
    if (this.tipoAviso === 'SEGUNDO') {
      const enConvenio = this.selection.selected.filter(r => r.enConvenioVigente);
      if (enConvenio.length > 0) {
        const nombres = enConvenio.map(r => `${r.noUsuario} - ${r.nombreCompleto} (compromiso ${this.formatearFechaNaive(r.fechaCompromisoConvenio)})`).join(', ');
        advertencia += `<br><br><strong style="color:#1565c0">Atención:</strong> ${nombres} tienen un convenio de pago vigente -- `
          + `revisa si de verdad quieres generarles el Segundo aviso de todas formas.`;
      }
    }

    Swal.fire({
      title: `¿Generar ${etiquetaTipo} para ${totalAGenerar} persona(s)?`,
      html: `Se les asigna folio consecutivo. Los usuarios registrados quedan en el historial; las personas no registradas no.${advertencia}`,
      icon: advertencia ? 'warning' : 'question',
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
    const ids = this.selection.selected.map(r => r.aguaUsuarioId);

    this.avisoAdeudoService.generar(ids, this.tipoAviso, this.fechaPresentacion! + '-01', this.noRegistrados, this.usuariosManuales).subscribe({
      next: (resp) => {
        this.generando = false;
        const blob = resp.body;
        if (!blob) {
          this.openSnackBar('No se recibió el PDF generado', 'Error');
          return;
        }
        this.descargarBlob(blob, `avisos_adeudo_${this.tipoAviso.toLowerCase()}.pdf`);

        const omitidosTexto = resp.headers.get('X-Usuarios-Omitidos');
        if (omitidosTexto) {
          this.openSnackBar(`Cartas generadas. Se omitieron los usuarios ${omitidosTexto} (ya no tienen adeudo de luz).`, 'Atención');
        } else {
          this.openSnackBar('Cartas generadas correctamente', 'Éxito');
        }

        this.selection.clear();
        this.actualizarTotalSeleccionado();
        this.noRegistrados = [];
        this.usuariosManuales = [];
        this.historial = [];
        this.cargarHistorial();
        this.recargarCandidatosActuales();
      },
      error: (e: any) => {
        this.generando = false;
        console.error(e);
        const mensaje = e?.headers?.get?.('X-Error-Message') || 'No se pudieron generar las cartas';
        this.openSnackBar(mensaje, 'Error');
      }
    });
  }

  // Botón "Generar Segundo aviso" directo desde una fila del historial (un
  // Primer aviso ya entregado) -- evita tener que ir a la pantalla de
  // candidatos, buscar la calle/usuario de nuevo y volver a seleccionarlo.
  // Nunca se confía en lo que diga esta fila del historial (puede ser
  // vieja): siempre se vuelve a calcular su estado actual en el backend
  // antes de generar nada.
  // Persona sin usuario en el sistema: no hay adeudo que recalcular (cuotas
  // fijas), solo se pide la fecha y se genera el Segundo con multa de 2
  // avisos y mantenimiento 2024-2025.
  private generarSegundoNoRegistrado(aviso: AvisoAdeudoModel): void {
    Swal.fire({
      title: `Segundo aviso para ${aviso.nombreUsuarioTitular}`,
      html: 'Persona sin usuario en el sistema. Indica el mes en que debe presentarse en el Comité (el día se captura al entregar):',
      input: 'select',
      inputOptions: this.inputOptionsMes(this.fechaPresentacion || undefined),
      inputValue: this.fechaPresentacion || this.mesActualStr,
      showCancelButton: true,
      confirmButtonText: 'Generar',
      cancelButtonText: 'Cancelar',
      inputValidator: (value) => {
        if (!value) return 'Indica el mes';
        if (value < this.mesActualStr) return 'El mes no puede ser anterior al actual';
        return null;
      }
    }).then(r => {
      if (!r.isConfirmed) return;
      this.avisoAdeudoService.segundoNoRegistrado(aviso.avisoAdeudoId, r.value + '-01').subscribe({
        next: (resp) => {
          if (resp.body) this.descargarBlob(resp.body, 'segundo_aviso.pdf');
          this.cargarHistorial();
        },
        error: (e) => {
          console.error(e);
          this.openSnackBar(e.headers?.get('X-Error-Message') || 'No se pudo generar el Segundo aviso', 'Error');
        }
      });
    });
  }

  generarSegundoDesdeAviso(aviso: AvisoAdeudoModel): void {
    if (!aviso.aguaUsuarioId) {
      this.generarSegundoNoRegistrado(aviso);
      return;
    }

    this.avisoAdeudoService.getCandidatoUnico(aviso.aguaUsuarioId).subscribe({
      next: (resp) => {
        const candidato: AdeudoLuzUsuarioModel | undefined = resp?.data?.[0];
        if (!candidato || !candidato.adeudoTotal || candidato.adeudoTotal <= 0) {
          Swal.fire('Ya no tiene adeudo', 'Este usuario ya no tiene adeudo de luz pendiente -- no aplica generarle el Segundo aviso.', 'info');
          return;
        }
        if (!candidato.requiereSegundoAviso) {
          if (candidato.enConvenioVigente) {
            Swal.fire(
              'Tiene un convenio vigente',
              `Este usuario tiene un convenio de pago vigente hasta el ${this.formatearFechaNaive(candidato.fechaCompromisoConvenio)} -- `
                + 'no procede el Segundo aviso mientras siga vigente.',
              'info'
            );
          } else {
            Swal.fire(
              'No aplica todavía',
              'Según el control de avisos, no le toca el Segundo aviso en este momento (puede que ya se le haya generado uno más reciente, o que este Primero ya no sea el más reciente).',
              'info'
            );
          }
          return;
        }
        this.pedirFechaYGenerarSegundo(candidato);
      },
      error: () => this.openSnackBar('No se pudo consultar el estado actual del usuario', 'Error')
    });
  }

  private pedirFechaYGenerarSegundo(candidato: AdeudoLuzUsuarioModel): void {
    Swal.fire({
      title: `¿Generar Segundo aviso para ${candidato.noUsuario} - ${candidato.nombreCompleto}?`,
      html: 'Indica el mes en que debe presentarse en el Comité (el día se captura al entregar):',
      input: 'select',
      inputOptions: this.inputOptionsMes(this.fechaPresentacion || undefined),
      inputValue: this.fechaPresentacion || this.mesActualStr,
      showCancelButton: true,
      confirmButtonText: 'Generar',
      cancelButtonText: 'Cancelar',
      inputValidator: (value) => {
        if (!value) return 'Indica el mes';
        if (value < this.mesActualStr) return 'El mes no puede ser anterior al actual';
        return undefined;
      }
    }).then(result => {
      if (!result.isConfirmed || !result.value) return;

      this.generando = true;
      this.avisoAdeudoService.generar([candidato.aguaUsuarioId], 'SEGUNDO', result.value + '-01', []).subscribe({
        next: (resp) => {
          this.generando = false;
          const blob = resp.body;
          if (!blob) {
            this.openSnackBar('No se recibió el PDF generado', 'Error');
            return;
          }
          this.descargarBlob(blob, `segundo_aviso_${candidato.noUsuario}.pdf`);
          this.openSnackBar('Segundo aviso generado correctamente', 'Éxito');
          this.historial = [];
          this.cargarHistorial();
          this.recargarCandidatosActuales();
        },
        error: (e: any) => {
          this.generando = false;
          const mensaje = e?.headers?.get?.('X-Error-Message') || 'No se pudo generar el Segundo aviso';
          this.openSnackBar(mensaje, 'Error');
        }
      });
    });
  }

  // Generar Segundo aviso para todos los seleccionados con el checkbox del
  // historial de una sola vez -- misma validación que el botón individual
  // (getCandidatoUnico por cada uno, nunca se confía en lo que diga la fila
  // del historial), pero se pide la fecha de presentación una sola vez y se
  // generan todos juntos en un único PDF.
  generarSegundosSeleccionados(): void {
    const seleccionados = this.historial.filter(a => this.avisosSeleccionadosSegundo.has(a.avisoAdeudoId));
    if (seleccionados.length === 0) return;

    const conUsuario = seleccionados.filter(a => !!a.aguaUsuarioId);
    const sinUsuario = seleccionados.filter(a => !a.aguaUsuarioId);
    if (sinUsuario.length > 0) {
      this.openSnackBar(`${sinUsuario.length} aviso(s) sin usuario vinculado se omitieron (se generaron antes de recompilar el backend)`, 'Atención');
    }
    if (conUsuario.length === 0) return;

    this.generando = true;
    const consultas = conUsuario.map(a => this.avisoAdeudoService.getCandidatoUnico(a.aguaUsuarioId!));
    forkJoin(consultas).subscribe({
      next: (resps: any[]) => {
        this.generando = false;
        const candidatos: AdeudoLuzUsuarioModel[] = [];
        const omitidos: string[] = [];

        resps.forEach((resp: any, i: number) => {
          const candidato: AdeudoLuzUsuarioModel | undefined = resp?.data?.[0];
          const aviso = conUsuario[i];
          if (!candidato || !candidato.adeudoTotal || candidato.adeudoTotal <= 0) {
            omitidos.push(`${aviso.noUsuario} (ya no tiene adeudo)`);
          } else if (!candidato.requiereSegundoAviso) {
            omitidos.push(`${aviso.noUsuario} (${candidato.enConvenioVigente ? 'tiene convenio vigente' : 'no le toca todavía'})`);
          } else {
            candidatos.push(candidato);
          }
        });

        if (candidatos.length === 0) {
          Swal.fire(
            'Nada que generar',
            'Ninguno de los seleccionados sigue aplicando para el Segundo aviso en este momento.'
              + (omitidos.length ? `<br><br>${omitidos.join('<br>')}` : ''),
            'info'
          );
          return;
        }

        this.pedirFechaYGenerarSegundos(candidatos, omitidos);
      },
      error: () => {
        this.generando = false;
        this.openSnackBar('No se pudo validar el estado actual de los usuarios seleccionados', 'Error');
      }
    });
  }

  private pedirFechaYGenerarSegundos(candidatos: AdeudoLuzUsuarioModel[], omitidos: string[]): void {
    const listaNombres = candidatos.map(c => `${c.noUsuario} - ${c.nombreCompleto}`).join(', ');
    Swal.fire({
      title: `¿Generar Segundo aviso para ${candidatos.length} usuario(s)?`,
      html: `${listaNombres}<br><br>Indica el mes en que deben presentarse en el Comité (el día se captura al entregar):`
        + (omitidos.length ? `<br><br><strong style="color:#c62828">Se omiten:</strong> ${omitidos.join(', ')}` : ''),
      input: 'select',
      inputOptions: this.inputOptionsMes(this.fechaPresentacion || undefined),
      inputValue: this.fechaPresentacion || this.mesActualStr,
      showCancelButton: true,
      confirmButtonText: 'Generar',
      cancelButtonText: 'Cancelar',
      inputValidator: (value) => {
        if (!value) return 'Indica el mes';
        if (value < this.mesActualStr) return 'El mes no puede ser anterior al actual';
        return undefined;
      }
    }).then(result => {
      if (!result.isConfirmed || !result.value) return;

      this.generando = true;
      const ids = candidatos.map(c => c.aguaUsuarioId);
      this.avisoAdeudoService.generar(ids, 'SEGUNDO', result.value + '-01', []).subscribe({
        next: (resp) => {
          this.generando = false;
          const blob = resp.body;
          if (!blob) {
            this.openSnackBar('No se recibió el PDF generado', 'Error');
            return;
          }
          this.descargarBlob(blob, `segundos_avisos_${ids.length}.pdf`);
          this.openSnackBar('Segundos avisos generados correctamente', 'Éxito');
          this.avisosSeleccionadosSegundo.clear();
          this.historial = [];
          this.cargarHistorial();
          this.recargarCandidatosActuales();
        },
        error: (e: any) => {
          this.generando = false;
          const mensaje = e?.headers?.get?.('X-Error-Message') || 'No se pudo generar el Segundo aviso';
          this.openSnackBar(mensaje, 'Error');
        }
      });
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
