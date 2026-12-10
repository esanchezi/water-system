package com.mx.uvas.watersystem.services;

import com.mx.uvas.watersystem.response.AvisoComiteFotoRestResponse;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

public interface IAvisoComiteFotoService {

    ResponseEntity<AvisoComiteFotoRestResponse> subir(Integer avisoComiteId, MultipartFile archivo);

    ResponseEntity<AvisoComiteFotoRestResponse> listarPorAviso(Integer avisoComiteId);

    ResponseEntity<AvisoComiteFotoRestResponse> eliminar(Integer fotoId);

    // Resultado de leer el archivo de una foto: el contenido y su tipo real
    // (image/jpeg, image/png...), para que el navegador lo muestre en vez
    // de forzar una descarga.
    record ArchivoFoto(Resource resource, MediaType contentType) {
    }

    ArchivoFoto obtenerArchivo(Integer fotoId);
}
