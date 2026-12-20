
package com.peermart.backend.controller;

import com.peermart.backend.dto.response.ProductImageResponse;
import com.peermart.backend.entity.ProductImage;
import com.peermart.backend.service.ProductImageService;

import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.MalformedURLException;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/products/{productId}/images")
public class ProductImageController {

    private final ProductImageService imageService;

    public ProductImageController(ProductImageService imageService) {
        this.imageService = imageService;
    }

    // UPLOAD MULTIPLE IMAGES
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<ProductImageResponse>> uploadImages(
            @PathVariable Long productId,
            @RequestParam("files") List<MultipartFile> files,
            Authentication authentication
    ) {

        List<ProductImage> images = imageService.uploadImages(
                productId,
                files,
                authentication.getName()
        );

        List<ProductImageResponse> response = images.stream()
                .map(image -> mapToResponse(productId, image))
                .toList();

        return ResponseEntity.status(201).body(response);
    }

    // GET IMAGE METADATA
    @GetMapping
    public List<ProductImageResponse> getProductImages(
            @PathVariable Long productId
    ) {

        return imageService.getProductImages(productId)
                .stream()
                .map(image -> mapToResponse(productId, image))
                .toList();
    }

    // VIEW OR DOWNLOAD IMAGE
    @GetMapping("/{imageId}")
    public ResponseEntity<Resource> getImage(
            @PathVariable Long productId,
            @PathVariable Long imageId
    ) throws MalformedURLException {

        ProductImage image = imageService.getImage(productId, imageId);

        Resource resource = new UrlResource(
                Path.of(image.getFilePath()).toUri()
        );

        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + image.getFileName() + "\""
                )
                .body(resource);
    }

    // DELETE IMAGE
    @DeleteMapping("/{imageId}")
    public ResponseEntity<Void> deleteImage(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            Authentication authentication
    ) {

        imageService.deleteImage(
                productId,
                imageId,
                authentication.getName()
        );

        return ResponseEntity.noContent().build();
    }

    private ProductImageResponse mapToResponse(
            Long productId,
            ProductImage image
    ) {

        return new ProductImageResponse(
                image.getId(),
                image.getFileName(),
                image.getContentType(),
                "/api/products/" + productId + "/images/" + image.getId(),
                image.getUploadedAt()
        );
    }
}
