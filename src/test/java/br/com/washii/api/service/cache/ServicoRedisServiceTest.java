package br.com.washii.api.service.cache;

import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.repository.CategoriaVeiculoServicoRepository;
import br.com.washii.api.repository.LavaJatoRepository;
import br.com.washii.api.repository.ServicoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Lava-jato inexistente no cache de serviços deve lançar ResourceNotFoundException
 * (404) e não mais IllegalArgumentException, que respondia 500. Ver issue #107.
 */
class ServicoRedisServiceTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
    private final ServicoRepository servicoRepository = mock(ServicoRepository.class);
    private final LavaJatoRepository lavaJatoRepository = mock(LavaJatoRepository.class);
    private final CategoriaVeiculoServicoRepository categoriaVeiculoServicoRepository =
            mock(CategoriaVeiculoServicoRepository.class);

    private final ServicoRedisService service = new ServicoRedisService(
            redisTemplate,
            new ObjectMapper(),
            servicoRepository,
            lavaJatoRepository,
            categoriaVeiculoServicoRepository
    );

    @Test
    void lavaJatoInexistenteDeveLancarResourceNotFoundException() {
        UUID lavaJatoId = UUID.randomUUID();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(lavaJatoRepository.findById(lavaJatoId)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> service.buscarServicosPorLavaJato(lavaJatoId)
        );

        assertTrue(exception.getMessage().contains(lavaJatoId.toString()));
        verify(lavaJatoRepository).findById(lavaJatoId);
        verifyNoInteractions(servicoRepository);
    }
}
