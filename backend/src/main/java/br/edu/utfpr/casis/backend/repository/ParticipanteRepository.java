package br.edu.utfpr.casis.backend.repository;

import br.edu.utfpr.casis.backend.entity.ParticipanteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Acesso aos participantes do histórico de emissões (F5a).
 */
public interface ParticipanteRepository extends JpaRepository<ParticipanteEntity, Long> {

    /**
     * Busca o participante pelo e-mail exato (quem chama deve normalizar o e-mail antes).
     *
     * @param email e-mail do participante
     * @return o participante, ou vazio se não existir
     */
    Optional<ParticipanteEntity> findByEmail(String email);
}
