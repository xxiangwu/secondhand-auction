package com.auction.cache;


import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.auction.constant.RedisConstants;
import com.auction.enumeration.ResultCode;
import com.auction.exception.BusinessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

@Component
public class CacheClient {

    private final StringRedisTemplate stringRedisTemplate;

    public CacheClient(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public void set(String key, Object value, Long time, TimeUnit unit){
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);

    }

    public <R,ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit){
        String key = keyPrefix + id;

        //从redis中查询商品缓存
        String json = stringRedisTemplate.opsForValue().get(key);

        //判断是否为空
        if (StrUtil.isNotBlank(json)){
            //存在直接返回
            return JSONUtil.toBean(json, type);
        }
        //判断是否命中空值
        if(json != null){
           return null;
        }

        R r = dbFallback.apply(id);
        if (r == null){
            //将空值写入redis
            stringRedisTemplate.opsForValue().set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
            throw new BusinessException(ResultCode.ITEM_NOT_FOUND);
        }
        //写入redis
        this.set(key, r, time, unit);
        return r;
    }


    public <R,ID> R queryWithMutex(String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time, TimeUnit unit){
        String key = keyPrefix + id;
        for(int retry = 0; retry < 20; retry++){
            //查询缓存
            String json = stringRedisTemplate.opsForValue().get(key);
            //判断是否为空
            if (StrUtil.isNotBlank(json)){
                //存在直接返回
                return JSONUtil.toBean(json, type);
            }
            //判断是否命中空值
            if(json != null){
                return null;
            }
            //缓存未命中
            //获取互斥锁
            String lockKey = RedisConstants.LOCK_ITEM_KEY + id;
            boolean isLocked = tryLock(lockKey);
            if(!isLocked){
                //没抢到锁
                try{
                    Thread.sleep(50);
                }catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                continue;
            }
            try {
                // Double Check：重新查一次 Redis（可能等锁期间前一个线程已经写好了）
                json = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isNotBlank(json)) {
                    return JSONUtil.toBean(json, type);
                }
                if (json != null) {
                    return null;
                }
                // 还是没命中，查数据库并写回 Redis
                R r = dbFallback.apply(id);
                if (r == null) {
                    stringRedisTemplate.opsForValue().set(key, "", RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                    return null;
                }
                this.set(key, r, time, unit);
                return r;
            } finally {
                // 只有抢到锁的线程会走到这里，重建完立刻释放互斥锁
                unlock(lockKey);
            }
        }
        // 4. 兜底：循环 20 次还没等到缓存，直接查一次库，防止死等
        return dbFallback.apply(id);
        }






    //加互斥锁
    private boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key,UUID.randomUUID().toString(),RedisConstants.LOCK_ITEM_TTL, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    //单一查询释放互斥锁
    public void unlock(String key){
        stringRedisTemplate.delete(key);
    }

    //释放锁
    public void deleteAfterCommit(String key) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    stringRedisTemplate.delete(key);
                }
            });
        } else {
            stringRedisTemplate.delete(key);
        }
    }


}
