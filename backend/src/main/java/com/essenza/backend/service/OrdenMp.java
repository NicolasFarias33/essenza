package com.essenza.backend.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

/** Orden de pago de Mercado Pago, con los campos que usa la tienda. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrdenMp(String id,
                      String type,
                      String status,
                      @JsonProperty("external_reference") String referencia,
                      @JsonProperty("total_amount") BigDecimal total,
                      @JsonProperty("checkout_url") String checkoutUrl,
                      @JsonProperty("type_response") RespuestaQr respuestaQr) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RespuestaQr(@JsonProperty("qr_data") String datos) {
    }
}
