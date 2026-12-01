package br.com.washii.api.dto.response;

public record LavaJatoProximoResponse(
        LavaJatoResponse lavaJato,
        double distanciaMetros
) {
}
