package br.com.washii.api.service;

import br.com.washii.api.dto.VeiculoDTO;
import br.com.washii.api.dto.request.AtualizarClienteRequest;
import br.com.washii.api.dto.response.ClienteResponse;
import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.model.CategoriaVeiculo;
import br.com.washii.api.model.Cliente;
import br.com.washii.api.model.Veiculo;
import br.com.washii.api.repository.CategoriaVeiculoRepository;
import br.com.washii.api.repository.ClienteRepository;
import br.com.washii.api.repository.TelefoneRepository;
import br.com.washii.api.repository.UsuarioTelefoneRepository;
import br.com.washii.api.repository.VeiculoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ClienteServiceTest {

    private final ClienteRepository clienteRepository = mock(ClienteRepository.class);
    private final VeiculoRepository veiculoRepository = mock(VeiculoRepository.class);
    private final StorageProvider storageProvider = mock(StorageProvider.class);
    private final ClienteService clienteService = new ClienteService(
            clienteRepository,
            veiculoRepository,
            mock(CategoriaVeiculoRepository.class),
            mock(TelefoneRepository.class),
            mock(UsuarioTelefoneRepository.class),
            storageProvider
    );

    @Test
    void deveRetornarClienteQuandoAutenticadoForODono() {
        UUID id = UUID.randomUUID();
        Cliente cliente = new Cliente();
        cliente.setId(id);
        cliente.setPrimeiroNome("João");
        cliente.setSobreNome("Silva");
        cliente.setEmail("joao@email.com");

        when(clienteRepository.findById(id)).thenReturn(Optional.of(cliente));

        ClienteResponse response = clienteService.buscarPorId(id, id);

        assertEquals(id, response.id());
        assertEquals("João", response.primeiroNome());
        verify(clienteRepository).findById(id);
    }

    @Test
    void deveRejeitarBuscaDePerfilDeOutroCliente() {
        UUID clienteId = UUID.randomUUID();
        UUID outroUsuarioId = UUID.randomUUID();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> clienteService.buscarPorId(clienteId, outroUsuarioId)
        );

        assertEquals("A operação só pode ser realizada pelo cliente autenticado.", exception.getMessage());
        verifyNoInteractions(clienteRepository);
    }

    @Test
    void deveAtualizarPerfilQuandoAutenticadoForODono() {
        UUID id = UUID.randomUUID();
        Cliente cliente = new Cliente();
        cliente.setId(id);

        AtualizarClienteRequest request = mock(AtualizarClienteRequest.class);
        when(request.cidade()).thenReturn("São Paulo");
        when(request.estado()).thenReturn("SP");
        when(request.cpf()).thenReturn("12345678901");
        when(request.primeiroNome()).thenReturn("Maria");
        when(request.sobreNome()).thenReturn("Souza");
        when(request.telefone()).thenReturn(null);

        when(clienteRepository.findById(id)).thenReturn(Optional.of(cliente));

        ClienteResponse response = clienteService.atualizar(id, id, request);

        assertEquals("Maria", response.primeiroNome());
        assertEquals("São Paulo", cliente.getCidade());
        assertEquals("SP", cliente.getEstado());
        verify(clienteRepository).save(cliente);
    }

    @Test
    void deveRejeitarAtualizacaoDePerfilDeOutroCliente() {
        UUID clienteId = UUID.randomUUID();
        UUID outroUsuarioId = UUID.randomUUID();
        AtualizarClienteRequest request = mock(AtualizarClienteRequest.class);

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> clienteService.atualizar(clienteId, outroUsuarioId, request)
        );

        assertEquals("A operação só pode ser realizada pelo cliente autenticado.", exception.getMessage());
        verifyNoInteractions(clienteRepository);
    }

    @Test
    void deveRetornarVeiculoAoBuscarPorPlacaNormalizada() {
        Veiculo veiculo = criarVeiculo("BRA2E19");
        when(veiculoRepository.findByPlaca("BRA2E19")).thenReturn(Optional.of(veiculo));

        VeiculoDTO resultado = clienteService.buscarVeiculoPorPlaca("bra-2e19");

        assertEquals(new VeiculoDTO("BRA2E19", "Honda", "Sport", "Preta", "MOTO"), resultado);
        verify(veiculoRepository).findByPlaca("BRA2E19");
    }

    @Test
    void deveRejeitarPlacaEmFormatoInvalidoSemConsultarRepositorio() {
        assertThrows(ValidationException.class,
                () -> clienteService.buscarVeiculoPorPlaca("ABC123"));

        verifyNoInteractions(veiculoRepository);
    }

    @Test
    void deveInformarQuandoVeiculoNaoForEncontrado() {
        when(veiculoRepository.findByPlaca("BRA2E19")).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> clienteService.buscarVeiculoPorPlaca("BRA2E19")
        );

        assertEquals("Veículo não encontrado com a placa = BRA2E19", exception.getMessage());
        verify(veiculoRepository).findByPlaca("BRA2E19");
    }

    @Test
    void deveFazerUploadDaFotoDePerfilESalvarUrlNoCliente() {
        UUID id = UUID.randomUUID();
        Cliente cliente = new Cliente();
        cliente.setId(id);
        byte[] bytesImagem = new byte[]{1, 2, 3};
        MockMultipartFile arquivo = new MockMultipartFile("arquivo", "foto.png", "image/png", bytesImagem);
        String caminhoEsperado = "clientes/" + id + "/perfil.png";
        String urlEsperada = "https://projeto.supabase.co/storage/v1/object/public/fotos-perfil/" + caminhoEsperado;

        when(clienteRepository.findById(id)).thenReturn(Optional.of(cliente));
        when(storageProvider.upload(caminhoEsperado, bytesImagem, "image/png")).thenReturn(urlEsperada);

        String urlRetornada = clienteService.atualizarFotoPerfil(id, id, arquivo);

        assertEquals(urlEsperada, urlRetornada);
        assertEquals(urlEsperada, cliente.getFotoPerfil());
        verify(storageProvider).upload(caminhoEsperado, bytesImagem, "image/png");
        verify(clienteRepository).save(cliente);
    }

    @Test
    void deveRejeitarUploadDeFotoDePerfilDeOutroCliente() {
        UUID clienteId = UUID.randomUUID();
        UUID outroUsuarioId = UUID.randomUUID();
        MockMultipartFile arquivo = new MockMultipartFile("arquivo", "foto.png", "image/png", new byte[]{1, 2, 3});

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> clienteService.atualizarFotoPerfil(clienteId, outroUsuarioId, arquivo)
        );

        assertEquals("A operação só pode ser realizada pelo cliente autenticado.", exception.getMessage());
        verifyNoInteractions(clienteRepository, storageProvider);
    }

    @Test
    void deveRejeitarUploadDeFotoVaziaNoCliente() {
        UUID id = UUID.randomUUID();
        MockMultipartFile arquivoVazio = new MockMultipartFile("arquivo", "vazio.png", "image/png", new byte[0]);

        assertThrows(ValidationException.class,
                () -> clienteService.atualizarFotoPerfil(id, id, arquivoVazio));

        verifyNoInteractions(storageProvider);
    }

    @Test
    void deveRejeitarUploadDeFormatoInvalidoNoCliente() {
        UUID id = UUID.randomUUID();
        MockMultipartFile arquivoPdf = new MockMultipartFile("arquivo", "doc.pdf", "application/pdf", new byte[]{1, 2});

        assertThrows(ValidationException.class,
                () -> clienteService.atualizarFotoPerfil(id, id, arquivoPdf));

        verifyNoInteractions(storageProvider);
    }

    private Veiculo criarVeiculo(String placa) {
        CategoriaVeiculo categoria = new CategoriaVeiculo();
        categoria.setNome("MOTO");

        Veiculo veiculo = new Veiculo();
        veiculo.setPlaca(placa);
        veiculo.setMarca("Honda");
        veiculo.setModelo("Sport");
        veiculo.setCor("Preta");
        veiculo.setCategoriaVeiculo(categoria);
        return veiculo;
    }
}