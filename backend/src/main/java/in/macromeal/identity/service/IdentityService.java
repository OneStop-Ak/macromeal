package in.macromeal.identity.service;

import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.identity.api.Role;
import in.macromeal.identity.api.UserDirectory;
import in.macromeal.identity.repository.AppUser;
import in.macromeal.identity.repository.AppUserRepository;
import in.macromeal.identity.repository.OtpChallenge;
import in.macromeal.identity.repository.OtpChallengeRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class IdentityService implements UserDirectory {

    private static final String BAD_CODE = "That code is wrong or has expired.";

    private final AppUserRepository users;
    private final OtpChallengeRepository challenges;
    private final SmsSender sms;
    private final JwtEncoder jwt;
    private final IdentityProperties props;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    IdentityService(AppUserRepository users, OtpChallengeRepository challenges, SmsSender sms,
                    JwtEncoder jwt, IdentityProperties props, Clock clock) {
        this.users = users;
        this.challenges = challenges;
        this.sms = sms;
        this.jwt = jwt;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public UUID requestOtp(String phone) {
        var now = clock.instant();
        if (challenges.countByPhoneAndCreatedAtAfter(phone, now.minus(props.otpWindow()))
                >= props.otpMaxPerWindow()) {
            throw new BusinessRuleException("Too many codes requested. Try again in a few minutes.");
        }
        var id = UUID.randomUUID();
        var code = "%06d".formatted(random.nextInt(1_000_000));
        challenges.save(new OtpChallenge(id, phone, hash(id, code), now, now.plus(props.otpTtl())));
        sms.sendOtp(phone, code);
        return id;
    }

    /** A wrong guess throws, but the attempt it used up must still be committed. */
    @Transactional(noRollbackFor = BusinessRuleException.class)
    public Session verifyOtp(UUID challengeId, String code) {
        var now = clock.instant();
        var challenge = challenges.findForUpdate(challengeId)
                .filter(c -> c.isUsable(now, props.otpMaxAttempts()))
                .orElseThrow(() -> new BusinessRuleException(BAD_CODE));
        challenge.recordAttempt();
        if (!MessageDigest.isEqual(hash(challengeId, code).getBytes(StandardCharsets.US_ASCII),
                                   challenge.getCodeHash().getBytes(StandardCharsets.US_ASCII))) {
            throw new BusinessRuleException(BAD_CODE);
        }
        challenge.consume(now);

        var user = users.findByPhone(challenge.getPhone()).orElseGet(() -> {
            var created = new AppUser(challenge.getPhone(), now);
            if (challenge.getPhone().equals(props.bootstrapAdminPhone())) {
                created.setRole(Role.ADMIN);
            }
            return users.save(created);
        });
        var expiresAt = now.plus(props.tokenTtl());
        var claims = JwtClaimsSet.builder().issuer("macromeal").subject(user.getId().toString())
                .issuedAt(now).expiresAt(expiresAt).build();
        var token = jwt.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new Session(token, expiresAt, view(user));
    }

    @Override
    @Transactional(readOnly = true)
    public UserView get(long userId) {
        return view(find(userId));
    }

    @Transactional
    public UserView rename(long userId, String name) {
        var user = find(userId);
        user.setName(name.strip());
        return view(user);
    }

    @Transactional(readOnly = true)
    public List<UserView> team() {
        return users.findByRoleNotOrderById(Role.CUSTOMER).stream().map(IdentityService::view).toList();
    }

    /** Creates the account if that number has never logged in, so staff can be set up ahead of time. */
    @Transactional
    public UserView assignRole(long actingUserId, String phone, String name, Role role) {
        var user = users.findByPhone(phone).orElseGet(() -> users.save(new AppUser(phone, clock.instant())));
        if (user.getId() == actingUserId && role != Role.ADMIN) {
            throw new BusinessRuleException("You cannot remove your own admin role.");
        }
        user.setRole(role);
        user.setName(name.strip());
        return view(user);
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void purgeOldChallenges() {
        challenges.deleteByExpiresAtBefore(clock.instant().minus(Duration.ofDays(1)));
    }

    private AppUser find(long userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("user", userId));
    }

    private static UserView view(AppUser u) {
        return new UserView(u.getId(), u.getPhone(), u.getName(), u.getRole());
    }

    private String hash(UUID id, String code) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(props.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((id + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public record Session(String token, java.time.Instant expiresAt, UserView user) {}
}
