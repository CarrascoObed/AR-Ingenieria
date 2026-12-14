package com.aring.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Normaliza filas antiguas de revisión creadas antes de que estas columnas
 * tuvieran un valor inicial persistido.
 */
@Component
public class RevisionInformeDatabaseInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public RevisionInformeDatabaseInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.update("""
                UPDATE revision_informe
                SET valorizacion_version = 0
                WHERE valorizacion_version IS NULL
                """);
        jdbcTemplate.update("""
                UPDATE revision_informe
                SET word_valorizacion_version = -1
                WHERE word_valorizacion_version IS NULL
                """);
        jdbcTemplate.update("""
                UPDATE revision_informe
                SET word_edicion_version = 0
                WHERE word_edicion_version IS NULL
                """);
    }
}
