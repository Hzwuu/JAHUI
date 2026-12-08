package com.moontarot.module.reading.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.moontarot.common.enums.InterpretationAttemptStatus;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationStatus;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.reading.ai.InterpretationExecutionStore;
import com.moontarot.module.reading.dto.CreateReadingRequest;
import com.moontarot.module.reading.dto.ReadingDetail;
import com.moontarot.module.reading.entity.TarotInterpretation;
import com.moontarot.module.reading.entity.TarotInterpretationAttempt;
import com.moontarot.module.reading.mapper.TarotInterpretationAttemptMapper;
import com.moontarot.module.reading.mapper.TarotInterpretationMapper;
import com.moontarot.module.user.dto.AuthResponse;
import com.moontarot.module.user.dto.RegisterRequest;
import com.moontarot.module.user.entity.User;
import com.moontarot.module.user.mapper.UserMapper;
import com.moontarot.module.user.service.AuthService;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * 真实 MySQL 并发集成测试(MOONTAROT_RUN_MYSQL_IT=true 时才会运行)。
 *
 * <p>目的:验证“同一用户最多 1 个 PENDING”在 MySQL 8 默认 REPEATABLE READ 下
 * 由用户行锁 + 锁定后首次普通读保证,而不是依赖两个请求偶然顺序执行。
 *
 * <p>测试数据库必须预先创建,URL/账号通过环境变量注入,禁止指向开发库:
 * MOONTAROT_RUN_MYSQL_IT=true
 * MOONTAROT_IT_DB_URL=jdbc:mysql://127.0.0.1:33418/jahui_ai_it
 * MOONTAROT_IT_DB_USERNAME=...
 * MOONTAROT_IT_DB_PASSWORD=...
 *
 * <p>Worker/Reconciler 均关闭;Provider 不会收到真实请求。
 */
@SpringBootTest(properties = {
        "app.ai.worker.enabled=false",
        "app.ai.reconciler.enabled=false",
        "app.ai.deepseek.api-key=test-key-not-real",
        "app.ai.deepseek.model=test-model",
        "spring.datasource.hikari.maximum-pool-size=8"
})
@Import(GateConfig.class)
@EnabledIfEnvironmentVariable(named = "MOONTAROT_RUN_MYSQL_IT", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InterpretationTaskConcurrencyMySQLIT {

    private static final String PASSWORD = "password123";
    private static final long WAIT_SECONDS = 20;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", InterpretationTaskConcurrencyMySQLIT::isolatedJdbcUrl);
        registry.add("spring.datasource.username",
                () -> envOrDefault("MOONTAROT_IT_DB_USERNAME", "root"));
        registry.add("spring.datasource.password",
                () -> envOrDefault("MOONTAROT_IT_DB_PASSWORD", ""));
    }

    private static String isolatedJdbcUrl() {
        String url = requiredEnv("MOONTAROT_IT_DB_URL");
        if (!url.matches("jdbc:mysql://127\\.0\\.0\\.1:(?!3306/|33368/|33369/)\\d{4,5}/jahui_ai_it")) {
            throw new IllegalStateException("MySQL IT requires a dedicated loopback jahui_ai_it database");
        }
        return url;
    }

    @Autowired
    private DataSource dataSource;
    @Autowired
    private AuthService authService;
    @Autowired
    private ReadingService readingService;
    @Autowired
    private InterpretationTaskService taskService;
    @Autowired
    private TarotInterpretationMapper interpretationMapper;
    @Autowired
    private TarotInterpretationAttemptMapper attemptMapper;
    @Autowired
    private InterpretationExecutionStore executionStore;

    @Autowired
    private UserMapper userMapper;

    @BeforeAll
    void loadSchemaAndSeed() throws Exception {
        try (var connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, sqlResource("schema.sql"));
            ScriptUtils.executeSqlScript(connection, sqlResource("seed.sql"));
        }
    }

    @BeforeEach
    void clearInterpretationState() {
        attemptMapper.delete(new LambdaQueryWrapper<>());
        interpretationMapper.delete(new LambdaQueryWrapper<>());
    }

    @AfterEach
    void clearGate() {
        GateConfig.ACTIVE_GATE.set(null);
    }

    @Test
    @DisplayName("两个不同 reading 的 create 并发时只产生一个 PENDING")
    void concurrentCreatesLeaveOnePending() throws Exception {
        User user = registerUser();
        ReadingDetail firstReading = readingService.create(user.getId(),
                new CreateReadingRequest("single", "第一个并发请求", false));
        ReadingDetail secondReading = readingService.create(user.getId(),
                new CreateReadingRequest("single", "第二个并发请求", false));

        P11LockGate gate = installLockGate();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> first = executor.submit(
                    () -> create(user.getId(), firstReading.sessionId()));
            assertTrue(gate.firstLockAcquired.await(WAIT_SECONDS, TimeUnit.SECONDS),
                    "第一个请求没有进入用户锁");

            Future<Outcome> second = executor.submit(
                    () -> create(user.getId(), secondReading.sessionId()));
            assertTrue(gate.secondReachedLock.await(WAIT_SECONDS, TimeUnit.SECONDS),
                    "第二个请求没有到达用户锁");

            gate.allowFirstToProceed.countDown();
            Outcome firstResult = first.get(WAIT_SECONDS, TimeUnit.SECONDS);
            gate.firstRequestFinished.countDown();
            Outcome secondResult = second.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertTrue(firstResult.success(), "第一个请求应成功");
            assertFalse(secondResult.success(), "第二个请求应得到业务冲突");
            assertEquals(409, secondResult.errorCode());
            assertEquals(1, interpretationMapper.countPendingByUser(user.getId()));
            assertEquals(1, interpretationsForSessions(firstReading.sessionId(),
                    secondReading.sessionId()).size());

            Outcome repeated = create(user.getId(), firstReading.sessionId());
            assertTrue(repeated.success(), "同一 session 重复 create 应幂等返回已有任务");
            assertEquals(1, interpretationMapper.countPendingByUser(user.getId()));
            assertEquals(1, interpretationsForSessions(firstReading.sessionId(),
                    secondReading.sessionId()).size(), "重复 create 不应新增任务");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("两个不同 FAILED 任务并发 retry 时只产生一个 PENDING")
    void concurrentRetriesDoNotBypassPendingLimit() throws Exception {
        User user = registerUser();
        ReadingDetail firstReading = readingService.create(user.getId(),
                new CreateReadingRequest("single", "第一个 retry", false));
        ReadingDetail secondReading = readingService.create(user.getId(),
                new CreateReadingRequest("single", "第二个 retry", false));
        insertFailedTask(firstReading.sessionId());
        insertFailedTask(secondReading.sessionId());

        P11LockGate gate = installLockGate();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> first = executor.submit(
                    () -> retry(user.getId(), firstReading.sessionId()));
            assertTrue(gate.firstLockAcquired.await(WAIT_SECONDS, TimeUnit.SECONDS),
                    "第一个 retry 没有进入用户锁");

            Future<Outcome> second = executor.submit(
                    () -> retry(user.getId(), secondReading.sessionId()));
            assertTrue(gate.secondReachedLock.await(WAIT_SECONDS, TimeUnit.SECONDS),
                    "第二个 retry 没有到达用户锁");

            gate.allowFirstToProceed.countDown();
            Outcome firstResult = first.get(WAIT_SECONDS, TimeUnit.SECONDS);
            gate.firstRequestFinished.countDown();
            Outcome secondResult = second.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertTrue(firstResult.success(), "第一个 retry 应成功");
            assertFalse(secondResult.success(), "第二个 retry 应得到业务冲突");
            assertEquals(409, secondResult.errorCode());
            assertEquals(1, interpretationMapper.countPendingByUser(user.getId()));
            assertEquals(2, interpretationsForSessions(firstReading.sessionId(),
                    secondReading.sessionId()).size(), "retry 不应额外插入任务");
            assertEquals(1, failedTasksForSessions(firstReading.sessionId(),
                    secondReading.sessionId()).size(), "应保留一个 FAILED 任务");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("queue_deadline 未到时可 claim,attempt 为 QUEUED")
    void claimsTaskBeforeQueueDeadline() {
        User user = registerUser();
        ReadingDetail reading = readingService.create(user.getId(),
                new CreateReadingRequest("single", null, false));
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long interpretationId = insertPendingTask(reading.sessionId(), now.plusMinutes(1));

        var claim = executionStore.claimNext(now, 3, 180);

        assertTrue(claim.isPresent());
        assertEquals(interpretationId, claim.get().interpretationId());
        assertEquals(1, interpretationMapper.selectById(interpretationId).getAttemptCount());
        TarotInterpretationAttempt attempt = attemptFor(interpretationId);
        assertEquals(InterpretationAttemptStatus.QUEUED, attempt.getStatus());
    }

    @Test
    @DisplayName("queue_deadline 恰好到达或已过时不能 claim")
    void doesNotClaimAtOrAfterQueueDeadline() {
        User user = registerUser();
        LocalDateTime now = LocalDateTime.now().withNano(0);
        ReadingDetail exactReading = readingService.create(user.getId(),
                new CreateReadingRequest("single", null, false));
        ReadingDetail pastReading = readingService.create(user.getId(),
                new CreateReadingRequest("single", null, false));
        Long exactId = insertPendingTask(exactReading.sessionId(), now);
        Long pastId = insertPendingTask(pastReading.sessionId(), now.minusSeconds(1));

        assertTrue(executionStore.claimNext(now, 3, 180).isEmpty());
        assertTrue(executionStore.claimNext(now, 3, 180).isEmpty());
        assertEquals(0L, attemptCountFor(exactId));
        assertEquals(0L, attemptCountFor(pastId));
        assertEquals(InterpretationStatus.PENDING,
                interpretationMapper.selectById(exactId).getStatus());
    }

    @Test
    @DisplayName("过期任务不创建 attempt,条件 UPDATE 也拒绝领取")
    void expiredTaskNeverCreatesAttempt() {
        User user = registerUser();
        ReadingDetail reading = readingService.create(user.getId(),
                new CreateReadingRequest("single", null, false));
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long interpretationId = insertPendingTask(reading.sessionId(), now.minusMinutes(1));

        assertTrue(executionStore.claimNext(now, 3, 180).isEmpty());
        assertEquals(0L, attemptCountFor(interpretationId));
        assertEquals(0, interpretationMapper.claim(interpretationId, UUID.randomUUID().toString(),
                now, now.plusSeconds(180), 3));
        assertEquals(0L, attemptCountFor(interpretationId));

        TarotInterpretation task = interpretationMapper.selectById(interpretationId);
        assertEquals(InterpretationStatus.PENDING, task.getStatus());
        assertEquals(null, task.getAttemptToken());
    }

    @Test
    @DisplayName("两个 Worker 并发 claim 只有一个成功")
    void concurrentClaimsOnlyOneSucceeds() throws Exception {
        User user = registerUser();
        ReadingDetail reading = readingService.create(user.getId(),
                new CreateReadingRequest("single", null, false));
        LocalDateTime now = LocalDateTime.now().withNano(0);
        Long interpretationId = insertPendingTask(reading.sessionId(), now.plusMinutes(5));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> {
                start.await(WAIT_SECONDS, TimeUnit.SECONDS);
                return executionStore.claimNext(now, 3, 180).isPresent();
            });
            Future<Boolean> second = executor.submit(() -> {
                start.await(WAIT_SECONDS, TimeUnit.SECONDS);
                return executionStore.claimNext(now, 3, 180).isPresent();
            });
            start.countDown();

            boolean firstClaimed = first.get(WAIT_SECONDS, TimeUnit.SECONDS);
            boolean secondClaimed = second.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertTrue(firstClaimed ^ secondClaimed, "并发 claim 必须恰好一个成功");
            assertEquals(1L, attemptCountFor(interpretationId));
            assertEquals(1, interpretationMapper.selectById(interpretationId).getAttemptCount());
        } finally {
            executor.shutdownNow();
        }
    }

    private Long insertPendingTask(Long sessionId, LocalDateTime queueDeadline) {
        TarotInterpretation interpretation = new TarotInterpretation();
        interpretation.setSessionId(sessionId);
        interpretation.setProvider("deepseek");
        interpretation.setModel("test-model");
        interpretation.setStatus(InterpretationStatus.PENDING);
        interpretation.setAttemptCount(0);
        interpretation.setQueuedAt(LocalDateTime.now());
        interpretation.setQueueDeadline(queueDeadline);
        interpretationMapper.insert(interpretation);
        return interpretation.getId();
    }

    private TarotInterpretationAttempt attemptFor(Long interpretationId) {
        return attemptMapper.selectOne(new LambdaQueryWrapper<TarotInterpretationAttempt>()
                .eq(TarotInterpretationAttempt::getInterpretationId, interpretationId));
    }

    private long attemptCountFor(Long interpretationId) {
        return attemptMapper.selectCount(new LambdaQueryWrapper<TarotInterpretationAttempt>()
                .eq(TarotInterpretationAttempt::getInterpretationId, interpretationId));
    }

    private P11LockGate installLockGate() {
        P11LockGate gate = new P11LockGate();
        GateConfig.ACTIVE_GATE.set(gate);
        return gate;
    }

    private Outcome create(Long userId, Long sessionId) {
        try {
            var view = taskService.create(userId, sessionId);
            return new Outcome(true, 0, view.status().name());
        } catch (BizException e) {
            return new Outcome(false, e.getCode(), e.getMessage());
        }
    }

    private Outcome retry(Long userId, Long sessionId) {
        try {
            var view = taskService.retry(userId, sessionId);
            return new Outcome(true, 0, view.status().name());
        } catch (BizException e) {
            return new Outcome(false, e.getCode(), e.getMessage());
        }
    }

    private User registerUser() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        AuthResponse response = authService.register(
                new RegisterRequest("p11_" + suffix, PASSWORD, null, null));
        return userMapper.selectById(response.user().id());
    }

    @Test
    void expiredWorkerCannotCompleteAndReconcilerAllowsRetry() {
        var user = registerUser();
        var reading = readingService.create(user.getId(), new CreateReadingRequest("single", null, false));
        taskService.create(user.getId(), reading.sessionId());
        var now = LocalDateTime.now().plusSeconds(1);
        var claim = executionStore.claimNext(now, 3, 2).orElseThrow();
        var expiredAt = now.plusSeconds(3);
        assertEquals(0, interpretationMapper.markSuccess(claim.interpretationId(),
                claim.attemptToken(), "{}", "test-model", "test", 1, expiredAt));
        assertEquals(1, executionStore.recoverExpiredLeases(expiredAt, 10));
        var failed = taskService.status(user.getId(), reading.sessionId());
        assertEquals("FAILED", failed.status().name());
        assertEquals(InterpretationErrorCode.INTERRUPTED, failed.errorCode());
        assertEquals(InterpretationAttemptStatus.INTERRUPTED,
                attemptMapper.selectById(claim.attemptId()).getStatus());
        assertEquals("PENDING", taskService.retry(user.getId(), reading.sessionId()).status().name());
        assertEquals(2, executionStore.claimNext(expiredAt, 3, 2).orElseThrow().attemptNo());
    }

    private void insertFailedTask(Long sessionId) {
        TarotInterpretation interpretation = new TarotInterpretation();
        interpretation.setSessionId(sessionId);
        interpretation.setProvider("deepseek");
        interpretation.setModel("test-model");
        interpretation.setStatus(InterpretationStatus.FAILED);
        interpretation.setErrorCode(InterpretationErrorCode.TIMEOUT);
        interpretation.setErrorMessage("测试失败");
        interpretation.setAttemptCount(0);
        interpretation.setQueuedAt(LocalDateTime.now());
        interpretation.setQueueDeadline(LocalDateTime.now().plusSeconds(120));
        interpretationMapper.insert(interpretation);
    }

    private List<TarotInterpretation> interpretationsForSessions(Long firstSessionId,
                                                                 Long secondSessionId) {
        return interpretationMapper.selectList(
                new LambdaQueryWrapper<TarotInterpretation>()
                        .in(TarotInterpretation::getSessionId,
                                List.of(firstSessionId, secondSessionId)));
    }

    private List<TarotInterpretation> failedTasksForSessions(Long firstSessionId,
                                                             Long secondSessionId) {
        return interpretationMapper.selectList(
                new LambdaQueryWrapper<TarotInterpretation>()
                        .in(TarotInterpretation::getSessionId,
                                List.of(firstSessionId, secondSessionId))
                        .eq(TarotInterpretation::getStatus, InterpretationStatus.FAILED));
    }

    private static FileSystemResource sqlResource(String name) {
        File workingDirectory = new File(System.getProperty("user.dir"));
        File direct = new File(workingDirectory, "database/" + name);
        if (direct.isFile()) {
            return new FileSystemResource(direct);
        }
        return new FileSystemResource(new File(workingDirectory, "../database/" + name));
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("缺少测试环境变量: " + name);
        }
        return value;
    }

    private static String envOrDefault(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null ? defaultValue : value;
    }

    private record Outcome(boolean success, int errorCode, String detail) {
    }
}

@FunctionalInterface
interface P11RealCall {
    Object call() throws Throwable;
}

final class P11LockGate {

    final AtomicInteger lockCalls = new AtomicInteger();
    final CountDownLatch firstLockAcquired = new CountDownLatch(1);
    final CountDownLatch secondReachedLock = new CountDownLatch(1);
    final CountDownLatch allowFirstToProceed = new CountDownLatch(1);
    final CountDownLatch firstRequestFinished = new CountDownLatch(1);

    Object lock(P11RealCall realCall) throws Throwable {
        long call = lockCalls.incrementAndGet();
        if (call == 1) {
            Object locked = realCall.call();
            firstLockAcquired.countDown();
            if (!allowFirstToProceed.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("等待第一个请求释放用户锁超时");
            }
            return locked;
        }
        if (call == 2) {
            secondReachedLock.countDown();
            if (!firstRequestFinished.await(20, TimeUnit.SECONDS)) {
                throw new IllegalStateException("等待第一个请求完成超时");
            }
            return realCall.call();
        }
        return realCall.call();
    }
}

@TestConfiguration(proxyBeanMethods = false)
class GateConfig {

    static final AtomicReference<P11LockGate> ACTIVE_GATE = new AtomicReference<>();

    @Bean
    @Primary
    UserMapper gatedUserMapper(@Qualifier("userMapper") UserMapper delegate) {
        return (UserMapper) Proxy.newProxyInstance(
                UserMapper.class.getClassLoader(),
                new Class<?>[]{UserMapper.class},
                (proxy, method, args) -> {
                    if ("lockById".equals(method.getName())
                            && args != null && args.length == 1) {
                        P11LockGate gate = ACTIVE_GATE.get();
                        if (gate != null) {
                            return gate.lock(() -> invoke(delegate, method, args));
                        }
                    }
                    return invoke(delegate, method, args);
                });
    }

    private static Object invoke(UserMapper delegate, java.lang.reflect.Method method,
                                 Object[] args) throws Throwable {
        try {
            return method.invoke(delegate, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
