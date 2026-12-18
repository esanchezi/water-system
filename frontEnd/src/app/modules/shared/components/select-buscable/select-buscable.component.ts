import { Component, Input, forwardRef } from '@angular/core';
import { ControlValueAccessor, FormControl, NG_VALUE_ACCESSOR } from '@angular/forms';

export interface OpcionBuscable {
  valor: any;
  etiqueta: string;
}

// Lista desplegable con búsqueda y orden alfabético (sin distinguir acentos ni
// mayúsculas). Se usa como cualquier campo de formulario:
//   <app-select-buscable formControlName="giroNegocioId" label="Giro"
//                        [opciones]="opciones" sinEspecificar="Sin especificar">
// Al escribir filtra las opciones que contengan el texto; al salir del campo, si
// no se eligió nada válido, vuelve a mostrar la opción seleccionada.
@Component({
  selector: 'app-select-buscable',
  templateUrl: './select-buscable.component.html',
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => SelectBuscableComponent), multi: true }]
})
export class SelectBuscableComponent implements ControlValueAccessor {

  @Input() label = '';
  // Si se indica, se agrega una opción con ese texto que deja el valor en null.
  @Input() sinEspecificar = '';
  @Input() ancho = '280px';

  @Input() set opciones(valor: OpcionBuscable[]) {
    this._opciones = [...(valor || [])].sort((a, b) =>
      a.etiqueta.localeCompare(b.etiqueta, 'es', { sensitivity: 'base' }));
    this.mostrarSeleccionada();
  }
  private _opciones: OpcionBuscable[] = [];

  readonly texto = new FormControl('');
  private valor: any = null;
  disabled = false;

  private onChange: (v: any) => void = () => { /* se registra desde el formulario */ };
  private onTouched: () => void = () => { /* se registra desde el formulario */ };

  private normalizar(t: string): string {
    return (t || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
  }

  // Opciones que contienen lo escrito (si el texto es exactamente la opción
  // elegida, se muestran todas para poder cambiarla).
  get filtradas(): OpcionBuscable[] {
    const buscado = this.normalizar(this.texto.value ?? '');
    const elegida = this._opciones.find(o => o.valor === this.valor);
    if (!buscado || (elegida && this.normalizar(elegida.etiqueta) === buscado)) return this._opciones;
    return this._opciones.filter(o => this.normalizar(o.etiqueta).includes(buscado));
  }

  elegir(valor: any): void {
    this.valor = valor;
    this.mostrarSeleccionada();
    this.onChange(valor);
  }

  // Al borrar el texto y salir del campo se quita la selección (si se permite).
  alSalir(): void {
    this.onTouched();
    const escrito = this.normalizar(this.texto.value ?? '');
    if (!escrito && this.valor != null && this.sinEspecificar) {
      this.elegir(null);
      return;
    }
    this.mostrarSeleccionada();
  }

  seleccionarTodo(evento: FocusEvent): void {
    (evento.target as HTMLInputElement).select();
  }

  private mostrarSeleccionada(): void {
    const elegida = this._opciones.find(o => o.valor === this.valor);
    this.texto.setValue(elegida ? elegida.etiqueta : '', { emitEvent: false });
  }

  // --- ControlValueAccessor ---
  writeValue(valor: any): void {
    this.valor = valor ?? null;
    this.mostrarSeleccionada();
  }

  registerOnChange(fn: (v: any) => void): void { this.onChange = fn; }
  registerOnTouched(fn: () => void): void { this.onTouched = fn; }

  setDisabledState(deshabilitado: boolean): void {
    this.disabled = deshabilitado;
    if (deshabilitado) this.texto.disable({ emitEvent: false }); else this.texto.enable({ emitEvent: false });
  }
}
