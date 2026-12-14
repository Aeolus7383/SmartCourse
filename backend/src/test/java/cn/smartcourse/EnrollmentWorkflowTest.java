package cn.smartcourse;

import static org.assertj.core.api.Assertions.*;

import cn.smartcourse.dto.Actions.Apply;
import cn.smartcourse.exception.BusinessError;
import cn.smartcourse.mapper.Records;
import cn.smartcourse.security.Actor;
import cn.smartcourse.service.AcademicQueries;
import cn.smartcourse.service.impl.EnrollmentWorkflow;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SMARTCOURSE_DEMO_TEST", matches = "true")
class EnrollmentWorkflowTest {

    @Autowired
    EnrollmentWorkflow workflow;

    @Autowired
    AcademicQueries queries;

    @Autowired
    Records db;

    private long term, course, other, source, target, overlap, opposite;
    private final Actor an = new Actor(4, "STUDENT"),
        xu = new Actor(5, "STUDENT"),
        he = new Actor(3, "TEACHER");
    private String code;

    @BeforeEach
    void prepare() {
        code = "IT" + UUID.randomUUID().toString().substring(0, 12);
        term = db.insert(
            """
            INSERT INTO term(code,name,week_one_monday,week_count,opens_at,closes_at)
            VALUES(?,?,'2026-09-07',16,NOW()-INTERVAL 1 DAY,NOW()+INTERVAL 1 DAY)
            """,
            code,
            code
        );
        course = course("A");
        other = course("B");
        source = section("S", course, 1, 4, 1, 1);
        target = section("T", course, 2, 1, 3, 1);
        overlap = section("X", other, 2, 6, 1, 1);
        opposite = section("Y", other, 2, 6, 1, 2);
    }

    long course(String suffix) {
        return db.insert(
            "INSERT INTO course(code,name,category_id,kind,credits,description) VALUES(?,?,1,'REQUIRED',3,'test')",
            code + suffix,
            code + suffix
        );
    }

    long section(String name, long courseId, int teacher, int capacity, int day, int week) {
        long s = db.insert(
            "INSERT INTO section(term_id,course_id,teacher_id,code,capacity,status) VALUES(?,?,?,?,?,'OPEN')",
            term,
            courseId,
            teacher,
            name,
            capacity
        );
        long m = db.insert(
            "INSERT INTO meeting(section_id,weekday,first_period,last_period,room) VALUES(?,?,1,2,'test')",
            s,
            day
        );
        db.update("INSERT INTO meeting_week(meeting_id,week_no) VALUES(?,?)", m, week);
        return s;
    }

    @AfterEach
    void cleanOwnFixture() {
        db.update(
            "DELETE n FROM notice n JOIN transfer_request r ON r.id=n.transfer_id JOIN enrollment e ON e.id=r.source_enrollment_id WHERE e.term_id=?",
            term
        );
        db.update(
            "DELETE r FROM transfer_request r JOIN enrollment e ON e.id=r.source_enrollment_id WHERE e.term_id=?",
            term
        );
        db.update("DELETE FROM enrollment WHERE term_id=?", term);
        db.update(
            "DELETE w FROM meeting_week w JOIN meeting m ON m.id=w.meeting_id JOIN section s ON s.id=m.section_id WHERE s.term_id=?",
            term
        );
        db.update("DELETE m FROM meeting m JOIN section s ON s.id=m.section_id WHERE s.term_id=?", term);
        db.update("DELETE FROM section WHERE term_id=?", term);
        db.update("DELETE FROM course WHERE id IN (?,?)", course, other);
        db.update("DELETE FROM term WHERE id=?", term);
    }

    void fails(String expected, org.assertj.core.api.ThrowableAssert.ThrowingCallable operation) {
        assertThatThrownBy(operation).isInstanceOfSatisfying(BusinessError.class, e ->
            assertThat(e.code).isEqualTo(expected)
        );
    }

    long count(long section) {
        return db.number("SELECT COUNT(*) FROM enrollment WHERE section_id=? AND ended_at IS NULL", section);
    }

    long apply() {
        return workflow.apply(an.id(), new Apply(workflow.select(an.id(), source), target, "希望换班"));
    }

    @Test
    void conflictsUseActualWeeksAndHistorySurvivesReentry() {
        long id = workflow.select(an.id(), source);
        fails("DUPLICATE_COURSE", () -> workflow.select(an.id(), target));
        fails("TIME_CONFLICT", () -> workflow.select(an.id(), overlap));
        workflow.select(an.id(), opposite);
        assertThat(queries.timetable(an, term, 1)).hasSize(1);
        assertThat(queries.timetable(an, term, 2)).hasSize(1);
        fails("NOT_FOUND", () -> workflow.drop(xu.id(), id));
        workflow.drop(an.id(), id);
        fails("ENROLLMENT_INACTIVE", () -> workflow.drop(an.id(), id));
        workflow.select(an.id(), source);
        assertThat(queries.enrollments(an, term, "ALL", null, null, 1, 20).total()).isEqualTo(3);
        db.update("UPDATE term SET opens_at=NOW()+INTERVAL 1 HOUR WHERE id=?", term);
        fails("WINDOW_CLOSED", () -> workflow.select(xu.id(), target));
    }

    @Test
    void fullTargetRollsBackThenSingleApprovalMovesAndNotifies() {
        long id = apply();
        long competing = workflow.select(xu.id(), target);
        fails("SECTION_FULL", () -> workflow.resolve(he, id, "APPROVE", ""));
        assertThat(queries.request(an, id).get("status")).isEqualTo("PENDING");
        assertThat(count(source)).isEqualTo(1);
        workflow.drop(xu.id(), competing);
        fails("NOT_FOUND", () -> workflow.resolve(new Actor(2, "TEACHER"), id, "APPROVE", ""));
        workflow.resolve(he, id, "APPROVE", "");
        assertThat(count(source)).isZero();
        assertThat(count(target)).isOne();
        assertThat(queries.credits(an, term).get("total").toString()).isEqualTo("3.0");
        assertThat(
            db.number("SELECT COUNT(*) FROM notice WHERE transfer_id=? AND recipient_id=?", id, an.id())
        ).isOne();
        fails("REQUEST_FINALIZED", () -> workflow.resolve(he, id, "APPROVE", ""));
    }

    @Test
    void conflictArisingAfterApplicationPreventsApproval() {
        long id = apply();
        long newCourse = section("Z", other, 2, 4, 3, 1);
        workflow.select(an.id(), newCourse);
        fails("TIME_CONFLICT", () -> workflow.resolve(he, id, "APPROVE", ""));
        assertThat(count(target)).isZero();
        assertThat(count(source)).isOne();
        assertThat(db.number("SELECT COUNT(*) FROM notice WHERE transfer_id=?", id)).isZero();
    }

    @Test
    void withdrawRejectAndStaleSourceHaveDistinctOutcomes() {
        long selected = workflow.select(an.id(), source);
        Apply input = new Apply(selected, target, "调班");
        long id = workflow.apply(an.id(), input);
        fails("REQUEST_EXISTS", () -> workflow.apply(an.id(), input));
        fails("NOT_FOUND", () -> workflow.resolve(xu, id, "WITHDRAW", null));
        workflow.resolve(an, id, "WITHDRAW", null);
        assertThat(queries.request(an, id).get("status")).isEqualTo("WITHDRAWN");
        long second = workflow.apply(an.id(), input);
        fails("VALIDATION_ERROR", () -> workflow.resolve(new Actor(1, "ADMIN"), second, "REJECT", ""));
        workflow.resolve(new Actor(1, "ADMIN"), second, "REJECT", "时段不合适");
        assertThat(queries.request(an, second).get("status")).isEqualTo("REJECTED");
        long third = workflow.apply(an.id(), input);
        workflow.drop(an.id(), selected);
        workflow.select(an.id(), source);
        fails("ENROLLMENT_INACTIVE", () -> workflow.resolve(he, third, "APPROVE", ""));
        assertThat(count(source)).isOne();
    }

    List<String> race(Supplier<Long> one, Supplier<Long> two) throws Exception {
        var start = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var futures = new ArrayList<Future<String>>();
            for (var work : List.of(one, two))
                futures.add(
                    pool.submit(() -> {
                        start.await(10, TimeUnit.SECONDS);
                        try {
                            work.get();
                            return "OK";
                        } catch (BusinessError ex) {
                            return ex.code;
                        }
                    })
                );
            return List.of(
                futures.get(0).get(20, TimeUnit.SECONDS),
                futures.get(1).get(20, TimeUnit.SECONDS)
            );
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentStudentsCannotOverbookLastSeat() throws Exception {
        assertThat(
            race(() -> workflow.select(an.id(), target), () -> workflow.select(xu.id(), target))
        ).containsExactlyInAnyOrder("OK", "SECTION_FULL");
        assertThat(count(target)).isOne();
    }

    @Test
    void concurrentSelectionsForSameStudentCannotOverlap() throws Exception {
        assertThat(
            race(() -> workflow.select(an.id(), source), () -> workflow.select(an.id(), overlap))
        ).containsExactlyInAnyOrder("OK", "TIME_CONFLICT");
    }

    @Test
    void withdrawalAndApprovalOnlyFinalizeOnce() throws Exception {
        long id = apply();
        assertThat(
            race(
                () -> {
                    workflow.resolve(an, id, "WITHDRAW", null);
                    return id;
                },
                () -> {
                    workflow.resolve(he, id, "APPROVE", null);
                    return id;
                }
            )
        ).containsExactlyInAnyOrder("OK", "REQUEST_FINALIZED");
        assertThat(count(source) + count(target)).isOne();
        assertThat(db.number("SELECT COUNT(*) FROM notice WHERE transfer_id=?", id)).isOne();
    }
}
