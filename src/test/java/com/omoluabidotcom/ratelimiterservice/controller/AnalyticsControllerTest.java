package com.omoluabidotcom.ratelimiterservice.controller;

import com.omoluabidotcom.ratelimiterservice.service.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AnalyticsController.class)
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalyticsService analyticsService;

    @Test
    void getClientAnalyticsReturnsResponse() throws Exception {
        when(analyticsService.getClientAnalytics("client-a")).thenReturn(new AnalyticsClientResponse(
                "client-a", 10, 10, 0, 5.5d, 60, 2, 4, 8
        ));

        mockMvc.perform(get("/analytics/client/client-a").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value("client-a"))
                .andExpect(jsonPath("$.totalRequests").value(10))
                .andExpect(jsonPath("$.averageLatencyMillis").value(5.5d));
    }

    @Test
    void getSummaryReturnsResponse() throws Exception {
        when(analyticsService.getSummary()).thenReturn(new AnalyticsSummaryResponse(
                20, 20, 0, 4.25d, 3, 5, 10, 15
        ));

        mockMvc.perform(get("/analytics/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(20))
                .andExpect(jsonPath("$.totalDistinctClients").value(3));
    }

    @Test
    void getTrendsReturnsTrendPoints() throws Exception {
        when(analyticsService.getTrends()).thenReturn(new AnalyticsTrendResponse(List.of(
                new AnalyticsTrendResponse.TrendPoint("2026-07-18", 1, 1, 0),
                new AnalyticsTrendResponse.TrendPoint("2026-07-19", 2, 2, 0)
        )));

        mockMvc.perform(get("/analytics/trends"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trendPoints[0].day").value("2026-07-18"))
                .andExpect(jsonPath("$.trendPoints[1].totalRequests").value(2));
    }
}

