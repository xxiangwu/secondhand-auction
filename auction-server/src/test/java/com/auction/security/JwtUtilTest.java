package com.auction.security;

import com.auction.context.LoginUser;
import com.auction.enumeration.UserRole;
import com.auction.properties.JwtProperties;
import com.auction.utils.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtUtilTest {

    @Test
    void generateAndParseTokenShouldRoundTripUserClaims() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("SecondhandAuctionJwtSecretKey2026MustBeAtLeast32Bytes!");
        properties.setExpireSeconds(3600);

        JwtUtil jwtUtil = new JwtUtil(properties);
        LoginUser original = LoginUser.builder()
                .userId(42L)
                .username("buyer01")
                .role(UserRole.USER)
                .build();

        String token = jwtUtil.generateToken(original);
        LoginUser parsed = jwtUtil.parseToken(token);

        assertEquals(42L, parsed.getUserId());
        assertEquals("buyer01", parsed.getUsername());
        assertEquals(UserRole.USER, parsed.getRole());
    }

    @Test
    void parseTamperedTokenShouldFail() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("SecondhandAuctionJwtSecretKey2026MustBeAtLeast32Bytes!");
        properties.setExpireSeconds(3600);

        JwtUtil jwtUtil = new JwtUtil(properties);
        String token = jwtUtil.generateToken(new LoginUser(1L, "admin", UserRole.ADMIN));
        String tampered = token.substring(0, token.length() - 3) + "xyz";

        assertThrows(Exception.class, () -> jwtUtil.parseToken(tampered));
    }

    @Test
    void bcryptEncoderShouldVerifySeedPassword() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String seedHash = "$2a$10$/DvXtIC6GVjSQgPLhhWex.xjZjlXOiEiyXdRb8K2kcERRPSUHMLAy";
        assertTrue(encoder.matches("123456", seedHash));
    }
}
