package br.com.washii.api.service;

import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.model.Agendamento;
import br.com.washii.api.model.Notificacao;
import br.com.washii.api.model.TipoUsuario;
import br.com.washii.api.repository.AgendamentoRepository;
import br.com.washii.api.repository.NotificacaoRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
}
