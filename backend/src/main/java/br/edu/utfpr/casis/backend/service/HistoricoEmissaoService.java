package br.edu.utfpr.casis.backend.service;

import br.edu.utfpr.casis.backend.entity.EventoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipacaoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipanteEntity;
import br.edu.utfpr.casis.backend.model.TipoParticipacao;
import br.edu.utfpr.casis.backend.repository.EventoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipacaoRepository;
import br.edu.utfpr.casis.backend.repository.ParticipanteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;

/**
 * Grava no banco o histórico de cada certificado enviado (F5a).
 * <p>
 * Para cada envio com sucesso, faz o upsert do evento (nome sem espaços nas bordas, comparado
 * exatamente, + data de início), do participante (e-mail sem espaços nas bordas e em minúsculas)
 * e da participação (par evento/participante), tudo numa única transação.
 * <p>
 * A transação é aberta com um {@link TransactionTemplate} (e não com {@code @Transactional}) para
 * que o commit aconteça dentro do próprio {@link #registrarEnvio}: assim, também uma falha de commit
 * é capturada ali. Por isso {@link #registrarEnvio} deve ser chamado <strong>fora</strong> de
 * qualquer transação: como o template usa {@code PROPAGATION_REQUIRED}, dentro de outra transação
 * ele apenas participaria dela, o commit aconteceria fora deste método e uma falha marcaria a
 * transação externa como rollback-only.
 * <p>
 * Como no Sheets, uma falha do banco não interrompe a emissão: é logada como erro (o certificado
 * já foi enviado) e o método segue sem lançar. O SUCESSO fica sem registro no banco.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HistoricoEmissaoService {

    private static final int CASAS_DECIMAIS = 2;

    private final EventoRepository eventoRepository;
    private final ParticipanteRepository participanteRepository;
    private final ParticipacaoRepository participacaoRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    /**
     * Registra no banco um certificado enviado: cria ou atualiza o evento, o participante e a
     * participação, numa única transação.
     * <p>
     * O participante fica com nome, RA e curso desta emissão; a participação guarda as horas e o
     * curso desta emissão e a data e hora do envio. Para externo ({@code EXTERNO}), o curso é
     * gravado nulo no participante e na participação, mesmo que chegue preenchido.
     * <p>
     * Deve ser chamado fora de transação (veja a descrição da classe). Nunca lança: qualquer
     * falha (do banco, inclusive no commit, ou de pré-condição) é logada como erro com o nome do
     * participante e do evento, e a emissão segue.
     * <p>
     * Pré-condições: {@code nome}, {@code email}, {@code ra}, {@code nomeEvento},
     * {@code dataInicio}, {@code cargaEvento} e {@code horas} não são nulos (garantidos pelo
     * {@code ValidadorParticipantes}); {@code tipo} não é nulo (fornecido pelo
     * {@code EmissaoService}). Se faltar algum, a gravação falha e é apenas logada. O RA é
     * normalizado aqui (sem espaços nas bordas; qualquer grafia de externo vira {@code EXTERNO}).
     *
     * @param nome        nome do participante.
     * @param email       e-mail do participante; reconhece o participante sem diferenciar maiúsculas.
     * @param ra          RA do participante, ou o marcador externo; normalizado antes de gravar.
     * @param curso       código do curso (ex.: {@code SI}), ou {@code null} para externo.
     * @param nomeEvento  nome do evento; comparado exatamente, sem os espaços das bordas.
     * @param dataInicio  data de início do evento.
     * @param dataFim     data de término do evento, ou {@code null}.
     * @param cargaEvento carga horária do evento (a do formulário), em horas decimais.
     * @param horas       horas efetivas do participante nesta emissão, em horas decimais.
     * @param tipo        papel do participante no evento.
     */
    public void registrarEnvio(String nome, String email, String ra, String curso,
                               String nomeEvento, LocalDate dataInicio, LocalDate dataFim,
                               Double cargaEvento, Double horas, TipoParticipacao tipo) {
        try {
            String raGravado = RegistroAcademico.normalizar(ra);
            String cursoGravado = RegistroAcademico.ehExterno(raGravado) ? null : curso;

            transactionTemplate.executeWithoutResult(status -> {
                EventoEntity evento = gravarEvento(nomeEvento.trim(), dataInicio, dataFim, paraNumeric(cargaEvento));
                ParticipanteEntity participante =
                        gravarParticipante(nome.trim(), normalizarEmail(email), raGravado, cursoGravado);
                gravarParticipacao(evento, participante, tipo, paraNumeric(horas), cursoGravado);
            });

            log.info("Histórico gravado no banco: {} no evento '{}'.", nome.trim(), nomeEvento.trim());
        } catch (Exception e) {
            log.error("Falha ao gravar o histórico no banco para {} no evento '{}': {}. O certificado já foi enviado.",
                    nome, nomeEvento, e.getMessage(), e);
        }
    }

    private EventoEntity gravarEvento(String nomeEvento, LocalDate dataInicio, LocalDate dataFim,
                                      BigDecimal cargaHoraria) {
        return eventoRepository.findByNomeAndDataInicio(nomeEvento, dataInicio)
                .map(existente -> {
                    existente.setDataFim(dataFim);
                    existente.setCargaHoraria(cargaHoraria);
                    return existente;
                })
                .orElseGet(() -> eventoRepository.save(
                        new EventoEntity(nomeEvento, dataInicio, dataFim, cargaHoraria)));
    }

    private ParticipanteEntity gravarParticipante(String nome, String email, String ra, String curso) {
        return participanteRepository.findByEmail(email)
                .map(existente -> {
                    existente.setNome(nome);
                    existente.setRa(ra);
                    existente.setCurso(curso);
                    return existente;
                })
                .orElseGet(() -> participanteRepository.save(new ParticipanteEntity(nome, email, ra, curso)));
    }

    private void gravarParticipacao(EventoEntity evento, ParticipanteEntity participante, TipoParticipacao tipo,
                                    BigDecimal horas, String curso) {
        OffsetDateTime agora = OffsetDateTime.now(clock);
        participacaoRepository.findByEventoAndParticipante(evento, participante)
                .ifPresentOrElse(existente -> {
                    existente.setTipo(tipo);
                    existente.setHoras(horas);
                    existente.setCurso(curso);
                    existente.setEmitidoEm(agora);
                }, () -> participacaoRepository.save(
                        new ParticipacaoEntity(evento, participante, tipo, horas, curso, agora)));
    }

    /**
     * Normaliza o e-mail para a chave do participante: sem espaços nas bordas e em minúsculas.
     *
     * @param email e-mail como veio da emissão; não nulo.
     * @return o e-mail sem espaços nas bordas e em minúsculas.
     */
    static String normalizarEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Converte horas decimais para o formato das colunas {@code NUMERIC(7,2)}, com arredondamento
     * {@link RoundingMode#HALF_UP} sobre {@link BigDecimal#valueOf(double)} (ex.: 1.3333 vira 1.33).
     *
     * @param valor horas decimais; não nulo.
     * @return o valor com duas casas decimais.
     */
    static BigDecimal paraNumeric(Double valor) {
        return BigDecimal.valueOf(valor).setScale(CASAS_DECIMAIS, RoundingMode.HALF_UP);
    }
}
