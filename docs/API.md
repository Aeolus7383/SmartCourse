# SmartCourse REST API 契约

本文件记录已实现接口的输入、输出与权限约定。在线文档由 Knife4j 提供。下表路径统一加 `/api`。JSON 字段采用 camelCase，ID 在 JSON 中为十进制字符串，路径中的 ID 也是十进制。日期用 YYYY-MM-DD，时间点传带时区的 ISO 8601 字符串。学期和教学周在请求中显式传递。学期选择器默认选覆盖今天的最近一个学期；无匹配时选开始日期最近的已开始学期，再回退到最近的未来学期。无学期时显示空态。

## 通用约定

- 只有登录允许匿名访问。其余接口携带 Authorization Bearer JWT。服务端检查签名、到期时间、账号启用状态和 tokenVersion。退出递增账号令牌版本，使该账号已签发的令牌失效。
- 成功响应为 `{"code":"OK","message":"成功","data":...}`；创建返回 HTTP 201，其他成功操作返回 200，无返回对象时 data 为 null。列表支持 page（默认 1）、size（默认 20，上限 100），data 为 `{items,total,page,size}`。供选择器使用的学期、分类接口返回数组。
- 失败保留相同外层结构。400 VALIDATION_ERROR 在 data.fields 中给出字段及原因；401 UNAUTHENTICATED；403 FORBIDDEN 表示角色无权；404 NOT_FOUND 表示资源不存在或不在本人数据范围；409 表示业务冲突，前端按 code 处理；500 INTERNAL_ERROR 返回可供查日志的 traceId。
- 学生和教师操作从登录身份取档案 ID。写请求采用字段白名单，容量、选课状态、处理人等服务端维护字段不能由学生提交。列表、详情和写操作分别执行归属校验。

## 共享对象

| 对象 | data 中的字段 |
| --- | --- |
| User | id、username、displayName、role、profile（学生含 studentNo、className、majorName、collegeName；教师含 teacherNo、collegeName；管理员为 null） |
| Term | id、code、name、weekOneMonday、weekCount、opensAt、closesAt |
| Meeting | id、weekday、firstPeriod、lastPeriod、room、weeks（实际周次整数数组，升序） |
| Section | id、code、status、termId、courseId、courseName、categoryId、categoryName、kind、credits、teacherId、teacherName、capacity、selectedCount、remaining、utilization、meetings；详情增加 description。utilization 为 0–1 比值。 |
| Enrollment | id、section（Section）、entryKind、createdAt、endedAt、exitKind。endedAt 为空表示当前有效。记录按创建时间及 ID 倒序。 |
| Transfer | id、sourceEnrollmentId、sourceSection、targetSection、studentName、reason、status、createdAt、handledAt、handlerName、opinion、newEnrollmentId；尚未发生的结果字段为 null。 |
| Notice | id、audience、sectionId、title、body、authorName、publishedAt。正文按纯文本展示。 |

## 认证、选择器与通知

| 方法与路径 | 身份和输入 | 成功输出 |
| --- | --- | --- |
| POST /auth/login | 匿名，username、password | token、expiresAt、user；错误凭据统一返回 401 |
| GET /auth/me；POST /auth/logout | 已登录 | User；退出返回 null |
| GET /terms；GET /categories | 已登录 | Term 数组；启用分类的 id、code、name 数组 |
| GET /notices；GET /notices/{id} | 已登录，列表可按 audience 筛选 | 分页 Notice；单个 Notice。发布的系统公告、本人个人通知、本人在读或授课班级通知可见 |

## 学生

| 方法与路径 | 输入 | 成功输出 |
| --- | --- | --- |
| GET /student/overview | termId | selectedCourseCount、credits（required、elective、total）、pendingTransferCount、latestNotices |
| GET /student/sections | termId；可选 keyword、categoryId、courseId、分页 | 分页 Section，仅列 OPEN 教学班。按 courseId 可取同课程的候选目标班 |
| GET /student/sections/{id} | 班 ID | Section 详情 |
| POST /student/enrollments | sectionId | 新 Enrollment |
| DELETE /student/enrollments/{id} | 本人有效选课 ID | 已结束的 Enrollment；底层保留记录 |
| GET /student/enrollments | termId、scope=ACTIVE 或 ALL、分页 | 分页 Enrollment；活动和历史共用同一数据来源 |
| GET /student/credits | termId | required、elective、total |
| GET /student/timetable | termId、week | 数组，每项含 sectionId、courseName、teacherName、meeting；仅返回该周时段 |
| POST /student/transfers | sourceEnrollmentId、targetSectionId、reason（1–500 字符） | 待审 Transfer |
| GET /student/transfers；GET /student/transfers/{id} | 列表传 termId，可选 status、分页 | 本人分页申请；单个 Transfer |
| POST /student/transfers/{id}/withdraw | 无请求体 | 已撤回 Transfer |

## 教师

| 方法与路径 | 输入 | 成功输出 |
| --- | --- | --- |
| GET /teacher/overview | termId | sectionCount、selectedCount（各班人次之和）、pendingTransferCount |
| GET /teacher/sections；GET /teacher/sections/{id} | 列表传 termId、分页 | 本人分页 Section；本人班级详情 |
| GET /teacher/timetable | termId、week | 与学生课表相同结构，按授课关系筛选 |
| GET /teacher/sections/{id}/students | keyword、分页 | 本班有效选课分页，每项 studentNo、displayName、className、selectedAt |
| POST /teacher/sections/{id}/notices | title、body | 已发布 Notice |
| GET /teacher/statistics | termId | 各授课班的 sectionId、code、courseName、capacity、selectedCount、remaining、utilization |
| GET /teacher/transfers；GET /teacher/transfers/{id} | 列表传 termId，可选 status、分页 | 以本人教学班为目标的分页申请；单个 Transfer |
| POST /teacher/transfers/{id}/decision | decision=APPROVE 或 REJECT、opinion（驳回必填，最多 500 字符） | 终态 Transfer |

## 管理员

管理端选择器通过 GET /api/admin/options/{resource} 取得 id、name 数组，resource 与下方主数据集合一致。删除选课请求保留已结束记录，返回 Enrollment。教师课程通知发布后直接返回 Notice。资料中所有 ID 均由服务器确定。

下表资源均位于 `/admin`。主数据集合使用 GET（keyword 和分页）、POST；单项使用 GET、PUT、DELETE。PUT 提交完整可写字段并返回更新后的对象，DELETE 成功返回 null。有外键引用的删除请求返回 409 RESOURCE_IN_USE。账号与档案在同一事务创建或更新，停用账号通过 enabled 字段。

| 集合路径 | 创建与更新字段（id 由服务端返回） |
| --- | --- |
| /colleges、/categories | code、name、enabled |
| /majors、/classes | code、name、enabled，分别增加 collegeId、majorId |
| /students、/teachers | username、displayName、enabled；创建必填 password，更新可省略。另含 studentNo、classId 或 teacherNo、collegeId。响应排除密码及哈希 |
| /courses | code、name、categoryId、kind、credits、description、enabled |
| /terms | code、name、weekOneMonday、weekCount、opensAt、closesAt；一次更新可设置选课窗口 |
| /sections | termId、courseId、teacherId、code、capacity、status、meetings；时段输入 weekday、firstPeriod、lastPeriod、room、weeks。创建或整组更新同事务完成，列表可按 termId、courseId、teacherId 筛选 |
| /announcements | title、body、published（布尔值），发布时由服务器设置 publishedAt；只管理 SYSTEM 受众 |

| 专用操作（完整路径） | 输入 | 成功输出 |
| --- | --- | --- |
| GET /admin/enrollments | termId、可选 studentId、sectionId、scope、分页 | Enrollment 分页，附 studentId、studentNo、studentName，含选入、退出和换班轨迹 |
| GET /admin/transfers；GET /admin/transfers/{id} | 列表传 termId，可选 status、studentId、targetSectionId、分页 | 分页 Transfer；单个 Transfer |
| POST /admin/transfers/{id}/decision | 与教师审批相同，管理员处理理由必填 | 终态 Transfer，记录实际操作者 |
| GET /admin/statistics | termId | studentCount、teacherCount（全校档案人数）、courseCount（本学期开课去重）、popularCourses、sectionUtilization、selectionTrend、courseKinds、transferStates |

排行榜返回 courseId、name、count，容量列表返回 sectionId、code、selectedCount、capacity、utilization，趋势项含 date、count，类型和状态项分别含 kind 或 status 及 count；已定义类别无记录时补零。选课历史管理以查询、筛选与追溯为主，审批修正通过调课业务入口处理。

## 业务错误与联调样例

| HTTP 409 code | 典型触发条件和前端反馈 |
| --- | --- |
| WINDOW_CLOSED / SECTION_CLOSED | 超出窗口或目标班关闭，刷新按钮状态 |
| DUPLICATE_COURSE / SECTION_FULL | 已有同课程有效选课或名额用尽，刷新列表和名额 |
| TIME_CONFLICT | 显示冲突课程、教学周与节次。data.conflicts 为数组，每项列出冲突的已选班和相交区间 |
| ENROLLMENT_INACTIVE / INVALID_TARGET | 原选课已失效、目标与原班相同或课程/学期不符 |
| REQUEST_EXISTS / REQUEST_FINALIZED | 已有待审申请或申请刚被处理；刷新进度 |
| RESOURCE_IN_USE / DUPLICATE_CODE | 有关联历史、容量低于在班人数、受保护字段变更或编码重复；保留表单并提示原因 |

例如安同学选 DATA-A 时，请求为 `POST /api/student/enrollments`，请求体为 `{"sectionId":"3"}`。按初始数据，预期 HTTP 409 响应如下。以下 JSON 是契约示例。

```json
{
  "code": "TIME_CONFLICT",
  "message": "与 Java 程序设计 JAVA-A 的单周周一第 2 节冲突",
  "data": {
    "conflicts": [{
      "sectionId": "1", "courseName": "Java 程序设计", "sectionCode": "JAVA-A",
      "weekday": 1, "firstPeriod": 2, "lastPeriod": 2,
      "weeks": [1, 3, 5, 7, 9, 11, 13, 15]
    }]
  }
}
```

联调时覆盖登录、选课、退课、调课撤回、审批通过、驳回、满班回滚及跨账号访问。并发测试使用不同数据库连接，验证最终的名单、学分、申请、名额和通知；实现后按本契约核对 Knife4j 输出、Axios 调用和真实响应。
