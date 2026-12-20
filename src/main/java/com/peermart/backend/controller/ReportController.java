package com.peermart.backend.controller;

import com.peermart.backend.dto.request.CreateReportRequest;
import com.peermart.backend.dto.response.ReportResponse;
import com.peermart.backend.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReportResponse createReport(
            @Valid @RequestBody CreateReportRequest request,
            Authentication authentication
    ) {
        return reportService.createReport(request, authentication.getName());
    }
}
