import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MaterialModule } from '../core/material.module';
import { SharedModule } from '../shared/shared.module';
import { AvisoComiteListComponent } from './pages/aviso-comite-list/aviso-comite-list.component';
import { AvisoComiteEntregaDialogComponent } from './components/aviso-comite-entrega-dialog/aviso-comite-entrega-dialog.component';

@NgModule({
  declarations: [
    AvisoComiteListComponent,
    AvisoComiteEntregaDialogComponent
  ],
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    MaterialModule,
    SharedModule
  ],
  exports: [
    AvisoComiteListComponent
  ]
})
export class AvisoComiteModule { }
