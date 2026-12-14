package cn.smartcourse.service.impl;

import cn.smartcourse.dto.Actions.*;
import cn.smartcourse.exception.BusinessError;
import cn.smartcourse.mapper.Records;
import cn.smartcourse.security.Actor;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class EnrollmentWorkflow {

    private final Records db;

    public EnrollmentWorkflow(Records db) {
        this.db = db;
    }

    private long lockStudent(long account) {
        var student = db.one("SELECT id FROM student WHERE account_id=? FOR UPDATE", account);
        return Long.parseLong(student.get("id").toString());
    }

    private Map<String, Object> lockClass(Object id) {
        return db.one("SELECT * FROM section WHERE id=? FOR UPDATE", id);
    }

    private void checkWindow(Object term) {
        var row = db.one(
            "SELECT NOW()>=opens_at AND NOW()<closes_at AS available FROM term WHERE id=? FOR SHARE",
            term
        );
        if (!"1".equals(row.get("available").toString())) throw BusinessError.conflict(
            "WINDOW_CLOSED",
            "当前不在选退课开放时间内"
        );
    }

    private void checkTarget(long student, Map<String, Object> section, long excluded) {
        Object id = section.get("id");
        if (!"OPEN".equals(section.get("status"))) throw BusinessError.conflict(
            "SECTION_CLOSED",
            "教学班已关闭"
        );
        if (
            db.number(
                "SELECT COUNT(*) FROM enrollment WHERE student_id=? AND term_id=? AND course_id=? AND ended_at IS NULL AND id<>?",
                student,
                section.get("termId"),
                section.get("courseId"),
                excluded
            ) > 0
        ) throw BusinessError.conflict("DUPLICATE_COURSE", "本学期已选这门课程，请通过调课申请换班");
        if (
            db.number("SELECT COUNT(*) FROM enrollment WHERE section_id=? AND ended_at IS NULL", id) >=
            ((Number) section.get("capacity")).intValue()
        ) throw BusinessError.conflict("SECTION_FULL", "目标教学班名额已满");
        var conflicts = db.rows(
            """
            SELECT s.id AS section_id,c.name AS course_name,s.code AS section_code,m.weekday,
                   GREATEST(m.first_period,n.first_period) AS first_period,LEAST(m.last_period,n.last_period) AS last_period,
                   GROUP_CONCAT(DISTINCT w.week_no ORDER BY w.week_no) AS weeks
            FROM enrollment e JOIN section s ON s.id=e.section_id JOIN course c ON c.id=s.course_id
            JOIN meeting m ON m.section_id=s.id JOIN meeting_week w ON w.meeting_id=m.id
            JOIN meeting n ON n.section_id=? AND n.weekday=m.weekday
                       AND n.first_period<=m.last_period AND m.first_period<=n.last_period
            JOIN meeting_week v ON v.meeting_id=n.id AND v.week_no=w.week_no
            WHERE e.student_id=? AND e.term_id=? AND e.ended_at IS NULL AND e.id<>?
            GROUP BY s.id,c.name,s.code,m.weekday,m.id,n.id
            """,
            id,
            student,
            section.get("termId"),
            excluded
        );
        if (!conflicts.isEmpty()) {
            for (var conflict : conflicts)
                conflict.put(
                    "weeks",
                    Arrays.stream(conflict.get("weeks").toString().split(",")).map(Integer::valueOf).toList()
                );
            var first = conflicts.get(0);
            throw new BusinessError(
                HttpStatus.CONFLICT,
                "TIME_CONFLICT",
                "与 " +
                    first.get("courseName") +
                    "（" +
                    first.get("sectionCode") +
                    "）冲突：星期" +
                    first.get("weekday") +
                    " 第" +
                    first.get("firstPeriod") +
                    "–" +
                    first.get("lastPeriod") +
                    "节，教学周" +
                    first.get("weeks"),
                Map.of("conflicts", conflicts)
            );
        }
    }

    private long enter(long student, Map<String, Object> section, String kind) {
        return db.insert(
            "INSERT INTO enrollment(student_id,section_id,term_id,course_id,entry_kind) VALUES (?,?,?,?,?)",
            student,
            section.get("id"),
            section.get("termId"),
            section.get("courseId"),
            kind
        );
    }

    public long select(long account, long sectionId) {
        long student = lockStudent(account);
        var section = lockClass(sectionId);
        db.one("SELECT id FROM course WHERE id=? FOR SHARE", section.get("courseId"));
        checkWindow(section.get("termId"));
        checkTarget(student, section, 0);
        return enter(student, section, "SELECT");
    }

    private Map<String, Object> source(long student, long enrollment) {
        var row = db.one("SELECT * FROM enrollment WHERE student_id=? AND id=?", student, enrollment);
        if (row.get("endedAt") != null) throw BusinessError.conflict("ENROLLMENT_INACTIVE", "原选课已结束");
        return row;
    }

    public void drop(long account, long enrollment) {
        long student = lockStudent(account);
        var row = source(student, enrollment);
        lockClass(row.get("sectionId"));
        checkWindow(row.get("termId"));
        db.update("UPDATE enrollment SET ended_at=NOW(6),exit_kind='DROP' WHERE id=?", enrollment);
    }

    public long apply(long account, Apply input) {
        long student = lockStudent(account);
        var row = source(student, input.sourceEnrollmentId());
        var target = lockClass(input.targetSectionId());
        if (
            row.get("sectionId").equals(target.get("id")) ||
            !row.get("courseId").equals(target.get("courseId")) ||
            !row.get("termId").equals(target.get("termId"))
        ) throw BusinessError.conflict("INVALID_TARGET", "请选择同学期、同课程的另一个教学班");
        if (!"OPEN".equals(target.get("status"))) throw BusinessError.conflict(
            "SECTION_CLOSED",
            "目标教学班已关闭"
        );
        if (
            db.number(
                "SELECT COUNT(*) FROM transfer_request WHERE source_enrollment_id=? AND status='PENDING'",
                input.sourceEnrollmentId()
            ) > 0
        ) throw BusinessError.conflict("REQUEST_EXISTS", "该选课已有待审申请");
        return db.insert(
            "INSERT INTO transfer_request(source_enrollment_id,target_section_id,reason) VALUES(?,?,?)",
            input.sourceEnrollmentId(),
            input.targetSectionId(),
            input.reason().trim()
        );
    }

    public void resolve(Actor actor, long id, String action, String opinion) {
        var initial = db.one(
            """
            SELECT st.account_id,e.id AS enrollment_id,e.section_id,r.target_section_id
            FROM transfer_request r JOIN enrollment e ON e.id=r.source_enrollment_id JOIN student st ON st.id=e.student_id
            WHERE r.id=?
            """,
            id
        );
        long owner = Long.parseLong(initial.get("accountId").toString());
        if (actor.student() && owner != actor.id()) throw BusinessError.missing();
        long student = lockStudent(owner);
        long oldClass = Long.parseLong(initial.get("sectionId").toString());
        long newClass = Long.parseLong(initial.get("targetSectionId").toString());
        // Both directions of a swap acquire the same ordered pair of locks.
        lockClass(Math.min(oldClass, newClass));
        lockClass(Math.max(oldClass, newClass));
        var target = db.one("SELECT * FROM section WHERE id=?", newClass);
        if (
            actor.teacher() &&
            db.number(
                "SELECT COUNT(*) FROM teacher WHERE id=? AND account_id=?",
                target.get("teacherId"),
                actor.id()
            ) == 0
        ) throw BusinessError.missing();
        var request = db.one("SELECT status FROM transfer_request WHERE id=? FOR UPDATE", id);
        if (!"PENDING".equals(request.get("status"))) throw BusinessError.conflict(
            "REQUEST_FINALIZED",
            "申请已经处理，请刷新列表"
        );
        long original = Long.parseLong(initial.get("enrollmentId").toString());
        Long replacement = null;
        String status;
        if (actor.student()) {
            status = "WITHDRAWN";
        } else if ("APPROVE".equals(action) || "REJECT".equals(action)) {
            if (
                ("REJECT".equals(action) || actor.role().equals("ADMIN")) &&
                (opinion == null || opinion.isBlank())
            ) throw BusinessError.invalid("请填写处理理由");
            status = "REJECTED";
            if ("APPROVE".equals(action)) {
                var old = source(student, original);
                if (
                    !old.get("courseId").equals(target.get("courseId")) ||
                    !old.get("termId").equals(target.get("termId"))
                ) throw BusinessError.conflict("INVALID_TARGET", "目标班已调整，请重新申请");
                checkTarget(student, target, original);
                db.update("UPDATE enrollment SET ended_at=NOW(6),exit_kind='TRANSFER' WHERE id=?", original);
                replacement = enter(student, target, "TRANSFER");
                status = "APPROVED";
            }
        } else throw BusinessError.invalid("无法识别审核动作");
        db.update(
            "UPDATE transfer_request SET status=?,handled_by=?,handled_at=NOW(6),opinion=?,new_enrollment_id=? WHERE id=?",
            status,
            actor.id(),
            opinion,
            replacement,
            id
        );
        String label = switch (status) {
            case "APPROVED" -> "已通过";
            case "REJECTED" -> "已驳回";
            default -> "已撤回";
        };
        db.insert(
            "INSERT INTO notice(author_id,audience,recipient_id,transfer_id,title,body,published_at) VALUES(?,'PERSONAL',?,?,?,?,NOW(6))",
            actor.id(),
            owner,
            id,
            "调课申请" + label,
            "目标教学班 " + target.get("code") + "，申请" + label + "。" + (opinion == null ? "" : opinion)
        );
    }
}
