package cn.edu.archive.common;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;


class DatabaseMigrationTest {
    @Test
    void migrationCreatesIdentitySchemaAndEnforcesConstraints() throws Exception {
        String base = System.getenv("MYSQL_TEST_URL");
        assertThat(base).as("Set MYSQL_TEST_URL to an isolated MySQL server, e.g. jdbc:mysql://127.0.0.1:13316/").isNotBlank();
        String user = System.getenv().getOrDefault("MYSQL_TEST_USER", "root");
        String password = System.getenv().getOrDefault("MYSQL_TEST_PASSWORD", "");
        String schema = "archive_test_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection admin = DriverManager.getConnection(base, user, password)) {
            admin.createStatement().execute("CREATE DATABASE " + schema);
            try {
                String url = base + schema + "?serverTimezone=Asia/Shanghai";
                Flyway flyway = Flyway.configure().dataSource(url, user, password).load();
                assertThat(flyway.migrate().migrationsExecuted).isEqualTo(7);
                try (var connection = DriverManager.getConnection(url, user, password)) {
                    Set<String> loanTables = new HashSet<>();
                    try (var result = connection.getMetaData().getTables(schema, null, "%", new String[]{"TABLE"})) {
                        while (result.next()) loanTables.add(result.getString("TABLE_NAME"));
                    }
                    assertThat(loanTables).contains("loan_request", "loan_approval", "archive_grant", "loan_audit", "rag_index_job", "rag_chunk_metadata", "rag_qa_record", "rag_qa_citation", "sys_audit_event", "sys_audit_citation", "archive_inventory_check");
                    try (var statement = connection.prepareStatement("SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index SEPARATOR ',') FROM information_schema.statistics WHERE table_schema=? AND table_name='loan_request' AND index_name='ix_loan_renewal_status'")) {
                        statement.setString(1,schema);
                        try (var row=statement.executeQuery()) { assertThat(row.next()).isTrue(); assertThat(row.getString(1)).isEqualTo("renewal_of,status"); }
                    }
                }
                assertThat(flyway.migrate().migrationsExecuted).isZero();
                assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
                try (Connection connection = DriverManager.getConnection(url, user, password)) {
                    Set<String> tables = new HashSet<>();
                    try (var result = connection.getMetaData().getTables(schema, null, "sys_%", new String[]{"TABLE"})) {
                        while (result.next()) tables.add(result.getString("TABLE_NAME"));
                    }
                    assertThat(tables).contains("sys_user", "sys_department", "sys_role", "sys_user_role", "sys_permission", "sys_role_permission");
                    var sql = connection.createStatement();
                    sql.executeUpdate("INSERT INTO sys_department(id,name) VALUES(1,'Synthetic department')");
                    String hash = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
                    sql.executeUpdate("INSERT INTO sys_user(id,username,password_hash,department_id) VALUES(1,'synthetic','" + hash + "',1)");
                    try (var row = sql.executeQuery("SELECT enabled, created_at, updated_at FROM sys_user WHERE id=1")) {
                        assertThat(row.next()).isTrue();
                        assertThat(row.getBoolean("enabled")).isTrue();
                        assertThat(row.getTimestamp("created_at")).isNotNull();
                        assertThat(row.getTimestamp("updated_at")).isNotNull();
                    }
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_user(username,password_hash) SELECT username,password_hash FROM sys_user WHERE id=1")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1062));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_user(username,password_hash) VALUES('plain','plaintext')")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(3819));
                    assertThatThrownBy(() -> sql.executeUpdate("UPDATE sys_user SET department_id=999 WHERE id=1")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1452));
                    assertThatThrownBy(() -> sql.executeUpdate("DELETE FROM sys_department WHERE id=1")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1451));
                    sql.executeUpdate("INSERT INTO sys_role(id,code,name) VALUES(900,'TEST_ROLE','Test role')");
                    sql.executeUpdate("INSERT INTO sys_permission(id,code,name) VALUES(900,'test:read','Read')");
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_role(code,name) VALUES('TEST_ROLE','Duplicate')")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1062));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_permission(code,name) VALUES('test:read','Duplicate')")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1062));
                    assertThatThrownBy(() -> sql.executeUpdate("UPDATE sys_department SET parent_id=999 WHERE id=1")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1452));
                    assertThatThrownBy(() -> sql.executeUpdate("UPDATE sys_user SET enabled=2 WHERE id=1")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(3819));
                    sql.executeUpdate("UPDATE sys_user SET enabled=0 WHERE id=1");
                    try (var row = sql.executeQuery("SELECT enabled, updated_at >= created_at AS audit_valid FROM sys_user WHERE id=1")) {
                        assertThat(row.next()).isTrue();
                        assertThat(row.getBoolean("enabled")).isFalse();
                        assertThat(row.getBoolean("audit_valid")).isTrue();
                    }
                    sql.executeUpdate("INSERT INTO sys_user_role(user_id,role_id) VALUES(1,900)");
                    sql.executeUpdate("INSERT INTO sys_role_permission(role_id,permission_id) VALUES(900,900)");
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_user_role(user_id,role_id) VALUES(1,900)")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1062));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_user_role(user_id,role_id) VALUES(999,900)")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1452));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_user_role(user_id,role_id) VALUES(1,999)")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1452));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_role_permission(role_id,permission_id) VALUES(900,900)")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1062));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_role_permission(role_id,permission_id) VALUES(900,999)")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1452));
                    assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO sys_role_permission(role_id,permission_id) VALUES(999,900)")).isInstanceOfSatisfying(SQLException.class, exception -> assertThat(exception.getErrorCode()).isEqualTo(1452));
                }
            } finally {
                admin.createStatement().execute("DROP DATABASE " + schema);
            }
        }
    }
}
