package demo;

import org.springframework.stereotype.Service;

@Service
class OrderService {
    private final OrderRepository orders;

    OrderService(OrderRepository orders) {
        this.orders = orders;
    }

    Order createOrder(Order order) {
        validateQuantity(order.quantity);
        return orders.save(order);
    }

    void validateQuantity(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be positive");
    }

    Order loadOrder(long id) {
        return orders.findById(id).orElseThrow();
    }
}