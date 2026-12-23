package com.example.prep_exam_system_backend.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Redis 缓存实现（app.cache.type=redis，默认生产模式）。
 * Redis 异常时降级到本地内存缓存，保证业务可用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.cache.type", havingValue = "redis", matchIfMissing = true)
public class RedisCacheService implements CacheService {

    private final StringRedisTemplate redisTemplate;
    private final LocalCacheService fallback = new LocalCacheService();

    @Override
    public String get(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("Redis get 失败，降级本地缓存: {}", e.getMessage());
            return fallback.get(key);
        }
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, value, ttl);
        } catch (Exception e) {
            log.warn("Redis set 失败，降级本地缓存: {}", e.getMessage());
            fallback.set(key, value, ttl);
        }
    }

    @Override
    public void delete(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("Redis delete 失败: {}", e.getMessage());
        }
        fallback.delete(key);
    }

    @Override
    public void zIncr(String key, String member, double delta, Duration ttl) {
        try {
            redisTemplate.opsForZSet().incrementScore(key, member, delta);
            if (ttl != null) {
                redisTemplate.expire(key, ttl);
            }
        } catch (Exception e) {
            log.warn("Redis zIncr 失败，降级本地缓存: {}", e.getMessage());
            fallback.zIncr(key, member, delta, ttl);
        }
    }

    @Override
    public List<ScoreMember> zTop(String key, int limit) {
        try {
            Set<ZSetOperations.TypedTuple<String>> tuples = redisTemplate.opsForZSet().reverseRangeWithScores(key, 0, limit - 1);
            List<ScoreMember> list = new ArrayList<>();
            if (tuples != null) {
                for (ZSetOperations.TypedTuple<String> t : tuples) {
                    if (t.getValue() != null && t.getScore() != null) {
                        list.add(new ScoreMember(t.getValue(), t.getScore()));
                    }
                }
            }
            return list;
        } catch (Exception e) {
            log.warn("Redis zTop 失败，降级本地缓存: {}", e.getMessage());
            return fallback.zTop(key, limit);
        }
    }

    @Override
    public Long zRevRank(String key, String member) {
        try {
            return redisTemplate.opsForZSet().reverseRank(key, member);
        } catch (Exception e) {
            log.warn("Redis zRevRank 失败，降级本地缓存: {}", e.getMessage());
            return fallback.zRevRank(key, member);
        }
    }

    @Override
    public Double zScore(String key, String member) {
        try {
            return redisTemplate.opsForZSet().score(key, member);
        } catch (Exception e) {
            log.warn("Redis zScore 失败，降级本地缓存: {}", e.getMessage());
            return fallback.zScore(key, member);
        }
    }
}
