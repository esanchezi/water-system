package com.mx.uvas.watersystem.dto;

public interface AguaUsuarioSearchDTO {

    Integer getAguaUsuarioId();
    Integer getNoUsuario();
    String getNombreCompleto();
    // Casa ("2-D") y calle, para distinguir usuarios en los autocompletes.
    String getCasaTexto();
    String getCalle();

}
