package in.macromeal.ordering.repository;

import in.macromeal.ordering.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {

    Optional<CustomerOrder> findByUserIdAndIdempotencyKey(long userId, String key);

    List<CustomerOrder> findByUserIdOrderByIdDesc(long userId, Limit limit);

    List<CustomerOrder> findByStatusInAndServiceDateLessThanEqualOrderByServiceDateAscIdAsc(
            Collection<OrderStatus> statuses, LocalDate date);

    List<CustomerOrder> findByStatusAndServiceDate(OrderStatus status, LocalDate date);

    /** Every status change goes through this lock. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> lockById(long id);

    @Query("select o.id from CustomerOrder o where o.status = in.macromeal.ordering.domain.OrderStatus.PENDING_PAYMENT and o.placedAt < :cutoff")
    List<Long> unpaidBefore(Instant cutoff);
}
