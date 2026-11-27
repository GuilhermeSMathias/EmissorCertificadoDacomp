package br.edu.utfpr.casis.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

/**
 * Participante gravado no histórico de emissões (tabela {@code participante}, F5a).
 * <p>
 * Um participante é reconhecido pelo e-mail, que é único no banco. Nome, RA e curso
 * guardam os dados da emissão mais recente. Externos têm RA {@code EXTERNO} e curso nulo.
 */
@Entity
@Table(name = "participante")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParticipanteEntity {

    /**
     * Identificador gerado pelo banco.
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    /**
     * Nome do participante.
     */
    @Column(name = "nome", nullable = false, length = 255)
    private String nome;

    /**
     * E-mail do participante (chave de reconhecimento).
     */
    @Setter(AccessLevel.NONE) // chave natural: não muda depois de gravada
    @Column(name = "email", nullable = false, length = 320)
    private String email;

    /**
     * Registro Acadêmico (no máximo 10 caracteres), ou {@code EXTERNO} para quem não tem RA.
     */
    @Column(name = "ra", nullable = false, length = 10)
    private String ra;

    /**
     * Código do curso (ex.: {@code SI}, {@code CDIA}); nulo para externo.
     */
    @Column(name = "curso", length = 20)
    private String curso;

    /**
     * Data e hora em que o participante foi gravado pela primeira vez.
     */
    @Column(name = "criado_em", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private OffsetDateTime criadoEm;

    /**
     * Data e hora da última alteração do participante.
     */
    @Column(name = "atualizado_em", nullable = false)
    @Setter(AccessLevel.NONE)
    private OffsetDateTime atualizadoEm;

    /**
     * Cria um participante ainda não gravado.
     *
     * @param nome  nome do participante
     * @param email e-mail do participante
     * @param ra    RA, ou {@code EXTERNO}
     * @param curso código do curso, ou {@code null} para externo
     */
    public ParticipanteEntity(String nome, String email, String ra, String curso) {
        this.nome = nome;
        this.email = email;
        this.ra = ra;
        this.curso = curso;
    }

    /**
     * Preenche as datas de criação e de atualização antes da primeira gravação.
     */
    @PrePersist
    void aoCriar() {
        OffsetDateTime agora = OffsetDateTime.now();
        if (criadoEm == null) {
            criadoEm = agora;
        }
        atualizadoEm = agora;
    }

    /**
     * Atualiza a data de alteração antes de cada atualização.
     */
    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
