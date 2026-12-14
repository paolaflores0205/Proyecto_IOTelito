package com.iotelito.taxiweb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Solo una base local desechable: nunca inicializar el RDS del laboratorio. */
@EnabledIfEnvironmentVariable(named = "IOTELITO_TEST_MYSQL_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/iotelito_check(?:\\?.*)?")
@SpringBootTest(properties = {
        "spring.datasource.url=${IOTELITO_TEST_MYSQL_URL}",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.datasource.username=root", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect"})
class MysqlEsquemaTest {
    @Autowired JdbcTemplate db;

    @Test
    void ddlDmlYMapeoJpaArrancanEnMysqlReal() {
        assertThat(db.queryForObject("select version()", String.class)).startsWith("8.");
        assertThat(db.queryForObject("select count(*) from usuarios", Integer.class)).isPositive();
        assertThat(db.queryForObject("select count(*) from information_schema.tables where table_schema = database()",
                Integer.class)).isEqualTo(11);
        assertThat(db.queryForObject("select count(*) from information_schema.table_constraints "
                + "where constraint_schema = database() and constraint_type = 'FOREIGN KEY'",
                Integer.class)).isGreaterThan(5);
        assertThat(db.queryForObject("select count(*) from information_schema.statistics where table_schema = database() "
                + "and index_name = 'uq_servicios_taxi_activo'", Integer.class)).isEqualTo(1);
    }
}
