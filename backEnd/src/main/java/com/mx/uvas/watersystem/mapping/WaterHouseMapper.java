package com.mx.uvas.watersystem.mapping;

import com.mx.uvas.watersystem.dto.*;
import com.mx.uvas.watersystem.model.CatalogOptionsEntity;
import com.mx.uvas.watersystem.model.WaterHouseEntity;
import com.mx.uvas.watersystem.model.WaterUserEntity;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

@Component
public class WaterHouseMapper {

    public WaterHouseDto entityToDto(WaterHouseEntity entity) {
        var response = new WaterHouseDto();
        BeanUtils.copyProperties(entity,response);

        if (entity.getListWaterUser() != null) {
            var waterUserDtos = entity.getListWaterUser()
                    .stream()
                    .map(this::waterUserEntityToDto)
                    .toList(); // Java 16+ tiene .toList() directo
            response.setListWaterUser(waterUserDtos);
        }

        if (entity.getCatCalle() != null){
            response.setCalleId(entity.getCatCalle().getCatalogoOpcionesId());
            response.setCalle(entity.getCatCalle().getNombre());
        }
        return response;
    }

    public WaterUserDto waterUserEntityToDto(WaterUserEntity entity) {
        var response = new WaterUserDto();
        BeanUtils.copyProperties(entity,response);
        // Para el detalle de usuarios de cada casa (lista de Casas).
        if (entity.getEstatusComite() != null) {
            CatalogOptionsDto estatusComite = new CatalogOptionsDto();
            BeanUtils.copyProperties(entity.getEstatusComite(), estatusComite);
            response.setEstatusComite(estatusComite);
        }
        if (entity.getFrecuenciaPago() != null) {
            CatalogOptionsDto frecuenciaPago = new CatalogOptionsDto();
            BeanUtils.copyProperties(entity.getFrecuenciaPago(), frecuenciaPago);
            response.setFrecuenciaPago(frecuenciaPago);
        }
        if (entity.getPerson() != null){
            var person = new PersonDto();
            BeanUtils.copyProperties(entity.getPerson(),person);
            response.setPerson(person);
        }else{
            response.setPerson(new PersonDto());
        }

        return response;
    }

    public WaterHouseEntity dtoToEntity(WaterHouseDto dto, CatalogOptionsEntity calle) {
        return WaterHouseEntity.builder()
                .casaNo(dto.getCasaNo())
                .nombre(dto.getNombre())
                .catCalle(calle)
                .lado(dto.getLado())
                .tipo(dto.getTipo())
                .sinToma(dto.getSinToma())
                .svPano(dto.getSvPano())
                .svHeading(dto.getSvHeading())
                .svPitch(dto.getSvPitch())
                .svZoom(dto.getSvZoom())
                .lat(dto.getLat())
                .lng(dto.getLng())
                .observaciones(dto.getObservaciones())
                .build();
    }
}
