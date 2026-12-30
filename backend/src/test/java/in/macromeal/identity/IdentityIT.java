package in.macromeal.identity;

import in.macromeal.identity.api.Role;
import in.macromeal.identity.service.SmsSender;
import in.macromeal.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

class IdentityIT extends IntegrationTest {

    @MockitoSpyBean SmsSender sms;

    private String requestCode(String phone, StringBuilder challengeId) {
        challengeId.append(post("/api/auth/otp", null, Map.of("phone", phone)).get("challengeId").asText());
        var code = ArgumentCaptor.forClass(String.class);
        verify(sms, atLeastOnce()).sendOtp(eq(phone), code.capture());
        return code.getValue();
    }

    private int meWithToken(String token) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get("/api/me").header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void otpLoginIssuesAWorkingTokenAndACodeWorksOnce() throws Exception {
        var id = new StringBuilder();
        var code = requestCode(newPhone(), id);
        var body = Map.of("challengeId", id.toString(), "code", code);
        var session = post("/api/auth/verify", null, body);

        assertThat(session.at("/user/role").asText()).isEqualTo("CUSTOMER");
        assertThat(meWithToken(session.get("token").asText())).isEqualTo(200);
        assertThat(meWithToken("not.a.token")).isEqualTo(401);
        call(HttpMethod.POST, "/api/auth/verify", null, body, 422);
    }

    @Test
    void wrongGuessesLockTheChallengeEvenForTheRightCode() {
        var id = new StringBuilder();
        var code = requestCode(newPhone(), id);
        var wrong = code.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) {
            call(HttpMethod.POST, "/api/auth/verify", null, Map.of("challengeId", id.toString(), "code", wrong), 422);
        }
        call(HttpMethod.POST, "/api/auth/verify", null, Map.of("challengeId", id.toString(), "code", code), 422);
    }

    @Test
    void otpRequestsAreRateLimitedPerPhone() {
        var phone = Map.of("phone", newPhone());
        for (int i = 0; i < 3; i++) post("/api/auth/otp", null, phone);
        call(HttpMethod.POST, "/api/auth/otp", null, phone, 422);
        call(HttpMethod.POST, "/api/auth/otp", null, Map.of("phone", "12345"), 400);
    }

    @Test
    void onlyAdminsManageTheTeam() {
        var admin = user(Role.ADMIN);
        var phone = newPhone();
        var body = Map.of("phone", phone, "name", "Chef", "role", "STAFF");
        call(HttpMethod.PUT, "/api/admin/team", null, body, 401);
        call(HttpMethod.PUT, "/api/admin/team", user(Role.STAFF), body, 403);
        assertThat(put("/api/admin/team", admin, body).get("role").asText()).isEqualTo("STAFF");
    }
}
