import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { MaterialModule } from '../core/material.module';
import { SharedModule } from '../shared/shared.module';
import { LecturaMedidorListComponent } from './pages/lectura-medidor-list/lectura-medidor-list.component';

@NgModule({
  declarations: [LecturaMedidorListComponent],
  imports: [CommonModule, FormsModule, ReactiveFormsModule, MaterialModule, SharedModule],
  exports: [LecturaMedidorListComponent]
})
export class LecturaMedidorModule { }
