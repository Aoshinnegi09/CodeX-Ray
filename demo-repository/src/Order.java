package demo;

import jakarta.persistence.*;

@Entity
class Order {
    @Id @GeneratedValue Long id;
    int quantity;
}