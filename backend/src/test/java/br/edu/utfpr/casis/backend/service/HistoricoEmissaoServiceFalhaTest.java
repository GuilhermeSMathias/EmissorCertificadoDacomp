package br.edu.utfpr.casis.backend.service;

import br.edu.utfpr.casis.backend.model.TipoParticipacao;
import br.edu.utfpr.casis.backend.repository.EventoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipacaoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipanteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.UnexpectedRollbackException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Falhas do banco não interrompem a emissão (F5a, P4, CA9): {@code registrarEnvio} loga e não lança.
 * <p>
 * Usa um {@link TransactionTemplate} de verdade sobre um {@link PlatformTransactionManager} mockado,
 * para que o caminho real do template (executar o callback, depois commit ou rollback) seja exercido
 * dentro de {@code registrarEnvio}, sem Spring e sem banco.
 */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class HistoricoEmissaoServiceFalhaTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 10, 5);

    @Mock
    private EventoRepository eventoRepository;

    @Mock
    private ParticipanteRepository participanteRepository;

    @Mock
    private ParticipacaoRepository participacaoRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    private HistoricoEmissaoService historico;

    @BeforeEach
    void montar() {
        Clock clock = Clock.fixed(Instant.parse("2026-10-07T18:30:00Z"), ZoneOffset.UTC);
        historico = new HistoricoEmissaoService(eventoRepository, participanteRepository, participacaoRepository,
                new TransactionTemplate(transactionManager), clock);
        TransactionStatus status = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any())).thenReturn(status);
    }

    private void registrarAna() {
        historico.registrarEnvio("Ana Silva", "ana.silva@alunos.utfpr.edu.br", "a1234567", "SI",
                "Semana Acadêmica", INICIO, null, 4.0, 4.0, TipoParticipacao.OUVINTE);
    }

    // CA9: o repositório lança (banco fora do ar), a falha não sai do método e o log cita participante e evento
    @Test
    void naoDeveLancarQuandoRepositorioFalha(CapturedOutput saida) {
        when(eventoRepository.findByNomeAndDataInicio("Semana Acadêmica", INICIO))
                .thenThrow(new DataAccessResourceFailureException("banco fora do ar"));

        assertDoesNotThrow(this::registrarAna);

        verify(transactionManager).rollback(any());
        verify(transactionManager, never()).commit(any());
        verify(participanteRepository, never()).save(any());
        verify(participacaoRepository, never()).save(any());
        assertThat(saida.getOut())
                .contains("Falha ao gravar o histórico no banco para Ana Silva no evento 'Semana Acadêmica'")
                .contains("banco fora do ar");
    }

    // CA9: a gravação passa, mas o commit falha (ex.: conexão caiu no commit) e a falha não sai do método
    @Test
    void naoDeveLancarQuandoCommitFalha() {
        when(eventoRepository.findByNomeAndDataInicio(any(), any())).thenReturn(Optional.empty());
        when(eventoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(participanteRepository.findByEmail(any())).thenReturn(Optional.empty());
        when(participanteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(participacaoRepository.findByEventoAndParticipante(any(), any())).thenReturn(Optional.empty());
        doThrow(new UnexpectedRollbackException("commit recusado"))
                .when(transactionManager).commit(any());

        assertDoesNotThrow(this::registrarAna);

        verify(participacaoRepository).save(any());
        verify(transactionManager).commit(any());
    }

    // Pré-condição violada (nome nulo): a NullPointerException também é apenas logada
    @Test
    void naoDeveLancarQuandoPreCondicaoFalha() {
        assertDoesNotThrow(() -> historico.registrarEnvio(null, "ana.silva@alunos.utfpr.edu.br", "a1234567", "SI",
                "Semana Acadêmica", INICIO, null, 4.0, 4.0, TipoParticipacao.OUVINTE));

        verify(transactionManager).rollback(any());
    }
}
