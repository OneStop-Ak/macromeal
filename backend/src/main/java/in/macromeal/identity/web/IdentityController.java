package in.macromeal.identity.web;

import in.macromeal.common.security.CurrentUser;
import in.macromeal.identity.api.Role;
import in.macromeal.identity.api.UserDirectory.UserView;
import in.macromeal.identity.service.IdentityService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
class IdentityController {

    private static final String PHONE = "^\\+91[6-9][0-9]{9}$";
    private static final String PHONE_MESSAGE = "must be an Indian mobile number like +919876543210";

    private final IdentityService identity;

    IdentityController(IdentityService identity) {
        this.identity = identity;
    }

    @PostMapping("/auth/otp")
    OtpSent requestOtp(@Valid @RequestBody OtpRequest r) {
        return new OtpSent(identity.requestOtp(r.phone()));
    }

    @PostMapping("/auth/verify")
    IdentityService.Session verify(@Valid @RequestBody OtpVerify r) {
        return identity.verifyOtp(r.challengeId(), r.code());
    }

    @GetMapping("/me")
    UserView me(Authentication auth) {
        return identity.get(CurrentUser.id(auth));
    }

    @PutMapping("/me")
    UserView rename(Authentication auth, @Valid @RequestBody Rename r) {
        return identity.rename(CurrentUser.id(auth), r.name());
    }

    @GetMapping("/admin/team")
    List<UserView> team() {
        return identity.team();
    }

    @PutMapping("/admin/team")
    UserView assignRole(Authentication auth, @Valid @RequestBody AssignRole r) {
        return identity.assignRole(CurrentUser.id(auth), r.phone(), r.name(), r.role());
    }

    record OtpRequest(@NotNull @Pattern(regexp = PHONE, message = PHONE_MESSAGE) String phone) {}
    record OtpSent(UUID challengeId) {}
    record OtpVerify(@NotNull UUID challengeId, @NotNull @Pattern(regexp = "[0-9]{6}") String code) {}
    record Rename(@NotBlank @Size(max = 100) String name) {}
    record AssignRole(@NotNull @Pattern(regexp = PHONE, message = PHONE_MESSAGE) String phone,
                      @NotBlank @Size(max = 100) String name, @NotNull Role role) {}
}
