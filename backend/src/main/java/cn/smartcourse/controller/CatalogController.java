package cn.smartcourse.controller;

import cn.smartcourse.common.ApiResponse;
import cn.smartcourse.mapper.CatalogMapper;
import cn.smartcourse.service.CatalogService;
import cn.smartcourse.vo.CatalogView.Page;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalog;
    private final CatalogMapper mapper;

    public CatalogController(CatalogService catalog, CatalogMapper mapper) {
        this.catalog = catalog;
        this.mapper = mapper;
    }

    public record Term(
        String id,
        String code,
        String name,
        LocalDate weekOneMonday,
        int weekCount,
        OffsetDateTime opensAt,
        OffsetDateTime closesAt
    ) {}

    @GetMapping("/terms")
    public ApiResponse<List<Term>> terms() {
        var zone = ZoneId.of("Asia/Shanghai");
        return ApiResponse.ok(
            mapper
                .terms()
                .stream()
                .map(t ->
                    new Term(
                        t.id(),
                        t.code(),
                        t.name(),
                        t.weekOneMonday(),
                        t.weekCount(),
                        t.opensAt().atZone(zone).toOffsetDateTime(),
                        t.closesAt().atZone(zone).toOffsetDateTime()
                    )
                )
                .toList()
        );
    }

    @GetMapping("/categories")
    public ApiResponse<List<CatalogMapper.Category>> categories() {
        return ApiResponse.ok(mapper.categories());
    }

    @GetMapping("/student/sections")
    public ApiResponse<Page> sections(
        @RequestParam @Positive long termId,
        @RequestParam(required = false) @Size(max = 100) String keyword,
        @RequestParam(required = false) @Positive Long categoryId,
        @RequestParam(required = false) @Positive Long courseId,
        @RequestParam(defaultValue = "1") @Min(1) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return ApiResponse.ok(catalog.list(termId, keyword, categoryId, courseId, page, size));
    }
}
