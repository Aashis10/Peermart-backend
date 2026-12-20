
package com.peermart.backend.controller;

import com.peermart.backend.dto.request.CreateUserRequest;
import com.peermart.backend.dto.request.UpdateUserProfileRequest;

import com.peermart.backend.dto.response.ProductResponse;
import com.peermart.backend.dto.response.PublicProfileResponse;
import com.peermart.backend.dto.response.TransactionHistoryResponse;
import com.peermart.backend.dto.response.UserResponse;

import com.peermart.backend.service.UserService;

import jakarta.validation.Valid;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.MalformedURLException;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // CREATE USER
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse createUser(
            @Valid @RequestBody CreateUserRequest request
    ) {

        return userService.createUser(request);
    }

    // GET CURRENT USER PROFILE
    @GetMapping("/me")
    public UserResponse getMyProfile(
            Authentication authentication
    ) {

        return userService.getMyProfile(
                authentication.getName()
        );
    }

    // UPDATE CURRENT USER PROFILE
    @PutMapping("/me")
    public UserResponse updateMyProfile(
            @Valid @RequestBody UpdateUserProfileRequest request,
            Authentication authentication
    ) {

        return userService.updateMyProfile(
                authentication.getName(),
                request
        );
    }

    // GET CURRENT USER'S PRODUCTS
    @GetMapping("/me/products")
    public List<ProductResponse> getMyProducts(
            Authentication authentication
    ) {

        return userService.getMyProducts(
                authentication.getName()
        );
    }

    // GET CURRENT USER'S PURCHASE HISTORY
    @GetMapping("/me/purchases")
    public Page<TransactionHistoryResponse> getMyPurchases(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction
    ) {
        return userService.getMyPurchases(
                authentication.getName(),
                page,
                size,
                sortBy,
                direction
        );
    }

    // GET CURRENT USER'S SELLING HISTORY
    @GetMapping("/me/sales")
    public Page<TransactionHistoryResponse> getMySales(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction
    ) {
        return userService.getMySales(
                authentication.getName(),
                page,
                size,
                sortBy,
                direction
        );
    }

    // UPLOAD PROFILE IMAGE
    @PostMapping(value = "/me/profile-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserResponse uploadProfileImage(
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        return userService.uploadProfileImage(authentication.getName(), file);
    }

    // DELETE PROFILE IMAGE
    @DeleteMapping("/me/profile-image")
    public UserResponse deleteProfileImage(Authentication authentication) {
        return userService.deleteProfileImage(authentication.getName());
    }

    // SERVE PROFILE IMAGE (PUBLIC, NUMERIC ID ONLY)
    @GetMapping("/{id:\\d+}/profile-image")
    public ResponseEntity<Resource> getProfileImage(@PathVariable Long id) throws MalformedURLException {
        UserService.ProfileImageData imageData = userService.getProfileImage(id);
        Resource resource = new UrlResource(imageData.path().toUri());
        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(imageData.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS))
                .body(resource);
    }

    // PUBLIC PROFILE (PERMIT ALL)
    @GetMapping("/{id:\\d+}/public-profile")
    public PublicProfileResponse getPublicProfile(@PathVariable Long id) {
        return userService.getPublicProfile(id);
    }

    // PUBLIC PRODUCTS BY USER (PERMIT ALL)
    @GetMapping("/{id:\\d+}/public-products")
    public Page<ProductResponse> getPublicProducts(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return userService.getPublicProducts(id, page, size);
    }
}
