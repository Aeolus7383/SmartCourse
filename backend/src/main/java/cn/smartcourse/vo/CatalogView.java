package cn.smartcourse.vo;

import cn.smartcourse.mapper.CatalogMapper.SectionRow;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;

public class CatalogView {

    public record Meeting(
        String id,
        int weekday,
        int firstPeriod,
        int lastPeriod,
        String room,
        List<Integer> weeks
    ) {}

    public record Section(
        @JsonUnwrapped SectionRow attributes,
        int remaining,
        double utilization,
        List<Meeting> meetings
    ) {}

    public record Page(List<Section> items, long total, int page, int size) {}
}
