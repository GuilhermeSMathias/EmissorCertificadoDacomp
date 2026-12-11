package br.edu.utfpr.casis.backend.service;

import br.edu.utfpr.casis.backend.model.TipoParticipacao;
import br.edu.utfpr.casis.backend.repository.EventoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipacaoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipanteRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Atomicidade do histórico (F5a, P4): evento, participante e participação são gravados juntos ou
 * nenhum é gravado.
 * <p>
 * Sem a transação de teste do {@code @DataJpaTest} ({@code NOT_SUPPORTED}), o
 * {@code TransactionTemplate} do serviço abre e comita (ou desfaz) a própria transação, como em
 * produção. As tabelas são limpas depois de cada teste, porque o H2 em memória é compartilhado
 * pelos contextos em cache.
 */
@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({HistoricoEmissaoService.class, HistoricoEmissaoServiceAtomicidadeTest.RelogioDeTeste.class})
class HistoricoEmissaoServiceAtomicidadeTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 10, 5);

    @Autowired
    private HistoricoEmissaoService historico;

    @Autowired
    private EventoRepository eventoRepository;

    @Autowired
    private ParticipanteRepository participanteRepository;

    @Autowired
    private ParticipacaoRepository participacaoRepository;

    @TestConfiguration
    static class RelogioDeTeste {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @AfterEach
    void limparTabelas() {
        participacaoRepository.deleteAllInBatch();
        participanteRepository.deleteAllInBatch();
        eventoRepository.deleteAllInBatch();
    }

    private void registrarAna(double horas) {
        historico.registrarEnvio("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "a1234567", "SI",
                "Semana Acadêmica", INICIO, null, 4.0, horas, TipoParticipacao.OUVINTE);
    }

    @Test
    void deveComitarAsTresTabelasQuandoGravacaoTemSucesso() {
        registrarAna(4.0);

        assertThat(eventoRepository.count()).isEqualTo(1);
        assertThat(participanteRepository.count()).isEqualTo(1);
        assertThat(participacaoRepository.count()).isEqualTo(1);
    }

    // CA9 + atomicidade: horas 100000.00 estouram NUMERIC(7,2) no INSERT da participação;
    // o evento e o participante novos, já inseridos na mesma transação, são desfeitos
    @Test
    void deveDesfazerEventoEParticipanteSemLancarQuandoParticipacaoFalha() {
        assertDoesNotThrow(() -> registrarAna(100000.0));

        assertThat(participacaoRepository.count()).isZero();
        assertThat(participanteRepository.count()).isZero();
        assertThat(eventoRepository.count()).isZero();
    }
}
