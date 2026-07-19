package com.omoluabidotcom.ratelimiterservice.ui;

import com.omoluabidotcom.ratelimiterservice.controller.AnalyticsTrendResponse;
import com.omoluabidotcom.ratelimiterservice.service.DashboardService;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import java.util.List;

@Route("dashboard")
@PageTitle("Rate Limiter Dashboard")
public class DashboardView extends VerticalLayout {

    private final DashboardService dashboardService;

    private final Span currentUsageValue = new Span("0");
    private final Span remainingQuotaValue = new Span("0");
    private final Span averageLatencyValue = new Span("0.00 ms");
    private final Span dailyUsageValue = new Span("0");
    private final Span monthlyUsageValue = new Span("0");

    private final VerticalLayout trendGraph = new VerticalLayout();
    private final Grid<DashboardService.TopClientRow> topClientsGrid = new Grid<>(DashboardService.TopClientRow.class, false);

    public DashboardView(DashboardService dashboardService) {
        this.dashboardService = dashboardService;

        setSizeFull();
        setPadding(true);
        setSpacing(true);

        H2 title = new H2("Rate Limiter Dashboard");
        Button refreshButton = new Button("Refresh", click -> refreshDashboard());

        HorizontalLayout header = new HorizontalLayout(title, refreshButton);
        header.setWidthFull();
        header.setAlignItems(FlexComponent.Alignment.CENTER);
        header.expand(title);

        HorizontalLayout cards = new HorizontalLayout(
                createStatCard("Current usage (last 1m)", currentUsageValue),
                createStatCard("Remaining quota", remainingQuotaValue),
                createStatCard("Average latency", averageLatencyValue),
                createStatCard("Daily usage", dailyUsageValue),
                createStatCard("Monthly usage", monthlyUsageValue)
        );
        cards.setWidthFull();

        trendGraph.setPadding(false);
        trendGraph.setSpacing(true);

        VerticalLayout trendsSection = new VerticalLayout(new H3("Trend graph"), trendGraph);
        trendsSection.setPadding(false);
        trendsSection.setSpacing(true);
        trendsSection.setWidthFull();

        configureTopClientsGrid();
        VerticalLayout topClientsSection = new VerticalLayout(new H3("Top clients"), topClientsGrid);
        topClientsSection.setPadding(false);
        topClientsSection.setSpacing(true);
        topClientsSection.setWidthFull();
        topClientsSection.setFlexGrow(1, topClientsGrid);

        add(header, cards, trendsSection, topClientsSection);
        setFlexGrow(1, topClientsSection);

        UI.getCurrent().setPollInterval(5000);
        UI.getCurrent().addPollListener(event -> refreshDashboard());

        refreshDashboard();
    }

    private void refreshDashboard() {
        DashboardService.DashboardSnapshot snapshot = dashboardService.snapshot();

        currentUsageValue.setText(String.valueOf(snapshot.currentUsage()));
        remainingQuotaValue.setText(String.valueOf(snapshot.remainingQuota()));
        averageLatencyValue.setText(String.format("%.2f ms", snapshot.averageLatencyMillis()));
        dailyUsageValue.setText(String.valueOf(snapshot.dailyUsage()));
        monthlyUsageValue.setText(String.valueOf(snapshot.monthlyUsage()));

        renderTrendGraph(snapshot.trendPoints());
        topClientsGrid.setItems(snapshot.topClients());
    }

    private Div createStatCard(String label, Span valueSpan) {
        valueSpan.getStyle().set("font-size", "1.6rem");
        valueSpan.getStyle().set("font-weight", "700");

        Span labelSpan = new Span(label);
        labelSpan.getStyle().set("color", "var(--lumo-secondary-text-color)");

        VerticalLayout content = new VerticalLayout(labelSpan, valueSpan);
        content.setPadding(false);
        content.setSpacing(false);

        Div card = new Div(content);
        card.getStyle().set("border", "1px solid var(--lumo-contrast-20pct)");
        card.getStyle().set("border-radius", "10px");
        card.getStyle().set("padding", "12px");
        card.getStyle().set("min-width", "180px");
        card.getStyle().set("flex", "1");
        return card;
    }

    private void renderTrendGraph(List<AnalyticsTrendResponse.TrendPoint> trendPoints) {
        trendGraph.removeAll();
        long max = trendPoints.stream().mapToLong(AnalyticsTrendResponse.TrendPoint::totalRequests).max().orElse(1L);

        for (AnalyticsTrendResponse.TrendPoint point : trendPoints) {
            Span day = new Span(point.day());
            day.getStyle().set("width", "100px");

            Div bar = new Div();
            bar.getStyle().set("height", "14px");
            bar.getStyle().set("background", "var(--lumo-primary-color)");
            bar.getStyle().set("border-radius", "7px");
            bar.getStyle().set("width", max == 0 ? "0%" : (point.totalRequests() * 100 / max) + "%");

            Span total = new Span(String.valueOf(point.totalRequests()));
            total.getStyle().set("width", "40px");

            HorizontalLayout row = new HorizontalLayout(day, bar, total);
            row.setAlignItems(FlexComponent.Alignment.CENTER);
            row.setWidthFull();
            row.expand(bar);

            trendGraph.add(row);
        }
    }

    private void configureTopClientsGrid() {
        topClientsGrid.addColumn(DashboardService.TopClientRow::clientName).setHeader("Client").setAutoWidth(true);
        topClientsGrid.addColumn(DashboardService.TopClientRow::clientId).setHeader("Client ID").setAutoWidth(true);
        topClientsGrid.addColumn(DashboardService.TopClientRow::totalRequests).setHeader("Total requests").setAutoWidth(true);
        topClientsGrid.addColumn(DashboardService.TopClientRow::dailyRequests).setHeader("Daily requests").setAutoWidth(true);
        topClientsGrid.addColumn(row -> String.format("%.2f", row.averageLatencyMillis())).setHeader("Avg latency (ms)").setAutoWidth(true);
        topClientsGrid.setHeight("320px");
    }
}

