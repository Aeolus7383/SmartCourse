package cn.smartcourse.service;

import cn.smartcourse.mapper.Records;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StatisticsService {

    private final Records db;

    public StatisticsService(Records db) {
        this.db = db;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard(long term) {
        var result = new LinkedHashMap<String, Object>();
        result.put("studentCount", db.number("SELECT COUNT(*) FROM student"));
        result.put("teacherCount", db.number("SELECT COUNT(*) FROM teacher"));
        result.put(
            "courseCount",
            db.number(
                "SELECT COUNT(DISTINCT course_id) FROM section WHERE term_id=? AND status<>'DRAFT'",
                term
            )
        );
        result.put(
            "popularCourses",
            db.rows(
                """
                SELECT c.id AS course_id,c.name,COUNT(e.id) AS count FROM course c JOIN section s ON s.course_id=c.id
                LEFT JOIN enrollment e ON e.section_id=s.id AND e.ended_at IS NULL
                WHERE s.term_id=? AND s.status<>'DRAFT' GROUP BY c.id ORDER BY count DESC,c.code LIMIT 10
                """,
                term
            )
        );
        result.put(
            "sectionUtilization",
            db.rows(
                """
                SELECT s.id AS section_id,s.code,COUNT(e.id) AS selected_count,s.capacity,COUNT(e.id)/s.capacity AS utilization
                FROM section s LEFT JOIN enrollment e ON e.section_id=s.id AND e.ended_at IS NULL
                WHERE s.term_id=? AND s.status<>'DRAFT' GROUP BY s.id ORDER BY utilization DESC,s.code
                """,
                term
            )
        );
        result.put(
            "selectionTrend",
            db.rows(
                """
                SELECT DATE(e.created_at) AS date,COUNT(DISTINCT student_id) AS count FROM enrollment e
                WHERE term_id=? AND entry_kind='SELECT' GROUP BY DATE(e.created_at) ORDER BY date
                """,
                term
            )
        );
        result.put(
            "courseKinds",
            groups(
                "kind",
                List.of("REQUIRED", "ELECTIVE"),
                db.rows(
                    """
                    SELECT c.kind,COUNT(DISTINCT c.id) AS count FROM course c JOIN section s ON s.course_id=c.id
                    WHERE s.term_id=? AND s.status<>'DRAFT' GROUP BY c.kind
                    """,
                    term
                )
            )
        );
        result.put(
            "transferStates",
            groups(
                "status",
                List.of("PENDING", "APPROVED", "REJECTED", "WITHDRAWN"),
                db.rows(
                    """
                    SELECT r.status,COUNT(*) AS count FROM transfer_request r JOIN enrollment e ON e.id=r.source_enrollment_id
                    WHERE e.term_id=? GROUP BY r.status
                    """,
                    term
                )
            )
        );
        return result;
    }

    private List<Map<String, Object>> groups(
        String key,
        List<String> values,
        List<Map<String, Object>> rows
    ) {
        Map<Object, Object> counts = new HashMap<>();
        rows.forEach(r -> counts.put(r.get(key), r.get("count")));
        return values
            .stream()
            .map(v -> Map.<String, Object>of(key, v, "count", counts.getOrDefault(v, 0)))
            .toList();
    }
}
