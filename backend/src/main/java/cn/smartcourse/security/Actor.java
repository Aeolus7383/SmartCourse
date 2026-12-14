package cn.smartcourse.security;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

public record Actor(long id, String role) {
    public static Actor current() {
        var jwt = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return new Actor(Long.parseLong(jwt.getSubject()), jwt.getClaimAsString("role"));
    }

    public boolean student() {
        return role.equals("STUDENT");
    }

    public boolean teacher() {
        return role.equals("TEACHER");
    }
}
