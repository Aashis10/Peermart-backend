
package com.peermart.backend.dto.request;

import com.peermart.backend.entity.enums.ProductCondition;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record CreateProductRequest(

        @NotBlank
        @Size(max = 150)
        String title,

        @NotBlank
        String description,

        @NotNull
        @DecimalMin("0.01")
        BigDecimal price,

        @NotNull
        ProductCondition condition,

        @NotNull(message = "Category ID is required")
        Long categoryId

) {
}
