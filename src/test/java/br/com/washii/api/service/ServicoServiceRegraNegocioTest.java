package br.com.washii.api.service;

import br.com.washii.api.dto.request.AvaliacaoRequest;
import br.com.washii.api.exception.ValidationException;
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
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * A regra "cliente ainda não usou o serviço" deve lançar ValidationException
 * (400) e não mais IllegalArgumentException, que caía no handler genérico e
 * respondia 500. Ver issue #107.
 */
class ServicoServiceRegraNegocioTest {

    private final ServicoRepository servicoRepository = mock(ServicoRepository.class);
    private final LavaJatoRepository lavaJatoRepository = mock(LavaJatoRepository.class);
    private final AvaliacaoRepository avaliacaoRepository = mock(AvaliacaoRepository.class);
    private final ClienteRepository clienteRepository = mock(ClienteRepository.class);
    private final AgendamentoRepository agendamentoRepository = mock(AgendamentoRepository.class);

    private final ServicoService service = new ServicoService(
            servicoRepository,
            mock(CategoriaServicoRepository.class),
            mock(CategoriaVeiculoRepository.class),
            mock(CategoriaVeiculoServicoRepository.class),
            lavaJatoRepository,
            avaliacaoRepository,
            clienteRepository,
            agendamentoRepository,
            mock(ServicoRedisService.class),
            Caffeine.newBuilder().build(),
            Caffeine.newBuilder().build()
    );

    @Test
    void clienteQueNaoUsouOServicoDeveReceberValidationException() {
        UUID lavaJatoId = UUID.randomUUID();
        UUID servicoId = UUID.randomUUID();
        UUID clienteId = UUID.randomUUID();

        LavaJato lavaJato = new LavaJato();
        lavaJato.setId(lavaJatoId);

        Servico servico = new Servico();
        servico.setId(servicoId);
        servico.setLavaJato(lavaJato);

        Cliente cliente = new Cliente();
        cliente.setId(clienteId);

        when(lavaJatoRepository.findById(lavaJatoId)).thenReturn(Optional.of(lavaJato));
        when(servicoRepository.findById(servicoId)).thenReturn(Optional.of(servico));
        when(servicoRepository.existsByIdAndLavaJato(servicoId, lavaJato)).thenReturn(true);
        when(clienteRepository.findById(clienteId)).thenReturn(Optional.of(cliente));
        when(agendamentoRepository.existsAgendamentoConcluidoByServicoIdAndClienteId(servicoId, clienteId))
                .thenReturn(false);

        AvaliacaoRequest request = new AvaliacaoRequest(clienteId, 5, "Serviço ainda não utilizado");

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.salvarAvaliacao(lavaJatoId, servicoId, request, clienteId)
        );

        assertTrue(exception.getMessage().contains("ainda não tenha usado"));
        verifyNoInteractions(avaliacaoRepository);
    }
}
