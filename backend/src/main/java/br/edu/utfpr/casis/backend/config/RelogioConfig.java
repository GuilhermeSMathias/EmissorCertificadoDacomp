package br.edu.utfpr.casis.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Relógio da aplicação (F5a).
 * <p>
 * Os serviços que gravam data e hora (ex.: {@code emitidoEm} do histórico) recebem este
 * {@link Clock} por injeção, para que os testes possam fixar a hora.
 */
@Configuration
public class RelogioConfig {

    /**
     * Relógio do sistema, no fuso padrão da JVM.
     *
     * @return o relógio do sistema.
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
