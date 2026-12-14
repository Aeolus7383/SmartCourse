package cn.smartcourse.controller;

import cn.smartcourse.common.ApiResponse;
import cn.smartcourse.security.Actor;
import cn.smartcourse.service.StatisticsService;
import cn.smartcourse.service.impl.AdminResources;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final String RESOURCE =
        "/{resource:colleges|majors|classes|students|teachers|categories|courses|terms|sections|announcements}";
    private final AdminResources resources;
    private final StatisticsService statistics;

    public AdminController(AdminResources resources, StatisticsService statistics) {
        this.resources = resources;
        this.statistics = statistics;
    }

    @GetMapping("/statistics")
    public ApiResponse<?> dashboard(@RequestParam long termId) {
        return ApiResponse.ok(statistics.dashboard(termId));
    }

    @GetMapping("/options" + RESOURCE)
    public ApiResponse<?> options(@PathVariable String resource) {
        return ApiResponse.ok(resources.options(resource));
    }

    @GetMapping(RESOURCE)
    public ApiResponse<?> list(
        @PathVariable String resource,
        @RequestParam(defaultValue = "") String keyword,
        @RequestParam(required = false) Long termId,
        @RequestParam(required = false) Long courseId,
        @RequestParam(required = false) Long teacherId,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(resources.list(resource, keyword, termId, courseId, teacherId, page, size));
    }

    @GetMapping(RESOURCE + "/{id}")
    public ApiResponse<?> detail(@PathVariable String resource, @PathVariable long id) {
        return ApiResponse.ok(resources.detail(resource, id));
    }

    @PostMapping(RESOURCE)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<?> create(@PathVariable String resource, @RequestBody JsonNode body) {
        return ApiResponse.ok(resources.save(resource, null, body, Actor.current().id()));
    }

    @PutMapping(RESOURCE + "/{id}")
    public ApiResponse<?> update(
        @PathVariable String resource,
        @PathVariable long id,
        @RequestBody JsonNode body
    ) {
        return ApiResponse.ok(resources.save(resource, id, body, Actor.current().id()));
    }

    @DeleteMapping(RESOURCE + "/{id}")
    public ApiResponse<?> delete(@PathVariable String resource, @PathVariable long id) {
        resources.delete(resource, id);
        return ApiResponse.ok(null);
    }
}
