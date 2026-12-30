package in.macromeal.payment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import in.macromeal.common.error.BusinessRuleException;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RazorpayGatewayTest {

    private static RazorpayGateway gateway(String url) {
        return new RazorpayGateway(new ObjectMapper(), url, "key", "secret", "hook");
    }

    private static String sign(String body) throws Exception {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("hook".getBytes(UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(UTF_8)));
    }

    @Test
    void readsOnlyCorrectlySignedCaptures() throws Exception {
        var g = gateway("http://localhost");
        var body = """
                {"event":"payment.captured","payload":{"payment":{"entity":{"id":"pay_1","order_id":"order_1","amount":5000}}}}""";
        assertThat(g.readWebhook(body, sign(body))).contains(new PaymentGateway.Capture("order_1", "pay_1", 5000));
        assertThatThrownBy(() -> g.readWebhook(body.replace("5000", "1"), sign(body))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> g.readWebhook(body, null)).isInstanceOf(BusinessRuleException.class);
        var other = "{\"event\":\"payment.failed\"}";
        assertThat(g.readWebhook(other, sign(other))).isEmpty();
    }

    @Test
    void createsAnOrderWithBasicAuth() throws Exception {
        var seen = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/orders", x -> {
            seen.set(x.getRequestHeaders().getFirst("Authorization") + " " + new String(x.getRequestBody().readAllBytes(), UTF_8));
            var reply = "{\"id\":\"order_9\"}".getBytes(UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(200, reply.length);
            x.getResponseBody().write(reply);
            x.close();
        });
        server.start();
        try {
            assertThat(gateway("http://localhost:" + server.getAddress().getPort()).createOrder(5000, "order-1")).isEqualTo("order_9");
            assertThat(seen.get()).startsWith("Basic a2V5OnNlY3JldA==").contains("\"amount\":5000", "\"currency\":\"INR\"");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void refusesToStartWithoutKeys() {
        assertThatThrownBy(() -> new RazorpayGateway(new ObjectMapper(), "http://localhost", "", "", ""))
                .isInstanceOf(IllegalStateException.class);
    }
}
