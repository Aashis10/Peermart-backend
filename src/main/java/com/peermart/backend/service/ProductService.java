
package com.peermart.backend.service;

import com.peermart.backend.dto.request.CreateProductRequest;
import com.peermart.backend.dto.response.ProductResponse;
import com.peermart.backend.entity.Category;
import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.ProductCondition;
import com.peermart.backend.entity.enums.ProductStatus;
import com.peermart.backend.exception.ResourceNotFoundException;
import com.peermart.backend.repository.CategoryRepository;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.UserRepository;
import com.peermart.backend.repository.specification.ProductSpecification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(
            ProductRepository productRepository,
            UserRepository userRepository,
            CategoryRepository categoryRepository
    ) {
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
    }

    // CREATE PRODUCT
    @Transactional
    public ProductResponse createProduct(
            CreateProductRequest request,
            String currentUserEmail
    ) {

        User seller = userRepository.findByEmail(currentUserEmail)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category not found with id: " + request.categoryId()
                ));

        Product product = new Product();

        product.setTitle(request.title());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setCondition(request.condition());
        product.setCategory(category);
        product.setSeller(seller);

        Product saved = productRepository.save(product);

        return mapToResponse(saved);
    }

    // GET ALL PRODUCTS (publicly available only)
    @Transactional(readOnly = true)
    public List<ProductResponse> getAllProducts() {

        return productRepository.findByStatusAndRemovedByAdminFalse(ProductStatus.AVAILABLE)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // GET PRODUCT BY ID
    @Transactional(readOnly = true)
    public ProductResponse getProductById(Long id) {

        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product not found"));

        if (product.isRemovedByAdmin()) {
            var auth = org.springframework.security.core.context.SecurityContextHolder
                    .getContext().getAuthentication();
            String currentEmail = auth != null ? auth.getName() : null;
            boolean isSeller = currentEmail != null && product.getSeller().getEmail().equals(currentEmail);
            boolean isAdmin = auth != null && auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            if (!isSeller && !isAdmin) {
                throw new ResourceNotFoundException("Product not found");
            }
        }

        return mapToResponse(product);
    }

    // UPDATE PRODUCT
    @Transactional
    public ProductResponse updateProduct(
            Long id,
            CreateProductRequest request,
            String currentUserEmail
    ) {

        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product not found"));

        // Check whether the logged-in user owns this product
        verifyOwnership(product, currentUserEmail);

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category not found with id: " + request.categoryId()
                ));

        product.setTitle(request.title());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setCondition(request.condition());
        product.setCategory(category);

        // Seller cannot be changed during product update

        return mapToResponse(productRepository.save(product));
    }

    // DELETE PRODUCT
    @Transactional
    public void deleteProduct(Long id, String currentUserEmail) {

        Product product = productRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product not found"));

        // Check whether the logged-in user owns this product
        verifyOwnership(product, currentUserEmail);

        productRepository.delete(product);
    }

    // CHECK PRODUCT OWNERSHIP
    private void verifyOwnership(
            Product product,
            String currentUserEmail
    ) {

        if (!product.getSeller().getEmail().equals(currentUserEmail)) {
            throw new AccessDeniedException(
                    "You are not authorized to modify this product"
            );
        }
    }

    // MAP PRODUCT ENTITY TO RESPONSE DTO
    private ProductResponse mapToResponse(Product product) {

        return new ProductResponse(
                product.getId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getCondition(),
                product.getStatus(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getSeller().getId(),
                product.getSeller().getFullName(),
                product.getCreatedAt()
        );
    }

    // SEARCH, FILTER, PAGINATION AND SORTING
    @Transactional(readOnly = true)
    public Page<ProductResponse> searchProducts(
            String search,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            ProductCondition condition,
            ProductStatus status,
            int page,
            int size,
            String sortBy,
            String direction
    ) {

        if (page < 0) {
            throw new IllegalArgumentException("Page cannot be negative");
        }

        if (size < 1 || size > 50) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 50"
            );
        }

        if (minPrice != null && maxPrice != null
                && minPrice.compareTo(maxPrice) > 0) {
            throw new IllegalArgumentException(
                    "Minimum price cannot exceed maximum price"
            );
        }

        if (!List.of("createdAt", "price", "title").contains(sortBy)) {
            throw new IllegalArgumentException("Invalid sort field");
        }

        Sort.Direction sortDirection =
                Sort.Direction.fromString(direction);

        boolean hasSearch = !ProductSpecification.tokenizeSearch(search).isEmpty();
        boolean isDefaultSort = "createdAt".equals(sortBy) && sortDirection == Sort.Direction.DESC;
        boolean useRelevanceOrder = hasSearch && isDefaultSort;

        Pageable pageable = useRelevanceOrder
                ? PageRequest.of(page, size)
                : PageRequest.of(page, size, Sort.by(sortDirection, sortBy));

        var specification = ProductSpecification.filterProducts(
                search,
                categoryId,
                minPrice,
                maxPrice,
                condition,
                status,
                useRelevanceOrder
        );

        Page<Product> products =
                productRepository.findAll(specification, pageable);

        return products.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public List<String> getSuggestions(String q) {
        String normalized = ProductSpecification.normalizeSearchPhrase(q);
        if (normalized.length() < 2) {
            return List.of();
        }
        if (normalized.length() > 50) {
            normalized = normalized.substring(0, 50).trim();
        }

        List<String> tokens = ProductSpecification.tokenizeSearch(normalized);
        if (tokens.isEmpty()) {
            return List.of();
        }

        String firstToken = tokens.get(0);
        var spec = ProductSpecification.suggestProductTitles(tokens, normalized);
        Page<Product> matched = productRepository.findAll(spec, PageRequest.of(0, 50));

        List<String> suggestions = new ArrayList<>();
        Set<String> seenLower = new HashSet<>();

        for (Product product : matched.getContent()) {
            String phrase = extractShortPhrase(product.getTitle(), firstToken);
            if (!phrase.isEmpty()) {
                String lower = phrase.toLowerCase();
                if (seenLower.add(lower)) {
                    suggestions.add(phrase);
                    if (suggestions.size() == 10) {
                        break;
                    }
                }
            }
        }
        return suggestions;
    }

    private String extractShortPhrase(String title, String firstToken) {
        if (title == null || title.isBlank()) {
            return "";
        }
        String[] rawWords = title.trim().split("\\s+");
        List<String> cleanWords = new ArrayList<>();
        for (String raw : rawWords) {
            String cleaned = raw.replaceAll("[^\\p{L}\\p{N}]+$", "");
            if (!cleaned.isEmpty()) {
                cleanWords.add(cleaned);
            }
        }
        if (cleanWords.isEmpty()) {
            return "";
        }

        int startIdx = -1;
        for (int i = 0; i < cleanWords.size(); i++) {
            if (cleanWords.get(i).toLowerCase().startsWith(firstToken)) {
                startIdx = i;
                break;
            }
        }
        if (startIdx == -1) {
            startIdx = 0;
        }

        int endIdx = Math.min(cleanWords.size(), startIdx + 4);
        StringBuilder sb = new StringBuilder();
        for (int i = startIdx; i < endIdx; i++) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(cleanWords.get(i));
        }
        return sb.toString();
    }
}
