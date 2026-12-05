package br.com.washii.api.service;

import br.com.washii.api.exception.BusinessException;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.model.*;
import br.com.washii.api.repository.*;
import br.com.washii.api.service.cache.ExpedienteRedisService;
import br.com.washii.api.service.cache.HorarioDisponivelRedisService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class AgendamentoServiceTest {

    private final AgendamentoRepository agendamentoRepository = mock(AgendamentoRepository.class);
    private final HorarioDisponivelRedisService horarioDisponivel = mock(HorarioDisponivelRedisService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);


    private final AgendamentoService service = new AgendamentoService(
            agendamentoRepository,
            mock(AgendamentoServicoRepository.class),
            mock(ClienteRepository.class),
            mock(LavaJatoRepository.class),
            mock(VeiculoRepository.class),
            mock(ServicoRepository.class),
            mock(CategoriaVeiculoServicoRepository.class),
            mock(LavaJatoService.class),
           eventPublisher,
            mock(ExpedienteRedisService.class),
            horarioDisponivel
    );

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
    private Agendamento criarAgendamento(UUID clienteId, StatusAgendamento status){
        Veiculo veiculo = new Veiculo();
        Cliente cliente = new Cliente();
        List<AgendamentoServico> agendamentoServicos = new ArrayList<>();
        Agendamento agendamento = new Agendamento();
        AgendamentoServico agendamentoServico = new AgendamentoServico();
        Servico servico = new Servico();
        LavaJato lavaJato = new LavaJato();
        lavaJato.setId(UUID.randomUUID());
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
        return agendamento;
    }

    @Test
    void naoDeveCancelarAgendamentoFeitoPorOutroCliente(){
        UUID clienteDono = UUID.randomUUID();
        Agendamento agendamento = criarAgendamento(clienteDono, StatusAgendamento.AGENDADO);
        UUID outroCliente = UUID.randomUUID();

        when(agendamentoRepository.findById(agendamento.getId())).thenReturn(Optional.of(agendamento));

        assertThatThrownBy(() -> service.cancelarPeloCliente(agendamento.getId(), outroCliente))
                .isInstanceOf(ValidationException.class)
                .hasMessage("O agendamento não pertence ao cliente autenticado.");
        assertThat(agendamento.getStatusAgendamento()).isEqualTo(StatusAgendamento.AGENDADO);
        verifyNoMoreInteractions(eventPublisher,horarioDisponivel);
    }
}
