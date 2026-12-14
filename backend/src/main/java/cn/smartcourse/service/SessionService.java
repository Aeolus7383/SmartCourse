package cn.smartcourse.service;

import cn.smartcourse.entity.Account;
import cn.smartcourse.mapper.AccountMapper;
import cn.smartcourse.vo.UserView;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SessionService {

    private final AccountMapper accounts;
    private final BCryptPasswordEncoder passwords;
    private final JwtEncoder encoder;

    public SessionService(AccountMapper accounts, BCryptPasswordEncoder passwords, JwtEncoder encoder) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.encoder = encoder;
    }

    public record Session(String token, Instant expiresAt, UserView user) {}

    public Session login(String username, String password) {
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
        }
        Account account = accounts.byUsername(username);
        if (account == null || !account.enabled() || !passwords.matches(password, account.passwordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
        }
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(7200);
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer("smartcourse")
            .subject(Long.toString(account.id()))
            .issuedAt(now)
            .expiresAt(expiry)
            .claim("role", account.role())
            .claim("version", account.tokenVersion())
            .build();
        String token = encoder
            .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
        return new Session(token, expiry, UserView.from(account));
    }

    public UserView current(Jwt token) {
        Account account = accounts.byId(Long.parseLong(token.getSubject()));
        if (account == null || !account.enabled()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return UserView.from(account);
    }

    public void logout(Jwt token) {
        Number version = token.getClaim("version");
        accounts.revoke(Long.parseLong(token.getSubject()), version.intValue());
    }
}
