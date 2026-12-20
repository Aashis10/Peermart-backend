
package com.peermart.backend.service;

import com.peermart.backend.entity.Product;
import com.peermart.backend.entity.ProductImage;
import com.peermart.backend.entity.User;
import com.peermart.backend.exception.ResourceNotFoundException;
import com.peermart.backend.repository.ProductImageRepository;
import com.peermart.backend.repository.ProductRepository;
import com.peermart.backend.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ProductImageService {

    private final ProductImageRepository imageRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final Path uploadDirectory;

    private static final Set<String> ALLOWED_TYPES =
            Set.of("image/jpeg", "image/png", "image/webp");

    public ProductImageService(
            ProductImageRepository imageRepository,
            ProductRepository productRepository,
            UserRepository userRepository,
            @Value("${app.upload.dir}") String uploadDirectory
    ) {
        this.imageRepository = imageRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;

        this.uploadDirectory = Paths.get(uploadDirectory)
                .toAbsolutePath()
                .normalize();
    }

    // UPLOAD MULTIPLE IMAGES
    @Transactional
    public List<ProductImage> uploadImages(
            Long productId,
            List<MultipartFile> files,
            String currentUserEmail
    ) {

        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("Please select at least one image");
        }

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product not found"));

        verifyOwnership(product, currentUserEmail);

        List<ProductImage> uploadedImages = new ArrayList<>();

        try {
            Files.createDirectories(uploadDirectory);

            for (MultipartFile file : files) {

                validateFile(file);

                String contentType = file.getContentType();

                String extension = switch (contentType) {
                    case "image/jpeg" -> ".jpg";
                    case "image/png" -> ".png";
                    case "image/webp" -> ".webp";
                    default -> throw new IllegalArgumentException(
                            "Unsupported image type"
                    );
                };

                String fileName = UUID.randomUUID() + extension;

                Path destination = uploadDirectory.resolve(fileName)
                        .normalize();

                if (!destination.startsWith(uploadDirectory)) {
                    throw new IllegalArgumentException("Invalid file path");
                }

                Files.copy(
                        file.getInputStream(),
                        destination,
                        StandardCopyOption.REPLACE_EXISTING
                );

                ProductImage image = new ProductImage();
                image.setFileName(fileName);
                image.setFilePath(destination.toString());
                image.setContentType(contentType);
                image.setProduct(product);

                uploadedImages.add(imageRepository.save(image));
            }

            return uploadedImages;

        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not store product images", exception
            );
        }
    }

    // GET PRODUCT IMAGES
    @Transactional(readOnly = true)
    public List<ProductImage> getProductImages(Long productId) {

        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Product not found");
        }

        return imageRepository.findByProductId(productId);
    }

    // GET ONE IMAGE
    @Transactional(readOnly = true)
    public ProductImage getImage(Long productId, Long imageId) {

        return imageRepository.findByIdAndProductId(imageId, productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Image not found"));
    }

    // DELETE IMAGE
    @Transactional
    public void deleteImage(
            Long productId,
            Long imageId,
            String currentUserEmail
    ) {

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Product not found"));

        verifyOwnership(product, currentUserEmail);

        ProductImage image = imageRepository
                .findByIdAndProductId(imageId, productId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Image not found"));

        try {
            Files.deleteIfExists(Paths.get(image.getFilePath()));
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not delete image file", exception
            );
        }

        imageRepository.delete(image);
    }

    // VALIDATE IMAGE
    private void validateFile(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Image cannot be empty");
        }

        if (file.getSize() > 5 * 1024 * 1024) {
            throw new IllegalArgumentException(
                    "Each image must be 5 MB or smaller"
            );
        }

        if (!ALLOWED_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException(
                    "Only JPEG, PNG and WEBP images are allowed"
            );
        }
    }

    // VERIFY PRODUCT OWNER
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
}
