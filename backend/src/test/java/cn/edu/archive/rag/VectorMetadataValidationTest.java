package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.edu.archive.rag.vector.VectorRecord;
import cn.edu.archive.rag.vector.VectorSearchHit;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class VectorMetadataValidationTest {
    private static VectorRecord record(String chunkId, long archiveId, long versionId, int chunkIndex, String content,
            int page, int start, int end, String hash, String model, List<Float> vector) {
        return new VectorRecord(chunkId, archiveId, versionId, chunkIndex, content, page, start, end, hash, model, vector);
    }

    @Test
    void vectorRecordsRequireStableIdentityContentAndFiniteShape() {
        assertThatThrownBy(() -> record(" ", 1, 1, 0, "content", 1, 1, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 0, 1, 0, "content", 1, 1, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 0, 0, "content", 1, 1, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, -1, "content", 1, 1, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, " ", 1, 1, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 0, 1, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 1, 0, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 1, 2, 1, "hash", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 1, 1, 1, " ", "model", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 1, 1, 1, "hash", " ", List.of(1f)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 1, 1, 1, "hash", "model", List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> record("id", 1, 1, 0, "content", 1, 1, 1, "hash", "model", null))
                .isInstanceOf(IllegalArgumentException.class);

        var input = new ArrayList<>(List.of(1f, 2f));
        var valid = record("id", 1, 1, 0, "content", 1, 1, 1, "hash", "model", input);
        input.clear();
        assertThat(valid.vector()).containsExactly(1f, 2f);
    }

    @Test
    void searchHitsRejectInvalidMetadataAndScores() {
        var valid = new VectorSearchHit("id", 1, 1, 0, "content", 1, 1, 1, "hash", "model", 0.8f);
        assertThat(valid.score()).isEqualTo(0.8f);
        assertThatThrownBy(() -> new VectorSearchHit(" ", 1, 1, 0, "content", 1, 1, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 0, 1, 0, "content", 1, 1, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 0, 0, "content", 1, 1, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, -1, "content", 1, 1, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, null, 1, 1, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, "content", 0, 1, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, "content", 1, 0, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, "content", 1, 2, 1, "hash", "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, "content", 1, 1, 1, null, "model", 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, "content", 1, 1, 1, "hash", null, 0.8f))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new VectorSearchHit("id", 1, 1, 0, "content", 1, 1, 1, "hash", "model", Float.NaN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
