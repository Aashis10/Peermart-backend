package com.peermart.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.peermart.backend.entity.Category;
import com.peermart.backend.entity.EmailVerificationToken;
import com.peermart.backend.entity.User;
import com.peermart.backend.entity.enums.UserRole;
import com.peermart.backend.repository.CategoryRepository;
import com.peermart.backend.repository.EmailVerificationTokenRepository;
import com.peermart.backend.repository.UserRepository;
import com.peermart.backend.security.JwtService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class PeerMartFeatureIntegrationTests {

    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void categoriesAreSeededWithoutDuplicatesAndPreserveExisting() {
        List<Category> categories = categoryRepository.findAll();
        assertThat(categories).extracting(Category::getName)
                .contains("Electronics", "Books", "Mobile Phones", "Laptops",
                        "Academic Books", "Men's Clothing", "Furniture",
                        "Sports Equipment", "Guitars", "Bicycles", "Miscellaneous Items");

        long electronicsCount = categories.stream()
                .filter(c -> c.getName().equalsIgnoreCase("Electronics"))
                .count();
        assertThat(electronicsCount).isEqualTo(1);
    }

    @Test
    void emailVerificationFlowAndAccessControl() throws Exception {
        String email = "verify-" + UUID.randomUUID() + "@example.com";
        String registerBody = """
                {
                  "fullName": "Verify User",
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.token").doesNotExist());

        User user = userRepository.findByEmail(email).orElseThrow();
        assertThat(user.isEmailVerified()).isFalse();

        // Login blocked before verification
        String loginBody = """
                {
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isForbidden());

        // Even with a JWT, unverified user is blocked from protected endpoints
        String forgedJwt = jwtService.generateToken(email);
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + forgedJwt))
                .andExpect(status().isForbidden());

        // Invalid token
        mockMvc.perform(get("/api/auth/verify-email").param("token", "nonexistent-token"))
                .andExpect(status().isBadRequest());

        // Resend verification within 60s hits rate limit (429), and unknown email returns generic 200
        String unknownResendBody = """
                {
                  "email": "unknown-%s@example.com"
                }
                """.formatted(UUID.randomUUID());
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownResendBody))
                .andExpect(status().isOk());

        String resendBody = """
                {
                  "email": "%s"
                }
                """.formatted(email);
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendBody))
                .andExpect(status().isTooManyRequests());

        // Backdate createdAt to test resend after cooldown
        EmailVerificationToken initialToken = tokenRepository.findByUser_IdAndUsedFalse(user.getId()).getFirst();
        initialToken.setCreatedAt(LocalDateTime.now().minusSeconds(65));
        tokenRepository.save(initialToken);

        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resendBody))
                .andExpect(status().isOk());

        List<EmailVerificationToken> activeTokens = tokenRepository.findByUser_IdAndUsedFalse(user.getId());
        assertThat(activeTokens).hasSize(1);
        EmailVerificationToken activeToken = activeTokens.getFirst();

        // Verify with valid token
        mockMvc.perform(get("/api/auth/verify-email").param("token", activeToken.getToken()))
                .andExpect(status().isOk());

        // Second click on already-verified user returns 200 idempotently
        mockMvc.perform(get("/api/auth/verify-email").param("token", activeToken.getToken()))
                .andExpect(status().isOk());

        // Login succeeds after verification
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.emailVerified").value(true));
    }

    @Test
    void expiredVerificationTokenReturnsGone() throws Exception {
        String email = "expired-" + UUID.randomUUID() + "@example.com";
        String registerBody = """
                {
                  "fullName": "Expired User",
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated());

        User user = userRepository.findByEmail(email).orElseThrow();
        EmailVerificationToken token = tokenRepository.findByUser_IdAndUsedFalse(user.getId()).getFirst();
        token.setExpiresAt(LocalDateTime.now().minusMinutes(5));
        tokenRepository.save(token);

        mockMvc.perform(get("/api/auth/verify-email").param("token", token.getToken()))
                .andExpect(status().isGone());
    }

    @Test
    void endToEndMarketplaceSoldHidingHistoryNotificationsAndChat() throws Exception {
        String sellerToken = registerAndVerify("Seller One", "seller-" + UUID.randomUUID() + "@example.com");
        String buyerToken = registerAndVerify("Buyer One", "buyer-" + UUID.randomUUID() + "@example.com");
        String outsiderToken = registerAndVerify("Outsider", "outsider-" + UUID.randomUUID() + "@example.com");

        Long sellerId = getMyUserId(sellerToken);
        Long buyerId = getMyUserId(buyerToken);

        Category category = categoryRepository.findAll().getFirst();
        String uniqueTitle = "MacBook Pro " + UUID.randomUUID();

        // 1. Seller creates product
        String productBody = """
                {
                  "title": "%s",
                  "description": "Good condition laptop",
                  "price": 95000.00,
                  "condition": "GOOD",
                  "categoryId": %d
                }
                """.formatted(uniqueTitle, category.getId());

        MvcResult productResult = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productBody))
                .andExpect(status().isCreated())
                .andReturn();

        Long productId = objectMapper.readTree(productResult.getResponse().getContentAsString()).get("id").asLong();

        // Visible in public search while AVAILABLE
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + buyerToken)
                        .param("search", uniqueTitle))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(productId));

        // 2. Buyer sends purchase request, seller rejects, buyer can re-request
        MvcResult rejectedPrResult = mockMvc.perform(post("/api/purchase-requests/product/" + productId)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isCreated())
                .andReturn();
        Long rejectedRequestId = objectMapper.readTree(rejectedPrResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/purchase-requests/" + rejectedRequestId + "/reject")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk());

        // Re-request after rejection succeeds
        MvcResult prResult = mockMvc.perform(post("/api/purchase-requests/product/" + productId)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isCreated())
                .andReturn();
        Long requestId = objectMapper.readTree(prResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1));

        // 3. Seller accepts request -> Buyer & Seller get notifications
        mockMvc.perform(put("/api/purchase-requests/" + requestId + "/accept")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk());

        // 4. Buyer retrieves OTP and Seller verifies handover -> Product becomes SOLD
        MvcResult otpResult = mockMvc.perform(get("/api/purchase-requests/" + requestId + "/handover-otp")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andReturn();
        String otp = objectMapper.readTree(otpResult.getResponse().getContentAsString()).get("otp").asText();

        String verifyBody = """
                {
                  "otp": "%s"
                }
                """.formatted(otp);
        mockMvc.perform(post("/api/purchase-requests/" + requestId + "/verify-handover")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifyBody))
                .andExpect(status().isOk());

        // 5. Sold product is hidden from public listings/search/category/status=SOLD
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + buyerToken)
                        .param("search", uniqueTitle))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + buyerToken)
                        .param("search", uniqueTitle)
                        .param("status", "SOLD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        // Product details still accessible with SOLD status
        mockMvc.perform(get("/api/products/" + productId)
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD"));

        // New purchase request on SOLD product rejected
        mockMvc.perform(post("/api/purchase-requests/product/" + productId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isConflict());

        // 6. Purchase and Selling History
        mockMvc.perform(get("/api/users/me/purchases")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].purchaseRequestId").value(requestId))
                .andExpect(jsonPath("$.content[0].productId").value(productId))
                .andExpect(jsonPath("$.content[0].transactionStatus").value("COMPLETED"));

        mockMvc.perform(get("/api/users/me/sales")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].purchaseRequestId").value(requestId))
                .andExpect(jsonPath("$.content[0].productId").value(productId));

        // 7. Rating triggers notification
        String reviewBody = """
                {
                  "purchaseRequestId": %d,
                  "rating": 5,
                  "comment": "Smooth handover!"
                }
                """.formatted(requestId);
        mockMvc.perform(post("/api/reviews")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewBody))
                .andExpect(status().isCreated());

        // 8. Notification ownership & read/delete
        MvcResult sellerNotifs = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode notifArray = objectMapper.readTree(sellerNotifs.getResponse().getContentAsString()).get("content");
        assertThat(notifArray.size()).isGreaterThanOrEqualTo(4);
        Long firstNotifId = notifArray.get(0).get("id").asLong();

        // Buyer cannot mark Seller's notification as read
        mockMvc.perform(put("/api/notifications/" + firstNotifId + "/read")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/notifications/" + firstNotifId + "/read")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isRead").value(true));

        mockMvc.perform(put("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(delete("/api/notifications/" + firstNotifId)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isNoContent());

        // 9. Chat & Messaging
        // Cannot message yourself
        String selfChatBody = """
                {
                  "recipientId": %d,
                  "productId": %d
                }
                """.formatted(buyerId, productId);
        mockMvc.perform(post("/api/conversations")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(selfChatBody))
                .andExpect(status().isBadRequest());

        // Start conversation Buyer -> Seller
        String startChatBody = """
                {
                  "recipientId": %d,
                  "productId": %d,
                  "initialMessage": "Hi, is this still available?"
                }
                """.formatted(sellerId, productId);
        MvcResult convResult = mockMvc.perform(post("/api/conversations")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(startChatBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lastMessage").value("Hi, is this still available?"))
                .andReturn();
        Long convId = objectMapper.readTree(convResult.getResponse().getContentAsString()).get("id").asLong();

        // Outsider cannot access conversation or messages
        mockMvc.perform(get("/api/conversations/" + convId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Seller reads messages and replies
        mockMvc.perform(put("/api/conversations/" + convId + "/messages/read")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk());

        String replyBody = """
                {
                  "content": "Thanks for buying!"
                }
                """;
        mockMvc.perform(post("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(replyBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.content").value("Thanks for buying!"));

        mockMvc.perform(get("/api/conversations/" + convId + "/messages")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    private String registerAndVerify(String fullName, String email) throws Exception {
        String registerBody = """
                {
                  "fullName": "%s",
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(fullName, email);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated());

        User user = userRepository.findByEmail(email).orElseThrow();
        EmailVerificationToken token = tokenRepository.findByUser_IdAndUsedFalse(user.getId()).getFirst();

        mockMvc.perform(get("/api/auth/verify-email").param("token", token.getToken()))
                .andExpect(status().isOk());

        String loginBody = """
                {
                  "email": "%s",
                  "password": "Password123!"
                }
                """.formatted(email);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readTree(loginResult.getResponse().getContentAsString()).get("token").asText();
    }

    private Long getMyUserId(String jwt) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void adminQueriesProfileImagesAndPublicProfilesWorkEndToEnd() throws Exception {
        // Create transactional test admin (rolled back after test)
        String adminEmail = "test-admin-" + UUID.randomUUID() + "@example.com";
        User admin = new User();
        admin.setFullName("Test Admin");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode("AdminPass123!"));
        admin.setRole(UserRole.ADMIN);
        admin.setEmailVerified(true);
        admin = userRepository.save(admin);

        // Normal login rejects ADMIN, admin login succeeds
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"AdminPass123!\"}".formatted(adminEmail)))
                .andExpect(status().isUnauthorized());

        MvcResult adminLoginRes = mockMvc.perform(post("/api/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"AdminPass123!\"}".formatted(adminEmail)))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLoginRes.getResponse().getContentAsString()).get("token").asText();

        String sellerToken = registerAndVerify("Special_Seller%Name", "special-" + UUID.randomUUID() + "@example.com");
        Long sellerId = getMyUserId(sellerToken);
        Category category = categoryRepository.findAll().getFirst();

        // Create product with % and _ in title
        String productTitle = "100% Genuine_Item " + UUID.randomUUID();
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "%s",
                                  "description": "Test_desc with 50%% discount",
                                  "price": 1500.00,
                                  "condition": "GOOD",
                                  "categoryId": %d
                                }
                                """.formatted(productTitle, category.getId())))
                .andExpect(status().isCreated());

        // Admin Products: no filters, each filter, all filters, blank search, % and _ literal search
        mockMvc.perform(get("/api/admin/products").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        mockMvc.perform(get("/api/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "   "))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("status", "AVAILABLE"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("removed", "false"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "100% Genuine_Item")
                        .param("status", "AVAILABLE")
                        .param("removed", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value(productTitle));

        // Searching with just "_" must NOT match unrelated items
        mockMvc.perform(get("/api/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "Genuine_Item"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value(productTitle));

        // Admin Users: no filters, individual filters, combined filters
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "Special_Seller%Name")
                        .param("role", "USER")
                        .param("blocked", "false")
                        .param("verified", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(sellerId));

        // Admin Reports & Dashboard
        mockMvc.perform(get("/api/admin/reports").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reports")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("status", "OPEN")
                        .param("type", "PRODUCT"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").isNumber());

        // Profile image validation: non-image rejected, >2MB rejected, valid PNG accepted & served
        MockMultipartFile fakeImage = new MockMultipartFile(
                "file", "bad.png", "image/png", "not-a-png".getBytes());
        mockMvc.perform(multipart("/api/users/me/profile-image")
                        .file(fakeImage)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isBadRequest());

        byte[] oversized = new byte[2 * 1024 * 1024 + 10];
        oversized[0] = (byte) 0x89;
        oversized[1] = 0x50;
        oversized[2] = 0x4E;
        oversized[3] = 0x47;
        MockMultipartFile tooBig = new MockMultipartFile(
                "file", "big.png", "image/png", oversized);
        mockMvc.perform(multipart("/api/users/me/profile-image")
                        .file(tooBig)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isBadRequest());

        byte[] validPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00};
        MockMultipartFile goodPng = new MockMultipartFile(
                "file", "avatar.png", "image/png", validPng);
        mockMvc.perform(multipart("/api/users/me/profile-image")
                        .file(goodPng)
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfileImage").value(true));

        mockMvc.perform(get("/api/users/" + sellerId + "/profile-image"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        // Public profile works when logged out, returns 404 for ADMIN or unknown id
        mockMvc.perform(get("/api/users/" + sellerId + "/public-profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(sellerId))
                .andExpect(jsonPath("$.hasProfileImage").value(true))
                .andExpect(jsonPath("$.email").doesNotExist());

        mockMvc.perform(get("/api/users/" + sellerId + "/public-products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value(productTitle));

        mockMvc.perform(get("/api/reviews/user/" + sellerId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users/" + admin.getId() + "/public-profile"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/users/99999999/public-profile"))
                .andExpect(status().isNotFound());

        // Cleanup uploaded file
        mockMvc.perform(delete("/api/users/me/profile-image")
                        .header("Authorization", "Bearer " + sellerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfileImage").value(false));
    }

    @Test
    void blockUnblockUserAndGeneralReportsWithRateLimitWorkEndToEnd() throws Exception {
        String adminEmail = "admin-rpt-" + UUID.randomUUID() + "@example.com";
        User admin = new User();
        admin.setFullName("Report Admin");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode("AdminPass123!"));
        admin.setRole(UserRole.ADMIN);
        admin.setEmailVerified(true);
        userRepository.save(admin);

        MvcResult adminLoginRes = mockMvc.perform(post("/api/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"AdminPass123!\"}".formatted(adminEmail)))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLoginRes.getResponse().getContentAsString()).get("token").asText();

        String userEmail = "reporter-" + UUID.randomUUID() + "@example.com";
        String userToken = registerAndVerify("Reporter User", userEmail);
        Long userId = getMyUserId(userToken);

        // (a) Admin blocks user -> login returns 403 -> admin unblocks -> login succeeds
        mockMvc.perform(put("/api/admin/users/" + userId + "/block")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(userEmail)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Your account has been suspended"));

        mockMvc.perform(put("/api/admin/users/" + userId + "/unblock")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(false));

        MvcResult reLoginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Password123!\"}".formatted(userEmail)))
                .andExpect(status().isOk())
                .andReturn();
        userToken = objectMapper.readTree(reLoginRes.getResponse().getContentAsString()).get("token").asText();

        // (b) Submit GENERAL report -> appears in /api/admin/reports?type=GENERAL and dashboard openReports
        MvcResult genRes = mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "GENERAL",
                                  "reason": "TECHNICAL_ISSUE",
                                  "reference": "/products/12",
                                  "description": "Images fail to load on slow mobile connections."
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("GENERAL"))
                .andExpect(jsonPath("$.reference").value("/products/12"))
                .andReturn();
        Long genReportId = objectMapper.readTree(genRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/admin/reports")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("type", "GENERAL")
                        .param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(genReportId))
                .andExpect(jsonPath("$.content[0].reporterEmail").value(userEmail));

        // Reject REMOVE_LISTING / BLOCK_USER on GENERAL report (400)
        mockMvc.perform(put("/api/admin/reports/" + genReportId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adminNote\":\"Not allowed\",\"action\":\"REMOVE_LISTING\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/reports/" + genReportId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adminNote\":\"Not allowed\",\"action\":\"BLOCK_USER\"}"))
                .andExpect(status().isBadRequest());

        // Resolve GENERAL report with NONE
        mockMvc.perform(put("/api/admin/reports/" + genReportId + "/resolve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adminNote\":\"Investigated and fixed\",\"action\":\"NONE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // (d) Submit 4 more reports (total 5) then 6th returns 429
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/reports")
                            .header("Authorization", "Bearer " + userToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "type": "GENERAL",
                                      "reason": "OTHER",
                                      "description": "Report number %d with enough detail."
                                    }
                                    """.formatted(i + 2)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/reports")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "GENERAL",
                                  "reason": "OTHER",
                                  "description": "Sixth report within 24 hours should fail."
                                }
                                """))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void multiWordSearchRelevanceWildcardEscapingAndSuggestionsWork() throws Exception {
        String sellerToken = registerAndVerify("Search Seller", "search-seller-" + UUID.randomUUID() + "@example.com");
        Category category = categoryRepository.findAll().getFirst();
        String tag = UUID.randomUUID().toString().substring(0, 8);

        // 1. Title starts with "Samsung"
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Samsung Galaxy J2 %s",
                                  "description": "Clean phone, 100%% working condition",
                                  "price": 8000.00,
                                  "condition": "GOOD",
                                  "categoryId": %d
                                }
                                """.formatted(tag, category.getId())))
                .andExpect(status().isCreated());

        // 2. Title contains "Asus", description contains "laptop"
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Asus VivoBook 15 %s",
                                  "description": "Great student laptop with SSD",
                                  "price": 45000.00,
                                  "condition": "LIKE_NEW",
                                  "categoryId": %d
                                }
                                """.formatted(tag, category.getId())))
                .andExpect(status().isCreated());

        // 3. Description-only match for "VivoBook" (lower price to test price sort vs relevance)
        mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Budget Notebook %s",
                                  "description": "Similar to VivoBook series",
                                  "price": 12000.00,
                                  "condition": "FAIR",
                                  "categoryId": %d
                                }
                                """.formatted(tag, category.getId())))
                .andExpect(status().isCreated());

        // Multi-word search across title + description
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("search", "asus laptop " + tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Asus VivoBook 15 " + tag));

        // Relevance: title match ("Asus VivoBook...") ranks above description-only match ("Budget Notebook...")
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("search", "vivobook " + tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Asus VivoBook 15 " + tag))
                .andExpect(jsonPath("$.content[1].title").value("Budget Notebook " + tag));

        // Explicit price sort disables relevance ordering
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("search", "vivobook " + tag)
                        .param("sortBy", "price")
                        .param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Budget Notebook " + tag))
                .andExpect(jsonPath("$.content[1].title").value("Asus VivoBook 15 " + tag));

        // Wildcard escaping: "100%" matches only the item with literal "100%"
        mockMvc.perform(get("/api/products")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("search", "100% " + tag))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Samsung Galaxy J2 " + tag));

        // Suggestions: q < 2 chars -> empty; q = "sam" -> short phrase
        mockMvc.perform(get("/api/products/suggestions")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("q", "s"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/products/suggestions")
                        .header("Authorization", "Bearer " + sellerToken)
                        .param("q", "sam"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("Samsung Galaxy J2 " + tag));
    }
}
