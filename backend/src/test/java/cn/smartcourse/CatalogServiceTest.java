package cn.smartcourse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import cn.smartcourse.mapper.CatalogMapper;
import cn.smartcourse.service.CatalogService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogServiceTest {

    private final CatalogMapper mapper = mock(CatalogMapper.class);
    private final CatalogService catalog = new CatalogService(mapper);

    @Test
    void manyWeeksOfOneMeetingDoNotMultiplySeatsOrClasses() {
        var row = new CatalogMapper.SectionRow(
            "7",
            "LAB-A",
            "OPEN",
            "1",
            "2",
            "实验课",
            "3",
            "工科",
            "REQUIRED",
            BigDecimal.ONE,
            "4",
            "李老师",
            8,
            2
        );
        when(mapper.count(1, "", null, null)).thenReturn(1L);
        when(mapper.sections(1, "", null, null, 20, 0)).thenReturn(List.of(row));
        when(mapper.slots(List.of("7"))).thenReturn(
            List.of(
                new CatalogMapper.Slot("7", "9", 1, 2, 3, "A101", 1),
                new CatalogMapper.Slot("7", "9", 1, 2, 3, "A101", 3)
            )
        );
        var page = catalog.list(1, "", null, null, 1, 20);
        assertThat(page.items())
            .singleElement()
            .satisfies(section -> {
                assertThat(section.remaining()).isEqualTo(6);
                assertThat(section.utilization()).isEqualTo(0.25);
                assertThat(section.meetings())
                    .singleElement()
                    .satisfies(meeting -> assertThat(meeting.weeks()).containsExactly(1, 3));
            });
    }

    @Test
    void outOfRangePageKeepsCountAndSkipsEmptyInClause() {
        when(mapper.count(1, null, null, null)).thenReturn(5L);
        var page = catalog.list(1, null, null, null, 3, 20);
        assertThat(page.total()).isEqualTo(5);
        assertThat(page.items()).isEmpty();
        verify(mapper).sections(1, null, null, null, 20, 40);
        verify(mapper, never()).slots(anyList());
    }
}
