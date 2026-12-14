package cn.smartcourse.service;

import cn.smartcourse.mapper.CatalogMapper;
import cn.smartcourse.mapper.CatalogMapper.Slot;
import cn.smartcourse.vo.CatalogView.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final CatalogMapper mapper;

    public CatalogService(CatalogMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public Page list(long termId, String keyword, Long categoryId, Long courseId, int page, int size) {
        long total = mapper.count(termId, keyword, categoryId, courseId);
        var rows = mapper.sections(termId, keyword, categoryId, courseId, size, (long) (page - 1) * size);
        if (rows.isEmpty()) return new Page(List.of(), total, page, size);

        // Fetch all weeks for this page together, retaining one row per teaching section in the UI.
        Map<String, Map<String, Meeting>> bySection = new HashMap<>();
        for (Slot slot : mapper.slots(rows.stream().map(CatalogMapper.SectionRow::id).toList())) {
            var meetings = bySection.computeIfAbsent(slot.sectionId(), ignored -> new LinkedHashMap<>());
            var meeting = meetings.computeIfAbsent(slot.id(), ignored ->
                new Meeting(
                    slot.id(),
                    slot.weekday(),
                    slot.firstPeriod(),
                    slot.lastPeriod(),
                    slot.room(),
                    new ArrayList<>()
                )
            );
            meeting.weeks().add(slot.weekNo());
        }
        var items = rows
            .stream()
            .map(row ->
                new Section(
                    row,
                    row.capacity() - row.selectedCount(),
                    (double) row.selectedCount() / row.capacity(),
                    List.copyOf(bySection.getOrDefault(row.id(), Map.of()).values())
                )
            )
            .toList();
        return new Page(items, total, page, size);
    }
}
