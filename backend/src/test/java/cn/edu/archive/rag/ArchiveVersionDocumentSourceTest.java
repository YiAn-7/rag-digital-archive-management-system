package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.edu.archive.rag.index.ArchiveVersionDocumentSource;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ArchiveVersionDocumentSourceTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ArchiveVersionDocumentSource source = new ArchiveVersionDocumentSource(jdbc, "D:/archive-files");

    @Test
    void resolvesOnlyTheTrustedStorageKeyUnderConfiguredRoot() {
        String key = "ab" + "c".repeat(62);
        when(jdbc.queryForObject(any(String.class), eq(String.class), eq(12L))).thenReturn(key);
        when(jdbc.queryForObject(any(String.class), eq(Long.class), eq(12L))).thenReturn(7L);

        assertThat(source.pathForVersion(12)).isEqualTo(Path.of("D:/archive-files/ab").resolve(key).toAbsolutePath().normalize());
        assertThat(source.archiveIdForVersion(12)).isEqualTo(7);
    }

    @Test
    void rejectsPathTraversalAndInvalidArchiveVersion() {
        when(jdbc.queryForObject(any(String.class), eq(String.class), eq(12L))).thenReturn("../../private.txt");
        when(jdbc.queryForObject(any(String.class), eq(Long.class), eq(12L))).thenReturn(0L);

        assertThatThrownBy(() -> source.pathForVersion(12)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> source.archiveIdForVersion(12)).isInstanceOf(IllegalArgumentException.class);
    }
}
