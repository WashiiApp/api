package br.com.washii.api.service;

import br.com.washii.api.dto.response.NotificacaoResponse;
import br.com.washii.api.model.Agendamento;
import br.com.washii.api.model.Notificacao;
import br.com.washii.api.model.TipoUsuario;
import br.com.washii.api.repository.AgendamentoRepository;
import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.repository.NotificacaoRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificacaoService {

    private final NotificacaoRepository notificacaoRepository;
    private final AgendamentoRepository agendamentoRepository;

    @Transactional
    public void registrarNotificacao(UUID agendamentoId, TipoUsuario tipoUsuario,
                                     String titulo, String mensagem) {
        Agendamento agendamento = agendamentoRepository.findById(agendamentoId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Agendamento não encontrado com o id = " + agendamentoId));

        Notificacao notificacao = new Notificacao();
        notificacao.setAgendamento(agendamento);
        notificacao.setTipoRemetente(tipoUsuario);
        notificacao.setTitulo(titulo);
        notificacao.setMensagem(mensagem);
        notificacao.setData(LocalDate.now());
        notificacao.setHora(LocalTime.now());
        notificacao.setLida(false);

        notificacaoRepository.save(notificacao);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorCliente(UUID clienteId) {
        return listarRecebidasPorCliente(clienteId, null);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorCliente(UUID clienteId, UUID usuarioId) {
        if (usuarioId != null && !clienteId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo usuário autenticado.");
        }
        return notificacaoRepository
                .buscarPorCliente(clienteId, TipoUsuario.LAVA_JATO)
                .stream()
                .map(NotificacaoResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorLavaJato(UUID lavaJatoId) {
        return listarRecebidasPorLavaJato(lavaJatoId, null);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorLavaJato(UUID lavaJatoId, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo usuário autenticado.");
        }
        return notificacaoRepository
                .buscarPorLavaJato(lavaJatoId, TipoUsuario.CLIENTE)
                .stream()
                .map(NotificacaoResponse::fromEntity)
                .toList();
    }

    @Transactional
    public NotificacaoResponse marcarComoLida(UUID id) {
        return marcarComoLida(id, null);
    }

    @Transactional
    public NotificacaoResponse marcarComoLida(UUID id, UUID usuarioId) {
        Notificacao notificacao = notificacaoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Notificação não encontrada para o ID: " + id
                ));

        if (usuarioId != null) {
            Agendamento agendamento = notificacao.getAgendamento();
            boolean pertence = false;
            if (agendamento != null) {
                if (agendamento.getVeiculo() != null && agendamento.getVeiculo().getCliente() != null
                        && usuarioId.equals(agendamento.getVeiculo().getCliente().getId())) {
                    pertence = true;
                }
                if (!pertence && agendamento.getAgendamentoServicos() != null) {
                    pertence = agendamento.getAgendamentoServicos().stream()
                            .anyMatch(as -> as.getServico() != null && as.getServico().getLavaJato() != null
                                    && usuarioId.equals(as.getServico().getLavaJato().getId()));
                }
            }
            if (!pertence) {
                throw new ValidationException("A notificação informada não pertence ao usuário autenticado.");
            }
        }

        if (!notificacao.isLida()) {
            notificacao.setLida(true);
            notificacao = notificacaoRepository.save(notificacao);
        }

        return NotificacaoResponse.fromEntity(notificacao);
    }
}