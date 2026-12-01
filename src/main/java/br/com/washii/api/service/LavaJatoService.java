package br.com.washii.api.service;

import br.com.washii.api.dto.request.AtualizacaoLavaJatoRequest;
import br.com.washii.api.dto.response.LavaJatoResponse;
import br.com.washii.api.dto.request.ExpedienteRequest;
import br.com.washii.api.dto.response.ExpedienteResponse;
import br.com.washii.api.exception.BusinessException;
import br.com.washii.api.exception.ResourceNotFoundException;
import br.com.washii.api.exception.ValidationException;
import br.com.washii.api.dto.response.LavaJatoProximoResponse;
import br.com.washii.api.model.Disponibilidade;
import br.com.washii.api.model.DiasSemana;
import br.com.washii.api.model.LavaJato;
import br.com.washii.api.model.Telefone;
import br.com.washii.api.model.Usuario;
import br.com.washii.api.model.UsuarioTelefone;
import br.com.washii.api.repository.DisponibilidadeRepository;
import br.com.washii.api.repository.DiasSemanaRepository;
import br.com.washii.api.repository.LavaJatoRepository;
import br.com.washii.api.repository.TelefoneRepository;
import br.com.washii.api.repository.UsuarioTelefoneRepository;
import br.com.washii.api.service.cache.ExpedienteRedisService;
import br.com.washii.api.service.cache.HorarioDisponivelRedisService;
import br.com.washii.api.service.cache.LavaJatoRedisService;
import com.github.benmanes.caffeine.cache.Cache;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import br.com.washii.api.dto.response.HorariosDisponiveisResponse;
import br.com.washii.api.model.Agendamento;
import br.com.washii.api.model.CategoriaVeiculo;
import br.com.washii.api.model.CategoriaVeiculoServico;
import br.com.washii.api.model.Servico;
import br.com.washii.api.model.StatusAgendamento;
import br.com.washii.api.repository.AgendamentoRepository;
import br.com.washii.api.repository.CategoriaVeiculoRepository;
import br.com.washii.api.repository.CategoriaVeiculoServicoRepository;
import br.com.washii.api.repository.ServicoRepository;

import java.io.IOException;
import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class LavaJatoService {

    private static final List<String> TIPOS_IMAGEM_PERMITIDOS = List.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private final LavaJatoRepository lavaJatoRepository;
    private final DisponibilidadeRepository disponibilidadeRepository;
    private final DiasSemanaRepository diasSemanaRepository;
    private final TelefoneRepository telefoneRepository;
    private final UsuarioTelefoneRepository usuarioTelefoneRepository;
    private final StorageProvider storageProvider;

    private static final int INTERVALO_SUGESTOES_MINUTOS = 30;
    private static final ZoneId ZONA_HORARIA = ZoneId.of("America/Sao_Paulo");

    private final AgendamentoRepository agendamentoRepository;
    private final ServicoRepository servicoRepository;
    private final CategoriaVeiculoRepository categoriaVeiculoRepository;
    private final CategoriaVeiculoServicoRepository categoriaVeiculoServicoRepository;

    // Serviço de cache Redis manual para expedientes
    private final LavaJatoRedisService lavaJatoCache;
    private final ExpedienteRedisService expedienteCache;
    private final HorarioDisponivelRedisService horarioDisponivelCache;

    // Cache local (Caffeine)
    private final Cache<UUID, DiasSemana> diasSemanaCache;
    private final Cache<UUID, CategoriaVeiculo> categoriaVeiculoCache;

    // Gestão cadastral do sistema
    @Transactional(readOnly = true)
    public LavaJatoResponse buscarPorId(UUID id){
        return lavaJatoCache.buscarPorId(id);
    }

    @Transactional(readOnly = true)
    public List<LavaJatoProximoResponse> buscarProximos(
            double latitude,
            double longitude,
            double raioKm,
            int limite
    ) {
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new ValidationException("Informe coordenadas válidas (latitude entre -90 e 90 e longitude entre -180 e 180).");
        }
        if (!Double.isFinite(raioKm) || raioKm <= 0 || raioKm > 100) {
            throw new ValidationException("O raio deve ser maior que zero e não pode ultrapassar 100 km.");
        }
        if (limite < 1 || limite > 100) {
            throw new ValidationException("O limite deve estar entre 1 e 100 estabelecimentos.");
        }

        List<LavaJatoRepository.LavaJatoProximidade> proximidades =
                lavaJatoRepository.buscarIdsProximos(latitude, longitude, raioKm * 1_000, limite);
        var lavaJatosPorId = lavaJatoRepository.findAllById(
                        proximidades.stream().map(LavaJatoRepository.LavaJatoProximidade::getId).toList())
                .stream()
                .collect(java.util.stream.Collectors.toMap(LavaJato::getId, lavaJato -> lavaJato));

        return proximidades.stream()
                .map(proximidade -> new LavaJatoProximoResponse(
                        LavaJatoResponse.fromEntity(lavaJatosPorId.get(proximidade.getId())),
                        proximidade.getDistanciaMetros()
                ))
                .toList();
    }

    @Transactional
    public void atualizar(UUID id, AtualizacaoLavaJatoRequest request) {
        atualizar(id, request, null);
    }

    @Transactional
    public void atualizar(UUID id, AtualizacaoLavaJatoRequest request, UUID usuarioId) {
        if (usuarioId != null && !id.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        LavaJato lavaJato = buscarLavaJato(id);

        if (request.fotoPerfil() != null) {
            lavaJato.setFotoPerfil(request.fotoPerfil());
        }
        lavaJato.setRazaoSocial(request.razaoSocial());
        lavaJato.setNomeFantasia(request.nomeFantasia());
        lavaJato.setFluxoSimultaneo(request.fluxoSimultaneo());
        lavaJato.setCnpj(request.cnpj());
        lavaJato.setCidade(request.cidade());
        lavaJato.setEstado(request.estado());
        lavaJato.setLogradouro(request.logradouro());
        lavaJato.setNumero(request.numero());
        lavaJato.setBairro(request.bairro());
        lavaJato.setCep(request.cep());

        if (request.telefone() != null && !request.telefone().isBlank()) {
            atualizarTelefone(lavaJato, request.telefone());
        }

        if (request.latitude() != null && request.longitude() != null) {
            GeometryFactory geometryFactory = new GeometryFactory(
                    new PrecisionModel(),
                    4326
            );

            Point point = geometryFactory.createPoint(
                    new Coordinate(request.longitude(), request.latitude())
            );

            lavaJato.setCoordenadas(point);
        }

        lavaJatoRepository.save(lavaJato);

        // Invalida cache
        lavaJatoCache.invalidarCache(id);
    }

    @Transactional
    public String atualizarFotoPerfil(UUID id, MultipartFile arquivo) {
        return atualizarFotoPerfil(id, arquivo, null);
    }

    @Transactional
    public String atualizarFotoPerfil(UUID id, MultipartFile arquivo, UUID usuarioId) {
        if (usuarioId != null && !id.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        if (arquivo == null || arquivo.isEmpty()) {
            throw new ValidationException("Selecione uma imagem válida.");
        }

        String contentType = arquivo.getContentType();
        if (contentType == null || !TIPOS_IMAGEM_PERMITIDOS.contains(contentType)) {
            throw new ValidationException("Formato de imagem inválido. Envie JPEG, PNG ou WEBP.");
        }

        LavaJato lavaJato = buscarLavaJato(id);

        String extensao = switch (contentType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };

        String caminhoArquivo = "lavajatos/" + id + "/perfil" + extensao;

        try {
            String urlPublica = storageProvider.upload(caminhoArquivo, arquivo.getBytes(), contentType);
            lavaJato.setFotoPerfil(urlPublica);
            lavaJatoRepository.save(lavaJato);
            lavaJatoCache.invalidarCache(id);
            return urlPublica;
        } catch (IOException e) {
            throw new BusinessException("Erro ao ler o conteúdo da imagem enviada.");
        }
    }

    private void atualizarTelefone(Usuario usuario, String telefoneRaw) {
        if (telefoneRaw == null || telefoneRaw.isBlank()) {
            return;
        }

        String digitos = telefoneRaw.replaceAll("\\D", "");
        if (digitos.length() < 10 || digitos.length() > 11) {
            return;
        }

        String ddd = digitos.substring(0, 2);
        String numero = digitos.substring(2);

        Telefone telefone = telefoneRepository.findByDddAndNumero(ddd, numero)
                .orElseGet(() -> telefoneRepository.save(new Telefone(ddd, numero)));

        UsuarioTelefone usuarioTelefone = usuarioTelefoneRepository.findFirstByUsuario(usuario)
                .orElseGet(() -> new UsuarioTelefone(usuario, telefone));

        usuarioTelefone.setTelefone(telefone);
        usuarioTelefoneRepository.save(usuarioTelefone);

        if (usuario.getTelefones() != null) {
            usuario.getTelefones().clear();
            usuario.getTelefones().add(usuarioTelefone);
        }

        lavaJatoCache.invalidarCache(usuario.getId());
    }

    @Transactional
    public void deletar(UUID id) {
        deletar(id, null);
    }

    @Transactional
    public void deletar(UUID id, UUID usuarioId) {
        if (usuarioId != null && !id.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        LavaJato lavaJato = buscarLavaJato(id);
        lavaJato.setAtivo(false);
        lavaJatoRepository.save(lavaJato);

        lavaJatoCache.invalidarCache(id);
    }

    // Expediente
    @Transactional
    public List<ExpedienteResponse> cadastrarExpediente(UUID lavaJatoId, List<ExpedienteRequest> expediente) {
        return cadastrarExpediente(lavaJatoId, expediente, null);
    }

    @Transactional
    public List<ExpedienteResponse> cadastrarExpediente(UUID lavaJatoId, List<ExpedienteRequest> expediente, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        LavaJato lavaJato = buscarLavaJato(lavaJatoId);
        List<Disponibilidade> disponibilidades = expediente.stream()
                .map(item -> criarDisponibilidade(lavaJato, item))
                .toList();

        List<ExpedienteResponse> response = disponibilidadeRepository.saveAll(disponibilidades).stream()
                .map(ExpedienteResponse::fromEntity)
                .toList();

        expedienteCache.invalidarCache(lavaJatoId);
        return response;
    }

    @Transactional(readOnly = true)
    public List<ExpedienteResponse> buscarExpediente(UUID lavaJatoId) {
        return expedienteCache.buscarExpediente(lavaJatoId);
    }

    @Transactional
    public List<ExpedienteResponse> atualizarExpediente(UUID lavaJatoId, List<ExpedienteRequest> expediente) {
        return atualizarExpediente(lavaJatoId, expediente, null);
    }

    @Transactional
    public List<ExpedienteResponse> atualizarExpediente(UUID lavaJatoId, List<ExpedienteRequest> expediente, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        LavaJato lavaJato = buscarLavaJato(lavaJatoId);
        List<Disponibilidade> disponibilidades = expediente.stream()
                .map(item -> criarDisponibilidade(lavaJato, item))
                .toList();

        disponibilidadeRepository.deleteAllByLavaJato_Id(lavaJatoId);
        List<ExpedienteResponse> response = disponibilidadeRepository.saveAll(disponibilidades).stream()
                .map(ExpedienteResponse::fromEntity)
                .toList();

        expedienteCache.invalidarCache(lavaJatoId);
        return response;
    }

    @Transactional
    public void removerExpediente(UUID lavaJatoId, UUID expedienteId) {
        removerExpediente(lavaJatoId, expedienteId, null);
    }

    @Transactional
    public void removerExpediente(UUID lavaJatoId, UUID expedienteId, UUID usuarioId) {
        if (usuarioId != null && !lavaJatoId.equals(usuarioId)) {
            throw new ValidationException("A operação só pode ser executada pelo lava-jato autenticado.");
        }

        Disponibilidade disponibilidade = disponibilidadeRepository.findByIdAndLavaJato_Id(expedienteId, lavaJatoId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Expediente não encontrado para o estabelecimento informado."));
        disponibilidadeRepository.delete(disponibilidade);
        expedienteCache.invalidarCache(lavaJatoId);
    }

    // Operacionais e Consultas
    @Transactional(readOnly = true)
    public HorariosDisponiveisResponse buscarHorariosDisponiveis(
            UUID lavaJatoId,
            LocalDate data,
            List<UUID> servicoIds,
            UUID categoriaVeiculoId
    ) {
        if (data == null) data = LocalDate.now();
        final LocalDate dataConsulta = data;

        if (dataConsulta.isBefore(LocalDate.now(ZONA_HORARIA))) {
            throw new ValidationException("A data consultada não pode estar no passado.");
        }

        // Verifica primeiro no cache ou calcula
        return horarioDisponivelCache.buscarOuCalcular(
                lavaJatoId,
                dataConsulta,
                () -> calcularHorariosDisponiveis(lavaJatoId, dataConsulta, servicoIds, categoriaVeiculoId)
        );
    }

    // ----------- Métodos Auxiliares -------------

    private HorariosDisponiveisResponse calcularHorariosDisponiveis(
            UUID lavaJatoId,
            LocalDate dataConsulta,
            List<UUID> servicoIds,
            UUID categoriaVeiculoId
    ) {
        LavaJato lavaJato = buscarLavaJato(lavaJatoId);

        if (servicoIds == null || servicoIds.isEmpty()) {
            throw new ValidationException("Informe pelo menos um serviço.");
        }

        if (new HashSet<>(servicoIds).size() != servicoIds.size()) {
            throw new ValidationException("Não informe serviços duplicados.");
        }

        CategoriaVeiculo categoria = buscarCategoriaVeiculoOuLancar(categoriaVeiculoId);

        List<Servico> servicos = servicoRepository.findAllById(servicoIds);

        if (servicos.size() != servicoIds.size()) {
            throw new ResourceNotFoundException(
                    "Um ou mais serviços não foram encontrados ou estão inativos."
            );
        }

        long duracaoTotalMinutos = 0;

        for (Servico servico : servicos) {
            if (servico.getLavaJato() == null
                    || !Objects.equals(servico.getLavaJato().getId(), lavaJatoId)) {
                throw new ValidationException(
                        "Todos os serviços devem pertencer ao lava-jato informado."
                );
            }

            CategoriaVeiculoServico precoTempo =
                    categoriaVeiculoServicoRepository
                            .findByCategoriaVeiculoAndServico(categoria, servico)
                            .orElseThrow(() -> new ValidationException(
                                    "Há serviço indisponível para a categoria deste veículo."
                            ));

            duracaoTotalMinutos = Math.addExact(
                    duracaoTotalMinutos,
                    Duration.between(
                            LocalTime.MIDNIGHT,
                            precoTempo.getDuracao()
                    ).toMinutes()
            );
        }

        if (duracaoTotalMinutos < 1 || duracaoTotalMinutos >= 24 * 60) {
            throw new ValidationException("A duração total calculada é inválida.");
        }

        String diaCurto = nomeCurto(dataConsulta.getDayOfWeek());

        List<Disponibilidade> expedientesDoDia =
                disponibilidadeRepository
                        .findAllByLavaJato_IdOrderByDiasSemana_Id(lavaJatoId)
                        .stream()
                        .filter(expediente ->
                                normalizar(expediente.getDiasSemana().getNomeCurto())
                                        .equals(normalizar(diaCurto)))
                        .toList();

        List<Agendamento> agendamentos =
                agendamentoRepository.buscarAgendamentosAtivosDoLavaJatoNaData(
                        lavaJatoId,
                        dataConsulta,
                        StatusAgendamento.AGENDADO
                );

        List<LocalTime> horarios = new ArrayList<>();
        LocalDateTime agora = LocalDateTime.now(ZONA_HORARIA);

        for (Disponibilidade expediente : expedientesDoDia) {
            LocalTime ultimoInicio = expediente.getHrTermino()
                    .minusMinutes(duracaoTotalMinutos);

            for (LocalTime inicio = expediente.getHrInicio();
                 !inicio.isAfter(ultimoInicio);
                 inicio = inicio.plusMinutes(INTERVALO_SUGESTOES_MINUTOS)) {

                LocalDateTime inicioAtendimento = dataConsulta.atTime(inicio);
                LocalDateTime fimAtendimento =
                        inicioAtendimento.plusMinutes(duracaoTotalMinutos);

                if (inicioAtendimento.isBefore(agora)) {
                    continue;
                }

                if (temCapacidade(
                        inicioAtendimento,
                        fimAtendimento,
                        agendamentos,
                        lavaJato.getFluxoSimultaneo()
                )) {
                    horarios.add(inicio);
                }
            }
        }

        List<LocalTime> horariosOrdenados = horarios.stream()
                .distinct()
                .sorted()
                .toList();

        return new HorariosDisponiveisResponse(
                lavaJatoId,
                dataConsulta,
                duracaoTotalMinutos,
                horariosOrdenados
        );
    }

    private boolean temCapacidade(
            LocalDateTime inicioCandidato,
            LocalDateTime fimCandidato,
            List<Agendamento> agendamentos,
            int capacidadeMaxima
    ) {
        List<java.util.AbstractMap.SimpleEntry<LocalDateTime, LocalDateTime>> intervalosExistentes = agendamentos.stream()
                .map(agendamento -> {
                    LocalDateTime inicioExistente = agendamento.getData().atTime(agendamento.getHora());
                    long duracaoExistente = Duration.between(
                            LocalTime.MIDNIGHT,
                            agendamento.getDuracaoTotal()
                    ).toMinutes();
                    return new java.util.AbstractMap.SimpleEntry<>(
                            inicioExistente,
                            inicioExistente.plusMinutes(duracaoExistente)
                    );
                })
                .toList();

        List<LocalDateTime> limites = new ArrayList<>();
        limites.add(inicioCandidato);
        limites.add(fimCandidato);

        for (java.util.AbstractMap.SimpleEntry<LocalDateTime, LocalDateTime> intervalo : intervalosExistentes) {
            LocalDateTime inicioExistente = intervalo.getKey();
            LocalDateTime fimExistente = intervalo.getValue();

            boolean sobrepoe = inicioCandidato.isBefore(fimExistente)
                    && inicioExistente.isBefore(fimCandidato);

            if (!sobrepoe) {
                continue;
            }

            if (inicioExistente.isAfter(inicioCandidato)) {
                limites.add(inicioExistente);
            }

            if (fimExistente.isBefore(fimCandidato)) {
                limites.add(fimExistente);
            }
        }

        List<LocalDateTime> limitesOrdenados = limites.stream()
                .distinct()
                .sorted(Comparator.naturalOrder())
                .toList();

        for (int i = 0; i < limitesOrdenados.size() - 1; i++) {
            LocalDateTime inicioTrecho = limitesOrdenados.get(i);
            int ocupacao = 1; // atendimento que está sendo avaliado

            for (java.util.AbstractMap.SimpleEntry<LocalDateTime, LocalDateTime> intervalo : intervalosExistentes) {
                LocalDateTime inicioExistente = intervalo.getKey();
                LocalDateTime fimExistente = intervalo.getValue();

                if (!inicioExistente.isAfter(inicioTrecho)
                        && fimExistente.isAfter(inicioTrecho)) {
                    ocupacao++;
                }
            }

            if (ocupacao > capacidadeMaxima) {
                return false;
            }
        }

        return true;
    }

    private String nomeCurto(DayOfWeek dia) {
        return switch (dia) {
            case MONDAY -> "seg";
            case TUESDAY -> "ter";
            case WEDNESDAY -> "qua";
            case THURSDAY -> "qui";
            case FRIDAY -> "sex";
            case SATURDAY -> "sab";
            case SUNDAY -> "dom";
        };
    }

    private String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private @NonNull DiasSemana buscarDiasSemanaOuLancar(UUID diaSemanaId) {
        return diasSemanaCache.get(diaSemanaId, id ->
                diasSemanaRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Dia da semana não encontrado com o id = " + id))
        );
    }

    private @NonNull CategoriaVeiculo buscarCategoriaVeiculoOuLancar(UUID categoriaVeiculoId) {
        return categoriaVeiculoCache.get(categoriaVeiculoId, id ->
                categoriaVeiculoRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Categoria de veículo não encontrada."))
        );
    }

    private LavaJato buscarLavaJato(UUID id) {
        return lavaJatoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lava-jato não encontrado com o id = " + id));
    }

    private Disponibilidade criarDisponibilidade(LavaJato lavaJato, ExpedienteRequest request) {
        DiasSemana diaSemana = buscarDiasSemanaOuLancar(request.diaSemanaId());

        if (!request.isHorarioValido()) {
            throw new ValidationException("O horário de término deve ser posterior ao horário de início.");
        }

        Disponibilidade disponibilidade = new Disponibilidade();
        disponibilidade.setLavaJato(lavaJato);
        disponibilidade.setDiasSemana(diaSemana);
        disponibilidade.setHrInicio(request.horarioInicio());
        disponibilidade.setHrTermino(request.horarioTermino());
        return disponibilidade;
    }
}
