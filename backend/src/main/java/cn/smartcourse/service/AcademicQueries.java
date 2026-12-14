package cn.smartcourse.service;

import cn.smartcourse.exception.BusinessError;
import cn.smartcourse.mapper.Records;
import cn.smartcourse.mapper.Records.Page;
import cn.smartcourse.security.Actor;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AcademicQueries {

    private final Records db;

    public AcademicQueries(Records db) {
        this.db = db;
    }

    static final String SECTIONS = """
    SELECT s.id,s.code,s.status,s.term_id,s.course_id,c.name AS course_name,c.description,
           c.category_id,cat.name AS category_name,c.kind,c.credits,s.teacher_id,a.display_name AS teacher_name,
           s.capacity,(SELECT COUNT(*) FROM enrollment e WHERE e.section_id=s.id AND e.ended_at IS NULL) AS selected_count
    FROM section s JOIN course c ON c.id=s.course_id JOIN category cat ON cat.id=c.category_id
    JOIN teacher t ON t.id=s.teacher_id JOIN account a ON t.account_id=a.id
    """;
    private static final String ENROLLMENTS = """
    SELECT e.id,e.section_id,e.student_id,st.student_no,a.display_name AS student_name,
           e.entry_kind,e.created_at,e.ended_at,e.exit_kind FROM enrollment e
    JOIN student st ON st.id=e.student_id JOIN account a ON a.id=st.account_id WHERE 1=1
    """;
    private static final String REQUESTS = """
    SELECT r.id,r.reason,r.status,r.created_at,r.handled_at,r.opinion,r.new_enrollment_id,r.source_enrollment_id,
           e.section_id AS source_section_id,r.target_section_id,a.display_name AS student_name,h.display_name AS handler_name
    FROM transfer_request r JOIN enrollment e ON e.id=r.source_enrollment_id
    JOIN student st ON st.id=e.student_id JOIN account a ON a.id=st.account_id
    JOIN section target ON target.id=r.target_section_id JOIN teacher t ON t.id=target.teacher_id
    LEFT JOIN account h ON h.id=r.handled_by WHERE 1=1
    """;

    private void schedules(List<Map<String, Object>> sections) {
        if (sections.isEmpty()) return;
        var ids = sections
            .stream()
            .map(s -> s.get("id"))
            .toArray();
        String marks = String.join(",", Collections.nCopies(ids.length, "?"));
        var meetings = db.rows(
            """
            SELECT m.id,m.section_id,m.room,m.weekday,m.first_period,m.last_period,
                   GROUP_CONCAT(w.week_no ORDER BY w.week_no) AS weeks
            FROM meeting m JOIN meeting_week w ON w.meeting_id=m.id WHERE m.section_id IN (
            """ +
                marks +
                ") GROUP BY m.id ORDER BY m.weekday,m.first_period,m.id",
            ids
        );
        var byClass = new HashMap<Object, List<Map<String, Object>>>();
        for (var m : meetings) {
            m.put(
                "weeks",
                Arrays.stream(m.get("weeks").toString().split(",")).map(Integer::valueOf).toList()
            );
            byClass.computeIfAbsent(m.get("sectionId"), k -> new ArrayList<>()).add(m);
        }
        for (var s : sections) {
            int capacity = ((Number) s.get("capacity")).intValue(),
                count = ((Number) s.get("selectedCount")).intValue();
            s.put("remaining", capacity - count);
            s.put("utilization", (double) count / capacity);
            s.put("meetings", byClass.getOrDefault(s.get("id"), List.of()));
        }
    }

    private void attachSections(List<Map<String, Object>> rows, Map<String, String> columns) {
        var ids = new LinkedHashSet<>();
        for (var row : rows) for (var key : columns.keySet()) ids.add(row.get(key));
        if (ids.isEmpty()) return;
        var list = db.rows(
            SECTIONS + " WHERE s.id IN (" + String.join(",", Collections.nCopies(ids.size(), "?")) + ")",
            ids.toArray()
        );
        schedules(list);
        var index = new HashMap<Object, Object>();
        list.forEach(s -> index.put(s.get("id"), s));
        for (var row : rows) columns.forEach((key, name) -> row.put(name, index.get(row.get(key))));
    }

    public Map<String, Object> section(Actor actor, long id) {
        String query = SECTIONS + " WHERE s.id=?";
        var s = actor.teacher()
            ? db.one(query + " AND t.account_id=?", id, actor.id())
            : db.one(query + (actor.student() ? " AND s.status='OPEN'" : ""), id);
        schedules(List.of(s));
        return s;
    }

    public Page teaching(Actor actor, long term, int page, int size) {
        var p = db.page(
            SECTIONS + " WHERE s.term_id=? AND t.account_id=?",
            "s.code,s.id",
            page,
            size,
            term,
            actor.id()
        );
        schedules(p.items());
        return p;
    }

    public Page roster(Actor actor, long id, String keyword, int page, int size) {
        section(actor, id);
        return db.page(
            """
            SELECT st.student_no,a.display_name,cl.name AS class_name,e.created_at AS selected_at
            FROM enrollment e JOIN student st ON e.student_id=st.id JOIN academic_class cl ON cl.id=st.class_id
            JOIN account a ON a.id=st.account_id WHERE e.section_id=? AND e.ended_at IS NULL
            AND (LOCATE(?,a.display_name)>0 OR LOCATE(?,st.student_no)>0)
            """,
            "st.student_no",
            page,
            size,
            id,
            keyword,
            keyword
        );
    }

    public Page enrollments(
        Actor actor,
        long term,
        String scope,
        Long student,
        Long section,
        int page,
        int size
    ) {
        if (!Set.of("ACTIVE", "ALL").contains(scope)) throw BusinessError.invalid("无效的选课范围");
        String query = ENROLLMENTS + " AND e.term_id=?";
        List<Object> args = new ArrayList<>(List.of(term));
        if (actor.student()) {
            query += " AND st.account_id=?";
            args.add(actor.id());
        }
        if (student != null) {
            query += " AND st.id=?";
            args.add(student);
        }
        if (section != null) {
            query += " AND e.section_id=?";
            args.add(section);
        }
        if (scope.equals("ACTIVE")) query += " AND e.ended_at IS NULL";
        var p = db.page(query, "e.created_at DESC,e.id DESC", page, size, args.toArray());
        attachSections(p.items(), Map.of("sectionId", "section"));
        return p;
    }

    public Map<String, Object> enrollment(Actor actor, long id) {
        var row = db.one(ENROLLMENTS + " AND st.account_id=? AND e.id=?", actor.id(), id);
        attachSections(List.of(row), Map.of("sectionId", "section"));
        return row;
    }

    private String requestScope(Actor actor, List<Object> args) {
        if (actor.student() || actor.teacher()) {
            args.add(actor.id());
            return actor.student() ? " AND st.account_id=?" : " AND t.account_id=?";
        }
        return "";
    }

    public Page requests(
        Actor actor,
        long term,
        String status,
        Long student,
        Long target,
        int page,
        int size
    ) {
        List<Object> args = new ArrayList<>(List.of(term));
        String query = REQUESTS + " AND e.term_id=?" + requestScope(actor, args);
        if (status != null && !status.isBlank()) {
            query += " AND r.status=?";
            args.add(status);
        }
        if (student != null) {
            query += " AND e.student_id=?";
            args.add(student);
        }
        if (target != null) {
            query += " AND r.target_section_id=?";
            args.add(target);
        }
        var p = db.page(query, "r.created_at DESC,r.id DESC", page, size, args.toArray());
        attachSections(
            p.items(),
            Map.of("sourceSectionId", "sourceSection", "targetSectionId", "targetSection")
        );
        return p;
    }

    public Map<String, Object> request(Actor actor, long id) {
        List<Object> args = new ArrayList<>(List.of(id));
        var query = REQUESTS + " AND r.id=?" + requestScope(actor, args);
        var row = db.one(query, args.toArray());
        attachSections(
            List.of(row),
            Map.of("sourceSectionId", "sourceSection", "targetSectionId", "targetSection")
        );
        return row;
    }

    public Map<String, Object> credits(Actor actor, long term) {
        return db.one(
            """
            SELECT COALESCE(SUM(IF(c.kind='REQUIRED',c.credits,0)),0) AS required,
                   COALESCE(SUM(IF(c.kind='ELECTIVE',c.credits,0)),0) AS elective,COALESCE(SUM(c.credits),0) AS total
            FROM enrollment e JOIN student st ON st.id=e.student_id JOIN course c ON c.id=e.course_id
            WHERE st.account_id=? AND e.term_id=? AND e.ended_at IS NULL
            """,
            actor.id(),
            term
        );
    }

    public List<Map<String, Object>> timetable(Actor actor, long term, int week) {
        String scope = actor.teacher()
            ? "t.account_id=?"
            : """
              EXISTS(SELECT 1 FROM enrollment e JOIN student st ON st.id=e.student_id
                     WHERE e.section_id=s.id AND e.ended_at IS NULL AND st.account_id=?)
              """;
        var rows = db.rows(SECTIONS + " WHERE s.term_id=? AND " + scope, term, actor.id());
        schedules(rows);
        List<Map<String, Object>> result = new ArrayList<>();
        for (var s : rows) {
            @SuppressWarnings("unchecked")
            var meetings = (List<Map<String, Object>>) s.get("meetings");
            for (var m : meetings)
                if (((List<?>) m.get("weeks")).contains(week)) result.add(
                    Map.of(
                        "sectionId",
                        s.get("id"),
                        "courseName",
                        s.get("courseName"),
                        "teacherName",
                        s.get("teacherName"),
                        "meeting",
                        m
                    )
                );
        }
        return result;
    }

    private static final String NOTICE = """
    SELECT n.id,n.audience,n.section_id,n.title,n.body,a.display_name AS author_name,n.published_at
    FROM notice n JOIN account a ON a.id=n.author_id WHERE n.published_at<=NOW(6) AND
    (n.audience='SYSTEM' OR n.recipient_id=? OR EXISTS(SELECT 1 FROM section s JOIN teacher t ON t.id=s.teacher_id
      WHERE s.id=n.section_id AND t.account_id=?) OR EXISTS(SELECT 1 FROM enrollment e JOIN student st ON st.id=e.student_id
      WHERE e.section_id=n.section_id AND e.ended_at IS NULL AND st.account_id=?))
    """;

    public Page notices(Actor actor, String audience, int page, int size) {
        return db.page(
            NOTICE + " AND (?='' OR n.audience=?)",
            "n.published_at DESC,n.id DESC",
            page,
            size,
            actor.id(),
            actor.id(),
            actor.id(),
            audience,
            audience
        );
    }

    public Map<String, Object> notice(Actor actor, long id) {
        return db.one(NOTICE + " AND n.id=?", actor.id(), actor.id(), actor.id(), id);
    }

    @Transactional
    public Map<String, Object> publish(Actor actor, long id, String title, String body) {
        db.one(
            "SELECT s.id FROM section s JOIN teacher t ON t.id=s.teacher_id WHERE s.id=? AND t.account_id=? FOR UPDATE",
            id,
            actor.id()
        );
        long notice = db.insert(
            "INSERT INTO notice(author_id,audience,section_id,title,body,published_at) VALUES(?,'SECTION',?,?,?,NOW(6))",
            actor.id(),
            id,
            title,
            body
        );
        return notice(actor, notice);
    }

    public List<Map<String, Object>> teacherStats(Actor actor, long term) {
        var rows = db.rows(
            SECTIONS + " WHERE t.account_id=? AND s.term_id=? ORDER BY s.code",
            actor.id(),
            term
        );
        schedules(rows);
        rows.forEach(s -> s.put("sectionId", s.get("id")));
        return rows;
    }

    public Map<String, Object> overview(Actor actor, long term) {
        var result = new LinkedHashMap<String, Object>();
        var args = new ArrayList<Object>(List.of(term));
        String scope = requestScope(actor, args);
        result.put(
            "pendingTransferCount",
            db.number(
                "SELECT COUNT(*) FROM (" +
                    REQUESTS +
                    " AND e.term_id=? AND r.status='PENDING'" +
                    scope +
                    ") q",
                args.toArray()
            )
        );
        if (actor.student()) {
            result.put("credits", credits(actor, term));
            result.put(
                "selectedCourseCount",
                db.number(
                    "SELECT COUNT(*) FROM enrollment e JOIN student st ON st.id=e.student_id WHERE st.account_id=? AND e.term_id=? AND e.ended_at IS NULL",
                    actor.id(),
                    term
                )
            );
        } else {
            var rows = teacherStats(actor, term);
            result.put("sectionCount", rows.size());
            result.put(
                "selectedCount",
                rows
                    .stream()
                    .mapToLong(s -> ((Number) s.get("selectedCount")).longValue())
                    .sum()
            );
        }
        result.put("latestNotices", notices(actor, "", 1, 4).items());
        return result;
    }
}
