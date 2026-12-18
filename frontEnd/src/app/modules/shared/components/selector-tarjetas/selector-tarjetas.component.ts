import { Component, EventEmitter, Input, Output } from '@angular/core';

export interface OpcionTarjeta<T = any> {
  valor: T;
  icono: string;
  titulo: string;
  detalle?: string;
}

// Selector de una opcion entre varias, en forma de tarjetas con icono (mas
// claro que casillas o radios). Reutilizable: recibe las opciones y el valor
// actual y avisa el nuevo valor; no sabe nada del formulario que lo usa.
//
//   <app-selector-tarjetas [opciones]="op" [valor]="x" (valorChange)="x = $event">
//
// permiteQuitar: tocar la opcion ya elegida emite null (para casillas
// opcionales como "Habita aqui").
@Component({
  selector: 'app-selector-tarjetas',
  templateUrl: './selector-tarjetas.component.html',
  styleUrls: ['./selector-tarjetas.component.css']
})
export class SelectorTarjetasComponent {
  @Input() opciones: OpcionTarjeta[] = [];
  @Input() valor: any = null;
  @Input() tono: 'azul' | 'morado' = 'azul';
  @Input() permiteQuitar = false;
  @Output() valorChange = new EventEmitter<any>();

  esSeleccionada(o: OpcionTarjeta): boolean { return o.valor === this.valor; }

  elegir(o: OpcionTarjeta): void {
    this.valorChange.emit(this.permiteQuitar && this.esSeleccionada(o) ? null : o.valor);
  }
}
