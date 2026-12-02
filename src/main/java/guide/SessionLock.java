package guide;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class SessionLock {
    private static final Duration LEASE = Duration.ofSeconds(60);
    private static final DefaultRedisScript<Long> RENEW = new DefaultRedisScript<>("""
        if redis.call('GET', KEYS[1]) == ARGV[1] then
            return redis.call('PEXPIRE', KEYS[1], ARGV[2])
        end
        return 0
        """, Long.class);
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
        if redis.call('GET', KEYS[1]) == ARGV[1] then
            return redis.call('DEL', KEYS[1])
        end
        return 0
        """, Long.class);

    private final StringRedisTemplate redis;
    private final ScheduledExecutorService renewals = Executors.newScheduledThreadPool(2);

    SessionLock(StringRedisTemplate redis) { this.redis = redis; }

    Lease acquire(String session) {
        String key = "guide:session-lock:" + session;
        String token = UUID.randomUUID().toString();
        try {
            if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, LEASE))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Session already processing a question");
            }
        } catch (DataAccessException e) {
            throw unavailable(e);
        }
        return new Lease(key, token);
    }

    static ResponseStatusException unavailable(Throwable cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Session lock unavailable", cause);
    }

    @PreDestroy
    void shutdown() { renewals.shutdownNow(); }

    final class Lease implements AutoCloseable {
        final String key;
        final String token;
        private final ScheduledFuture<?> renewal;

        private Lease(String key, String token) {
            this.key = key;
            this.token = token;
            this.renewal = renewals.scheduleWithFixedDelay(this::renew, 15, 15, TimeUnit.SECONDS);
        }

        private void renew() {
            try {
                redis.execute(RENEW, List.of(key), token, Long.toString(LEASE.toMillis()));
            } catch (DataAccessException e) {
                // A later renewal can recover while the token still owns the lease.
                System.err.println("Could not renew chat session lock.");
            }
        }

        @Override
        public void close() {
            renewal.cancel(false);
            try {
                redis.execute(RELEASE, List.of(key), token);
            } catch (DataAccessException e) {
                // The TTL releases the lock if Redis cannot be reached.
                System.err.println("Could not release chat session lock.");
            }
        }
    }
}
