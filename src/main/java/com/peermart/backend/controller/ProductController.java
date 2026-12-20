
package com.peermart.backend.controller;

import com.peermart.backend.dto.request.CreateProductRequest;
import com.peermart.backend.dto.response.ProductResponse;
import com.peermart.backend.entity.enums.ProductCondition;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.service.ProductService;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    // CREATE PRODUCT
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResponse createProduct(
            @Valid @RequestBody CreateProductRequest request,
            Authentication authentication
    ) {

        return productService.createProduct(
                request,
                authentication.getName()
        );
    }

    // SEARCH AND FILTER PRODUCTS
    @GetMapping
    public Page<ProductResponse> searchProducts(

            @RequestParam(required = false)
            String search,

            @RequestParam(required = false)
            Long categoryId,

            @RequestParam(required = false)
            BigDecimal minPrice,

            @RequestParam(required = false)
            BigDecimal maxPrice,

            @RequestParam(required = false)
            ProductCondition condition,

            @RequestParam(required = false)
            ProductStatus status,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "10")
            int size,

            @RequestParam(defaultValue = "createdAt")
            String sortBy,

            @RequestParam(defaultValue = "DESC")
            String direction
    ) {

        return productService.searchProducts(
                search,
                categoryId,
                minPrice,
                maxPrice,
                condition,
                status,
                page,
                size,
                sortBy,
                direction
        );
    }

    // SEARCH SUGGESTIONS
    @GetMapping("/suggestions")
    public List<String> getSuggestions(
            @RequestParam(name = "q", defaultValue = "") String q
    ) {
        return productService.getSuggestions(q);
    }

    // GET PRODUCT BY ID
    @GetMapping("/{id}")
    public ProductResponse getProductById(@PathVariable Long id) {

        return productService.getProductById(id);
    }

    // UPDATE PRODUCT
    @PutMapping("/{id}")
    public ProductResponse updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody CreateProductRequest request,
            Authentication authentication
    ) {

        return productService.updateProduct(
                id,
                request,
                authentication.getName()
        );
    }

    // DELETE PRODUCT
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(
            @PathVariable Long id,
            Authentication authentication
    ) {

        productService.deleteProduct(
                id,
                authentication.getName()
        );
    }
}
