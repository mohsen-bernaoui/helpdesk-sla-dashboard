package io.github.mohsenbernaoui.helpdesk.live;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

class QueueCacheTest {

    @Test
    void readsTheDatabaseWhenRedisIsDown() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("down"));
        var cache = new QueueCache(redis, new JsonMapper(), Duration.ofSeconds(30));

        assertThat(cache.get("q", String.class, () -> "from the database")).isEqualTo("from the database");
        assertThatCode(cache::invalidate).doesNotThrowAnyException();
    }

    @Test
    @SuppressWarnings("unchecked")
    void stopsTrustingCachedPagesWhenOneCouldNotBeInvalidated() {
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn("\"old page\"");
        when(values.increment(anyString())).thenThrow(new RedisConnectionFailureException("blip"));
        var cache = new QueueCache(redis, new JsonMapper(), Duration.ofSeconds(30));

        cache.invalidate();

        assertThat(cache.get("q", String.class, () -> "new page")).isEqualTo("new page");
    }
}
