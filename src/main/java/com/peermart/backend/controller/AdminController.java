package com.peermart.backend.controller;

import com.peermart.backend.dto.request.AdminRemoveProductRequest;
import com.peermart.backend.dto.request.AdminReportNoteRequest;
import com.peermart.backend.dto.request.AdminResolveReportRequest;
import com.peermart.backend.dto.request.CreateCategoryRequest;
import com.peermart.backend.dto.response.*;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.entity.enums.ReportStatus;
import com.peermart.backend.entity.enums.ReportType;
import com.peermart.backend.entity.enums.UserRole;
import com.peermart.backend.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/dashboard")
    public AdminDashboardResponse getDashboard() {
        return adminService.getDashboard();
    }

    @GetMapping("/users")
    public Page<AdminUserResponse> getUsers(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) Boolean blocked,
            @RequestParam(required = false) Boolean verified,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return adminService.getUsers(search, role, blocked, verified, page, size);
    }

    @GetMapping("/users/{id}")
    public AdminUserResponse getUserById(@PathVariable Long id) {
        return adminService.getUserById(id);
    }

    @PutMapping("/users/{id}/block")
    public AdminUserResponse blockUser(
            @PathVariable Long id,
            Authentication authentication
    ) {
        return adminService.blockUser(id, authentication.getName());
    }

    @PutMapping("/users/{id}/unblock")
    public AdminUserResponse unblockUser(@PathVariable Long id) {
        return adminService.unblockUser(id);
    }

    @GetMapping("/products")
    public Page<AdminProductResponse> getProducts(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(required = false) Boolean removed,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return adminService.getProducts(search, status, removed, page, size);
    }

    @PutMapping("/products/{id}/remove")
    public AdminProductResponse removeProduct(
            @PathVariable Long id,
            @Valid @RequestBody AdminRemoveProductRequest request
    ) {
        return adminService.removeProduct(id, request);
    }

    @PutMapping("/products/{id}/restore")
    public AdminProductResponse restoreProduct(@PathVariable Long id) {
        return adminService.restoreProduct(id);
    }

    @GetMapping("/categories")
    public List<AdminCategoryResponse> getCategories() {
        return adminService.getCategories();
    }

    @PutMapping("/categories/{id}")
    public AdminCategoryResponse updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody CreateCategoryRequest request
    ) {
        return adminService.updateCategory(id, request);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) {
        adminService.deleteCategory(id);
    }

    @GetMapping("/reports")
    public Page<ReportResponse> getReports(
            @RequestParam(required = false) ReportStatus status,
            @RequestParam(required = false) ReportType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return adminService.getReports(status, type, page, size);
    }

    @PutMapping("/reports/{id}/resolve")
    public ReportResponse resolveReport(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) AdminResolveReportRequest request,
            Authentication authentication
    ) {
        return adminService.resolveReport(id, request, authentication.getName());
    }

    @PutMapping("/reports/{id}/dismiss")
    public ReportResponse dismissReport(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) AdminReportNoteRequest request,
            Authentication authentication
    ) {
        return adminService.dismissReport(id, request, authentication.getName());
    }
}
