package br.edu.utfpr.casis.backend.repository;

import br.edu.utfpr.casis.backend.entity.EventoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipacaoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipanteEntity;
import br.edu.utfpr.casis.backend.model.TipoParticipacao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Testes do schema (Flyway sobre H2 no modo PostgreSQL, {@code ddl-auto=validate})
 * e dos repositórios do histórico de emissões (F5a, P2).
 */
@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RepositoriosTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 10, 5);

    @Autowired
    private EventoRepository eventoRepository;

    @Autowired
    private ParticipanteRepository participanteRepository;

    @Autowired
    private ParticipacaoRepository participacaoRepository;

    @Autowired
    private TestEntityManager em;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Environment environment;

    private EventoEntity novoEvento(String nome, LocalDate inicio) {
        return new EventoEntity(nome, inicio, inicio.plusDays(2), new BigDecimal("12.50"));
    }

    private ParticipanteEntity novoParticipante(String email) {
        return new ParticipanteEntity("Ana Silva", email, "a1234567", "SI");
    }

    // CA1: o Flyway aplicou a V1 (o validate do Hibernate passou, senão o contexto não subiria)
    @Test
    void deveAplicarMigracaoInicialQuandoContextoSobe() {
        List<String> versoes = jdbcTemplate.queryForList(
                "SELECT \"version\" FROM \"flyway_schema_history\" WHERE \"success\" = TRUE", String.class);
        assertThat(versoes).contains("1");

        List<String> tabelas = jdbcTemplate.queryForList(
                "SELECT LOWER(table_name) FROM information_schema.tables WHERE LOWER(table_schema) = 'public'",
                String.class);
        assertThat(tabelas).contains("evento", "participante", "participacao");
    }

    // CA1: o contexto só prova o schema se o Hibernate estiver validando (e não criando) as tabelas
    @Test
    void deveValidarSchemaQuandoPerfilDeTesteAtivo() {
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    // CA1: as três entidades são gravadas e lidas com os tipos do schema
    @Test
    void deveGravarELerAsTresEntidadesQuandoSchemaValido() {
        EventoEntity evento = eventoRepository.save(novoEvento("Semana Acadêmica", INICIO));
        ParticipanteEntity participante = participanteRepository.save(novoParticipante("ana.silva@alunos.utfpr.edu.br"));
        OffsetDateTime emitidoEm = OffsetDateTime.now();
        participacaoRepository.save(new ParticipacaoEntity(
                evento, participante, TipoParticipacao.OUVINTE, new BigDecimal("1.50"), "SI", emitidoEm));
        em.flush();
        em.clear();

        ParticipacaoEntity lida = participacaoRepository.findAll().getFirst();
        assertThat(lida.getId()).isNotNull();
        assertThat(lida.getTipo()).isEqualTo(TipoParticipacao.OUVINTE);
        assertThat(lida.getHoras()).isEqualByComparingTo("1.5");
        assertThat(lida.getCurso()).isEqualTo("SI");
        assertThat(lida.getEmitidoEm()).isNotNull();
        assertThat(lida.getEvento().getNome()).isEqualTo("Semana Acadêmica");
        assertThat(lida.getEvento().getDataFim()).isEqualTo(INICIO.plusDays(2));
        assertThat(lida.getEvento().getCargaHoraria()).isEqualByComparingTo("12.5");
        assertThat(lida.getEvento().getCriadoEm()).isNotNull();
        assertThat(lida.getParticipante().getRa()).isEqualTo("a1234567");
        assertThat(lida.getParticipante().getCriadoEm()).isNotNull();
        assertThat(lida.getParticipante().getAtualizadoEm()).isNotNull();
    }

    @Test
    void deveGravarExternoComCursoNuloQuandoParticipanteNaoTemCurso() {
        ParticipanteEntity externo = participanteRepository.save(
                new ParticipanteEntity("Carlos Souza", "carlos@exemplo.com", "EXTERNO", null));
        EventoEntity evento = eventoRepository.save(novoEvento("Palestra", INICIO));
        participacaoRepository.save(new ParticipacaoEntity(
                evento, externo, TipoParticipacao.OUVINTE, new BigDecimal("2"), null, OffsetDateTime.now()));
        em.flush();
        em.clear();

        ParticipacaoEntity lida = participacaoRepository.findAll().getFirst();
        assertThat(lida.getCurso()).isNull();
        assertThat(lida.getParticipante().getCurso()).isNull();
        assertThat(lida.getParticipante().getRa()).isEqualTo("EXTERNO");
    }

    @Test
    void deveEncontrarEventoQuandoNomeEDataInicioCoincidem() {
        eventoRepository.save(novoEvento("Semana Acadêmica", INICIO));
        em.flush();
        em.clear();

        assertThat(eventoRepository.findByNomeAndDataInicio("Semana Acadêmica", INICIO)).isPresent();
        assertThat(eventoRepository.findByNomeAndDataInicio("Semana Acadêmica", INICIO.plusDays(1))).isEmpty();
        assertThat(eventoRepository.findByNomeAndDataInicio("semana acadêmica", INICIO)).isEmpty();
    }

    @Test
    void deveEncontrarParticipanteQuandoEmailCoincide() {
        participanteRepository.save(novoParticipante("ana.silva@alunos.utfpr.edu.br"));
        em.flush();
        em.clear();

        assertThat(participanteRepository.findByEmail("ana.silva@alunos.utfpr.edu.br"))
                .get().extracting(ParticipanteEntity::getNome).isEqualTo("Ana Silva");
        assertThat(participanteRepository.findByEmail("outra@alunos.utfpr.edu.br")).isEmpty();
    }

    @Test
    void deveEncontrarParticipacaoQuandoParEventoParticipanteExiste() {
        EventoEntity evento = eventoRepository.save(novoEvento("Semana Acadêmica", INICIO));
        EventoEntity outroEvento = eventoRepository.save(novoEvento("Hackathon", INICIO));
        ParticipanteEntity participante = participanteRepository.save(novoParticipante("ana.silva@alunos.utfpr.edu.br"));
        participacaoRepository.save(new ParticipacaoEntity(
                evento, participante, TipoParticipacao.OUVINTE, new BigDecimal("3"), "SI", OffsetDateTime.now()));
        em.flush();

        assertThat(participacaoRepository.findByEventoAndParticipante(evento, participante)).isPresent();
        assertThat(participacaoRepository.findByEventoAndParticipante(outroEvento, participante)).isEmpty();
    }

    @Test
    void deveRecusarEventoDuplicadoQuandoNomeEDataInicioRepetem() {
        eventoRepository.saveAndFlush(novoEvento("Semana Acadêmica", INICIO));

        assertThatThrownBy(() -> eventoRepository.saveAndFlush(novoEvento("Semana Acadêmica", INICIO)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void devePermitirMesmoNomeQuandoDataInicioDifere() {
        eventoRepository.saveAndFlush(novoEvento("Semana Acadêmica", INICIO));
        eventoRepository.saveAndFlush(novoEvento("Semana Acadêmica", INICIO.plusYears(1)));

        assertThat(eventoRepository.count()).isEqualTo(2);
    }

    @Test
    void deveRecusarParticipanteDuplicadoQuandoEmailRepete() {
        participanteRepository.saveAndFlush(novoParticipante("ana.silva@alunos.utfpr.edu.br"));

        assertThatThrownBy(() -> participanteRepository.saveAndFlush(novoParticipante("ana.silva@alunos.utfpr.edu.br")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // CA11: a coluna ra tem o mesmo limite do validador (o validate do Hibernate não compara tamanho de VARCHAR)
    @Test
    void deveAceitarRaDeDezCaracteresERecusarOnzeQuandoGravaParticipante() {
        participanteRepository.saveAndFlush(new ParticipanteEntity("Ana Silva", "ana@utfpr.edu.br", "1234567890", "SI"));

        assertThatThrownBy(() -> participanteRepository.saveAndFlush(
                new ParticipanteEntity("Bruno Lima", "bruno@utfpr.edu.br", "12345678901", "SI")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deveRecusarParticipacaoDuplicadaQuandoParEventoParticipanteRepete() {
        EventoEntity evento = eventoRepository.save(novoEvento("Semana Acadêmica", INICIO));
        ParticipanteEntity participante = participanteRepository.save(novoParticipante("ana.silva@alunos.utfpr.edu.br"));
        participacaoRepository.saveAndFlush(new ParticipacaoEntity(
                evento, participante, TipoParticipacao.OUVINTE, new BigDecimal("3"), "SI", OffsetDateTime.now()));

        assertThatThrownBy(() -> participacaoRepository.saveAndFlush(new ParticipacaoEntity(
                evento, participante, TipoParticipacao.OUVINTE, new BigDecimal("4"), "SI", OffsetDateTime.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
