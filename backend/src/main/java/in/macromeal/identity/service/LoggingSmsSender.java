package in.macromeal.identity.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Development stand-in. Never active in prod: the app will not start without a real sender. */
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "macromeal.sms.provider", havingValue = "log")
class LoggingSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSmsSender.class);

    @Override
    public void sendOtp(String phone, String code) {
        log.info("[DEV SMS] OTP for {} is {}", phone, code);
    }
}
