package cn.smartcourse.controller;

import cn.smartcourse.common.ApiResponse;
import cn.smartcourse.dto.Actions.*;
import cn.smartcourse.security.Actor;
import cn.smartcourse.service.AcademicQueries;
import cn.smartcourse.service.impl.EnrollmentWorkflow;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AcademicController {

    private final AcademicQueries q;
    private final EnrollmentWorkflow workflow;

    public AcademicController(AcademicQueries q, EnrollmentWorkflow workflow) {
        this.q = q;
        this.workflow = workflow;
    }

    private Actor actor() {
        return Actor.current();
    }

    @GetMapping("/{area:student|teacher}/overview")
    public ApiResponse<?> overview(@RequestParam @Positive long termId) {
        return ApiResponse.ok(q.overview(actor(), termId));
    }

    @GetMapping("/{area:student|teacher}/timetable")
    public ApiResponse<?> timetable(@RequestParam @Positive long termId, @RequestParam @Positive int week) {
        return ApiResponse.ok(q.timetable(actor(), termId, week));
    }

    @GetMapping("/student/credits")
    public ApiResponse<?> credits(@RequestParam @Positive long termId) {
        return ApiResponse.ok(q.credits(actor(), termId));
    }

    @GetMapping("/{area:student|teacher}/sections/{id}")
    public ApiResponse<?> section(@PathVariable long id) {
        return ApiResponse.ok(q.section(actor(), id));
    }

    @GetMapping("/teacher/sections")
    public ApiResponse<?> sections(
        @RequestParam @Positive long termId,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(q.teaching(actor(), termId, page, size));
    }

    @GetMapping("/teacher/statistics")
    public ApiResponse<?> statistics(@RequestParam @Positive long termId) {
        return ApiResponse.ok(q.teacherStats(actor(), termId));
    }

    @GetMapping("/teacher/sections/{id}/students")
    public ApiResponse<?> roster(
        @PathVariable long id,
        @RequestParam(defaultValue = "") String keyword,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(q.roster(actor(), id, keyword, page, size));
    }

    @PostMapping("/teacher/sections/{id}/notices")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<?> publish(@PathVariable long id, @Valid @RequestBody Publish input) {
        return ApiResponse.ok(q.publish(actor(), id, input.title(), input.body()));
    }

    @GetMapping("/{area:student|admin}/enrollments")
    public ApiResponse<?> history(
        @RequestParam @Positive long termId,
        @RequestParam(defaultValue = "ALL") String scope,
        @RequestParam(required = false) Long studentId,
        @RequestParam(required = false) Long sectionId,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(q.enrollments(actor(), termId, scope, studentId, sectionId, page, size));
    }

    @PostMapping("/student/enrollments")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<?> select(@Valid @RequestBody Select input) {
        return ApiResponse.ok(q.enrollment(actor(), workflow.select(actor().id(), input.sectionId())));
    }

    @DeleteMapping("/student/enrollments/{id}")
    public ApiResponse<?> drop(@PathVariable long id) {
        workflow.drop(actor().id(), id);
        return ApiResponse.ok(q.enrollment(actor(), id));
    }

    @PostMapping("/student/transfers")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ApiResponse<?> apply(@Valid @RequestBody Apply input) {
        return ApiResponse.ok(q.request(actor(), workflow.apply(actor().id(), input)));
    }

    @GetMapping("/{area:student|teacher|admin}/transfers")
    public ApiResponse<?> requests(
        @RequestParam @Positive long termId,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) Long studentId,
        @RequestParam(required = false) Long targetSectionId,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(q.requests(actor(), termId, status, studentId, targetSectionId, page, size));
    }

    @GetMapping("/{area:student|teacher|admin}/transfers/{id}")
    public ApiResponse<?> request(@PathVariable long id) {
        return ApiResponse.ok(q.request(actor(), id));
    }

    @PostMapping("/student/transfers/{id}/withdraw")
    public ApiResponse<?> withdraw(@PathVariable long id) {
        workflow.resolve(actor(), id, "WITHDRAW", null);
        return ApiResponse.ok(q.request(actor(), id));
    }

    @PostMapping("/{area:teacher|admin}/transfers/{id}/decision")
    public ApiResponse<?> decide(@PathVariable long id, @Valid @RequestBody Decision input) {
        workflow.resolve(actor(), id, input.decision(), input.opinion());
        return ApiResponse.ok(q.request(actor(), id));
    }

    @GetMapping("/notices")
    public ApiResponse<?> notices(
        @RequestParam(defaultValue = "") String audience,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(q.notices(actor(), audience, page, size));
    }

    @GetMapping("/notices/{id}")
    public ApiResponse<?> notice(@PathVariable long id) {
        return ApiResponse.ok(q.notice(actor(), id));
    }
}
