package cn.edu.archive.auth;

import cn.edu.archive.auth.security.JwtService;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigurationTest {
    @Test void shortSigningKeyFailsBeforeStartup() {
        assertThatThrownBy(() -> new JwtService("short", Duration.ofMinutes(30)))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("32 bytes");
    }
}
