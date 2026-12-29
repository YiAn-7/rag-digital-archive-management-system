package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.edu.archive.rag.vector.VectorSearchFilter;
import org.junit.jupiter.api.Test;

class VectorSearchFilterTest {
    @Test
    void createsStableNumericOnlyMilvusExpressionsAndDoesNotAllowEmptyScope() {
        assertThat(new VectorSearchFilter(java.util.List.of(9L, 3L, 9L), 12L).toMilvusExpression())
                .isEqualTo("archive_id in [3,9] and version_id == 12");
        assertThat(new VectorSearchFilter(java.util.List.of(), null).toMilvusExpression()).isEqualTo("archive_id == 0");
        assertThat(new VectorSearchFilter(null, 4L).archiveIds()).isEmpty();
        assertThat(new VectorSearchFilter(java.util.List.of(5L, 2L), null).toMilvusExpression()).isEqualTo("archive_id in [2,5]");
        assertThat(VectorSearchFilter.scoped(java.util.List.of(
                new VectorSearchFilter.ArchiveVersionScope(2, null), new VectorSearchFilter.ArchiveVersionScope(3, 4L)))
                .toMilvusExpression()).isEqualTo("(archive_id in [2]) or ((archive_id == 3 and version_id == 4))");
    }

    @Test
    void rejectsNonPositiveIdentifiers() {
        assertThatThrownBy(() -> new VectorSearchFilter(java.util.List.of(0L), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchFilter(java.util.List.of(2L), 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchFilter(java.util.Arrays.asList(1L, null), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchFilter.ArchiveVersionScope(0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchFilter.ArchiveVersionScope(1, 0L)).isInstanceOf(IllegalArgumentException.class);
    }
}
