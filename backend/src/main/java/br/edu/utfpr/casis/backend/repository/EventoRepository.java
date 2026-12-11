package br.edu.utfpr.casis.backend.repository;

import br.edu.utfpr.casis.backend.entity.EventoEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Acesso aos eventos do histórico de emissões (F5a).
 */
public interface EventoRepository extends JpaRepository<EventoEntity, Long> {

    /**
     * Busca o evento pelo nome exato e pela data de início.
     *
     * @param nome       nome do evento (comparação exata)
     * @param dataInicio data de início do evento
     * @return o evento, ou vazio se não existir
     */
    Optional<EventoEntity> findByNomeAndDataInicio(String nome, LocalDate dataInicio);
}
