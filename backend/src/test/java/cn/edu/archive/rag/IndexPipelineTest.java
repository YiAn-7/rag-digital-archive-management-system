package cn.edu.archive.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.timeout;

import cn.edu.archive.rag.chunk.DocumentChunker;
import cn.edu.archive.rag.embedding.EmbeddingClient;
import cn.edu.archive.rag.index.ArchiveVersionDocumentSource;
import cn.edu.archive.rag.index.IndexJobService;
import cn.edu.archive.rag.index.IndexJobWorker;
import cn.edu.archive.rag.index.IndexPipeline;
import cn.edu.archive.rag.parse.DocumentParser;
import cn.edu.archive.rag.parse.ParsedBlock;
import cn.edu.archive.rag.parse.ParsedDocument;
import cn.edu.archive.rag.vector.VectorRecord;
import cn.edu.archive.rag.vector.VectorStore;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class IndexPipelineTest {
    private final IndexJobService jobs = mock(IndexJobService.class);
    private final ArchiveVersionDocumentSource documents = mock(ArchiveVersionDocumentSource.class);
    private final VectorStore vectors = mock(VectorStore.class);
    private final IndexJobService.Job job = new IndexJobService.Job(11, 21, 0);

    @Test
    void embedsAndUpsertsBeforeMarkingMetadataComplete() {
        DocumentParser parser = file -> new ParsedDocument(List.of(new ParsedBlock("retention schedule", 2, 3)));
        when(documents.pathForVersion(21)).thenReturn(Path.of("D:/archive/21.docx"));
        when(documents.archiveIdForVersion(21)).thenReturn(7L);
        EmbeddingClient embeddings = texts -> {
            assertThat(texts).containsExactly("retention schedule");
            return List.of(new float[] {0.1f, 0.2f});
        };
        List<VectorRecord> upserted = new ArrayList<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            upserted.addAll(invocation.getArgument(0));
            return null;
        }).when(vectors).upsert(anyList());
        var pipeline = new IndexPipeline(jobs, documents, parser, new DocumentChunker(100, 0),
                embeddings, vectors, "test-embedding-v1", 2, 32);

        pipeline.process(job);

        assertThat(upserted).hasSize(1);
        assertThat(upserted.get(0).archiveId()).isEqualTo(7);
        assertThat(upserted.get(0).versionId()).isEqualTo(21);
        assertThat(upserted.get(0).vector()).containsExactly(0.1f, 0.2f);
        verify(jobs).complete(org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.eq(21L),
                org.mockito.ArgumentMatchers.argThat(chunks -> chunks.size() == 1));
    }

    @Test
    void rejectsInvalidEmbeddingBeforeAnyVectorOrMetadataWrite() {
        DocumentParser parser = file -> new ParsedDocument(List.of(new ParsedBlock("first", 1, 1)));
        when(documents.pathForVersion(21)).thenReturn(Path.of("D:/archive/21.docx"));
        EmbeddingClient embeddings = texts -> List.of(new float[] {Float.NaN, 0.3f});
        var pipeline = new IndexPipeline(jobs, documents, parser, new DocumentChunker(100, 0),
                embeddings, vectors, "test-embedding-v1", 2, 32);

        assertThatThrownBy(() -> pipeline.process(job)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non-finite");

        verify(vectors, never()).upsert(anyList());
        verify(jobs, never()).complete(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(), anyList());
    }

    @Test
    void usesStableChunkIdsForRetryAndRejectsBadProviderResponseCount() {
        DocumentParser parser = file -> new ParsedDocument(List.of(new ParsedBlock("same text", 1, 1)));
        when(documents.pathForVersion(21)).thenReturn(Path.of("D:/archive/21.txt"));
        when(documents.archiveIdForVersion(21)).thenReturn(7L);
        List<VectorRecord> ids = new ArrayList<>();
        org.mockito.Mockito.doAnswer(invocation -> {
            ids.addAll(invocation.getArgument(0));
            return null;
        }).when(vectors).upsert(anyList());
        var pipeline = new IndexPipeline(jobs, documents, parser, new DocumentChunker(100, 0),
                texts -> List.of(new float[] {0.4f, 0.5f}), vectors, "test-embedding-v1", 2, 32);

        pipeline.process(job);
        pipeline.process(job);

        assertThat(ids).hasSize(2).extracting(VectorRecord::chunkId).containsOnly(ids.get(0).chunkId());
        verify(jobs, times(2)).complete(org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.eq(21L), anyList());

        var mismatch = new IndexPipeline(jobs, documents, parser, new DocumentChunker(100, 0),
                texts -> List.of(), vectors, "test-embedding-v1", 2, 32);
        assertThatThrownBy(() -> mismatch.process(job)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("count");
    }

    @Test
    void embedsChunksInBoundedBatchesAndWritesOnlyAfterAllBatchesSucceed() {
        DocumentParser parser = file -> new ParsedDocument(List.of(
                new ParsedBlock("alpha", 1, 1), new ParsedBlock("bravo", 1, 2), new ParsedBlock("charlie", 1, 3)));
        when(documents.pathForVersion(21)).thenReturn(Path.of("D:/archive/21.txt"));
        when(documents.archiveIdForVersion(21)).thenReturn(7L);
        List<Integer> batchSizes = new ArrayList<>();
        EmbeddingClient embeddings = texts -> {
            batchSizes.add(texts.size());
            return texts.stream().map(ignored -> new float[] {0.1f, 0.2f}).toList();
        };
        var pipeline = new IndexPipeline(jobs, documents, parser, new DocumentChunker(5, 0), embeddings,
                vectors, "test-embedding-v1", 2, 2);

        pipeline.process(job);

        assertThat(batchSizes).containsExactly(2, 2);
        verify(vectors).upsert(org.mockito.ArgumentMatchers.argThat(records -> records.size() == 4));
        verify(jobs).complete(org.mockito.ArgumentMatchers.eq(11L), org.mockito.ArgumentMatchers.eq(21L),
                org.mockito.ArgumentMatchers.argThat(chunks -> chunks.size() == 4));
    }

    @Test
    void workerMarksFailedEmbeddingJobForExplicitRetry() {
        IndexJobService workerJobs = mock(IndexJobService.class);
        IndexPipeline failingPipeline = mock(IndexPipeline.class);
        when(workerJobs.claim(11)).thenReturn(job);
        org.mockito.Mockito.doThrow(new IllegalStateException("provider details must stay private"))
                .when(failingPipeline).process(job);

        try (var worker = new IndexJobWorker(workerJobs, failingPipeline, 1, 1)) {
            worker.submit(11);
            verify(workerJobs, timeout(2_000)).fail(org.mockito.ArgumentMatchers.eq(11L),
                    org.mockito.ArgumentMatchers.contains("embedding"));
        }
        verify(workerJobs, never()).complete(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(), anyList());
    }

    @Test
    void workerDoesNotRepeatAlreadyClaimedJobAndRejectsAnOverfullQueue() throws Exception {
        IndexJobService workerJobs = mock(IndexJobService.class);
        IndexPipeline blockingPipeline = mock(IndexPipeline.class);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(workerJobs.claim(11)).thenReturn(job);
        org.mockito.Mockito.doAnswer(invocation -> {
            entered.countDown();
            release.await(2, TimeUnit.SECONDS);
            return null;
        }).when(blockingPipeline).process(job);
        when(workerJobs.claim(12)).thenReturn(job);
        when(workerJobs.claim(13)).thenReturn(job);

        try (var worker = new IndexJobWorker(workerJobs, blockingPipeline, 1, 1)) {
            worker.submit(11);
            assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
            worker.submit(12);
            assertThatThrownBy(() -> worker.submit(13)).isInstanceOf(java.util.concurrent.RejectedExecutionException.class);
            verify(workerJobs).fail(13, "Index worker queue is full");
            release.countDown();
            verify(blockingPipeline, timeout(2_000).times(2)).process(job);
        }
    }

    @Test
    void rejectsInvalidJobsConfigurationEmptyDocumentsAndInvalidEmbeddingShapes() {
        var validParser = (DocumentParser) file -> new ParsedDocument(List.of(new ParsedBlock("chunk", 1, 1)));
        var validPipeline = new IndexPipeline(jobs, documents, validParser, new DocumentChunker(100, 0),
                texts -> List.of(new float[] {1f, 2f}), vectors, "model", 2, 1);
        assertThatThrownBy(() -> validPipeline.process(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> validPipeline.process(new IndexJobService.Job(0, 21, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IndexPipeline(jobs, documents, validParser, new DocumentChunker(100, 0),
                texts -> List.of(), vectors, "", 0, 0).process(job)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new IndexPipeline(jobs, documents, validParser, new DocumentChunker(100, 0),
                texts -> List.of(), vectors, "model", 0, 1).process(job)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new IndexPipeline(jobs, documents, validParser, new DocumentChunker(100, 0),
                texts -> List.of(), vectors, "model", 2, 101).process(job)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new IndexPipeline(jobs, documents, file -> new ParsedDocument(List.of()),
                new DocumentChunker(100, 0), texts -> List.of(), vectors, "model", 2, 1).process(job))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("no indexable");

        when(documents.pathForVersion(21)).thenReturn(Path.of("D:/archive/21.txt"));
        when(documents.archiveIdForVersion(21)).thenReturn(7L);
        assertThatThrownBy(() -> new IndexPipeline(jobs, documents, validParser, new DocumentChunker(100, 0),
                texts -> null, vectors, "model", 2, 1).process(job)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("count");
        assertThatThrownBy(() -> new IndexPipeline(jobs, documents, validParser, new DocumentChunker(100, 0),
                texts -> List.of(new float[] {1f}), vectors, "model", 2, 1).process(job))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("dimension");
    }

    @Test
    void workerSkipsJobsThatAnotherWorkerAlreadyClaimedAndValidatesQueueLimits() {
        IndexJobService workerJobs = mock(IndexJobService.class);
        IndexPipeline pipeline = mock(IndexPipeline.class);
        when(workerJobs.claim(11)).thenReturn(null);
        try (var worker = new IndexJobWorker(workerJobs, pipeline, 1, 1)) {
            worker.submit(11);
            verify(workerJobs, timeout(2_000)).claim(11);
            verify(pipeline, never()).process(org.mockito.ArgumentMatchers.any());
        }
        assertThatThrownBy(() -> new IndexJobWorker(workerJobs, pipeline, 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new IndexJobWorker(workerJobs, pipeline, 1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
