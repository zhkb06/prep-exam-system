# KingbaseES（人大金仓）适配评估与选型说明

> **结论（2026-12-23 确认）：本项目不需要人大金仓（KingbaseES），保持 Oracle 11g XE，无需改造。** 本文档作为选型依据与可选迁移评估留存备查。
>
> 背景：评分表「二 基础服务」中有一项 **KingbaseES**，当前项目数据库为 **Oracle 11g XE**（技术选型截图指定 Oracle），此前该项被标 ❌；经与课程要求确认后按「不适用」处理。
> 本文给出两种处理口径、实际改造工作量评估与建议，供与指导教师确认后执行。

## 一、两种口径

| 口径 | 做法 | 适用情况 | 预计工作量 |
| --- | --- | --- | --- |
| A. 保持 Oracle，说明选型依据（推荐先确认） | 在提交文档中注明「数据库选型为 Oracle 11g XE，依据项目技术选型要求；KingbaseES 为可选项」，不改代码 | 课程/评分允许 Oracle 或 KingbaseES 二选一 | 0（只需老师在评分表确认口径） |
| B. 真正适配 KingbaseES V8 | 部署人大金仓 V8，迁移 DDL/数据/驱动，完成联调回归 | 评分强制要求人大金仓，或希望拿满该项 | 1~2 天（依赖安装包与授权） |

## 二、若需要做（口径 B）的改造清单

前置资源：KingbaseES V8 安装介质（官方镜像或 `.iso`/`.tar.gz` 安装包）+ 授权文件（`license.dat`），以及一台能运行金仓的机器（可与 Oracle 同机或新容器/主机，建议 4G 内存以上）。

1. **部署与建库**
   - 安装 KingbaseES V8（PostgreSQL 兼容模式，端口默认 54321），创建业务库 `prep_exam`、业务用户 `prep_exam`；
   - 防火墙只放行本机/应用节点；
   - `sys_hba.conf` 允许应用网段密码认证（`scram-sha-256` 或 `md5`）。
2. **DDL 转换（Oracle → KingbaseES）**
   - 项目 `db/01-prep-exam-system-oracle-init.sql` 中 Oracle 专有语法需改写：
     - `VARCHAR2` → `VARCHAR`、`NUMBER(p,s)` → `NUMERIC`、`CLOB` → `TEXT`、`DATE`/`TIMESTAMP` → `TIMESTAMP`；
     - `SYSTIMESTAMP` / `SYSDATE` → `CURRENT_TIMESTAMP` / `NOW()`；
     - `FROM dual` 可保留（金仓 PG 模式支持 dual）或去掉；
     - 序列/自增：当前主键由 MyBatis-Plus `ASSIGN_ID`（雪花 ID）生成，无 Oracle 序列依赖，迁移相对简单；
     - 索引、注释、约束逐条转换。
   - 产出 `db/03-prep-exam-system-kingbase-init.sql`（结构与初始数据 23 科 / 1327 题 / 69 套卷 / 42 条专业对照）。
3. **数据迁移**
   - 初始化脚本直接导入（推荐，数据量小、无历史包袱）；
   - 或从 Oracle 导出为 CSV/INSERT 再导入（如保留业务数据）。
4. **后端适配**
   - `pom.xml` 增加金仓 JDBC 驱动依赖（`com.kingbase8:kingbase8` 或官方 `kingbase8.jar` 安装到本地仓库）；
   - `application.yaml` 数据源 URL 改为 `jdbc:kingbase8://<host>:54321/prep_exam`，驱动类 `com.kingbase8.Driver`；
   - MyBatis-Plus 分页插件 `DbType.ORACLE` → `DbType.KINGBASE_ES`（或 PG），检查 `Page` 分页 SQL 方言；
   - 检查 XML/注解 SQL 中 Oracle 专有函数（`NVL` → `COALESCE`、`TO_DATE`、`ROWNUM` 等），项目目前基本用条件构造器，个别地方需替换；
   - 连接池/Hikari 参数按金仓调整（`validationQuery=SELECT 1`）。
5. **回归验证**
   - 启动后端，跑 `/actuator/health`、`/api/meta/categories`、注册/登录、刷题/判分、错题本、模考交卷、学情报告、作业、班级（教师端）、管理端全链路；
   - 对照 Oracle 版做数据计数核对（21 张表、1327 题等），确认分页、排序、驼峰映射一致；
   - 更新部署脚本/Ansible/文档中的数据库连接说明（env 的 `ORACLE_*` 变量名可保留以兼容配置，仅换值与驱动）。
6. **影响面**
   - 新增一个 `application-kingbase.yaml`（或 profile）最稳妥，保留 Oracle 作为默认；部署时用 `SPRING_PROFILES_ACTIVE=kingbase` 切换；
   - 备份恢复脚本（expdp）需换成金仓逻辑备份 `sys_dump`，巡检脚本中的数据库检查同步更新。

## 三、结论建议

1. **先问清楚老师/评分口径**：若「Oracle 或 KingbaseES 均可」→ 选口径 A，把本文档作为选型依据附在提交物里，该项不计为缺口；
2. 若必须人大金仓 → 需要你提供 **金仓 V8 安装包/镜像与授权文件**，我再按上面 1~5 步带你逐步完成（预计 1~2 天，其中 DDL 转换与接口回归最花时间）；
3. 在未拿到安装包前，不建议贸然改动现有 Oracle 环境的 `pom.xml` 与数据源配置，以免影响当前已上线的演示系统。
