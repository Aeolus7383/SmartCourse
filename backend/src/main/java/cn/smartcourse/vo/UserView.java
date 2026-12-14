package cn.smartcourse.vo;

import cn.smartcourse.entity.Account;

public record UserView(String id, String username, String displayName, String role, Object profile) {
    public record Student(String studentNo, String className, String majorName, String collegeName) {}

    public record Teacher(String teacherNo, String collegeName) {}

    public static UserView from(Account a) {
        Object profile = switch (a.role()) {
            case "STUDENT" -> new Student(a.studentNo(), a.className(), a.majorName(), a.collegeName());
            case "TEACHER" -> new Teacher(a.teacherNo(), a.collegeName());
            default -> null;
        };
        return new UserView(Long.toString(a.id()), a.username(), a.displayName(), a.role(), profile);
    }
}
