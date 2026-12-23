package com.example.prep_exam_system_backend.cache;

import java.time.Duration;
import java.util.List;

/**
 * 缓存服务抽象：生产使用 Redis，本地开发可切换为内存实现
 */
public interface CacheService {

    String get(String key);

    void set(String key, String value, Duration ttl);

    void delete(String key);

    /** 有序集合累加分数（学习排行榜） */
    void zIncr(String key, String member, double delta, Duration ttl);

    /** 按分数从高到低取前 limit 名 */
    List<ScoreMember> zTop(String key, int limit);

    /** 降序排名，从 0 开始 */
    Long zRevRank(String key, String member);

    Double zScore(String key, String member);

    record ScoreMember(String member, double score) {
    }
}
