package com.moontarot.module.reading.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.moontarot.common.enums.InterpretationApiStatus;
import com.moontarot.common.exception.BizException;
import com.moontarot.common.exception.GlobalExceptionHandler;
import com.moontarot.module.reading.dto.InterpretationView;
import com.moontarot.module.reading.service.InterpretationTaskService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * 解读 API 路径与 JWT 当前用户传递;服务层错误仍遵循 Result/HTTP 契约。
 */
@ExtendWith(MockitoExtension.class)
class InterpretationControllerTest {

    @Mock
    private InterpretationTaskService service;

    private MockMvc mockMvc;
    private InterpretationView pendingView;

    @BeforeEach
    void setUp() {
        InterpretationController controller = new InterpretationController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(5L, null, List.of()));
        pendingView = new InterpretationView(
                10L, InterpretationApiStatus.PENDING, null, null, null,
                false, 0, 3, 2000L, "deepseek", "deepseek-flash",
                LocalDateTime.now(), null, null);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET 状态使用 JWT 当前用户并返回轮询契约")
    void statusUsesCurrentUser() throws Exception {
        when(service.status(5L, 10L)).thenReturn(pendingView);

        mockMvc.perform(get("/api/readings/10/interpretation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sessionId").value(10))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.maxAttempts").value(3))
                .andExpect(jsonPath("$.data.pollAfterMs").value(2000));

        verify(service).status(5L, 10L);
    }

    @Test
    @DisplayName("POST 创建与重试路径")
    void createAndRetryPaths() throws Exception {
        when(service.create(5L, 10L)).thenReturn(pendingView);
        when(service.retry(5L, 10L)).thenReturn(pendingView);

        mockMvc.perform(post("/api/readings/10/interpretation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
        mockMvc.perform(post("/api/readings/10/interpretation/retry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        verify(service).create(5L, 10L);
        verify(service).retry(5L, 10L);
    }

    @Test
    @DisplayName("非所属资源使用 D 的业务码 404 且不泄露细节")
    void ownershipFailureMaps404() throws Exception {
        when(service.status(5L, 99L)).thenThrow(new BizException(404, "占卜记录不存在"));

        mockMvc.perform(get("/api/readings/99/interpretation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("占卜记录不存在"));
    }
}
