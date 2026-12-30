package in.macromeal.common.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

/** One clock, in the restaurant's timezone, so "today" means the same thing everywhere. */
@Configuration
@EnableScheduling
public class TimeConfig {

    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    @Bean
    Clock clock() {
        return Clock.system(ZONE);
    }
}
