package com.example.prep_exam_system_backend;

import com.example.prep_exam_system_backend.dao.RedisSaTokenDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 验证 Redis Sa-Token DAO 的核心 String 层行为（不依赖真实 Redis） */
class RedisSaTokenDaoTest {

    private StringRedisTemplate template;
    private ValueOperations<String, String> valueOps;
    private RedisSaTokenDao dao;

    @BeforeEach
    void setUp() {
        template = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(valueOps);
        dao = new RedisSaTokenDao(template);
    }

    @Test
    void setWithTimeoutWritesPrefixedKeyAndExpiry() {
        dao.set("login:token:abc", "xyz", 3600);
        verify(valueOps).set("satoken:login:token:abc", "xyz", 3600, TimeUnit.SECONDS);
    }

    @Test
    void setWithNeverExpirePersistsWithoutTtl() {
        dao.set("session:abc", "v", RedisSaTokenDao.NEVER_EXPIRE);
        verify(valueOps).set("satoken:session:abc", "v");
        verify(valueOps, never()).set(anyString(), anyString(), anyLong(), eq(TimeUnit.SECONDS));
    }

    @Test
    void getReadsPrefixedKey() {
        when(valueOps.get("satoken:login:token:abc")).thenReturn("xyz");
        org.junit.jupiter.api.Assertions.assertEquals("xyz", dao.get("login:token:abc"));
    }

    @Test
    void deleteRemovesPrefixedKey() {
        dao.delete("login:token:abc");
        verify(template).delete("satoken:login:token:abc");
    }

    @Test
    void updatePreservesExistingTtl() {
        when(template.getExpire("satoken:login:token:abc", TimeUnit.SECONDS)).thenReturn(120L);
        dao.update("login:token:abc", "new");
        verify(valueOps).set("satoken:login:token:abc", "new", 120L, TimeUnit.SECONDS);
    }
}
