package io.github.mohsenbernaoui.helpdesk.live;

import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Caches queue pages in Redis. Every key carries a generation number that is raised after each
 * committed change, so a page read before the change can never be served after it.
 * Redis is optional at runtime: any failure falls back to the database.
 */
@Component
public class QueueCache {

    private static final Logger log = LoggerFactory.getLogger(QueueCache.class);
    private static final String GENERATION = "helpdesk:queue:generation";

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Duration ttl;

    public QueueCache(StringRedisTemplate redis, JsonMapper json,
            @Value("${helpdesk.cache.queue-ttl}") Duration ttl) {
        this.redis = redis;
        this.json = json;
        this.ttl = ttl;
    }

    /** Set while a failed invalidation could still leave an old page in Redis. */
    private volatile Long distrustUntil;

    public <T> T get(String query, Class<T> type, Supplier<T> load) {
        Long until = distrustUntil;
        if (until != null && System.nanoTime() - until < 0) {
            return load.get();
        }
        String key = null;
        try {
            key = "helpdesk:queue:" + redis.opsForValue().get(GENERATION) + ":" + query;
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                return json.readValue(cached, type);
            }
        } catch (DataAccessException | JacksonException e) {
            log.warn("Queue cache unavailable: {}", e.getMessage());
        }
        T value = load.get();
        if (key != null) {
            try {
                redis.opsForValue().set(key, json.writeValueAsString(value), ttl);
            } catch (DataAccessException | JacksonException e) {
                log.warn("Queue cache not written: {}", e.getMessage());
            }
        }
        return value;
    }

    public void invalidate() {
        try {
            redis.opsForValue().increment(GENERATION);
            distrustUntil = null;
        } catch (DataAccessException e) {
            distrustUntil = System.nanoTime() + ttl.toNanos();
            log.warn("Queue cache not invalidated, pages expire within {}: {}", ttl, e.getMessage());
        }
    }
}
