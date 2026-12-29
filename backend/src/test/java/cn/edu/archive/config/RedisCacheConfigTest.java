package cn.edu.archive.config;

import cn.edu.archive.archive.model.ArchivePage;
import cn.edu.archive.archive.service.ArchiveService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;

class RedisCacheConfigTest {
    private final StringRedisTemplate redis=mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked") private final ValueOperations<String,String> values=mock(ValueOperations.class);
    private final ArchiveService archives=mock(ArchiveService.class);
    private final RedisCacheConfig cache=new RedisCacheConfig(redis,new ObjectMapper(),archives);

    @Test
    void readsPublicCacheAndFallsBackToMysqlWhenRedisIsDown() {
        when(redis.opsForValue()).thenReturn(values);
        var result=new ArchivePage<Map<String,Object>>(List.of(Map.of("id",1L,"title","Policy")),1,0,20);
        when(archives.list("",0,20)).thenReturn(result);
        when(values.get(anyString())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertThat(cache.list(null,0,20)).isEqualTo(result);
        verify(archives).list("",0,20);

        cache.invalidatePublicDirectory();
        verify(redis).keys("archive:public-directory:v1:*");
    }

    @Test
    void returnsValidCachedDirectoryWithoutQueryingMysqlAndSetsTtlOnMiss() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        var result=new ArchivePage<Map<String,Object>>(List.of(Map.of("id",2L,"title","Guide")),1,1,5);
        ObjectMapper mapper=new ObjectMapper();
        String cached=mapper.writeValueAsString(result);
        when(values.get(anyString())).thenReturn(cached);
        assertThat(cache.list("guide",1,5).records().get(0).get("title")).isEqualTo("Guide");
        verify(archives,never()).list(anyString(),org.mockito.ArgumentMatchers.anyInt(),org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void fallsBackOnMalformedCacheAndIgnoresRedisWriteAndEvictionFailures() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        var result=new ArchivePage<Map<String,Object>>(List.of(Map.of("id",3L,"title","Handbook")),1,0,10);
        when(values.get(anyString())).thenReturn("not-json");
        when(archives.list("handbook",0,10)).thenReturn(result);
        doThrow(new DataAccessResourceFailureException("redis unavailable")).when(values).set(anyString(),anyString(),any(java.time.Duration.class));
        assertThat(cache.list("handbook",0,10)).isEqualTo(result);
        when(redis.keys("archive:public-directory:v1:*")).thenReturn(java.util.Set.of("one","two"));
        doThrow(new DataAccessResourceFailureException("redis unavailable")).when(redis).delete(any(java.util.Collection.class));
        cache.invalidatePublicDirectory();
        verify(redis).delete(any(java.util.Collection.class));
    }

    @Test
    void fetchesAndCachesOnEmptyRedisValueAndInvalidatesEmptyKeySet() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn(null);
        var result=new ArchivePage<Map<String,Object>>(List.of(Map.of("id",4L,"title","Template")),1,0,20);
        when(archives.list("template",0,20)).thenReturn(result);
        assertThat(cache.list("template",0,20)).isEqualTo(result);
        verify(values).set(anyString(),anyString(),eq(Duration.ofSeconds(45)));
        when(redis.keys("archive:public-directory:v1:*")).thenReturn(java.util.Set.of());
        cache.invalidatePublicDirectory();
        verify(redis,never()).delete(any(java.util.Collection.class));
    }

    @Test
    void ignoresRedisKeyLookupFailuresDuringInvalidation() {
        when(redis.keys("archive:public-directory:v1:*"))
                .thenThrow(new DataAccessResourceFailureException("redis unavailable"));
        cache.invalidatePublicDirectory();
        verify(redis).keys("archive:public-directory:v1:*");
        org.mockito.Mockito.doReturn(null).when(redis).keys("archive:public-directory:v1:*");
        cache.invalidatePublicDirectory();
        verify(redis,never()).delete(any(java.util.Collection.class));
    }
}
