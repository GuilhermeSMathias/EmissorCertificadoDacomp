package br.edu.utfpr.casis.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Evento gravado no histórico de emissões (tabela {@code evento}, F5a).
 * <p>
 * Um evento é reconhecido pelo par nome + data de início, que é único no banco.
 * O schema vem da migração {@code V1__schema_inicial.sql}; o Hibernate só valida.
 */
@Entity
@Table(name = "evento")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EventoEntity {

    /**
     * Identificador gerado pelo banco.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    /**
     * Nome do evento, como enviado na emissão.
     */
    @Setter(AccessLevel.NONE) // chave natural (nome + data de início): não muda depois de gravada
    @Column(name = "nome", nullable = false, length = 255)
    private String nome;

    /**
     * Data de início (ou única data) do evento.
     */
    @Setter(AccessLevel.NONE) // chave natural (nome + data de início): não muda depois de gravada
    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    /**
     * Data de término do evento; nula quando o evento tem um único dia.
     */
    @Column(name = "data_fim")
    private LocalDate dataFim;

    /**
     * Carga horária do evento em horas decimais (a do formulário).
     */
    @Column(name = "carga_horaria", nullable = false, precision = 7, scale = 2)
    private BigDecimal cargaHoraria;

    /**
     * Data e hora em que o evento foi gravado pela primeira vez.
     */
    @Column(name = "criado_em", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private OffsetDateTime criadoEm;

    /**
     * Cria um evento ainda não gravado.
     *
     * @param nome         nome do evento
     * @param dataInicio   data de início
     * @param dataFim      data de término, ou {@code null}
     * @param cargaHoraria carga horária em horas decimais
     */
    public EventoEntity(String nome, LocalDate dataInicio, LocalDate dataFim, BigDecimal cargaHoraria) {
        this.nome = nome;
        this.dataInicio = dataInicio;
        this.dataFim = dataFim;
        this.cargaHoraria = cargaHoraria;
    }

    /**
     * Preenche a data de criação antes da primeira gravação.
     */
    @PrePersist
    void aoCriar() {
        if (criadoEm == null) {
            criadoEm = OffsetDateTime.now();
        }
    }
}
