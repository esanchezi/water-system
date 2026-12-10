import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MaterialModule } from '../core/material.module';
import { AvisosGeneralesComponent } from './pages/avisos-generales/avisos-generales.component';
import { UsuarioAvisosGeneralesComponent } from './components/usuario-avisos-generales/usuario-avisos-generales.component';

@NgModule({
  declarations: [AvisosGeneralesComponent, UsuarioAvisosGeneralesComponent],
  imports: [CommonModule, FormsModule, MaterialModule],
  exports: [AvisosGeneralesComponent, UsuarioAvisosGeneralesComponent]
})
export class AvisoGeneralModule { }
