# 数据库设计与演示数据

[建表脚本](../database/schema.sql) 是字段类型、默认值、外键、唯一索引和检查约束的完整字典。[演示数据](../database/data.sql) 为专用空库的一次性初始化脚本。采用 InnoDB、utf8mb4，目标为执行 CHECK 约束的 MySQL 8.0.16 及以上 8.0 版本。下列实体关系图可在支持 Mermaid 的 Markdown 阅读器中预览。

```mermaid
erDiagram
    college ||--o{ major : contains
    major ||--o{ academic_class : contains
    academic_class ||--o{ student : includes
    college ||--o{ teacher : employs
    account ||--o| student : identifies
    account ||--o| teacher : identifies
    category ||--o{ course : groups
    course ||--o{ section : offers
    term ||--o{ section : schedules
    teacher ||--o{ section : teaches
    section ||--o{ meeting : meets
    meeting ||--|{ meeting_week : occurs
    student ||--o{ enrollment : selects
    section ||--o{ enrollment : admits
    enrollment ||--o{ transfer_request : source
    section ||--o{ transfer_request : target
    account o|--o{ transfer_request : handles
    enrollment o|--o| transfer_request : result
    account ||--o{ notice : authors
    account o|--o{ notice : receives
    section o|--o{ notice : audience
    transfer_request o|--o| notice : outcome
```

## 数据字典

所有表都有自增 BIGINT 主键 id、创建与更新时间。数据库连接的会话时区统一为北京时间，输入输出见 [接口约定](API.md)。普通外键采用限制删除语义。主数据有引用时通过启停或关闭控制使用，跨表写入在服务事务中完成。

| 表 | 主要字段与约束 | 读取场景 |
| --- | --- | --- |
| college / major / academic_class | 唯一 code、name、enabled；专业归学院，班级归专业 | 班级与学生档案逐级关联 |
| account | 唯一 username、password_hash、display_name、role、enabled、token_version | 登录按用户名查找；退出或停用使现有令牌失效 |
| student / teacher | 唯一学号或工号，唯一 account_id；分别关联班级、学院 | 创建账号与档案时校验角色，同事务保存；角色有档案后固定 |
| category / course | 唯一编码，课程关联分类，另存必选修 kind、正数学分及简介 | 搜索与分类筛选；学分和类型汇总 |
| term | 唯一学期代码、首个教学周的周一、教学周数、选课窗口 | 窗口取左闭右开，按服务端时间判断；课表周次从 1 起算 |
| section | 课程、教师、学期、班号、正整数容量及开设状态 | 同学期班号唯一，索引支持课程大厅及教师工作台 |
| meeting / meeting_week | 星期、起止节次、教室；每个时段关联一组实际教学周 | 唯一 (meeting_id,week_no)，支持单双周、跨段和多时段；发布前校验周次非空且在学期内 |
| enrollment | 每次进入班级产生新行，entry_kind 和 created_at 记录选入方式与时间；退出只设置 exit_kind、ended_at | 活跃名单索引及学期趋势索引；组合外键保证冗余的学期、课程与教学班一致 |
| transfer_request | 原选课、目标班、申请理由、状态、处理人、处理时间、意见、通过后新选课 | 一个原选课同时最多一条待审；完成行只读。申请与最终处理字段共同形成审核轨迹 |
| notice | 作者、受众、目标班或收件人、标题、正文、发布时间、可选调课关联 | 公告取发布时间非空；班级通知关联本人当前选课；个人通知按账号；每次申请最多一条结果通知 |

## 服务事务与读写一致性

1. 选课、退课、提交申请、审批和撤回采用 READ COMMITTED 事务。先依据请求查找候选 ID，再锁对应学生行、按 ID 升序逐行锁涉及教学班，随后锁并复查选课与申请。需要检查窗口的操作对学期行加共享锁并取最新值。所有入口沿用此顺序；单独修改窗口的事务只锁学期。一次提交失败则整笔回滚。
2. 有效选课满足 ended_at IS NULL。生成列 active_slot 对有效记录取 1，对历史取 NULL，唯一键约束同一学生同学期同课程。已选人数由有效记录 COUNT 得到；持有班级锁后查最新人数，与容量比较。退课释放一席由结束记录自然体现，减少双写。学分按有效记录关联基础课程合计。
3. 对比当前有效教学班的全部时段；同学期、星期、节次闭区间、实际周次四项均重叠才返回冲突。调课只排除原选课。审批同时检查目标班仍开放、目标与原班同课同学期、教师仍有权限；锁内条件更新待审状态。先结束原记录，再插入新记录、关联申请并写结果通知。任一失败则全部撤销，申请仍待审。
4. 提交时保留原选课，pending_slot 约束一个原选课同时仅有一个待审目标。退课可在有待审申请时执行；后续审批检查原选课 ID 是否仍有效，即使学生已退后重新选回同班也不能用旧申请换班。学生可撤回过期申请，审核人也可驳回。调课审批独立于普通选退课窗口。
5. 排课编辑、容量调整和选课均锁教学班。教学班首次有选课历史后固定课程、学期与时段；学分及必选修类型在已有选课历史后也固定。编辑基础课和首次选入需共同锁定对应课程行后复查。管理员可调整容量（至少为当前人数）或关闭后续选入。此约定避免后台修改导致已生成的课表和统计失真。
6. 统计时先聚合有效选课，再关联排课明细，避免一门课因多时段或多周被重复计数。趋势只计 entry_kind=SELECT，以创建日和学生去重；课程数与类型分布按指定学期已开班的基础课程去重，热门排行取有效选课，申请状态按原选课的学期统计。

## 初始化和演示路径

由有权限的操作者选择独立的空项目库，在 MySQL 客户端中依次执行 schema.sql 和 data.sql；批处理遇错即停。脚本不创建账号或数据库，不清空旧表。DDL 在 MySQL 中分步提交，若中途失败，先检查库与报错，另用空库复验。演示 DML 在一个事务内执行，样例采用固定 ID，重复导入会触发唯一性错误。实际部署不加载演示数据。

演示账号均使用公开演示口令 `SmartCourseDemo26!`，表内分别保存加盐 BCrypt 哈希。管理员 admin_demo，教师 teacher_lin、teacher_he，学生 student_an、student_xu、student_lu。学期相对于初始化当天计算，初始位于第 4 周，可切换到第 3 周对比单双周课程。

| 操作 | 初始条件与预期 |
| --- | --- |
| 安同学浏览课表与选课 | JAVA-A 周一 1–2 节单周，已选 3 学分。DATA-A 周一 2–3 节单周会冲突，WRITE-A 同时段双周可选。 |
| 何老师审核 | 安同学有一条 JAVA-A 转 JAVA-B 的待审申请。JAVA-B 初始 1/2，通过后 2/2，安同学仍为 3 学分（未另选课时），原班名单移除，结果对安同学可见。 |
| 验证审批失败 | 从同样初始状态先让许同学选满 JAVA-B，再审核安同学申请。返回满班，原班和待审状态保持。退课释放名额后可重试。 |
| 核对看板 | 初始 3 名学生、2 名教师、3 门已开课程、4 个教学班、2 条有效选课、1 条待审申请。基础课类型为必修 1 门、选修 2 门。 |
