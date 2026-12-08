package br.com.washii.api.controller;

import br.com.washii.api.dto.response.NotificacaoResponse;
import br.com.washii.api.service.NotificacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/notificacoes")
@RequiredArgsConstructor
public class NotificacaoController {

    private final NotificacaoService notificacaoService;

    @GetMapping("/cliente/{clienteId}")
    public ResponseEntity<?> listarPorCliente(
            @PathVariable UUID clienteId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Boolean lida,
            Authentication authentication) {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        if (page == null && size == null) {
            // Comportamento legado: sem parâmetros de página, devolve a lista completa.
            return ResponseEntity.ok(notificacaoService.listarRecebidasPorCliente(clienteId, usuarioId, lida));
        }
        return ResponseEntity.ok(notificacaoService.listarRecebidasPorClientePaginada(clienteId, usuarioId, lida, page, size));
    }

    @GetMapping("/lava-jato/{lavaJatoId}")
    public ResponseEntity<?> listarPorLavaJato(
            @PathVariable UUID lavaJatoId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Boolean lida,
            Authentication authentication) {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        if (page == null && size == null) {
            // Comportamento legado: sem parâmetros de página, devolve a lista completa.
            return ResponseEntity.ok(notificacaoService.listarRecebidasPorLavaJato(lavaJatoId, usuarioId, lida));
        }
        return ResponseEntity.ok(notificacaoService.listarRecebidasPorLavaJatoPaginada(lavaJatoId, usuarioId, lida, page, size));
    }

    @PatchMapping("/{id}/ler")
    public ResponseEntity<NotificacaoResponse> marcarComoLida(@PathVariable UUID id, Authentication authentication) {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        return ResponseEntity.ok(notificacaoService.marcarComoLida(id, usuarioId));
    }
}