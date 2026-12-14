# SmartCourse 高校在线选课及调课管理系统

SmartCourse 是一个基于 Spring Boot、Vue 3 和 MySQL 的前后端分离教务系统。学生、教师和管理员共用一套真实业务数据，课程、选课、排课、名额、通知和统计均从数据库读取。

## 项目功能

| 角色 | 主要功能 |
| --- | --- |
| 学生 | 课程搜索与详情、选课和退课、已选学分、选课记录、个人周课表、调课申请与撤回、通知 |
| 教师 | 授课课程、学生名单、授课课表、课程通知、调课审核、课程统计 |
| 管理员 | 学生和教师档案、学院专业班级、课程分类与课程、学期与选课窗口、教学班和排课、选课及调课记录、公告、数据看板 |

## 系统结构

```mermaid
flowchart LR
    U[学生 / 教师 / 管理员] --> F[Vue 3 中文页面]
    F -->|Axios /api| A[Spring Boot REST API]
    A --> S[身份权限与业务规则]
    S --> M[MyBatis-Plus / SQL]
    M --> D[(MySQL)]
```

前端页面按角色控制菜单与路由，后端通过 JWT、角色权限和数据归属检查保护接口。选课、退课和调课在服务端检查开放时间、课程时间冲突及教学班容量，并通过数据库事务和约束保证数据一致。

## 技术栈与环境

- 后端：Java 17、Spring Boot 3、Spring MVC、Spring Security、JWT、MyBatis-Plus、Jakarta Validation、Knife4j、JUnit 5。
- 前端：Vue 3、TypeScript、Vite、Element Plus、Vue Router、Pinia、Axios、ECharts。
- 数据库：MySQL 8.0，使用 InnoDB、外键、唯一约束和查询索引。
- 开发环境：Maven 3.9、Node.js 24、npm。

本机已用 JDK 21 按 Java 17 目标编译，并在 MySQL 8.4.3 上完成运行验证。专门使用 JDK 17 和 MySQL 8.0 的验收仍需完成。

## 在 VS Code 中启动

首次使用时，打开整个项目文件夹，然后通过“终端 → 运行任务”执行“SmartCourse：首次准备前端依赖”。依赖准备好后，日常启动只需：

1. 运行“SmartCourse：启动数据库和后端”，等待后端启动完成。
2. 运行“SmartCourse：启动前端页面”。
3. 打开 http://127.0.0.1:5173。

停止时，在 VS Code 集成终端结束前端和数据库后端任务，再运行“SmartCourse：停止演示数据库”。停止服务会保留演示数据。

VS Code 任务定义在 [.vscode/tasks.json](.vscode/tasks.json)。后端任务由 [Start-Backend.ps1](scripts/Start-Backend.ps1) 启动 MySQL 演示实例并运行 Java API。前端任务运行 Vite。日常使用时不需要单独运行 Java 或 Vue 源码入口。

| 服务 | 地址或端口 |
| --- | --- |
| 前端页面 | http://127.0.0.1:5173 |
| 后端 API | http://127.0.0.1:18080 |
| Knife4j API 文档 | http://127.0.0.1:18080/doc.html |
| 本机演示 MySQL | 13308 |

## 演示账号

三个角色的演示密码均为 `SmartCourseDemo26!`。

| 角色 | 账号 |
| --- | --- |
| 管理员 | `admin_demo` |
| 教师 | `teacher_lin`、`teacher_he` |
| 学生 | `student_an`、`student_xu`、`student_lu` |

演示数据中，安同学已选 JAVA-A，并有一个调入 JAVA-B 的待审核申请。JAVA-B 初始还剩一个名额。可用来演示审核通过、满班失败、课表变化和通知。安同学选 DATA-A 会遇到单周时间冲突，WRITE-A 与该课程教学周错开。

## 数据库初始化与配置

完整建表脚本为 [schema.sql](database/schema.sql)，演示数据为 [data.sql](database/data.sql)。VS Code 启动任务会在项目的 `.local` 目录创建独立演示数据库并导入数据，凭据不保存在源码中。

连接自己的 MySQL 时，请先创建专用数据库，再依次导入两份 SQL。应用账号需要对该库有 SELECT、INSERT、UPDATE、DELETE 权限；数据库地址、账号、密码和 JWT 密钥通过环境变量提供。不要把真实密码提交到项目文件。运行时不会自动清空或重新导入已有数据库。

## 目录结构

```text
backend/    Spring Boot 后端与 JUnit 测试
frontend/   Vue 页面、前端依赖及浏览器流程测试
database/   MySQL 建表和演示数据
scripts/    本机启动、停止、测试与源码打包脚本
docs/       需求、架构、数据库、API、进度、测试报告和真实截图
.vscode/    VS Code 任务配置
```

## 验证与开发资料

- 前端类型检查和生产构建入口在 `frontend/package.json`。
- 后端及 MySQL 集成测试脚本为 [Test-Backend.ps1](scripts/Test-Backend.ps1)，使用独立测试数据库。
- Edge 浏览器流程测试位于 `frontend/tests/`，覆盖角色页面、后台维护和选课调课闭环。
- 用 [Package-Source.ps1](scripts/Package-Source.ps1) 生成源码压缩包。
- [需求说明](docs/REQUIREMENTS.md)、[架构与流程图](docs/ARCHITECTURE.md)、[数据库设计和 ER 图](docs/DATABASE.md)、[API 约定](docs/API.md)、[测试报告](docs/TEST_REPORT.md)、[开发进度](docs/PROGRESS.md) 及 `docs/screenshots/` 保存项目设计和实现记录。
