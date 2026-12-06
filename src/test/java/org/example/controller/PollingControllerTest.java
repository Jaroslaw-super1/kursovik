package org.example.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.config.AppConfig.PollingProperties;
import org.example.config.GlobalExceptionHandler;
import org.example.dto.PollingStatusResponse;
import org.example.service.PollingService;
import org.example.storage.WriteMode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PollingController.class)
@Import(GlobalExceptionHandler.class)
class PollingControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @MockitoBean
    PollingService pollingService;

    @MockitoBean
    PollingProperties pollingProperties;

    @Test
    void startWithDefaultsUsesProperties() throws Exception {
        when(pollingProperties.n()).thenReturn(3);
        when(pollingProperties.t()).thenReturn(10);
        when(pollingProperties.format()).thenReturn("json");
        when(pollingProperties.output()).thenReturn("data.json");
        Map<String, List<Map<String, String>>> sources = Map.of("moex", List.of(Map.of("ticker", "USD000UTSTOM")));
        when(pollingProperties.sources()).thenReturn(sources);

        mockMvc.perform(post("/polling/start"))
                .andExpect(status().isOk());

        verify(pollingService).startPolling(3, 10, "json", "data.json", WriteMode.CREATE, sources);
    }

    @Test
    void startWithBodyPassesValues() throws Exception {
        when(pollingProperties.n()).thenReturn(3);
        when(pollingProperties.t()).thenReturn(10);
        when(pollingProperties.format()).thenReturn("json");
        when(pollingProperties.output()).thenReturn("data.json");
        when(pollingProperties.sources()).thenReturn(Map.of());

        String body = """
                {"n":2,"t":5,"format":"csv","output":"out.csv","mode":"append",
                 "sources":{"weather":[{"city":"Moscow"}]}}
                """;

        mockMvc.perform(post("/polling/start").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        verify(pollingService).startPolling(eq(2), eq(5), eq("csv"), eq("out.csv"), eq(WriteMode.APPEND),
                eq(Map.of("weather", List.of(Map.of("city", "Moscow")))));
    }

    @Test
    void startReturns409WhenAlreadyRunning() throws Exception {
        when(pollingProperties.n()).thenReturn(1);
        when(pollingProperties.t()).thenReturn(1);
        when(pollingProperties.format()).thenReturn("json");
        when(pollingProperties.output()).thenReturn("data.json");
        when(pollingProperties.sources()).thenReturn(Map.of("moex", List.of(Map.of("ticker", "A"))));
        doThrow(new IllegalStateException("Polling is already running"))
                .when(pollingService).startPolling(anyInt(), anyInt(), anyString(), anyString(), any(), anyMap());

        mockMvc.perform(post("/polling/start"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Polling is already running"));
    }

    @Test
    void startReturns400OnBadFormat() throws Exception {
        when(pollingProperties.n()).thenReturn(1);
        when(pollingProperties.t()).thenReturn(1);
        when(pollingProperties.format()).thenReturn("json");
        when(pollingProperties.output()).thenReturn("data.json");
        when(pollingProperties.sources()).thenReturn(Map.of("moex", List.of(Map.of("ticker", "A"))));
        doThrow(new IllegalArgumentException("Unknown format: xml"))
                .when(pollingService).startPolling(anyInt(), anyInt(), anyString(), anyString(), any(), anyMap());

        mockMvc.perform(post("/polling/start").contentType(MediaType.APPLICATION_JSON).content("{\"format\":\"xml\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Unknown format: xml"));
    }

    @Test
    void startReturns400OnBadMode() throws Exception {
        when(pollingProperties.n()).thenReturn(1);
        when(pollingProperties.t()).thenReturn(1);
        when(pollingProperties.format()).thenReturn("json");
        when(pollingProperties.output()).thenReturn("data.json");
        when(pollingProperties.sources()).thenReturn(Map.of());

        mockMvc.perform(post("/polling/start").contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"bad\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Unknown mode: bad"));
    }

    @Test
    void stopCallsService() throws Exception {
        mockMvc.perform(post("/polling/stop"))
                .andExpect(status().isOk());
        verify(pollingService).stopPolling();
    }

    @Test
    void statusReturnsDto() throws Exception {
        when(pollingService.getStatus()).thenReturn(new PollingStatusResponse(true, List.of("moex", "weather"), 2, 5));

        mockMvc.perform(get("/polling/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true))
                .andExpect(jsonPath("$.n").value(2))
                .andExpect(jsonPath("$.t").value(5))
                .andExpect(jsonPath("$.activeSources[0]").value("moex"));
    }
}
