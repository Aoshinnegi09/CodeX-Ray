package demo;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderServiceTest {
    @Test void rejectsZero() {
        assertThrows(IllegalArgumentException.class, () -> new OrderService(null).validateQuantity(0));
    }
}