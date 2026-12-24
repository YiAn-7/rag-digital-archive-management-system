package cn.edu.archive.rag.index;

import cn.edu.archive.rag.chunk.DocumentChunker;
import cn.edu.archive.rag.parse.DocumentParser;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class IndexJobWorker implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(IndexJobWorker.class);
    private final IndexJobService jobs;
    private final ArchiveVersionDocumentSource documents;
    private final DocumentParser parser;
    private final DocumentChunker chunker;
    private final ThreadPoolExecutor executor;

    public IndexJobWorker(IndexJobService jobs, ArchiveVersionDocumentSource documents,
            DocumentParser parser, DocumentChunker chunker,
            @Value("${archive.rag.worker-threads:2}") int workers,
            @Value("${archive.rag.queue-capacity:32}") int queueCapacity) {
        if (workers < 1 || queueCapacity < 1) throw new IllegalArgumentException("Worker limits must be positive");
        this.jobs = jobs;
        this.documents = documents;
        this.parser = parser;
        this.chunker = chunker;
        this.executor = new ThreadPoolExecutor(workers, workers, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity), new ThreadPoolExecutor.AbortPolicy());
    }

    public void submit(long jobId) {
        try {
            executor.execute(() -> process(jobId));
        } catch (java.util.concurrent.RejectedExecutionException exception) {
            jobs.fail(jobId, "Index worker queue is full");
            throw exception;
        }
    }

    private void process(long jobId) {
        IndexJobService.Job job = jobs.claim(jobId);
        if (job == null) return;
        try {
            var parsed = parser.parse(documents.pathForVersion(job.versionId()));
            jobs.complete(job.id(), job.versionId(), chunker.chunk(parsed));
        } catch (RuntimeException exception) {
            log.warn("Archive indexing failed for job {} with {}", jobId, exception.getClass().getSimpleName());
            jobs.fail(jobId, "Document parsing or chunk persistence failed");
        }
    }

    @Override public void close() { executor.shutdown(); }
}
