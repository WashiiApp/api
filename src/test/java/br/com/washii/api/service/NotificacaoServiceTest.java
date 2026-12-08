package br.com.washii.api.service;

import br.com.washii.api.dto.response.NotificacaoResponse;
import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.model.Agendamento;
import br.com.washii.api.model.Notificacao;
import br.com.washii.api.model.TipoUsuario;
import br.com.washii.api.repository.AgendamentoRepository;
import br.com.washii.api.repository.NotificacaoRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificacaoServiceTest {

    private final NotificacaoRepository notificacaoRepository = mock(NotificacaoRepository.class);
    private final AgendamentoRepository agendamentoRepository = mock(AgendamentoRepository.class);
    private final NotificacaoService notificacaoService = new NotificacaoService(
            notificacaoRepository,
            agendamentoRepository
    );

    @Test
    void deveRejeitarNotificacaoQuandoAgendamentoNaoExiste() {
        UUID agendamentoId = UUID.randomUUID();
        when(agendamentoRepository.findById(agendamentoId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> notificacaoService.registrarNotificacao(
                        agendamentoId, TipoUsuario.CLIENTE, "Titulo", "Mensagem")
        );

        assertTrue(exception.getMessage().contains(agendamentoId.toString()));
        verify(agendamentoRepository).findById(agendamentoId);
        verify(agendamentoRepository, never()).getReferenceById(any());
        verify(notificacaoRepository, never()).save(any());
    }

    @Test
    void deveCarregarAgendamentoAntesDeSalvarNotificacao() {
        UUID agendamentoId = UUID.randomUUID();
        Agendamento agendamento = new Agendamento();
        agendamento.setId(agendamentoId);
        when(agendamentoRepository.findById(agendamentoId)).thenReturn(Optional.of(agendamento));

        notificacaoService.registrarNotificacao(
                agendamentoId, TipoUsuario.CLIENTE, "Titulo", "Mensagem");

        ArgumentCaptor<Notificacao> captor = ArgumentCaptor.forClass(Notificacao.class);
        verify(notificacaoRepository).save(captor.capture());
        assertSame(agendamento, captor.getValue().getAgendamento());
        verify(agendamentoRepository, never()).getReferenceById(any());
    }

    @Test
    void deveListarNoPadraoLegadoQuandoNaoInformarPaginacao() {
        UUID clienteId = UUID.randomUUID();
        Notificacao notificacao = new Notificacao();
        when(notificacaoRepository.buscarPorCliente(clienteId, TipoUsuario.LAVA_JATO, null))
                .thenReturn(List.of(notificacao));

        List<NotificacaoResponse> resposta =
                notificacaoService.listarRecebidasPorCliente(clienteId, clienteId, null);

        assertEquals(1, resposta.size());
        verify(notificacaoRepository).buscarPorCliente(clienteId, TipoUsuario.LAVA_JATO, null);
        verify(notificacaoRepository, never()).buscarPorClientePaginado(any(), any(), any(), any());
    }

    @Test
    void deveUsarTamanhoPadraoQuandoSizeNaoInformado() {
        UUID clienteId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorClientePaginado(
                eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        notificacaoService.listarRecebidasPorClientePaginada(clienteId, clienteId, null, 0, null);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificacaoRepository)
                .buscarPorClientePaginado(eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(NotificacaoService.TAMANHO_PADRAO_PAGINA, captor.getValue().getPageSize());
    }

    @Test
    void deveAceitarTamanhoMaximoExato() {
        UUID clienteId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorClientePaginado(
                eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        notificacaoService.listarRecebidasPorClientePaginada(
                clienteId, clienteId, null, 0, NotificacaoService.TAMANHO_MAXIMO_PAGINA);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificacaoRepository)
                .buscarPorClientePaginado(eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), captor.capture());
        assertEquals(NotificacaoService.TAMANHO_MAXIMO_PAGINA, captor.getValue().getPageSize());
    }

    @Test
    void deveNormalizarTamanhoAcimaDoMaximo() {
        UUID clienteId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorClientePaginado(
                eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        notificacaoService.listarRecebidasPorClientePaginada(clienteId, clienteId, null, 0, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificacaoRepository)
                .buscarPorClientePaginado(eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), captor.capture());
        assertEquals(NotificacaoService.TAMANHO_MAXIMO_PAGINA, captor.getValue().getPageSize());
    }

    @Test
    void deveNormalizarTamanhoNegativoEPageNegativa() {
        UUID clienteId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorClientePaginado(
                eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        notificacaoService.listarRecebidasPorClientePaginada(clienteId, clienteId, null, -3, -10);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificacaoRepository)
                .buscarPorClientePaginado(eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(NotificacaoService.TAMANHO_PADRAO_PAGINA, captor.getValue().getPageSize());
    }

    @Test
    void deveFiltrarPorStatusDeLeitura() {
        UUID clienteId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorCliente(clienteId, TipoUsuario.LAVA_JATO, true))
                .thenReturn(List.of());

        List<NotificacaoResponse> resposta =
                notificacaoService.listarRecebidasPorCliente(clienteId, clienteId, true);

        assertTrue(resposta.isEmpty());
        verify(notificacaoRepository).buscarPorCliente(clienteId, TipoUsuario.LAVA_JATO, true);
    }

    @Test
    void deveRetornarPaginaVaziaComMetadadosQuandoNaoHouverNotificacoes() {
        UUID clienteId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorClientePaginado(
                eq(clienteId), eq(TipoUsuario.LAVA_JATO), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        Page<NotificacaoResponse> pagina =
                notificacaoService.listarRecebidasPorClientePaginada(clienteId, clienteId, null, 0, 20);

        assertTrue(pagina.isEmpty());
        assertEquals(0, pagina.getTotalElements());
        assertEquals(0, pagina.getNumber());
    }

    @Test
    void devePaginarNotificacoesDoLavaJato() {
        UUID lavaJatoId = UUID.randomUUID();
        when(notificacaoRepository.buscarPorLavaJatoPaginado(
                eq(lavaJatoId), eq(TipoUsuario.CLIENTE), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        Page<NotificacaoResponse> pagina =
                notificacaoService.listarRecebidasPorLavaJatoPaginada(lavaJatoId, lavaJatoId, null, 1, 30);

        assertTrue(pagina.isEmpty());
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificacaoRepository)
                .buscarPorLavaJatoPaginado(eq(lavaJatoId), eq(TipoUsuario.CLIENTE), isNull(), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(30, captor.getValue().getPageSize());
    }

    @Test
    void deveRejeitarListagemPaginadaDeOutroUsuario() {
        UUID clienteId = UUID.randomUUID();
        UUID outroUsuarioId = UUID.randomUUID();

        assertThrows(ValidationException.class, () -> notificacaoService
                .listarRecebidasPorClientePaginada(clienteId, outroUsuarioId, null, 0, 20));

        verifyNoInteractions(notificacaoRepository);
    }
}
