package com.mx.uvas.watersystem.services.impl;

import com.mx.uvas.watersystem.dto.CartaFolioDto;
import com.mx.uvas.watersystem.model.*;
import com.mx.uvas.watersystem.repositories.*;
import com.mx.uvas.watersystem.response.CartaFolioRestResponse;
import com.mx.uvas.watersystem.utils.Constants;
import com.mx.uvas.watersystem.utils.ResponseHandler;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

// Busca un folio en TODOS los tipos de carta (cada tipo lleva su propia
// numeración, así que un mismo número puede existir en varios) para saber a
// quién se le generó y si ya se entregó.
@Service
@AllArgsConstructor
public class CartaFolioService {

    private final IAvisoAdeudoRepository avisoAdeudoRepository;
    private final IAvisoInformativoAdeudoRepository informativoRepository;
    private final IAvisoPadronRepository padronRepository;
    private final IAvisoBombaRepository bombaRepository;
    private final IAvisoMedidorRepository medidorRepository;
    private final IAvisoComiteRepository comiteRepository;
    private final IAvisoResponsablePagoRepository responsablePagoRepository;

    @Transactional(readOnly = true)
    public ResponseEntity<CartaFolioRestResponse> buscar(Integer folio) {
        CartaFolioRestResponse response = new CartaFolioRestResponse();
        try {
            List<CartaFolioDto> lista = new ArrayList<>();

            for (AvisoAdeudoEntity a : avisoAdeudoRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("SEGUNDO".equalsIgnoreCase(a.getTipoAviso()) ? "Carta de adeudo (2do aviso)" : "Carta de adeudo (1er aviso)",
                        a.getFolioNotificacion(), a.getWaterUser(), a.getNombreUsuarioTitular(), a.getDomicilioToma(), a.getDateAdd(),
                        a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(), a.getNombreReceptor(), a.getNombreNotificador()));
            }
            for (AvisoInformativoAdeudoEntity a : informativoRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("Aviso informativo de adeudo", a.getFolioNotificacion(), a.getWaterUser(), a.getNombreUsuarioTitular(),
                        a.getDomicilioToma(), a.getDateAdd(), a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(),
                        a.getNombreReceptor(), a.getNombreNotificador()));
            }
            for (AvisoPadronEntity a : padronRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("Actualización de padrón", a.getFolioNotificacion(), a.getWaterUser(), a.getNombreUsuarioTitular(),
                        a.getDomicilioToma(), a.getDateAdd(), a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(),
                        a.getNombreReceptor(), a.getNombreNotificador()));
            }
            for (AvisoBombaEntity a : bombaRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("Aviso de uso de bomba", a.getFolioNotificacion(), a.getWaterUser(), a.getNombreUsuarioTitular(),
                        a.getDomicilioToma(), a.getDateAdd(), a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(),
                        a.getNombreReceptor(), a.getNombreNotificador()));
            }
            for (AvisoMedidorEntity a : medidorRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("Aviso de instalación de medidor", a.getFolioNotificacion(), a.getWaterUser(), a.getNombreUsuarioTitular(),
                        a.getDomicilioToma(), a.getDateAdd(), a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(),
                        a.getNombreReceptor(), a.getNombreNotificador()));
            }
            for (AvisoComiteEntity a : comiteRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("Aviso del Comité" + (a.getAsunto() != null ? " (" + a.getAsunto() + ")" : ""), a.getFolioNotificacion(),
                        a.getWaterUser(), a.getNombreUsuarioTitular(), a.getDomicilioToma(), a.getDateAdd(),
                        a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(),
                        a.getNombreReceptor(), a.getNombreNotificador()));
            }
            for (AvisoResponsablePagoEntity a : responsablePagoRepository.findByFolioNotificacion(folio)) {
                lista.add(armar("Responsables de pago", a.getFolioNotificacion(), null, null,
                        a.getDomicilioToma(), a.getDateAdd(), a.estaCancelada() ? 0 : 1, a.getFechaEntrega(), a.getTipoEntrega(),
                        a.getNombreReceptor(), a.getNombreNotificador()));
            }

            response.setData(lista);
            response.addMetadata(Constants.OK_RESPONSE_MESSAGE, Constants.OK_RESPONSE_CODE,
                    lista.isEmpty() ? "Sin cartas con ese folio" : "Cartas encontradas");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseHandler.handleInternalServerError(response, "Error al buscar el folio", e);
        }
    }

    private CartaFolioDto armar(String tipo, Integer folio, WaterUserEntity usuario, String nombre, String domicilio,
                                java.time.LocalDateTime dateAdd, Integer estatus, java.time.LocalDateTime fechaEntrega,
                                String tipoEntrega, String receptor, String notificador) {
        var dto = new CartaFolioDto();
        dto.setTipo(tipo);
        dto.setFolio(folio);
        if (usuario != null) {
            dto.setAguaUsuarioId(usuario.getAguaUsuarioId());
            dto.setNoUsuario(usuario.getNoUsuario());
        }
        dto.setNombre(nombre);
        dto.setDomicilio(domicilio);
        dto.setFechaGenerada(dateAdd);
        dto.setCancelada(estatus != null && estatus == 0);
        dto.setEntregada(fechaEntrega != null);
        dto.setFechaEntrega(fechaEntrega);
        dto.setTipoEntrega(tipoEntrega);
        dto.setNombreReceptor(receptor);
        dto.setNombreNotificador(notificador);
        return dto;
    }
}
