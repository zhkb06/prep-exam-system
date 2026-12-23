package com.example.prep_exam_system_backend.dao;

import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.dao.auto.SaTokenDaoByObjectFollowString;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 基于 Redis 的 Sa-Token 持久层：让多实例共享登录态（阶段四会话一致性）。
 *
 * <p>实现思路：继承 {@link SaTokenDaoByObjectFollowString}，Object / Session 的
 * JSON 序列化由框架默认方法完成，本类只需实现 String 层的 6 个方法 + searchData。</p>
 *
 * <p>通过 {@code app.session.store=redis} 开关启用；默认（dev/本地）不启用，
 * 使用 Sa-Token 自带的内存 DAO，保证本地 H2 联调无需 Redis 也能启动。</p>
 *
 * <p>key 统一加前缀 {@code satoken:}，与业务缓存（科目/排行榜）隔离，便于清理。</p>
 */
@Component
@ConditionalOnProperty(name = "app.session.store", havingValue = "redis")
@RequiredArgsConstructor
public class RedisSaTokenDao implements SaTokenDaoByObjectFollowString {

    private static final String KEY_PREFIX = "satoken:";

    private final StringRedisTemplate redisTemplate;

    @Override
    public String get(String key) {
        return redisTemplate.opsForValue().get(KEY_PREFIX + key);
    }

    @Override
    public void set(String key, String value, long timeout) {
        String realKey = KEY_PREFIX + key;
        if (timeout == NEVER_EXPIRE) {
            redisTemplate.opsForValue().set(realKey, value);
        } else if (timeout > 0) {
            redisTemplate.opsForValue().set(realKey, value, timeout, TimeUnit.SECONDS);
        }
        // timeout <= NOT_VALUE_EXPIRE（-2）或 0：不存储
    }

    @Override
    public void update(String key, String value) {
        // 保留原 TTL：仅当 key 存在时覆盖 value，不重置过期时间
        String realKey = KEY_PREFIX + key;
        Long ttl = redisTemplate.getExpire(realKey, TimeUnit.SECONDS);
        if (ttl == null || ttl < 0) {
            redisTemplate.opsForValue().set(realKey, value);
        } else {
            redisTemplate.opsForValue().set(realKey, value, ttl, TimeUnit.SECONDS);
        }
    }

    @Override
    public void delete(String key) {
        redisTemplate.delete(KEY_PREFIX + key);
    }

    @Override
    public long getTimeout(String key) {
        Long ttl = redisTemplate.getExpire(KEY_PREFIX + key, TimeUnit.SECONDS);
        if (ttl == null) {
            return NOT_VALUE_EXPIRE;
        }
        if (ttl == -1) {
            return NEVER_EXPIRE;
        }
        return ttl;
    }

    @Override
    public void updateTimeout(String key, long timeout) {
        String realKey = KEY_PREFIX + key;
        if (timeout == NEVER_EXPIRE) {
            redisTemplate.persist(realKey);
        } else if (timeout > 0) {
            redisTemplate.expire(realKey, timeout, TimeUnit.SECONDS);
        } else {
            redisTemplate.delete(realKey);
        }
    }

    @Override
    public List<String> searchData(String prefix, String keyword, int start, int size, boolean sortType) {
        String pattern = KEY_PREFIX + prefix + "*" + (keyword == null ? "" : keyword) + "*";
        List<String> keys = new ArrayList<>();
        try (Cursor<byte[]> cursor = redisTemplate.getConnectionFactory().getConnection()
                .scan(ScanOptions.scanOptions().match(pattern).count(1000).build())) {
            int skipped = 0;
            while (cursor.hasNext()) {
                String key = new String(cursor.next());
                if (skipped++ < start) {
                    continue;
                }
                keys.add(key.substring(KEY_PREFIX.length()));
                if (keys.size() >= size) {
                    break;
                }
            }
        } catch (Exception e) {
            return keys;
        }
        return keys;
    }
}
