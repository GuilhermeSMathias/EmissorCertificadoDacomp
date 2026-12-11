package br.edu.utfpr.casis.backend.entity;

import br.edu.utfpr.casis.backend.model.TipoParticipacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Participação de um participante em um evento (tabela {@code participacao}, F5a).
 * <p>
 * Existe no máximo uma participação por par evento/participante. Horas e curso
 * são os da emissão que gravou (ou atualizou) a participação.
 */
@Entity
@Table(name = "participacao")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParticipacaoEntity {

    /**
     * Identificador gerado pelo banco.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    /**
     * Evento da participação.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evento_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private EventoEntity evento;

    /**
     * Participante da participação.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participante_id", nullable = false)
    @Setter(AccessLevel.NONE)
    private ParticipanteEntity participante;

    /**
     * Papel do participante no evento (hoje sempre {@link TipoParticipacao#OUVINTE}).
     * Gravado como texto ({@code VARCHAR}), igual no PostgreSQL e no H2.
     */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "tipo", nullable = false, length = 20)
    private TipoParticipacao tipo;

    /**
     * Horas efetivas do participante nesta emissão, em horas decimais.
     */
    @Column(name = "horas", nullable = false, precision = 7, scale = 2)
    private BigDecimal horas;

    /**
     * Código do curso nesta emissão; nulo para externo.
     */
    @Column(name = "curso", length = 20)
    private String curso;

    /**
     * Data e hora do envio do certificado.
     */
    @Column(name = "emitido_em", nullable = false)
    private OffsetDateTime emitidoEm;

    /**
     * Cria uma participação ainda não gravada.
     *
     * @param evento       evento da participação
     * @param participante participante da participação
     * @param tipo         papel do participante no evento
     * @param horas        horas efetivas em horas decimais
     * @param curso        código do curso, ou {@code null} para externo
     * @param emitidoEm    data e hora do envio do certificado
     */
    public ParticipacaoEntity(EventoEntity evento, ParticipanteEntity participante, TipoParticipacao tipo,
                              BigDecimal horas, String curso, OffsetDateTime emitidoEm) {
        this.evento = evento;
        this.participante = participante;
        this.tipo = tipo;
        this.horas = horas;
        this.curso = curso;
        this.emitidoEm = emitidoEm;
    }
}
