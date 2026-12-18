import { Component, OnInit, inject } from '@angular/core';
import { WaterUserModel } from '../../shared/models/WaterUser.model';
import { MatTableDataSource } from '@angular/material/table';
import { UserService } from '../../shared/services/user.service';
import { Chart } from 'chart.js';
import { ReplaySubject } from 'rxjs';
import { Router } from '@angular/router';
import Swal from 'sweetalert2';
import { FeeService } from '../../shared/services/fee.service';

@Component({
  selector: 'app-home',
  templateUrl: './home.component.html',
  styleUrls: ['./home.component.css']
})
export class HomeComponent implements OnInit{

  chartBar:any;
  chartDoughnutr:any;
  dataSource = new MatTableDataSource<WaterUserModel>();
  private userService = inject(UserService);
  private feeService = inject(FeeService);
  private router = inject(Router);

  // Aviso de apertura de año: cuotas en uso sin monto del año en curso.
  // En diciembre se avisa del año que viene (para dejar listas las cuotas desde el 1 de enero).
  anioActual = new Date().getMonth() === 11 ? new Date().getFullYear() + 1 : new Date().getFullYear();
  cuotasSinMonto = 0;

  ngOnInit(): void {
   this.getuserMoraCountByZona();
   this.feeService.pendientesAnio(this.anioActual).subscribe({
     next: (r: any) => {
       this.cuotasSinMonto = (r?.data || []).length;
       this.avisarAperturaAnio();
     },
     error: () => this.cuotasSinMonto = 0
   });
  }

  irAperturaAnio(): void {
    this.router.navigate(['dashboard/cuotaAnio'], { queryParams: { anio: this.anioActual } });
  }

  // Alerta al entrar al sistema (una vez por sesion y por año) con acceso directo al formulario.
  private avisarAperturaAnio(): void {
    if (this.cuotasSinMonto <= 0) return;
    const llave = 'aperturaAnioAvisada-' + this.anioActual;
    try {
      if (sessionStorage.getItem(llave)) return;
      sessionStorage.setItem(llave, '1');
    } catch { /* sin storage: se avisa igual */ }
    Swal.fire({
      icon: 'warning',
      title: `Apertura de ${this.anioActual}`,
      html: `${this.cuotasSinMonto} cuota(s) en uso todavía no tienen monto del ${this.anioActual}.<br>` +
            `Sin monto <b>no generan adeudo</b>. ¿Se mantienen las cuotas o cambian?`,
      showCancelButton: true,
      confirmButtonText: 'Configurar cuotas',
      cancelButtonText: 'Después'
    }).then(res => { if (res.isConfirmed) this.irAperturaAnio(); });
  }

  getuserMoraCountByZona():void{
    this.userService.getuserMoraCountByZona()
      .subscribe({
        next: (v) => this.processUserResponse(v),
        error: (e) => console.error(e),
        complete: () => console.info('complete') 
      });
  }

  processUserResponse(resp:any){
    const estatus : String []= [];
    const total : number []= [];

    
    //const 
    if (resp.metadata[0].code == "00"){
      let map = resp.mapResponse.map;

      for (const clave in map) {
        if (Object.prototype.hasOwnProperty.call(map, clave)) {
          estatus.push(clave);
          total.push(map[clave]);
        }
      }

      this.chartBar = new Chart('canvas-bar',{
        type:'bar',
        data:{
          labels:estatus,
          datasets:
          [ {label: 'Estatus Mora', data:total}]
           
        }
      });

      this.chartDoughnutr = new Chart('canvas-doughnut',{
        type:'doughnut',
        data:{
          labels:estatus,
          datasets:
          [ {label: 'Estatus Mora', data:total}]
           
        }
      });
      
    }
  }

}
