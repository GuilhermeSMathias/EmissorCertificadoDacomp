package br.edu.utfpr.casis.backend.service;

import br.edu.utfpr.casis.backend.entity.EventoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipacaoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipanteEntity;
import br.edu.utfpr.casis.backend.model.TipoParticipacao;
import br.edu.utfpr.casis.backend.repository.EventoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipacaoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipanteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes do upsert do histórico de emissões no banco (F5a, P3), com Flyway sobre H2.
 * <p>
 * O {@code @DataJpaTest} envolve cada teste numa transação; o {@code TransactionTemplate} do
 * serviço participa dela ({@code PROPAGATION_REQUIRED}). Por isso cada releitura é precedida de
 * {@code flush()} e {@code clear()}, para não ler do cache de primeiro nível.
 */
@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({HistoricoEmissaoService.class, HistoricoEmissaoServiceTest.RelogioDeTeste.class})
class HistoricoEmissaoServiceTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 10, 5);
    private static final Instant AGORA = Instant.parse("2026-10-07T18:30:00Z");

    @Autowired
    private HistoricoEmissaoService historico;

    @Autowired
    private EventoRepository eventoRepository;

    @Autowired
    private ParticipanteRepository participanteRepository;

    @Autowired
    private ParticipacaoRepository participacaoRepository;

    @Autowired
    private TestEntityManager em;

    @Autowired
    private RelogioAjustavel relogio;

    /**
     * Relógio de teste que começa em {@link #AGORA} e pode ser adiantado.
     */
    static class RelogioAjustavel extends Clock {
        private Instant instante = AGORA;

        void definir(Instant novo) {
            instante = novo;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instante;
        }
    }

    @TestConfiguration
    static class RelogioDeTeste {
        @Bean
        RelogioAjustavel clock() {
            return new RelogioAjustavel();
        }
    }

    @BeforeEach
    void reiniciarRelogio() {
        relogio.definir(AGORA);
    }

    private void registrar(String nome, String email, String ra, String curso, String evento,
                           LocalDate inicio, LocalDate fim, double carga, double horas) {
        historico.registrarEnvio(nome, email, ra, curso, evento, inicio, fim, carga, horas, TipoParticipacao.OUVINTE);
    }

    private void registrarAna(String evento, LocalDate inicio, double horas, String curso) {
        registrar("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "a1234567", curso, evento, inicio, null, 4.0, horas);
    }

    private void sincronizar() {
        em.flush();
        em.clear();
    }

    @Test
    void deveCriarEventoParticipanteEParticipacaoQuandoBancoVazio() {
        registrar("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "a1234567", "SI",
                "Semana Acadêmica", INICIO, INICIO.plusDays(2), 12.5, 1.5);
        sincronizar();

        EventoEntity evento = eventoRepository.findAll().getFirst();
        assertThat(evento.getNome()).isEqualTo("Semana Acadêmica");
        assertThat(evento.getDataInicio()).isEqualTo(INICIO);
        assertThat(evento.getDataFim()).isEqualTo(INICIO.plusDays(2));
        assertThat(evento.getCargaHoraria()).isEqualByComparingTo("12.50");

        ParticipanteEntity participante = participanteRepository.findAll().getFirst();
        assertThat(participante.getNome()).isEqualTo("Ana Silva");
        assertThat(participante.getEmail()).isEqualTo("ana.silva@alunos.utfpr.edu.br");
        assertThat(participante.getRa()).isEqualTo("a1234567");
        assertThat(participante.getCurso()).isEqualTo("SI");

        ParticipacaoEntity participacao = participacaoRepository.findAll().getFirst();
        assertThat(participacao.getTipo()).isEqualTo(TipoParticipacao.OUVINTE);
        assertThat(participacao.getHoras()).isEqualByComparingTo("1.50");
        assertThat(participacao.getCurso()).isEqualTo("SI");
        assertThat(participacao.getEmitidoEm()).isAtSameInstantAs(OffsetDateTime.ofInstant(AGORA, ZoneOffset.UTC));
    }

    // CA3: mesmo nome (após trim) + mesma data de início reaproveita o evento e atualiza fim e carga
    @Test
    void deveReaproveitarEventoEAtualizarFimECargaQuandoNomeComEspacosEMesmaDataInicio() {
        registrar("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "a1234567", "SI",
                "Semana Acadêmica", INICIO, INICIO.plusDays(2), 12.0, 12.0);
        sincronizar();
        registrar("Bruno Lima", "bruno.lima@alunos.utfpr.edu.br", "a7654321", "SI",
                "  Semana Acadêmica  ", INICIO, INICIO.plusDays(4), 20.0, 20.0);
        sincronizar();

        List<EventoEntity> eventos = eventoRepository.findAll();
        assertThat(eventos).hasSize(1);
        assertThat(eventos.getFirst().getNome()).isEqualTo("Semana Acadêmica");
        assertThat(eventos.getFirst().getDataFim()).isEqualTo(INICIO.plusDays(4));
        assertThat(eventos.getFirst().getCargaHoraria()).isEqualByComparingTo("20.00");
        assertThat(participacaoRepository.count()).isEqualTo(2);
    }

    // CA4: mesmo nome com outra data de início cria um novo evento
    @Test
    void deveCriarNovoEventoQuandoMesmoNomeComOutraDataInicio() {
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        registrarAna("Semana Acadêmica", INICIO.plusYears(1), 2.0, "SI");
        sincronizar();

        assertThat(eventoRepository.count()).isEqualTo(2);
        assertThat(participanteRepository.count()).isEqualTo(1);
        assertThat(participacaoRepository.count()).isEqualTo(2);
    }

    // CA4 + P3 (seção 8): o nome do evento diferencia maiúsculas, como a pasta do Drive
    @Test
    void deveCriarNovoEventoQuandoNomeDifereSoNasMaiusculas() {
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        registrarAna("semana acadêmica", INICIO, 2.0, "SI");
        sincronizar();

        assertThat(eventoRepository.count()).isEqualTo(2);
    }

    // CA5 + P1: e-mail sem diferenciar maiúsculas; dados do participante são os da emissão mais recente
    @Test
    void deveReaproveitarParticipanteEAtualizarDadosQuandoEmailDifereSoEmMaiusculasEEspacos() {
        registrar("Ana Silva", "Ana@UTFPR.edu.br", "a1234567", "SI", "Semana Acadêmica", INICIO, null, 4.0, 4.0);
        sincronizar();
        registrar("  Ana Souza Silva  ", " ana@utfpr.edu.br ", "a7777777", "CDIA", "Hackathon", INICIO, null, 4.0, 4.0);
        sincronizar();

        List<ParticipanteEntity> participantes = participanteRepository.findAll();
        assertThat(participantes).hasSize(1);
        ParticipanteEntity ana = participantes.getFirst();
        assertThat(ana.getEmail()).isEqualTo("ana@utfpr.edu.br");
        assertThat(ana.getNome()).isEqualTo("Ana Souza Silva");
        assertThat(ana.getRa()).isEqualTo("a7777777");
        assertThat(ana.getCurso()).isEqualTo("CDIA");
        assertThat(participacaoRepository.count()).isEqualTo(2);
    }

    // CA5: a primeira gravação já guarda o e-mail em minúsculas e sem espaços
    @Test
    void deveGravarEmailEmMinusculasSemEspacosQuandoParticipanteNovo() {
        registrar("Ana Silva", "  Ana@UTFPR.edu.br ", "a1234567", "SI", "Semana Acadêmica", INICIO, null, 4.0, 4.0);
        sincronizar();

        assertThat(participanteRepository.findAll().getFirst().getEmail()).isEqualTo("ana@utfpr.edu.br");
    }

    // CA6: externo grava RA EXTERNO e curso nulo no participante e na participação
    @Test
    void deveGravarExternoComCursoNuloQuandoRaEhExterno() {
        registrar("Carlos Souza", "carlos@exemplo.com", "EXTERNO", null, "Palestra", INICIO, null, 2.0, 2.0);
        sincronizar();

        ParticipanteEntity carlos = participanteRepository.findByEmail("carlos@exemplo.com").orElseThrow();
        assertThat(carlos.getRa()).isEqualTo("EXTERNO");
        assertThat(carlos.getCurso()).isNull();
        assertThat(participacaoRepository.findAll().getFirst().getCurso()).isNull();
    }

    // CA6 (defesa): externo com curso preenchido por engano é gravado com curso nulo
    @Test
    void deveGravarCursoNuloQuandoExternoChegaComCurso() {
        registrar("Carlos Souza", "carlos@exemplo.com", "EXTERNO", "SI", "Palestra", INICIO, null, 2.0, 2.0);
        sincronizar();

        assertThat(participanteRepository.findByEmail("carlos@exemplo.com").orElseThrow().getCurso()).isNull();
        assertThat(participacaoRepository.findAll().getFirst().getCurso()).isNull();
    }

    // CA6 + P1: aluno cuja emissão mais recente é como externo fica sem curso no participante
    @Test
    void deveApagarCursoDoParticipanteQuandoEmissaoMaisRecenteEhExterna() {
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        sincronizar();
        registrar("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "EXTERNO", null, "Hackathon", INICIO, null, 2.0, 2.0);
        sincronizar();

        ParticipanteEntity ana = participanteRepository.findAll().getFirst();
        assertThat(ana.getRa()).isEqualTo("EXTERNO");
        assertThat(ana.getCurso()).isNull();
    }

    // CA6: o RA é normalizado no serviço; " externo " vira EXTERNO e o curso é descartado
    @Test
    void deveGravarExternoNormalizadoQuandoRaExternoTemEspacosEMinusculas() {
        registrar("Carlos Souza", "carlos@exemplo.com", " externo ", "SI", "Palestra", INICIO, null, 2.0, 2.0);
        sincronizar();

        ParticipanteEntity carlos = participanteRepository.findByEmail("carlos@exemplo.com").orElseThrow();
        assertThat(carlos.getRa()).isEqualTo("EXTERNO");
        assertThat(carlos.getCurso()).isNull();
        assertThat(participacaoRepository.findAll().getFirst().getCurso()).isNull();
    }

    // CA11: RA de 10 caracteres com espaços nas bordas cabe no VARCHAR(10) depois do trim
    @Test
    void deveGravarRaSemEspacosQuandoRaDeDezCaracteresTemEspacosNasBordas() {
        registrar("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "  1234567890  ", "SI",
                "Semana Acadêmica", INICIO, null, 2.0, 2.0);
        sincronizar();

        assertThat(participanteRepository.findAll().getFirst().getRa()).isEqualTo("1234567890");
    }

    // CA8 + P2: reemissão do mesmo par atualiza a participação, sem duplicar
    @Test
    void deveAtualizarParticipacaoSemDuplicarQuandoMesmoParEventoParticipante() {
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        sincronizar();
        Instant depois = AGORA.plus(Duration.ofDays(3));
        relogio.definir(depois);
        registrarAna("Semana Acadêmica", INICIO, 3.5, "CDIA");
        sincronizar();

        List<ParticipacaoEntity> participacoes = participacaoRepository.findAll();
        assertThat(participacoes).hasSize(1);
        ParticipacaoEntity participacao = participacoes.getFirst();
        assertThat(participacao.getHoras()).isEqualByComparingTo("3.50");
        assertThat(participacao.getCurso()).isEqualTo("CDIA");
        assertThat(participacao.getEmitidoEm()).isAtSameInstantAs(OffsetDateTime.ofInstant(depois, ZoneOffset.UTC));
        assertThat(eventoRepository.count()).isEqualTo(1);
        assertThat(participanteRepository.count()).isEqualTo(1);
    }

    // P1: cada participação guarda o curso e as horas daquela emissão
    @Test
    void deveGuardarCursoEHorasDeCadaEmissaoQuandoParticipanteMudaDeCurso() {
        registrarAna("Evento A", INICIO, 2.0, "SI");
        registrarAna("Evento B", INICIO, 3.0, "CDIA");
        sincronizar();

        assertThat(participanteRepository.findAll().getFirst().getCurso()).isEqualTo("CDIA");
        List<ParticipacaoEntity> participacoes = participacaoRepository.findAll().stream()
                .sorted(Comparator.comparing(p -> p.getEvento().getNome()))
                .toList();
        assertThat(participacoes).hasSize(2);
        assertThat(participacoes.get(0).getEvento().getNome()).isEqualTo("Evento A");
        assertThat(participacoes.get(0).getCurso()).isEqualTo("SI");
        assertThat(participacoes.get(0).getHoras()).isEqualByComparingTo("2.00");
        assertThat(participacoes.get(1).getEvento().getNome()).isEqualTo("Evento B");
        assertThat(participacoes.get(1).getCurso()).isEqualTo("CDIA");
        assertThat(participacoes.get(1).getHoras()).isEqualByComparingTo("3.00");
    }

    // Conversão para NUMERIC(7,2): HALF_UP sobre BigDecimal.valueOf (texto curto do double)
    @Test
    void deveArredondarHorasECargaParaDuasCasasQuandoValorTemMaisCasas() {
        registrar("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "a1234567", "SI",
                "Semana Acadêmica", INICIO, null, 1.005, 1.3333);
        sincronizar();

        assertThat(participacaoRepository.findAll().getFirst().getHoras()).isEqualByComparingTo("1.33");
        // BigDecimal.valueOf(1.005) é "1.005" (e não o binário 1.00499...), então HALF_UP dá 1.01
        assertThat(eventoRepository.findAll().getFirst().getCargaHoraria()).isEqualByComparingTo("1.01");
    }

    @Test
    void deveConverterParaDuasCasasComHalfUpQuandoChamadoDireto() {
        assertThat(HistoricoEmissaoService.paraNumeric(1.3333)).isEqualTo("1.33");
        assertThat(HistoricoEmissaoService.paraNumeric(1.005)).isEqualTo("1.01");
        assertThat(HistoricoEmissaoService.paraNumeric(1.5)).isEqualTo("1.50");
        assertThat(HistoricoEmissaoService.paraNumeric(0.125)).isEqualTo("0.13");
    }

    // Comportamento atual: reemissão com os mesmos dados não altera atualizado_em,
    // porque o Hibernate não vê mudança no participante e o @PreUpdate não dispara.
    @Test
    void deveManterAtualizadoEmQuandoReemissaoTemOsMesmosDados() throws InterruptedException {
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        sincronizar();
        OffsetDateTime antes = participanteRepository.findAll().getFirst().getAtualizadoEm();

        Thread.sleep(20);
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        sincronizar();

        assertThat(participanteRepository.findAll().getFirst().getAtualizadoEm()).isAtSameInstantAs(antes);
    }

    // Contraponto: com dados diferentes, o @PreUpdate avança atualizado_em
    @Test
    void deveAvancarAtualizadoEmQuandoReemissaoMudaDadosDoParticipante() throws InterruptedException {
        registrarAna("Semana Acadêmica", INICIO, 2.0, "SI");
        sincronizar();
        OffsetDateTime antes = participanteRepository.findAll().getFirst().getAtualizadoEm();

        Thread.sleep(20);
        registrarAna("Semana Acadêmica", INICIO, 2.0, "CDIA");
        sincronizar();

        assertThat(participanteRepository.findAll().getFirst().getAtualizadoEm()).isAfter(antes);
    }
}
