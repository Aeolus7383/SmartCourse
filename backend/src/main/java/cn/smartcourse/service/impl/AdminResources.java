package cn.smartcourse.service.impl;

import cn.smartcourse.exception.BusinessError;
import cn.smartcourse.mapper.Records;
import cn.smartcourse.security.Actor;
import cn.smartcourse.service.AcademicQueries;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AdminResources {

    private record Model(String table, List<String> fields, String search) {
        Model(String table, String fields, String search) {
            this(table, List.of(fields.split(" ")), search);
        }
    }

    private static final Map<String, Model> TYPES = Map.ofEntries(
        Map.entry("colleges", new Model("college", "code name enabled", "name")),
        Map.entry("majors", new Model("major", "code name college_id enabled", "name")),
        Map.entry("classes", new Model("academic_class", "code name major_id enabled", "name")),
        Map.entry("categories", new Model("category", "code name enabled", "name")),
        Map.entry(
            "courses",
            new Model("course", "code name category_id kind credits description enabled", "name")
        ),
        Map.entry(
            "terms",
            new Model("term", "code name week_one_monday week_count opens_at closes_at", "name")
        ),
        Map.entry(
            "sections",
            new Model("section", "code term_id course_id teacher_id capacity status", "code")
        ),
        Map.entry("students", new Model("student", "student_no class_id", "student_no")),
        Map.entry("teachers", new Model("teacher", "teacher_no college_id", "teacher_no")),
        Map.entry("announcements", new Model("notice", "title body", "title"))
    );
    private final Records db;
    private final BCryptPasswordEncoder encoder;
    private final AcademicQueries queries;

    public AdminResources(Records db, BCryptPasswordEncoder encoder, AcademicQueries queries) {
        this.db = db;
        this.encoder = encoder;
        this.queries = queries;
    }

    private Model model(String resource) {
        var m = TYPES.get(resource);
        if (m == null) throw BusinessError.missing();
        return m;
    }

    private boolean profile(Model m) {
        return Set.of("student", "teacher").contains(m.table());
    }

    private String base(Model m) {
        String fields = String.join(
            ", ",
            m
                .fields()
                .stream()
                .map(f -> "v." + f)
                .toList()
        );
        if (profile(m)) return (
            "SELECT v.id," +
            fields +
            ",a.username,a.display_name,a.enabled FROM " +
            m.table() +
            " v JOIN account a ON a.id=v.account_id WHERE 1=1"
        );
        return (
            "SELECT v.id," +
            fields +
            (m.table().equals("notice") ? ",v.published_at,v.published_at IS NOT NULL AS published" : "") +
            " FROM " +
            m.table() +
            " v WHERE " +
            (m.table().equals("notice") ? "v.audience='SYSTEM'" : "1=1")
        );
    }

    public Records.Page list(
        String resource,
        String keyword,
        Long term,
        Long course,
        Long teacher,
        int page,
        int size
    ) {
        var m = model(resource);
        String sql = base(m) + " AND (LOCATE(?,v." + m.search() + ")>0";
        var args = new ArrayList<Object>();
        args.add(keyword);
        if (profile(m)) {
            sql += " OR LOCATE(?,a.display_name)>0 OR LOCATE(?,a.username)>0";
            args.add(keyword);
            args.add(keyword);
        }
        if (m.fields().contains("code")) {
            sql += " OR LOCATE(?,v.code)>0";
            args.add(keyword);
        }
        sql += ")";
        if (m.table().equals("section")) {
            if (term != null) {
                sql += " AND v.term_id=?";
                args.add(term);
            }
            if (course != null) {
                sql += " AND v.course_id=?";
                args.add(course);
            }
            if (teacher != null) {
                sql += " AND v.teacher_id=?";
                args.add(teacher);
            }
        }
        return db.page(sql, "v.id DESC", page, size, args.toArray());
    }

    public List<Map<String, Object>> options(String resource) {
        var m = model(resource);
        if (profile(m)) return db.rows(
            "SELECT v.id, CONCAT(a.display_name,' · ',v." +
                m.search() +
                ") AS name FROM " +
                m.table() +
                " v JOIN account a ON a.id=v.account_id ORDER BY v.id"
        );
        String label = m.table().equals("section") ? "code" : m.search();
        return db.rows(
            "SELECT id," +
                label +
                " AS name FROM " +
                m.table() +
                (m.table().equals("notice") ? " WHERE audience='SYSTEM'" : "") +
                " ORDER BY id"
        );
    }

    public Map<String, Object> detail(String resource, long id) {
        var m = model(resource);
        var row = db.one(base(m) + " AND v.id=?", id);
        if (m.table().equals("section")) row.put(
            "meetings",
            queries.section(Actor.current(), id).get("meetings")
        );
        return row;
    }

    private String key(String column) {
        StringBuilder s = new StringBuilder();
        boolean up = false;
        for (char c : column.toCharArray()) {
            if (c == '_') up = true;
            else {
                s.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        return s.toString();
    }

    private String text(JsonNode data, String key, int max) {
        var n = data.path(key);
        if (!n.isTextual() || n.asText().isBlank() || n.asText().length() > max) throw BusinessError.invalid(
            key + " 长度应为 1–" + max
        );
        return n.asText().trim();
    }

    private long positive(JsonNode data, String key, int max) {
        try {
            long n = Long.parseLong(data.path(key).asText());
            if (n > 0 && n <= max) return n;
        } catch (NumberFormatException ignored) {}
        throw BusinessError.invalid(key + " 应为范围内的正整数");
    }

    private boolean flag(JsonNode data, String key) {
        if (!data.path(key).isBoolean()) throw BusinessError.invalid("缺少布尔字段 " + key);
        return data.get(key).booleanValue();
    }

    private Object value(JsonNode data, String column) {
        String k = key(column);
        if (column.endsWith("_id")) {
            try {
                long id = Long.parseLong(data.path(k).asText());
                if (id > 0) return id;
            } catch (NumberFormatException ignored) {}
            throw BusinessError.invalid("请选择有效的关联记录");
        }
        return switch (column) {
            case "enabled" -> flag(data, k);
            case "capacity" -> positive(data, k, Integer.MAX_VALUE);
            case "week_count" -> positive(data, k, 53);
            case "kind", "status" -> {
                String v = text(data, k, 16);
                var allowed = column.equals("kind")
                    ? Set.of("REQUIRED", "ELECTIVE")
                    : Set.of("OPEN", "CLOSED", "DRAFT");
                if (!allowed.contains(v)) throw BusinessError.invalid("选项无效");
                yield v;
            }
            case "week_one_monday" -> {
                var d = LocalDate.parse(data.path(k).asText());
                if (d.getDayOfWeek() != DayOfWeek.MONDAY) throw BusinessError.invalid(
                    "第一教学周必须从周一开始"
                );
                yield d;
            }
            case "opens_at", "closes_at" -> OffsetDateTime.parse(data.path(k).asText())
                .atZoneSameInstant(ZoneId.of("Asia/Shanghai"))
                .toLocalDateTime();
            case "credits" -> {
                BigDecimal n = new BigDecimal(data.path(k).asText()).stripTrailingZeros();
                if (
                    n.signum() <= 0 || n.compareTo(new BigDecimal("999.9")) > 0 || n.scale() > 1
                ) throw BusinessError.invalid("学分须为正数，最多一位小数");
                yield n;
            }
            case "description" -> text(data, k, 1500);
            case "body" -> text(data, k, 8000);
            case "title" -> text(data, k, 120);
            case "name" -> text(data, k, 100);
            default -> text(data, k, 32);
        };
    }

    private long saveRow(String table, Map<String, Object> values, Long id) {
        var args = new ArrayList<>(values.values());
        if (id == null) return db.insert(
            "INSERT INTO " +
                table +
                " (" +
                String.join(",", values.keySet()) +
                ") VALUES (" +
                String.join(",", Collections.nCopies(values.size(), "?")) +
                ")",
            args.toArray()
        );
        args.add(id);
        db.update(
            "UPDATE " +
                table +
                " SET " +
                String.join(
                    ",",
                    values
                        .keySet()
                        .stream()
                        .map(k -> k + "=?")
                        .toList()
                ) +
                " WHERE id=?",
            args.toArray()
        );
        return id;
    }

    private record Slot(int weekday, int first, int last, String room, List<Integer> weeks) {}

    private List<Slot> slots(JsonNode input, int maxWeek, boolean open) {
        if (!input.isArray() || input.size() > 64 || (open && input.isEmpty())) throw BusinessError.invalid(
            "开班前请设置有效上课时段"
        );
        var list = new ArrayList<Slot>();
        for (var n : input) {
            int day = (int) positive(n, "weekday", 7),
                first = (int) positive(n, "firstPeriod", 255),
                last = (int) positive(n, "lastPeriod", 255);
            if (
                last < first || !n.path("weeks").isArray() || n.path("weeks").isEmpty()
            ) throw BusinessError.invalid("检查节次和教学周");
            var weeks = new TreeSet<Integer>();
            for (var w : n.path("weeks")) {
                if (
                    !w.isIntegralNumber() || w.asInt() < 1 || w.asInt() > maxWeek
                ) throw BusinessError.invalid("教学周超出学期范围");
                weeks.add(w.asInt());
            }
            for (var prior : list)
                if (
                    prior.weekday() == day &&
                    prior.first() <= last &&
                    first <= prior.last() &&
                    !Collections.disjoint(prior.weeks(), weeks)
                ) throw BusinessError.invalid("本教学班的时段相互重叠");
            list.add(new Slot(day, first, last, text(n, "room", 80), List.copyOf(weeks)));
        }
        return list;
    }

    private void storeSlots(long section, List<Slot> list) {
        db.update(
            "DELETE w FROM meeting_week w JOIN meeting m ON m.id=w.meeting_id WHERE m.section_id=?",
            section
        );
        db.update("DELETE FROM meeting WHERE section_id=?", section);
        for (var slot : list) {
            long m = db.insert(
                "INSERT INTO meeting(section_id,weekday,first_period,last_period,room) VALUES(?,?,?,?,?)",
                section,
                slot.weekday(),
                slot.first(),
                slot.last(),
                slot.room()
            );
            for (int week : slot.weeks())
                db.update("INSERT INTO meeting_week(meeting_id,week_no) VALUES(?,?)", m, week);
        }
    }

    public Map<String, Object> save(String resource, Long id, JsonNode data, long actor) {
        var m = model(resource);
        if (!data.isObject()) throw BusinessError.invalid("请提交表单对象");
        var old = id == null ? Map.<String, Object>of() : db.one(base(m) + " AND v.id=? FOR UPDATE", id);
        var values = new LinkedHashMap<String, Object>();
        try {
            for (var col : m.fields()) values.put(col, value(data, col));
        } catch (DateTimeParseException | NumberFormatException ex) {
            throw BusinessError.invalid("日期、时间或数字格式无效");
        }
        List<Slot> meetings = null;
        if (m.table().equals("section")) {
            var term = db.one("SELECT week_count FROM term WHERE id=? FOR SHARE", values.get("term_id"));
            meetings = slots(
                data.path("meetings"),
                ((Number) term.get("weekCount")).intValue(),
                "OPEN".equals(values.get("status"))
            );
            if (id != null) {
                if (
                    db.number("SELECT COUNT(*) FROM enrollment WHERE section_id=? AND ended_at IS NULL", id) >
                    ((Number) values.get("capacity")).longValue()
                ) throw BusinessError.conflict("RESOURCE_IN_USE", "容量不能低于已选人数");
                if (db.number("SELECT COUNT(*) FROM enrollment WHERE section_id=?", id) > 0) {
                    var stored = queries.section(Actor.current(), id);
                    var existing = slots(
                        new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(stored.get("meetings")),
                        53,
                        false
                    );
                    if (
                        !old.get("courseId").equals(values.get("course_id").toString()) ||
                        !old.get("termId").equals(values.get("term_id").toString()) ||
                        !new HashSet<>(existing).equals(new HashSet<>(meetings))
                    ) throw BusinessError.conflict(
                        "RESOURCE_IN_USE",
                        "有选课历史的教学班须保留原课程、学期和排课"
                    );
                    meetings = null;
                }
            }
        }
        if (m.table().equals("term")) {
            if (
                !((LocalDateTime) values.get("opens_at")).isBefore((LocalDateTime) values.get("closes_at"))
            ) throw BusinessError.invalid("选课结束时间须晚于开始时间");
            if (
                id != null &&
                db.number(
                    "SELECT COUNT(*) FROM meeting_week w JOIN meeting m ON m.id=w.meeting_id JOIN section s ON s.id=m.section_id WHERE s.term_id=? AND w.week_no>?",
                    id,
                    values.get("week_count")
                ) > 0
            ) throw BusinessError.conflict("RESOURCE_IN_USE", "已有排课超出新的学期周数");
        }
        if (
            id != null &&
            m.table().equals("course") &&
            (!values.get("kind").equals(old.get("kind")) ||
                ((BigDecimal) values.get("credits")).compareTo((BigDecimal) old.get("credits")) != 0) &&
            db.number("SELECT COUNT(*) FROM enrollment WHERE course_id=?", id) > 0
        ) throw BusinessError.conflict("RESOURCE_IN_USE", "有选课历史的课程须保留原学分及类型");
        if (profile(m)) {
            var account = new LinkedHashMap<String, Object>();
            account.put("username", text(data, "username", 64));
            account.put("display_name", text(data, "displayName", 80));
            account.put("enabled", flag(data, "enabled"));
            Long accountId =
                id == null ? null : db.number("SELECT account_id FROM " + m.table() + " WHERE id=?", id);
            if (accountId == null) account.put("role", m.table().equals("student") ? "STUDENT" : "TEACHER");
            if (accountId == null || !data.path("password").asText("").isBlank()) {
                String pw = data.path("password").asText("");
                if (
                    pw.length() < 8 || pw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                ) throw BusinessError.invalid("密码至少 8 位且不超过 72 字节");
                account.put("password_hash", encoder.encode(pw));
            }
            if (
                accountId != null &&
                (account.containsKey("password_hash") || !Boolean.TRUE.equals(account.get("enabled")))
            ) db.update("UPDATE account SET token_version=token_version+1 WHERE id=?", accountId);
            values.put("account_id", saveRow("account", account, accountId));
        }
        if (m.table().equals("notice")) {
            values.put("author_id", actor);
            values.put("audience", "SYSTEM");
            boolean publish = flag(data, "published");
            if (!publish || old.get("publishedAt") == null) values.put(
                "published_at",
                publish ? LocalDateTime.now(ZoneId.of("Asia/Shanghai")) : null
            );
        }
        long saved = saveRow(m.table(), values, id);
        if (meetings != null) storeSlots(saved, meetings);
        return detail(resource, saved);
    }

    public void delete(String resource, long id) {
        var m = model(resource);
        db.one(base(m) + " AND v.id=? FOR UPDATE", id);
        Long account = profile(m)
            ? db.number("SELECT account_id FROM " + m.table() + " WHERE id=?", id)
            : null;
        if (m.table().equals("section")) storeSlots(id, List.of());
        db.update("DELETE FROM " + m.table() + " WHERE id=?", id);
        if (account != null) db.update("DELETE FROM account WHERE id=?", account);
    }
}
