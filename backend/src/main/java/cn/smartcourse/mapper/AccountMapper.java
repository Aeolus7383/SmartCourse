package cn.smartcourse.mapper;

import cn.smartcourse.entity.Account;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface AccountMapper {
    String PROFILE = """
    SELECT a.id, a.username, a.display_name, a.role, a.enabled, a.password_hash, a.token_version,
           s.student_no, cl.name AS class_name, m.name AS major_name,
           COALESCE(sc.name, tc.name) AS college_name, t.teacher_no
    FROM account a
    LEFT JOIN student s ON s.account_id = a.id
    LEFT JOIN academic_class cl ON cl.id = s.class_id
    LEFT JOIN major m ON m.id = cl.major_id
    LEFT JOIN college sc ON sc.id = m.college_id
    LEFT JOIN teacher t ON t.account_id = a.id
    LEFT JOIN college tc ON tc.id = t.college_id
    """;

    @Select(PROFILE + " WHERE a.username = #{username}")
    Account byUsername(String username);

    @Select(PROFILE + " WHERE a.id = #{id}")
    Account byId(long id);

    @Select(
        "SELECT COUNT(*) FROM account WHERE id=#{id} AND enabled=1 AND token_version=#{version} AND role=#{role}"
    )
    boolean sessionValid(long id, int version, String role);

    @Update("UPDATE account SET token_version=token_version+1 WHERE id=#{id} AND token_version=#{version}")
    int revoke(long id, int version);
}
