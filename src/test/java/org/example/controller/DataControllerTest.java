package org.example.controller;

import org.example.model.AggregatedRecord;
import org.example.service.PollingService;
import org.example.storage.Storage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DataController.class)
class DataControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PollingService pollingService;

    @MockitoBean(name = "storages")
    Map<String, Storage> storages;

    @Test
    void getDataReturnsRecordsFromCurrentStorage() throws Exception {
        Storage storage = mock(Storage.class);
        when(pollingService.getCurrentFormat()).thenReturn("json");
        when(pollingService.getCurrentOutput()).thenReturn("data.json");
        when(storages.get("json")).thenReturn(storage);
        when(storage.load(Path.of("data.json"))).thenReturn(List.of(
                new AggregatedRecord("moex", ZonedDateTime.parse("2026-12-06T12:00:00Z"), Map.of("LAST", 90.5)),
                new AggregatedRecord("weather", ZonedDateTime.parse("2026-12-06T12:00:00Z"), Map.of("temperature", 5))
        ));

        mockMvc.perform(get("/data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].source").value("moex"))
                .andExpect(jsonPath("$[1].source").value("weather"));
    }

    @Test
    void getDataFiltersBySource() throws Exception {
        Storage storage = mock(Storage.class);
        when(pollingService.getCurrentFormat()).thenReturn("json");
        when(pollingService.getCurrentOutput()).thenReturn("data.json");
        when(storages.get("json")).thenReturn(storage);
        when(storage.load(any())).thenReturn(List.of(
                new AggregatedRecord("moex", ZonedDateTime.parse("2026-12-06T12:00:00Z"), Map.of("LAST", 90.5)),
                new AggregatedRecord("weather", ZonedDateTime.parse("2026-12-06T12:00:00Z"), Map.of("temperature", 5))
        ));

        mockMvc.perform(get("/data").param("source", "weather"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].source").value("weather"));
    }

    @Test
    void getDataReturns500OnUnknownStorage() throws Exception {
        when(pollingService.getCurrentFormat()).thenReturn("xml");
        when(pollingService.getCurrentOutput()).thenReturn("data.xml");
        when(storages.get("xml")).thenReturn(null);

        mockMvc.perform(get("/data"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void getDataReturns500OnReadError() throws Exception {
        Storage storage = mock(Storage.class);
        when(pollingService.getCurrentFormat()).thenReturn("json");
        when(pollingService.getCurrentOutput()).thenReturn("data.json");
        when(storages.get("json")).thenReturn(storage);
        when(storage.load(any())).thenThrow(new java.io.IOException("disk"));

        mockMvc.perform(get("/data"))
                .andExpect(status().isInternalServerError());
    }
}
