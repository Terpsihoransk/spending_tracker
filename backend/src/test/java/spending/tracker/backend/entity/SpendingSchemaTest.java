package spending.tracker.backend.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import spending.tracker.backend.base.BaseSpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SpendingSchemaTest extends BaseSpringBootTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("колонка spendings.client_id имеет длину 64 символа")
    public void clientIdColumnLengthMatchesContract() {
        Integer length = jdbcTemplate.queryForObject(
                "SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS "
                        + "WHERE TABLE_NAME = 'SPENDINGS' AND COLUMN_NAME = 'CLIENT_ID'",
                Integer.class);
        assertEquals(64, length);
    }
}
