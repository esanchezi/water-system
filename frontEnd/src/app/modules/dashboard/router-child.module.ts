import { NgModule } from '@angular/core';

import { RouterModule, Routes } from '@angular/router';
import { HomeComponent } from './components/home.component';
import { UserComponent } from '../user/components/user/user.component';
import { ReceiptComponent } from '../receipt/components/receipt/receipt.component';
import { ReceiptHistoryComponent } from '../receipt-history/components/receipt-history/receipt-history.component';
import { DetailsUserComponent } from '../user/components/details-user/details-user.component';
import { WaterValvesComponent } from '../water-valves/components/water-valves/water-valves.component';
import { PeopleListComponent } from '../delegacion/people/people-list/people-list.component';
import { PeopleDetailsComponent } from '../delegacion/people/people-details/people-details.component';
import { AssemblyListComponent } from '../assembly/components/assembly-list/assembly-list.component';
import { AssemblyDetailsComponent } from '../assembly/components/assembly-details/assembly-details.component';
import { HouseListComponent } from '../house/pages/house-list/house-list.component';
import { HouseMapComponent } from '../house/pages/house-map/house-map.component';
import { NegocioReglasComponent } from '../house/pages/negocio-reglas/negocio-reglas.component';
import { NegocioListComponent } from '../house/pages/negocio-list/negocio-list.component';
import { NegocioDetailsComponent } from '../house/pages/negocio-details/negocio-details.component';
import { HouseDetailsComponent } from '../house/pages/house-details/house-details.component';
import { PersonListComponent } from '../person/pages/person-list/person-list.component';
import { PersonDetailsComponent } from '../person/pages/person-details/person-details.component';
import { GroupListComponent } from '../group/pages/group-list/group-list.component';
import { GroupDetailsComponent } from '../group/pages/group-details/group-details.component';
import { CatalogListComponent } from '../catalog/pages/catalog-list/catalog-list.component';
import { CatalogDetailComponent } from '../catalog/pages/catalog-detail/catalog-detail.component';
import { ConvenioListComponent } from '../convenio/pages/convenio-list/convenio-list.component';
import { CuotaListComponent } from '../cuota/pages/cuota-list/cuota-list.component';
import { CuotaDetailComponent } from '../cuota/pages/cuota-detail/cuota-detail.component';
import { CuotaAnioComponent } from '../cuota/pages/cuota-anio/cuota-anio.component';
import { DeudorListComponent } from '../deudor/pages/deudor-list/deudor-list.component';
import { TotalPorAnioListComponent } from '../total-por-anio/pages/total-por-anio-list/total-por-anio-list.component';
import { EgresoListComponent } from '../egreso/pages/egreso-list/egreso-list.component';
import { EgresoGastosComponent } from '../egreso/pages/egreso-gastos/egreso-gastos.component';
import { EgresoRelacionadosComponent } from '../egreso/pages/egreso-relacionados/egreso-relacionados.component';
import { EgresoHubComponent } from '../egreso/pages/egreso-hub/egreso-hub.component';
import { EgresoValesComponent } from '../egreso/pages/egreso-vales/egreso-vales.component';
import { ResumenAnualListComponent } from '../resumen-anual/pages/resumen-anual-list/resumen-anual-list.component';
import { CensoResumenComponent } from '../censo/pages/censo-resumen/censo-resumen.component';
import { PreregistroListComponent } from '../preregistro/pages/preregistro-list/preregistro-list.component';
import { ConfiguracionComponent } from '../configuracion/pages/configuracion/configuracion.component';
import { SistemaUsuarioListComponent } from '../sistema-usuario/pages/sistema-usuario-list/sistema-usuario-list.component';
import { ReciboRevisionListComponent } from '../recibo-revision/pages/recibo-revision-list/recibo-revision-list.component';
import { AvisoAdeudoListComponent } from '../aviso-adeudo/pages/aviso-adeudo-list/aviso-adeudo-list.component';
import { AvisoBombaListComponent } from '../aviso-bomba/pages/aviso-bomba-list/aviso-bomba-list.component';
import { AvisoPadronListComponent } from '../aviso-padron/pages/aviso-padron-list/aviso-padron-list.component';
import { AvisoResponsablePagoListComponent } from '../aviso-responsable-pago/pages/aviso-responsable-pago-list/aviso-responsable-pago-list.component';
import { ValorGeneralListComponent } from '../valor-general/pages/valor-general-list/valor-general-list.component';
import { AvisoInformativoAdeudoListComponent } from '../aviso-informativo-adeudo/pages/aviso-informativo-adeudo-list/aviso-informativo-adeudo-list.component';
import { AvisosGeneralesComponent } from '../aviso-general/pages/avisos-generales/avisos-generales.component';
import { BuscarFolioComponent } from '../carta-folio/pages/buscar-folio/buscar-folio.component';
import { LecturaMedidorListComponent } from '../lectura-medidor/pages/lectura-medidor-list/lectura-medidor-list.component';
import { AvisoMedidorListComponent } from '../aviso-medidor/pages/aviso-medidor-list/aviso-medidor-list.component';
import { AvisoComiteListComponent } from '../aviso-comite/pages/aviso-comite-list/aviso-comite-list.component';

export const childRoutes: Routes = [
    { path: '', component: HomeComponent },
    { path: 'home', component: HomeComponent },
    { path: 'personList', component: PersonListComponent},
    { path: 'personaDetails', component: PersonDetailsComponent},
    { path: 'user', component: UserComponent },
    { path: 'receipt', component: ReceiptComponent },
    { path: 'receiptHistory', component: ReceiptHistoryComponent },
    { path: 'detailsUser', component: DetailsUserComponent },
    { path: 'waterValves', component: WaterValvesComponent },
    { path: 'peopleList', component: PeopleListComponent },
    { path: 'personDetails', component: PeopleDetailsComponent },
    { path: 'assemblyList', component: AssemblyListComponent },
    { path: 'assemblyDetails', component: AssemblyDetailsComponent },
    { path: 'houseList', component: HouseListComponent },
    { path: 'houseMap', component: HouseMapComponent },
    { path: 'negocioReglas', component: NegocioReglasComponent },
    { path: 'negocioList', component: NegocioListComponent },
    { path: 'negocioDetails', component: NegocioDetailsComponent },
    { path: 'houseDetails', component: HouseDetailsComponent },
    { path: 'groupList', component: GroupListComponent},
    { path: 'groupDetails', component: GroupDetailsComponent},
    { path: 'catalogList', component: CatalogListComponent },
    { path: 'catalogDetail', component: CatalogDetailComponent },
    { path: 'convenioList', component: ConvenioListComponent },
    { path: 'cuotaList', component: CuotaListComponent },
    { path: 'cuotaDetail', component: CuotaDetailComponent },
    { path: 'cuotaAnio', component: CuotaAnioComponent },
    { path: 'deudorList', component: DeudorListComponent },
    { path: 'totalPorAnio', component: TotalPorAnioListComponent },
    { path: 'egresoList', component: EgresoListComponent },
    { path: 'egresoGastos', component: EgresoGastosComponent },
    { path: 'egresoVales', component: EgresoValesComponent },
    { path: 'egresos', component: EgresoHubComponent },
    { path: 'egresoRelacionados', component: EgresoRelacionadosComponent },
    { path: 'resumenAnual', component: ResumenAnualListComponent },
    { path: 'censoResumen', component: CensoResumenComponent },
    { path: 'preregistroList', component: PreregistroListComponent },
    { path: 'configuracion', component: ConfiguracionComponent },
    { path: 'sistemaUsuarioList', component: SistemaUsuarioListComponent },
    { path: 'reciboRevision', component: ReciboRevisionListComponent },
    { path: 'avisoAdeudo', component: AvisoAdeudoListComponent },
    { path: 'avisoBomba', component: AvisoBombaListComponent },
    { path: 'avisoPadron', component: AvisoPadronListComponent },
    { path: 'avisoResponsablePago', component: AvisoResponsablePagoListComponent },
    { path: 'valorGeneral', component: ValorGeneralListComponent },
    { path: 'avisoInformativoAdeudo', component: AvisoInformativoAdeudoListComponent },
    { path: 'avisoMedidor', component: AvisoMedidorListComponent },
    { path: 'avisoComite', component: AvisoComiteListComponent },
    { path: 'lecturaMedidor', component: LecturaMedidorListComponent },
    { path: 'buscarFolio', component: BuscarFolioComponent },
    { path: 'avisosGenerales', component: AvisosGeneralesComponent },
];

@NgModule({
    imports: [RouterModule.forChild(childRoutes)],
    exports: [RouterModule],
})
export class RouterChildModule { }
