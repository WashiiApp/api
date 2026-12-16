package br.com.washii.api.controller;

import br.com.washii.api.dto.request.*;
import br.com.washii.api.dto.response.*;
import br.com.washii.api.model.CategoriaVeiculoServico;
import br.com.washii.api.model.Servico;
import br.com.washii.api.service.LavaJatoService;
import br.com.washii.api.service.ServicoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.core.Authentication;

import br.com.washii.api.dto.response.HorariosDisponiveisResponse;
import java.time.LocalDate;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("lavajatos")
@RequiredArgsConstructor
public class LavaJatoController {

    private final LavaJatoService lavaJatoService;
    private final ServicoService servicoService;

    // Gestão cadastral do sistema
    @GetMapping("/{id}")
    public ResponseEntity<LavaJatoResponse> buscar(@PathVariable UUID id){
        LavaJatoResponse lavaJatoResponse = lavaJatoService.buscarPorId(id);

        return ResponseEntity.ok(lavaJatoResponse);
    }

    @GetMapping("/proximos")
    public ResponseEntity<List<LavaJatoProximoResponse>> buscarProximos(
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam(defaultValue = "10") double raioKm,
            @RequestParam(defaultValue = "20") int limite
    ) {
        return ResponseEntity.ok(lavaJatoService.buscarProximos(latitude, longitude, raioKm, limite));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> atualizar(
            @PathVariable UUID id,
            @RequestBody AtualizacaoLavaJatoRequest request,
            Authentication authentication)
    {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        lavaJatoService.atualizar(id, request, usuarioId);

        return ResponseEntity.noContent().build();
    }

    @PatchMapping(value = "/{id}/foto-perfil", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> atualizarFotoPerfil(
            @PathVariable UUID id,
            @RequestParam("arquivo") MultipartFile arquivo,
            Authentication authentication
    ) {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        lavaJatoService.atualizarFotoPerfil(id, arquivo, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletar(@PathVariable UUID id, Authentication authentication){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        lavaJatoService.deletar(id, usuarioId);

        return ResponseEntity.noContent().build();
    }

    // Expediente
    @PostMapping("/{id}/expedientes")
    public ResponseEntity<List<ExpedienteResponse>> cadastrarExpediente(
            @PathVariable UUID id,
            @Valid @RequestBody List<@Valid ExpedienteRequest> expediente,
            Authentication authentication)
    {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(lavaJatoService.cadastrarExpediente(id, expediente, usuarioId));
    }

    @GetMapping("/{id}/expedientes")
    public ResponseEntity<List<ExpedienteResponse>> buscarExpediente(@PathVariable UUID id)
    {
        return ResponseEntity.ok(lavaJatoService.buscarExpediente(id));
    }

    @PutMapping("/{id}/expedientes")
    public ResponseEntity<List<ExpedienteResponse>> atualizarExpediente(
            @PathVariable UUID id,
            @Valid @RequestBody List<@Valid ExpedienteRequest> expediente,
            Authentication authentication)
    {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        return ResponseEntity.ok(lavaJatoService.atualizarExpediente(id, expediente, usuarioId));
    }

    @DeleteMapping("/{id}/expedientes/{expedienteId}")
    public ResponseEntity<Void> removerExpediente(
            @PathVariable UUID id,
            @PathVariable UUID expedienteId,
            Authentication authentication)
    {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        lavaJatoService.removerExpediente(id, expedienteId, usuarioId);
        return ResponseEntity.noContent().build();
    }

    // Serviços
    @PostMapping("/{lavaJatoId}/servicos")
    public ResponseEntity<Void> salvarServico(
            @PathVariable UUID lavaJatoId,
            @Valid @RequestBody CadastroServicoRequest request,
            Authentication authentication)
    {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.salvarServico(lavaJatoId, request, usuarioId);

        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/{lavaJatoId}/servicos")
    public ResponseEntity<List<ServicoResponse>> buscarServicos(@PathVariable UUID lavaJatoId){
        List<ServicoResponse> response = servicoService.buscarServicosPorLavaJato(lavaJatoId);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{lavaJatoId}/servicos/{servicoId}")
    public ResponseEntity<ServicoResponse> buscarServicoPorId(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId)
    {
        Servico servico = servicoService.buscarPorId(lavaJatoId, servicoId);

        return ResponseEntity.ok(ServicoResponse.fromEntity(servico));
    }

    @PutMapping("/{lavaJatoId}/servicos/{servicoId}")
    public ResponseEntity<Void> atualizarServico(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @Valid @RequestBody AtualizacaoServicoRequest request,
            Authentication authentication)
    {
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.atualizarServico(lavaJatoId, servicoId, request, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{lavaJatoId}/servicos/{servicoId}")
    public ResponseEntity<Void> deletarServico(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            Authentication authentication
    ){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.deletarServico(lavaJatoId, servicoId, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{lavaJatoId}/servicos/{servicoId}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void atualizarStatusServico(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @Valid @RequestBody AtualizarStatusServicoRequest request,
            Authentication authentication
    ) {
        servicoService.atualizarStatusServico(
                lavaJatoId,
                UUID.fromString(authentication.getName()),
                servicoId,
                request.ativo()
        );
    }

    //Avaliação de Serviços

    @GetMapping("{lavaJatoId}/servicos/{servicoId}/avaliacoes")
    public ResponseEntity<?> buscarAvaliacoes(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ){
        if (page == null && size == null) {
            // Comportamento legado: sem parâmetros de página, devolve a lista completa.
            List<AvaliacaoResponse> avaliacoesResponse = servicoService
                    .buscarAvaliacoes(lavaJatoId, servicoId);

            return ResponseEntity.ok(avaliacoesResponse);
        }
        // Com page/size: devolve Page (tamanho padrão 20, máximo 100 — ver ServicoService).
        return ResponseEntity.ok(servicoService
                .buscarAvaliacoesPaginadas(lavaJatoId, servicoId, page, size));
    }

    @PostMapping("{lavaJatoId}/servicos/{servicoId}/avaliacoes")
    public ResponseEntity<Void> salvarAvaliacao(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @Valid @RequestBody AvaliacaoRequest request,
            Authentication authentication
    ){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.salvarAvaliacao(lavaJatoId, servicoId, request, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("{lavaJatoId}/servicos/{servicoId}/avaliacoes/{avaliacaoId}")
    public ResponseEntity<Void> apagarAvaliacao(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @PathVariable UUID avaliacaoId,
            Authentication authentication
    ){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.apagarAvaliacao(lavaJatoId, servicoId, avaliacaoId, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{lavaJatoId}/servicos/{servicoId}/precos")
    public ResponseEntity<List<CategoriaVeiculoServicoResponse>> buscarCustomizacoes(
        @PathVariable UUID lavaJatoId,
        @PathVariable UUID servicoId
    ){
        List<CategoriaVeiculoServico> categoriaVeiculoServicos = servicoService.buscarCustomizacoesDeServicos(lavaJatoId, servicoId);

        List<CategoriaVeiculoServicoResponse> response = categoriaVeiculoServicos.stream()
                .map(CategoriaVeiculoServicoResponse::fromEntity)
                .toList();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/{lavaJatoId}/servicos/{servicoId}/precos")
    public ResponseEntity<Void> atualizarCustomizacaoDeServico(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @RequestBody List<CategoriaVeiculoServicoRequest> request,
            Authentication authentication
    ){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.customizarServicoPorCategoriaServico(lavaJatoId, servicoId, request, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{lavaJatoId}/servicos/{servicoId}/precos/{precoId}")
    public ResponseEntity<Void> atualizarCustomizacaoDeServico(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @PathVariable UUID precoId,
            @RequestBody CategoriaVeiculoServicoRequest request,
            Authentication authentication
    ){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.atualizarCustomizacao(lavaJatoId, servicoId, precoId, request, usuarioId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{lavaJatoId}/servicos/{servicoId}/precos/{precoId}")
    public ResponseEntity<Void> deletarCustomizacaoDeServico(
            @PathVariable UUID lavaJatoId,
            @PathVariable UUID servicoId,
            @PathVariable UUID precoId,
            Authentication authentication
    ){
        UUID usuarioId = authentication != null ? UUID.fromString(authentication.getName()) : null;
        servicoService.deletarCustomizacao(lavaJatoId, servicoId, precoId, usuarioId);
        return ResponseEntity.noContent().build();
    }

    // Operacionais e Consultas
    @GetMapping("/{id}/horarios-disponiveis")
    public ResponseEntity<HorariosDisponiveisResponse> buscarHorariosDisponiveis(
            @PathVariable UUID id,
            @RequestParam(required = false) LocalDate data,
            @RequestParam List<UUID> servicoIds,
            @RequestParam UUID categoriaVeiculoId
    ) {
        HorariosDisponiveisResponse response =
                lavaJatoService.buscarHorariosDisponiveis(
                        id,
                        data,
                        servicoIds,
                        categoriaVeiculoId
                );

        return ResponseEntity.ok(response);
    }
}
