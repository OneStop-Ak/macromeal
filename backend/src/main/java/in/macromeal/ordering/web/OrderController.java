package in.macromeal.ordering.web;

import in.macromeal.catalog.api.CatalogApi.Pick;
import in.macromeal.catalog.api.CatalogApi.Selection;
import in.macromeal.common.security.CurrentUser;
import in.macromeal.ordering.api.OrderType;
import in.macromeal.ordering.domain.OrderStatus;
import in.macromeal.ordering.service.OrderService;
import in.macromeal.ordering.service.OrderService.LineInput;
import in.macromeal.ordering.service.OrderService.OrderView;
import in.macromeal.ordering.service.OrderService.PlaceOrder;
import in.macromeal.ordering.service.OrderService.PlacedOrder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
class OrderController {

    private final OrderService orders;

    OrderController(OrderService orders) { this.orders = orders; }

    @PostMapping("/orders")
    PlacedOrder place(Authentication auth, @Valid @RequestBody OrderBody b) {
        return orders.place(CurrentUser.id(auth), new PlaceOrder(b.idempotencyKey(), b.type(), b.address(), b.note(),
                b.lines().stream().map(l -> new LineInput(new Selection(l.menuItemId(), l.picks()), l.quantity())).toList()));
    }

    @GetMapping("/orders")
    List<OrderView> mine(Authentication auth) { return orders.mine(CurrentUser.id(auth)); }

    @GetMapping("/orders/{id}")
    OrderView one(Authentication auth, @PathVariable long id) { return orders.get(CurrentUser.id(auth), id); }

    @PostMapping("/orders/{id}/cancel")
    OrderView cancel(Authentication auth, @PathVariable long id) { return orders.cancelMine(CurrentUser.id(auth), id); }

    @GetMapping("/kitchen/orders")
    List<OrderView> queue() { return orders.kitchenQueue(); }

    @PostMapping("/kitchen/orders/{id}/status")
    OrderView advance(@PathVariable long id, @Valid @RequestBody StatusBody b) { return orders.advance(id, b.status()); }

    record LineBody(Long menuItemId, @Size(max = 20) List<@NotNull Pick> picks, @Min(1) @Max(20) int quantity) {}
    record OrderBody(@NotBlank @Size(max = 64) String idempotencyKey, @NotNull OrderType type,
                     @Size(max = 500) String address, @Size(max = 300) String note,
                     @NotNull @Size(min = 1, max = 20) List<@NotNull @Valid LineBody> lines) {}
    record StatusBody(@NotNull OrderStatus status) {}
}
