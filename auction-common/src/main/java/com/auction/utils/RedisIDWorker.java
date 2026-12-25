package com.auction.utils;


import com.auction.constant.RedisConstants;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

@Component
public class RedisIDWorker {

    private StringRedisTemplate stringRedisTemplate;

    public RedisIDWorker(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }



    /**
     * 开始时间戳
     */
    private static final long BEGIN_TIMESTAMP = 1735689600L;

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy:MM:dd");


    public long nextId(String keyPrefix) {
        //生成当前时间戳
        LocalDateTime now = LocalDateTime.now();
        long nowSecond = now.toEpochSecond(ZoneOffset.UTC);
        long timestamp = nowSecond - BEGIN_TIMESTAMP;
        //生成序列号
        //获取当前日期精确到天
        String date = now.format(DATE_TIME_FORMATTER);
        String key = RedisConstants.ID_WORKER_KEY + keyPrefix + ":" + date;
        long count = stringRedisTemplate.opsForValue().increment(key);
        if (count == 1){
            stringRedisTemplate.expire(RedisConstants.ID_WORKER_KEY + keyPrefix + ":" + date, 48, TimeUnit.HOURS);
        }
        return timestamp << 32 | count;
    }
}
