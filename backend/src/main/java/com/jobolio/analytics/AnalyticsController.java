package com.jobolio.analytics;

import com.jobolio.security.SecurityUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {
    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/dashboard")
    public AnalyticsService.DashboardOverviewDto dashboard() {
        return analyticsService.getDashboardOverview(SecurityUtils.getCurrentUserId());
    }

    @GetMapping
    public AnalyticsService.FullAnalyticsDto fullAnalytics(
        @RequestParam(defaultValue = "all") String range,
        @RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to
    ) {
        LocalDate resolvedFrom = from;
        LocalDate resolvedTo = to != null ? to : LocalDate.now();
        if (resolvedFrom == null) {
            resolvedFrom = switch (range) {
                case "7d" -> resolvedTo.minusDays(7);
                case "30d" -> resolvedTo.minusDays(30);
                case "90d" -> resolvedTo.minusDays(90);
                case "6m" -> resolvedTo.minusMonths(6);
                case "1y" -> resolvedTo.minusYears(1);
                default -> null;
            };
        }
        if ("all".equalsIgnoreCase(range) && from == null && to == null) {
            resolvedTo = null;
        }
        return analyticsService.getFullAnalytics(SecurityUtils.getCurrentUserId(), resolvedFrom, resolvedTo);
    }

    @GetMapping("/export-csv")
    public ResponseEntity<String> exportCsv() {
        String csv = analyticsService.exportApplicationsCsv(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"jobolio-applications.csv\"")
            .contentType(MediaType.parseMediaType("text/csv"))
            .body(csv);
    }
}
