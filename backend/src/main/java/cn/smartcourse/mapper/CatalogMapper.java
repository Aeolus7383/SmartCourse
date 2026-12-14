package cn.smartcourse.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Select;

public interface CatalogMapper {
    record TermRow(
        String id,
        String code,
        String name,
        LocalDate weekOneMonday,
        int weekCount,
        LocalDateTime opensAt,
        LocalDateTime closesAt
    ) {}

    record Category(String id, String code, String name) {}

    record SectionRow(
        String id,
        String code,
        String status,
        String termId,
        String courseId,
        String courseName,
        String categoryId,
        String categoryName,
        String kind,
        BigDecimal credits,
        String teacherId,
        String teacherName,
        int capacity,
        int selectedCount
    ) {}

    record Slot(
        String sectionId,
        String id,
        int weekday,
        int firstPeriod,
        int lastPeriod,
        String room,
        int weekNo
    ) {}

    @Select(
        "SELECT id, code, name, week_one_monday, week_count, opens_at, closes_at FROM term ORDER BY week_one_monday DESC, id DESC"
    )
    List<TermRow> terms();

    @Select("SELECT id, code, name FROM category WHERE enabled ORDER BY code")
    List<Category> categories();

    String FILTER = """
    FROM section s JOIN course c ON c.id=s.course_id
    JOIN category cat ON cat.id=c.category_id
    JOIN teacher t ON t.id=s.teacher_id JOIN account a ON a.id=t.account_id
    WHERE s.status='OPEN' AND s.term_id=#{termId}
    <if test="keyword != null and keyword != ''"> AND LOCATE(#{keyword}, c.name)>0 </if>
    <if test="categoryId != null"> AND c.category_id=#{categoryId} </if>
    <if test="courseId != null"> AND c.id=#{courseId} </if>
    """;

    @Select("<script>SELECT COUNT(*) " + FILTER + "</script>")
    long count(long termId, String keyword, Long categoryId, Long courseId);

    @Select(
        "<script>" +
            """
            SELECT s.id,s.code,s.status,s.term_id,s.course_id,c.name AS course_name,c.category_id,
                   cat.name AS category_name,c.kind,c.credits,s.teacher_id,a.display_name AS teacher_name,
                   s.capacity,(SELECT COUNT(*) FROM enrollment e WHERE e.section_id=s.id
                               AND e.ended_at IS NULL) AS selected_count
            """ +
            FILTER +
            " ORDER BY s.code,s.id LIMIT #{size} OFFSET #{offset}</script>"
    )
    List<SectionRow> sections(
        long termId,
        String keyword,
        Long categoryId,
        Long courseId,
        int size,
        long offset
    );

    @Select(
        """
        <script>SELECT m.section_id,m.id,m.weekday,m.first_period,m.last_period,m.room,w.week_no
        FROM meeting m JOIN meeting_week w ON w.meeting_id=m.id WHERE m.section_id IN
        <foreach collection="ids" item="id" open="(" close=")" separator=",">#{id}</foreach>
        ORDER BY m.weekday,m.first_period,m.id,w.week_no</script>
        """
    )
    List<Slot> slots(List<String> ids);
}
