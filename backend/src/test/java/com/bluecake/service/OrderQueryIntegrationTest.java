package com.bluecake.service;

import com.bluecake.dto.order.OrderResponseDTO;
import com.bluecake.dto.order.OrderSummaryResponseDTO;
import com.bluecake.entity.Order;
import com.bluecake.entity.User;
import com.bluecake.enums.OrderStatus;
import com.bluecake.enums.Role;
import com.bluecake.repository.OrderRepository;
import com.bluecake.repository.UserRepository;
import com.bluecake.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class OrderQueryIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        for (Long orderId : orderIds) {
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
        }
        for (Long userId : userIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        orderIds.clear();
        userIds.clear();
    }

    @Test
    void clientShouldOnlyListAndOpenOwnOrders() {
        User owner = createUser();
        User other = createUser();
        Order olderOwn = createOrder(owner, LocalDateTime.of(2026, 12, 15, 10, 0), "50000.00");
        Order newerOwn = createOrder(owner, LocalDateTime.of(2026, 12, 15, 11, 0), "60000.00");
        Order foreign = createOrder(other, LocalDateTime.of(2026, 12, 15, 12, 0), "70000.00");

        authenticate(owner);

        List<OrderSummaryResponseDTO> myOrders = orderService.findMyOrders();
        assertEquals(2, myOrders.size());
        assertEquals(newerOwn.getId(), myOrders.get(0).id());
        assertEquals(olderOwn.getId(), myOrders.get(1).id());

        OrderResponseDTO detail = orderService.getMyOrder(olderOwn.getId());
        assertEquals(olderOwn.getId(), detail.id());
        assertEquals(owner.getId(), detail.userId());
        assertEquals("Destinatario " + owner.getId(), detail.delivery().recipientName());

        assertThrows(AccessDeniedException.class,
                () -> orderService.getMyOrder(foreign.getId()));
    }

    private User createUser() {
        User user = new User();
        user.setFirstName("Test");
        user.setLastName("Client");
        user.setEmail("order-query-" + UUID.randomUUID() + "@example.com");
        user.setPassword("encoded-password");
        user.setPhone("3001234567");
        user.setRole(Role.CLIENT);
        userRepository.saveAndFlush(user);
        userIds.add(user.getId());
        return user;
    }

    private Order createOrder(User user, LocalDateTime createdAt, String total) {
        Order order = new Order();
        order.setUser(user);
        order.setStatus(OrderStatus.PENDING);
        order.setSubtotal(new BigDecimal(total).subtract(new BigDecimal("5000.00")));
        order.setDeliveryFee(new BigDecimal("5000.00"));
        order.setTotal(new BigDecimal(total));
        order.setCreatedAt(createdAt);
        order.setDeliveryDate(createdAt.plusDays(5));
        order.setRecipientName("Destinatario " + user.getId());
        order.setRecipientPhone("3001234567");
        order.setDeliveryAddress("Calle 1 # 2-3");
        order.setDeliveryNeighborhood("Centro");
        order.setDeliveryCity("Cúcuta");
        orderRepository.saveAndFlush(order);
        orderIds.add(order.getId());
        return order;
    }

    private void authenticate(User user) {
        AuthenticatedUser principal = AuthenticatedUser.from(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
