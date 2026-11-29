package com.jaypay.schema;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:tc:postgresql:19.0-alpine:///jaypay?TC_INITSCRIPT=" + SchemaUpgradeContract.LAST_RELEASE)
@ActiveProfiles("test")
public abstract class SchemaUpgradeContract {

    static final String LAST_RELEASE = "schema-0.7.0.sql";

    private static final Pattern INSERTED_TABLE = Pattern.compile("(?im)^insert into (\\w+)");

    private static final String VALUE_ADDED_LATER = "ADDED_IN_A_LATER_VERSION";

    @Autowired
    private JdbcTemplate database;

    protected abstract List<String> enumColumns();

    protected abstract List<String> checksThatStay();

    @Test
    void takesOverTheTablesOfTheLastReleaseAndRunsEveryLaterMigration() {
        List<Map<String, Object>> history = database.queryForList(
                "select version, type, success from flyway_schema_history order by installed_rank");

        assertThat(history.getFirst()).containsEntry("version", "1").containsEntry("type", "BASELINE");
        assertThat(history).allSatisfy(migration -> assertThat(migration).containsEntry("success", true));
    }

    @Test
    void keepsTheRowsThatTheLastReleaseStored() throws IOException {
        String lastRelease = new ClassPathResource(LAST_RELEASE).getContentAsString(StandardCharsets.UTF_8);
        List<String> tables = INSERTED_TABLE.matcher(lastRelease).results().map(match -> match.group(1)).distinct().toList();

        assertThat(tables).isNotEmpty();
        for (String table : tables) {
            assertThat(database.queryForObject("select count(*) from " + table, Integer.class)).as(table).isPositive();
        }
    }

    @Test
    void aDatabaseThatTheLastReleaseCreatedTakesAValueAddedLater() {
        for (String tableAndColumn : enumColumns()) {
            String[] parts = tableAndColumn.split("\\.");
            int changed = database.update("update " + parts[0] + " set " + parts[1] + " = ?", VALUE_ADDED_LATER);

            assertThat(changed).as(tableAndColumn).isPositive();
        }
    }

    @Test
    void keepsTheChecksThatAreNotAboutEnumValues() {
        List<String> checks = database.queryForList("select conname from pg_constraint where contype = 'c'", String.class);

        assertThat(checks).containsAll(checksThatStay());
    }
}
