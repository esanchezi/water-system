import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MaterialModule } from '../core/material.module';
import { BuscarFolioComponent } from './pages/buscar-folio/buscar-folio.component';

@NgModule({
  declarations: [BuscarFolioComponent],
  imports: [CommonModule, FormsModule, MaterialModule],
  exports: [BuscarFolioComponent]
})
export class CartaFolioModule { }
