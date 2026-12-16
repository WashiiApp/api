package br.com.washii.api.service;

import br.com.washii.api.dto.response.AvaliacaoResponse;
import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.model.Avaliacao;
import br.com.washii.api.model.Cliente;
import br.com.washii.api.model.LavaJato;
import br.com.washii.api.model.Servico;
import br.com.washii.api.repository.AgendamentoRepository;
import br.com.washii.api.repository.AvaliacaoRepository;
import br.com.washii.api.repository.CategoriaServicoRepository;
import br.com.washii.api.repository.CategoriaVeiculoRepository;
import br.com.washii.api.repository.CategoriaVeiculoServicoRepository;
import br.com.washii.api.repository.ClienteRepository;
import br.com.washii.api.repository.LavaJatoRepository;
import br.com.washii.api.repository.ServicoRepository;
import br.com.washii.api.service.cache.ServicoRedisService;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Paginação opt-in de {@code GET /lavajatos/{id}/servicos/{id}/avaliacoes}
 * (issue #120), no mesmo padrão de notificações (issue #106/PR #116):
 * sem page/size devolve a lista legada; com page/size devolve {@link Page}.
 */
class ServicoServiceAvaliacoesPaginacaoTest {

    private final ServicoRepository servicoRepository = mock(ServicoRepository.class);
    private final LavaJatoRepository lavaJatoRepository = mock(LavaJatoRepository.class);
    private final AvaliacaoRepository avaliacaoRepository = mock(AvaliacaoRepository.class);

    private final ServicoService service = new ServicoService(
            servicoRepository,
            mock(CategoriaServicoRepository.class),
            mock(CategoriaVeiculoRepository.class),
            mock(CategoriaVeiculoServicoRepository.class),
            lavaJatoRepository,
            avaliacaoRepository,
            mock(ClienteRepository.class),
            mock(AgendamentoRepository.class),
            mock(ServicoRedisService.class),
            Caffeine.newBuilder().build(),
            Caffeine.newBuilder().build()
    );

    private UUID lavaJatoId;
    private UUID servicoId;
    private Servico servico;

    @BeforeEach
    void setUp() {
        lavaJatoId = UUID.randomUUID();
        servicoId = UUID.randomUUID();

        LavaJato lavaJato = new LavaJato();
        lavaJato.setId(lavaJatoId);

        servico = new Servico();
        servico.setId(servicoId);
        servico.setLavaJato(lavaJato);

        when(lavaJatoRepository.findById(lavaJatoId)).thenReturn(Optional.of(lavaJato));
        when(servicoRepository.findById(servicoId)).thenReturn(Optional.of(servico));
        when(servicoRepository.existsByIdAndLavaJato(servicoId, lavaJato)).thenReturn(true);
    }

    private Avaliacao avaliacao() {
        Cliente cliente = new Cliente();
        cliente.setId(UUID.randomUUID());

        Avaliacao avaliacao = new Avaliacao();
        avaliacao.setId(UUID.randomUUID());
        avaliacao.setCliente(cliente);
        avaliacao.setServico(servico);
        avaliacao.setData(LocalDate.now());
        avaliacao.setNivelSatisfacao(5);
        avaliacao.setComentario("Ótimo serviço");
        return avaliacao;
    }

    @Test
    void deveListarNoPadraoLegadoQuandoNaoInformarPaginacao() {
        Avaliacao avaliacao = avaliacao();
        when(avaliacaoRepository.findAllByServico(servico)).thenReturn(List.of(avaliacao));

        List<AvaliacaoResponse> resposta = service.buscarAvaliacoes(lavaJatoId, servicoId);

        assertEquals(1, resposta.size());
        assertEquals(avaliacao.getId(), resposta.get(0).id());
        verify(avaliacaoRepository).findAllByServico(servico);
        verify(avaliacaoRepository, never()).findAllByServico(eq(servico), any(Pageable.class));
    }

    @Test
    void devePaginarAvaliacoesComMetadados() {
        Avaliacao avaliacao = avaliacao();
        Page<Avaliacao> paginaRepo = new PageImpl<>(
                List.of(avaliacao), PageRequest.of(1, 30), 65);
        when(avaliacaoRepository.findAllByServico(eq(servico), any(Pageable.class)))
                .thenReturn(paginaRepo);

        Page<AvaliacaoResponse> pagina =
                service.buscarAvaliacoesPaginadas(lavaJatoId, servicoId, 1, 30);

        assertEquals(1, pagina.getContent().size());
        assertEquals(avaliacao.getId(), pagina.getContent().get(0).id());
        assertEquals(65, pagina.getTotalElements());
        assertEquals(3, pagina.getTotalPages());
        assertEquals(1, pagina.getNumber());
        assertEquals(30, pagina.getSize());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(avaliacaoRepository).findAllByServico(eq(servico), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(30, captor.getValue().getPageSize());
    }

    @Test
    void deveUsarTamanhoPadraoQuandoSizeNaoInformado() {
        when(avaliacaoRepository.findAllByServico(eq(servico), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.buscarAvaliacoesPaginadas(lavaJatoId, servicoId, 0, null);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(avaliacaoRepository).findAllByServico(eq(servico), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(ServicoService.TAMANHO_PADRAO_PAGINA, captor.getValue().getPageSize());
        assertEquals(20, ServicoService.TAMANHO_PADRAO_PAGINA);
    }

    @Test
    void deveAceitarTamanhoMaximoExato() {
        when(avaliacaoRepository.findAllByServico(eq(servico), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.buscarAvaliacoesPaginadas(
                lavaJatoId, servicoId, 0, ServicoService.TAMANHO_MAXIMO_PAGINA);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(avaliacaoRepository).findAllByServico(eq(servico), captor.capture());
        assertEquals(ServicoService.TAMANHO_MAXIMO_PAGINA, captor.getValue().getPageSize());
        assertEquals(100, ServicoService.TAMANHO_MAXIMO_PAGINA);
    }

    @Test
    void deveNormalizarTamanhoAcimaDoMaximo() {
        when(avaliacaoRepository.findAllByServico(eq(servico), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.buscarAvaliacoesPaginadas(lavaJatoId, servicoId, 0, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(avaliacaoRepository).findAllByServico(eq(servico), captor.capture());
        assertEquals(ServicoService.TAMANHO_MAXIMO_PAGINA, captor.getValue().getPageSize());
    }

    @Test
    void deveNormalizarTamanhoNegativoEPageNegativa() {
        when(avaliacaoRepository.findAllByServico(eq(servico), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.buscarAvaliacoesPaginadas(lavaJatoId, servicoId, -3, -10);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(avaliacaoRepository).findAllByServico(eq(servico), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(ServicoService.TAMANHO_PADRAO_PAGINA, captor.getValue().getPageSize());
    }

    @Test
    void deveRetornarPaginaVaziaComMetadadosQuandoNaoHouverAvaliacoes() {
        when(avaliacaoRepository.findAllByServico(eq(servico), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        Page<AvaliacaoResponse> pagina =
                service.buscarAvaliacoesPaginadas(lavaJatoId, servicoId, 0, 20);

        assertTrue(pagina.isEmpty());
        assertEquals(0, pagina.getTotalElements());
        assertEquals(0, pagina.getTotalPages());
        assertEquals(0, pagina.getNumber());
        assertEquals(20, pagina.getSize());
    }

    @Test
    void deveManterValidacaoDoServicoNoModoPaginado() {
        when(servicoRepository.existsByIdAndLavaJato(eq(servicoId), any()))
                .thenReturn(false);

        assertThrows(ResourceNotFoundException.class,
                () -> service.buscarAvaliacoesPaginadas(lavaJatoId, servicoId, 0, 20));

        verifyNoInteractions(avaliacaoRepository);
    }
}
