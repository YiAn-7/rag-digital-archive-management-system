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
    }

    @Test
    void rejectsNonPositiveIdentifiers() {
        assertThatThrownBy(() -> new VectorSearchFilter(java.util.List.of(0L), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchFilter(java.util.List.of(2L), 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchFilter(java.util.Arrays.asList(1L, null), null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
