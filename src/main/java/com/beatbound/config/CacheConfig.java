package com.beatbound.config;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.beatbound.dto.SongDto;
import com.beatbound.dto.SongPage;

/**
 * Turns on @Cacheable. The cache backend comes from spring.cache.type: redis normally, "none" to
 * switch caching off (for measuring), "simple" (in-memory) in tests.
 */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    public static final String SONGS = "songs";          // one song by id
    public static final String SONG_PAGES = "songPages"; // a page of the catalogue
    public static final String SONG_SEARCH = "songSearch"; // a page of search results

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    /**
     * Stores values as plain JSON with a fixed type per cache, e.g. {"id":"1","title":...}.
     * The alternative (GenericJackson2JsonRedisSerializer) writes the Java class name into every
     * value and trusts it when reading back, which is bigger and lets whoever can write to Redis
     * pick which class gets deserialized.
     */
    @Bean
    RedisCacheManagerBuilderCustomizer redisCaches(ObjectMapper objectMapper,
            @Value("${spring.cache.redis.time-to-live:10m}") Duration ttl) {
        ObjectMapper mapper = objectMapper.copy();
        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues();
        return builder -> builder
                .withCacheConfiguration(SONGS, base.serializeValuesWith(
                        SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(mapper, SongDto.class))))
                .withCacheConfiguration(SONG_PAGES, base.serializeValuesWith(
                        SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(mapper, SongPage.class))))
                .withCacheConfiguration(SONG_SEARCH, base.serializeValuesWith(
                        SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(mapper, SongPage.class))));
    }

    /**
     * The cache is an optimization, not a dependency: if Redis is down or slow (timeouts are 200ms,
     * see application.yml), log it and carry on as a cache miss, so requests are served from
     * Postgres instead of failing with a 500.
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache get failed ({}:{}), reading from DB: {}", cache.getName(), key, e.toString());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache put failed ({}:{}): {}", cache.getName(), key, e.toString());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache evict failed ({}:{}): {}", cache.getName(), key, e.toString());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache clear failed ({}): {}", cache.getName(), e.toString());
            }
        };
    }
}
