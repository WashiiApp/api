package br.com.washii.api.service;

import br.com.washii.api.dto.request.AvaliacaoRequest;
import br.com.washii.api.dto.request.CadastroServicoRequest;
import br.com.washii.api.dto.request.AtualizacaoServicoRequest;
import br.com.washii.api.dto.request.CategoriaVeiculoServicoRequest;
import br.com.washii.api.dto.request.AtualizarStatusServicoRequest;
import br.com.washii.api.dto.response.AvaliacaoResponse;
import br.com.washii.api.dto.response.ClienteResponse;
import br.com.washii.api.dto.response.ServicoResponse;
import br.com.washii.api.model.*;
import br.com.washii.api.repository.*;
import br.com.washii.api.service.cache.ServicoRedisService;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.exception.BusinessException;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ServicoService {

    /**
     * Tamanho padrão da página quando o cliente não informa {@code size}.
     */
    static final int TAMANHO_PADRAO_PAGINA = 20;

    /**
     * Tamanho máximo da página; valores acima dele são normalizados para este limite.
     */
    static final int TAMANHO_MAXIMO_PAGINA = 100;

    private final ServicoRepository servicoRepository;
    private final CategoriaServicoRepository catServicoRepository;
    private final CategoriaVeiculoRepository catVeiculoRepository;
    private final CategoriaVeiculoServicoRepository catVeiculoServicoRepository;
    private final LavaJatoRepository lavaJatoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final ClienteRepository clienteRepository;
    private final AgendamentoRepository agendamentoRepository;

    // Serviço de cache Redis manual
    private final ServicoRedisService servicoCache;

    // Cache local (Caffeine)
    private final Cache<UUID, CategoriaServico> categoriaServicoCache;
    private final Cache<UUID, CategoriaVeiculo> categoriaVeiculoCache;

    @Transactional
    public void salvarServico(UUID lavaJatoId, CadastroServicoRequest request) {
        salvarServico(lavaJatoId, request, null);
    }

    @Transactional
    public void salvarServico(UUID lavaJatoId, CadastroServicoRequest request, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        LavaJato lavaJato = buscarLavaJatoOuLancar(lavaJatoId);
        CategoriaServico categoria = buscarCategoriaServicoOuLancar(request.categoriaServicoId());

        Servico servico = new Servico();
        servico.setCategoriaServico(categoria);
        servico.setNome(request.nome());
        servico.setDescricao(request.descricao());
        servico.setAtivo(true);
        servico.setLavaJato(lavaJato);

        servicoRepository.save(servico);
        servicoCache.invalidarCache(lavaJatoId);
    }

    public List<ServicoResponse> buscarServicosPorLavaJato(UUID lavaJatoId) {
        // Delega para a camada de cache Redis
        return servicoCache.buscarServicosPorLavaJato(lavaJatoId);
    }

    @Transactional(readOnly = true)
    public Servico buscarPorId(UUID lavaJatoId, UUID servicoId) {
        return validarEObterServico(lavaJatoId, servicoId);
    }

    @Transactional
    public void atualizarServico(UUID lavaJatoId, UUID servicoId, AtualizacaoServicoRequest request) {
        atualizarServico(lavaJatoId, servicoId, request, null);
    }

    @Transactional
    public void atualizarServico(UUID lavaJatoId, UUID servicoId, AtualizacaoServicoRequest request, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        Servico servico = validarEObterServico(lavaJatoId, servicoId);
        CategoriaServico categoria = buscarCategoriaServicoOuLancar(request.categoriaServicoId());

        servico.setCategoriaServico(categoria);
        servico.setNome(request.nome());
        servico.setDescricao(request.descricao());

        servicoRepository.save(servico);
        servicoCache.invalidarCache(lavaJatoId);
    }

    @Transactional
    public void deletarServico(UUID lavaJatoId, UUID servicoId) {
        deletarServico(lavaJatoId, servicoId, null);
    }

    @Transactional
    public void deletarServico(UUID lavaJatoId, UUID servicoId, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        Servico servico = validarEObterServico(lavaJatoId, servicoId);
        servico.setAtivo(false);
        servicoRepository.save(servico);
        servicoCache.invalidarCache(lavaJatoId);
    }

    @Transactional
    public void atualizarStatusServico(UUID lavaJatoId, UUID usuarioId, UUID servicoId, boolean ativo) {
        if (!lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        if (servicoRepository.atualizarStatus(servicoId, lavaJatoId, ativo) == 0) {
            throw new ValidationException("O serviço não foi encontrado para o lava-jato informado.");
        }

        servicoCache.invalidarCache(lavaJatoId);
    }

    @Transactional(readOnly = true)
    public List<CategoriaVeiculoServico> buscarCustomizacoesDeServicos(
            UUID lavaJatoId, UUID servicoId) {
        Servico servico = validarEObterServico(lavaJatoId, servicoId);
        return catVeiculoServicoRepository.findAllByServico(servico);
    }

    @Transactional
    public void customizarServicoPorCategoriaServico(
            UUID lavaJatoId, UUID servicoId, List<CategoriaVeiculoServicoRequest> requestList
    ) {
        customizarServicoPorCategoriaServico(lavaJatoId, servicoId, requestList, null);
    }

    @Transactional
    public void customizarServicoPorCategoriaServico(
            UUID lavaJatoId, UUID servicoId, List<CategoriaVeiculoServicoRequest> requestList, UUID usuarioId
    ) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        Servico servico = validarEObterServico(lavaJatoId, servicoId);

        List<CategoriaVeiculoServico> listCustom = requestList.stream()
                .map(request -> {
                    CategoriaVeiculo catVeiculo = buscarCategoriaVeiculoOuLancar(request.categoriaVeiculoId());

                    CategoriaVeiculoServico customServico = new CategoriaVeiculoServico();
                    customServico.setCategoriaVeiculo(catVeiculo);
                    customServico.setDuracao(request.duracao());
                    customServico.setPreco(request.preco());
                    customServico.setServico(servico);

                    return customServico;
                })
                .toList();

        catVeiculoServicoRepository.saveAll(listCustom);
        servicoCache.invalidarCache(lavaJatoId);
    }

    @Transactional
    public void atualizarCustomizacao(UUID lavaJatoId, UUID servicoId, UUID precoId, CategoriaVeiculoServicoRequest request) {
        atualizarCustomizacao(lavaJatoId, servicoId, precoId, request, null);
    }

    @Transactional
    public void atualizarCustomizacao(UUID lavaJatoId, UUID servicoId, UUID precoId, CategoriaVeiculoServicoRequest request, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        validarEObterServico(lavaJatoId, servicoId);

        CategoriaVeiculoServico customServico = catVeiculoServicoRepository.findById(precoId)
                .orElseThrow(() -> new ResourceNotFoundException("Customização de preço não encontrada com o id = " + precoId));

        if (!customServico.getServico().getId().equals(servicoId)) {
            throw new ResourceNotFoundException("Customização de preço não encontrada para o serviço informado.");
        }

        CategoriaVeiculo catVeiculo = buscarCategoriaVeiculoOuLancar(request.categoriaVeiculoId());

        customServico.setCategoriaVeiculo(catVeiculo);
        customServico.setDuracao(request.duracao());
        customServico.setPreco(request.preco());

        catVeiculoServicoRepository.save(customServico);
        servicoCache.invalidarCache(lavaJatoId);
    }

    @Transactional
    public void deletarCustomizacao(UUID lavaJatoId, UUID servicoId, UUID precoId) {
        deletarCustomizacao(lavaJatoId, servicoId, precoId, null);
    }

    @Transactional
    public void deletarCustomizacao(UUID lavaJatoId, UUID servicoId, UUID precoId, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        validarEObterServico(lavaJatoId, servicoId);

        CategoriaVeiculoServico customServico = catVeiculoServicoRepository.findById(precoId)
                .orElseThrow(() -> new ResourceNotFoundException("Customização de preço não encontrada com o id = " + precoId));

        if (!customServico.getServico().getId().equals(servicoId)) {
            throw new ResourceNotFoundException("Customização de preço não encontrada para o serviço informado.");
        }

        catVeiculoServicoRepository.delete(customServico);
        servicoCache.invalidarCache(lavaJatoId);
    }

    @Transactional
    public List<AvaliacaoResponse> buscarAvaliacoes(UUID lavaJatoId, UUID servicoId) {
        Servico servico = validarEObterServico(lavaJatoId, servicoId);

        List<Avaliacao> avaliacaos = avaliacaoRepository.findAllByServico(servico);

        return avaliacaos.stream()
                .map(AvaliacaoResponse::fromEntity)
                .toList();
    }

    public Page<AvaliacaoResponse> buscarAvaliacoes(UUID lavaJatoId, UUID servicoId, Integer page, Integer size) {
        return buscarAvaliacoesPaginadas(lavaJatoId, servicoId, page, size);
    }

    /**
     * Lista as avaliações de forma paginada, com as mesmas regras de
     * {@code GET /notificacoes}: página inicial 0 (negativa vira 0), tamanho
     * padrão {@value #TAMANHO_PADRAO_PAGINA} quando {@code size} não é
     * informado (ou é menor que 1) e tamanho máximo
     * {@value #TAMANHO_MAXIMO_PAGINA}.
     */
    @Transactional(readOnly = true)
    public Page<AvaliacaoResponse> buscarAvaliacoesPaginadas(
            UUID lavaJatoId, UUID servicoId, Integer page, Integer size) {
        Servico servico = validarEObterServico(lavaJatoId, servicoId);

        return avaliacaoRepository
                .findAllByServico(servico, paginar(page, size))
                .map(AvaliacaoResponse::fromEntity);
    }

    /**
     * Monta o {@link Pageable} com as regras de paginação da API:
     * página inicial 0 (valores negativos são normalizados), tamanho padrão
     * {@link #TAMANHO_PADRAO_PAGINA} e tamanho máximo {@link #TAMANHO_MAXIMO_PAGINA}.
     */
    private Pageable paginar(Integer page, Integer size) {
        int numeroPagina = page == null || page < 0 ? 0 : page;
        int tamanho = size == null || size < 1
                ? TAMANHO_PADRAO_PAGINA
                : Math.min(size, TAMANHO_MAXIMO_PAGINA);
        return PageRequest.of(numeroPagina, tamanho);
    }

    public void salvarAvaliacao(UUID lavaJatoId, UUID servicoId, AvaliacaoRequest request) {
        salvarAvaliacao(lavaJatoId, servicoId, request, null);
    }

    public void salvarAvaliacao(UUID lavaJatoId, UUID servicoId, AvaliacaoRequest request, UUID usuarioId) {
        Servico servico = validarEObterServico(lavaJatoId, servicoId);

        UUID clienteIdEfetivo = usuarioId != null ? usuarioId : request.clienteId();
        if (clienteIdEfetivo == null) {
            throw new ValidationException("O cliente autenticado é obrigatório para avaliar o serviço.");
        }

        Cliente cliente = buscarClienteOuLancar(clienteIdEfetivo);

        Boolean jaUsouServico = agendamentoRepository
                .existsAgendamentoConcluidoByServicoIdAndClienteId(servico.getId(), cliente.getId());

        if (!Boolean.TRUE.equals(jaUsouServico)) {
            throw new ValidationException(
                    "Não é possível um cliente avaliar um serviço o qual ainda não tenha usado");
        }

        Avaliacao avaliacao = new Avaliacao();
        avaliacao.setServico(servico);
        avaliacao.setCliente(cliente);
        avaliacao.setData(LocalDate.now());
        avaliacao.setNivelSatisfacao(request.nivelSatisfacao());
        avaliacao.setComentario(request.comentario());

        avaliacaoRepository.save(avaliacao);
    }

    public void apagarAvaliacao(UUID lavaJatoId, UUID servicoId, UUID avaliacaoId) {
        apagarAvaliacao(lavaJatoId, servicoId, avaliacaoId, null);
    }

    public void apagarAvaliacao(UUID lavaJatoId, UUID servicoId, UUID avaliacaoId, UUID usuarioId) {
        validarEObterServico(lavaJatoId, servicoId);
        Avaliacao avaliacao = validarEObterAvalicao(servicoId, avaliacaoId);

        if (usuarioId != null && (avaliacao.getCliente() == null
                || !usuarioId.equals(avaliacao.getCliente().getId()))) {
            throw new ValidationException("A avaliação informada não pertence ao usuário autenticado.");
        }

        avaliacaoRepository.delete(avaliacao);
    }

    // --- MÉTODOS AUXILIARES PRIVADOS ---

    private LavaJato buscarLavaJatoOuLancar(UUID lavaJatoId) {
        return lavaJatoRepository.findById(lavaJatoId)
                .orElseThrow(() -> new ResourceNotFoundException("Lava Jato não encontrado com o id = " + lavaJatoId));
    }

    private @NonNull CategoriaServico buscarCategoriaServicoOuLancar(UUID categoriaServicoId) {
        return categoriaServicoCache.get(categoriaServicoId, uuid ->
                catServicoRepository.findById(uuid)
                        .orElseThrow(() -> new ResourceNotFoundException("Categoria de serviço não encontrada com o id = " + uuid))
        );
    }

    private @NonNull CategoriaVeiculo buscarCategoriaVeiculoOuLancar(UUID categoriaVeiculoId) {
        return categoriaVeiculoCache.get(categoriaVeiculoId, uuid ->
                catVeiculoRepository.findById(uuid)
                        .orElseThrow(() -> new ResourceNotFoundException("Categoria de veiculo não encontrada com o id = " + uuid))
        );
    }

    private Servico validarEObterServico(UUID lavaJatoId, UUID servicoId) {
        LavaJato lavaJato = buscarLavaJatoOuLancar(lavaJatoId);

        Servico servico = servicoRepository.findById(servicoId)
                .orElseThrow(() -> new ResourceNotFoundException("Serviço não encontrado com o id = " + servicoId));

        if (Boolean.FALSE.equals(servicoRepository.existsByIdAndLavaJato(servicoId, lavaJato))) {
            throw new ResourceNotFoundException("Serviço não encontrado para o lava-jato informado.");
        }

        return servico;
    }

    private Cliente buscarClienteOuLancar(UUID id) {
        return clienteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente não encontrado com id = " + id));
    }

    private Avaliacao validarEObterAvalicao(UUID servicoId, UUID avaliacaoId) {
        Avaliacao avaliacao = avaliacaoRepository.findById(avaliacaoId)
                .orElseThrow(() -> new ResourceNotFoundException("Avaliação não encontrada com o id = " + avaliacaoId));

        if (!avaliacao.getServico().getId().equals(servicoId)){
            throw new ResourceNotFoundException("Avaliação não encontrada para o serviço informado.");
        }

        return avaliacao;
    }
}
