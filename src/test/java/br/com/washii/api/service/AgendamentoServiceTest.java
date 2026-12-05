package br.com.washii.api.service;

import br.com.washii.api.events.AgendamentoStatusAlteradoEvent;
import br.com.washii.api.exception.BusinessException;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.model.*;
import br.com.washii.api.repository.*;
import br.com.washii.api.service.cache.ExpedienteRedisService;
import br.com.washii.api.service.cache.HorarioDisponivelRedisService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AgendamentoServiceTest {

    private final AgendamentoRepository agendamentoRepository = mock(AgendamentoRepository.class);
    private final HorarioDisponivelRedisService horarioDisponivelCache = mock(HorarioDisponivelRedisService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final AgendamentoServicoRepository agendamentoServicoRepository = mock(AgendamentoServicoRepository.class);


    private final AgendamentoService service = new AgendamentoService(
            agendamentoRepository,
            agendamentoServicoRepository,
            mock(ClienteRepository.class),
            mock(LavaJatoRepository.class),
            mock(VeiculoRepository.class),
            mock(ServicoRepository.class),
            mock(CategoriaVeiculoServicoRepository.class),
            mock(LavaJatoService.class),
            eventPublisher,
            mock(ExpedienteRedisService.class),
            horarioDisponivelCache
    );
    private Agendamento criarAgendamento(UUID clienteId,UUID lavaJatoId, StatusAgendamento status){
        Veiculo veiculo = new Veiculo();
        Cliente cliente = new Cliente();
        List<AgendamentoServico> agendamentoServicos = new ArrayList<>();
        Agendamento agendamento = new Agendamento();
        AgendamentoServico agendamentoServico = new AgendamentoServico();
        Servico servico = new Servico();
        LavaJato lavaJato = new LavaJato();
        lavaJato.setId(lavaJatoId);
        lavaJato.setNomeFantasia("Fantasia");
        servico.setLavaJato(lavaJato);
        agendamentoServico.setServico(servico);
        agendamentoServicos.add(agendamentoServico);
        cliente.setId(clienteId);
        veiculo.setCliente(cliente);
        agendamento.setVeiculo(veiculo);
        agendamento.setStatusAgendamento(status);
        agendamento.setId(UUID.randomUUID());
        agendamento.setAgendamentoServicos(agendamentoServicos);
        agendamento.setData(LocalDate.of(2027,1,1));
        return agendamento;
    }
    private void prepararRepositoriosParaAtualizarStatus(Agendamento agendamento){
        when(agendamentoRepository.findById(agendamento.getId())).thenReturn(Optional.of(agendamento));
        when(agendamentoServicoRepository.findByAgendamento(agendamento)).thenReturn(agendamento.getAgendamentoServicos());
    }

    @Test
    void naoDeveCancelarAgendamentoConcluidoPeloCliente() {
        UUID agendamentoId = UUID.randomUUID();
        UUID clienteId = UUID.randomUUID();
        Cliente cliente = new Cliente();
        cliente.setId(clienteId);
        Veiculo veiculo = new Veiculo();
        veiculo.setCliente(cliente);
        Agendamento agendamento = new Agendamento();
        agendamento.setVeiculo(veiculo);
        agendamento.setStatusAgendamento(StatusAgendamento.CONCLUIDO);
        when(agendamentoRepository.findById(agendamentoId)).thenReturn(Optional.of(agendamento));

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> service.cancelarPeloCliente(agendamentoId, clienteId)
        );

        assertEquals("Agendamentos concluídos não podem ser cancelados.", exception.getMessage());
        assertEquals(StatusAgendamento.CONCLUIDO, agendamento.getStatusAgendamento());
        verify(agendamentoRepository).findById(agendamentoId);
        verifyNoMoreInteractions(agendamentoRepository);
    }

    @Test
    void naoDeveCancelarAgendamentoFeitoPorOutroCliente(){
        UUID clienteDono = UUID.randomUUID();
        Agendamento agendamento = criarAgendamento(clienteDono,UUID.randomUUID(), StatusAgendamento.AGENDADO);
        UUID outroCliente = UUID.randomUUID();
        when(agendamentoRepository.findById(agendamento.getId())).thenReturn(Optional.of(agendamento));
        assertThatThrownBy(() -> service.cancelarPeloCliente(agendamento.getId(), outroCliente))
                .isExactlyInstanceOf(ValidationException.class)
                .hasMessage("O agendamento não pertence ao cliente autenticado.");
        assertThat(agendamento.getStatusAgendamento()).isEqualTo(StatusAgendamento.AGENDADO);
        verifyNoInteractions(eventPublisher, horarioDisponivelCache);
    }
    @Test
    void naoDeveAtualizarStatusSemVinculoComLavaJato(){
        UUID clienteId = UUID.randomUUID();
        UUID lavaJatoDonoId = UUID.randomUUID();
        UUID lavaJatoIntrusoId = UUID.randomUUID();
        Agendamento agendamento = criarAgendamento(clienteId,lavaJatoDonoId,StatusAgendamento.AGENDADO);
        prepararRepositoriosParaAtualizarStatus(agendamento);
        assertThatThrownBy(() -> service.atualizarStatus(agendamento.getId(),lavaJatoIntrusoId,StatusAgendamento.CANCELADO))
                .isExactlyInstanceOf(ValidationException.class)
                .hasMessage("O agendamento não pertence ao lava-jato autenticado.");
        assertThat(agendamento.getStatusAgendamento()).isEqualTo(StatusAgendamento.AGENDADO);
        verifyNoInteractions(eventPublisher, horarioDisponivelCache);
    }
    @Test
    void naoDeveAtualizarStatusParaAgendado(){
        UUID clienteId = UUID.randomUUID();
        UUID lavaJatoId = UUID.randomUUID();
        Agendamento agendamento= criarAgendamento(clienteId,lavaJatoId,StatusAgendamento.AGENDADO);
        prepararRepositoriosParaAtualizarStatus(agendamento);
        assertThatThrownBy(() -> service.atualizarStatus(agendamento.getId(),lavaJatoId,StatusAgendamento.AGENDADO))
                .isExactlyInstanceOf(ValidationException.class)
                .hasMessage("O status AGENDADO é atribuído somente na criação.");
        verifyNoInteractions(eventPublisher, horarioDisponivelCache);
    }
    @Test
    void naoDeveAtualizarStatusConcluidoParaCancelado(){
        UUID clienteId = UUID.randomUUID();
        UUID lavaJatoId = UUID.randomUUID();
        Agendamento agendamento = criarAgendamento(clienteId,lavaJatoId,StatusAgendamento.CONCLUIDO);
        prepararRepositoriosParaAtualizarStatus(agendamento);
        assertThatThrownBy(() -> service.atualizarStatus(agendamento.getId(),lavaJatoId,StatusAgendamento.CANCELADO))
                .isExactlyInstanceOf(BusinessException.class)
                .hasMessage("Transição de status não permitida.");
        assertThat(agendamento.getStatusAgendamento()).isEqualTo(StatusAgendamento.CONCLUIDO);
        verifyNoInteractions(eventPublisher, horarioDisponivelCache);
    }
    @Test
    void deveAtualizarStatusComSucesso(){
        UUID clienteId = UUID.randomUUID();
        UUID lavaJatoId = UUID.randomUUID();
        Agendamento agendamento = criarAgendamento(clienteId,lavaJatoId, StatusAgendamento.AGENDADO);
        prepararRepositoriosParaAtualizarStatus(agendamento);
        ArgumentCaptor<AgendamentoStatusAlteradoEvent> captor =
                ArgumentCaptor.forClass(AgendamentoStatusAlteradoEvent.class);

        service.atualizarStatus(agendamento.getId(),lavaJatoId,StatusAgendamento.CONCLUIDO);

        verify(horarioDisponivelCache).invalidarCache(lavaJatoId,agendamento.getData());
        verify(eventPublisher).publishEvent(captor.capture());

        AgendamentoStatusAlteradoEvent evento = captor.getValue();

        assertThat(agendamento.getStatusAgendamento()).isEqualTo(StatusAgendamento.CONCLUIDO);
        assertThat(evento.novoStatus()).isEqualTo(StatusAgendamento.CONCLUIDO);
        assertThat(evento.statusAnterior()).isEqualTo(StatusAgendamento.AGENDADO);
        assertThat(evento.agendamentoId()).isEqualTo(agendamento.getId());
        assertThat(evento.lavaJatoId()).isEqualTo(lavaJatoId);
        assertThat(evento.clienteId()).isEqualTo(clienteId);
        assertThat(evento.nomeLavaJato()).isEqualTo("Fantasia");
        verifyNoMoreInteractions(eventPublisher, horarioDisponivelCache);
    }

}
