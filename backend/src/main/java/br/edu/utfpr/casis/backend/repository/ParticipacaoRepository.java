package br.edu.utfpr.casis.backend.repository;

import br.edu.utfpr.casis.backend.entity.EventoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipacaoEntity;
import br.edu.utfpr.casis.backend.entity.ParticipanteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Acesso às participações do histórico de emissões (F5a).
 */
public interface ParticipacaoRepository extends JpaRepository<ParticipacaoEntity, Long> {

    /**
     * Busca a participação de um participante em um evento.
     *
     * @param evento       evento da participação
     * @param participante participante da participação
     * @return a participação, ou vazio se não existir
     */
    Optional<ParticipacaoEntity> findByEventoAndParticipante(EventoEntity evento, ParticipanteEntity participante);
}
