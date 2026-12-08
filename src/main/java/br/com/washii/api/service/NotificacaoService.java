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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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

    /**
     * Tamanho padrão da página quando o cliente não informa {@code size}.
     */
    static final int TAMANHO_PADRAO_PAGINA = 20;

    /**
     * Tamanho máximo da página; valores acima dele são normalizados para este limite.
     */
    static final int TAMANHO_MAXIMO_PAGINA = 100;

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
        return listarRecebidasPorCliente(clienteId, null, null);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorCliente(UUID clienteId, UUID usuarioId) {
        return listarRecebidasPorCliente(clienteId, usuarioId, null);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorCliente(UUID clienteId, UUID usuarioId, Boolean lida) {
        validarDono(clienteId, usuarioId);
        return notificacaoRepository
                .buscarPorCliente(clienteId, TipoUsuario.LAVA_JATO, lida)
                .stream()
                .map(NotificacaoResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<NotificacaoResponse> listarRecebidasPorClientePaginada(
            UUID clienteId, UUID usuarioId, Boolean lida, Integer page, Integer size) {
        validarDono(clienteId, usuarioId);
        return notificacaoRepository
                .buscarPorClientePaginado(clienteId, TipoUsuario.LAVA_JATO, lida, paginar(page, size))
                .map(NotificacaoResponse::fromEntity);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorLavaJato(UUID lavaJatoId) {
        return listarRecebidasPorLavaJato(lavaJatoId, null, null);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorLavaJato(UUID lavaJatoId, UUID usuarioId) {
        return listarRecebidasPorLavaJato(lavaJatoId, usuarioId, null);
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponse> listarRecebidasPorLavaJato(UUID lavaJatoId, UUID usuarioId, Boolean lida) {
        validarDono(lavaJatoId, usuarioId);
        return notificacaoRepository
                .buscarPorLavaJato(lavaJatoId, TipoUsuario.CLIENTE, lida)
                .stream()
                .map(NotificacaoResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<NotificacaoResponse> listarRecebidasPorLavaJatoPaginada(
            UUID lavaJatoId, UUID usuarioId, Boolean lida, Integer page, Integer size) {
        validarDono(lavaJatoId, usuarioId);
        return notificacaoRepository
                .buscarPorLavaJatoPaginado(lavaJatoId, TipoUsuario.CLIENTE, lida, paginar(page, size))
                .map(NotificacaoResponse::fromEntity);
    }

    private void validarDono(UUID idSolicitado, UUID usuarioId) {
        if (usuarioId != null && !idSolicitado.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo usuário autenticado.");
        }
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