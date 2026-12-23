package com.example.prep_exam_system_backend.cache;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地内存缓存实现（app.cache.type=local），用于无 Redis 的开发环境。
 */
@Service
@ConditionalOnProperty(name = "app.cache.type", havingValue = "local")
public class LocalCacheService implements CacheService {

    private record Entry(String value, long expireAt) {
        boolean expired() {
            return expireAt > 0 && System.currentTimeMillis() > expireAt;
        }
    }

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Double>> zsets = new ConcurrentHashMap<>();

    @Override
    public String get(String key) {
        Entry e = store.get(key);
        if (e == null) {
            return null;
        }
        if (e.expired()) {
            store.remove(key);
            return null;
        }
        return e.value();
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        long expireAt = ttl == null ? 0 : System.currentTimeMillis() + ttl.toMillis();
        store.put(key, new Entry(value, expireAt));
    }

    @Override
    public void delete(String key) {
        store.remove(key);
    }

    @Override
    public void zIncr(String key, String member, double delta, Duration ttl) {
        zsets.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).merge(member, delta, Double::sum);
    }

    @Override
    public List<ScoreMember> zTop(String key, int limit) {
        Map<String, Double> map = zsets.get(key);
        if (map == null) {
            return List.of();
        }
        List<ScoreMember> list = new ArrayList<>();
        map.forEach((k, v) -> list.add(new ScoreMember(k, v)));
        list.sort(Comparator.comparingDouble(ScoreMember::score).reversed());
        return new ArrayList<>(list.subList(0, Math.min(limit, list.size())));
    }

    @Override
    public Long zRevRank(String key, String member) {
        Map<String, Double> map = zsets.get(key);
        if (map == null || !map.containsKey(member)) {
            return null;
        }
        double target = map.get(member);
        long rank = map.values().stream().filter(v -> v > target).count();
        return rank;
    }

    @Override
    public Double zScore(String key, String member) {
        Map<String, Double> map = zsets.get(key);
        return map == null ? null : map.get(member);
    }
}
