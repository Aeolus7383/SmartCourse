# 系统结构与核心流程

系统采用单体 Spring Boot API 与 Vue 单页应用。Spring Security 验证 JWT 和数据库账号状态，业务服务执行权限及事务，MyBatis 映射课程和身份查询，Records 数据访问组件通过绑定参数处理复杂事务和管理查询。MyBatis-Plus 提供 Spring Boot 集成。SQL、校验和状态变更均在服务端执行。

## 功能结构

```mermaid
flowchart TD
  S[SmartCourse] --> A[学生]
  S --> T[教师]
  S --> M[管理员]
  A --> A1[首页与个人中心]
  A --> A2[搜索课程与详情]
  A --> A3[选课、退课、记录与学分]
  A --> A4[周课表与调课申请]
  A --> A5[消息通知]
  T --> T1[工作台与授课统计]
  T --> T2[授课班、学生名单与课表]
  T --> T3[通知发布与调课审核]
  M --> M1[组织、师生与课程管理]
  M --> M2[学期、窗口、教学班与排课]
  M --> M3[选课记录、审核与公告]
  M --> M4[数据库统计看板]
```

## 选课流程

```mermaid
flowchart TD
  A[学生提交教学班 ID] --> B[事务内锁学生与教学班]
  B --> C[检查选课窗口、开放状态、课程唯一性]
  C --> D[检查当前人数与周次时间冲突]
  D -->|通过| E[插入有效选课]
  E --> F[提交事务并刷新课表、名单与学分]
  C -->|失败| G[回滚并返回明确错误]
  D -->|失败| G
```

## 调课流程

```mermaid
stateDiagram-v2
  [*] --> PENDING: 学生提交申请
  PENDING --> WITHDRAWN: 本人撤回
  PENDING --> REJECTED: 目标班教师或管理员驳回
  PENDING --> APPROVED: 重新验证后事务换班
  PENDING --> PENDING: 满班、冲突或原选课失效
  APPROVED --> [*]
  REJECTED --> [*]
  WITHDRAWN --> [*]
```

审批和撤回先锁同一学生，再按教学班主键升序加锁，最后锁申请行。成功换班在同一事务内结束原记录、插入新记录、设置审核结果及创建结果通知。已选人数从有效选课实时计算，避免另存计数发生漂移。通过前原课表继续生效。

## 配置和运行

源码分为 backend、frontend、database、scripts 和 docs。数据库凭据及 JWT 密钥由环境注入。前端开发通过 Vite 代理 /api，Java 默认监听本机 18080，MySQL 本机演示实例只监听回环地址。参考 [README](../README.md)、[数据库设计](DATABASE.md) 和 [API](API.md)。

新增表单由固定资源白名单限定字段和表名，传入值通过 JDBC 参数绑定。有关联历史的删除由外键约束拒绝。学分、课程类型和已有选课班级的排课保持历史一致。身份变更、停用和退出通过 token_version 使旧 JWT 失效。
