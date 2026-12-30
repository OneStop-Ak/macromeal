package in.macromeal.payment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.macromeal.common.error.BusinessRuleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

/**
 * Razorpay Orders API. Payment capture must be set to automatic in the Razorpay
 * dashboard, with a webhook for payment.captured pointing at /api/payments/webhook.
 */
@Component
@ConditionalOnProperty(name = "macromeal.payment.provider", havingValue = "razorpay")
class RazorpayGateway implements PaymentGateway {

    private final RestClient http;
    private final ObjectMapper json;
    private final String keyId;
    private final String webhookSecret;

    RazorpayGateway(ObjectMapper json,
                    @Value("${macromeal.payment.razorpay.base-url}") String baseUrl,
                    @Value("${macromeal.payment.razorpay.key-id}") String keyId,
                    @Value("${macromeal.payment.razorpay.key-secret}") String keySecret,
                    @Value("${macromeal.payment.razorpay.webhook-secret}") String webhookSecret) {
        if (keyId.isBlank() || keySecret.isBlank() || webhookSecret.isBlank()) {
            throw new IllegalStateException("Razorpay is selected but its keys are not set");
        }
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(5));
        requests.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requests)
                .defaultHeaders(h -> h.setBasicAuth(keyId, keySecret)).build();
        this.json = json;
        this.keyId = keyId;
        this.webhookSecret = webhookSecret;
    }

    @Override public String provider() { return "razorpay"; }
    @Override public String publicKey() { return keyId; }

    @Override
    public String createOrder(long amountPaise, String receipt) {
        var order = http.post().uri("/v1/orders")
                .body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt))
                .retrieve().body(JsonNode.class);
        return order.required("id").asText();
    }

    @Override
    public void refund(String gatewayPaymentId, long amountPaise) {
        http.post().uri("/v1/payments/{id}/refund", gatewayPaymentId)
                .body(Map.of("amount", amountPaise)).retrieve().toBodilessEntity();
    }

    @Override
    public Optional<Capture> readWebhook(String body, String signature) {
        var expected = hmac(body).getBytes(StandardCharsets.US_ASCII);
        if (signature == null || !MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.US_ASCII))) {
            throw new BusinessRuleException("Webhook signature does not match.");
        }
        try {
            var event = json.readTree(body);
            if (!event.path("event").asText().equals("payment.captured")) return Optional.empty();
            var payment = event.at("/payload/payment/entity");
            return Optional.of(new Capture(payment.path("order_id").asText(), payment.path("id").asText(),
                    payment.path("amount").asLong()));
        } catch (JsonProcessingException e) {
            throw new BusinessRuleException("Webhook body is not valid JSON.");
        }
    }

    private String hmac(String body) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
