package com.bluecake.controller;

import com.bluecake.config.SecurityConfig;
import com.bluecake.entity.Cart;
import com.bluecake.entity.CartItem;
import com.bluecake.entity.Order;
import com.bluecake.entity.Product;
import com.bluecake.entity.ProductVariant;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.Role;
import com.bluecake.exception.ConflictException;
import com.bluecake.exception.GlobalExceptionHandler;
import com.bluecake.repository.CartItemRepository;
import com.bluecake.repository.CartRepository;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.ProductVariantRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.CurrentUserProvider;
import com.bluecake.security.CustomUserDetailsService;
import com.bluecake.security.JwtAuthenticationFilter;
import com.bluecake.security.JwtService;
import com.bluecake.security.RestAccessDeniedHandler;
import com.bluecake.security.RestAuthenticationEntryPoint;
import com.bluecake.service.CartService;
import com.bluecake.service.InventoryService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CartController.class)
@Import({
        SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class,
        CustomUserDetailsService.class, CurrentUserProvider.class, CartService.class,
        RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, GlobalExceptionHandler.class
})
class CartControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Value("${app.jwt.secret}") private String jwtSecret;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private CartRepository cartRepository;
    @MockitoBean private CartItemRepository cartItemRepository;
    @MockitoBean private OrderRepository orderRepository;
    @MockitoBean private ProductVariantRepository productVariantRepository;
    @MockitoBean private InventoryService inventoryService;

    private User client;
    private Cart cart;
    private ProductVariant variant;
    private String clientToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        client = user(10L, "laura@example.com", Role.CLIENT);
        User admin = user(1L, "admin@bluecake.local", Role.ADMIN);

        cart = new Cart();
        ReflectionTestUtils.setField(cart, "id", 100L);
        cart.setUser(client);

        Product product = new Product();
        ReflectionTestUtils.setField(product, "id", 20L);
        product.setName("Torta de Chocolate");
        product.setImageUrl("https://example.com/torta.jpg");
        product.setActive(true);

        variant = new ProductVariant();
        ReflectionTestUtils.setField(variant, "id", 101L);
        ReflectionTestUtils.setField(variant, "product", product);
        variant.setSize("Mediana");
        variant.setFlavor("Chocolate");
        variant.setPrice(new BigDecimal("55000.00"));
        variant.setActive(true);

        when(userRepository.findByEmail("laura@example.com")).thenReturn(Optional.of(client));
        when(userRepository.findByEmail("admin@bluecake.local")).thenReturn(Optional.of(admin));

        clientToken = jwtService.generateToken(client);
        adminToken = jwtService.generateToken(admin);
    }

    @Test
    void shouldAddItemForClientWithBearerAndLowercaseBearerPrefix() throws Exception {
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(101L)).thenReturn(Optional.of(variant));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        when(cartItemRepository.saveAndFlush(any(CartItem.class))).thenAnswer(inv -> {
            CartItem item = inv.getArgument(0);
            if (item.getId() == null) {
                ReflectionTestUtils.setField(item, "id", 500L);
            }
            return item;
        });

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":101,\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(500))
                .andExpect(jsonPath("$.items[0].variantId").value(101))
                .andExpect(jsonPath("$.items[0].productName").value("Torta de Chocolate"))
                .andExpect(jsonPath("$.items[0].imageUrl").value("https://example.com/torta.jpg"))
                .andExpect(jsonPath("$.items[0].size").value("Mediana"))
                .andExpect(jsonPath("$.items[0].flavor").value("Chocolate"))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].unitPrice").value(55000.00))
                .andExpect(jsonPath("$.items[0].subtotal").value(110000.00))
                .andExpect(jsonPath("$.subtotal").value(110000.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.pendingOrderId").value(nullValue()))
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":101,\"quantity\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void shouldReturn401ForMissingInvalidExpiredAndNoExpJwt() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expired = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "CLIENT")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String noExp = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "CLIENT")
                .issuedAt(new Date())
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String body = "{\"variantId\":101,\"quantity\":1}";

        mockMvc.perform(post("/api/cart/items").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer invalid.jwt.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + expired)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + noExp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void shouldReturn403ForAdminRole() throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":101,\"quantity\":1}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void shouldReturn400ForInvalidValuesFractionalNumbersAndMalformedJson() throws Exception {
        List<String> badPayloads = List.of(
                "{}",
                "{\"variantId\":101}",
                "{\"quantity\":1}",
                "{\"variantId\":0,\"quantity\":1}",
                "{\"variantId\":-1,\"quantity\":1}",
                "{\"variantId\":101,\"quantity\":0}",
                "{\"variantId\":101,\"quantity\":-2}",
                "{\"variantId\":101,\"quantity\":1.5}",
                "{\"variantId\":101.5,\"quantity\":1}",
                "{\"variantId\":101,\"quantity\":\"dos\"}",
                "{\"variantId\":101,\"quantity\":999999999999}",
                "{invalid"
        );

        for (String payload : badPayloads) {
            mockMvc.perform(post("/api/cart/items")
                            .header("Authorization", "Bearer " + clientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void shouldReturn404WhenCartOrVariantNotFound() throws Exception {
        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":101,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(999L)).thenReturn(Optional.empty());
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":999,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldReturn409WhenPendingOrderExistsOrInventoryUnavailable() throws Exception {
        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 88L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":101,\"quantity\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(productVariantRepository.findById(101L)).thenReturn(Optional.of(variant));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        doThrow(new ConflictException("Insufficient ingredient stock for the requested quantities"))
                .when(inventoryService).validateAvailability(Map.of(101L, 5));

        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"variantId\":101,\"quantity\":5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldGetCartForClientWithBearerAndLowercaseBearerIncludingLockedAndEmptyStates() throws Exception {
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());

        mockMvc.perform(get("/api/cart").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.subtotal").value(0.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.pendingOrderId").value(nullValue()))
                .andExpect(jsonPath("$.available").value(false));

        CartItem existing = cartItem(500L, cart, variant, 2);
        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 91L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(existing));

        mockMvc.perform(get("/api/cart").header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(500))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[0].unitPrice").value(55000.00))
                .andExpect(jsonPath("$.items[0].subtotal").value(110000.00))
                .andExpect(jsonPath("$.subtotal").value(110000.00))
                .andExpect(jsonPath("$.locked").value(true))
                .andExpect(jsonPath("$.pendingOrderId").value(91))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void shouldUpdateAndDeleteCartItemWithBearerAndLowercaseBearer() throws Exception {
        CartItem existing = cartItem(500L, cart, variant, 2);

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(existing));
        when(cartItemRepository.saveAndFlush(existing)).thenReturn(existing);

        mockMvc.perform(put("/api/cart/items/500")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items[0].id").value(500))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[0].subtotal").value(165000.00))
                .andExpect(jsonPath("$.subtotal").value(165000.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.pendingOrderId").value(nullValue()))
                .andExpect(jsonPath("$.available").value(true));

        mockMvc.perform(delete("/api/cart/items/500")
                        .header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.subtotal").value(0.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.pendingOrderId").value(nullValue()))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void shouldReturn401ForGetPutDeleteWithMissingTamperedExpiredAndNoExpJwt() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expired = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "CLIENT")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String noExp = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "CLIENT")
                .issuedAt(new Date())
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String tampered = clientToken.substring(0, clientToken.length() - 2) + "xx";
        List<String> badHeaders = List.of("", "Bearer " + tampered, "Bearer " + expired, "Bearer " + noExp);

        for (String header : badHeaders) {
            var getReq = get("/api/cart");
            var putReq = put("/api/cart/items/500").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}");
            var delReq = delete("/api/cart/items/500");
            if (!header.isEmpty()) {
                getReq.header("Authorization", header);
                putReq.header("Authorization", header);
                delReq.header("Authorization", header);
            }
            mockMvc.perform(getReq).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
            mockMvc.perform(putReq).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
            mockMvc.perform(delReq).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void shouldReturn403ForAdminAndCrossClientOwnershipOnGetPutDelete() throws Exception {
        mockMvc.perform(get("/api/cart").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(put("/api/cart/items/500")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(delete("/api/cart/items/500").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        Cart otherCart = new Cart();
        ReflectionTestUtils.setField(otherCart, "id", 200L);
        CartItem otherItem = cartItem(999L, otherCart, variant, 1);

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        when(cartItemRepository.findById(999L)).thenReturn(Optional.of(otherItem));

        mockMvc.perform(put("/api/cart/items/999")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(delete("/api/cart/items/999").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void shouldReturn400ForInvalidIdsAndBodiesOnPutAndDelete() throws Exception {
        for (String badId : List.of("0", "-1", "abc")) {
            mockMvc.perform(put("/api/cart/items/" + badId)
                            .header("Authorization", "Bearer " + clientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"quantity\":2}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));

            mockMvc.perform(delete("/api/cart/items/" + badId)
                            .header("Authorization", "Bearer " + clientToken))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        List<String> badBodies = List.of(
                "{}",
                "{\"quantity\":null}",
                "{\"quantity\":0}",
                "{\"quantity\":-2}",
                "{\"quantity\":1.5}",
                "{\"quantity\":\"dos\"}",
                "{\"quantity\":999999999999}",
                "{invalid"
        );
        for (String payload : badBodies) {
            mockMvc.perform(put("/api/cart/items/500")
                            .header("Authorization", "Bearer " + clientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Test
    void shouldReturn404And409OnGetPutDelete() throws Exception {
        when(cartRepository.findByUserId(10L)).thenReturn(Optional.empty());
        mockMvc.perform(get("/api/cart").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());
        when(cartItemRepository.findById(777L)).thenReturn(Optional.empty());

        mockMvc.perform(put("/api/cart/items/777")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(delete("/api/cart/items/777").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 88L);
        pendingOrder.setStatus(OrderStatus.PENDING);
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        mockMvc.perform(put("/api/cart/items/500")
                        .header("Authorization", "Bearer " + clientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(delete("/api/cart/items/500").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldClearCartForClientWithBearerAndLowercaseBearerIncludingAlreadyEmpty() throws Exception {
        CartItem existing = cartItem(500L, cart, variant, 2);

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.empty());
        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of(existing));

        mockMvc.perform(delete("/api/cart/items").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.subtotal").value(0.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.pendingOrderId").value(nullValue()))
                .andExpect(jsonPath("$.available").value(false));

        when(cartItemRepository.findByCartIdOrderByIdAsc(100L)).thenReturn(List.of());

        mockMvc.perform(delete("/api/cart/items").header("Authorization", "bearer " + clientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.subtotal").value(0.00))
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.pendingOrderId").value(nullValue()))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void shouldReturn401ForClearCartWithMissingTamperedExpiredAndNoExpJwt() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        String expired = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "CLIENT")
                .issuedAt(new Date(System.currentTimeMillis() - 120_000L))
                .expiration(new Date(System.currentTimeMillis() - 60_000L))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String noExp = Jwts.builder()
                .subject("laura@example.com")
                .claim("userId", 10L)
                .claim("role", "CLIENT")
                .issuedAt(new Date())
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String tampered = clientToken.substring(0, clientToken.length() - 2) + "xx";
        List<String> badHeaders = List.of("", "Bearer " + tampered, "Bearer " + expired, "Bearer " + noExp);

        for (String header : badHeaders) {
            var req = delete("/api/cart/items");
            if (!header.isEmpty()) {
                req.header("Authorization", header);
            }
            mockMvc.perform(req)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void shouldReturn403ForAdminAnd404And409OnClearCart() throws Exception {
        mockMvc.perform(delete("/api/cart/items").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(delete("/api/cart/items").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        Order pendingOrder = new Order();
        ReflectionTestUtils.setField(pendingOrder, "id", 88L);
        pendingOrder.setStatus(OrderStatus.PENDING);

        when(cartRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(cart));
        when(orderRepository.findFirstByUserIdAndStatusOrderByIdAsc(10L, OrderStatus.PENDING))
                .thenReturn(Optional.of(pendingOrder));

        mockMvc.perform(delete("/api/cart/items").header("Authorization", "Bearer " + clientToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    private CartItem cartItem(Long id, Cart targetCart, ProductVariant targetVariant, int quantity) {
        CartItem item = new CartItem();
        ReflectionTestUtils.setField(item, "id", id);
        item.setProductVariant(targetVariant);
        item.setQuantity(quantity);
        targetCart.addItem(item);
        return item;
    }

    private User user(Long id, String email, Role role) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setEmail(email);
        u.setPassword("$2a$10$hash");
        u.setRole(role);
        return u;
    }
}
