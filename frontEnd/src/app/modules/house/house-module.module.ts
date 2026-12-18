import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { SharedModule } from '../shared/shared.module';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { HouseListComponent } from './pages/house-list/house-list.component';
import { HouseDetailsComponent } from './pages/house-details/house-details.component';
import { HouseMapComponent } from './pages/house-map/house-map.component';
import { HouseNewComponent } from './pages/house-new/house-new.component';
import { GoogleMapsModule } from "@angular/google-maps";
import { HouseFormComponent } from './components/house-form/house-form.component';
import { NegocioNuevoComponent } from './components/negocio-nuevo/negocio-nuevo.component';
import { NegocioReglasComponent } from './pages/negocio-reglas/negocio-reglas.component';
import { NegocioListComponent } from './pages/negocio-list/negocio-list.component';
import { NegocioDetailsComponent } from './pages/negocio-details/negocio-details.component';
import { MaterialModule } from '../core/material.module';


@NgModule({
  declarations: [
    HouseListComponent,
    HouseDetailsComponent,
    HouseNewComponent,
    HouseFormComponent,
    HouseMapComponent,
    NegocioNuevoComponent,
    NegocioReglasComponent,
    NegocioListComponent,
    NegocioDetailsComponent
  ],
  imports: [
    CommonModule,
    MaterialModule,
    FormsModule,
    SharedModule,
    ReactiveFormsModule,
    GoogleMapsModule
]
})
export class HouseModule { }
