
package com.peermart.backend.service;

import com.peermart.backend.dto.response.WishlistResponse;
import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.Wishlist;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.UserRepository;
import com.peermart.backend.repository.WishlistRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class WishlistService {

    private final WishlistRepository wishlistRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    public WishlistService(
            WishlistRepository wishlistRepository,
            UserRepository userRepository,
            ProductRepository productRepository) {
        this.wishlistRepository = wishlistRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
    }

    private User getCurrentUser() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        String email = authentication.getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Authenticated user not found"
                ));
    }

    @Transactional
    public WishlistResponse addToWishlist(Long productId) {

        User user = getCurrentUser();

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found"
                ));

        if (product.isRemovedByAdmin()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Product not found"
            );
        }

        if (wishlistRepository.existsByUser_IdAndProduct_Id(
                user.getId(), productId)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Product is already in your wishlist"
            );
        }

        Wishlist wishlist = new Wishlist();
        wishlist.setUser(user);
        wishlist.setProduct(product);

        Wishlist saved = wishlistRepository.save(wishlist);

        return mapToResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WishlistResponse> getMyWishlist() {

        User user = getCurrentUser();

        return wishlistRepository
                .findByUser_IdOrderByCreatedAtDesc(user.getId())
                .stream()
                .filter(w -> !w.getProduct().isRemovedByAdmin())
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional
    public void removeFromWishlist(Long productId) {

        User user = getCurrentUser();

        Wishlist wishlist = wishlistRepository
                .findByUser_IdAndProduct_Id(user.getId(), productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Product not found in your wishlist"
                ));

        wishlistRepository.delete(wishlist);
    }

    private WishlistResponse mapToResponse(Wishlist wishlist) {

        Product product = wishlist.getProduct();

        return new WishlistResponse(
                wishlist.getId(),
                product.getId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getCondition(),
                product.getStatus(),
                product.getCategory().getName(),
                product.getSeller().getId(),
                product.getSeller().getFullName(),
                wishlist.getCreatedAt()
        );
    }
}
