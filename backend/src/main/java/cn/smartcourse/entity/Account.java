package cn.smartcourse.entity;

public record Account(
    long id,
    String username,
    String displayName,
    String role,
    boolean enabled,
    String passwordHash,
    int tokenVersion,
    String studentNo,
    String className,
    String majorName,
    String collegeName,
    String teacherNo
) {}
